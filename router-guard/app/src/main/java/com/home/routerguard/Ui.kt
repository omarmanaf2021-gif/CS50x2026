package com.home.routerguard

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val Ink = Color(0xFF0E1B1F)
val Amber = Color(0xFFF2B84B)
val Alert = Color(0xFFC8372D)

private val Light = lightColorScheme(
    primary = Color(0xFF0F5C63), onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE6E4), onPrimaryContainer = Color(0xFF08363A),
    secondaryContainer = Color(0xFFD5E5E2), onSecondaryContainer = Color(0xFF12302F),
    background = Color(0xFFF1F5F4), onBackground = Ink,
    surface = Color(0xFFF1F5F4), onSurface = Ink, onSurfaceVariant = Color(0xFF4C5F62),
    surfaceContainer = Color(0xFFE4ECEA), surfaceContainerLowest = Color.White, surfaceContainerHigh = Color(0xFFFFFFFF),
    outline = Color(0xFF7C8E90), outlineVariant = Color(0xFFCBD7D6),
    error = Alert, errorContainer = Color(0xFFFBE1DD), onErrorContainer = Color(0xFF6E1610),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF86CFCB), onPrimary = Color(0xFF05302F),
    primaryContainer = Color(0xFF1C4A4D), onPrimaryContainer = Color(0xFFCFE6E4),
    secondaryContainer = Color(0xFF234044), onSecondaryContainer = Color(0xFFD5E5E2),
    background = Ink, onBackground = Color(0xFFE9F1EF),
    surface = Ink, onSurface = Color(0xFFE9F1EF), onSurfaceVariant = Color(0xFFA5B8B9),
    surfaceContainer = Color(0xFF14262B), surfaceContainerLowest = Color(0xFF172B30), surfaceContainerHigh = Color(0xFF1B3238),
    outline = Color(0xFF71878A), outlineVariant = Color(0xFF2B444A),
    error = Color(0xFFFF8A7E), onError = Color(0xFF4A0B06), errorContainer = Color(0xFF5A1C17), onErrorContainer = Color(0xFFFFDAD5),
)

@Composable
fun GuardTheme(content: @Composable () -> Unit) {
    MaterialTheme(if (isSystemInDarkTheme()) Dark else Light, typography = Typography()) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)
    }
}

/** الماك وعناوين IP تُكتب من اليسار دائماً، حتى داخل سطر عربي. */
fun ltr(s: String) = "\u2066$s\u2069"

fun ago(t: Long, now: Long): String {
    val m = (now - t) / 60_000
    return when {
        m < 1 -> "الآن"
        m < 60 -> "قبل $m د"
        m < 24 * 60 -> "قبل ${m / 60} س"
        else -> "قبل ${m / 1440} يوم"
    }
}

fun clock(t: Long): String = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(t))
fun day(t: Long): String = SimpleDateFormat("EEEE d MMMM", Locale("ar")).format(Date(t))

/** ‏getSystemService(Class) غير موجودة قبل أندرويد 6. */
inline fun <reified T : Any> android.content.Context.service(): T = androidx.core.content.ContextCompat.getSystemService(this, T::class.java)!!
