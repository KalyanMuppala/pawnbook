package app.pawnbook.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.sp
import app.pawnbook.ui.components.FloatingBlobs
import app.pawnbook.ui.components.ProgressRing
import app.pawnbook.ui.components.appear
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pawnbook.data.EventType
import app.pawnbook.data.LoanView
import app.pawnbook.domain.Analytics
import app.pawnbook.domain.DisplayStatus
import app.pawnbook.reminders.Reminders
import app.pawnbook.ui.components.AnimatedMoney
import app.pawnbook.ui.components.AppCard
import app.pawnbook.ui.components.EmptyState
import app.pawnbook.ui.components.IconTile
import app.pawnbook.ui.components.SectionHeader
import app.pawnbook.ui.theme.AppTheme
import app.pawnbook.util.dayToDate
import app.pawnbook.util.fmtDayShort
import app.pawnbook.util.rupees
import app.pawnbook.util.todayDay
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max

@Composable
fun HomeScreen(
    loans: List<LoanView>?,
    lender: String,
    onOpenLoan: (Long) -> Unit,
    onNewLoan: () -> Unit,
    onSeeLoans: (filter: String) -> Unit,
    onAsk: () -> Unit,
    onSettings: () -> Unit,
    onRemind: (Long) -> Unit,
    onImport: () -> Unit = {},
) {
    // Ask for notification permission once (Android 13+).
    val ctx = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(ctx)) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val today = todayDay()
    val all = loans.orEmpty()
    val t = remember(all) { Analytics.totals(all, today) }
    val months = remember(all) { Analytics.byMonth(all, today, 6) }
    val attention = remember(all) {
        all.filter { it.outstanding && (it.summary.status == DisplayStatus.OVERDUE || it.summary.daysToDue in 0..7) }
            .sortedBy { it.summary.daysToDue }
    }
    val activity = remember(all) { recentActivity(all) }
    val example = remember(all) { app.pawnbook.ai.AskSuggestions.forData(all).first() }
    val monthCollected = remember(all) {
        val m = java.time.YearMonth.from(dayToDate(today))
        all.sumOf { v -> v.events.filter { it.type == EventType.PAYMENT && java.time.YearMonth.from(dayToDate(it.day)) == m }.sumOf { it.amount } }
    }
    val monthDue = remember(all) {
        val end = java.time.YearMonth.from(dayToDate(today)).atEndOfMonth().toEpochDay()
        all.filter { it.outstanding && it.loan.dueDay <= end }.sumOf { it.summary.totalDue }
    }
    val badges = remember(all) { app.pawnbook.domain.Achievements.badges(all) }
    val streak = remember(all) { app.pawnbook.domain.Achievements.onTimeStreak(all) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") { Header(lender, onSettings) }
        item(key = "hero") { HeroCard(t, monthCollected, monthDue, streak) }
        item(key = "ask") { AskBar(example, onAsk) }

        if (loans != null && all.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    Icons.Rounded.Savings, "Record your first loan",
                    "Add who borrowed, how much, the device you're holding and when it's due. PawnBook does the interest maths and reminds you.",
                    action = "New loan", onAction = onNewLoan,
                )
            }
            item(key = "import") {
                androidx.compose.material3.TextButton(onImport, Modifier.fillMaxWidth()) { Text("📂  Have old records? Import them") }
            }
            return@LazyColumn
        }

        item(key = "stats") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    Icons.Rounded.WarningAmber, "Overdue", t.overdueAmount.rupees(), "${t.overdueCount} loan${if (t.overdueCount == 1) "" else "s"}",
                    tint = if (t.overdueCount > 0) AppTheme.extra.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                    container = if (t.overdueCount > 0) AppTheme.extra.dangerContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f), onClick = { onSeeLoans("OVERDUE") },
                )
                StatTile(
                    Icons.Rounded.Event, "Due soon", t.dueWeekAmount.rupees(), "${t.dueWeekCount} loan${if (t.dueWeekCount == 1) "" else "s"} this week",
                    tint = AppTheme.extra.warning, container = AppTheme.extra.warningContainer,
                    modifier = Modifier.weight(1f), onClick = { onSeeLoans("SOON") },
                )
                StatTile(
                    Icons.Rounded.Smartphone, "Holding", "${t.devicesHeld}", "device${if (t.devicesHeld == 1) "" else "s"} with you",
                    tint = MaterialTheme.colorScheme.primary, container = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.weight(1f), onClick = { onSeeLoans("OPEN") },
                )
            }
        }

        if (attention.isNotEmpty()) {
            item(key = "attention-h") { SectionHeader("Needs attention", action = "See all", onAction = { onSeeLoans("OPEN") }) }
            items(attention.take(5), key = { "a" + it.loan.id }) { v ->
                LoanCard(v, onClick = { onOpenLoan(v.loan.id) }, onRemind = { onRemind(v.loan.id) }, modifier = Modifier.animateItem().appear(attention.indexOf(v)))
            }
        } else if (loans != null) {
            item(key = "clear") {
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        IconTile(Icons.Rounded.TaskAlt, AppTheme.extra.success, AppTheme.extra.successContainer)
                        Column(Modifier.weight(1f)) {
                            Text("All clear", style = MaterialTheme.typography.titleMedium)
                            Text("Nothing is overdue or due in the next 7 days.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        if (all.isNotEmpty()) {
            item(key = "badges-h") { SectionHeader("Your badges") }
            item(key = "badges") { BadgesRow(badges) }
            item(key = "chart") {
                AppCard {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) {
                            Text("Interest earned", style = MaterialTheme.typography.titleMedium)
                            Text("Received in the last 6 months", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(months.sumOf { it.earned }.rupees(), style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(Modifier.height(16.dp))
                    EarningsChart(months)
                }
            }
        }

        if (activity.isNotEmpty()) {
            item(key = "activity-h") { SectionHeader("Recent activity") }
            item(key = "activity") {
                AppCard(padding = PaddingValues(vertical = 6.dp)) {
                    activity.forEach { a -> ActivityRow(a) { onOpenLoan(a.loanId) } }
                }
            }
        }
    }
}

@Composable
private fun Header(lender: String, onSettings: () -> Unit) {
    val hour = LocalTime.now().hour
    val greet = when { hour < 12 -> "Good morning"; hour < 17 -> "Good afternoon"; else -> "Good evening" }
    val date = dayToDate(todayDay()).format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH))
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(date.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text((if (lender.isBlank()) greet else "$greet, ${lender.substringBefore(' ')}") + " 👋", style = MaterialTheme.typography.headlineSmall)
        }
        IconButton(onSettings) { Icon(Icons.Rounded.Settings, "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun HeroCard(t: Analytics.Totals, monthCollected: Long, monthDue: Long, streak: Int) {
    val x = AppTheme.extra
    val fraction = if (monthCollected + monthDue <= 0) 0f else monthCollected.toFloat() / (monthCollected + monthDue)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(30.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Box(
            Modifier.fillMaxWidth()
                .background(Brush.linearGradient(listOf(x.heroTop, x.heroBottom), start = Offset(0f, 0f), end = Offset(1000f, 900f))),
        ) {
            FloatingBlobs(listOf(x.heroAccent, Color(0xFF3FA9F5)), Modifier.matchParentSize())
            Column(Modifier.padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("To collect", color = x.onHeroMuted, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    if (streak > 0) {
                        Text(
                            "🔥 $streak on time", color = x.onHero, style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f)).padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        AnimatedMoney(t.toCollect, MaterialTheme.typography.displayMedium, color = x.onHero, modifier = Modifier.padding(top = 2.dp))
                        Text(
                            "${t.openCount} open loan${if (t.openCount == 1) "" else "s"} · interest ${t.interestPending.rupees()}",
                            color = x.onHeroMuted, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    ProgressRing(
                        fraction, 84.dp, 9.dp, listOf(Color(0xFFFFE27A), Color(0xFFFF9A5B), Color(0xFFFFE27A)), Color.White.copy(alpha = 0.18f),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${(fraction * 100).toInt()}%", color = x.onHero, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                            Text("this month", color = x.onHeroMuted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.14f)).padding(14.dp),
                ) {
                    HeroStat("Collected this month", monthCollected.rupees(), Modifier.weight(1f))
                    HeroStat("Earned all time", t.earnedAllTime.rupees(), Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun BadgesRow(badges: List<app.pawnbook.domain.Badge>) {
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(badges.size) { i ->
            val b = badges[i]
            val tint = AppTheme.extra.party[i % AppTheme.extra.party.size]
            Column(
                Modifier.width(112.dp).clip(RoundedCornerShape(22.dp))
                    .background(if (b.unlocked) tint.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerLowest)
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ProgressRing(b.progress, 52.dp, 5.dp, listOf(tint, tint), MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Text(b.emoji, fontSize = 22.sp, modifier = Modifier.alpha(if (b.unlocked) 1f else 0.45f))
                }
                Text(b.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (b.unlocked) "Unlocked" else "${(b.progress * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall, color = if (b.unlocked) tint else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HeroStat(label: String, value: String, modifier: Modifier) {
    val x = AppTheme.extra
    Column(modifier) {
        Text(label, color = x.onHeroMuted, style = MaterialTheme.typography.labelMedium)
        Text(value, color = x.onHero, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun AskBar(example: String, onAsk: () -> Unit) {
    AppCard(onClick = onAsk, padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(36.dp).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, AppTheme.extra.heroTop))),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(19.dp)) }
            Column(Modifier.weight(1f)) {
                Text("Ask PawnBook", style = MaterialTheme.typography.titleSmall)
                Text("“$example”", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StatTile(icon: ImageVector, label: String, value: String, sub: String, tint: Color, container: Color, modifier: Modifier, onClick: () -> Unit) {
    AppCard(modifier = modifier, onClick = onClick, padding = PaddingValues(12.dp), color = container.copy(alpha = if (AppTheme.extra.dark) 0.55f else 0.75f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconTile(icon, Color.White, tint, size = 28.dp, iconSize = 16.dp)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(10.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Single-series bar chart: interest received per month. Tap a bar to read its value. */
@Composable
private fun EarningsChart(months: List<Analytics.MonthTotal>) {
    if (months.isEmpty()) return
    var selected by rememberSaveable { mutableIntStateOf(months.indexOfLast { it.earned > 0 }.takeIf { it >= 0 } ?: months.lastIndex) }
    val bar = AppTheme.extra.chartBar
    val baseline = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val selectedLabelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
    val valueStyle = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurface)
    val measurer = rememberTextMeasurer()
    val maxValue = max(1L, months.maxOf { it.earned })
    val description = "Interest earned by month: " + months.joinToString(", ") { "${monthName(it)} ${it.earned.rupees()}" }

    Canvas(
        Modifier.fillMaxWidth().height(150.dp)
            .semantics { contentDescription = description }
            .pointerInput(months) {
                detectTapGestures { p -> selected = (p.x / (size.width / months.size)).toInt().coerceIn(0, months.lastIndex) }
            },
    ) {
        val slot = size.width / months.size
        val barW = minOf(slot * 0.42f, 28.dp.toPx())
        val labelH = 22.dp.toPx()
        val valueH = 22.dp.toPx()
        val plotH = size.height - labelH - valueH
        val baseY = valueH + plotH
        val r = 4.dp.toPx()

        drawLine(baseline, Offset(0f, baseY), Offset(size.width, baseY), strokeWidth = 1.dp.toPx())
        months.forEachIndexed { i, m ->
            val cx = slot * i + slot / 2
            val h = if (m.earned <= 0) 2.dp.toPx() else max(4.dp.toPx(), plotH * (m.earned.toFloat() / maxValue))
            val top = baseY - h
            val path = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = cx - barW / 2, top = top, right = cx + barW / 2, bottom = baseY,
                        topLeftCornerRadius = CornerRadius(minOf(r, h / 2)), topRightCornerRadius = CornerRadius(minOf(r, h / 2)),
                        bottomLeftCornerRadius = CornerRadius.Zero, bottomRightCornerRadius = CornerRadius.Zero,
                    ),
                )
            }
            drawPath(path, if (i == selected) bar else bar.copy(alpha = 0.72f))

            val label = measurer.measure(monthName(m), if (i == selected) selectedLabelStyle else labelStyle)
            drawText(label, topLeft = Offset(cx - label.size.width / 2f, baseY + 6.dp.toPx()))

            if (i == selected) {
                val v = measurer.measure(m.earned.rupees(), valueStyle)
                val x = (cx - v.size.width / 2f).coerceIn(0f, size.width - v.size.width)
                drawText(v, topLeft = Offset(x, top - v.size.height - 4.dp.toPx()))
            }
        }
    }
}

private fun monthName(m: Analytics.MonthTotal) = m.month.month.name.take(3).lowercase().replaceFirstChar(Char::uppercase)

private data class Activity(val loanId: Long, val day: Long, val order: Long, val title: String, val amount: Long, val kind: EventType?)

private fun recentActivity(loans: List<LoanView>): List<Activity> {
    val items = mutableListOf<Activity>()
    loans.forEach { v ->
        val first = v.borrower.firstName
        items += Activity(v.loan.id, v.loan.startDay, v.loan.createdAt, "Lent to ${v.borrower.name}", v.loan.principal, null)
        v.events.forEach { e ->
            when (e.type) {
                EventType.PAYMENT -> items += Activity(v.loan.id, e.day, e.createdAt, "Received from $first", e.amount, EventType.PAYMENT)
                EventType.TOPUP -> items += Activity(v.loan.id, e.day, e.createdAt, "Lent more to $first", e.amount, EventType.TOPUP)
                EventType.CLOSED -> items += Activity(v.loan.id, e.day, e.createdAt, "$first's loan settled", 0, EventType.CLOSED)
                else -> Unit
            }
        }
    }
    return items.sortedWith(compareByDescending<Activity> { it.day }.thenByDescending { it.order }).take(6)
}

@Composable
private fun ActivityRow(a: Activity, onClick: () -> Unit) {
    val x = AppTheme.extra
    val (icon, tint, bg) = when (a.kind) {
        EventType.PAYMENT -> Triple(Icons.Rounded.Payments, x.success, x.successContainer)
        EventType.CLOSED -> Triple(Icons.Rounded.CheckCircle, x.success, x.successContainer)
        else -> Triple(Icons.Rounded.Add, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh)
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconTile(icon, tint, bg, size = 34.dp, iconSize = 18.dp)
        Column(Modifier.weight(1f)) {
            Text(a.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(a.day.fmtDayShort(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (a.amount > 0) {
            Text(
                (if (a.kind == EventType.PAYMENT) "+" else "") + a.amount.rupees(),
                style = MaterialTheme.typography.titleSmall,
                color = if (a.kind == EventType.PAYMENT) x.success else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
