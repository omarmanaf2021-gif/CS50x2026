package app.nebras.ui

import android.app.Activity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.nebras.R

object Ink {
    val Deep = Color(0xFF08262B)
    val Panel = Color(0xFF0F3840)
    val Raised = Color(0xFF184C55)
    val Line = Color(0xFF2A6570)
    val Saffron = Color(0xFFF2B134)
    val Clay = Color(0xFFF08A66)
    val Cream = Color(0xFFF6EBD6)
    val Mist = Color(0xFFA9C6C6)
}

@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, vararg weights: Int) = FontFamily(weights.map {
    Font(res, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
})

object Fonts {
    val Body = variable(R.font.alexandria, 300, 400, 500, 600, 700)
    val Kufi = variable(R.font.reem_kufi, 400, 600, 700)
    val Marhey = variable(R.font.marhey, 400, 600)
    val Changa = variable(R.font.changa, 500, 700)
    val Ruqaa = FontFamily(Font(R.font.aref_ruqaa))
    val Lalezar = FontFamily(Font(R.font.lalezar))
    val Rakkas = FontFamily(Font(R.font.rakkas))
}

@Composable
fun NebrasTheme(content: @Composable () -> Unit) {
    fun t(size: Int, line: Int, w: FontWeight = FontWeight.Normal, f: FontFamily = Fonts.Body) =
        TextStyle(fontFamily = f, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, textDirection = TextDirection.Content,
            // Without this, Compose trims the first and last line and clips the dots under Arabic letters.
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Ink.Saffron, onPrimary = Ink.Deep, background = Ink.Deep, onBackground = Ink.Cream,
            surface = Ink.Panel, onSurface = Ink.Cream, surfaceContainerHigh = Ink.Panel, onSurfaceVariant = Ink.Mist,
            outline = Ink.Line, error = Ink.Clay, onError = Ink.Deep,
        ),
        typography = Typography(
            displayLarge = t(56, 72, FontWeight.Bold, Fonts.Kufi), headlineLarge = t(30, 42, FontWeight.Bold, Fonts.Kufi),
            headlineSmall = t(20, 31, FontWeight.SemiBold), titleMedium = t(16, 29, FontWeight.Medium),
            bodyLarge = t(16, 28), bodyMedium = t(14, 24), labelLarge = t(15, 22, FontWeight.Medium), labelMedium = t(12, 18),
        ),
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalContentColor provides Ink.Cream, content = content)
    }
}

object Icons {
    private fun icon(name: String, vararg d: String, fill: Boolean = false, mirror: Boolean = false) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirror).apply {
            d.forEach {
                addPath(addPathNodes(it), fill = if (fill) SolidColor(Color.White) else null,
                    stroke = if (fill) null else SolidColor(Color.White), strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            }
        }.build()

    val Back = icon("back", "M15 5 L8 12 L15 19", mirror = true)
    val Send = icon("send", "M12 20 V5", "M5.5 11 L12 4.5 L18.5 11")
    val Stop = icon("stop", "M7 7 H17 V17 H7 Z", fill = true)
    val Photo = icon("photo", "M4 5 H20 V19 H4 Z", "M4 16 L9 11 L14 16 L16.5 13.5 L20 17", "M15.5 9 h.01")
    val Globe = icon("globe", "M12 3 a9 9 0 1 0 0.01 0 Z", "M3 12 H21", "M12 3 C8 7 8 17 12 21 C16 17 16 7 12 3")
    val Copy = icon("copy", "M9 9 H20 V20 H9 Z", "M5 15 H4 V4 H15 V5")
    val Retry = icon("retry", "M19 12 a7 7 0 1 1 -2.2 -5.1", "M19 4 V8 H15")
    val Trash = icon("trash", "M5 7 H19", "M9 7 V4 H15 V7", "M7 7 L8 20 H16 L17 7")
    val Gear = icon("tune", "M4 7 H13", "M17 7 H20", "M15 5 V9", "M4 17 H7", "M11 17 H20", "M9 15 V19")
    val Plus = icon("plus", "M12 5 V19", "M5 12 H19")
    val Check = icon("check", "M5 12.5 L10 17.5 L19 7")
    val Cross = icon("cross", "M6 6 L18 18", "M18 6 L6 18")
    val Erase = icon("erase", "M9 6 H21 V18 H9 L3 12 Z", "M12.5 9.5 L17.5 14.5", "M17.5 9.5 L12.5 14.5")
    val Talk = icon("talk", "M4 5 H20 V16 H11 L6 20 V16 H4 Z")
}

/** Shrinks slightly under the finger. */
@Composable
fun Modifier.press(enabled: Boolean = true, label: String? = null, role: Role = Role.Button, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val k by animateFloatAsState(if (down) .96f else 1f, spring(dampingRatio = .5f, stiffness = 700f), label = "press")
    return graphicsLayer { scaleX = k; scaleY = k }
        .clickable(src, null, enabled, label, role, onClick)
}

@Composable
fun Pill(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true,
    fill: Color = Ink.Saffron, ink: Color = Ink.Deep, shape: Shape = RoundedCornerShape(16.dp), font: FontFamily? = null, ground: Color = Ink.Deep,
) = Row(
    modifier.press(enabled, onClick = onClick).clip(shape).background(if (enabled) fill else fill.copy(alpha = .3f).compositeOver(ground))
        .defaultMinSize(minHeight = 52.dp).padding(horizontal = 22.dp, vertical = 10.dp),
    Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) {
    if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = ink)
    Text(text, color = ink, style = MaterialTheme.typography.labelLarge.let { if (font != null) it.copy(fontFamily = font, fontSize = 18.sp) else it })
}

@Composable
fun IconBtn(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Ink.Cream,
            fill: Color = Color.Transparent, enabled: Boolean = true, size: Dp = 48.dp) = Box(
    modifier.size(size).semantics { contentDescription = label }.press(enabled, onClick = onClick).clip(RoundedCornerShape(14.dp)).background(fill),
    Alignment.Center,
) { Icon(icon, null, Modifier.size(22.dp), tint = if (enabled) tint else tint.copy(alpha = .4f)) }

/** Dark system icons while a light screen is showing, light ones again when it leaves. */
@Composable
fun SystemIcons(ground: Color) {
    val view = LocalView.current
    DisposableEffect(ground) {
        val bars = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        val light = ground.luminance() > .4f
        bars?.isAppearanceLightStatusBars = light
        bars?.isAppearanceLightNavigationBars = light
        onDispose { bars?.isAppearanceLightStatusBars = false; bars?.isAppearanceLightNavigationBars = false }
    }
}

val screenPad = PaddingValues(horizontal = 20.dp)
