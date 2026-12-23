package com.omar.sharara

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection

val Ground = Color(0xFF06231F)
val Surface = Color(0xFF0E3630)
val Moss = Color(0xFF2A6B5F)
val Ink = Color(0xFFF1F6EE)
val Soft = Color(0xFFA3BDB5)
val Spark = Color(0xFFFFD23F)
val Ember = Color(0xFFFF6B4A)

val Alexandria = FontFamily(
    Font(R.font.alexandria_regular, FontWeight.Normal),
    Font(R.font.alexandria_semibold, FontWeight.SemiBold),
    Font(R.font.alexandria_extrabold, FontWeight.ExtraBold),
)

/** Content direction lets English headlines read left to right inside the Arabic layout. */
private val Base = TextStyle(fontFamily = Alexandria, textDirection = TextDirection.Content)

/** Any Arabic makes a headline right to left, even one that opens with an English name. */
fun headlineStyle(title: String) = Base.copy(
    textDirection = if (title.any { it in '\u0600'..'\u06ff' }) TextDirection.Rtl else TextDirection.Ltr)

@Composable
fun ShararaTheme(content: @Composable () -> Unit) {
    MaterialTheme(darkColorScheme(primary = Spark, onPrimary = Ground, background = Ground,
        surface = Ground, onSurface = Ink, onBackground = Ink)) {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl,
            LocalTextStyle provides Base,
            LocalContentColor provides Ink,
            content = content,
        )
    }
}
