package app.pawnbook.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.pawnbook.data.AppSettings
import app.pawnbook.data.seedDemo
import app.pawnbook.domain.InterestPolicy
import app.pawnbook.reminders.Reminders
import app.pawnbook.ui.AppViewModel
import app.pawnbook.ui.components.Field
import app.pawnbook.ui.components.NumberField
import app.pawnbook.ui.components.SectionCard
import app.pawnbook.util.Backup
import app.pawnbook.util.rupees
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(settings: AppSettings, vm: AppViewModel, canAuthenticate: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = settings.policy

    // Local editable copy of the interest rules; saved with the button.
    var threshold by remember(p) { mutableStateOf(p.threshold.toString()) }
    var smallFlat by remember(p) { mutableStateOf(p.smallLoanFlatPerDay) }
    var smallRate by remember(p) { mutableStateOf(p.smallLoanRate.trimmed()) }
    var largeRate by remember(p) { mutableStateOf(p.largeLoanRate.trimmed()) }
    var periodDays by remember(p) { mutableStateOf(p.periodDays.toString()) }
    var roundUp by remember(p) { mutableStateOf(p.roundUpPeriods) }
    var penalty by remember(p) { mutableStateOf(if (p.defaultPenaltyPerDay > 0) p.defaultPenaltyPerDay.toString() else "") }
    var dueDays by remember(p) { mutableStateOf(p.defaultDueDays.toString()) }
    var lender by remember(settings.lenderName) { mutableStateOf(settings.lenderName) }
    var timeDialog by remember { mutableStateOf(false) }

    val thr = threshold.toLongOrNull() ?: 0L
    val sRate = smallRate.toDoubleOrNull() ?: 0.0
    val lRate = largeRate.toDoubleOrNull() ?: 0.0

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            runCatching { Backup.export(context, vm.repo, uri) }
                .onSuccess { Toast.makeText(context, "Backup saved ($it loans)", Toast.LENGTH_LONG).show() }
                .onFailure { Toast.makeText(context, "Backup failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }
    var confirmImport by remember { mutableStateOf<android.net.Uri?>(null) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) confirmImport = uri }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 12.dp))

        SectionCard("You") {
            Field(lender, { lender = it }, "Your name (signs reminder messages)")
            OutlinedButton({ vm.setLender(lender.trim(), settings.lenderPhone) }, Modifier.fillMaxWidth()) { Text("Save name") }
        }

        SectionCard("Interest rules") {
            Text(
                "Used to pick the rate automatically for each new loan. You can still override it on any single loan.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            NumberField(threshold, { threshold = it }, "Loans below this amount are “small”")
            Text("Small loans (below ${thr.rupees()})", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!smallFlat, { smallFlat = false }, label = { Text("₹ per ₹100 / day") })
                FilterChip(smallFlat, { smallFlat = true }, label = { Text("Flat ₹ / day") })
            }
            NumberField(smallRate, { smallRate = it }, if (smallFlat) "₹ per day" else "₹ per ₹100, per day", decimal = true)
            Text("Larger loans (${thr.rupees()} and above)", style = MaterialTheme.typography.titleSmall)
            NumberField(largeRate, { largeRate = it }, "₹ per ₹100, per period", decimal = true)
            NumberField(periodDays, { periodDays = it }, "Period length in days (30 = monthly)", prefix = null)
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Charge a full period for a part-period")
                    Text("Repay on day 5 of a month → still pays the whole month", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(roundUp, { roundUp = it })
            }
            NumberField(penalty, { penalty = it }, "Default late charge per day (optional)")
            NumberField(dueDays, { dueDays = it }, "Default loan duration (days)", prefix = null)

            if (thr > 0 && lRate > 0) {
                val ex = 5000L
                Text(
                    "Example: ${ex.rupees()} for one ${if (periodDays == "30") "month" else "period"} → ${(ex * lRate / 100).toLong().rupees()} interest.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                )
            }
            Button(
                enabled = thr > 0 && sRate > 0 && lRate > 0 && (periodDays.toIntOrNull() ?: 0) > 0,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    vm.savePolicy(
                        InterestPolicy(
                            threshold = thr, smallLoanFlatPerDay = smallFlat, smallLoanRate = sRate, largeLoanRate = lRate,
                            periodDays = periodDays.toInt(), roundUpPeriods = roundUp,
                            defaultPenaltyPerDay = penalty.toLongOrNull() ?: 0L, defaultDueDays = (dueDays.toIntOrNull() ?: 30).coerceAtLeast(1),
                        ),
                    )
                    Toast.makeText(context, "Interest rules saved — applies to new loans", Toast.LENGTH_SHORT).show()
                },
            ) { Text("Save interest rules") }
            Text("Existing loans keep the rate they were created with.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        SectionCard("Reminders") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Daily due-date reminders")
                    Text("3 days before, on the day, and every day while overdue", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(settings.remindersEnabled, { vm.setReminders(it, settings.reminderHour, settings.reminderMinute) })
            }
            if (settings.remindersEnabled) {
                OutlinedButton({ timeDialog = true }, Modifier.fillMaxWidth()) {
                    Text("Remind me at %02d:%02d".format(settings.reminderHour, settings.reminderMinute))
                }
                TextButton({ Reminders.runNow(context) }) {
                    Icon(Icons.Rounded.NotificationsActive, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Send a test reminder now")
                }
            }
        }

        SectionCard("Privacy") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("App lock")
                    Text(
                        if (canAuthenticate) "Ask for fingerprint / face / screen lock when opening. Also hides the app in recent apps." else "Set up a screen lock on this phone to use this.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(settings.lockEnabled, { vm.setLock(it) }, enabled = canAuthenticate)
            }
        }

        SectionCard("Backup & restore") {
            Text(
                "Everything lives only on this phone. Save a backup file (loans, borrowers and photos) somewhere safe — Google Drive, WhatsApp to yourself, etc. " +
                    "Android also backs the data up to your Google account automatically if that's enabled.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button({ exportLauncher.launch("PawnBook-backup-${LocalDate.now()}.zip") }, Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.FileUpload, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)); Text("Save backup")
            }
            OutlinedButton({ importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }, Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.FileDownload, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)); Text("Restore from backup")
            }
        }

        val debuggable = (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (debuggable) {
            SectionCard("Developer (debug build only)") {
                Text("Fill the app with sample borrowers and loans to explore every screen.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button({ scope.launch { vm.repo.seedDemo(); Toast.makeText(context, "Demo data added", Toast.LENGTH_SHORT).show() } }, Modifier.fillMaxWidth()) { Text("Load demo data") }
                OutlinedButton({
                    scope.launch {
                        vm.repo.replaceAll(app.pawnbook.data.BackupData(borrowers = emptyList(), loans = emptyList(), collaterals = emptyList(), events = emptyList()))
                        Toast.makeText(context, "All data wiped", Toast.LENGTH_SHORT).show()
                    }
                }, Modifier.fillMaxWidth()) { Text("Wipe all data") }
            }
        }

        SectionCard("About") {
            Text("PawnBook 1.0", style = MaterialTheme.typography.titleSmall)
            Text(
                "A private ledger for lending against a device. Interest rules and legal limits on lending differ by state — check what applies to you, and keep dealings fair and respectful.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(24.dp))
    }

    if (timeDialog) {
        val st = rememberTimePickerState(settings.reminderHour, settings.reminderMinute, is24Hour = false)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { timeDialog = false },
            title = { Text("Reminder time") },
            text = { TimePicker(st) },
            confirmButton = { TextButton({ vm.setReminders(true, st.hour, st.minute); timeDialog = false }) { Text("Set") } },
            dismissButton = { TextButton({ timeDialog = false }) { Text("Cancel") } },
        )
    }

    confirmImport?.let { uri ->
        app.pawnbook.ui.components.ConfirmDialog(
            "Replace all data?", "Restoring replaces every loan and borrower currently on this phone with the contents of the backup.",
            "Restore", {
                scope.launch {
                    runCatching { Backup.import(context, vm.repo, uri) }
                        .onSuccess { Toast.makeText(context, "Restored $it loans", Toast.LENGTH_LONG).show() }
                        .onFailure { Toast.makeText(context, "Restore failed: ${it.message}", Toast.LENGTH_LONG).show() }
                }
            }, { confirmImport = null }, destructive = true,
        )
    }
}

private fun Double.trimmed(): String = if (this == toLong().toDouble()) toLong().toString() else toString()
