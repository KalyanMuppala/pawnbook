package app.pawnbook.reminders

import android.Manifest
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
import app.pawnbook.MainActivity
import app.pawnbook.PawnBookApp
import app.pawnbook.R
import app.pawnbook.domain.DisplayStatus
import app.pawnbook.util.relativeDue
import app.pawnbook.util.rupees
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

object Reminders {
    const val CHANNEL_DUE = "due_reminders"
    const val EXTRA_LOAN_ID = "loanId"
    private const val WORK_DAILY = "daily_reminders"
    private const val WORK_NOW = "reminders_now"
    private const val SUMMARY_ID = 1
    private const val GROUP = "pawnbook_dues"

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

    fun runNow(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ReminderWorker>().build())
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    // Permission is verified by canNotify() on the first line.
    @android.annotation.SuppressLint("MissingPermission")
    internal suspend fun post(context: Context) {
        if (!canNotify(context)) return
        val app = context.applicationContext as PawnBookApp
        val views = app.container.repository.snapshot()
        val due = views
            .filter { it.summary.status == DisplayStatus.OVERDUE || it.summary.status == DisplayStatus.DUE_SOON }
            .sortedBy { it.summary.daysToDue }
        val nm = NotificationManagerCompat.from(context)
        if (due.isEmpty()) { nm.cancel(SUMMARY_ID); return }

        due.take(8).forEach { v ->
            val s = v.summary
            val open = PendingIntent.getActivity(
                context, v.loan.id.toInt(),
                Intent(context, MainActivity::class.java).putExtra(EXTRA_LOAN_ID, v.loan.id).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val title = if (s.status == DisplayStatus.OVERDUE) "${v.borrower.name} — overdue" else "${v.borrower.name} — due ${relativeDue(s.daysToDue)}"
            val device = v.collateral?.title?.let { " • $it" }.orEmpty()
            val n = NotificationCompat.Builder(context, CHANNEL_DUE)
                .setSmallIcon(R.drawable.ic_stat_notify)
                .setContentTitle(title)
                .setContentText("Collect ${s.totalDue.rupees()}$device")
                .setStyle(NotificationCompat.BigTextStyle().bigText("Collect ${s.totalDue.rupees()} (principal ${s.principalOutstanding.rupees()} + interest ${s.interestDue.rupees()})$device"))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setGroup(GROUP)
                .setColor(0xFF0B6E4F.toInt())
                .build()
            nm.notify(1000 + v.loan.id.toInt(), n)
        }

        val overdue = due.count { it.summary.status == DisplayStatus.OVERDUE }
        val total = due.sumOf { it.summary.totalDue }
        val inbox = NotificationCompat.InboxStyle()
        due.take(5).forEach { inbox.addLine("${it.borrower.name}  ${it.summary.totalDue.rupees()}  ·  ${relativeDue(it.summary.daysToDue)}") }
        val summary = NotificationCompat.Builder(context, CHANNEL_DUE)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle("${due.size} loan${if (due.size > 1) "s" else ""} need attention")
            .setContentText("$overdue overdue • ${total.rupees()} to collect")
            .setStyle(inbox)
            .setGroup(GROUP).setGroupSummary(true)
            .setContentIntent(PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .setColor(0xFF0B6E4F.toInt())
            .build()
        nm.notify(SUMMARY_ID, summary)
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as PawnBookApp
        val s = app.container.settings.settings.first()
        if (s.remindersEnabled) Reminders.post(applicationContext)
        return Result.success()
    }
}
