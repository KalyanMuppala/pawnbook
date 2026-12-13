package app.pawnbook.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pawnbook.ui.theme.AppTheme
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Springy "squish" while pressed. Pass the same interaction source to the clickable. */
fun Modifier.bouncy(interaction: MutableInteractionSource, pressedScale: Float = 0.955f): Modifier = composed {
    val pressed by interaction.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (pressed) pressedScale else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "bounce",
    )
    graphicsLayer { scaleX = s; scaleY = s }
}

/** Items rise and fade in one after another the first time they appear. */
fun Modifier.appear(index: Int): Modifier = composed {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay((index.coerceAtMost(8) * 45).toLong())
        p.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow))
    }
    graphicsLayer {
        alpha = p.value
        translationY = (1f - p.value) * 36.dp.toPx()
        val sc = 0.96f + 0.04f * p.value
        scaleX = sc; scaleY = sc
    }
}

/** A gradient progress ring (Yazio style) that sweeps in. */
@Composable
fun ProgressRing(
    fraction: Float, size: Dp, stroke: Dp, colors: List<Color>, track: Color, modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {},
) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(fraction) { anim.animateTo(fraction.coerceIn(0f, 1f), tween(1100, easing = FastOutSlowInEasing)) }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val arc = Size(this.size.width - w, this.size.height - w)
            val tl = Offset(w / 2, w / 2)
            drawArc(track, -90f, 360f, false, tl, arc, style = Stroke(w, cap = StrokeCap.Round))
            if (anim.value > 0f) {
                rotate(-90f) {
                    drawArc(
                        Brush.sweepGradient(colors + colors.first()), 0f, 360f * anim.value, false, tl, arc,
                        style = Stroke(w, cap = StrokeCap.Round),
                    )
                }
            }
        }
        content()
    }
}

/** Slowly drifting soft blobs, for gradient hero cards. */
@Composable
fun FloatingBlobs(colors: List<Color>, modifier: Modifier = Modifier) {
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { t = (it - start) / 1_000_000_000f }
    }
    Canvas(modifier) {
        colors.forEachIndexed { i, c ->
            val phase = i * 2.1f
            val cx = size.width * (0.75f + 0.18f * sin(t * 0.35f + phase))
            val cy = size.height * (0.25f + 0.35f * i + 0.12f * cos(t * 0.27f + phase))
            val r = size.minDimension * (0.55f + 0.08f * sin(t * 0.5f + phase))
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.55f), Color.Transparent), Offset(cx, cy), r), r, Offset(cx, cy))
        }
    }
}

// ---------- Celebrations ----------

data class Celebration(val emoji: String, val title: String, val subtitle: String, val big: Boolean, val id: Long = System.nanoTime())

private class Particle(
    val x0: Float, val vx: Float, val vy: Float, val size: Float, val color: Color,
    val rot0: Float, val vr: Float, val flip: Float, val sway: Float, val circle: Boolean,
)

/** Confetti burst plus a banner that drops in from the top. Calls [onDone] when finished. */
@Composable
fun CelebrationOverlay(c: Celebration?, onDone: () -> Unit) {
    if (c == null) return
    val haptic = LocalHapticFeedback.current
    var showBanner by remember(c.id) { mutableStateOf(false) }
    LaunchedEffect(c.id) {
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        showBanner = true
        delay(if (c.big) 3200 else 2400)
        showBanner = false
        delay(400)
        onDone()
    }
    Box(Modifier.fillMaxSize()) {
        Confetti(c.id, AppTheme.extra.party, if (c.big) 170 else 70)
        AnimatedVisibility(
            showBanner,
            enter = slideInVertically(spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)) { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().shadow(18.dp, RoundedCornerShape(24.dp), spotColor = AppTheme.extra.heroTop)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(AppTheme.extra.heroTop, AppTheme.extra.heroBottom)))
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                var pop by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { pop = true }
                AnimatedVisibility(pop, enter = scaleIn(spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium))) {
                    Text(c.emoji, fontSize = 34.sp)
                }
                Column(Modifier.weight(1f)) {
                    Text(c.title, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                    if (c.subtitle.isNotBlank()) Text(c.subtitle, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun Confetti(trigger: Long, colors: List<Color>, count: Int) {
    val particles = remember(trigger) {
        val r = Random(trigger)
        List(count) {
            val left = r.nextBoolean()
            Particle(
                x0 = if (left) -0.02f else 1.02f,
                vx = (if (left) 1 else -1) * (0.25f + r.nextFloat() * 0.55f),
                vy = -(1.05f + r.nextFloat() * 0.75f),
                size = 6f + r.nextFloat() * 9f,
                color = colors[r.nextInt(colors.size)],
                rot0 = r.nextFloat() * 360f, vr = (r.nextFloat() - 0.5f) * 720f,
                flip = 4f + r.nextFloat() * 8f, sway = r.nextFloat() * 2f * PI.toFloat(),
                circle = r.nextInt(4) == 0,
            )
        }
    }
    var t by remember(trigger) { mutableFloatStateOf(0f) }
    LaunchedEffect(trigger) {
        val start = withFrameNanos { it }
        while (t < 3.2f) withFrameNanos { t = (it - start) / 1_000_000_000f }
    }
    if (t >= 3.2f) return
    Canvas(Modifier.fillMaxSize()) {
        val g = 1.35f
        val alpha = (1f - ((t - 2.2f) / 1f)).coerceIn(0f, 1f)
        particles.forEach { p ->
            val x = (p.x0 + p.vx * t * 0.9f / (1f + 0.6f * t) + 0.015f * sin(t * 3f + p.sway)) * size.width
            val y = (0.92f + p.vy * t + 0.5f * g * t * t) * size.height
            if (y > size.height + 40f) return@forEach
            val px = p.size * density / 2.6f
            rotate(p.rot0 + p.vr * t, Offset(x, y)) {
                scale(scaleX = cos(t * p.flip), scaleY = 1f, pivot = Offset(x, y)) {
                    if (p.circle) drawCircle(p.color.copy(alpha = alpha), px * 0.55f, Offset(x, y))
                    else drawRect(p.color.copy(alpha = alpha), Offset(x - px / 2, y - px / 4), Size(px, px / 2))
                }
            }
        }
    }
}
