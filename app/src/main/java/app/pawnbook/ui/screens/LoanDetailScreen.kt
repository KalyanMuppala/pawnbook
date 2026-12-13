package app.pawnbook.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.AssignmentReturn
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.pawnbook.data.Channel
import app.pawnbook.data.Collateral
import app.pawnbook.data.EventType
import app.pawnbook.data.InterestMode
import app.pawnbook.data.Loan
import app.pawnbook.data.LoanEvent
import app.pawnbook.data.LoanStatus
import app.pawnbook.data.LoanView
import app.pawnbook.data.Message
import app.pawnbook.data.MessageKind
import app.pawnbook.data.MessageStatus
import app.pawnbook.domain.DisplayStatus
import app.pawnbook.domain.InterestEngine
import app.pawnbook.domain.PaymentAllocation
import app.pawnbook.notify.Messenger
import app.pawnbook.ui.AppViewModel
import app.pawnbook.ui.NotifyRequest
import app.pawnbook.ui.components.AnimatedMoney
import app.pawnbook.ui.components.AppCard
import app.pawnbook.ui.components.Avatar
import app.pawnbook.ui.components.ConfirmDialog
import app.pawnbook.ui.components.DateField
import app.pawnbook.ui.components.EmptyState
import app.pawnbook.ui.components.Field
import app.pawnbook.ui.components.Figure
import app.pawnbook.ui.components.IconTile
import app.pawnbook.ui.components.KeyValue
import app.pawnbook.ui.components.NumberField
import app.pawnbook.ui.components.ProgressTrack
import app.pawnbook.ui.components.SectionCard
import app.pawnbook.ui.components.StatusPill
import app.pawnbook.ui.components.bouncy
import app.pawnbook.ui.components.deviceIcon
import app.pawnbook.ui.components.rememberConfirmHaptic
import app.pawnbook.ui.theme.AppTheme
import app.pawnbook.ui.theme.style
import app.pawnbook.util.PdfSlip
import app.pawnbook.util.fmtDay
import app.pawnbook.util.photoFile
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
    data object Note : Sheet
    data object Default : Sheet
    data object Delete : Sheet
    data class DeleteEvent(val e: LoanEvent) : Sheet
    data class Photo(val name: String) : Sheet
    data class ShowMessage(val m: Message) : Sheet
    data object EditPrincipal : Sheet
    data object EditTerms : Sheet
    data class Adjust(val type: EventType) : Sheet
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanDetailScreen(
    view: LoanView?, vm: AppViewModel, lenderName: String,
    onBack: () -> Unit, onOpenBorrower: (Long) -> Unit, onMessage: (NotifyRequest) -> Unit,
) {
    val context = LocalContext.current
    var sheet by remember { mutableStateOf<Sheet>(Sheet.None) }
    var menu by remember { mutableStateOf(false) }
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(view?.let { "Loan #${it.loan.id}" } ?: "") },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                scrollBehavior = scroll,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                actions = {
                    if (view != null) {
                        IconButton({ PdfSlip.share(context, view, lenderName) }) { Icon(Icons.Rounded.PictureAsPdf, "Share loan slip") }
                        Box {
                            IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Message ${view.borrower.firstName}") }, leadingIcon = { Icon(Icons.Rounded.Chat, null) },
                                    onClick = { menu = false; onMessage(NotifyRequest(MessageKind.REMINDER, view.loan.id, 0, todayDay(), "Message ${view.borrower.firstName}")) },
                                )
                                DropdownMenuItem(text = { Text("Add note") }, leadingIcon = { Icon(Icons.Rounded.NoteAlt, null) }, onClick = { menu = false; sheet = Sheet.Note })
                                if (view.loan.status == LoanStatus.ACTIVE) {
                                    DropdownMenuItem(text = { Text("Mark as defaulted") }, leadingIcon = { Icon(Icons.Rounded.Close, null) }, onClick = { menu = false; sheet = Sheet.Default })
                                } else {
                                    DropdownMenuItem(text = { Text("Reopen loan") }, leadingIcon = { Icon(Icons.Rounded.History, null) }, onClick = { menu = false; vm.reopen(view.loan, todayDay()) })
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Delete loan", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = { menu = false; sheet = Sheet.Delete },
                                )
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (view != null && view.outstanding) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shadowElevation = 8.dp) {
                    Button(
                        onClick = { sheet = Sheet.Settle },
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp).height(54.dp),
                        shape = RoundedCornerShape(50),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.AssignmentReturn, null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (view.collateral != null) "Settle & return ${view.collateral.shortTitle}" else "Settle & close",
                            style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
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
            Spacer(Modifier.height(2.dp))
            SummaryCard(
                view, onOpenBorrower = { onOpenBorrower(b.id) }, onCall = { Messenger.launch(context, Messenger.dialIntent(b.phone)) },
                onEdit = { sheet = it },
            )

            if (view.outstanding) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    ActionButton(Icons.Rounded.Payments, "Payment", MaterialTheme.colorScheme.primary) { sheet = Sheet.Payment }
                    ActionButton(Icons.Rounded.NotificationsActive, "Remind", MaterialTheme.colorScheme.secondary) {
                        onMessage(NotifyRequest(MessageKind.REMINDER, loan.id, 0, todayDay(), "Remind ${b.firstName}"))
                    }
                    ActionButton(Icons.Rounded.Add, "Lend more", AppTheme.extra.info) { sheet = Sheet.TopUp }
                    ActionButton(Icons.Rounded.Event, "Extend", MaterialTheme.colorScheme.tertiary) { sheet = Sheet.Extend }
                }
            }

            SectionCard("Terms", trailing = {
                if (loan.status != LoanStatus.CLOSED) {
                    TextButton({ sheet = Sheet.EditTerms }) { Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Edit") }
                }
            }) {
                KeyValue("Given on", loan.startDay.fmtDay())
                KeyValue("Due on", loan.dueDay.fmtDay(), bold = true)
                KeyValue("Interest", InterestEngine.describeRate(loan))
                if (loan.penaltyPerDay > 0) KeyValue("Late charge", "${loan.penaltyPerDay.rupees()} / day after due date")
                if (s.totalLent != loan.principal) KeyValue("First amount", loan.principal.rupees())
                KeyValue("Total lent", s.totalLent.rupees())
                if (view.outstanding && loan.dueDay > todayDay()) {
                    KeyValue("If repaid on the due date", InterestEngine.summarize(loan, view.events, loan.dueDay).totalDue.rupees())
                }
                if (loan.notes.isNotBlank()) KeyValue("Notes", loan.notes)
            }

            if (view.collateral != null) DeviceCard(view, onToggle = { vm.updateCollateral(it) }, onPhoto = { sheet = Sheet.Photo(it) })

            TimelineCard(view, onDeleteEvent = { sheet = Sheet.DeleteEvent(it) }, onMessage = { sheet = Sheet.ShowMessage(it) })
            Spacer(Modifier.height(12.dp))
        }

        // ---- Dialogs ----
        when (val sh = sheet) {
            Sheet.None -> Unit
            Sheet.Payment -> PaymentDialog(view, onDismiss = { sheet = Sheet.None }) { amt, day, note -> vm.recordPayment(loan.id, amt, day, note) }
            Sheet.TopUp -> EntryDialog(
                title = "Lend more to ${b.firstName}", confirm = "Add", amountLabel = "Additional amount",
                hint = "Adds to the principal from the date you pick. Interest applies to the new total.",
                onDismiss = { sheet = Sheet.None },
            ) { amt, day, note -> vm.topUp(loan.id, amt, day, note) }
            Sheet.Extend -> ExtendDialog(loan.dueDay, { sheet = Sheet.None }) { newDue, note -> vm.extend(loan, newDue, todayDay(), note) }
            Sheet.Settle -> EntryDialog(
                title = if (view.collateral != null) "Settle & return device" else "Settle & close",
                confirm = "Close loan", amountLabel = "Amount received now", initialAmount = s.totalDue, allowZero = true,
                hint = view.collateral?.let { c ->
                    "${s.totalDue.rupees()} is due today. Hand back the ${c.title}${if (c.accessories.isNotBlank()) " with ${c.accessories}" else ""}."
                } ?: "${s.totalDue.rupees()} is due today.",
                warnIfBelow = s.totalDue,
                onDismiss = { sheet = Sheet.None },
            ) { amt, day, note -> vm.settle(view, amt, day, note) }
            Sheet.Note -> EntryDialog(title = "Add note", confirm = "Save", amountLabel = null, onDismiss = { sheet = Sheet.None }) { _, day, note ->
                if (note.isNotBlank()) vm.addNote(loan.id, day, note)
            }
            Sheet.Default -> ConfirmDialog(
                "Mark as defaulted?", "Use this when ${b.firstName} isn't going to repay. Interest keeps adding up and you can reopen the loan later.",
                "Mark defaulted", { vm.markDefaulted(loan, todayDay(), "Marked as defaulted") }, { sheet = Sheet.None }, destructive = true,
            )
            Sheet.Delete -> ConfirmDialog(
                "Delete this loan?", "The loan, its device record, messages and history will be removed for good.",
                "Delete", { vm.deleteLoan(loan); onBack() }, { sheet = Sheet.None }, destructive = true,
            )
            is Sheet.DeleteEvent -> ConfirmDialog(
                "Remove this entry?",
                "${sh.e.type.label()}${if (sh.e.amount != 0L) " of ${kotlin.math.abs(sh.e.amount).rupees()}" else ""} on ${sh.e.day.fmtDay()} will be removed and the balance recalculated.",
                "Remove", { vm.deleteEvent(sh.e) }, { sheet = Sheet.None }, destructive = true,
            )
            is Sheet.Photo -> Dialog(onDismissRequest = { sheet = Sheet.None }) {
                AsyncImage(
                    model = photoFile(context, sh.name), contentDescription = null, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable { sheet = Sheet.None },
                )
            }
            Sheet.EditPrincipal -> PrincipalDialog(view, { sheet = Sheet.None }) { vm.updateTerms(loan, it) }
            Sheet.EditTerms -> TermsDialog(view, { sheet = Sheet.None }) { vm.updateTerms(loan, it) }
            is Sheet.Adjust -> AdjustDialog(view, sh.type, { sheet = Sheet.None }, onChangeRate = { sheet = Sheet.EditTerms }) { delta, reason ->
                vm.adjustOwed(loan.id, sh.type, delta, reason)
            }
            is Sheet.ShowMessage -> AlertDialog(
                onDismissRequest = { sheet = Sheet.None },
                title = { Text(messageTitle(sh.m)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(sh.m.body, style = MaterialTheme.typography.bodyMedium)
                        sh.m.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    }
                },
                confirmButton = { TextButton({ sheet = Sheet.None }) { Text("Close") } },
            )
        }
    }
}

@Composable
private fun SummaryCard(view: LoanView, onOpenBorrower: () -> Unit, onCall: () -> Unit, onEdit: (Sheet) -> Unit) {
    val s = view.summary
    val b = view.borrower
    val x = AppTheme.extra
    AppCard(padding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable(onClick = onOpenBorrower),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Avatar(b.name, b.photo, 48.dp)
                Column(Modifier.weight(1f)) {
                    Text(b.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(b.hostel, b.room.takeIf { it.isNotBlank() }?.let { "Room $it" }, b.branch).filterNotNull().filter { it.isNotBlank() }
                            .joinToString(" · ").ifBlank { b.phone },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onCall) { Icon(Icons.Rounded.Call, "Call ${b.firstName}", tint = MaterialTheme.colorScheme.primary) }
        }
        Spacer(Modifier.height(16.dp))
        if (s.status != DisplayStatus.CLOSED) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("To collect today", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                StatusPill(s.status, label = statusLabel(view))
            }
            AnimatedMoney(s.totalDue, MaterialTheme.typography.displayMedium, countUp = false)
            Spacer(Modifier.height(10.dp))
            ProgressTrack(s.repaidFraction, color = if (s.totalDue <= 0) x.success else s.status.style().fg, height = 6.dp)
            Spacer(Modifier.height(6.dp))
            Text(
                if (s.totalPaid > 0) "${s.totalPaid.rupees()} paid so far" else "Nothing paid yet",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                EditableFigure("Principal", s.principalOutstanding.rupees(), Modifier.weight(1f)) { onEdit(Sheet.EditPrincipal) }
                EditableFigure("Interest", s.interestOnlyDue.rupees(), Modifier.weight(1f)) { onEdit(Sheet.Adjust(EventType.INTEREST_ADJUST)) }
                if (s.penalty > 0) EditableFigure("Late charges", s.penalty.rupees(), Modifier.weight(1f), valueColor = x.danger) { onEdit(Sheet.Adjust(EventType.LATE_ADJUST)) }
                else EditableFigure("Days so far", "${maxOf(1, s.daysElapsed)}", Modifier.weight(1f)) { onEdit(Sheet.EditTerms) }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Settled ${(view.loan.closedDay ?: view.loan.dueDay).fmtDay()}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                StatusPill(s.status, label = "Settled")
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                Figure("Lent", s.totalLent.rupees(), Modifier.weight(1f))
                Figure("Received", s.totalPaid.rupees(), Modifier.weight(1f))
                Figure("Earned", s.earned.rupees(), Modifier.weight(1f), valueColor = x.success)
            }
        }
    }
}

@Composable
private fun ActionButton(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(
        Modifier.width(80.dp).bouncy(interaction).clip(MaterialTheme.shapes.medium)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(20.dp))
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(color, color.copy(alpha = 0.72f)))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = Color.White)
        }
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun DeviceCard(view: LoanView, onToggle: (Collateral) -> Unit, onPhoto: (String) -> Unit) {
    val c = view.collateral ?: return
    val context = LocalContext.current
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(deviceIcon(c.category), MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer, size = 44.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    if (view.outstanding) "Holding as security" else "Was held as security",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(c.title, style = MaterialTheme.typography.titleMedium)
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            KeyValue("Type", c.category + if (c.color.isNotBlank()) " · ${c.color}" else "")
            if (c.imei.isNotBlank()) KeyValue("IMEI / serial", c.imei)
            if (c.serial.isNotBlank()) KeyValue("Serial", c.serial)
            if (c.condition.isNotBlank()) KeyValue("Condition", c.condition)
            if (c.accessories.isNotBlank()) KeyValue("Accessories", c.accessories)
            if (c.estimatedValue > 0) KeyValue("Estimated value", c.estimatedValue.rupees())
            if (c.storageLocation.isNotBlank()) KeyValue("Kept at", c.storageLocation)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                c.accountSignedOut, { onToggle(c.copy(accountSignedOut = !c.accountSignedOut)) }, label = { Text("Account signed out") },
                leadingIcon = if (c.accountSignedOut) ({ Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp)) }) else null,
            )
            FilterChip(
                c.simRemoved, { onToggle(c.copy(simRemoved = !c.simRemoved)) }, label = { Text("SIM removed") },
                leadingIcon = if (c.simRemoved) ({ Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp)) }) else null,
            )
        }
        if (c.photoList.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(c.photoList) { p ->
                    AsyncImage(
                        model = photoFile(context, p), contentDescription = "Device photo", contentScale = ContentScale.Crop,
                        modifier = Modifier.size(92.dp).clip(MaterialTheme.shapes.medium).clickable { onPhoto(p) },
                    )
                }
            }
        }
    }
}

private sealed interface Entry {
    val day: Long
    val order: Long

    data class Event(val e: LoanEvent, val alloc: PaymentAllocation?) : Entry {
        override val day get() = e.day
        override val order get() = e.createdAt
    }

    data class Msg(val m: Message) : Entry {
        override val day get() = m.day
        override val order get() = m.createdAt
    }

    data class Start(override val day: Long, override val order: Long, val amount: Long) : Entry
}

@Composable
private fun TimelineCard(view: LoanView, onDeleteEvent: (LoanEvent) -> Unit, onMessage: (Message) -> Unit) {
    val allocs = view.summary.allocations.associateBy { it.eventId }
    val entries = (
        view.events.map { Entry.Event(it, allocs[it.id]) } +
            view.messages.map { Entry.Msg(it) } +
            Entry.Start(view.loan.startDay, view.loan.createdAt, view.loan.principal)
        ).sortedWith(compareByDescending<Entry> { it.day }.thenByDescending { it.order })
    AppCard {
        Text("Activity", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp))
        entries.forEachIndexed { i, e ->
            val last = i == entries.lastIndex
            when (e) {
                is Entry.Event -> EventRow(e, last, onDelete = { onDeleteEvent(e.e) })
                is Entry.Msg -> MessageRow(e.m, last) { onMessage(e.m) }
                is Entry.Start -> TimelineRow(Icons.Rounded.Payments, MaterialTheme.colorScheme.onSurfaceVariant, "Loan given · ${e.amount.rupees()}", e.day.fmtDay(), null, last)
            }
        }
    }
}

@Composable
private fun EventRow(entry: Entry.Event, last: Boolean, onDelete: () -> Unit) {
    val e = entry.e
    val x = AppTheme.extra
    val (icon, tint) = when (e.type) {
        EventType.PAYMENT -> Icons.Rounded.Payments to x.success
        EventType.TOPUP -> Icons.Rounded.Add to x.warning
        EventType.EXTENSION -> Icons.Rounded.Event to MaterialTheme.colorScheme.secondary
        EventType.DEVICE_RETURNED -> Icons.AutoMirrored.Rounded.AssignmentReturn to x.success
        EventType.CLOSED -> Icons.Rounded.CheckCircle to x.success
        EventType.DEFAULTED -> Icons.Rounded.Close to x.danger
        EventType.NOTE -> Icons.Rounded.NoteAlt to MaterialTheme.colorScheme.onSurfaceVariant
        EventType.INTEREST_ADJUST, EventType.LATE_ADJUST -> Icons.Rounded.Tune to MaterialTheme.colorScheme.primary
    }
    val title = when (e.type) {
        EventType.PAYMENT -> "Payment received"
        EventType.TOPUP -> "Lent more"
        EventType.EXTENSION -> "Due date moved to ${e.newDueDay?.fmtDay()}"
        EventType.NOTE -> e.note.ifBlank { "Note" }
        EventType.INTEREST_ADJUST, EventType.LATE_ADJUST -> {
            val what = if (e.type == EventType.LATE_ADJUST) "Late charges" else "Interest"
            "$what ${if (e.amount < 0) "reduced" else "increased"} by ${kotlin.math.abs(e.amount).rupees()}"
        }
        else -> e.note.ifBlank { e.type.label() }
    }
    val detail = buildList {
        add(e.day.fmtDay())
        entry.alloc?.let { a ->
            val parts = listOfNotNull(
                a.toLateFee.takeIf { it > 0 }?.let { "${it.rupees()} late" },
                a.toInterest.takeIf { it > 0 }?.let { "${it.rupees()} interest" },
                a.toPrincipal.takeIf { it > 0 }?.let { "${it.rupees()} principal" },
                a.excess.takeIf { it > 0 }?.let { "${it.rupees()} extra" },
            )
            if (parts.isNotEmpty()) add(parts.joinToString(" + "))
        }
        if (e.note.isNotBlank() && e.type in listOf(EventType.PAYMENT, EventType.TOPUP, EventType.EXTENSION, EventType.INTEREST_ADJUST, EventType.LATE_ADJUST)) add(e.note)
    }.joinToString(" · ")
    val adjusted = e.type == EventType.INTEREST_ADJUST || e.type == EventType.LATE_ADJUST
    val amount = if (e.amount > 0 && !adjusted) (if (e.type == EventType.PAYMENT) "+" else "") + e.amount.rupees() else null
    val canDelete = e.type in listOf(EventType.PAYMENT, EventType.TOPUP, EventType.NOTE) || adjusted
    TimelineRow(
        icon, tint, title, detail, amount, last,
        amountColor = if (e.type == EventType.PAYMENT) x.success else MaterialTheme.colorScheme.onSurface,
        onDelete = if (canDelete) onDelete else null,
    )
}

@Composable
private fun MessageRow(m: Message, last: Boolean, onClick: () -> Unit) {
    val x = AppTheme.extra
    val icon = when (m.channel) {
        Channel.WHATSAPP -> Icons.Rounded.Chat
        Channel.SMS -> Icons.Rounded.Sms
        Channel.EMAIL -> Icons.Rounded.Email
        Channel.SHARE -> Icons.Rounded.IosShare
    }
    val (statusIcon, statusText, statusColor) = when (m.status) {
        MessageStatus.QUEUED -> Triple(Icons.Rounded.Schedule, "Sending…", MaterialTheme.colorScheme.onSurfaceVariant)
        MessageStatus.SENT -> Triple(Icons.Rounded.CheckCircle, "Sent", x.success)
        MessageStatus.DELIVERED -> Triple(Icons.Rounded.DoneAll, "Delivered", x.success)
        MessageStatus.FAILED -> Triple(Icons.Rounded.ErrorOutline, "Failed", x.danger)
        MessageStatus.CANCELLED -> Triple(Icons.Rounded.Close, "Not sent", MaterialTheme.colorScheme.onSurfaceVariant)
        MessageStatus.SHARED -> Triple(Icons.AutoMirrored.Rounded.Send, "Opened", MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Box(Modifier.clip(MaterialTheme.shapes.small).clickable(onClick = onClick)) {
        TimelineRow(
            icon, MaterialTheme.colorScheme.secondary, messageTitle(m),
            "${m.day.fmtDay()}${if (m.automatic) " · automatic" else ""}", null, last,
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(statusIcon, null, Modifier.size(15.dp), tint = statusColor)
                    Text(statusText, style = MaterialTheme.typography.labelMedium, color = statusColor, maxLines = 1)
                }
            },
        )
    }
}

private fun messageTitle(m: Message): String {
    val what = when (m.kind) {
        MessageKind.LOAN_CREATED -> "Loan details"
        MessageKind.PAYMENT -> "Payment receipt"
        MessageKind.TOPUP -> "Top-up details"
        MessageKind.EXTENSION -> "New due date"
        MessageKind.SETTLED -> "Settlement note"
        MessageKind.REMINDER -> "Reminder"
    }
    val via = when (m.channel) { Channel.WHATSAPP -> "WhatsApp"; Channel.SMS -> "SMS"; Channel.EMAIL -> "Email"; Channel.SHARE -> "Shared" }
    return "$what · $via"
}

@Composable
private fun TimelineRow(
    icon: ImageVector, tint: Color, title: String, detail: String, amount: String?, last: Boolean,
    amountColor: Color = MaterialTheme.colorScheme.onSurface,
    onDelete: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(tint.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(17.dp))
            }
            if (!last) Box(Modifier.width(2.dp).weight(1f).defaultMinSize(minHeight = 14.dp).background(MaterialTheme.colorScheme.outlineVariant))
        }
        Column(Modifier.weight(1f).padding(top = 5.dp, bottom = if (last) 0.dp else 14.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(top = 5.dp)) {
            if (amount != null) Text(amount, style = MaterialTheme.typography.titleSmall, color = amountColor)
            trailing?.invoke()
        }
        if (onDelete != null) {
            IconButton(onDelete, Modifier.size(32.dp)) { Icon(Icons.Rounded.Delete, "Remove", Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

private fun EventType.label() = when (this) {
    EventType.PAYMENT -> "Payment"; EventType.TOPUP -> "Top-up"; EventType.EXTENSION -> "Extension"
    EventType.DEVICE_RETURNED -> "Device returned"; EventType.CLOSED -> "Closed"; EventType.DEFAULTED -> "Defaulted"; EventType.NOTE -> "Note"
    EventType.INTEREST_ADJUST -> "Interest change"; EventType.LATE_ADJUST -> "Late charge change"
}

/** How a payment of [amount] on [day] would be split, before saving it. */
private fun previewPayment(v: LoanView, amount: Long, day: Long): PaymentAllocation? {
    if (amount <= 0) return null
    val probe = LoanEvent(id = Long.MAX_VALUE, loanId = v.loan.id, type = EventType.PAYMENT, amount = amount, day = day)
    return InterestEngine.summarize(v.loan, v.events + probe, maxOf(day, todayDay())).allocations.firstOrNull { it.eventId == Long.MAX_VALUE }
}

@Composable
private fun PaymentDialog(view: LoanView, onDismiss: () -> Unit, onSave: (Long, Long, String) -> Unit) {
    val s = view.summary
    val haptic = rememberConfirmHaptic()
    var amount by remember { mutableStateOf("") }
    var day by remember { mutableStateOf(todayDay()) }
    var note by remember { mutableStateOf("") }
    val value = amount.toLongOrNull() ?: 0L
    val preview = remember(value, day) { previewPayment(view, value, day) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Payment from ${view.borrower.firstName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(amount, { amount = it }, "Amount received")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (s.interestDue > 0 && s.interestDue < s.totalDue) {
                        SuggestionChip({ amount = s.interestDue.toString() }, label = { Text("${if (s.penalty > 0) "Interest & late" else "Interest only"} ${s.interestDue.rupees()}") })
                    }
                    SuggestionChip({ amount = s.totalDue.toString() }, label = { Text("Full ${s.totalDue.rupees()}") })
                }
                if (preview != null) {
                    val parts = listOfNotNull(
                        preview.toLateFee.takeIf { it > 0 }?.let { "${it.rupees()} late charges" },
                        preview.toInterest.takeIf { it > 0 }?.let { "${it.rupees()} interest" },
                        preview.toPrincipal.takeIf { it > 0 }?.let { "${it.rupees()} principal" },
                    )
                    Text(
                        "Goes to " + parts.joinToString(" + ").ifBlank { "nothing owed" } +
                            (if (preview.excess > 0) ". That's ${preview.excess.rupees()} more than what's owed." else "."),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (preview.excess > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DateField("Date", day, { day = it })
                Field(note, { note = it }, "Note (optional)")
            }
        },
        confirmButton = { TextButton(enabled = value > 0, onClick = { haptic(); onSave(value, day, note.trim()); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun EntryDialog(
    title: String, confirm: String, amountLabel: String?, onDismiss: () -> Unit,
    hint: String? = null, initialAmount: Long = 0, allowZero: Boolean = false, warnIfBelow: Long? = null,
    onSave: (amount: Long, day: Long, note: String) -> Unit,
) {
    val haptic = rememberConfirmHaptic()
    var amount by remember { mutableStateOf(if (initialAmount > 0) initialAmount.toString() else "") }
    var day by remember { mutableStateOf(todayDay()) }
    var note by remember { mutableStateOf("") }
    val value = amount.toLongOrNull() ?: 0L
    val valid = if (amountLabel == null) note.isNotBlank() else (value > 0 || (allowZero && amount.isNotEmpty()))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.imePadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (amountLabel != null) NumberField(amount, { amount = it }, amountLabel)
                if (warnIfBelow != null && amount.isNotEmpty() && value < warnIfBelow) {
                    Text(
                        "That's ${(warnIfBelow - value).rupees()} less than what's due. The loan will still close — only do this if you've agreed to waive the rest.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                    )
                }
                if (amountLabel != null) DateField("Date", day, { day = it })
                Field(note, { note = it }, if (amountLabel == null) "Note" else "Note (optional)", singleLine = amountLabel != null, minLines = if (amountLabel == null) 3 else 1)
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { haptic(); onSave(value, if (amountLabel == null) todayDay() else day, note.trim()); onDismiss() }) { Text(confirm) }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ExtendDialog(currentDue: Long, onDismiss: () -> Unit, onSave: (Long, String) -> Unit) {
    val haptic = rememberConfirmHaptic()
    val base = maxOf(currentDue, todayDay())
    var due by remember { mutableStateOf(base + 7) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Extend due date") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Currently due ${currentDue.fmtDay()} (${relativeDue((currentDue - todayDay()).toInt())}). Interest keeps adding until it's repaid.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7, 15, 30).forEach { d -> FilterChip(due == base + d, { due = base + d }, label = { Text("+$d days") }) }
                }
                DateField("New due date", due, { due = it })
                Field(note, { note = it }, "Reason (optional)")
            }
        },
        confirmButton = { TextButton(onClick = { haptic(); onSave(due, note.trim()); onDismiss() }) { Text("Extend") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/** A summary figure with a small pencil: tap to change it. */
@Composable
private fun EditableFigure(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    Column(modifier.clip(MaterialTheme.shapes.small).clickable(onClickLabel = "Change $label", onClick = onClick).padding(vertical = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Icon(Icons.Rounded.Edit, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Text(value, style = MaterialTheme.typography.titleMedium, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun previewDue(view: LoanView, loan: Loan): Long =
    InterestEngine.summarize(loan, view.events, todayDay()).totalDue

/** "To collect today becomes ₹X (now ₹Y)", shown under every edit before it's saved. */
@Composable
private fun PreviewLine(now: Long, after: Long) {
    if (after == now) return
    Text(
        "To collect today becomes ${after.rupees()} (now ${now.rupees()})",
        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun PrincipalDialog(view: LoanView, onDismiss: () -> Unit, onSave: (Loan) -> Unit) {
    val haptic = rememberConfirmHaptic()
    val loan = view.loan
    var amount by remember { mutableStateOf(loan.principal.toString()) }
    val value = amount.toLongOrNull() ?: 0L
    val topUps = view.summary.totalLent - loan.principal
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change amount lent") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(amount, { amount = it }, "Amount lent on ${loan.startDay.fmtDay()}")
                Text(
                    buildString {
                        append("Use this to correct the amount. Interest is worked out again from the start.")
                        if (topUps > 0) append(" Money you lent later (${topUps.rupees()}) stays as it is.")
                        if (view.summary.totalPaid > 0) append(" Payments already recorded stay too.")
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (value > 0) PreviewLine(view.summary.totalDue, previewDue(view, loan.copy(principal = value)))
            }
        },
        confirmButton = {
            TextButton(enabled = value > 0 && value != loan.principal, onClick = { haptic(); onSave(loan.copy(principal = value)); onDismiss() }) { Text("Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/** Change what's owed in interest or late charges today, e.g. a goodwill discount. Recorded as the difference. */
@Composable
private fun AdjustDialog(view: LoanView, type: EventType, onDismiss: () -> Unit, onChangeRate: () -> Unit, onSave: (delta: Long, reason: String) -> Unit) {
    val haptic = rememberConfirmHaptic()
    val s = view.summary
    val late = type == EventType.LATE_ADJUST
    val current = if (late) s.penalty else s.interestOnlyDue
    var amount by remember { mutableStateOf(current.toString()) }
    var reason by remember { mutableStateOf("") }
    val value = amount.toLongOrNull()
    val delta = (value ?: current) - current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (late) "Change late charges" else "Change interest") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${view.borrower.firstName} owes ${current.rupees()} in ${if (late) "late charges" else "interest"} today. Set what you want to charge instead.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                NumberField(amount, { amount = it }, if (late) "Late charges to collect" else "Interest to collect")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SuggestionChip({ amount = "0" }, label = { Text("Waive all") })
                    if (current >= 2) SuggestionChip({ amount = (current / 2).toString() }, label = { Text("Half ${(current / 2).rupees()}") })
                    if (value != current) SuggestionChip({ amount = current.toString() }, label = { Text("Undo") })
                }
                if (value != null && delta != 0L) {
                    Text(
                        if (delta < 0) "${(-delta).rupees()} less" else "${delta.rupees()} more",
                        style = MaterialTheme.typography.titleSmall, color = if (delta < 0) AppTheme.extra.success else AppTheme.extra.warning,
                    )
                    PreviewLine(s.totalDue, s.totalDue + delta)
                    Text(
                        if (late) "Late charges keep adding from tomorrow while it's overdue. To stop them, change the late charge in Terms."
                        else "Interest keeps adding from today at the usual rate. You can remove this change later from the history.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Field(reason, { reason = it }, "Reason (optional)", placeholder = "e.g. goodwill, agreed discount")
                TextButton(onClick = { onDismiss(); onChangeRate() }, contentPadding = PaddingValues(0.dp)) {
                    Text(if (late) "Change the late charge per day instead" else "Change the interest rate instead")
                }
            }
        },
        confirmButton = {
            TextButton(enabled = value != null && delta != 0L, onClick = { haptic(); onSave(delta, reason.trim()); onDismiss() }) { Text("Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

private fun rateText(v: Double) = if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

/** Edit the loan's terms: dates (which set "days so far"), interest rate and late charge. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TermsDialog(view: LoanView, onDismiss: () -> Unit, onSave: (Loan) -> Unit) {
    val haptic = rememberConfirmHaptic()
    val loan = view.loan
    val today = todayDay()
    var start by remember { mutableStateOf(loan.startDay) }
    var due by remember { mutableStateOf(loan.dueDay) }
    var mode by remember { mutableStateOf(loan.interestMode) }
    var rate by remember { mutableStateOf(rateText(loan.rate)) }
    var fixed by remember { mutableStateOf(loan.fixedInterest.toString()) }
    var penalty by remember { mutableStateOf(loan.penaltyPerDay.toString()) }
    val rateValue = rate.toDoubleOrNull()
    val draft = loan.copy(
        startDay = start, dueDay = maxOf(due, start), interestMode = mode,
        rate = if (mode == InterestMode.FIXED) loan.rate else rateValue ?: loan.rate,
        fixedInterest = if (mode == InterestMode.FIXED) fixed.toLongOrNull() ?: 0 else loan.fixedInterest,
        penaltyPerDay = penalty.toLongOrNull() ?: 0,
    )
    val valid = start <= today && due >= start && (mode == InterestMode.FIXED || (rateValue != null && rateValue >= 0))
    val days = (minOf(today, loan.closedDay ?: today) - start).coerceAtLeast(1)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit loan terms") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DateField("Given on", start, { start = it })
                Text(
                    if (start > today) "That's in the future." else "$days day${if (days == 1L) "" else "s"} so far",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (start > today) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DateField("Due on", due, { due = it })
                if (due < start) Text("The due date is before the loan was given.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                Text("Interest", style = MaterialTheme.typography.labelLarge)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        InterestMode.DAILY_PER_100 to "Per ₹100 a day", InterestMode.PERIOD_PER_100 to "Per ₹100 a month",
                        InterestMode.DAILY_FLAT to "Flat a day", InterestMode.FIXED to "Fixed amount",
                    ).forEach { (m, label) -> FilterChip(mode == m, { mode = m }, label = { Text(label) }) }
                }
                if (mode == InterestMode.FIXED) NumberField(fixed, { fixed = it }, "Total interest")
                else NumberField(
                    rate, { rate = it },
                    when (mode) { InterestMode.DAILY_FLAT -> "₹ per day"; InterestMode.PERIOD_PER_100 -> "₹ per ₹100 per month"; else -> "₹ per ₹100 per day" },
                    decimal = true,
                )
                NumberField(penalty, { penalty = it }, "Late charge per day after due date", supporting = "0 for no late charge")
                if (valid) PreviewLine(view.summary.totalDue, previewDue(view, draft))
                Text(
                    "Interest is worked out again with these terms from the start. Payments stay as they are.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(enabled = valid && draft != loan, onClick = { haptic(); onSave(draft); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
