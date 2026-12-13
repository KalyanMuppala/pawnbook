package app.pawnbook.reminders

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.pawnbook.MainActivity
import app.pawnbook.PawnBookApp
import app.pawnbook.R
import app.pawnbook.data.Channel
import app.pawnbook.data.LoanView
import app.pawnbook.data.MessageKind
import app.pawnbook.domain.DisplayStatus
import app.pawnbook.notify.BorrowerReminderPolicy
import app.pawnbook.notify.MessageComposer
import app.pawnbook.notify.Messenger
import app.pawnbook.notify.hasValidPhone
import app.pawnbook.util.relativeDue
import app.pawnbook.util.rupees
import app.pawnbook.util.todayDay
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

object Reminders {
    const val CHANNEL_DUE = "due_reminders"
    const val EXTRA_LOAN_ID = "loanId"
    const val KEY_TEST = "test"
    private const val WORK_DAILY = "daily_reminders"
    private const val WORK_NOW = "reminders_now"
    private const val SUMMARY_ID = 1
    private const val GROUP = "pawnbook_dues"
    private const val BRAND = 0xFF0B7A55.toInt()

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL_DUE, "Due date reminders", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "Daily reminders for loans that are due soon or overdue"
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    /** (Re)schedules the daily check at the lender's chosen time. */
    fun schedule(context: Context, enabled: Boolean, hour: Int, minute: Int) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) { wm.cancelUniqueWork(WORK_DAILY); return }
        val now = LocalDateTime.now()
        var next = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delay = Duration.between(now, next).toMinutes()
        val req = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delay, TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork(WORK_DAILY, ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    /** "Send a test reminder": posts the lender's notifications now, never texts borrowers. */
    fun runNow(context: Context) {
        val req = OneTimeWorkRequestBuilder<ReminderWorker>().setInputData(workDataOf(KEY_TEST to true)).build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NOW, ExistingWorkPolicy.REPLACE, req)
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    internal suspend fun run(context: Context, test: Boolean) {
        val app = context.applicationContext as PawnBookApp
        val settings = app.container.settings.settings.first()
        val repo = app.container.repository
        val views = repo.snapshot()
        val today = todayDay()

        // 1. Automatic SMS reminders to borrowers (GitHub build, opt-in).
        val autoReminders = !test && settings.autoSms && settings.autoSmsReminders && Messenger.canAutoSms(context)
        val texted = mutableSetOf<Long>()
        if (autoReminders) {
            views.filter {
                it.isOpen && it.borrower.notifyUpdates && hasValidPhone(it.borrower.phone) &&
                    BorrowerReminderPolicy.shouldRemind(it.summary.daysToDue)
            }.forEach { v ->
                if (!repo.sentToday(v.loan.id, MessageKind.REMINDER, today)) {
                    val msg = MessageComposer.compose(MessageKind.REMINDER, v, settings.lenderName, Channel.SMS)
                    Messenger.queueSms(context, repo, v.borrower, v.loan.id, MessageKind.REMINDER, msg.body, delaySeconds = 0)
                    texted += v.loan.id
                }
            }
        }

        // 2. The lender's own notifications.
        if (settings.remindersEnabled || test) post(context, views, settings.lenderName, texted)
    }

    // Permission is checked by canNotify() first.
    @SuppressLint("MissingPermission")
    private fun post(context: Context, views: List<LoanView>, lender: String, texted: Set<Long>) {
        if (!canNotify(context)) return
        val due = views
            .filter { it.summary.status == DisplayStatus.OVERDUE || it.summary.status == DisplayStatus.DUE_SOON }
            .sortedBy { it.summary.daysToDue }
        val nm = NotificationManagerCompat.from(context)
        if (due.isEmpty()) { nm.cancel(SUMMARY_ID); return }

        due.take(8).forEach { v ->
            val s = v.summary
            val id = v.loan.id.toInt()
            val open = PendingIntent.getActivity(
                context, id * 10,
                Intent(context, MainActivity::class.java).putExtra(EXTRA_LOAN_ID, v.loan.id).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val title = if (s.status == DisplayStatus.OVERDUE) "${v.borrower.name} · ${relativeDue(s.daysToDue)}"
            else "${v.borrower.name} · due ${relativeDue(s.daysToDue)}"
            val device = v.collateral?.title?.let { " · $it" }.orEmpty()
            val sentNote = if (v.loan.id in texted) "\nReminder SMS sent to ${v.borrower.firstName} automatically." else ""
            val builder = NotificationCompat.Builder(context, CHANNEL_DUE)
                .setSmallIcon(R.drawable.ic_stat_notify)
                .setContentTitle(title)
                .setContentText("Collect ${s.totalDue.rupees()}$device")
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(
                        "Collect ${s.totalDue.rupees()} (principal ${s.principalOutstanding.rupees()} + interest ${s.interestDue.rupees()})$device$sentNote",
                    ),
                )
                .setContentIntent(open)
                .setAutoCancel(true)
                .setGroup(GROUP)
                .setColor(BRAND)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)

            if (hasValidPhone(v.borrower.phone) && v.loan.id !in texted) {
                val text = MessageComposer.compose(MessageKind.REMINDER, v, lender, Channel.WHATSAPP).body
                val smsText = MessageComposer.compose(MessageKind.REMINDER, v, lender, Channel.SMS).body
                fun action(label: String, code: Int, intent: Intent) = NotificationCompat.Action(
                    0, label,
                    PendingIntent.getActivity(context, id * 10 + code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
                )
                builder.addAction(action("Remind on WhatsApp", 1, Messenger.whatsappIntent(v.borrower.phone, text)))
                builder.addAction(action("Send SMS", 2, Messenger.smsIntent(v.borrower.phone, smsText)))
            }
            nm.notify(1000 + id, builder.build())
        }

        val overdue = due.count { it.summary.status == DisplayStatus.OVERDUE }
        val total = due.sumOf { it.summary.totalDue }
        val inbox = NotificationCompat.InboxStyle()
        due.take(5).forEach { inbox.addLine("${it.borrower.name}  ${it.summary.totalDue.rupees()}  ·  ${relativeDue(it.summary.daysToDue)}") }
        val summary = NotificationCompat.Builder(context, CHANNEL_DUE)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle("${due.size} loan${if (due.size > 1) "s" else ""} need attention")
            .setContentText("$overdue overdue · ${total.rupees()} to collect")
            .setStyle(inbox)
            .setGroup(GROUP).setGroupSummary(true)
            .setContentIntent(PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .setColor(BRAND)
            .build()
        nm.notify(SUMMARY_ID, summary)
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Reminders.run(applicationContext, test = inputData.getBoolean(Reminders.KEY_TEST, false))
        return Result.success()
    }
}
