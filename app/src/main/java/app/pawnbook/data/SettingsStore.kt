package app.pawnbook.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.pawnbook.domain.InterestPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

private val Context.dataStore by preferencesDataStore("settings")

/** Kept apart from the rest and excluded from Android backups (see res/xml/backup_rules.xml). */
private val Context.secretStore by preferencesDataStore("secrets")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class AiProvider { OFF, LOCAL, CLOUD }

data class AiSettings(
    val provider: AiProvider = AiProvider.OFF,
    /** e.g. http://192.168.1.10:11434 */
    val localUrl: String = "",
    val localModel: String = "",
    val cloudModel: String = DEFAULT_CLOUD_MODEL,
    val cloudKey: String = "",
) {
    val model: String get() = if (provider == AiProvider.CLOUD) cloudModel else localModel
    val baseUrl: String get() = if (provider == AiProvider.CLOUD) CLOUD_URL else localUrl
    val apiKey: String? get() = if (provider == AiProvider.CLOUD) cloudKey.ifBlank { null } else null
    val ready: Boolean
        get() = when (provider) {
            AiProvider.OFF -> false
            AiProvider.LOCAL -> localUrl.isNotBlank() && localModel.isNotBlank()
            AiProvider.CLOUD -> cloudKey.isNotBlank() && cloudModel.isNotBlank()
        }

    companion object {
        const val CLOUD_URL = "https://ollama.com"
        const val DEFAULT_CLOUD_MODEL = "gpt-oss:120b"
    }
}

data class AppSettings(
    val policy: InterestPolicy = InterestPolicy(),
    val remindersEnabled: Boolean = true,
    val reminderHour: Int = 9,
    val reminderMinute: Int = 0,
    /** Remind the lender this many days before a loan is due (and on the day, and while it's overdue). */
    val remindDaysBefore: Int = 3,
    /** Epoch day the daily reminder last went out, so the alarm and the backup job don't both post it. */
    val remindedDay: Long = -1,
    val lockEnabled: Boolean = false,
    val lenderName: String = "",
    val lenderPhone: String = "",
    val onboarded: Boolean = false,
    /** After a payment, new loan, extension or settlement, offer to message the borrower. */
    val askAfterChanges: Boolean = true,
    /** GitHub build only: send those updates by SMS automatically. */
    val autoSms: Boolean = false,
    /** With [autoSms]: also text borrowers before and after their due date. */
    val autoSmsReminders: Boolean = true,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val ai: AiSettings = AiSettings(),
)

class SettingsStore(private val context: Context) {
    private object K {
        val threshold = longPreferencesKey("threshold")
        val smallFlat = booleanPreferencesKey("small_flat")
        val smallRate = doublePreferencesKey("small_rate")
        val largeRate = doublePreferencesKey("large_rate")
        val periodDays = intPreferencesKey("period_days")
        val roundUp = booleanPreferencesKey("round_up")
        val penalty = longPreferencesKey("penalty")
        val dueDays = intPreferencesKey("due_days")
        val remindersEnabled = booleanPreferencesKey("reminders_enabled")
        val reminderHour = intPreferencesKey("reminder_hour")
        val reminderMinute = intPreferencesKey("reminder_minute")
        val remindDaysBefore = intPreferencesKey("remind_days_before")
        val remindedDay = longPreferencesKey("reminded_day")
        val lock = booleanPreferencesKey("lock")
        val lenderName = stringPreferencesKey("lender_name")
        val lenderPhone = stringPreferencesKey("lender_phone")
        val onboarded = booleanPreferencesKey("onboarded")
        val askAfterChanges = booleanPreferencesKey("ask_after_changes")
        val autoSms = booleanPreferencesKey("auto_sms")
        val autoSmsReminders = booleanPreferencesKey("auto_sms_reminders")
        val theme = stringPreferencesKey("theme")
        val aiProvider = stringPreferencesKey("ai_provider")
        val aiLocalUrl = stringPreferencesKey("ai_local_url")
        val aiLocalModel = stringPreferencesKey("ai_local_model")
        val aiCloudModel = stringPreferencesKey("ai_cloud_model")
        val aiCloudKey = stringPreferencesKey("ai_cloud_key")
    }

    val settings: Flow<AppSettings> = combine(context.dataStore.data, context.secretStore.data) { p, secret ->
        val d = InterestPolicy()
        AppSettings(
            policy = InterestPolicy(
                threshold = p[K.threshold] ?: d.threshold,
                smallLoanFlatPerDay = p[K.smallFlat] ?: d.smallLoanFlatPerDay,
                smallLoanRate = p[K.smallRate] ?: d.smallLoanRate,
                largeLoanRate = p[K.largeRate] ?: d.largeLoanRate,
                periodDays = p[K.periodDays] ?: d.periodDays,
                roundUpPeriods = p[K.roundUp] ?: d.roundUpPeriods,
                defaultPenaltyPerDay = p[K.penalty] ?: d.defaultPenaltyPerDay,
                defaultDueDays = p[K.dueDays] ?: d.defaultDueDays,
            ),
            remindersEnabled = p[K.remindersEnabled] ?: true,
            reminderHour = p[K.reminderHour] ?: 9,
            reminderMinute = p[K.reminderMinute] ?: 0,
            remindDaysBefore = p[K.remindDaysBefore] ?: 3,
            remindedDay = p[K.remindedDay] ?: -1,
            lockEnabled = p[K.lock] ?: false,
            lenderName = p[K.lenderName] ?: "",
            lenderPhone = p[K.lenderPhone] ?: "",
            onboarded = p[K.onboarded] ?: false,
            askAfterChanges = p[K.askAfterChanges] ?: true,
            autoSms = p[K.autoSms] ?: false,
            autoSmsReminders = p[K.autoSmsReminders] ?: true,
            theme = p[K.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            ai = AiSettings(
                provider = p[K.aiProvider]?.let { runCatching { AiProvider.valueOf(it) }.getOrNull() } ?: AiProvider.OFF,
                localUrl = p[K.aiLocalUrl] ?: "",
                localModel = p[K.aiLocalModel] ?: "",
                cloudModel = p[K.aiCloudModel] ?: AiSettings.DEFAULT_CLOUD_MODEL,
                cloudKey = secret[K.aiCloudKey] ?: "",
            ),
        )
    }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }

    suspend fun setPolicy(p: InterestPolicy) = edit {
        it[K.threshold] = p.threshold
        it[K.smallFlat] = p.smallLoanFlatPerDay
        it[K.smallRate] = p.smallLoanRate
        it[K.largeRate] = p.largeLoanRate
        it[K.periodDays] = p.periodDays
        it[K.roundUp] = p.roundUpPeriods
        it[K.penalty] = p.defaultPenaltyPerDay
        it[K.dueDays] = p.defaultDueDays
    }

    suspend fun setReminders(enabled: Boolean, hour: Int, minute: Int) = edit {
        it[K.remindersEnabled] = enabled; it[K.reminderHour] = hour; it[K.reminderMinute] = minute
    }

    suspend fun setRemindDaysBefore(days: Int) = edit { it[K.remindDaysBefore] = days }
    suspend fun setRemindedDay(day: Long) = edit { it[K.remindedDay] = day }

    suspend fun setUpdates(askAfterChanges: Boolean, autoSms: Boolean, autoSmsReminders: Boolean) = edit {
        it[K.askAfterChanges] = askAfterChanges; it[K.autoSms] = autoSms; it[K.autoSmsReminders] = autoSmsReminders
    }

    suspend fun setLock(enabled: Boolean) = edit { it[K.lock] = enabled }
    suspend fun setLender(name: String, phone: String) = edit { it[K.lenderName] = name; it[K.lenderPhone] = phone }
    suspend fun setOnboarded() = edit { it[K.onboarded] = true }
    suspend fun setTheme(mode: ThemeMode) = edit { it[K.theme] = mode.name }

    suspend fun setAi(ai: AiSettings) {
        edit {
            it[K.aiProvider] = ai.provider.name
            it[K.aiLocalUrl] = ai.localUrl
            it[K.aiLocalModel] = ai.localModel
            it[K.aiCloudModel] = ai.cloudModel
        }
        context.secretStore.edit { it[K.aiCloudKey] = ai.cloudKey }
    }
}
