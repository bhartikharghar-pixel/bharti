package com.bharti.pro.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object C {
    val Bg = Color(0xFF0E0407)
    val Bg2 = Color(0xFF1A070D)
    val Surface = Color(0xFF1C0A10)
    val Card = Color(0x14FFFFFF)
    val CardHi = Color(0x1FFFFFFF)
    val Stroke = Color(0x26E2B961)
    val StrokeSoft = Color(0x14FFFFFF)

    val Gold = Color(0xFFE2B961)
    val GoldLight = Color(0xFFF7E2A8)
    val GoldDeep = Color(0xFFA4782A)
    val Maroon = Color(0xFF7A1530)
    val MaroonDeep = Color(0xFF3B0A17)

    val Text = Color(0xFFF8F1E7)
    val Text2 = Color(0xB3F8F1E7)
    val Text3 = Color(0x73F8F1E7)

    val Green = Color(0xFF5BE49B)
    val Red = Color(0xFFFF7A85)
    val Blue = Color(0xFF7CB7FF)
    val Amber = Color(0xFFFFC15E)

    val goldBrush = Brush.linearGradient(listOf(GoldLight, Gold, GoldDeep))
    val bgBrush = Brush.verticalGradient(listOf(Color(0xFF2A0812), Bg, Bg))
    val heroBrush = Brush.linearGradient(listOf(Color(0xFF8E1B3A), Color(0xFF4A0C1C), Color(0xFF22060E)))
}

private val scheme = darkColorScheme(
    primary = C.Gold,
    onPrimary = Color(0xFF2A1A00),
    secondary = C.Maroon,
    background = C.Bg,
    onBackground = C.Text,
    surface = C.Surface,
    onSurface = C.Text,
    surfaceVariant = Color(0xFF2A1218),
    onSurfaceVariant = C.Text2,
    outline = C.Stroke,
    error = C.Red,
)

private val type = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.5.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp),
)

@Composable
fun BhartiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}
