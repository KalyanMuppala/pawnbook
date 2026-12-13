package app.pawnbook.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.pawnbook.domain.InterestPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

data class AppSettings(
    val policy: InterestPolicy = InterestPolicy(),
    val remindersEnabled: Boolean = true,
    val reminderHour: Int = 9,
    val reminderMinute: Int = 0,
    val lockEnabled: Boolean = false,
    val lenderName: String = "",
    val lenderPhone: String = "",
    val onboarded: Boolean = false,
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
        val lock = booleanPreferencesKey("lock")
        val lenderName = stringPreferencesKey("lender_name")
        val lenderPhone = stringPreferencesKey("lender_phone")
        val onboarded = booleanPreferencesKey("onboarded")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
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
            lockEnabled = p[K.lock] ?: false,
            lenderName = p[K.lenderName] ?: "",
            lenderPhone = p[K.lenderPhone] ?: "",
            onboarded = p[K.onboarded] ?: false,
        )
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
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

    suspend fun setLock(enabled: Boolean) = edit { it[K.lock] = enabled }
    suspend fun setLender(name: String, phone: String) = edit { it[K.lenderName] = name; it[K.lenderPhone] = phone }
    suspend fun setOnboarded() = edit { it[K.onboarded] = true }
}
