package com.agentshelf.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Ink = Color(0xFF17202A)
val Paper = Color(0xFFF7F1E7)
val PaperHigh = Color(0xFFFFFBF4)
val Cobalt = Color(0xFF2457C5)
val CobaltSoft = Color(0xFFDCE5FF)
val Rust = Color(0xFF9A3F28)
val Moss = Color(0xFF3D6446)
val Graphite = Color(0xFF59616A)

private val LightColors = lightColorScheme(
    primary = Cobalt,
    onPrimary = Color.White,
    primaryContainer = CobaltSoft,
    onPrimaryContainer = Ink,
    secondary = Moss,
    tertiary = Rust,
    background = Paper,
    onBackground = Ink,
    surface = PaperHigh,
    onSurface = Ink,
    surfaceVariant = Color(0xFFECE4D8),
    onSurfaceVariant = Graphite,
    error = Rust,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFAFC4FF),
    onPrimary = Color(0xFF062B75),
    primaryContainer = Color(0xFF123C8D),
    onPrimaryContainer = Color(0xFFDDE5FF),
    secondary = Color(0xFFA9D3B2),
    tertiary = Color(0xFFFFB4A1),
    background = Color(0xFF11161C),
    onBackground = Color(0xFFECE5DA),
    surface = Color(0xFF191F26),
    onSurface = Color(0xFFECE5DA),
    surfaceVariant = Color(0xFF2A3037),
    onSurfaceVariant = Color(0xFFC5C8CC),
)

private val AgentShelfTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 42.sp,
        lineHeight = 44.sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 36.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 30.sp,
    ),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
)

@Composable
fun AgentShelfTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AgentShelfTypography,
        content = content,
    )
}
