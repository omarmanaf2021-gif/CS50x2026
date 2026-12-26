package com.waraqati.app.ui

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.waraqati.app.R

val Ink = Color(0xFF1F3A6E)
val Sheet = Color(0xFFF5F6FA)
val Amber = Color(0xFFB26A00)
val Leaf = Color(0xFF1E7B4F)

@OptIn(ExperimentalTextApi::class)
private fun cairo(w: Int) = Font(R.font.cairo, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
private val Cairo = FontFamily(cairo(400), cairo(600), cairo(700))

@Composable
fun WaraqatiTheme(content: @Composable () -> Unit) {
    val base = Typography()
    fun TextStyle.c(w: Int? = null) = copy(fontFamily = Cairo, fontWeight = w?.let { FontWeight(it) } ?: fontWeight, letterSpacing = 0.sp)
    MaterialTheme(
        colorScheme = lightColorScheme(primary = Ink, onPrimary = Color.White, primaryContainer = Color(0xFFDCE4F5), onPrimaryContainer = Ink, secondaryContainer = Color(0xFFDCE4F5), onSecondaryContainer = Ink,
            background = Sheet, surface = Sheet, surfaceVariant = Color(0xFFE6E9F1), onSurface = Color(0xFF1A1D24), onSurfaceVariant = Color(0xFF50586A), outline = Color(0xFF8A92A3), outlineVariant = Color(0xFFD5D9E3)),
        typography = Typography(headlineMedium = base.headlineMedium.c(700), headlineSmall = base.headlineSmall.c(700), titleLarge = base.titleLarge.c(700), titleMedium = base.titleMedium.c(700), titleSmall = base.titleSmall.c(600),
            bodyLarge = base.bodyLarge.c(), bodyMedium = base.bodyMedium.c(), bodySmall = base.bodySmall.c(), labelLarge = base.labelLarge.c(600), labelMedium = base.labelMedium.c(600), labelSmall = base.labelSmall.c()),
    ) { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content) }
}
