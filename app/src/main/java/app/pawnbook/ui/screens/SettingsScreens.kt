package app.pawnbook.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.pawnbook.BuildConfig
import app.pawnbook.ai.ChatChunk
import app.pawnbook.ai.ChatMessage
import app.pawnbook.ai.OllamaClient
import app.pawnbook.ai.OllamaProtocol
import app.pawnbook.data.AiProvider
import app.pawnbook.data.AiSettings
import app.pawnbook.data.AppSettings
import app.pawnbook.data.BackupData
import app.pawnbook.data.Borrower
import app.pawnbook.data.LoanView
import app.pawnbook.data.Message
import app.pawnbook.data.MessageStatus
import app.pawnbook.data.ThemeMode
import app.pawnbook.data.seedDemo
import app.pawnbook.domain.InterestEngine
import app.pawnbook.domain.InterestPolicy
import app.pawnbook.notify.Messenger
import app.pawnbook.reminders.Reminders
import app.pawnbook.ui.AppViewModel
import app.pawnbook.ui.components.AppCard
import app.pawnbook.ui.components.Avatar
import app.pawnbook.ui.components.Field
import app.pawnbook.ui.components.NumberField
import app.pawnbook.ui.components.SectionCard
import app.pawnbook.ui.components.SettingRow
import app.pawnbook.ui.components.SettingsGroup
import app.pawnbook.ui.components.SwitchRow
import app.pawnbook.ui.theme.AppTheme
import app.pawnbook.util.Backup
import app.pawnbook.util.CsvExport
import app.pawnbook.util.fmtDay
import app.pawnbook.util.rupees
import app.pawnbook.util.todayDay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate

const val REPO_URL = "https://github.com/KalyanMuppala/pawnbook"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubPage(title: String, onBack: () -> Unit, bottomBar: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = bottomBar,
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            content()
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SaveBar(label: String = "Save", enabled: Boolean = true, onClick: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shadowElevation = 8.dp, modifier = Modifier.imePadding()) {
        Button(
            onClick, enabled = enabled, shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp).height(54.dp),
        ) { Text(label, style = MaterialTheme.typography.titleSmall) }
    }
}

private fun timeLabel(h: Int, m: Int): String = "%d:%02d %s".format(if (h % 12 == 0) 12 else h % 12, m, if (h < 12) "AM" else "PM")

fun rulesSummary(p: InterestPolicy): String =
    "Below ${p.threshold.rupees()}: " + (if (p.smallLoanFlatPerDay) "₹${trim(p.smallLoanRate)}/day" else "₹${trim(p.smallLoanRate)} per ₹100/day") +
        " · Above: ₹${trim(p.largeLoanRate)} per ₹100/${if (p.periodDays == 30) "month" else "${p.periodDays} days"}"

fun aiSummary(ai: AiSettings): String = when (ai.provider) {
    AiProvider.OFF -> "Off — instant answers only"
    AiProvider.LOCAL -> if (ai.ready) "Ollama on your computer · ${ai.localModel}" else "Ollama on your computer · not finished"
    AiProvider.CLOUD -> if (ai.ready) "Ollama Cloud · ${ai.cloudModel}" else "Ollama Cloud · needs an API key"
}

private fun trim(v: Double) = if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(settings: AppSettings, vm: AppViewModel, canAuthenticate: Boolean, loans: List<LoanView>, onBack: () -> Unit, onOpen: (String) -> Unit, onCheckUpdates: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editProfile by remember { mutableStateOf(false) }
    var timeDialog by remember { mutableStateOf(false) }
    var leadDialog by remember { mutableStateOf(false) }
    var themeDialog by remember { mutableStateOf(false) }
    var confirmImport by remember { mutableStateOf<Uri?>(null) }
    var confirmWipe by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            runCatching { Backup.export(context, vm.repo, uri) }
                .onSuccess { vm.snack("Backup saved · $it loans") }
                .onFailure { vm.snack("Backup failed: ${it.message}") }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) confirmImport = uri }

    SubPage("Settings", onBack) {
        AppCard(onClick = { editProfile = true }, padding = PaddingValues(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (settings.lenderName.isBlank()) {
                    app.pawnbook.ui.components.IconTile(Icons.Rounded.Edit, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer, size = 52.dp, iconSize = 24.dp)
                } else Avatar(settings.lenderName, null, 52.dp)
                Column(Modifier.weight(1f)) {
                    Text(settings.lenderName.ifBlank { "Add your name" }, style = MaterialTheme.typography.titleMedium)
                    Text("Signs your receipts and reminders", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Rounded.Edit, "Edit", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        SettingsGroup("Lending") {
            SettingRow(Icons.Rounded.Percent, "Interest rules", rulesSummary(settings.policy), onClick = { onOpen("settings/interest") })
        }
        SettingsGroup("Reminders for you") {
            SwitchRow(
                Icons.Rounded.Alarm, "Remind me who to collect from",
                if (settings.remindersEnabled) "A notification every day at ${timeLabel(settings.reminderHour, settings.reminderMinute)}" else "Off",
                settings.remindersEnabled, { vm.setReminders(it, settings.reminderHour, settings.reminderMinute) },
            )
            if (settings.remindersEnabled) {
                SettingRow(Icons.Rounded.Schedule, "Reminder time", timeLabel(settings.reminderHour, settings.reminderMinute), onClick = { timeDialog = true })
                SettingRow(Icons.Rounded.NotificationsActive, "Remind me before it's due", leadLabel(settings.remindDaysBefore), onClick = { leadDialog = true })
            }
            SettingRow(Icons.Rounded.NotificationsActive, "Show today's reminders now", "Check what the notification looks like", onClick = {
                Reminders.runNow(context)
                vm.snack("Check your notifications")
            })
            if (settings.remindersEnabled && !batteryUnrestricted(context)) {
                SettingRow(
                    Icons.Rounded.Alarm, "Reminders not showing up?",
                    "Some phones stop apps in the background. Tap and choose \"Don't optimise\" / \"No restrictions\" for PawnBook.",
                    onClick = { openBatterySettings(context) },
                )
            }
        }
        SettingsGroup("Messages to borrowers") {
            SettingRow(
                Icons.Rounded.Forum, "Messages to borrowers",
                when {
                    settings.autoSms && Messenger.canAutoSms(context) -> "Automatic SMS is on"
                    settings.askAfterChanges -> "Offer to message after every change"
                    else -> "Off"
                },
                onClick = { onOpen("settings/messages") },
            )
        }
        SettingsGroup("Ask PawnBook") {
            SettingRow(Icons.Rounded.AutoAwesome, "AI assistant", aiSummary(settings.ai), onClick = { onOpen("settings/ai") })
        }
        SettingsGroup("Appearance & security") {
            SettingRow(Icons.Rounded.Palette, "Theme", when (settings.theme) { ThemeMode.SYSTEM -> "Same as phone"; ThemeMode.LIGHT -> "Light"; ThemeMode.DARK -> "Dark" }, onClick = { themeDialog = true })
            SwitchRow(
                Icons.Rounded.Lock, "App lock",
                if (canAuthenticate) "Fingerprint, face or screen lock · hidden in recent apps" else "Set a screen lock on this phone first",
                settings.lockEnabled, { vm.setLock(it) }, enabled = canAuthenticate,
            )
        }
        SettingsGroup("Your data") {
            SettingRow(Icons.Rounded.UploadFile, "Import old records", "From Excel, PDF, photos, Word or ZIP", onClick = { onOpen("import") })
            SettingRow(Icons.Rounded.CloudUpload, "Save a backup", "Loans, people and photos in one file", onClick = { exportLauncher.launch("PawnBook-backup-${LocalDate.now()}.zip") })
            SettingRow(Icons.Rounded.Restore, "Restore from a backup", "Replaces everything on this phone", onClick = {
                importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
            })
            SettingRow(Icons.Rounded.TableView, "Export to a spreadsheet", "CSV for Excel or Google Sheets", onClick = { CsvExport.share(context, loans) })
        }
        SettingsGroup("About") {
            if (app.pawnbook.update.Updater.available) {
                SettingRow(Icons.Rounded.SystemUpdate, "Check for updates", "Download and install the newest version", onClick = onCheckUpdates)
            }
            SettingRow(Icons.Rounded.Info, "About PawnBook", "Version ${BuildConfig.VERSION_NAME}", onClick = { onOpen("settings/about") })
        }
        if ((context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            SettingsGroup("Developer (debug build only)") {
                SettingRow(Icons.Rounded.Science, "Load demo data", "Six sample people and loans", tint = MaterialTheme.colorScheme.tertiary, onClick = {
                    scope.launch { vm.repo.seedDemo(); vm.snack("Demo data added") }
                })
                SettingRow(Icons.Rounded.DeleteSweep, "Wipe all data", "Removes every loan and person", tint = MaterialTheme.colorScheme.error, onClick = { confirmWipe = true })
            }
        }
    }

    if (editProfile) {
        var name by remember { mutableStateOf(settings.lenderName) }
        var phone by remember { mutableStateOf(settings.lenderPhone) }
        AlertDialog(
            onDismissRequest = { editProfile = false },
            title = { Text("Your details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(name, { name = it }, "Your name")
                    Field(phone, { phone = it.filter { c -> c.isDigit() || c == '+' || c == ' ' } }, "Your phone (optional)", keyboard = KeyboardType.Phone)
                    Text("Your name signs the messages you send to borrowers.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton({ vm.setLender(name.trim(), phone.trim()); editProfile = false }) { Text("Save") } },
            dismissButton = { TextButton({ editProfile = false }) { Text("Cancel") } },
        )
    }
    if (timeDialog) {
        val st = rememberTimePickerState(settings.reminderHour, settings.reminderMinute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { timeDialog = false },
            title = { Text("Remind me at") },
            text = { TimePicker(st) },
            confirmButton = { TextButton({ vm.setReminders(true, st.hour, st.minute); timeDialog = false }) { Text("Set") } },
            dismissButton = { TextButton({ timeDialog = false }) { Text("Cancel") } },
        )
    }
    if (leadDialog) {
        AlertDialog(
            onDismissRequest = { leadDialog = false },
            title = { Text("Remind me before it's due") },
            text = {
                Column {
                    listOf(0, 1, 2, 3, 5, 7).forEach { d ->
                        Row(
                            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { vm.setRemindDaysBefore(d); leadDialog = false }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.RadioButton(settings.remindDaysBefore == d, { vm.setRemindDaysBefore(d); leadDialog = false })
                            Text(leadLabel(d))
                        }
                    }
                    Text("You're also reminded on the due date and every day while it's overdue.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton({ leadDialog = false }) { Text("Close") } },
        )
    }
    if (themeDialog) {
        AlertDialog(
            onDismissRequest = { themeDialog = false },
            title = { Text("Theme") },
            text = {
                Column {
                    listOf(ThemeMode.SYSTEM to "Same as phone", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark").forEach { (mode, label) ->
                        Row(
                            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { vm.setTheme(mode); themeDialog = false }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(settings.theme == mode, { vm.setTheme(mode); themeDialog = false })
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { TextButton({ themeDialog = false }) { Text("Done") } },
        )
    }
    confirmImport?.let { uri ->
        app.pawnbook.ui.components.ConfirmDialog(
            "Replace all data?", "Restoring replaces every loan and person on this phone with what's in the backup.",
            "Restore", {
                scope.launch {
                    runCatching { Backup.import(context, vm.repo, uri) }
                        .onSuccess { vm.snack("Restored $it loans") }
                        .onFailure { vm.snack("Restore failed: ${it.message}") }
                }
            }, { confirmImport = null }, destructive = true,
        )
    }
    if (confirmWipe) {
        app.pawnbook.ui.components.ConfirmDialog(
            "Wipe all data?", "Every loan, person and message on this phone will be deleted.", "Wipe", {
                scope.launch { vm.repo.replaceAll(BackupData(borrowers = emptyList(), loans = emptyList(), collaterals = emptyList(), events = emptyList())); vm.snack("All data wiped") }
            }, { confirmWipe = false }, destructive = true,
        )
    }
}

@Composable
fun InterestRulesScreen(settings: AppSettings, vm: AppViewModel, onBack: () -> Unit) {
    val p = settings.policy
    var threshold by remember { mutableStateOf(p.threshold.toString()) }
    var smallFlat by remember { mutableStateOf(p.smallLoanFlatPerDay) }
    var smallRate by remember { mutableStateOf(trim(p.smallLoanRate)) }
    var largeRate by remember { mutableStateOf(trim(p.largeLoanRate)) }
    var periodDays by remember { mutableStateOf(p.periodDays.toString()) }
    var roundUp by remember { mutableStateOf(p.roundUpPeriods) }
    var penalty by remember { mutableStateOf(if (p.defaultPenaltyPerDay > 0) p.defaultPenaltyPerDay.toString() else "") }
    var dueDays by remember { mutableStateOf(p.defaultDueDays.toString()) }

    val thr = threshold.toLongOrNull() ?: 0L
    val draft = InterestPolicy(
        threshold = thr, smallLoanFlatPerDay = smallFlat, smallLoanRate = smallRate.toDoubleOrNull() ?: 0.0,
        largeLoanRate = largeRate.toDoubleOrNull() ?: 0.0, periodDays = periodDays.toIntOrNull() ?: 0, roundUpPeriods = roundUp,
        defaultPenaltyPerDay = penalty.toLongOrNull() ?: 0L, defaultDueDays = (dueDays.toIntOrNull() ?: 30).coerceAtLeast(1),
    )
    val valid = thr > 0 && draft.smallLoanRate > 0 && draft.largeLoanRate > 0 && draft.periodDays > 0
    val today = todayDay()

    SubPage("Interest rules", onBack, bottomBar = {
        SaveBar(enabled = valid) { vm.savePolicy(draft); vm.snack("Interest rules saved — they apply to new loans"); onBack() }
    }) {
        Text(
            "PawnBook picks the rate for each new loan from these rules. You can still set a different rate on any single loan. Loans you've already given keep their rate.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SectionCard("Small loans") {
            NumberField(threshold, { threshold = it }, "Loans below this amount are “small”")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!smallFlat, { smallFlat = false }, label = { Text("₹ per ₹100 per day") })
                FilterChip(smallFlat, { smallFlat = true }, label = { Text("Flat ₹ per day") })
            }
            NumberField(smallRate, { smallRate = it }, if (smallFlat) "₹ per day" else "₹ per ₹100, per day", decimal = true)
            if (valid) {
                val ex = (thr / 2).coerceAtLeast(100)
                val q = InterestEngine.quote(draft, ex, 10, today)
                Example("${ex.rupees()} for 10 days → ${q.interestDue.rupees()} interest")
            }
        }
        SectionCard("Larger loans (${thr.rupees()} and above)") {
            NumberField(largeRate, { largeRate = it }, "₹ per ₹100, per period", decimal = true)
            NumberField(periodDays, { periodDays = it }, "Period length in days", prefix = null, supporting = "30 = one month")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Charge a full period for part of one", style = MaterialTheme.typography.titleSmall)
                    Text("Repaid on day 5 of a month → still pays the month", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(roundUp, { roundUp = it })
            }
            if (valid) {
                val ex = maxOf(5000L, thr)
                val q1 = InterestEngine.quote(draft, ex, draft.periodDays, today)
                val q2 = InterestEngine.quote(draft, ex, draft.periodDays + 5, today)
                Example("${ex.rupees()} for ${draft.periodDays} days → ${q1.interestDue.rupees()} · for ${draft.periodDays + 5} days → ${q2.interestDue.rupees()}")
            }
        }
        SectionCard("Defaults for new loans") {
            NumberField(penalty, { penalty = it }, "Late charge per day after the due date", supporting = "Leave empty for none")
            NumberField(dueDays, { dueDays = it }, "Usual loan length (days)", prefix = null)
        }
    }
}

@Composable
private fun Example(text: String) {
    Text(
        text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 12.dp, vertical = 10.dp),
    )
}

@Composable
fun MessagesSettingsScreen(settings: AppSettings, messages: List<Message>, borrowers: List<Borrower>, vm: AppViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.setUpdates(settings.askAfterChanges, true, settings.autoSmsReminders)
        else vm.snack("PawnBook needs the SMS permission to text automatically")
    }
    val canSms = Messenger.canAutoSms(context)
    val autoOn = settings.autoSms && canSms
    val names = borrowers.associate { it.id to it.name }

    SubPage("Messages to borrowers", onBack) {
        Text(
            "Send a receipt when you give money, record a payment, extend a due date or settle a loan — and remind people before their due date.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SettingsGroup("After every change") {
            SwitchRow(
                Icons.Rounded.Forum, "Offer to message the borrower", "Opens a ready-made message for WhatsApp, SMS or email",
                settings.askAfterChanges, { vm.setUpdates(it, settings.autoSms, settings.autoSmsReminders) },
            )
        }
        if (Messenger.autoSmsAvailable) {
            SettingsGroup("Automatic SMS") {
                SwitchRow(
                    Icons.Rounded.Sms, "Text updates automatically", "Sent from your SIM — normal SMS charges apply",
                    autoOn, { on ->
                        if (!on) vm.setUpdates(settings.askAfterChanges, false, settings.autoSmsReminders)
                        else if (canSms) vm.setUpdates(settings.askAfterChanges, true, settings.autoSmsReminders)
                        else permission.launch(Manifest.permission.SEND_SMS)
                    },
                )
                SwitchRow(
                    Icons.Rounded.Alarm, "Also text due-date reminders", "3 days before, on the day, then every 3 days while overdue",
                    settings.autoSmsReminders, { vm.setUpdates(settings.askAfterChanges, settings.autoSms, it) }, enabled = autoOn,
                )
            }
            Text(
                "Only people with updates turned on get messages. Each automatic SMS waits ${Messenger.UNDO_SECONDS} seconds so you can stop it. WhatsApp and email can't be sent automatically — Android only lets apps open them with the message filled in.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                "Messages open in WhatsApp, SMS or email with everything filled in — you just tap send. (Android doesn't let apps send WhatsApp or email by themselves.)",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (messages.isNotEmpty()) {
            SettingsGroup("Recent messages") {
                messages.take(15).forEach { m ->
                    val (icon, tint) = when (m.status) {
                        MessageStatus.FAILED -> Icons.Rounded.ErrorOutline to AppTheme.extra.danger
                        MessageStatus.QUEUED -> Icons.Rounded.Schedule to MaterialTheme.colorScheme.onSurfaceVariant
                        MessageStatus.CANCELLED -> Icons.Rounded.ErrorOutline to MaterialTheme.colorScheme.onSurfaceVariant
                        else -> Icons.Rounded.CheckCircle to AppTheme.extra.success
                    }
                    SettingRow(
                        icon, names[m.borrowerId] ?: "Someone",
                        "${m.kind.name.lowercase().replace('_', ' ').replaceFirstChar(Char::uppercase)} · ${m.channel.label()} · ${m.status.name.lowercase()} · ${m.day.fmtDay()}" +
                            (m.error?.let { " — $it" } ?: ""),
                        tint = tint, trailing = null,
                    )
                }
            }
        }
    }
}

private sealed interface TestState {
    data class Working(val text: String) : TestState
    data class Ok(val text: String) : TestState
    data class Failed(val text: String) : TestState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSettingsScreen(settings: AppSettings, vm: AppViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ai = settings.ai
    var provider by remember { mutableStateOf(ai.provider) }
    var localUrl by remember { mutableStateOf(ai.localUrl) }
    var localModel by remember { mutableStateOf(ai.localModel) }
    var cloudKey by remember { mutableStateOf(ai.cloudKey) }
    var cloudModel by remember { mutableStateOf(ai.cloudModel) }
    var showKey by remember { mutableStateOf(false) }
    var models by remember(provider) { mutableStateOf<List<String>>(emptyList()) }
    var test by remember(provider) { mutableStateOf<TestState?>(null) }
    var help by remember { mutableStateOf(ai.localUrl.isBlank()) }

    val url = if (provider == AiProvider.CLOUD) AiSettings.CLOUD_URL else OllamaProtocol.normalizeUrl(localUrl)
    val key = if (provider == AiProvider.CLOUD) cloudKey.trim().ifBlank { null } else null
    val model = if (provider == AiProvider.CLOUD) cloudModel else localModel

    fun loadModels() = scope.launch {
        if (url.isBlank()) return@launch
        test = TestState.Working("Looking for models…")
        runCatching { OllamaClient(url, key).models() }
            .onSuccess { list ->
                models = list
                if (provider == AiProvider.CLOUD) {
                    if (cloudModel !in list) cloudModel = list.firstOrNull { it == AiSettings.DEFAULT_CLOUD_MODEL } ?: list.firstOrNull().orEmpty()
                } else if (localModel !in list) {
                    localModel = list.firstOrNull { m -> listOf("qwen3", "gemma", "llama3", "mistral").any { m.startsWith(it) } } ?: list.firstOrNull().orEmpty()
                }
                test = if (list.isEmpty()) TestState.Failed("Connected, but no models are installed. Run “ollama pull qwen3:4b” on the computer.")
                else TestState.Ok("Connected · ${list.size} model${if (list.size == 1) "" else "s"} available")
            }
            .onFailure { test = TestState.Failed(it.message ?: "Couldn't connect") }
    }

    fun runTest() = scope.launch {
        test = TestState.Working("Asking ${model}…")
        val started = System.currentTimeMillis()
        try {
            val client = OllamaClient(url, key)
            val caps = runCatching { client.capabilities(model) }.getOrDefault(emptySet())
            val think = when {
                "thinking" !in caps -> null
                model.startsWith("gpt-oss") -> JsonPrimitive("low")
                else -> JsonPrimitive(false)
            }
            // Same context size as real questions, so the model is loaded once and stays ready.
            val req = OllamaProtocol.chatRequest(model, listOf(ChatMessage("user", "Reply with just the word OK.")), null, think, if (provider == AiProvider.LOCAL) 8192 else null)
            var reply = ""
            client.chat(req).collect { if (it is ChatChunk.Content) reply += it.text }
            val secs = (System.currentTimeMillis() - started) / 100 / 10.0
            test = TestState.Ok(
                "Working · replied in $secs s" +
                    if ("tools" in caps || caps.isEmpty()) "" else " · this model can't use the calculator, so date-based amounts may be less precise",
            )
        } catch (e: Exception) {
            test = TestState.Failed(e.message ?: "Something went wrong")
        }
    }

    LaunchedEffect(provider) { if (provider == AiProvider.CLOUD || (provider == AiProvider.LOCAL && localUrl.isNotBlank())) loadModels() }

    SubPage("AI assistant", onBack, bottomBar = {
        SaveBar(enabled = provider == AiProvider.OFF || model.isNotBlank()) {
            vm.setAi(
                AiSettings(
                    provider = provider, localUrl = OllamaProtocol.normalizeUrl(localUrl), localModel = localModel,
                    cloudModel = cloudModel, cloudKey = cloudKey.trim(),
                ),
            )
            vm.snack(if (provider == AiProvider.OFF) "AI turned off" else "AI assistant saved")
            onBack()
        }
    }) {
        Text(
            "Ask questions like “How much will Mohan owe on Friday?” or “Who should I follow up with?”. Answers come from your PawnBook data, and the amounts are worked out by the app itself.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ProviderOption(provider == AiProvider.LOCAL, "Ollama on a computer", "Free and private. Works while your phone and computer are on the same Wi-Fi or hotspot.") { provider = AiProvider.LOCAL }
            ProviderOption(provider == AiProvider.CLOUD, "Ollama Cloud", "Works anywhere, fast and smart. Pay per use — about a paisa or two per question.") { provider = AiProvider.CLOUD }
            ProviderOption(provider == AiProvider.OFF, "Off", "Only the instant answers (who's overdue, earnings, devices…). They always work, even offline.") { provider = AiProvider.OFF }
        }

        when (provider) {
            AiProvider.LOCAL -> SectionCard("Your computer") {
                Field(localUrl, { localUrl = it.trim() }, "Computer's address", placeholder = "192.168.1.10", keyboard = KeyboardType.Uri, supporting = "IP address shown in your Wi-Fi settings; port 11434 is added for you")
                OutlinedButton({ loadModels() }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(50), enabled = localUrl.isNotBlank()) { Text("Connect") }
                ModelPicker(model, models, { localModel = it })
                Text(
                    if (help) "Hide setup steps" else "How do I set this up?",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { help = !help }.padding(vertical = 4.dp),
                )
                if (help) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Step("1", "Install Ollama from ollama.com on your laptop or desktop.")
                        Step("2", "Download a model in Terminal: ollama pull qwen3:4b (fast), or ollama pull gemma4:12b (smarter).")
                        Step("3", "Let your phone reach it. On a Mac run: launchctl setenv OLLAMA_HOST 0.0.0.0:11434 — on Windows add the environment variable OLLAMA_HOST = 0.0.0.0:11434. Then restart Ollama.")
                        Step("4", "Connect the phone to the same Wi-Fi (or the computer to your phone's hotspot) and type the computer's IP address above.")
                    }
                }
            }
            AiProvider.CLOUD -> SectionCard("Ollama Cloud") {
                OutlinedTextField(
                    cloudKey, { cloudKey = it.trim() }, label = { Text("API key") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { IconButton({ showKey = !showKey }) { Icon(if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (showKey) "Hide key" else "Show key") } },
                    shape = MaterialTheme.shapes.medium,
                )
                Text(
                    "Get a key at ollama.com → Settings → API keys. Add a little credit there; each question costs a fraction of a rupee.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton({ Messenger.launch(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://ollama.com/settings/keys"))) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(50)) {
                    Text("Open ollama.com")
                }
                ModelPicker(model, models, { cloudModel = it })
            }
            AiProvider.OFF -> Unit
        }

        if (provider != AiProvider.OFF) {
            Button({ runTest() }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(50), enabled = model.isNotBlank() && (provider == AiProvider.LOCAL || cloudKey.isNotBlank()) && test !is TestState.Working) {
                Text("Test it")
            }
            test?.let { TestResult(it) }
        }

        AppCard {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.PrivacyTip, null, tint = MaterialTheme.colorScheme.primary)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("What the AI sees", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Names, hostel and branch, amounts, dates and device names — only when you ask a question. Never phone numbers, emails, IMEI or serial numbers, roll numbers, guardian details or photos." +
                            if (provider == AiProvider.CLOUD) " Ollama says it doesn't store or train on what you send." else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderOption(selected: Boolean, title: String, subtitle: String, onClick: () -> Unit) {
    val border = if (selected) MaterialTheme.colorScheme.primary else AppTheme.extra.cardBorder
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(if (selected) 2.dp else 1.dp, border, MaterialTheme.shapes.large)
            .clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        RadioButton(selected, onClick)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Step(n: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            n, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 8.dp, vertical = 2.dp),
        )
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelPicker(model: String, models: List<String>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(open, { open = it && models.isNotEmpty() }) {
        OutlinedTextField(
            value = model, onValueChange = onPick, label = { Text("Model") }, singleLine = true,
            trailingIcon = { if (models.isNotEmpty()) ExposedDropdownMenuDefaults.TrailingIcon(open) },
            supportingText = { Text(if (models.isEmpty()) "Connect to see the available models" else "${models.size} available") },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable), shape = MaterialTheme.shapes.medium,
        )
        ExposedDropdownMenu(open, { open = false }, modifier = Modifier.heightIn(max = 320.dp)) {
            models.forEach { m -> DropdownMenuItem(text = { Text(m) }, onClick = { onPick(m); open = false }) }
        }
    }
}

@Composable
private fun TestResult(state: TestState) {
    val x = AppTheme.extra
    val (text, color, bg) = when (state) {
        is TestState.Working -> Triple(state.text, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainer)
        is TestState.Ok -> Triple(state.text, x.success, x.successContainer)
        is TestState.Failed -> Triple(state.text, x.danger, x.dangerContainer)
    }
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(bg).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (state) {
            is TestState.Working -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            is TestState.Ok -> Icon(Icons.Rounded.CheckCircle, null, tint = color, modifier = Modifier.size(20.dp))
            is TestState.Failed -> Icon(Icons.Rounded.ErrorOutline, null, tint = color, modifier = Modifier.size(20.dp))
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var licence by remember { mutableStateOf<String?>(null) }
    fun open(url: String) = Messenger.launch(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    SubPage("About", onBack) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(app.pawnbook.R.mipmap.ic_launcher),
                contentDescription = null, modifier = Modifier.size(84.dp).clip(RoundedCornerShape(24.dp)),
            )
            Spacer(Modifier.height(6.dp))
            Text("PawnBook", style = MaterialTheme.typography.headlineSmall)
            Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AppCard {
            Text(
                "A private ledger for money you lend against a device. Your records stay on this phone — there's no account and no server. The AI assistant only connects when you ask it something.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        SettingsGroup("More") {
            SettingRow(Icons.Rounded.Code, "Source code & updates", "github.com/KalyanMuppala/pawnbook", onClick = { open(REPO_URL) })
            SettingRow(Icons.Rounded.PrivacyTip, "Privacy policy", null, onClick = { open("$REPO_URL/blob/main/PRIVACY.md") })
            SettingRow(Icons.Rounded.Gavel, "Open-source licences", "Plus Jakarta Sans font (SIL OFL 1.1)", onClick = {
                licence = runCatching { context.assets.open("licenses/plus_jakarta_sans_OFL.txt").bufferedReader().use { it.readText() } }.getOrNull()
            })
        }
        Text(
            "Rules on interest and on keeping items as security differ by state. PawnBook is a record-keeping tool, not legal advice. Keep your dealings fair and respectful.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    licence?.let { text ->
        AlertDialog(
            onDismissRequest = { licence = null },
            title = { Text("Plus Jakarta Sans") },
            text = { Text(text, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton({ licence = null }) { Text("Close") } },
        )
    }
}

private fun leadLabel(d: Int) = when (d) {
    0 -> "Only on the due date"
    1 -> "1 day before"
    else -> "$d days before"
}

private fun batteryUnrestricted(context: android.content.Context): Boolean =
    context.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

/** Opens the phone's battery settings list (no special permission needed for this one). */
private fun openBatterySettings(context: android.content.Context) {
    val intents = listOf(
        android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}")),
    )
    for (i in intents) if (runCatching { context.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
}
