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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pawnbook.data.Borrower
import app.pawnbook.data.LoanStatus
import app.pawnbook.data.LoanView
import app.pawnbook.domain.DisplayStatus
import app.pawnbook.ui.AppViewModel
import app.pawnbook.ui.components.Avatar
import app.pawnbook.ui.components.ConfirmDialog
import app.pawnbook.ui.components.EmptyState
import app.pawnbook.ui.components.Field
import app.pawnbook.ui.components.KeyValue
import app.pawnbook.ui.components.SectionCard
import app.pawnbook.util.digitsOnly
import app.pawnbook.util.openDialer
import app.pawnbook.util.openWhatsApp
import app.pawnbook.util.rememberCamera
import app.pawnbook.util.rupees

@Composable
fun PeopleScreen(borrowers: List<Borrower>, loans: List<LoanView>?, onOpen: (Long) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val byBorrower = loans.orEmpty().groupBy { it.borrower.id }
    val list = borrowers.filter {
        query.isBlank() || listOf(it.name, it.phone, it.hostel, it.room, it.branch, it.section, it.rollNo).any { f -> f.contains(query, true) }
    }
    Column(Modifier.fillMaxSize()) {
        Text("Borrowers", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp))
        SearchBar(query, { query = it }, "Search name, phone, hostel, section", Modifier.padding(16.dp, 12.dp))
        if (list.isEmpty()) EmptyState(Icons.Rounded.Groups, "No borrowers", if (borrowers.isEmpty()) "Add the people you lend to — their details stay on this phone." else "No one matches your search.")
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.id }) { b ->
                val ls = byBorrower[b.id].orEmpty()
                val openLoans = ls.filter { it.deviceHeld }
                Card(
                    onClick = { onOpen(b.id) }, shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Avatar(b.name, b.photo)
                        Column(Modifier.weight(1f)) {
                            Text(b.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                listOf(b.hostel, b.room.takeIf { it.isNotBlank() }?.let { "Room $it" }, b.branch, b.section).filterNotNull().filter { it.isNotBlank() }.joinToString(" • ").ifBlank { b.phone },
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                            )
                        }
                        if (openLoans.isNotEmpty()) {
                            val overdue = openLoans.any { it.summary.status == DisplayStatus.OVERDUE }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(openLoans.sumOf { it.summary.totalDue }.rupees(), style = MaterialTheme.typography.titleSmall, color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                                Text(if (overdue) "overdue" else "owes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Trust is derived purely from history: share of closed loans repaid by the (possibly extended) due date. */
private fun trust(loans: List<LoanView>): Pair<String, Color>? {
    val closed = loans.filter { it.loan.status == LoanStatus.CLOSED }
    val defaulted = loans.count { it.loan.status == LoanStatus.DEFAULTED }
    val overdueNow = loans.count { it.summary.status == DisplayStatus.OVERDUE }
    if (closed.isEmpty() && defaulted == 0 && overdueNow == 0) return null
    val onTime = closed.count { (it.loan.closedDay ?: Long.MAX_VALUE) <= it.loan.dueDay }
    val pct = if (closed.isEmpty()) 0 else onTime * 100 / closed.size
    return when {
        defaulted > 0 -> "Defaulted before" to Color(0xFF6A1B9A)
        overdueNow > 0 && closed.isEmpty() -> "Currently overdue" to Color(0xFFB3261E)
        pct >= 80 -> "Reliable • $pct% on time" to Color(0xFF0B6E4F)
        pct >= 50 -> "Mixed • $pct% on time" to Color(0xFFB26A00)
        else -> "Often late • $pct% on time" to Color(0xFFB3261E)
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
                title = { Text("Borrower") },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                actions = {
                    if (borrower != null) {
                        IconButton(onEdit) { Icon(Icons.Rounded.Edit, "Edit") }
                        IconButton({ confirmDelete = true }) { Icon(Icons.Rounded.Delete, "Delete") }
                    }
                },
            )
        },
    ) { pad ->
        if (borrower == null) { EmptyState(Icons.Rounded.Groups, "Not found", "This borrower was removed.", Modifier.padding(pad)); return@Scaffold }
        val b = borrower
        val t = trust(loans)
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Avatar(b.name, b.photo, 64.dp)
                    Column(Modifier.weight(1f)) {
                        Text(b.name, style = MaterialTheme.typography.titleLarge)
                        Text(b.phone, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (t != null) Text(t.first, style = MaterialTheme.typography.labelLarge, color = t.second, fontWeight = FontWeight.SemiBold)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ openDialer(context, b.phone) }, Modifier.weight(1f)) { Icon(Icons.Rounded.Call, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Call") }
                    OutlinedButton({ openWhatsApp(context, b.phone, "Hi ${b.name.substringBefore(' ')}, ") }, Modifier.weight(1f)) { Icon(Icons.Rounded.Chat, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("WhatsApp") }
                }
                if (b.guardianPhone.isNotBlank()) {
                    OutlinedButton({ openDialer(context, b.guardianPhone) }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Call, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Call ${b.guardianName.ifBlank { "guardian" }}")
                    }
                }
            }
            SectionCard("Details") {
                if (b.hostel.isNotBlank()) KeyValue("Hostel", b.hostel)
                if (b.room.isNotBlank()) KeyValue("Room", b.room)
                if (b.branch.isNotBlank()) KeyValue("Branch", b.branch)
                if (b.year.isNotBlank()) KeyValue("Year", b.year)
                if (b.section.isNotBlank()) KeyValue("Section", b.section)
                if (b.rollNo.isNotBlank()) KeyValue("Roll no.", b.rollNo)
                if (b.altPhone.isNotBlank()) KeyValue("Alt. phone", b.altPhone)
                if (b.guardianName.isNotBlank() || b.guardianPhone.isNotBlank()) KeyValue("Guardian", listOf(b.guardianName, b.guardianPhone).filter { it.isNotBlank() }.joinToString(" • "))
                if (b.notes.isNotBlank()) KeyValue("Notes", b.notes)
            }
            SectionCard(
                "Loans (${loans.size})",
                trailing = { androidx.compose.material3.TextButton(onNewLoan) { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.size(4.dp)); Text("New loan") } },
            ) {
                if (loans.isEmpty()) Text("No loans yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                loans.sortedByDescending { it.loan.startDay }.forEach { LoanCard(it) { onOpenLoan(it.loan.id) } }
                if (loans.isNotEmpty()) {
                    KeyValue("Total borrowed to date", loans.sumOf { it.summary.totalLent }.rupees())
                    KeyValue("Interest paid so far", loans.sumOf { it.summary.interestPaid }.rupees())
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (confirmDelete && borrower != null) {
        ConfirmDialog(
            "Delete ${borrower.name}?", "This also deletes all ${loans.size} of their loans and device records. This can't be undone.",
            "Delete", { vm.deleteBorrower(borrower); onBack() }, { confirmDelete = false }, destructive = true,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BorrowerFormScreen(existing: Borrower?, vm: AppViewModel, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var phone by rememberSaveable { mutableStateOf(existing?.phone ?: "") }
    var alt by rememberSaveable { mutableStateOf(existing?.altPhone ?: "") }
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
    val takePhoto = rememberCamera { photo = it }

    val phoneOk = phone.digitsOnly().length in 10..13
    val canSave = name.isNotBlank() && phoneOk

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "Add borrower" else "Edit borrower") },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    enabled = canSave, modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(52.dp),
                    onClick = {
                        val b = (existing ?: Borrower(name = "", phone = "")).copy(
                            name = name.trim(), phone = phone.trim(), altPhone = alt.trim(), hostel = hostel.trim(), room = room.trim(),
                            branch = branch.trim(), year = year.trim(), section = section.trim(), rollNo = roll.trim(),
                            guardianName = gName.trim(), guardianPhone = gPhone.trim(), notes = notes.trim(), photo = photo,
                        )
                        vm.saveBorrower(b, onSaved)
                    },
                ) { Text("Save", style = MaterialTheme.typography.titleSmall) }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.clickable { takePhoto() }) {
                    Avatar(name.ifBlank { "?" }, photo, 96.dp)
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.CameraAlt, "Take photo", tint = Color.White, modifier = Modifier.size(18.dp)) }
                }
            }
            SectionCard("Contact") {
                Field(name, { name = it }, "Full name *")
                Field(phone, { phone = it.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(16) }, "Phone number *", keyboard = KeyboardType.Phone, error = phone.isNotEmpty() && !phoneOk, supporting = if (phone.isNotEmpty() && !phoneOk) "Enter a valid phone number" else null)
                Field(alt, { alt = it.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(16) }, "Alternate phone", keyboard = KeyboardType.Phone)
            }
            SectionCard("Hostel & college") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(hostel, { hostel = it }, "Hostel / block", Modifier.weight(1f))
                    Field(room, { room = it }, "Room no.", Modifier.weight(1f))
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
                Field(gPhone, { gPhone = it.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(16) }, "Phone", keyboard = KeyboardType.Phone)
            }
            SectionCard("Notes") { Field(notes, { notes = it }, "Anything worth remembering", singleLine = false, minLines = 2) }
            Spacer(Modifier.height(8.dp))
        }
    }
}
