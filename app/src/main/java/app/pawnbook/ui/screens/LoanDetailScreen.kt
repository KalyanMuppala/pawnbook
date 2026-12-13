package app.pawnbook.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.AssignmentReturn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.pawnbook.data.EventType
import app.pawnbook.data.LoanEvent
import app.pawnbook.data.LoanStatus
import app.pawnbook.data.LoanView
import app.pawnbook.domain.DisplayStatus
import app.pawnbook.domain.InterestEngine
import app.pawnbook.ui.AppViewModel
import app.pawnbook.ui.components.Avatar
import app.pawnbook.ui.components.ConfirmDialog
import app.pawnbook.ui.components.DateField
import app.pawnbook.ui.components.EmptyState
import app.pawnbook.ui.components.Field
import app.pawnbook.ui.components.KeyValue
import app.pawnbook.ui.components.NumberField
import app.pawnbook.ui.components.SectionCard
import app.pawnbook.ui.components.StatusChip
import app.pawnbook.util.PdfSlip
import app.pawnbook.util.Tone
import app.pawnbook.util.fmtDay
import app.pawnbook.util.openDialer
import app.pawnbook.util.openSms
import app.pawnbook.util.openWhatsApp
import app.pawnbook.util.photoFile
import app.pawnbook.util.reminderMessage
import app.pawnbook.util.relativeDue
import app.pawnbook.util.rupees
import app.pawnbook.util.todayDay
import coil.compose.AsyncImage

private sealed interface Sheet {
    data object None : Sheet
    data object Payment : Sheet
    data object TopUp : Sheet
    data object Extend : Sheet
    data object Settle : Sheet
    data object Remind : Sheet
    data object Note : Sheet
    data object Default : Sheet
    data object Delete : Sheet
    data class DeleteEvent(val e: LoanEvent) : Sheet
    data class Photo(val name: String) : Sheet
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanDetailScreen(
    view: LoanView?, vm: AppViewModel, lenderName: String,
    onBack: () -> Unit, onOpenBorrower: (Long) -> Unit,
) {
    val context = LocalContext.current
    var sheet by remember { mutableStateOf<Sheet>(Sheet.None) }
    var menu by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(view?.let { "Loan #${it.loan.id}" } ?: "") },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                actions = {
                    if (view != null) {
                        IconButton({ PdfSlip.share(context, view, lenderName) }) { Icon(Icons.Rounded.PictureAsPdf, "Share slip") }
                        Box {
                            IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem(text = { Text("Add note") }, onClick = { menu = false; sheet = Sheet.Note })
                                if (view.loan.status == LoanStatus.ACTIVE)
                                    DropdownMenuItem(text = { Text("Mark as defaulted") }, onClick = { menu = false; sheet = Sheet.Default })
                                if (view.loan.status != LoanStatus.ACTIVE)
                                    DropdownMenuItem(text = { Text("Reopen loan") }, onClick = { menu = false; vm.reopen(view.loan, todayDay()) })
                                DropdownMenuItem(text = { Text("Delete loan", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; sheet = Sheet.Delete })
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (view != null && view.deviceHeld) {
                androidx.compose.material3.Surface(tonalElevation = 3.dp) {
                    Button(
                        onClick = { sheet = Sheet.Settle },
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(52.dp),
                    ) {
                        Icon(Icons.Rounded.AssignmentReturn, null)
                        Spacer(Modifier.size(8.dp))
                        Text(if (view.collateral != null) "Settle & return device" else "Settle & close", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        },
    ) { pad ->
        if (view == null) {
            EmptyState(Icons.Rounded.History, "Loan not found", "It may have been deleted.", Modifier.padding(pad))
            return@Scaffold
        }
        val s = view.summary
        val loan = view.loan
        val b = view.borrower

        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ---- Header / hero ----
            SectionCard {
                Row(Modifier.clickable { onOpenBorrower(b.id) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(b.name, b.photo, 52.dp)
                    Column(Modifier.weight(1f)) {
                        Text(b.name, style = MaterialTheme.typography.titleLarge)
                        Text(
                            listOf(b.hostel, b.room.takeIf { it.isNotBlank() }?.let { "Room $it" }, b.phone).filterNotNull().filter { it.isNotBlank() }.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StatusChip(s.status)
                }
                if (s.status != DisplayStatus.CLOSED) {
                    Column {
                        Text(
                            if (s.status == DisplayStatus.OVERDUE) "To collect today • ${relativeDue(s.daysToDue)}" else "To collect today",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (s.status == DisplayStatus.OVERDUE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(s.totalDue.rupees(), style = MaterialTheme.typography.displaySmall)
                    }
                    KeyValue("Principal outstanding", s.principalOutstanding.rupees())
                    val interestLabel = if (loan.interestMode == app.pawnbook.data.InterestMode.PERIOD_PER_100 && loan.roundUpPeriods) {
                        val n = maxOf(1, kotlin.math.ceil(s.daysElapsed.toDouble() / loan.periodDays).toInt())
                        "Interest ($n ${if (loan.periodDays == 30) "month" else "period"}${if (n > 1) "s" else ""})"
                    } else "Interest (${maxOf(1, s.daysElapsed)} day${if (s.daysElapsed > 1) "s" else ""})"
                    KeyValue(interestLabel, (s.interestDue - s.penalty).coerceAtLeast(0).rupees())
                    if (s.penalty > 0) KeyValue("Late charges", s.penalty.rupees(), valueColor = MaterialTheme.colorScheme.error)
                    if (s.totalPaid > 0) KeyValue("Already paid", s.totalPaid.rupees())
                } else {
                    Text("Settled ${(loan.closedDay ?: loan.dueDay).fmtDay()}", style = MaterialTheme.typography.titleMedium)
                    KeyValue("Total lent", s.totalLent.rupees())
                    KeyValue("Total received", s.totalPaid.rupees())
                    KeyValue("Interest earned", s.interestPaid.rupees(), bold = true, valueColor = MaterialTheme.colorScheme.primary)
                }
            }

            // ---- Actions ----
            if (view.deviceHeld) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton({ sheet = Sheet.Payment }, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Rounded.Payments, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Payment")
                    }
                    FilledTonalButton({ sheet = Sheet.TopUp }, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Top-up")
                    }
                    FilledTonalButton({ sheet = Sheet.Extend }, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Rounded.Event, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Extend")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ openDialer(context, b.phone) }, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Rounded.Call, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Call")
                    }
                    OutlinedButton({ sheet = Sheet.Remind }, Modifier.weight(2f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Rounded.NotificationsActive, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Send reminder")
                    }
                }
            }

            // ---- Terms ----
            SectionCard("Terms") {
                KeyValue("Given on", loan.startDay.fmtDay())
                KeyValue("Due on", loan.dueDay.fmtDay(), bold = true)
                KeyValue("Interest", InterestEngine.describeRate(loan))
                if (loan.penaltyPerDay > 0) KeyValue("Late charge", "${loan.penaltyPerDay.rupees()} / day")
                if (s.totalLent != loan.principal) KeyValue("Original amount", loan.principal.rupees())
                KeyValue("Total lent", s.totalLent.rupees())
                if (loan.notes.isNotBlank()) KeyValue("Notes", loan.notes)
            }

            // ---- Device ----
            view.collateral?.let { c ->
                SectionCard("Device held", trailing = { Icon(Icons.Rounded.Inventory2, null, tint = MaterialTheme.colorScheme.primary) }) {
                    Text(c.title, style = MaterialTheme.typography.titleMedium)
                    if (c.category.isNotBlank()) KeyValue("Type", c.category + if (c.color.isNotBlank()) " • ${c.color}" else "")
                    if (c.imei.isNotBlank()) KeyValue("IMEI", c.imei)
                    if (c.serial.isNotBlank()) KeyValue("Serial", c.serial)
                    if (c.condition.isNotBlank()) KeyValue("Condition", c.condition)
                    if (c.accessories.isNotBlank()) KeyValue("Accessories", c.accessories)
                    if (c.estimatedValue > 0) KeyValue("Estimated value", c.estimatedValue.rupees())
                    if (c.storageLocation.isNotBlank()) KeyValue("Stored at", c.storageLocation)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(c.accountSignedOut, { vm.updateCollateral(c.copy(accountSignedOut = !c.accountSignedOut)) }, label = { Text("Account signed out") })
                        FilterChip(c.simRemoved, { vm.updateCollateral(c.copy(simRemoved = !c.simRemoved)) }, label = { Text("SIM removed") })
                    }
                    if (c.photoList.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(c.photoList) { p ->
                                AsyncImage(
                                    model = photoFile(context, p), contentDescription = "Device photo", contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(92.dp).clip(MaterialTheme.shapes.medium).clickable { sheet = Sheet.Photo(p) },
                                )
                            }
                        }
                    }
                }
            }

            // ---- Timeline ----
            SectionCard("History") {
                val items = (view.events + LoanEvent(id = -1, loanId = loan.id, type = EventType.NOTE, day = loan.startDay, note = "Loan given • ${loan.principal.rupees()}", amount = 0))
                    .sortedWith(compareByDescending<LoanEvent> { it.day }.thenByDescending { it.id })
                items.forEach { e ->
                    TimelineRow(e, canDelete = e.id > 0 && e.type in listOf(EventType.PAYMENT, EventType.TOPUP, EventType.NOTE)) { sheet = Sheet.DeleteEvent(e) }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        // ---- Dialogs ----
        when (val sh = sheet) {
            Sheet.None -> Unit
            Sheet.Payment -> EntryDialog(
                title = "Record payment", confirm = "Save", amountLabel = "Amount received",
                hint = "Goes to interest first (${s.interestDue.rupees()} due), then principal.",
                onDismiss = { sheet = Sheet.None },
            ) { amt, day, note -> vm.recordPayment(loan.id, amt, day, note) }

            Sheet.TopUp -> EntryDialog(
                title = "Lend more", confirm = "Add", amountLabel = "Additional amount",
                hint = "Increases the principal from this date.",
                onDismiss = { sheet = Sheet.None },
            ) { amt, day, note -> vm.topUp(loan.id, amt, day, note) }

            Sheet.Extend -> ExtendDialog(loan.dueDay, { sheet = Sheet.None }) { newDue, note -> vm.extend(loan, newDue, todayDay(), note) }

            Sheet.Settle -> EntryDialog(
                title = if (view.collateral != null) "Settle & return device" else "Settle & close",
                confirm = "Close loan", amountLabel = "Amount received now", initialAmount = s.totalDue,
                allowZero = true,
                hint = if (view.collateral != null) "Total due today is ${s.totalDue.rupees()}. Confirm you've handed back ${view.collateral.title} with its accessories." else "Total due today is ${s.totalDue.rupees()}.",
                warnIfBelow = s.totalDue,
                onDismiss = { sheet = Sheet.None },
            ) { amt, day, note -> vm.settle(view, amt, day, note); onBack() }

            Sheet.Remind -> ReminderDialog(view, lenderName) { sheet = Sheet.None }

            Sheet.Note -> EntryDialog(
                title = "Add note", confirm = "Save", amountLabel = null, onDismiss = { sheet = Sheet.None },
            ) { _, day, note -> if (note.isNotBlank()) vm.addNote(loan.id, day, note) }

            Sheet.Default -> ConfirmDialog(
                "Mark as defaulted?", "Use this when the borrower is not going to repay. Interest keeps accruing and you can reopen it later.",
                "Mark defaulted", { vm.markDefaulted(loan, todayDay(), "Marked as defaulted") }, { sheet = Sheet.None }, destructive = true,
            )

            Sheet.Delete -> ConfirmDialog(
                "Delete this loan?", "The loan, its device record and all history will be permanently removed. This can't be undone.",
                "Delete", { vm.deleteLoan(loan); onBack() }, { sheet = Sheet.None }, destructive = true,
            )

            is Sheet.DeleteEvent -> ConfirmDialog(
                "Remove this entry?", "${sh.e.type.label()} ${if (sh.e.amount > 0) sh.e.amount.rupees() else ""} on ${sh.e.day.fmtDay()} will be removed and the balance recalculated.",
                "Remove", { vm.deleteEvent(sh.e) }, { sheet = Sheet.None }, destructive = true,
            )

            is Sheet.Photo -> Dialog(onDismissRequest = { sheet = Sheet.None }) {
                AsyncImage(
                    model = photoFile(context, sh.name), contentDescription = null, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable { sheet = Sheet.None },
                )
            }
        }
    }
}

private fun EventType.label() = when (this) {
    EventType.PAYMENT -> "Payment"; EventType.TOPUP -> "Top-up"; EventType.EXTENSION -> "Extension"
    EventType.DEVICE_RETURNED -> "Device returned"; EventType.CLOSED -> "Closed"; EventType.DEFAULTED -> "Defaulted"; EventType.NOTE -> "Note"
}

@Composable
private fun TimelineRow(e: LoanEvent, canDelete: Boolean, onDelete: () -> Unit) {
    val (icon, tint) = when (e.type) {
        EventType.PAYMENT -> Icons.Rounded.Payments to MaterialTheme.colorScheme.primary
        EventType.TOPUP -> Icons.Rounded.Add to MaterialTheme.colorScheme.tertiary
        EventType.EXTENSION -> Icons.Rounded.Event to MaterialTheme.colorScheme.secondary
        EventType.DEVICE_RETURNED -> Icons.Rounded.AssignmentReturn to MaterialTheme.colorScheme.primary
        EventType.CLOSED -> Icons.Rounded.CheckCircle to MaterialTheme.colorScheme.primary
        EventType.DEFAULTED -> Icons.Rounded.Close to MaterialTheme.colorScheme.error
        EventType.NOTE -> Icons.Rounded.NoteAlt to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(tint.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f)) {
            val title = when (e.type) {
                EventType.PAYMENT -> "Payment received"
                EventType.TOPUP -> "Lent more"
                EventType.EXTENSION -> "Due date extended to ${e.newDueDay?.fmtDay()}"
                EventType.NOTE -> e.note.ifBlank { "Note" }
                else -> e.note.ifBlank { e.type.label() }
            }
            Text(title, style = MaterialTheme.typography.bodyMedium)
            val sub = buildString {
                append(e.day.fmtDay())
                if (e.note.isNotBlank() && e.type in listOf(EventType.PAYMENT, EventType.TOPUP, EventType.EXTENSION)) append(" • ${e.note}")
            }
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (e.amount > 0) Text((if (e.type == EventType.PAYMENT) "+" else "") + e.amount.rupees(), style = MaterialTheme.typography.titleSmall, color = tint, fontWeight = FontWeight.SemiBold)
        if (canDelete) IconButton(onDelete, Modifier.size(32.dp)) { Icon(Icons.Rounded.Delete, "Remove", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun EntryDialog(
    title: String, confirm: String, amountLabel: String?, onDismiss: () -> Unit,
    hint: String? = null, initialAmount: Long = 0, allowZero: Boolean = false, warnIfBelow: Long? = null,
    onSave: (amount: Long, day: Long, note: String) -> Unit,
) {
    var amount by remember { mutableStateOf(if (initialAmount > 0) initialAmount.toString() else "") }
    var day by remember { mutableStateOf(todayDay()) }
    var note by remember { mutableStateOf("") }
    val value = amount.toLongOrNull() ?: 0L
    val valid = if (amountLabel == null) note.isNotBlank() else (value > 0 || (allowZero && amount.isNotEmpty()))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (amountLabel != null) NumberField(amount, { amount = it }, amountLabel)
                if (warnIfBelow != null && amount.isNotEmpty() && value < warnIfBelow) {
                    Text("Less than the ${warnIfBelow.rupees()} due. The loan will still close — use this only if you've agreed to waive the rest.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                if (amountLabel != null) DateField("Date", day, { day = it })
                Field(note, { note = it }, if (amountLabel == null) "Note" else "Note (optional)", singleLine = amountLabel != null, minLines = if (amountLabel == null) 3 else 1)
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onSave(value, if (amountLabel == null) todayDay() else day, note.trim()); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ExtendDialog(currentDue: Long, onDismiss: () -> Unit, onSave: (Long, String) -> Unit) {
    var due by remember { mutableStateOf(maxOf(currentDue, todayDay()) + 7) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Extend due date") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Currently due ${currentDue.fmtDay()}. Interest continues to accrue.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7, 15, 30).forEach { d ->
                        FilterChip(false, { due = maxOf(currentDue, todayDay()) + d }, label = { Text("+$d d") })
                    }
                }
                DateField("New due date", due, { due = it })
                Field(note, { note = it }, "Reason (optional)")
            }
        },
        confirmButton = { TextButton(onClick = { onSave(due, note.trim()); onDismiss() }) { Text("Extend") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ReminderDialog(view: LoanView, lender: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var tone by remember { mutableStateOf(if (view.summary.status == DisplayStatus.OVERDUE) Tone.FIRM else Tone.FRIENDLY) }
    var text by remember(tone) { mutableStateOf(reminderMessage(view, tone, lender)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remind ${view.borrower.name.substringBefore(' ')}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tone.entries.forEach { t -> FilterChip(tone == t, { tone = t }, label = { Text(t.label) }) }
                }
                Field(text, { text = it }, "Message", singleLine = false, minLines = 5)
            }
        },
        confirmButton = {
            TextButton({ openWhatsApp(context, view.borrower.phone, text); onDismiss() }) {
                Icon(Icons.Rounded.Chat, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("WhatsApp")
            }
        },
        dismissButton = {
            Row {
                TextButton({ openSms(context, view.borrower.phone, text); onDismiss() }) {
                    Icon(Icons.AutoMirrored.Rounded.Message, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("SMS")
                }
                TextButton(onDismiss) { Text("Cancel") }
            }
        },
    )
}
