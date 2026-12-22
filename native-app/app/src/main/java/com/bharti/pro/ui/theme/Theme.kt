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
    val Bg = Color(0xFFF4F4F2)
    val Card = Color.White
    val Surface = Color.White
    val Field = Color(0xFFF6F7F9)
    val Stroke = Color(0xFFE2E2DD)
    val StrokeSoft = Color(0xFFECECE8)

    val Ink = Color(0xFF0B0B0D)       // header / kaala
    val Ink2 = Color(0xFF1B1C21)
    val Gold = Color(0xFFC9A24B)
    val GoldLight = Color(0xFFEBD49A)
    val GoldDeep = Color(0xFF7A5A14)
    val GoldSoft = Color(0xFFFBF4E2)

    val Text = Color(0xFF14151A)
    val Text2 = Color(0xFF4B5162)
    val Text3 = Color(0xFF5F6675) // v120: halka grey padha nahi jaata tha

    val Green = Color(0xFF0A7A41)
    val GreenSoft = Color(0xFFE8F7EF)
    val Red = Color(0xFFC1272D)
    val RedSoft = Color(0xFFFDECEC)
    val Blue = Color(0xFF2563EB)
    val Amber = Color(0xFFA85200)
    val Orange = Color(0xFFC2410C)
    val Purple = Color(0xFF7C3AED)
    val Silver = Color(0xFF566176)

    /** v120: neeche ke bade button aur Quick Book ke do khaane */
    val Jama = Color(0xFF0A6B39)
    val Naame = Color(0xFFB3261E)

    val goldBrush = Brush.linearGradient(listOf(GoldLight, Gold, Color(0xFFC09A45)))
    val inkBrush = Brush.linearGradient(listOf(Color(0xFF1E1F25), Ink))
    val greenBrush = Brush.linearGradient(listOf(Jama, Jama))
    val redBrush = Brush.linearGradient(listOf(Naame, Naame))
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

// Compact hi rakho: user ko bada text nahi chahiye (v120 me bada kiya tha, v121 me wapas)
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
    labelSmall = t(10f, FontWeight.SemiBold, 0.2f),
)

@Composable
fun BhartiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}
