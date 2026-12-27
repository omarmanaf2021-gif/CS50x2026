package com.waraqati.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.waraqati.app.offline.Photos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

/** Moves between screens: deeper ones come in from the left, as Arabic pages turn. */
fun <T> AnimatedContentTransitionScope<T>.turn(deeper: Boolean): ContentTransform {
    val d = if (deeper) -1 else 1
    return (slideInHorizontally(tween(340, easing = FastOutSlowInEasing)) { d * it / 4 } + fadeIn(tween(260, 60))) togetherWith
        (slideOutHorizontally(tween(340, easing = FastOutSlowInEasing)) { -d * it / 6 } + fadeOut(tween(180)))
}

/** Click with a small press-in, so a tap is felt at once even on a slow phone. */
@Composable
fun Modifier.press(onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }; val down by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (down) .95f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "press")
    return graphicsLayer { scaleX = s; scaleY = s }.clickable(source, null, role = Role.Button, onClick = onClick)
}

/** Rises into place shortly after its neighbours, once. */
@Composable
fun Modifier.enter(index: Int): Modifier {
    var shown by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val a by animateFloatAsState(if (shown) 1f else 0f, tween(420, index * 70, FastOutSlowInEasing), label = "enter")
    LaunchedEffect(Unit) { shown = true }
    return graphicsLayer { alpha = a; translationY = (1 - a) * 28.dp.toPx() }
}

private val Pen = Color(0xFF3B5BA9)

/** Opening picture: a pen writes crooked lines, then a sweep turns them into a printed exam. [still] shows one moment of it, for phones with animations turned off. */
@Composable
fun HandToPrint(modifier: Modifier = Modifier, still: Float? = if (android.os.Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled()) .58f else null) {
    val moving by rememberInfiniteTransition(label = "hero").animateFloat(0f, 1f, infiniteRepeatable(tween(6800, easing = LinearEasing)), label = "hero")
    val wave = remember { Path() }
    Canvas(modifier) {
        val t = still ?: moving
        val h = size.height; val w = h * .76f; val left = (size.width - w) / 2
        val write = (t / .42f).coerceIn(0f, 1f); val sweep = FastOutSlowInEasing.transform(((t - .48f) / .22f).coerceIn(0f, 1f)); val fade = ((t - .95f) / .05f).coerceIn(0f, 1f)
        rotate(-3.2f * (1 - sweep)) {
            drawRoundRect(Color(0x14000000), Offset(left + 3.dp.toPx(), 5.dp.toPx()), Size(w, h - 6.dp.toPx()), CornerRadius(7.dp.toPx()))
            drawRoundRect(Color.White, Offset(left, 0f), Size(w, h - 6.dp.toPx()), CornerRadius(7.dp.toPx()))
            val pad = w * .11f; val right = left + w - pad; val inner = w - 2 * pad; val n = 7; val gap = (h - 6.dp.toPx()) * .8f / n; val top = h * .13f
            val edge = left + w * (1 - sweep) // the sweep runs from right to left
            for (i in 0 until n) {
                val y = top + gap * i; val length = inner * LENGTHS[i]
                clipRight(edge, left + w, h) { printed(i, right, y, length, pad, left, w, 1 - fade) }
                clipLeft(edge, h) {
                    drawLine(Color(0x33779FCB), Offset(left, y + gap * .3f), Offset(left + w, y + gap * .3f), 1.dp.toPx())
                    val done = (write * n - i).coerceIn(0f, 1f)
                    if (done > 0) {
                        wave.reset(); val steps = 120
                        for (q in 0..(steps * done).toInt()) {
                            val u = q / steps.toFloat(); val x = right - length * u
                            val yy = y + sin(u * 2 * PI * (7 + i % 3)).toFloat() * gap * .13f * (1 + .7f * sin(u * 11 + i)) + u * gap * .12f * (if (i % 2 == 0) 1 else -1)
                            if (q == 0) wave.moveTo(x, yy) else wave.lineTo(x, yy)
                        }
                        drawPath(wave, Pen.copy(alpha = 1 - fade), style = Stroke(1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        if (done < 1f) pen(Offset(right - length * done, y))
                    }
                }
            }
            if (sweep > 0f && sweep < 1f) drawLine(Leaf, Offset(edge, 0f), Offset(edge, h - 6.dp.toPx()), 2.dp.toPx())
        }
    }
}

private val LENGTHS = floatArrayOf(.62f, .96f, .84f, .92f, .96f, .74f, .88f)

private fun DrawScope.printed(i: Int, right: Float, y: Float, length: Float, pad: Float, left: Float, w: Float, a: Float) {
    val c = Color(0xFF2A2F3A).copy(alpha = a); val th = 3.dp.toPx()
    when (i) {
        0 -> { val bw = w * .5f; drawRoundRect(Ink.copy(alpha = a), Offset(left + (w - bw) / 2, y - 6.dp.toPx()), Size(bw, 12.dp.toPx()), CornerRadius(3.dp.toPx())) }
        1, 4 -> { drawRoundRect(Color(0xFFDCE4F5).copy(alpha = a), Offset(left + pad, y - 6.dp.toPx()), Size(w - 2 * pad, 12.dp.toPx()), CornerRadius(2.dp.toPx())); drawLine(Ink.copy(alpha = a), Offset(right - 5.dp.toPx(), y), Offset(right - length * .55f, y), th) }
        else -> drawLine(c, Offset(right - 7.dp.toPx(), y), Offset(right - length, y), 2.dp.toPx())
    }
}
private inline fun DrawScope.clipRight(from: Float, to: Float, h: Float, crossinline block: DrawScope.() -> Unit) { if (to - from > .5f) { drawContext.canvas.save(); drawContext.canvas.clipRect(from, -h, to + h, 2 * h); block(); drawContext.canvas.restore() } }
private inline fun DrawScope.clipLeft(to: Float, h: Float, crossinline block: DrawScope.() -> Unit) { drawContext.canvas.save(); drawContext.canvas.clipRect(-h, -h, to, 2 * h); block(); drawContext.canvas.restore() }
private fun DrawScope.pen(at: Offset) {
    val l = 20.dp.toPx()
    drawLine(Ink, at + Offset(l * .16f, -l * .2f), at + Offset(l * .7f, -l * .86f), 4.5.dp.toPx(), StrokeCap.Round)
    drawLine(Pen, at, at + Offset(l * .16f, -l * .2f), 2.4.dp.toPx(), StrokeCap.Round)
}

/** The teacher's own page while it is read: a light passes over it, and the part already read brightens. */
@Composable
fun ScannedPage(photo: File?, progress: Float, modifier: Modifier = Modifier) {
    val bmp by produceState<ImageBitmap?>(null, photo) { value = photo?.let { f -> withContext(Dispatchers.IO) { runCatching { Photos.loadUpright(f, 700).asImageBitmap() }.getOrNull() } } }
    val beam by rememberInfiniteTransition(label = "scan").animateFloat(0f, 1f, infiniteRepeatable(tween(2300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "scan")
    val read by animateFloatAsState(progress, tween(600), label = "read")
    val b = bmp ?: return Box(modifier)
    Box(modifier, Alignment.Center) {
        Image(b, "الورقة أثناء قراءتها", Modifier.aspectRatio(b.width / b.height.toFloat(), matchHeightConstraintsFirst = true).shadow(4.dp, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp)).drawWithContent {
            drawContent()
            val done = size.height * read
            drawRect(Color(0x66101B33), Offset(0f, done), Size(size.width, size.height - done))
            val y = size.height * beam; val glow = 46.dp.toPx()
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x5548D597), Color.Transparent), y - glow, y + glow), Offset(0f, y - glow), Size(size.width, 2 * glow))
            drawLine(Color(0xFF48D597), Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
        }, contentScale = ContentScale.Fit)
    }
}

/** A sheet coming out of a printer: slides down and settles. */
@Composable
fun Modifier.printed(index: Int): Modifier {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(index.coerceAtMost(3) * 120L); p.animateTo(1f, spring(.78f, 170f)) }
    return graphicsLayer { translationY = (p.value - 1) * size.height * .35f; alpha = p.value.coerceIn(0f, 1f); rotationZ = (1 - p.value) * -2.5f }
}

/** A tick that draws itself in a filled circle. */
@Composable
fun Tick(modifier: Modifier = Modifier) {
    val p = remember { Animatable(0f) }; LaunchedEffect(Unit) { p.animateTo(1f, tween(620, easing = FastOutSlowInEasing)) }
    Canvas(modifier) {
        val s = size.minDimension; val v = p.value
        drawCircle(Leaf, s / 2 * (v * 2).coerceAtMost(1f))
        val a = Offset(s * .28f, s * .53f); val b = Offset(s * .44f, s * .68f); val c = Offset(s * .74f, s * .36f); val w = s * .09f
        val u = ((v - .4f) / .2f).coerceIn(0f, 1f); val z = ((v - .6f) / .4f).coerceIn(0f, 1f)
        if (u > 0) drawLine(Color.White, a, a + (b - a) * u, w, StrokeCap.Round)
        if (z > 0) drawLine(Color.White, b, b + (c - b) * z, w, StrokeCap.Round)
    }
}
