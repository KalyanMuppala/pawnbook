package app.pawnbook

import android.app.Application
import android.content.Context
import app.pawnbook.data.AppDatabase
import app.pawnbook.data.Repository
import app.pawnbook.data.SettingsStore
import app.pawnbook.reminders.Reminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Hand-rolled service locator: tiny app, no need for a DI framework. */
class AppContainer(context: Context) {
    val database: AppDatabase = AppDatabase.create(context)
    val repository = Repository(database)
    val settings = SettingsStore(context)
}

class PawnBookApp : Application() {
    lateinit var container: AppContainer
        private set
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Reminders.createChannels(this)
        scope.launch {
            val s = container.settings.settings.first()
            Reminders.schedule(this@PawnBookApp, s.remindersEnabled, s.reminderHour, s.reminderMinute)
        }
    }
}
