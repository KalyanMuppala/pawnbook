package app.pawnbook.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pawnbook.R
import app.pawnbook.data.ThemeMode
import app.pawnbook.domain.DisplayStatus

/**
 * Plus Jakarta Sans (SIL OFL). Static instances cut from the variable font, one file per weight:
 * Android doesn't reliably apply the weight axis of a variable font loaded from resources.
 */
val Jakarta = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans_extrabold, FontWeight.ExtraBold),
)

private val Light = lightColorScheme(
    primary = Color(0xFF6B4EFF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFECE7FF),
    onPrimaryContainer = Color(0xFF22125F),
    inversePrimary = Color(0xFFB9ABFF),
    secondary = Color(0xFFFF7A45),
    onSecondary = Color.White,
    // Material uses secondaryContainer for selected chips and the tab indicator: keep it lavender.
    secondaryContainer = Color(0xFFE6E0FF),
    onSecondaryContainer = Color(0xFF2A1A7A),
    tertiary = Color(0xFFE8A100),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFF1CC),
    onTertiaryContainer = Color(0xFF3D2A00),
    error = Color(0xFFF0435A),
    onError = Color.White,
    errorContainer = Color(0xFFFFE3E7),
    onErrorContainer = Color(0xFF5C0012),
    background = Color(0xFFF7F5FF),
    onBackground = Color(0xFF17142B),
    surface = Color(0xFFF7F5FF),
    onSurface = Color(0xFF17142B),
    surfaceVariant = Color(0xFFE6E1F7),
    onSurfaceVariant = Color(0xFF625D7A),
    surfaceTint = Color(0xFF6B4EFF),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1EEFC),
    surfaceContainer = Color(0xFFEAE6FA),
    surfaceContainerHigh = Color(0xFFE2DDF6),
    surfaceContainerHighest = Color(0xFFDAD4F2),
    outline = Color(0xFF8E89A6),
    outlineVariant = Color(0xFFE3DFF2),
    inverseSurface = Color(0xFF2B2640),
    inverseOnSurface = Color(0xFFF2EFFF),
    scrim = Color.Black,
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9D8CFF),
    onPrimary = Color(0xFF1E1065),
    primaryContainer = Color(0xFF3A2C8C),
    onPrimaryContainer = Color(0xFFE6E0FF),
    inversePrimary = Color(0xFF6B4EFF),
    secondary = Color(0xFFFF9A6E),
    onSecondary = Color(0xFF4A1500),
    secondaryContainer = Color(0xFF3A2C8C),
    onSecondaryContainer = Color(0xFFE6E0FF),
    tertiary = Color(0xFFFFC94D),
    onTertiary = Color(0xFF3D2A00),
    tertiaryContainer = Color(0xFF5A4300),
    onTertiaryContainer = Color(0xFFFFECB8),
    error = Color(0xFFFF8597),
    onError = Color(0xFF5C0012),
    errorContainer = Color(0xFF5E1B28),
    onErrorContainer = Color(0xFFFFD9DF),
    background = Color(0xFF0E0B1A),
    onBackground = Color(0xFFEDEAFB),
    surface = Color(0xFF0E0B1A),
    onSurface = Color(0xFFEDEAFB),
    surfaceVariant = Color(0xFF332D4D),
    onSurfaceVariant = Color(0xFFB0AACB),
    surfaceTint = Color(0xFF9D8CFF),
    surfaceContainerLowest = Color(0xFF17132A),
    surfaceContainerLow = Color(0xFF1A1630),
    surfaceContainer = Color(0xFF201B39),
    surfaceContainerHigh = Color(0xFF282244),
    surfaceContainerHighest = Color(0xFF312A50),
    outline = Color(0xFF7D7799),
    outlineVariant = Color(0xFF2E2848),
    inverseSurface = Color(0xFFEDEAFB),
    inverseOnSurface = Color(0xFF2B2640),
    scrim = Color.Black,
)

/** Colours Material doesn't have a slot for. */
@Immutable
data class ExtraColors(
    val dark: Boolean,
    val heroTop: Color,
    val heroBottom: Color,
    val heroAccent: Color,
    val onHero: Color,
    val onHeroMuted: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val chartBar: Color,
    val chartBarMuted: Color,
    val whatsapp: Color,
    val cardBorder: Color,
    /** Confetti and badge colours. */
    val party: List<Color>,
)

private val Party = listOf(Color(0xFF6B4EFF), Color(0xFFFF7A45), Color(0xFFFFC83D), Color(0xFF2ED3A0), Color(0xFF3FA9F5), Color(0xFFFF5C9A))

private val LightExtra = ExtraColors(
    dark = false,
    heroTop = Color(0xFF5B3DF5), heroBottom = Color(0xFFB14BF4), heroAccent = Color(0xFFFF8A5B),
    onHero = Color.White, onHeroMuted = Color(0xD9FFFFFF),
    success = Color(0xFF0FA97A), successContainer = Color(0xFFDDF8EE),
    warning = Color(0xFFD98A00), warningContainer = Color(0xFFFFF1CC),
    danger = Color(0xFFF0435A), dangerContainer = Color(0xFFFFE3E7),
    info = Color(0xFF2B8FE0), infoContainer = Color(0xFFDDEEFF),
    chartBar = Color(0xFF6B4EFF), chartBarMuted = Color(0xFFE2DBFF),
    whatsapp = Color(0xFF1DA851),
    cardBorder = Color(0xFFECE8F8),
    party = Party,
)

private val DarkExtra = ExtraColors(
    dark = true,
    heroTop = Color(0xFF4B32D9), heroBottom = Color(0xFF9B3FD8), heroAccent = Color(0xFFFF8A5B),
    onHero = Color.White, onHeroMuted = Color(0xCCFFFFFF),
    success = Color(0xFF4FE0B0), successContainer = Color(0xFF113D31),
    warning = Color(0xFFFFC94D), warningContainer = Color(0xFF43330A),
    danger = Color(0xFFFF8597), dangerContainer = Color(0xFF4D1A25),
    info = Color(0xFF7CC0FF), infoContainer = Color(0xFF14304D),
    chartBar = Color(0xFF8F7BFF), chartBarMuted = Color(0xFF2E2754),
    whatsapp = Color(0xFF3DD47A),
    cardBorder = Color(0xFF29233F),
    party = Party,
)

val LocalExtraColors = staticCompositionLocalOf { LightExtra }

object AppTheme {
    val extra: ExtraColors @Composable get() = LocalExtraColors.current
}

private fun style(size: Int, weight: FontWeight, line: Int, tracking: Double = 0.0) = TextStyle(
    fontFamily = Jakarta, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp,
    letterSpacing = tracking.sp, fontFeatureSettings = "tnum",
)

private val AppTypography = Typography(
    displayLarge = style(46, FontWeight.ExtraBold, 52, -1.4),
    displayMedium = style(38, FontWeight.ExtraBold, 44, -1.0),
    displaySmall = style(32, FontWeight.Bold, 38, -0.8),
    headlineLarge = style(30, FontWeight.Bold, 36, -0.6),
    headlineMedium = style(27, FontWeight.Bold, 33, -0.5),
    headlineSmall = style(22, FontWeight.Bold, 28, -0.3),
    titleLarge = style(20, FontWeight.Bold, 26, -0.2),
    titleMedium = style(16, FontWeight.SemiBold, 22, -0.1),
    titleSmall = style(14, FontWeight.SemiBold, 20),
    bodyLarge = style(16, FontWeight.Normal, 24),
    bodyMedium = style(14, FontWeight.Normal, 20),
    bodySmall = style(12, FontWeight.Normal, 17, 0.1),
    labelLarge = style(14, FontWeight.SemiBold, 20),
    labelMedium = style(12, FontWeight.SemiBold, 16, 0.2),
    labelSmall = style(11, FontWeight.SemiBold, 14, 0.4),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun isDarkTheme(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun PawnBookTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = isDarkTheme(mode)
    CompositionLocalProvider(LocalExtraColors provides if (dark) DarkExtra else LightExtra) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

data class StatusStyle(val label: String, val fg: Color, val bg: Color)

@Composable
fun DisplayStatus.style(): StatusStyle {
    val x = AppTheme.extra
    return when (this) {
        DisplayStatus.ACTIVE -> StatusStyle("Active", x.success, x.successContainer)
        DisplayStatus.DUE_SOON -> StatusStyle("Due soon", x.warning, x.warningContainer)
        DisplayStatus.OVERDUE -> StatusStyle("Overdue", x.danger, x.dangerContainer)
        DisplayStatus.CLOSED -> StatusStyle("Closed", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh)
        DisplayStatus.DEFAULTED -> StatusStyle(
            "Defaulted",
            if (x.dark) Color(0xFFB0AACB) else Color(0xFF625D7A),
            if (x.dark) Color(0xFF282244) else Color(0xFFE2DDF6),
        )
    }
}
