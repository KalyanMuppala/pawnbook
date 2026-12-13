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
    primary = Color(0xFF0B7A55),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFF3E2),
    onPrimaryContainer = Color(0xFF002417),
    inversePrimary = Color(0xFF7BD8AE),
    secondary = Color(0xFF4B635A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE8E1),
    onSecondaryContainer = Color(0xFF0F1F18),
    tertiary = Color(0xFF9A5B00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE8C7),
    onTertiaryContainer = Color(0xFF331A00),
    error = Color(0xFFC4321E),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4DF),
    onErrorContainer = Color(0xFF410100),
    background = Color(0xFFF6F7F5),
    onBackground = Color(0xFF151A17),
    surface = Color(0xFFF6F7F5),
    onSurface = Color(0xFF151A17),
    surfaceVariant = Color(0xFFE3E8E4),
    onSurfaceVariant = Color(0xFF5A6560),
    surfaceTint = Color(0xFF0B7A55),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1F3F0),
    surfaceContainer = Color(0xFFEBEEEA),
    surfaceContainerHigh = Color(0xFFE5E9E5),
    surfaceContainerHighest = Color(0xFFDFE3DF),
    outline = Color(0xFF8A958F),
    outlineVariant = Color(0xFFDDE3DE),
    inverseSurface = Color(0xFF2A302D),
    inverseOnSurface = Color(0xFFEFF2EF),
    scrim = Color.Black,
)

private val Dark = darkColorScheme(
    primary = Color(0xFF6FD9A9),
    onPrimary = Color(0xFF003825),
    primaryContainer = Color(0xFF0B5A3F),
    onPrimaryContainer = Color(0xFFC6F2DC),
    inversePrimary = Color(0xFF0B7A55),
    secondary = Color(0xFFB3CCC0),
    onSecondary = Color(0xFF1E352C),
    secondaryContainer = Color(0xFF2F4A3F),
    onSecondaryContainer = Color(0xFFCFE9DC),
    tertiary = Color(0xFFFFBE6E),
    onTertiary = Color(0xFF4A2800),
    tertiaryContainer = Color(0xFF5A3A00),
    onTertiaryContainer = Color(0xFFFFDDB5),
    error = Color(0xFFFF8E80),
    onError = Color(0xFF5C0B00),
    errorContainer = Color(0xFF5C1612),
    onErrorContainer = Color(0xFFFFDAD5),
    background = Color(0xFF0C110F),
    onBackground = Color(0xFFE2E7E3),
    surface = Color(0xFF0C110F),
    onSurface = Color(0xFFE2E7E3),
    surfaceVariant = Color(0xFF3A443F),
    onSurfaceVariant = Color(0xFFA9B5AE),
    surfaceTint = Color(0xFF6FD9A9),
    surfaceContainerLowest = Color(0xFF131917),
    surfaceContainerLow = Color(0xFF161D1A),
    surfaceContainer = Color(0xFF1A221F),
    surfaceContainerHigh = Color(0xFF222A27),
    surfaceContainerHighest = Color(0xFF2B3430),
    outline = Color(0xFF75817A),
    outlineVariant = Color(0xFF2C3631),
    inverseSurface = Color(0xFFE2E7E3),
    inverseOnSurface = Color(0xFF2A302D),
    scrim = Color.Black,
)

/** Colours Material doesn't have a slot for. */
@Immutable
data class ExtraColors(
    val dark: Boolean,
    val heroTop: Color,
    val heroBottom: Color,
    val onHero: Color,
    val onHeroMuted: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val chartBar: Color,
    val chartBarMuted: Color,
    val whatsapp: Color,
    val cardBorder: Color,
)

private val LightExtra = ExtraColors(
    dark = false,
    heroTop = Color(0xFF07402D), heroBottom = Color(0xFF0B6B4B),
    onHero = Color.White, onHeroMuted = Color(0xCCFFFFFF),
    success = Color(0xFF0B7A55), successContainer = Color(0xFFDDF4E9),
    warning = Color(0xFF9A5B00), warningContainer = Color(0xFFFFF0D6),
    danger = Color(0xFFC4321E), dangerContainer = Color(0xFFFFE4DF),
    chartBar = Color(0xFF0B7A55), chartBarMuted = Color(0xFFCFE5DA),
    whatsapp = Color(0xFF1DA851),
    cardBorder = Color(0xFFE6EBE7),
)

private val DarkExtra = ExtraColors(
    dark = true,
    heroTop = Color(0xFF0A3627), heroBottom = Color(0xFF0E5A41),
    onHero = Color.White, onHeroMuted = Color(0xB3FFFFFF),
    success = Color(0xFF7BD8AE), successContainer = Color(0xFF12382A),
    warning = Color(0xFFFFC877), warningContainer = Color(0xFF3B2A0E),
    danger = Color(0xFFFF9A8C), dangerContainer = Color(0xFF47201B),
    chartBar = Color(0xFF3FB585), chartBarMuted = Color(0xFF23423A),
    whatsapp = Color(0xFF3DD47A),
    cardBorder = Color(0xFF222B27),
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
            if (x.dark) Color(0xFFDDB6FF) else Color(0xFF7A3AA8),
            if (x.dark) Color(0xFF37224A) else Color(0xFFF1E3FA),
        )
    }
}
