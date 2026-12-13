package app.pawnbook.importer

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pawnbook.ui.components.AppCard
import app.pawnbook.ui.components.DateField
import app.pawnbook.ui.components.Field
import app.pawnbook.ui.components.NumberField
import app.pawnbook.ui.components.appear
import app.pawnbook.ui.theme.AppTheme
import app.pawnbook.util.fmtDay
import app.pawnbook.util.rupees
import app.pawnbook.util.todayDay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(vm: ImportViewModel, aiReady: Boolean, onBack: () -> Unit, onFinished: () -> Unit, onRestore: () -> Unit) {
    val ui by vm.ui.collectAsState()
    var paste by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<DraftLoan?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.readFiles(it) }
    val ready = ui.drafts.count { it.include && it.importable }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Import old records") },
                navigationIcon = { IconButton({ vm.reset(); onBack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (ui.stage == ImportStage.REVIEW && ui.drafts.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shadowElevation = 8.dp) {
                    Button(
                        { vm.save { } }, enabled = ready > 0, shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(54.dp),
                    ) { Text(if (ready > 0) "Import $ready loan${if (ready == 1) "" else "s"}" else "Add a name and amount to import", style = MaterialTheme.typography.titleSmall) }
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (ui.stage) {
                ImportStage.PICK -> Pick(aiReady, onFiles = { picker.launch(arrayOf("*/*")) }, onPaste = { paste = true })
                ImportStage.READING, ImportStage.SAVING -> Working(ui.step)
                ImportStage.REVIEW -> Review(ui, onEdit = { editing = it }, onToggle = { vm.update(it.copy(include = !it.include)) }, onAdd = vm::add, onRetry = vm::reset, onRestore = onRestore)
                ImportStage.DONE -> Done(ui.saved) { vm.reset(); onFinished() }
            }
        }
    }

    if (paste) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { paste = false },
            title = { Text("Paste your notes") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("One loan per line works best, e.g. “Ravi 9876543210 5000 given 12 Nov due 12 Dec iPhone 11”.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Field(text, { text = it }, "Notes", singleLine = false, minLines = 6)
                }
            },
            confirmButton = { TextButton({ paste = false; vm.readText(text) }, enabled = text.isNotBlank()) { Text("Read") } },
            dismissButton = { TextButton({ paste = false }) { Text("Cancel") } },
        )
    }
    editing?.let { d -> EditDraft(d, onDismiss = { editing = null }, onSave = { vm.update(it); editing = null }, onDelete = { vm.remove(d); editing = null }) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Pick(aiReady: Boolean, onFiles: () -> Unit, onPaste: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(AppTheme.extra.heroTop, AppTheme.extra.heroBottom))).padding(22.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("📂", fontSize = 40.sp)
                Text("Bring your old loans in", color = Color.White, style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Pick a spreadsheet, PDF, photo of your notebook, Word file or a ZIP of them. PawnBook reads it on your phone, shows what it found, and you fill in anything missing.",
                    color = Color.White.copy(alpha = 0.88f), style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("📊 Excel / CSV", "📄 PDF", "📸 Photo", "📝 Word / text", "🗜️ ZIP").forEach {
                Text(it, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }
        Button(onFiles, Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(50)) {
            Icon(Icons.Rounded.UploadFile, null); Spacer(Modifier.size(8.dp)); Text("Choose files", style = MaterialTheme.typography.titleSmall)
        }
        OutlinedButton(onPaste, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(50)) {
            Icon(Icons.Rounded.ContentPaste, null); Spacer(Modifier.size(8.dp)); Text("Paste notes instead")
        }
        Text(
            if (aiReady) "✨ AI is on, so messy or handwritten notes are understood too."
            else "Tip: turn on the AI assistant (Settings) and PawnBook can understand messy or handwritten notes too. Tables work either way.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Working(step: String) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(Modifier.size(52.dp), strokeWidth = 5.dp)
        Spacer(Modifier.height(18.dp))
        Text(step, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Review(ui: ImportUi, onEdit: (DraftLoan) -> Unit, onToggle: (DraftLoan) -> Unit, onAdd: () -> Unit, onRetry: () -> Unit, onRestore: () -> Unit) {
    val x = AppTheme.extra
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (ui.drafts.isEmpty()) "Nothing found yet" else "Found ${ui.drafts.size} loan${if (ui.drafts.size == 1) "" else "s"} 🎯",
                    style = MaterialTheme.typography.headlineSmall,
                )
                val needs = ui.drafts.count { it.missing.isNotEmpty() }
                if (ui.drafts.isNotEmpty()) Text(
                    (if (needs > 0) "$needs need a detail or two — tap to fill in. " else "Everything looks complete. ") +
                        "Missing dates default to today and your usual loan length." + if (ui.usedAi) " Read with AI — double-check the amounts." else "",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ui.error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = x.danger) }
                if (ui.foundBackup) {
                    AppCard(onClick = onRestore) {
                        Text("That's a PawnBook backup", style = MaterialTheme.typography.titleSmall)
                        Text("Use Settings → Restore from a backup to bring it back exactly, photos included.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        itemsIndexed(ui.drafts, key = { _, d -> d.key }) { i, d ->
            AppCard(onClick = { onEdit(d) }, padding = PaddingValues(14.dp), modifier = Modifier.appear(i)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(d.include, { onToggle(d) })
                    Column(Modifier.weight(1f)) {
                        Text(d.name.ifBlank { "Name missing" }, style = MaterialTheme.typography.titleMedium, color = if (d.name.isBlank()) x.danger else MaterialTheme.colorScheme.onSurface)
                        Text(
                            listOfNotNull(
                                d.startDay?.let { "given ${it.fmtDay()}" }, d.dueDay?.let { "due ${it.fmtDay()}" },
                                d.device.takeIf { it.isNotBlank() }, if (d.closed) "settled" else null,
                            ).joinToString(" · ").ifBlank { d.source },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(d.amount?.rupees() ?: "₹ ?", style = MaterialTheme.typography.titleMedium, color = if (d.amount == null) x.danger else MaterialTheme.colorScheme.onSurface)
                        if (d.paid > 0) Text("paid ${d.paid.rupees()}", style = MaterialTheme.typography.bodySmall, color = x.success)
                    }
                    Icon(Icons.Rounded.Edit, "Edit", Modifier.padding(start = 8.dp).size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (d.missing.isNotEmpty()) {
                    FlowRow(Modifier.padding(start = 48.dp, top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        d.missing.forEach { m ->
                            val must = m == "name" || m == "amount"
                            Text(
                                "${if (must) "Needs" else "No"} $m", style = MaterialTheme.typography.labelSmall,
                                color = if (must) x.danger else x.warning,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (must) x.dangerContainer else x.warningContainer).padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onAdd, Modifier.weight(1f), shape = RoundedCornerShape(50)) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.size(6.dp)); Text("Add one") }
                OutlinedButton(onRetry, Modifier.weight(1f), shape = RoundedCornerShape(50)) { Icon(Icons.Rounded.FileOpen, null); Spacer(Modifier.size(6.dp)); Text("Other file") }
            }
        }
    }
}

@Composable
private fun Done(saved: Int, onFinish: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(110.dp).clip(CircleShape).background(Brush.linearGradient(listOf(AppTheme.extra.heroTop, AppTheme.extra.heroBottom))), contentAlignment = Alignment.Center) {
            Text("🎉", fontSize = 52.sp)
        }
        Spacer(Modifier.height(20.dp))
        Text("$saved loan${if (saved == 1) "" else "s"} imported", style = MaterialTheme.typography.headlineSmall)
        Text("Interest is worked out with your rules from the dates in your records.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(onFinish, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().height(54.dp)) { Text("See my loans") }
    }
}

@Composable
private fun EditDraft(d: DraftLoan, onDismiss: () -> Unit, onSave: (DraftLoan) -> Unit, onDelete: () -> Unit) {
    var name by remember { mutableStateOf(d.name) }
    var phone by remember { mutableStateOf(d.phone) }
    var amount by remember { mutableStateOf(d.amount?.toString().orEmpty()) }
    var paid by remember { mutableStateOf(if (d.paid > 0) d.paid.toString() else "") }
    var start by remember { mutableStateOf(d.startDay ?: todayDay()) }
    var due by remember { mutableStateOf(d.dueDay ?: (d.startDay ?: todayDay()) + 30) }
    var hasDue by remember { mutableStateOf(d.dueDay != null) }
    var device by remember { mutableStateOf(d.device) }
    var closed by remember { mutableStateOf(d.closed) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (d.name.isBlank()) "Loan details" else d.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(name, { name = it }, "Name")
                Field(phone, { phone = it.filter { c -> c.isDigit() || c == '+' } }, "Phone (optional)", keyboard = androidx.compose.ui.text.input.KeyboardType.Phone)
                NumberField(amount, { amount = it }, "Amount lent")
                DateField("Given on", start, { start = it; if (!hasDue) due = it + 30 })
                DateField("Due on", due, { due = it; hasDue = true })
                NumberField(paid, { paid = it }, "Already paid (optional)")
                Field(device, { device = it }, "Device held (optional)")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Already settled", Modifier.weight(1f))
                    Switch(closed, { closed = it })
                }
                if (d.notes.isNotBlank()) Text("From the file: ${d.notes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton({
                onSave(d.copy(name = name.trim(), phone = phone, amount = amount.toLongOrNull(), startDay = start, dueDay = due, paid = paid.toLongOrNull() ?: 0, device = device.trim(), closed = closed))
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                IconButton(onDelete) { Icon(Icons.Rounded.Delete, "Remove", tint = AppTheme.extra.danger) }
                TextButton(onDismiss) { Text("Cancel") }
            }
        },
    )
}
