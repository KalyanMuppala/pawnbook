package app.pawnbook.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pawnbook.data.Borrower
import app.pawnbook.data.Collateral
import app.pawnbook.data.InterestMode
import app.pawnbook.data.Loan
import app.pawnbook.domain.InterestEngine
import app.pawnbook.domain.InterestPolicy
import app.pawnbook.ui.AppViewModel
import app.pawnbook.ui.components.AppCard
import app.pawnbook.ui.components.Avatar
import app.pawnbook.ui.components.BigAmountInput
import app.pawnbook.ui.components.DateField
import app.pawnbook.ui.components.Field
import app.pawnbook.ui.components.IconTile
import app.pawnbook.ui.components.NumberField
import app.pawnbook.ui.components.SectionCard
import app.pawnbook.ui.components.deviceCategories
import app.pawnbook.ui.components.deviceIcon
import app.pawnbook.ui.components.rememberConfirmHaptic
import app.pawnbook.ui.theme.AppTheme
import app.pawnbook.util.fmtDay
import app.pawnbook.util.photoFile
import app.pawnbook.util.rememberCamera
import app.pawnbook.util.rupees
import app.pawnbook.util.todayDay
import coil.compose.AsyncImage

private val modeLabels = listOf(
    InterestMode.DAILY_PER_100 to "Per day (per ₹100)",
    InterestMode.DAILY_FLAT to "Flat ₹ per day",
    InterestMode.PERIOD_PER_100 to "Per month (per ₹100)",
    InterestMode.FIXED to "Fixed amount",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewLoanScreen(
    vm: AppViewModel, borrowers: List<Borrower>, policy: InterestPolicy, initialBorrowerId: Long,
    onBack: () -> Unit, onAddBorrower: (fromContacts: Boolean) -> Unit, onCreated: (Long) -> Unit,
) {
    val context = LocalContext.current
    val haptic = rememberConfirmHaptic()
    var borrowerId by rememberSaveable { mutableStateOf(initialBorrowerId) }
    val borrower = borrowers.firstOrNull { it.id == borrowerId }
    var pickBorrower by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    var amount by rememberSaveable { mutableStateOf("") }
    var startDay by rememberSaveable { mutableStateOf(todayDay()) }
    var dueDay by rememberSaveable { mutableStateOf(todayDay() + policy.defaultDueDays) }
    var notes by rememberSaveable { mutableStateOf("") }

    // Interest: automatic from the house rules unless overridden.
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
    val interestValid = if (mode == InterestMode.FIXED) fixed > 0 else rate > 0
    val canSave = borrower != null && principal > 0 && dueValid && interestValid && !saving
    val estVal = estValue.toLongOrNull() ?: 0L
    val ltvWarn = hasDevice && estVal > 0 && principal > estVal * 0.7

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("New loan") },
                navigationIcon = { IconButton(onBack) { Icon(Icons.Rounded.Close, "Cancel") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shadowElevation = 8.dp, modifier = Modifier.imePadding()) {
                Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    if (borrower == null && principal > 0) {
                        Text("Choose who you're lending to", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    Button(
                        enabled = canSave, shape = RoundedCornerShape(50),
                        onClick = {
                            saving = true
                            haptic()
                            val collateral = if (hasDevice) Collateral(
                                loanId = 0, category = category, brand = brand.trim(), model = model.trim(), imei = imei.trim(),
                                color = color.trim(), condition = condition.trim(), accessories = accessories.trim(),
                                estimatedValue = estVal, storageLocation = storage.trim(), accountSignedOut = signedOut,
                                simRemoved = simRemoved, photos = photos.joinToString("\n"),
                            ) else null
                            vm.createLoan(draft, collateral, onCreated)
                        },
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                    ) {
                        Text(
                            if (principal > 0 && borrower != null) "Give ${principal.rupees()} to ${borrower.firstName}" else "Save loan",
                            style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ---- Who ----
            AppCard(onClick = { pickBorrower = true }, padding = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (borrower != null) {
                        Avatar(borrower.name, borrower.photo, 44.dp)
                        Column(Modifier.weight(1f)) {
                            Text("Lending to", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(borrower.name, style = MaterialTheme.typography.titleMedium)
                        }
                    } else {
                        IconTile(Icons.Rounded.PersonAdd, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer, size = 44.dp)
                        Column(Modifier.weight(1f)) {
                            Text("Who are you lending to?", style = MaterialTheme.typography.titleMedium)
                            Text("Choose someone or add a new person", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Icon(Icons.Rounded.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // ---- How much ----
            AppCard(padding = PaddingValues(vertical = 20.dp, horizontal = 16.dp)) {
                Text("Amount", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(4.dp))
                BigAmountInput(amount, { amount = it })
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                    items(listOf(500L, 1000L, 2000L, 5000L, 10000L)) { q ->
                        FilterChip(principal == q, { amount = q.toString() }, label = { Text(q.rupees()) }, shape = RoundedCornerShape(50))
                    }
                }
            }

            // ---- When ----
            SectionCard("Dates") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DateField("Given on", startDay, { startDay = it; if (dueDay < it) dueDay = it }, Modifier.weight(1f))
                    DateField("Due on", dueDay, { dueDay = it }, Modifier.weight(1f))
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(7, 15, 30, 45, 60, 90)) { d ->
                        FilterChip(dueDay == startDay + d, { dueDay = startDay + d }, label = { Text("$d days") }, shape = RoundedCornerShape(50))
                    }
                }
                if (!dueValid) Text("The due date can't be before the date given.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            // ---- Interest ----
            SectionCard("Interest") {
                if (!custom) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconTile(Icons.Rounded.AutoAwesome, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer, size = 36.dp, iconSize = 18.dp)
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (principal <= 0) "Picked automatically from the amount" else InterestEngine.describe(resolved.mode, resolved.rate, resolved.periodDays, 0),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                if (principal <= 0) "Below ${policy.threshold.rupees()}: per day. ${policy.threshold.rupees()} and above: per month."
                                else if (principal < policy.threshold) "Small loan (below ${policy.threshold.rupees()}) — charged per day"
                                else "${policy.threshold.rupees()} or more — charged per month" + if (resolved.roundUp) ", part of a month counts as a month" else "",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        NumberField(customRate, { customRate = it }, if (customMode == InterestMode.DAILY_FLAT) "₹ per day" else "₹ per ₹100", decimal = true)
                        if (customMode == InterestMode.PERIOD_PER_100) NumberField(customPeriod, { customPeriod = it }, "Period (days)", prefix = null, supporting = "30 = monthly")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Set a different rate for this loan", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(custom, { custom = it })
                }
                NumberField(penalty, { penalty = it }, "Late charge per day after due date", supporting = "Optional")

                AnimatedVisibility(atDue != null && interestValid) {
                    val a = atDue ?: return@AnimatedVisibility
                    Row(
                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.primaryContainer).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("If repaid on ${dueDay.fmtDay()}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text("${a.interestDue.rupees()} interest", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Text(a.totalDue.rupees(), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }

            // ---- Security ----
            SectionCard("Security") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Holding a device", style = MaterialTheme.typography.titleSmall)
                        Text("What you keep until the loan is repaid", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(hasDevice, { hasDevice = it })
                }
                AnimatedVisibility(hasDevice) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(deviceCategories) { c ->
                                FilterChip(category == c, { category = c }, label = { Text(c) }, leadingIcon = { Icon(deviceIcon(c), null, Modifier.size(16.dp)) })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Field(brand, { brand = it }, "Brand", Modifier.weight(1f), placeholder = "Apple")
                            Field(model, { model = it }, "Model", Modifier.weight(1f), placeholder = "iPhone 13")
                        }
                        Field(
                            imei, { imei = it.filter { c -> c.isLetterOrDigit() || c == '/' || c == '-' }.take(40) }, "IMEI / serial number",
                            keyboard = KeyboardType.Ascii, supporting = if (category == "Phone") "Dial *#06# on the phone to see its IMEI" else null,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Field(color, { color = it }, "Colour", Modifier.weight(1f))
                            NumberField(estValue, { estValue = it }, "Worth about", Modifier.weight(1f))
                        }
                        if (ltvWarn) {
                            Row(
                                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(AppTheme.extra.warningContainer).padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.WarningAmber, null, tint = AppTheme.extra.warning, modifier = Modifier.size(20.dp))
                                Text(
                                    "This loan is over 70% of what the device is worth. Selling it may not cover the loan if ${borrower?.firstName ?: "they"} can't repay.",
                                    style = MaterialTheme.typography.bodySmall, color = AppTheme.extra.warning,
                                )
                            }
                        }
                        Field(condition, { condition = it }, "Condition", placeholder = "Scratches, cracks, battery health…")
                        Field(accessories, { accessories = it }, "Accessories you're keeping", placeholder = "Charger, box, cover…")
                        Field(storage, { storage = it }, "Where you keep it", placeholder = "Locker, cupboard…")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(signedOut, { signedOut = !signedOut }, label = { Text("Account signed out") })
                            FilterChip(simRemoved, { simRemoved = !simRemoved }, label = { Text("SIM removed") })
                        }
                        Text("Photos", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                Column(
                                    Modifier.size(88.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainer).clickable { takePhoto() },
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                                ) {
                                    Icon(Icons.Rounded.AddAPhoto, "Add photo", tint = MaterialTheme.colorScheme.primary)
                                    Text("Add", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            items(photos.toList()) { p ->
                                Box {
                                    AsyncImage(photoFile(context, p), null, contentScale = ContentScale.Crop, modifier = Modifier.size(88.dp).clip(MaterialTheme.shapes.medium))
                                    Box(
                                        Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp).clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.55f)).clickable { photos.remove(p) },
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(Icons.Rounded.Close, "Remove photo", tint = Color.White, modifier = Modifier.size(14.dp)) }
                                }
                            }
                        }
                    }
                }
            }

            SectionCard("Notes") { Field(notes, { notes = it }, "Anything worth remembering", singleLine = false, minLines = 2) }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (pickBorrower) {
        var q by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { pickBorrower = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Who are you lending to?", style = MaterialTheme.typography.titleLarge)
                SearchField(q, { q = it }, "Search people")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ pickBorrower = false; onAddBorrower(true) }, Modifier.weight(1f), shape = RoundedCornerShape(50)) {
                        Icon(Icons.Rounded.Contacts, null); Spacer(Modifier.size(6.dp)); Text("From contacts")
                    }
                    OutlinedButton({ pickBorrower = false; onAddBorrower(false) }, Modifier.weight(1f), shape = RoundedCornerShape(50)) {
                        Icon(Icons.Rounded.PersonAdd, null); Spacer(Modifier.size(6.dp)); Text("Type it in")
                    }
                }
                val list = borrowers.filter { q.isBlank() || it.name.contains(q, true) || it.phone.contains(q) || it.hostel.contains(q, true) }
                LazyColumn(Modifier.height(340.dp)) {
                    items(list, key = { it.id }) { b ->
                        Row(
                            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { borrowerId = b.id; pickBorrower = false }.padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Avatar(b.name, b.photo)
                            Column {
                                Text(b.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    listOf(b.hostel, b.branch, b.phone).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
