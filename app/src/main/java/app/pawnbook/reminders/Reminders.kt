package app.pawnbook.reminders

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.BroadcastReceiver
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

object Reminders {
    const val CHANNEL_DUE = "due_reminders"
    const val EXTRA_LOAN_ID = "loanId"
    const val KEY_TEST = "test"
    private const val WORK_DAILY = "daily_reminders"
    private const val WORK_BACKUP = "reminders_backup"
    private const val ALARM_CODE = 7
    private const val WORK_NOW = "reminders_now"
    private const val SUMMARY_ID = 1
    private const val GROUP = "pawnbook_dues"
    private const val BRAND = 0xFF6B4EFF.toInt()

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL_DUE, "Due date reminders", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "Tells you who to collect from: loans due soon, due today or overdue"
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    /**
     * (Re)schedules the daily reminder at the lender's chosen time.
     *
     * An alarm does the real work: background jobs alone get delayed for hours or dropped by the battery savers
     * on many phones. A job every 6 hours backs it up in case the alarm is lost (e.g. the app was force-stopped);
     * whichever runs first after the reminder time posts it, once a day.
     */
    fun schedule(context: Context, enabled: Boolean, hour: Int, minute: Int) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(WORK_DAILY) // the 24-hour job used up to 2.0.7
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = alarmIntent(context)
        if (!enabled) { am.cancel(pi); wm.cancelUniqueWork(WORK_BACKUP); return }
        val at = nextTime(hour, minute)
        // A 10-minute window needs no special permission and still lands close to the chosen time.
        am.setWindow(AlarmManager.RTC_WAKEUP, at, 10 * 60_000L, pi)
        val backup = PeriodicWorkRequestBuilder<ReminderWorker>(6, TimeUnit.HOURS).build()
        wm.enqueueUniquePeriodicWork(WORK_BACKUP, ExistingPeriodicWorkPolicy.KEEP, backup)
    }

    private fun nextTime(hour: Int, minute: Int): Long {
        val now = LocalDateTime.now()
        var next = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, ALARM_CODE, Intent(context, ReminderAlarmReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Which open loans to remind about: overdue, or due within [daysBefore] days. Paid-up loans are left out. */
    fun dueForReminder(views: List<LoanView>, daysBefore: Int): List<LoanView> = views
        .filter { it.isOpen && it.summary.totalDue > 0 && it.summary.daysToDue <= daysBefore }
        .sortedBy { it.summary.daysToDue }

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
        val today = todayDay()
        if (!test) {
            // Scheduled run: once a day, and not before the chosen time (the backup job may wake up earlier).
            if (!settings.remindersEnabled || settings.remindedDay == today) return
            val now = LocalDateTime.now()
            if (now.hour * 60 + now.minute < settings.reminderHour * 60 + settings.reminderMinute) return
            app.container.settings.setRemindedDay(today)
        }
        val views = repo.snapshot()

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
        post(context, dueForReminder(views, settings.remindDaysBefore), settings.lenderName, texted)
    }

    // Permission is checked by canNotify() first.
    @SuppressLint("MissingPermission")
    private fun post(context: Context, due: List<LoanView>, lender: String, texted: Set<Long>) {
        if (!canNotify(context)) return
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
            val title = "Ask ${v.borrower.firstName} for ${s.totalDue.rupees()}"
            val device = v.collateral?.title?.let { " · $it" }.orEmpty()
            val whenText = whenLine(s.daysToDue)
            val sentNote = if (v.loan.id in texted) "\nReminder SMS sent to ${v.borrower.firstName} automatically." else ""
            val builder = NotificationCompat.Builder(context, CHANNEL_DUE)
                .setSmallIcon(R.drawable.ic_stat_notify)
                .setContentTitle(title)
                .setContentText("$whenText$device")
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(
                        "$whenText$device\n${v.borrower.name} owes ${s.principalOutstanding.rupees()} + ${s.interestDue.rupees()} interest$sentNote",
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

        val overdue = due.count { it.summary.daysToDue < 0 }
        val today = due.count { it.summary.daysToDue == 0 }
        val total = due.sumOf { it.summary.totalDue }
        val inbox = NotificationCompat.InboxStyle()
        due.take(5).forEach { inbox.addLine("${it.borrower.firstName}  ${it.summary.totalDue.rupees()}  ·  ${whenLine(it.summary.daysToDue)}") }
        val summary = NotificationCompat.Builder(context, CHANNEL_DUE)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle("Collect ${total.rupees()} from ${due.size} ${if (due.size > 1) "people" else "person"}")
            .setContentText(listOfNotNull(
                overdue.takeIf { it > 0 }?.let { "$it overdue" }, today.takeIf { it > 0 }?.let { "$it due today" },
                (due.size - overdue - today).takeIf { it > 0 }?.let { "$it coming up" },
            ).joinToString(" · "))
            .setStyle(inbox)
            .setGroup(GROUP).setGroupSummary(true)
            .setContentIntent(PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .setColor(BRAND)
            .build()
        nm.notify(SUMMARY_ID, summary)
    }
}

/** "Due today", "Due tomorrow", "Due in 3 days", "5 days overdue". */
internal fun whenLine(daysToDue: Int): String = when {
    daysToDue < 0 -> "${-daysToDue} day${if (daysToDue == -1) "" else "s"} overdue"
    daysToDue == 0 -> "Due today"
    daysToDue == 1 -> "Due tomorrow"
    else -> "Due in $daysToDue days"
}

/** Fires at the reminder time: posts today's reminders and sets tomorrow's alarm. */
class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val s = (context.applicationContext as PawnBookApp).container.settings.settings.first()
                Reminders.run(context, test = false)
                Reminders.schedule(context, s.remindersEnabled, s.reminderHour, s.reminderMinute)
            } finally {
                pending.finish()
            }
        }
    }
}

/** Alarms are wiped by a restart, an app update or a clock change: set it again. */
class ReminderRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val s = (context.applicationContext as PawnBookApp).container.settings.settings.first()
                Reminders.schedule(context, s.remindersEnabled, s.reminderHour, s.reminderMinute)
            } finally {
                pending.finish()
            }
        }
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Reminders.run(applicationContext, test = inputData.getBoolean(Reminders.KEY_TEST, false))
        return Result.success()
    }
}
