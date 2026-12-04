package com.agentshelf.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

val Ink = Color(0xFF211B17)
val Espresso = Color(0xFF2C241F)
val Ivory = Color(0xFFF4EDE1)
val Paper = Color(0xFFFBF7F0)
val PaperHigh = Color(0xFFFFFCF7)
val Bronze = Color(0xFFA67543)
val BronzeSoft = Color(0xFFE8D4BC)
val Clay = Color(0xFF7B3E30)
val Sage = Color(0xFF5C6652)
val Graphite = Color(0xFF6E655D)

private val LightColors = lightColorScheme(
    primary = Ink,
    onPrimary = PaperHigh,
    primaryContainer = BronzeSoft,
    onPrimaryContainer = Espresso,
    secondary = Bronze,
    onSecondary = Espresso,
    secondaryContainer = Color(0xFFF0E0CD),
    onSecondaryContainer = Espresso,
    tertiary = Sage,
    onTertiary = PaperHigh,
    background = Ivory,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Color(0xFFE9DFD2),
    onSurfaceVariant = Graphite,
    surfaceContainerLowest = PaperHigh,
    surfaceContainerLow = Color(0xFFF8F1E7),
    surfaceContainer = Color(0xFFF1E8DB),
    surfaceContainerHigh = Color(0xFFEADFD1),
    surfaceContainerHighest = Color(0xFFE2D5C5),
    outline = Color(0xFF8C7E72),
    outlineVariant = Color(0xFFD5C7B8),
    error = Clay,
    onError = PaperHigh,
    errorContainer = Color(0xFFF4DAD3),
    onErrorContainer = Color(0xFF4F1A10),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFE1C39D),
    onPrimary = Color(0xFF3A270F),
    primaryContainer = Color(0xFF51402A),
    onPrimaryContainer = Color(0xFFF6E7D2),
    secondary = Color(0xFFC8A47C),
    onSecondary = Color(0xFF34220E),
    secondaryContainer = Color(0xFF49351F),
    onSecondaryContainer = Color(0xFFF2DFC7),
    tertiary = Color(0xFFB6C0A8),
    onTertiary = Color(0xFF293020),
    background = Color(0xFF171310),
    onBackground = Color(0xFFF1E8DC),
    surface = Color(0xFF201A16),
    onSurface = Color(0xFFF1E8DC),
    surfaceVariant = Color(0xFF332A23),
    onSurfaceVariant = Color(0xFFCBBEB0),
    surfaceContainerLowest = Color(0xFF120F0D),
    surfaceContainerLow = Color(0xFF1C1714),
    surfaceContainer = Color(0xFF251F1A),
    surfaceContainerHigh = Color(0xFF302820),
    surfaceContainerHighest = Color(0xFF3B3128),
    outline = Color(0xFF9C8D7E),
    outlineVariant = Color(0xFF4B4036),
    error = Color(0xFFF2B8AD),
    onError = Color(0xFF561F15),
    errorContainer = Color(0xFF713328),
    onErrorContainer = Color(0xFFFFDAD2),
)

private val AgentShelfTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontSize = 58.sp,
        lineHeight = 60.sp,
        letterSpacing = (-1.5).sp,
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontSize = 46.sp,
        lineHeight = 50.sp,
        letterSpacing = (-1).sp,
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontSize = 38.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.7).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontSize = 28.sp,
        lineHeight = 33.sp,
        letterSpacing = (-0.3).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontSize = 24.sp,
        lineHeight = 29.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 21.sp,
        lineHeight = 27.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.2.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 25.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.4.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.7.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.8.sp,
    ),
)

private val AgentShelfShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun AgentShelfTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AgentShelfTypography,
        shapes = AgentShelfShapes,
        content = content,
    )
}
