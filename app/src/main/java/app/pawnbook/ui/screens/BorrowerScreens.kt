package app.pawnbook.ui.screens

import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import app.pawnbook.ui.components.appear
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pawnbook.data.Borrower
import app.pawnbook.data.Channel
import app.pawnbook.data.LoanStatus
import app.pawnbook.data.LoanView
import app.pawnbook.domain.Analytics
import app.pawnbook.domain.DisplayStatus
import app.pawnbook.notify.Messenger
import app.pawnbook.notify.hasValidPhone
import app.pawnbook.ui.AppViewModel
import app.pawnbook.ui.components.AppCard
import app.pawnbook.ui.components.Avatar
import app.pawnbook.ui.components.ConfirmDialog
import app.pawnbook.ui.components.EmptyState
import app.pawnbook.ui.components.Field
import app.pawnbook.ui.components.Figure
import app.pawnbook.ui.components.KeyValue
import app.pawnbook.ui.components.ScreenHeader
import app.pawnbook.ui.components.SectionCard
import app.pawnbook.ui.components.SectionHeader
import app.pawnbook.ui.theme.AppTheme
import app.pawnbook.util.digitsOnly
import app.pawnbook.util.rememberCamera
import app.pawnbook.util.rupees

data class Trust(val label: String, val color: Color, val bg: Color)

/** Trust comes purely from history: share of closed loans repaid by the (possibly extended) due date. */
@Composable
fun trustOf(loans: List<LoanView>): Trust? {
    val x = AppTheme.extra
    val defaulted = loans.any { it.loan.status == LoanStatus.DEFAULTED }
    val overdueNow = loans.any { it.summary.status == DisplayStatus.OVERDUE }
    val pct = Analytics.onTimeRate(loans)
    return when {
        defaulted -> Trust("Defaulted before", MaterialTheme.colorScheme.onErrorContainer, MaterialTheme.colorScheme.errorContainer)
        pct == null && overdueNow -> Trust("Overdue now", x.danger, x.dangerContainer)
        pct == null -> null
        pct >= 80 -> Trust("Reliable · $pct% on time", x.success, x.successContainer)
        pct >= 50 -> Trust("Mixed · $pct% on time", x.warning, x.warningContainer)
        else -> Trust("Often late · $pct% on time", x.danger, x.dangerContainer)
    }
}

@Composable
fun PeopleScreen(borrowers: List<Borrower>, loans: List<LoanView>?, onOpen: (Long) -> Unit, onAdd: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val byBorrower = loans.orEmpty().groupBy { it.borrower.id }
    val list = borrowers.filter {
        query.isBlank() || listOf(it.name, it.phone, it.hostel, it.room, it.branch, it.section, it.rollNo).any { f -> f.contains(query.trim(), true) }
    }
    val owing = byBorrower.values.count { l -> l.any { it.outstanding } }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("People", "${borrowers.size} ${if (borrowers.size == 1) "person" else "people"} · $owing owe you")
        SearchField(query, { query = it }, "Name, phone, hostel, section", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        if (list.isEmpty()) {
            if (borrowers.isEmpty()) EmptyState(Icons.Rounded.Groups, "No one yet", "Add the people you lend to. Their details stay on this phone.", Modifier.padding(top = 24.dp), "Add person", onAdd)
            else EmptyState(Icons.Rounded.Groups, "No matches", "No one matches your search.", Modifier.padding(top = 24.dp))
        }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(list, key = { _, b -> b.id }) { i, b ->
                val ls = byBorrower[b.id].orEmpty()
                val open = ls.filter { it.outstanding }
                val trust = trustOf(ls)
                AppCard(onClick = { onOpen(b.id) }, padding = PaddingValues(14.dp), modifier = Modifier.animateItem().appear(i)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Avatar(b.name, b.photo, 46.dp)
                        Column(Modifier.weight(1f)) {
                            Text(b.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOf(b.hostel, b.room.takeIf { it.isNotBlank() }?.let { "Room $it" }, b.branch, b.year.takeIf { it.isNotBlank() }?.let { "$it yr" })
                                    .filterNotNull().filter { it.isNotBlank() }.joinToString(" · ").ifBlank { b.phone },
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            if (trust != null) {
                                Text(trust.label, style = MaterialTheme.typography.labelSmall, color = trust.color, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                        if (open.isNotEmpty() && open.sumOf { it.summary.totalDue } > 0) {
                            val overdue = open.any { it.summary.status == DisplayStatus.OVERDUE }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(open.sumOf { it.summary.totalDue }.rupees(), style = MaterialTheme.typography.titleMedium, color = if (overdue) AppTheme.extra.danger else MaterialTheme.colorScheme.onSurface)
                                Text(if (overdue) "overdue" else "owes you", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BorrowerDetailScreen(
    borrower: Borrower?, loans: List<LoanView>, vm: AppViewModel,
    onBack: () -> Unit, onEdit: () -> Unit, onOpenLoan: (Long) -> Unit, onNewLoan: () -> Unit,
) {
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
                    if (borrower != null) {
                        IconButton(onEdit) { Icon(Icons.Rounded.Edit, "Edit") }
                        IconButton({ confirmDelete = true }) { Icon(Icons.Rounded.Delete, "Delete") }
                    }
                },
            )
        },
    ) { pad ->
        if (borrower == null) { EmptyState(Icons.Rounded.Groups, "Not found", "This person was removed.", Modifier.padding(pad)); return@Scaffold }
        val b = borrower
        val trust = trustOf(loans)
        val open = loans.filter { it.outstanding }
        val hi = "Hi ${b.firstName}, "
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Avatar(b.name, b.photo, 84.dp)
                Spacer(Modifier.height(4.dp))
                Text(b.name, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Text(
                    listOf(b.branch, b.year.takeIf { it.isNotBlank() }?.let { "$it year" }, b.section.takeIf { it.isNotBlank() }?.let { "Section $it" })
                        .filterNotNull().filter { it.isNotBlank() }.joinToString(" · ").ifBlank { b.phone },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                )
                if (trust != null) {
                    Text(
                        trust.label, style = MaterialTheme.typography.labelMedium, color = trust.color,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(trust.bg).padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                val phoneOk = hasValidPhone(b.phone)
                ContactButton(Icons.Rounded.Call, "Call", phoneOk) { Messenger.launch(context, Messenger.dialIntent(b.phone)) }
                ContactButton(Icons.Rounded.Chat, "WhatsApp", phoneOk) { Messenger.launch(context, Messenger.whatsappIntent(b.phone, hi)) }
                ContactButton(Icons.Rounded.Sms, "SMS", phoneOk) { Messenger.launch(context, Messenger.smsIntent(b.phone, hi)) }
                ContactButton(Icons.Rounded.Email, "Email", b.email.contains('@')) { Messenger.launch(context, Messenger.emailIntent(b.email, "", hi)) }
            }
            AppCard {
                Row(Modifier.fillMaxWidth()) {
                    Figure("Owes now", open.sumOf { it.summary.totalDue }.rupees(), Modifier.weight(1f), valueColor = if (open.any { it.summary.status == DisplayStatus.OVERDUE }) AppTheme.extra.danger else MaterialTheme.colorScheme.onSurface)
                    Figure("Borrowed so far", loans.sumOf { it.summary.totalLent }.rupees(), Modifier.weight(1f))
                    Figure("Interest paid", loans.sumOf { it.summary.earned }.rupees(), Modifier.weight(1f), valueColor = AppTheme.extra.success)
                }
            }
            if (b.guardianPhone.isNotBlank()) {
                AppCard(onClick = { Messenger.launch(context, Messenger.dialIntent(b.guardianPhone)) }, padding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Rounded.Call, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)) {
                            Text("Call ${b.guardianName.ifBlank { "guardian" }}", style = MaterialTheme.typography.titleSmall)
                            Text("Guardian / emergency contact · ${b.guardianPhone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            SectionCard("Details") {
                KeyValue("Phone", b.phone)
                if (b.altPhone.isNotBlank()) KeyValue("Other phone", b.altPhone)
                if (b.email.isNotBlank()) KeyValue("Email", b.email)
                if (b.hostel.isNotBlank()) KeyValue("Hostel", b.hostel)
                if (b.room.isNotBlank()) KeyValue("Room", b.room)
                if (b.rollNo.isNotBlank()) KeyValue("Roll no.", b.rollNo)
                KeyValue("Updates", if (!b.notifyUpdates) "Off" else "On · prefers ${b.preferredChannel.label()}")
                if (b.notes.isNotBlank()) KeyValue("Notes", b.notes)
            }
            SectionHeader("Loans (${loans.size})", action = "New loan", onAction = onNewLoan)
            if (loans.isEmpty()) {
                Text("No loans yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            loans.sortedWith(compareBy({ !it.outstanding }, { -it.loan.startDay })).forEach { LoanCard(it, onClick = { onOpenLoan(it.loan.id) }) }
            Spacer(Modifier.height(20.dp))
        }
    }
    if (confirmDelete && borrower != null) {
        ConfirmDialog(
            "Delete ${borrower.name}?", "This also deletes ${if (loans.size == 1) "their loan" else "all ${loans.size} of their loans"}, device records and messages. This can't be undone.",
            "Delete", { vm.deleteBorrower(borrower); onBack() }, { confirmDelete = false }, destructive = true,
        )
    }
}

fun Channel.label() = when (this) { Channel.WHATSAPP -> "WhatsApp"; Channel.SMS -> "SMS"; Channel.EMAIL -> "Email"; Channel.SHARE -> "Share" }

@Composable
private fun ContactButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.width(76.dp).alpha(if (enabled) 1f else 0.4f).clip(MaterialTheme.shapes.medium).clickable(enabled = enabled, onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerLowest), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        }
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BorrowerFormScreen(existing: Borrower?, vm: AppViewModel, onBack: () -> Unit, onSaved: (Long) -> Unit, pickContactFirst: Boolean = false) {
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var phone by rememberSaveable { mutableStateOf(existing?.phone ?: "") }
    var alt by rememberSaveable { mutableStateOf(existing?.altPhone ?: "") }
    var email by rememberSaveable { mutableStateOf(existing?.email ?: "") }
    var hostel by rememberSaveable { mutableStateOf(existing?.hostel ?: "") }
    var room by rememberSaveable { mutableStateOf(existing?.room ?: "") }
    var branch by rememberSaveable { mutableStateOf(existing?.branch ?: "") }
    var year by rememberSaveable { mutableStateOf(existing?.year ?: "") }
    var section by rememberSaveable { mutableStateOf(existing?.section ?: "") }
    var roll by rememberSaveable { mutableStateOf(existing?.rollNo ?: "") }
    var gName by rememberSaveable { mutableStateOf(existing?.guardianName ?: "") }
    var gPhone by rememberSaveable { mutableStateOf(existing?.guardianPhone ?: "") }
    var notes by rememberSaveable { mutableStateOf(existing?.notes ?: "") }
    var photo by rememberSaveable { mutableStateOf(existing?.photo) }
    var notify by rememberSaveable { mutableStateOf(existing?.notifyUpdates ?: true) }
    var channel by rememberSaveable { mutableStateOf(existing?.preferredChannel ?: Channel.WHATSAPP) }
    val takePhoto = rememberCamera { photo = it }
    val context = LocalContext.current
    // The system contact picker grants access to the one chosen contact, so no contacts permission is needed.
    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val uri = r.data?.data ?: return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.query(
                uri, arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.takeIf { it.isNotBlank() }?.let { name = it }
                    c.getString(1)?.let { phone = cleanPhone(it) }
                }
            }
        }.onFailure { android.util.Log.e("PawnBook", "contact read failed", it) }
    }
    fun pickContact() = runCatching {
        contactPicker.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
    }
    LaunchedEffect(Unit) { if (pickContactFirst && existing == null) pickContact() }

    val phoneOk = phone.digitsOnly().length in 10..13
    val emailOk = email.isBlank() || Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(email.trim())
    val canSave = name.isNotBlank() && phoneOk && emailOk
    fun phoneFilter(s: String) = s.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(16)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "New person" else "Edit ${existing.firstName}") },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shadowElevation = 8.dp, modifier = Modifier.imePadding()) {
                Button(
                    enabled = canSave, shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp).height(54.dp),
                    onClick = {
                        val b = (existing ?: Borrower(name = "", phone = "")).copy(
                            name = name.trim(), phone = phone.trim(), altPhone = alt.trim(), email = email.trim(), hostel = hostel.trim(), room = room.trim(),
                            branch = branch.trim(), year = year.trim(), section = section.trim(), rollNo = roll.trim(),
                            guardianName = gName.trim(), guardianPhone = gPhone.trim(), notes = notes.trim(), photo = photo,
                            notifyUpdates = notify, preferredChannel = channel,
                        )
                        vm.saveBorrower(b, onSaved)
                    },
                ) { Text("Save", style = MaterialTheme.typography.titleSmall) }
            }
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.clip(CircleShape).clickable { takePhoto() }) {
                    Avatar(name.ifBlank { "?" }, photo, 96.dp)
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.CameraAlt, "Take photo", tint = Color.White, modifier = Modifier.size(18.dp)) }
                }
            }
            if (existing == null) {
                OutlinedButton({ pickContact() }, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(50)) {
                    Icon(Icons.Rounded.Contacts, null); Spacer(Modifier.width(8.dp)); Text("Pick from contacts")
                }
            }
            SectionCard("Contact") {
                Field(name, { name = it }, "Full name")
                Field(
                    phone, { phone = phoneFilter(it) }, "Phone number", keyboard = KeyboardType.Phone,
                    error = phone.isNotEmpty() && !phoneOk, supporting = if (phone.isNotEmpty() && !phoneOk) "Enter a 10-digit mobile number" else null,
                )
                Field(alt, { alt = phoneFilter(it) }, "Other phone (optional)", keyboard = KeyboardType.Phone)
                Field(email, { email = it.trim() }, "Email (optional)", keyboard = KeyboardType.Email, error = !emailOk, supporting = if (!emailOk) "That doesn't look like an email address" else null)
            }
            SectionCard("Hostel & college") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(hostel, { hostel = it }, "Hostel / block", Modifier.weight(1f))
                    Field(room, { room = it }, "Room", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(branch, { branch = it }, "Branch", Modifier.weight(1f))
                    Field(year, { year = it }, "Year", Modifier.weight(1f))
                    Field(section, { section = it }, "Section", Modifier.weight(1f))
                }
                Field(roll, { roll = it.uppercase() }, "Roll number")
            }
            SectionCard("Guardian / emergency contact") {
                Field(gName, { gName = it }, "Name")
                Field(gPhone, { gPhone = phoneFilter(it) }, "Phone", keyboard = KeyboardType.Phone)
            }
            SectionCard("Messages") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Send updates to this person", style = MaterialTheme.typography.titleSmall)
                        Text("Receipts, due-date changes and reminders", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(notify, { notify = it })
                }
                if (notify) {
                    Text("Prefers", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(Channel.WHATSAPP, Channel.SMS, Channel.EMAIL).forEach { c ->
                            FilterChip(channel == c, { channel = c }, label = { Text(c.label()) })
                        }
                    }
                }
            }
            SectionCard("Notes") { Field(notes, { notes = it }, "Anything worth remembering", singleLine = false, minLines = 2) }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** "+91 98765-43210" → "9876543210" for Indian numbers; other formats keep digits and a leading +. */
fun cleanPhone(raw: String): String {
    val d = raw.filter { it.isDigit() }
    return when {
        d.length == 12 && d.startsWith("91") -> d.drop(2)
        d.length == 11 && d.startsWith("0") -> d.drop(1)
        raw.trim().startsWith("+") -> "+$d"
        else -> d
    }
}
