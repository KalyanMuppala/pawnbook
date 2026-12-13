package app.pawnbook.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pawnbook.domain.DisplayStatus

private val Light = lightColorScheme(
    primary = Color(0xFF0B6E4F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC6F0DC),
    onPrimaryContainer = Color(0xFF002114),
    secondary = Color(0xFF4A6358),
    secondaryContainer = Color(0xFFCDE8DA),
    onSecondaryContainer = Color(0xFF072016),
    tertiary = Color(0xFFB26A00),
    background = Color(0xFFF6FAF8),
    surface = Color(0xFFF6FAF8),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F5F2),
    surfaceContainer = Color(0xFFEAF0ED),
    surfaceContainerHigh = Color(0xFFE4EBE7),
    onSurface = Color(0xFF181D1B),
    onSurfaceVariant = Color(0xFF55615B),
    outlineVariant = Color(0xFFCAD5CF),
    error = Color(0xFFC62828),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF63D9A8),
    onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF0B5139),
    onPrimaryContainer = Color(0xFFC6F0DC),
    secondary = Color(0xFFB3CCBF),
    secondaryContainer = Color(0xFF334B40),
    onSecondaryContainer = Color(0xFFCDE8DA),
    tertiary = Color(0xFFFFB95A),
    background = Color(0xFF0F1512),
    surface = Color(0xFF0F1512),
    surfaceContainerLowest = Color(0xFF0A0F0D),
    surfaceContainerLow = Color(0xFF161D1A),
    surfaceContainer = Color(0xFF1B2320),
    surfaceContainerHigh = Color(0xFF252D2A),
    onSurface = Color(0xFFDFE4E0),
    onSurfaceVariant = Color(0xFFA7B3AC),
    outlineVariant = Color(0xFF3B4641),
    error = Color(0xFFFF8A80),
)

private val AppTypography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.4.sp),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun PawnBookTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}

data class StatusStyle(val label: String, val fg: Color, val bg: Color)

@Composable
fun DisplayStatus.style(): StatusStyle {
    val dark = isSystemInDarkTheme()
    return when (this) {
        DisplayStatus.ACTIVE -> StatusStyle("Active", if (dark) Color(0xFF63D9A8) else Color(0xFF0B6E4F), if (dark) Color(0xFF123A2C) else Color(0xFFD7F3E5))
        DisplayStatus.DUE_SOON -> StatusStyle("Due soon", if (dark) Color(0xFFFFC46B) else Color(0xFF8A5200), if (dark) Color(0xFF3F2E10) else Color(0xFFFFEDC9))
        DisplayStatus.OVERDUE -> StatusStyle("Overdue", if (dark) Color(0xFFFF9C94) else Color(0xFFB3261E), if (dark) Color(0xFF45201D) else Color(0xFFFFE0DC))
        DisplayStatus.CLOSED -> StatusStyle("Closed", if (dark) Color(0xFFB4BCB8) else Color(0xFF55615B), if (dark) Color(0xFF2A322F) else Color(0xFFE6ECE9))
        DisplayStatus.DEFAULTED -> StatusStyle("Defaulted", if (dark) Color(0xFFE8B4FF) else Color(0xFF6A1B9A), if (dark) Color(0xFF3A2145) else Color(0xFFF2DEFA))
    }
}
