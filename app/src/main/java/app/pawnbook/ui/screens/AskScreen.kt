package app.pawnbook.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.pawnbook.ai.AskSuggestions
import app.pawnbook.ai.AskViewModel
import app.pawnbook.ai.ChatItem
import app.pawnbook.ai.Link
import app.pawnbook.ai.QuickAnswer
import app.pawnbook.ai.QuickKind
import app.pawnbook.ai.Role
import app.pawnbook.ai.RowTone
import app.pawnbook.data.AiSettings
import app.pawnbook.data.LoanView
import app.pawnbook.ui.components.AppCard
import app.pawnbook.ui.components.ScreenHeader
import app.pawnbook.ui.theme.AppTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskScreen(
    ask: AskViewModel, ai: AiSettings, loans: List<LoanView>?,
    onOpenLoan: (Long) -> Unit, onOpenBorrower: (Long) -> Unit, onSetup: () -> Unit,
) {
    val items by ask.items.collectAsState()
    val busy by ask.busy.collectAsState()
    var input by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    val suggestions = remember(loans) { AskSuggestions.forData(loans.orEmpty()) }
    fun send(q: String) { if (q.isNotBlank() && !busy) { ask.ask(q); input = "" } }

    // Keep the newest message in view while it streams.
    val lastText = items.lastOrNull()?.let { it.text.length + (it.quick?.rows?.size ?: 0) + (if (it.error != null) 1 else 0) }
    LaunchedEffect(items.size, lastText) { if (items.isNotEmpty()) list.animateScrollToItem(items.lastIndex) }

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenHeader("Ask", if (ai.ready) "From your PawnBook data" else "Instant answers · AI is off") {
            ModelBadge(ai, onSetup)
            if (items.isNotEmpty()) IconButton({ ask.clear() }) { Icon(Icons.Rounded.DeleteSweep, "Clear chat") }
        }
        LazyColumn(
            Modifier.weight(1f), state = list,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (items.isEmpty()) {
                item("intro") { Intro(ai, suggestions, onQuick = { ask.quick(it) }, onAsk = ::send, onSetup = onSetup) }
            }
            items(items, key = { it.id }) { item ->
                when (item.role) {
                    Role.USER -> UserBubble(item.text)
                    Role.ASSISTANT -> AssistantMessage(
                        item, onOpenLoan = onOpenLoan, onOpenBorrower = onOpenBorrower,
                        onRetry = { ask.retry(item) }, onSetup = onSetup,
                    )
                }
            }
            if (items.isNotEmpty() && !busy) {
                item("chips") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickKind.entries.take(4).forEach { k -> QuickChip(k.label) { ask.quick(k) } }
                    }
                }
            }
        }
        InputBar(
            input, { input = it }, busy,
            placeholder = if (ai.ready) "Ask about your loans…" else "Ask about a person, e.g. “Ravi”",
            onSend = { send(input) }, onStop = { ask.stop() },
        )
    }
}

@Composable
private fun ModelBadge(ai: AiSettings, onClick: () -> Unit) {
    val x = AppTheme.extra
    Row(
        Modifier.padding(end = 6.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(if (ai.ready) x.success else MaterialTheme.colorScheme.outline))
        Text(
            if (ai.ready) ai.model.substringBefore(':').ifBlank { ai.model } else "Set up AI",
            style = MaterialTheme.typography.labelMedium, maxLines = 1,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Intro(ai: AiSettings, suggestions: List<String>, onQuick: (QuickKind) -> Unit, onAsk: (String) -> Unit, onSetup: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, AppTheme.extra.heroTop))),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
            Text("What would you like to know?", style = MaterialTheme.typography.titleLarge)
            Text(
                "Every amount comes straight from your records and the interest engine.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text("INSTANT ANSWERS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickKind.entries.forEach { k -> QuickChip(k.label) { onQuick(k) } }
        }
        if (ai.ready) {
            Text("TRY ASKING", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestions.forEach { s ->
                    AppCard(onClick = { onAsk(s) }, padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(s, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        } else {
            AppCard(onClick = onSetup) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text("Ask anything with free AI", style = MaterialTheme.typography.titleSmall)
                        Text("Connect Ollama on your computer (free) or Ollama Cloud.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun QuickChip(label: String, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick, label = { Text(label) }, shape = RoundedCornerShape(50),
        colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = AppTheme.extra.cardBorder),
    )
}

@Composable
private fun UserBubble(text: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Text(
            text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.widthIn(max = 300.dp)
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp))
                .background(MaterialTheme.colorScheme.primary).padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantMessage(item: ChatItem, onOpenLoan: (Long) -> Unit, onOpenBorrower: (Long) -> Unit, onRetry: () -> Unit, onSetup: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(15.dp)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (item.working != null && item.text.isEmpty()) WorkingDots(item.working)
            if (item.text.isNotEmpty()) {
                Text(rich(item.text + if (item.streaming) " ▍" else ""), style = MaterialTheme.typography.bodyLarge)
            }
            item.quick?.let { QuickCard(it, onOpenLoan, onOpenBorrower) }
            if (!item.streaming && item.facts.isNotEmpty()) MathsCard(item.facts)
            item.error?.let { err ->
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(AppTheme.extra.dangerContainer).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.ErrorOutline, null, tint = AppTheme.extra.danger, modifier = Modifier.size(20.dp))
                    Text(err, style = MaterialTheme.typography.bodySmall, color = AppTheme.extra.danger, modifier = Modifier.weight(1f))
                    TextButton(onRetry) { Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp)); Text(" Retry") }
                }
            }
            if (item.needsSetup) {
                TextButton(onSetup, contentPadding = PaddingValues(horizontal = 0.dp)) { Text("Set up the AI assistant →") }
            }
            if (item.links.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item.links.forEach { l -> LinkChip(l, onOpenLoan, onOpenBorrower) }
                }
            }
            if (!item.streaming && (item.meta != null || item.text.isNotEmpty())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    item.meta?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f)) }
                        ?: Spacer(Modifier.weight(1f))
                    if (item.text.isNotEmpty()) {
                        IconButton({ clipboard.setText(AnnotatedString(item.text)) }, Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.ContentCopy, "Copy answer", Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/** The exact figures behind an answer, so money answers can always be checked. */
@Composable
private fun MathsCard(facts: List<String>) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable { open = !open }.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            if (open) "How PawnBook worked it out" else "Show the maths",
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        )
        if (open) facts.forEach { f -> Text("•  $f", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun WorkingDots(label: String) {
    val t = rememberInfiniteTransition(label = "dots")
    val a by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "alpha")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
        repeat(3) { i -> Box(Modifier.size(7.dp).alpha(if (i == 1) a else 1.35f - a).clip(CircleShape).background(MaterialTheme.colorScheme.primary)) }
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun QuickCard(q: QuickAnswer, onOpenLoan: (Long) -> Unit, onOpenBorrower: (Long) -> Unit) {
    val x = AppTheme.extra
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(q.headline, style = MaterialTheme.typography.titleMedium)
        if (q.rows.isNotEmpty()) {
            AppCard(padding = PaddingValues(vertical = 4.dp)) {
                q.rows.forEach { r ->
                    val tone = when (r.tone) {
                        RowTone.GOOD -> x.success
                        RowTone.WARN -> x.warning
                        RowTone.BAD -> x.danger
                        RowTone.NEUTRAL -> MaterialTheme.colorScheme.onSurface
                    }
                    val click: (() -> Unit)? = r.loanId?.let { id -> { onOpenLoan(id) } } ?: r.borrowerId?.let { id -> { onOpenBorrower(id) } }
                    Row(
                        Modifier.fillMaxWidth().then(if (click != null) Modifier.clickable(onClick = click) else Modifier).padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(r.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            if (r.detail.isNotBlank()) Text(r.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        r.value?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = tone) }
                    }
                }
            }
        }
        q.footnote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun LinkChip(l: Link, onOpenLoan: (Long) -> Unit, onOpenBorrower: (Long) -> Unit) {
    AssistChip(
        onClick = { l.loanId?.let(onOpenLoan) ?: l.borrowerId?.let(onOpenBorrower) },
        label = { Text(l.label) },
        trailingIcon = { Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(16.dp)) },
        shape = RoundedCornerShape(50),
    )
}

@Composable
private fun InputBar(value: String, onChange: (String) -> Unit, busy: Boolean, placeholder: String, onSend: () -> Unit, onStop: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value,
            // A hardware Enter (or a keyboard without a Send key) sends instead of adding a line.
            { v -> if (v.endsWith("\n") && v.trim().isNotEmpty()) { onChange(v.trimEnd()); onSend() } else onChange(v) },
            modifier = Modifier.weight(1f), placeholder = { Text(placeholder) }, maxLines = 4,
            shape = RoundedCornerShape(26.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend() }),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                unfocusedBorderColor = AppTheme.extra.cardBorder,
            ),
        )
        val canSend = value.isNotBlank()
        Box(
            Modifier.padding(bottom = 4.dp).size(48.dp).clip(CircleShape)
                .background(if (busy || canSend) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                .then(if (!busy && !canSend) Modifier.border(1.dp, AppTheme.extra.cardBorder, CircleShape) else Modifier)
                .clickable(enabled = busy || canSend) { if (busy) onStop() else onSend() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (busy) Icons.Rounded.Stop else Icons.Rounded.ArrowUpward, if (busy) "Stop" else "Send",
                tint = if (busy || canSend) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Light markdown: **bold**, bullet lines. Everything else stays plain text. */
private fun rich(text: String): AnnotatedString = buildAnnotatedString {
    text.lines().forEachIndexed { i, raw ->
        if (i > 0) append("\n")
        var line = raw
        val bullet = Regex("^\\s*([-*•]|\\d+[.)])\\s+").find(line)
        if (bullet != null) {
            append("  •  ")
            line = line.substring(bullet.range.last + 1)
        }
        if (line.trim().startsWith("|")) line = line.trim().trim('|').split('|').joinToString("  ·  ") { it.trim() }.replace(Regex("^[-: ·]+$"), "")
        val parts = line.split("**")
        parts.forEachIndexed { j, part ->
            if (j % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) } else append(part.replace("`", ""))
        }
    }
}
