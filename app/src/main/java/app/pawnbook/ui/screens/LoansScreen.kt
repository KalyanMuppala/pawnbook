package app.pawnbook.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import app.pawnbook.ui.components.appear
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pawnbook.data.LoanStatus
import app.pawnbook.data.LoanView
import app.pawnbook.domain.DisplayStatus
import app.pawnbook.ui.components.AppCard
import app.pawnbook.ui.components.Avatar
import app.pawnbook.ui.components.EmptyState
import app.pawnbook.ui.components.ProgressTrack
import app.pawnbook.ui.components.ScreenHeader
import app.pawnbook.ui.components.StatusPill
import app.pawnbook.ui.components.deviceIcon
import app.pawnbook.ui.theme.AppTheme
import app.pawnbook.ui.theme.style
import app.pawnbook.util.fmtDayShort
import app.pawnbook.util.rupees

enum class LoanFilter(val label: String) { OPEN("Open"), OVERDUE("Overdue"), SOON("Due soon"), CLOSED("Closed"), ALL("All") }

private enum class SortBy(val label: String) { DUE("Due date"), AMOUNT("Amount to collect"), NAME("Name"), NEWEST("Newest first") }

private fun LoanFilter.matches(v: LoanView) = when (this) {
    LoanFilter.OPEN -> v.outstanding
    LoanFilter.OVERDUE -> v.summary.status == DisplayStatus.OVERDUE
    LoanFilter.SOON -> v.outstanding && v.summary.status != DisplayStatus.OVERDUE && v.summary.daysToDue in 0..7
    LoanFilter.CLOSED -> v.summary.status == DisplayStatus.CLOSED
    LoanFilter.ALL -> true
}

@Composable
fun LoansScreen(loans: List<LoanView>?, initialFilter: String?, onOpenLoan: (Long) -> Unit, onRemind: (Long) -> Unit, onNewLoan: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable(initialFilter) { mutableStateOf(initialFilter?.let { runCatching { LoanFilter.valueOf(it) }.getOrNull() } ?: LoanFilter.OPEN) }
    var sort by rememberSaveable { mutableStateOf(SortBy.DUE) }
    var sortMenu by remember { mutableStateOf(false) }
    val all = loans.orEmpty()

    val list = all.filter { filter.matches(it) }
        .filter {
            query.isBlank() || listOf(
                it.borrower.name, it.borrower.phone, it.borrower.hostel, it.borrower.room, it.borrower.branch, it.borrower.rollNo,
                it.collateral?.title.orEmpty(), it.collateral?.imei.orEmpty(), "#${it.loan.id}",
            ).any { f -> f.contains(query.trim(), ignoreCase = true) }
        }
        .let { l ->
            when (sort) {
                SortBy.DUE -> l.sortedWith(compareBy({ it.summary.status == DisplayStatus.CLOSED }, { it.loan.dueDay }))
                SortBy.AMOUNT -> l.sortedByDescending { if (it.outstanding) it.summary.totalDue else 0 }
                SortBy.NAME -> l.sortedBy { it.borrower.name.lowercase() }
                SortBy.NEWEST -> l.sortedByDescending { it.loan.startDay }
            }
        }
    val open = all.count { it.outstanding }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Loans", "$open open · ${all.count { it.loan.status == LoanStatus.CLOSED }} closed") {
            Box {
                IconButton({ sortMenu = true }) { Icon(Icons.Rounded.SwapVert, "Sort") }
                DropdownMenu(sortMenu, { sortMenu = false }) {
                    SortBy.entries.forEach { s ->
                        DropdownMenuItem(
                            text = { Text(s.label, fontWeight = if (s == sort) FontWeight.Bold else FontWeight.Normal) },
                            onClick = { sort = s; sortMenu = false },
                        )
                    }
                }
            }
        }
        SearchField(query, { query = it }, "Name, hostel, device, IMEI or #loan", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(LoanFilter.entries) { f ->
                val count = all.count { f.matches(it) }
                FilterChip(
                    selected = filter == f, onClick = { filter = f },
                    label = { Text(if (count > 0) "${f.label} · $count" else f.label) },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    border = if (filter == f) null else FilterChipDefaults.filterChipBorder(enabled = true, selected = false, borderColor = MaterialTheme.colorScheme.outlineVariant),
                )
            }
        }
        if (loans != null && list.isEmpty()) {
            if (all.isEmpty()) EmptyState(Icons.Rounded.ReceiptLong, "No loans yet", "Your loans will show up here.", Modifier.padding(top = 24.dp), "New loan", onNewLoan)
            else EmptyState(Icons.Rounded.Search, "Nothing here", "No loans match this filter or search.", Modifier.padding(top = 24.dp))
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(list, key = { _, v -> v.loan.id }) { i, v ->
                LoanCard(v, onClick = { onOpenLoan(v.loan.id) }, onRemind = { onRemind(v.loan.id) }, modifier = Modifier.animateItem().appear(i))
            }
        }
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true,
        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = { if (value.isNotEmpty()) IconButton({ onChange("") }) { Icon(Icons.Rounded.Close, "Clear") } },
        modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(50),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
    )
}

fun statusLabel(v: LoanView): String {
    val d = v.summary.daysToDue
    return when (v.summary.status) {
        DisplayStatus.OVERDUE -> "${-d} day${if (d == -1) "" else "s"} late"
        DisplayStatus.CLOSED -> "Settled"
        DisplayStatus.DEFAULTED -> "Defaulted"
        else -> if (v.summary.totalDue <= 0) "Paid up · settle to close" else when (d) {
            0 -> "Due today"
            1 -> "Due tomorrow"
            else -> "Due in $d days"
        }
    }
}

@Composable
fun LoanCard(v: LoanView, onClick: () -> Unit, modifier: Modifier = Modifier, onRemind: (() -> Unit)? = null) {
    val s = v.summary
    val st = s.status.style()
    val closed = s.status == DisplayStatus.CLOSED
    AppCard(modifier = modifier, onClick = onClick, padding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box {
                Avatar(v.borrower.name, v.borrower.photo, 46.dp)
                v.collateral?.let { c ->
                    Box(
                        Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp).size(22.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(2.dp)
                            .clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) { Icon(deviceIcon(c.category), null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            Column(Modifier.weight(1f)) {
                Text(v.borrower.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(v.collateral?.title, v.borrower.hostel.takeIf { it.isNotBlank() }).joinToString(" · ").ifBlank { "Loan #${v.loan.id}" }
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(if (closed) s.totalLent.rupees() else s.totalDue.rupees(), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (closed) "earned ${s.earned.rupees()}" else "to collect", style = MaterialTheme.typography.bodySmall,
                    color = if (closed) AppTheme.extra.success else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        ProgressTrack(if (closed) 1f else s.repaidFraction, color = if (closed) AppTheme.extra.success else st.fg, height = 5.dp)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill(s.status, label = statusLabel(v))
            Spacer(Modifier.weight(1f))
            Text(
                if (closed) "Settled ${(v.loan.closedDay ?: v.loan.dueDay).fmtDayShort()}" else "Due ${v.loan.dueDay.fmtDayShort()}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (onRemind != null && v.isOpen && (s.status == DisplayStatus.OVERDUE || s.status == DisplayStatus.DUE_SOON)) {
                Row(
                    Modifier.padding(start = 10.dp).clip(RoundedCornerShape(50))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50))
                        .clickable(onClick = onRemind).padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Remind", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
