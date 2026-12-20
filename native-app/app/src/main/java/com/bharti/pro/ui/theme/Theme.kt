package com.bharti.pro.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.bharti.pro.R

/** Aapke website wale rang: kaala, sunehra, safed. Bas aur saaf aur mehenga. */
object C {
    val Bg = Color(0xFFF3F4F7)
    val Card = Color.White
    val Surface = Color.White
    val Field = Color(0xFFF6F7F9)
    val Stroke = Color(0xFFE6E8EE)
    val StrokeSoft = Color(0xFFEFF0F4)

    val Ink = Color(0xFF0B0B0D)       // header / kaala
    val Ink2 = Color(0xFF1B1C21)
    val Gold = Color(0xFFC9A24B)
    val GoldLight = Color(0xFFEBD49A)
    val GoldDeep = Color(0xFF9C7A2E)
    val GoldSoft = Color(0xFFFBF4E2)

    val Text = Color(0xFF14151A)
    val Text2 = Color(0xFF5B6070)
    val Text3 = Color(0xFF9AA0AE)

    val Green = Color(0xFF0F9F55)
    val GreenSoft = Color(0xFFE8F7EF)
    val Red = Color(0xFFDC2F36)
    val RedSoft = Color(0xFFFDECEC)
    val Blue = Color(0xFF2563EB)
    val Amber = Color(0xFFD97706)
    val Orange = Color(0xFFC2410C)
    val Purple = Color(0xFF7C3AED)
    val Silver = Color(0xFF64748B)

    val goldBrush = Brush.linearGradient(listOf(GoldLight, Gold, GoldDeep))
    val inkBrush = Brush.linearGradient(listOf(Color(0xFF1E1F25), Ink))
    val greenBrush = Brush.linearGradient(listOf(Color(0xFF19B868), Color(0xFF0B8A48)))
    val redBrush = Brush.linearGradient(listOf(Color(0xFFF0474D), Color(0xFFC4222A)))
}

val Poppins = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_semibold, FontWeight.SemiBold),
    Font(R.font.poppins_bold, FontWeight.Bold),
)

private val scheme = lightColorScheme(
    primary = C.Ink,
    onPrimary = C.Gold,
    secondary = C.Gold,
    background = C.Bg,
    onBackground = C.Text,
    surface = C.Card,
    onSurface = C.Text,
    surfaceVariant = C.Field,
    onSurfaceVariant = C.Text2,
    outline = C.Stroke,
    error = C.Red,
)

private fun t(size: Float, w: FontWeight, ls: Float = 0f) =
    TextStyle(fontFamily = Poppins, fontSize = size.sp, fontWeight = w, letterSpacing = ls.sp, lineHeight = (size * 1.35f).sp)

// Chhota aur compact: ek screen me zyada jaankari
private val type = Typography(
    displaySmall = t(24f, FontWeight.Bold, -0.3f),
    headlineMedium = t(20f, FontWeight.Bold, -0.2f),
    headlineSmall = t(17f, FontWeight.SemiBold),
    titleLarge = t(16f, FontWeight.SemiBold),
    titleMedium = t(14.5f, FontWeight.SemiBold),
    titleSmall = t(13.5f, FontWeight.SemiBold),
    bodyLarge = t(14f, FontWeight.Normal),
    bodyMedium = t(13f, FontWeight.Normal),
    bodySmall = t(11.5f, FontWeight.Normal),
    labelLarge = t(12.5f, FontWeight.SemiBold),
    labelMedium = t(11f, FontWeight.Medium),
    labelSmall = t(10f, FontWeight.SemiBold, 0.5f),
)

@Composable
fun BhartiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}
