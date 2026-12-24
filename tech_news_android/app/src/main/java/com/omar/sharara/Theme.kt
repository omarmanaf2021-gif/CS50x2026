package com.omar.sharara

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection

val Night = Color(0xFF090D18)
val Panel = Color(0xFF111829)
val Dusk = Color(0xFF24345A)
val Ivory = Color(0xFFF5F0E6)
val Mist = Color(0xFF9DA7BD)
val Gold = Color(0xFFD8B878)
val Hairline = Gold.copy(alpha = 0.16f)
val GoldLeaf = Brush.linearGradient(listOf(Color(0xFFF6E8C3), Gold, Color(0xFFB08A48)))

/** Night sky with a faint glow at the top. */
val Sky = Brush.radialGradient(listOf(Color(0xFF1B2848), Night), center = Offset(300f, -100f), radius = 1500f)

val Display = FontFamily(
    Font(R.font.messiri_semibold, FontWeight.SemiBold), Font(R.font.messiri_bold, FontWeight.Bold))
val Body = FontFamily(
    Font(R.font.plex_regular, FontWeight.Normal), Font(R.font.plex_semibold, FontWeight.SemiBold))

private val Base = TextStyle(fontFamily = Body, textDirection = TextDirection.Rtl)

@Composable
fun ShararaTheme(content: @Composable () -> Unit) {
    MaterialTheme(darkColorScheme(primary = Gold, onPrimary = Night, background = Night,
        surface = Night, onSurface = Ivory, onBackground = Ivory)) {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl,
            LocalTextStyle provides Base,
            LocalContentColor provides Ivory,
            content = content,
        )
    }
}
