package app.pawnbook.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.pawnbook.data.Borrower
import app.pawnbook.data.Collateral
import app.pawnbook.data.InterestMode
import app.pawnbook.data.Loan
import app.pawnbook.domain.InterestEngine
import app.pawnbook.domain.InterestPolicy
import app.pawnbook.ui.AppViewModel
import app.pawnbook.ui.components.Avatar
import app.pawnbook.ui.components.DateField
import app.pawnbook.ui.components.Field
import app.pawnbook.ui.components.NumberField
import app.pawnbook.ui.components.SectionCard
import app.pawnbook.util.fmtDay
import app.pawnbook.util.photoFile
import app.pawnbook.util.rememberCamera
import app.pawnbook.util.rupees
import app.pawnbook.util.todayDay
import coil.compose.AsyncImage

private val categories = listOf("Phone", "Laptop", "Tablet", "Watch", "Earbuds", "Console", "Other")
private val modeLabels = listOf(
    InterestMode.DAILY_PER_100 to "Per day (% of amount)",
    InterestMode.DAILY_FLAT to "Flat ₹ per day",
    InterestMode.PERIOD_PER_100 to "Per month (% of amount)",
    InterestMode.FIXED to "Fixed total interest",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewLoanScreen(
    vm: AppViewModel, borrowers: List<Borrower>, policy: InterestPolicy, initialBorrowerId: Long,
    onBack: () -> Unit, onAddBorrower: () -> Unit, onCreated: (Long) -> Unit,
) {
    val context = LocalContext.current
    var borrowerId by rememberSaveable { mutableStateOf(initialBorrowerId) }
    val borrower = borrowers.firstOrNull { it.id == borrowerId }
    var pickBorrower by remember { mutableStateOf(false) }

    var amount by rememberSaveable { mutableStateOf("") }
    var startDay by rememberSaveable { mutableStateOf(todayDay()) }
    var dueDay by rememberSaveable { mutableStateOf(todayDay() + policy.defaultDueDays) }
    var notes by rememberSaveable { mutableStateOf("") }

    // Interest: automatic from policy unless overridden.
    var custom by rememberSaveable { mutableStateOf(false) }
    var customMode by rememberSaveable { mutableStateOf(InterestMode.PERIOD_PER_100) }
    var customRate by rememberSaveable { mutableStateOf("10") }
    var customFixed by rememberSaveable { mutableStateOf("") }
    var customPeriod by rememberSaveable { mutableStateOf("30") }
    var penalty by rememberSaveable { mutableStateOf(policy.defaultPenaltyPerDay.takeIf { it > 0 }?.toString() ?: "") }

    // Device
    var hasDevice by rememberSaveable { mutableStateOf(true) }
    var category by rememberSaveable { mutableStateOf("Phone") }
    var brand by rememberSaveable { mutableStateOf("") }
    var model by rememberSaveable { mutableStateOf("") }
    var imei by rememberSaveable { mutableStateOf("") }
    var serial by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf("") }
    var condition by rememberSaveable { mutableStateOf("") }
    var accessories by rememberSaveable { mutableStateOf("") }
    var estValue by rememberSaveable { mutableStateOf("") }
    var storage by rememberSaveable { mutableStateOf("") }
    var signedOut by rememberSaveable { mutableStateOf(false) }
    var simRemoved by rememberSaveable { mutableStateOf(false) }
    val photos = remember { mutableStateListOf<String>() }
    val takePhoto = rememberCamera { photos.add(it) }

    val principal = amount.toLongOrNull() ?: 0L
    val resolved = policy.resolve(principal)
    val mode = if (custom) customMode else resolved.mode
    val rate = if (custom) (customRate.toDoubleOrNull() ?: 0.0) else resolved.rate
    val period = if (custom) (customPeriod.toIntOrNull() ?: 30).coerceAtLeast(1) else resolved.periodDays
    val roundUp = if (custom) true else resolved.roundUp
    val fixed = customFixed.toLongOrNull() ?: 0L

    val draft = Loan(
        borrowerId = borrowerId, principal = principal, startDay = startDay, dueDay = dueDay,
        interestMode = mode, rate = rate, periodDays = period, roundUpPeriods = roundUp, fixedInterest = fixed,
        penaltyPerDay = penalty.toLongOrNull() ?: 0L, notes = notes.trim(),
    )
    val atDue = if (principal > 0) InterestEngine.summarize(draft, emptyList(), dueDay) else null

    val dueValid = dueDay >= startDay
    val interestValid = when (mode) {
        InterestMode.FIXED -> fixed > 0
        else -> rate > 0
    }
    val canSave = borrower != null && principal > 0 && dueValid && interestValid
    val estVal = estValue.toLongOrNull() ?: 0L
    val ltvWarn = hasDevice && estVal > 0 && principal > estVal * 0.7

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("New loan") },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    enabled = canSave,
                    onClick = {
                        val collateral = if (hasDevice) Collateral(
                            loanId = 0, category = category, brand = brand.trim(), model = model.trim(), imei = imei.trim(),
                            serial = serial.trim(), color = color.trim(), condition = condition.trim(), accessories = accessories.trim(),
                            estimatedValue = estVal, storageLocation = storage.trim(), accountSignedOut = signedOut,
                            simRemoved = simRemoved, photos = photos.joinToString("\n"),
                        ) else null
                        vm.createLoan(draft, collateral, onCreated)
                    },
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(52.dp),
                ) { Text(if (principal > 0) "Give ${principal.rupees()}" else "Create loan", style = MaterialTheme.typography.titleSmall) }
            }
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ---- Borrower ----
            SectionCard("Borrower") {
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { pickBorrower = true }
                        .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (borrower != null) {
                        Avatar(borrower.name, borrower.photo)
                        Column(Modifier.weight(1f)) {
                            Text(borrower.name, style = MaterialTheme.typography.titleMedium)
                            Text(listOf(borrower.hostel, borrower.phone).filter { it.isNotBlank() }.joinToString(" • "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        Icon(Icons.Rounded.PersonAdd, null, tint = MaterialTheme.colorScheme.primary)
                        Text("Choose or add a borrower", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    }
                    Icon(Icons.Rounded.ExpandMore, null)
                }
            }

            // ---- Amount & dates ----
            SectionCard("Amount & dates") {
                NumberField(amount, { amount = it }, "Amount lent")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DateField("Given on", startDay, { startDay = it; if (dueDay < it) dueDay = it }, Modifier.weight(1f))
                    DateField("Due on", dueDay, { dueDay = it }, Modifier.weight(1f))
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(7, 15, 30, 45, 60)) { d ->
                        FilterChip(dueDay == startDay + d, { dueDay = startDay + d }, label = { Text("$d days") })
                    }
                }
                if (!dueValid) Text("Due date can't be before the date given.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            // ---- Interest ----
            SectionCard("Interest") {
                if (!custom) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)) {
                            Text("Automatic", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (principal <= 0) "Rate is picked from the amount: below ${policy.threshold.rupees()} charges per day, ${policy.threshold.rupees()} and above charges per month."
                                else InterestEngine.describe(resolved.mode, resolved.rate, resolved.periodDays, 0),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(modeLabels) { (m, label) -> FilterChip(customMode == m, { customMode = m }, label = { Text(label) }) }
                    }
                    if (customMode == InterestMode.FIXED) {
                        NumberField(customFixed, { customFixed = it }, "Total interest agreed")
                    } else {
                        NumberField(
                            customRate, { customRate = it }, if (customMode == InterestMode.DAILY_FLAT) "₹ per day" else "₹ per ₹100",
                            decimal = true, prefix = "₹",
                        )
                        if (customMode == InterestMode.PERIOD_PER_100) NumberField(customPeriod, { customPeriod = it }, "Period length (days)", prefix = null, supporting = "30 = monthly")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Override the automatic rate", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(custom, { custom = it })
                }
                NumberField(penalty, { penalty = it }, "Late charge per day after due date (optional)", supporting = "Leave empty for none")

                if (atDue != null && interestValid) {
                    Column(
                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.primaryContainer).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text("If repaid on ${dueDay.fmtDay()}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("${atDue.interestDue.rupees()} interest  →  ${atDue.totalDue.rupees()} total", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }

            // ---- Device ----
            SectionCard("Security (device held)") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Holding a device as security", Modifier.weight(1f))
                    Switch(hasDevice, { hasDevice = it })
                }
                if (hasDevice) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categories) { c -> FilterChip(category == c, { category = c }, label = { Text(c) }) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Field(brand, { brand = it }, "Brand", Modifier.weight(1f))
                        Field(model, { model = it }, "Model", Modifier.weight(1f))
                    }
                    Field(imei, { imei = it.filter { c -> c.isLetterOrDigit() || c == '/' }.take(40) }, "IMEI / serial number", keyboard = KeyboardType.Text, supporting = "Dial *#06# on the phone to see its IMEI")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Field(color, { color = it }, "Colour", Modifier.weight(1f))
                        NumberField(estValue, { estValue = it }, "Est. value", Modifier.weight(1f))
                    }
                    if (ltvWarn) Text("⚠ The loan is over 70% of the device's value — resale won't cover it if the borrower disappears.", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodySmall)
                    Field(condition, { condition = it }, "Condition (scratches, cracks…)")
                    Field(accessories, { accessories = it }, "Accessories held (charger, box…)")
                    Field(storage, { storage = it }, "Where you keep it")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(signedOut, { signedOut = !signedOut }, label = { Text("Account signed out") })
                        FilterChip(simRemoved, { simRemoved = !simRemoved }, label = { Text("SIM removed") })
                    }
                    Text("Photos", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            Box(
                                Modifier.size(88.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainer).clickable { takePhoto() },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.AddAPhoto, "Add photo", tint = MaterialTheme.colorScheme.primary) }
                        }
                        items(photos.toList()) { p ->
                            Box {
                                AsyncImage(photoFile(context, p), null, contentScale = ContentScale.Crop, modifier = Modifier.size(88.dp).clip(MaterialTheme.shapes.medium))
                                Box(
                                    Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp).clip(CircleShape).background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f))
                                        .clickable { photos.remove(p) },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Rounded.Close, "Remove", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(14.dp)) }
                            }
                        }
                    }
                }
            }

            SectionCard("Notes") { Field(notes, { notes = it }, "Anything else worth remembering (optional)", singleLine = false, minLines = 2) }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (pickBorrower) {
        var q by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { pickBorrower = false }) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Select borrower", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(q, { q = it }, placeholder = { Text("Search") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small)
                OutlinedButton({ pickBorrower = false; onAddBorrower() }, Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.PersonAdd, null); Spacer(Modifier.size(8.dp)); Text("Add new borrower")
                }
                val list = borrowers.filter { q.isBlank() || it.name.contains(q, true) || it.phone.contains(q) || it.hostel.contains(q, true) }
                LazyColumn(Modifier.height(320.dp)) {
                    items(list, key = { it.id }) { b ->
                        Row(
                            Modifier.fillMaxWidth().clickable { borrowerId = b.id; pickBorrower = false }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Avatar(b.name, b.photo)
                            Column {
                                Text(b.name, style = MaterialTheme.typography.titleSmall)
                                Text(listOf(b.hostel, b.branch, b.phone).filter { it.isNotBlank() }.joinToString(" • "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
