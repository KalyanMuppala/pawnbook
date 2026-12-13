package app.pawnbook.notify

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.pawnbook.BuildConfig
import app.pawnbook.PawnBookApp
import app.pawnbook.data.Borrower
import app.pawnbook.data.Channel
import app.pawnbook.data.Message
import app.pawnbook.data.MessageKind
import app.pawnbook.data.MessageStatus
import app.pawnbook.data.Repository
import app.pawnbook.util.digitsOnly
import app.pawnbook.util.todayDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/** Phone number normalised for wa.me: assumes India (+91) for bare 10-digit numbers. */
fun intlPhone(raw: String): String {
    val d = raw.digitsOnly()
    return when {
        d.length == 10 -> "91$d"
        d.length == 11 && d.startsWith("0") -> "91" + d.drop(1)
        else -> d
    }
}

fun hasValidPhone(raw: String): Boolean = raw.digitsOnly().length in 10..13

/** Opens the borrower's own messaging apps, and sends automatic SMS (GitHub build only). */
object Messenger {
    const val UNDO_SECONDS = 10L

    val autoSmsAvailable: Boolean get() = BuildConfig.AUTO_SMS

    fun canAutoSms(context: Context): Boolean {
        if (!BuildConfig.AUTO_SMS) return false
        val pm = context.packageManager
        val telephony = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) ||
            (Build.VERSION.SDK_INT >= 33 && pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_MESSAGING))
        return telephony && ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
    }

    fun whatsappIntent(phone: String, text: String): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${intlPhone(phone)}?text=${Uri.encode(text)}"))

    fun smsIntent(phone: String, text: String): Intent =
        Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${phone.filter { it.isDigit() || it == '+' }}")).putExtra("sms_body", text)

    fun emailIntent(to: String, subject: String, body: String): Intent =
        Intent(
            Intent.ACTION_SENDTO,
            Uri.parse("mailto:${Uri.encode(to.trim(), "@")}?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}"),
        ).putExtra(Intent.EXTRA_EMAIL, arrayOf(to.trim())).putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, body)

    fun shareIntent(text: String): Intent =
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)

    fun dialIntent(phone: String): Intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${phone.filter { it.isDigit() || it == '+' }}"))

    fun launch(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) {
        Toast.makeText(context, "No app found to do that", Toast.LENGTH_SHORT).show()
        false
    }

    fun intentFor(channel: Channel, b: Borrower, msg: ComposedMessage): Intent? = when (channel) {
        Channel.WHATSAPP -> if (hasValidPhone(b.phone)) whatsappIntent(b.phone, msg.body) else null
        Channel.SMS -> if (hasValidPhone(b.phone)) smsIntent(b.phone, msg.body) else null
        Channel.EMAIL -> if (b.email.contains('@')) emailIntent(b.email, msg.subject, msg.body) else null
        Channel.SHARE -> shareIntent(msg.body)
    }

    /** Hands the message to WhatsApp / SMS / email and records it on the loan's timeline. */
    suspend fun handOff(context: Context, repo: Repository, channel: Channel, b: Borrower, loanId: Long?, kind: MessageKind, msg: ComposedMessage): Boolean {
        val intent = intentFor(channel, b, msg) ?: return false
        if (!launch(context, intent)) return false
        repo.logMessage(
            Message(borrowerId = b.id, loanId = loanId, channel = channel, kind = kind, body = msg.body, status = MessageStatus.SHARED, day = todayDay()),
        )
        return true
    }

    /** Queues an automatic SMS that goes out after [delaySeconds] unless cancelled. Returns the message id. */
    suspend fun queueSms(context: Context, repo: Repository, b: Borrower, loanId: Long?, kind: MessageKind, body: String, delaySeconds: Long): Long {
        val id = repo.logMessage(
            Message(borrowerId = b.id, loanId = loanId, channel = Channel.SMS, kind = kind, body = body, status = MessageStatus.QUEUED, automatic = true, day = todayDay()),
        )
        val req = OneTimeWorkRequestBuilder<SmsWorker>()
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .setInputData(workDataOf(SmsWorker.KEY_ID to id))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("sms-$id", ExistingWorkPolicy.KEEP, req)
        return id
    }

    suspend fun cancelSms(context: Context, repo: Repository, id: Long): Boolean {
        WorkManager.getInstance(context).cancelUniqueWork("sms-$id")
        return repo.cancelIfQueued(id)
    }
}

class SmsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getLong(KEY_ID, -1)
        if (id <= 0) return Result.success()
        val repo = (applicationContext as PawnBookApp).container.repository
        val msg = repo.message(id) ?: return Result.success()
        if (msg.status != MessageStatus.QUEUED) return Result.success()
        if (!Messenger.canAutoSms(applicationContext)) {
            repo.markFailed(id, "SMS permission is turned off")
            return Result.success()
        }
        val phone = repo.borrower(msg.borrowerId)?.phone.orEmpty().filter { it.isDigit() || it == '+' }
        if (!hasValidPhone(phone)) {
            repo.markFailed(id, "No valid phone number")
            return Result.success()
        }
        if (!repo.claimForSending(id)) return Result.success() // cancelled in the meantime
        try {
            SmsSender.send(applicationContext, id, phone, msg.body)
        } catch (e: Exception) {
            repo.markFailed(id, e.message ?: "Couldn't send the SMS")
        }
        return Result.success()
    }

    companion object { const val KEY_ID = "messageId" }
}

object SmsSender {
    const val ACTION_SENT = "app.pawnbook.action.SMS_SENT"
    const val ACTION_DELIVERED = "app.pawnbook.action.SMS_DELIVERED"
    const val EXTRA_ID = "messageId"

    fun send(context: Context, id: Long, phone: String, body: String) {
        val sms: SmsManager = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(SmsManager::class.java) ?: error("This phone can't send SMS")
        } else {
            @Suppress("DEPRECATION") SmsManager.getDefault()
        }
        fun pending(action: String, code: Int) = PendingIntent.getBroadcast(
            context, code,
            Intent(context, SmsStatusReceiver::class.java).setAction(action).putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val parts = sms.divideMessage(body)
        val sent = pending(ACTION_SENT, (id * 2).toInt())
        val delivered = pending(ACTION_DELIVERED, (id * 2 + 1).toInt())
        sms.sendMultipartTextMessage(phone, null, parts, ArrayList(List(parts.size) { sent }), ArrayList(List(parts.size) { delivered }))
    }
}

/** Receives the radio's sent / delivered reports for automatic SMS. */
class SmsStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(SmsSender.EXTRA_ID, -1)
        if (id <= 0) return
        val code = resultCode
        val repo = (context.applicationContext as PawnBookApp).container.repository
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    SmsSender.ACTION_SENT -> if (code != Activity.RESULT_OK) repo.markFailed(id, smsError(code))
                    SmsSender.ACTION_DELIVERED -> repo.markDelivered(id)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun smsError(code: Int): String = when (code) {
        SmsManager.RESULT_ERROR_RADIO_OFF -> "Phone is in airplane mode"
        SmsManager.RESULT_ERROR_NO_SERVICE -> "No mobile signal"
        SmsManager.RESULT_ERROR_NULL_PDU -> "Message couldn't be encoded"
        SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "Not sent — check SIM and SMS balance"
        else -> "Not sent (error $code)"
    }
}
