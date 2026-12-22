package gwm.audiobalance.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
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

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8BD8FF),
    onPrimary = Color(0xFF00344A),
    primaryContainer = Color(0xFF0E4D66),
    onPrimaryContainer = Color(0xFFC7EBFF),
    secondary = Color(0xFF8CE9D6),
    onSecondary = Color(0xFF00382E),
    secondaryContainer = Color(0xFF135448),
    onSecondaryContainer = Color(0xFFB2F5E5),
    tertiary = Color(0xFFFFC46B),
    onTertiary = Color(0xFF412D00),
    tertiaryContainer = Color(0xFF5C4200),
    onTertiaryContainer = Color(0xFFFFDEA1),
    background = Color(0xFF071216),
    onBackground = Color(0xFFE3EEF2),
    surface = Color(0xFF071216),
    onSurface = Color(0xFFE3EEF2),
    surfaceVariant = Color(0xFF26383F),
    onSurfaceVariant = Color(0xFFB6C9D0),
    surfaceTint = Color(0xFF8BD8FF),
    surfaceDim = Color(0xFF071216),
    surfaceBright = Color(0xFF273A42),
    surfaceContainerLowest = Color(0xFF040C0F),
    surfaceContainerLow = Color(0xFF0B181D),
    surfaceContainer = Color(0xFF0F1E24),
    surfaceContainerHigh = Color(0xFF15262D),
    surfaceContainerHighest = Color(0xFF1C3038),
    outline = Color(0xFF3A4E56),
    outlineVariant = Color(0xFF24373F),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFE3EEF2),
    inverseOnSurface = Color(0xFF1A2C33),
    inversePrimary = Color(0xFF00658A),
    scrim = Color(0xFF000000),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF00658A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC4E7FF),
    onPrimaryContainer = Color(0xFF001E2C),
    secondary = Color(0xFF006B5B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFA0F2DE),
    onSecondaryContainer = Color(0xFF00201A),
    tertiary = Color(0xFF7A5900),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDEA1),
    onTertiaryContainer = Color(0xFF271900),
    background = Color(0xFFF4FAFC),
    onBackground = Color(0xFF0B1A1F),
    surface = Color(0xFFF4FAFC),
    onSurface = Color(0xFF0B1A1F),
    surfaceVariant = Color(0xFFD5E4EA),
    onSurfaceVariant = Color(0xFF46585F),
    surfaceTint = Color(0xFF00658A),
    surfaceDim = Color(0xFFD4DDE1),
    surfaceBright = Color(0xFFF4FAFC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEEF5F8),
    surfaceContainer = Color(0xFFE8F0F3),
    surfaceContainerHigh = Color(0xFFE2EAED),
    surfaceContainerHighest = Color(0xFFDCE5E8),
    outline = Color(0xFF6E8188),
    outlineVariant = Color(0xFFC4D5DB),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF203238),
    inverseOnSurface = Color(0xFFECF2F5),
    inversePrimary = Color(0xFF7DD3FC),
    scrim = Color(0xFF000000),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(30.dp),
    extraLarge = RoundedCornerShape(40.dp),
)

private val AppTypography = Typography(
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.6.sp,
    ),
)

@Composable
fun AudioBalanceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialExpressiveTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        motionScheme = MotionScheme.expressive(),
        shapes = AppShapes,
        typography = AppTypography,
        content = content,
    )
}
