package app.pawnbook.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TabletMac
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pawnbook.domain.DisplayStatus
import app.pawnbook.ui.theme.AppTheme
import app.pawnbook.ui.theme.style
import app.pawnbook.util.fmtDay
import app.pawnbook.util.photoFile
import app.pawnbook.util.rupees
import coil.compose.AsyncImage
import kotlin.math.abs
import kotlin.math.roundToLong

// ---------- Surfaces ----------

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(16.dp),
    color: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CardDefaults.cardColors(containerColor = color)
    val border = BorderStroke(1.dp, AppTheme.extra.cardBorder)
    val inner: @Composable ColumnScope.() -> Unit = { Column(Modifier.padding(padding), content = content) }
    if (onClick != null) {
        val interaction = remember { MutableInteractionSource() }
        Card(
            onClick = onClick, modifier = modifier.fillMaxWidth().bouncy(interaction), shape = MaterialTheme.shapes.large,
            colors = colors, border = border, interactionSource = interaction, content = inner,
        )
    } else {
        Card(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, colors = colors, border = border, content = inner)
    }
}

/** A titled card with consistent spacing between its rows. */
@Composable
fun SectionCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    AppCard(modifier) {
        if (title != null) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                trailing?.invoke()
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) {
            Text(
                action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onAction).padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

/** Big screen title used by the main tabs. */
@Composable
fun ScreenHeader(title: String, subtitle: String? = null, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        actions()
    }
}

// ---------- Small pieces ----------

@Composable
fun StatusPill(status: DisplayStatus, modifier: Modifier = Modifier, label: String? = null) {
    val st = status.style()
    Row(
        modifier.clip(RoundedCornerShape(50)).background(st.bg).padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(st.fg))
        Text(label ?: st.label, color = st.fg, style = MaterialTheme.typography.labelMedium)
    }
}

/** A tinted rounded square holding an icon. */
@Composable
fun IconTile(icon: ImageVector, tint: Color, container: Color, size: Dp = 40.dp, iconSize: Dp = 22.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(container), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

private val avatarPalette = listOf(
    Color(0xFFD7F3E5) to Color(0xFF0B5A3F),
    Color(0xFFDDE8FF) to Color(0xFF1E3A8A),
    Color(0xFFFDE2D8) to Color(0xFF9A3412),
    Color(0xFFEADCF8) to Color(0xFF5B21B6),
    Color(0xFFFCE7F3) to Color(0xFF9D174D),
    Color(0xFFD8F1F5) to Color(0xFF155E75),
    Color(0xFFFEF3C7) to Color(0xFF92400E),
    Color(0xFFE7EAEE) to Color(0xFF374151),
)

@Composable
fun Avatar(name: String, photo: String?, size: Dp = 44.dp) {
    val context = LocalContext.current
    val hash = name.trim().lowercase().fold(0x811C9DC5.toInt()) { h, c -> (h xor c.code) * 16777619 }
    val (bgLight, fgLight) = avatarPalette[abs(hash % avatarPalette.size)]
    val dark = AppTheme.extra.dark
    val bg = if (dark) fgLight.copy(alpha = 0.45f) else bgLight
    val fg = if (dark) bgLight else fgLight
    Box(Modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        if (photo != null) {
            AsyncImage(model = photoFile(context, photo), contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            val initials = name.trim().split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
            Text(initials.ifBlank { "?" }, color = fg, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.36f).sp)
        }
    }
}

val deviceCategories = listOf("Phone", "Laptop", "Tablet", "Watch", "Earbuds", "Camera", "Console", "Bike", "Other")

fun deviceIcon(category: String): ImageVector = when (category.lowercase()) {
    "phone" -> Icons.Rounded.Smartphone
    "laptop" -> Icons.Rounded.LaptopMac
    "tablet" -> Icons.Rounded.TabletMac
    "watch" -> Icons.Rounded.Watch
    "earbuds" -> Icons.Rounded.Headphones
    "camera" -> Icons.Rounded.PhotoCamera
    "console" -> Icons.Rounded.SportsEsports
    "bike" -> Icons.Rounded.TwoWheeler
    else -> Icons.Rounded.Inventory2
}

@Composable
fun ProgressTrack(fraction: Float, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary, track: Color = MaterialTheme.colorScheme.surfaceContainerHigh, height: Dp = 6.dp) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(700, easing = FastOutSlowInEasing), label = "progress")
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(track)) {
        if (f > 0f) Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(CircleShape).background(color))
    }
}

/** A rupee amount that counts up when it first appears and glides when it changes. */
@Composable
fun AnimatedMoney(amount: Long, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, countUp: Boolean = true) {
    var shown by rememberSaveable { mutableStateOf(!countUp) }
    val anim = remember { Animatable(if (shown) amount.toFloat() else 0f) }
    LaunchedEffect(amount) {
        anim.animateTo(amount.toFloat(), tween(if (shown) 450 else 800, easing = FastOutSlowInEasing))
        shown = true
    }
    Text(anim.value.roundToLong().rupees(), style = style, color = color, modifier = modifier, maxLines = 1)
}

@Composable
fun KeyValue(label: String, value: String, bold: Boolean = false, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.45f))
        Text(
            value, color = valueColor, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Medium, modifier = Modifier.weight(0.55f),
        )
    }
}

/** A labelled figure in a column (used in breakdown rows). */
@Composable
fun Figure(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleMedium, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, subtitle: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(76.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(4.dp))
            Button(onAction, shape = RoundedCornerShape(50)) { Text(action) }
        }
    }
}

// ---------- Settings rows ----------

@Composable
fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
    trailing: @Composable (() -> Unit)? = if (onClick != null) ({ Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }) else null,
) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconTile(icon, tint, tint.copy(alpha = 0.12f), size = 38.dp, iconSize = 20.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing?.invoke()
    }
}

@Composable
fun SwitchRow(icon: ImageVector, title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true, tint: Color = MaterialTheme.colorScheme.primary) {
    SettingRow(icon, title, subtitle, onClick = if (enabled) ({ onChange(!checked) }) else null, tint = tint, trailing = { Switch(checked, onChange, enabled = enabled) })
}

/** A group of setting rows on one card. */
@Composable
fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(
            title.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp, top = 4.dp),
        )
        AppCard(padding = PaddingValues(vertical = 4.dp), content = content)
    }
}

// ---------- Inputs ----------

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
)

@Composable
fun Field(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text, prefix: String? = null, singleLine: Boolean = true,
    error: Boolean = false, supporting: String? = null, minLines: Int = 1, placeholder: String? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: @Composable (() -> Unit)? = null,
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        modifier = modifier.fillMaxWidth(), singleLine = singleLine, minLines = minLines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        prefix = prefix?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
        isError = error, supportingText = supporting?.let { { Text(it) } },
        visualTransformation = visualTransformation,
        trailingIcon = trailing,
        shape = MaterialTheme.shapes.medium,
        colors = fieldColors(),
    )
}

/** Digits-only money/number field. */
@Composable
fun NumberField(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    prefix: String? = "₹", decimal: Boolean = false, supporting: String? = null, error: Boolean = false,
) {
    Field(
        value = value,
        onChange = { s ->
            val cleaned = if (decimal) s.filterIndexed { i, c -> c.isDigit() || (c == '.' && !s.take(i).contains('.')) } else s.filter { it.isDigit() }
            onChange(cleaned.take(10))
        },
        label = label, modifier = modifier, keyboard = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
        prefix = prefix, supporting = supporting, error = error,
        visualTransformation = if (!decimal && prefix == "₹") IndianGrouping else VisualTransformation.None,
    )
}

/** Big centred amount entry: "₹ 12,500". The ₹ sign stays next to the digits; tapping anywhere focuses it. */
@Composable
fun BigAmountInput(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = "0") {
    val empty = value.isEmpty()
    val color = if (empty) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f) else MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.displayLarge.copy(color = color)
    val focus = remember { FocusRequester() }
    Row(
        modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { focus.requestFocus() },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("₹", style = MaterialTheme.typography.displaySmall, color = color, modifier = Modifier.padding(end = 6.dp))
        BasicTextField(
            value = value,
            onValueChange = { onChange(it.filter(Char::isDigit).trimStart('0').take(8)) },
            textStyle = style,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            visualTransformation = IndianGrouping,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.focusRequester(focus).width(IntrinsicSize.Min).widthIn(min = 32.dp),
            decorationBox = { inner ->
                Box {
                    if (empty) Text(placeholder, style = style)
                    inner()
                }
            },
        )
    }
}

/** Shows digits with Indian grouping (12,34,567) while editing the raw digits. */
object IndianGrouping : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty() || raw.any { !it.isDigit() }) return TransformedText(text, OffsetMapping.Identity)
        val out = group(raw)
        val toOut = IntArray(raw.length + 1)
        var o = 0
        out.forEachIndexed { i, c -> if (c != ',') { toOut[o] = i; o++ } }
        toOut[raw.length] = out.length
        return TransformedText(
            AnnotatedString(out),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) = toOut[offset.coerceIn(0, raw.length)]
                override fun transformedToOriginal(offset: Int) = out.take(offset.coerceIn(0, out.length)).count { it != ',' }
            },
        )
    }

    fun group(digits: String): String {
        if (digits.length <= 3) return digits
        val last3 = digits.takeLast(3)
        val rest = digits.dropLast(3)
        val pairs = rest.reversed().chunked(2).joinToString(",").reversed()
        return "$pairs,$last3"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, day: Long, onChange: (Long) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedTextField(
            value = day.fmtDay(), onValueChange = {}, readOnly = true, label = { Text(label) },
            trailingIcon = { Icon(Icons.Rounded.CalendarMonth, null) },
            modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, singleLine = true, colors = fieldColors(),
        )
        Box(Modifier.matchParentSize().clip(MaterialTheme.shapes.medium).clickable { open = true })
    }
    if (open) {
        val state = rememberDatePickerState(initialSelectedDateMillis = day * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(Math.floorDiv(it, 86_400_000L)) }
                    open = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}

/** Generic confirm dialog. */
@Composable
fun ConfirmDialog(
    title: String, text: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit, destructive: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) }, text = { Text(text) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text(confirmLabel, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Haptic tick for confirmations. */
@Composable
fun rememberConfirmHaptic(): () -> Unit {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) { { haptic.performHapticFeedback(HapticFeedbackType.Confirm) } }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

@Composable
fun HSpace(w: Dp) = Spacer(Modifier.width(w))
