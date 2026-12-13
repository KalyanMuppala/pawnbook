package app.pawnbook.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pawnbook.data.LoanView
import app.pawnbook.domain.DisplayStatus
import app.pawnbook.ui.components.Avatar
import app.pawnbook.ui.components.EmptyState
import app.pawnbook.ui.components.StatusChip
import app.pawnbook.ui.theme.style
import app.pawnbook.util.fmtDay
import app.pawnbook.util.relativeDue
import app.pawnbook.util.rupees
import java.time.LocalTime

@Composable
fun DashboardScreen(loans: List<LoanView>?, lender: String, onOpenLoan: (Long) -> Unit, onNewLoan: () -> Unit, onSeeAll: () -> Unit) {
    // Ask for notification permission once (Android 13+).
    val ctx = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !app.pawnbook.reminders.Reminders.canNotify(ctx)) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val open = loans.orEmpty().filter { it.deviceHeld }
    val moneyOut = open.sumOf { it.summary.principalOutstanding }
    val interestPending = open.sumOf { it.summary.interestDue }
    val overdue = open.filter { it.summary.status == DisplayStatus.OVERDUE }
    val dueWeek = open.filter { it.summary.status != DisplayStatus.OVERDUE && it.summary.daysToDue in 0..7 }
    val earned = loans.orEmpty().sumOf { it.summary.interestPaid }
    val devices = open.count { it.collateral != null }
    val attention = (overdue + dueWeek).sortedBy { it.summary.daysToDue }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            val hour = LocalTime.now().hour
            val greet = when { hour < 12 -> "Good morning"; hour < 17 -> "Good afternoon"; else -> "Good evening" }
            Column(Modifier.padding(top = 8.dp)) {
                Text(if (lender.isBlank()) greet else "$greet, ${lender.substringBefore(' ')}", style = MaterialTheme.typography.headlineSmall)
                Text("Here's where your money stands", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            ) {
                Box(
                    Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF0B6E4F), Color(0xFF0F8F67)))).padding(22.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Money out in the field", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge)
                        Text(moneyOut.rupees(), color = Color.White, style = MaterialTheme.typography.displaySmall)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            HeroStat("Interest pending", interestPending.rupees())
                            HeroStat("Interest earned", earned.rupees())
                        }
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(Icons.Rounded.WarningAmber, "Overdue", overdue.sumOf { it.summary.totalDue }.rupees(), "${overdue.size} loan${if (overdue.size == 1) "" else "s"}", warn = overdue.isNotEmpty(), modifier = Modifier.weight(1f))
                StatTile(Icons.Rounded.AccountBalanceWallet, "Due in 7 days", dueWeek.sumOf { it.summary.totalDue }.rupees(), "${dueWeek.size} loan${if (dueWeek.size == 1) "" else "s"}", modifier = Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(Icons.Rounded.PhoneAndroid, "Devices held", "$devices", "in your custody", modifier = Modifier.weight(1f))
                StatTile(Icons.Rounded.Savings, "Open loans", "${open.size}", "${loans.orEmpty().count { it.loan.status == app.pawnbook.data.LoanStatus.CLOSED }} closed", modifier = Modifier.weight(1f))
            }
        }

        if (loans != null && loans.isEmpty()) {
            item {
                EmptyState(Icons.Rounded.Savings, "No loans yet", "Tap “New loan” to record your first loan and the device you're holding.")
            }
        } else if (attention.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Needs attention", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text("See all", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clickable(onClick = onSeeAll).padding(4.dp))
                }
            }
            items(attention.take(8), key = { it.loan.id }) { LoanCard(it) { onOpenLoan(it.loan.id) } }
        } else if (loans != null) {
            item {
                EmptyState(Icons.Rounded.TaskAlt, "All clear", "Nothing is overdue or due in the next 7 days.")
            }
        }
    }
}

@Composable
private fun HeroStat(label: String, value: String) {
    Column {
        Text(label, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium)
        Text(value, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun StatTile(icon: ImageVector, label: String, value: String, sub: String, modifier: Modifier = Modifier, warn: Boolean = false) {
    val tint = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Card(
        modifier, shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, color = if (warn) tint else MaterialTheme.colorScheme.onSurface)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun LoanCard(v: LoanView, onClick: () -> Unit) {
    val s = v.summary
    Card(
        onClick = onClick, shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(0.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(v.borrower.name, v.borrower.photo)
                Column(Modifier.weight(1f)) {
                    Text(v.borrower.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    val sub = listOfNotNull(v.collateral?.title, v.borrower.hostel.takeIf { it.isNotBlank() }).joinToString(" • ")
                    if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        if (s.status == DisplayStatus.CLOSED) v.loan.principal.rupees() else s.totalDue.rupees(),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        if (s.status == DisplayStatus.CLOSED) "lent" else "to collect",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusChip(s.status)
                Spacer(Modifier.weight(1f))
                Text(
                    when (s.status) {
                        DisplayStatus.CLOSED -> "Closed ${(v.loan.closedDay ?: v.loan.dueDay).fmtDay()}"
                        else -> "Due ${v.loan.dueDay.fmtDay()} • ${relativeDue(s.daysToDue)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (s.status == DisplayStatus.OVERDUE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private enum class LoanFilter(val label: String) { OPEN("Open"), OVERDUE("Overdue"), SOON("Due soon"), CLOSED("Closed"), ALL("All") }

@Composable
fun LoansScreen(loans: List<LoanView>?, onOpenLoan: (Long) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(LoanFilter.OPEN) }
    val list = loans.orEmpty()
        .filter {
            when (filter) {
                LoanFilter.OPEN -> it.deviceHeld
                LoanFilter.OVERDUE -> it.summary.status == DisplayStatus.OVERDUE
                LoanFilter.SOON -> it.summary.status == DisplayStatus.DUE_SOON
                LoanFilter.CLOSED -> it.summary.status == DisplayStatus.CLOSED
                LoanFilter.ALL -> true
            }
        }
        .filter {
            query.isBlank() || listOf(it.borrower.name, it.borrower.phone, it.borrower.hostel, it.borrower.room, it.borrower.rollNo, it.collateral?.title.orEmpty(), it.collateral?.imei.orEmpty())
                .any { f -> f.contains(query, ignoreCase = true) }
        }
        .sortedWith(compareBy({ it.summary.status == DisplayStatus.CLOSED }, { it.loan.dueDay }))

    Column(Modifier.fillMaxSize()) {
        Text("Loans", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp))
        SearchBar(query, { query = it }, "Search name, phone, hostel, device, IMEI", Modifier.padding(16.dp, 12.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(LoanFilter.entries) { f ->
                FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
            }
        }
        if (loans != null && list.isEmpty()) {
            EmptyState(Icons.Rounded.Search, "Nothing here", if (loans.isEmpty()) "Your loans will appear here." else "No loans match this filter.", Modifier.padding(top = 32.dp))
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(list, key = { it.loan.id }) { LoanCard(it) { onOpenLoan(it.loan.id) } }
        }
    }
}

@Composable
fun SearchBar(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true,
        placeholder = { Text(hint, maxLines = 1) },
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = { if (value.isNotEmpty()) IconButton({ onChange("") }) { Icon(Icons.Rounded.Close, "Clear") } },
        modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(50),
    )
}
