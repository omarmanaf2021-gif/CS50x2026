package com.waraqati.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

val Gold = Color(0xFFFFC95C)
private val Night = Brush.linearGradient(listOf(Color(0xFF14264F), Color(0xFF2A3F86), Color(0xFF4B3A8C)))

private fun still() = !android.animation.ValueAnimator.areAnimatorsEnabled()

/** A number that runs from 0 to 1 over and over, or stands still where animations are turned off. Read it only while drawing. */
@Composable
private fun clock(ms: Int, rest: Float = .3f): State<Float> = if (still()) remember { mutableFloatStateOf(rest) } else rememberInfiniteTransition(label = "clock").animateFloat(0f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing)), label = "clock")

/** Deep blue with the shapes of a geometry lesson drifting upwards. */
@Composable
fun NightSky(content: @Composable BoxScope.() -> Unit) {
    val t = clock(26000)
    Box(Modifier.fillMaxSize().background(Night)) {
        Canvas(Modifier.matchParentSize()) { drift(t.value, 16, .16f) }
        content()
    }
}

/** The same sky behind the top of the first screen. */
@Composable
fun Modifier.sky(): Modifier { val t = clock(22000); return background(Night).drawWithContent { clipRect { drift(t.value, 9, .13f) }; drawContent() } }

private fun DrawScope.drift(t: Float, n: Int, alpha: Float) {
    for (i in 0 until n) {
        val seed = i * .618f % 1f; val laps = 1 + i % 2; val y = 1.15f - ((t * laps + seed) % 1f) * 1.3f
        val x = (i * .37f + .08f) % 1f + .03f * sin((t * 2 + seed) * 2 * PI).toFloat(); val s = (14 + 9 * (i % 4)).dp.toPx(); val c = Offset(x * size.width, y * size.height)
        val ink = (if (i % 3 == 0) Gold else Color.White).copy(alpha = alpha); val line = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        rotate((t * laps * 360 * (if (i % 2 == 0) 1 else -1) + i * 40) % 360, c) {
            when (i % 5) {
                0 -> drawCircle(ink, s / 2, c, style = line)
                1 -> drawPath(polygon(c, s * .62f, 3), ink, style = line)
                2 -> drawRoundRect(ink, c - Offset(s / 2, s / 2), Size(s, s), CornerRadius(4.dp.toPx()), style = line)
                3 -> drawPath(polygon(c, s * .6f, 6), ink, style = line)
                else -> { drawLine(ink, c - Offset(s / 2, 0f), c + Offset(s / 2, 0f), line.width, StrokeCap.Round); drawLine(ink, c - Offset(0f, s / 2), c + Offset(0f, s / 2), line.width, StrokeCap.Round) }
            }
        }
    }
}
private fun polygon(c: Offset, r: Float, n: Int) = Path().apply { for (i in 0 until n) { val a = -PI / 2 + 2 * PI * i / n; val x = c.x + r * cos(a).toFloat(); val y = c.y + r * sin(a).toFloat(); if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() }

/** Sheets in different looks that spread like a hand of cards and close again. */
@Composable
fun FanOfSheets(modifier: Modifier) {
    val t = clock(5200, .5f)
    Canvas(modifier) {
        val open = FastOutSlowInEasing.transform((sin(t.value * 2 * PI - PI / 2).toFloat() + 1) / 2); val h = size.height * .66f; val w = h * .72f; val c = Offset(size.width / 2, size.height * .56f)
        val looks = listOf(Color(0xFF8A1F3D), Color(0xFF0F6B5C), Color(0xFF5B3A8E), Color(0xFFA85408), Ink)
        looks.forEachIndexed { i, ink ->
            val k = i - 2; rotate(k * (3 + 12 * open), Offset(c.x, c.y + h * .75f)) {
                val o = c - Offset(w / 2, h / 2); drawRoundRect(Color(0x33000000), o + Offset(3.dp.toPx(), 5.dp.toPx()), Size(w, h), CornerRadius(8.dp.toPx())); drawRoundRect(Color.White, o, Size(w, h), CornerRadius(8.dp.toPx())); drawRoundRect(Color(0xFFC9CFDD), o, Size(w, h), CornerRadius(8.dp.toPx()), style = Stroke(1.dp.toPx()))
                if (i % 2 == 0) drawRoundRect(ink, o + Offset(w * .08f, h * .06f), Size(w * .84f, h * .12f), CornerRadius(5.dp.toPx())) else { drawRoundRect(ink, o + Offset(w * .05f, h * .035f), Size(w * .9f, h * .93f), CornerRadius(6.dp.toPx()), style = Stroke(1.5.dp.toPx())); drawRoundRect(ink.copy(alpha = .2f), o + Offset(w * .22f, h * .08f), Size(w * .56f, h * .1f), CornerRadius(5.dp.toPx())) }
                for (q in 0..1) { val y = o.y + h * (.3f + q * .33f); drawRoundRect(ink.copy(alpha = .22f), Offset(o.x + w * .1f, y), Size(w * .8f, h * .06f), CornerRadius(3.dp.toPx())); for (l in 1..2) drawLine(Color(0xFFB4BAC8), Offset(o.x + w * .9f, y + h * (.05f + l * .07f)), Offset(o.x + w * (.2f + .12f * l), y + h * (.05f + l * .07f)), 2.dp.toPx(), StrokeCap.Round) }
            }
        }
    }
}

/** A request, then the answer, then the page that changed. */
@Composable
fun TalkingBubbles(modifier: Modifier) {
    val t = clock(5600, .8f)
    Canvas(modifier) {
        fun pop(from: Float): Float { val u = ((t.value - from) / .09f).coerceIn(0f, 1f); val out = 1 - ((t.value - .94f) / .06f).coerceIn(0f, 1f); return (1 + 1.7f * (u - 1) * (u - 1) * (u - 1) + .7f * (u - 1) * (u - 1)) * out }
        fun bubble(at: Float, x: Float, y: Float, w: Float, h: Float, c: Color, draw: DrawScope.(Offset, Float) -> Unit) { val s = pop(at); if (s <= .01f) return; val o = Offset(size.width * x, size.height * y); val z = Size(size.width * w, size.height * h)
            scale(s, o + Offset(z.width / 2, z.height / 2)) { drawRoundRect(c, o, z, CornerRadius(18.dp.toPx())); draw(o, z.width) } }
        val th = 4.dp.toPx()
        bubble(.04f, .34f, .06f, .58f, .2f, Gold) { o, w -> for (i in 0..1) drawLine(Color(0xFF5A4310), o + Offset(w * .9f, size.height * (.065f + i * .07f)), o + Offset(w * (.12f + .3f * i), size.height * (.065f + i * .07f)), th, StrokeCap.Round) }
        bubble(.26f, .08f, .34f, .52f, .15f, Color.White) { o, w -> for (i in 0..2) { val u = sin(t.value * 40 - i).toFloat(); drawCircle(Ink, th * 1.1f, o + Offset(w * (.36f + i * .14f), size.height * .075f - u * th * .8f)) } }
        bubble(.46f, .08f, .56f, .7f, .4f, Color.White) { o, w ->
            drawRoundRect(Color(0xFFDCE4F5), o + Offset(w * .08f, size.height * .05f), Size(w * .84f, size.height * .06f), CornerRadius(th)); drawPath(polygon(o + Offset(w * .28f, size.height * .27f), size.height * .1f, 3), Ink, style = Stroke(th * .7f, join = StrokeJoin.Round))
            for (i in 0..2) { val g = ((t.value - .56f - i * .05f) / .07f).coerceIn(0f, 1f); if (g > 0) drawLine(if (i == 1) Leaf else Color(0xFFB4BAC8), o + Offset(w * .92f, size.height * (.17f + i * .07f)), o + Offset(w * (.92f - .4f * g), size.height * (.17f + i * .07f)), th * .8f, StrokeCap.Round) } }
    }
}

/** A band of light that crosses a button now and then. */
@Composable
fun Modifier.shine(): Modifier { val t = clock(3400, 0f); return drawWithContent { drawContent(); val p = t.value * 2.6f - .6f; if (p in -.4f..1.4f) clipRect { val x = size.width * p; drawRect(Brush.linearGradient(listOf(Color.Transparent, Color(0x40FFFFFF), Color.Transparent), Offset(x, 0f), Offset(x + size.height * 1.6f, size.height * .8f))) } } }

/** A sheet that swings open like a door whenever [key] changes. */
@Composable
fun Modifier.swing(key: Any): Modifier {
    val a = remember { Animatable(0f) }; var seen by remember { mutableStateOf(key) }
    LaunchedEffect(key) { if (seen != key) { seen = key; a.snapTo(1f); a.animateTo(0f, spring(.62f, 130f)) } }
    return graphicsLayer { rotationY = a.value * 78f; cameraDistance = 14 * density; val s = 1 - .1f * a.value.coerceIn(0f, 1f); scaleX = s; scaleY = s }
}

/** Paper scraps thrown once when a page has been read. */
@Composable
fun Confetti(done: () -> Unit) {
    val p = remember { Animatable(0f) }; val bits = remember { val r = Random(7); List(70) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat()) } }
    LaunchedEffect(Unit) { p.animateTo(1f, tween(2200, easing = LinearEasing)); done() }
    val colors = remember { listOf(Gold, Ink, Leaf, Color(0xFFE2657A), Color(0xFF7E63C7)) }
    Canvas(Modifier.fillMaxSize()) {
        val v = p.value; if (v >= 1f) return@Canvas
        bits.forEachIndexed { i, b ->
            val a = (-PI / 2 + (b[0] - .5) * 2.2); val speed = (.55f + .75f * b[1]) * size.height
            val at = Offset(size.width / 2 + (cos(a) * speed * v * .75).toFloat(), size.height * .62f + (sin(a) * speed * v).toFloat() + size.height * 1.05f * v * v); val s = (6 + 6 * b[2]).dp.toPx()
            rotate(v * 720 * (b[3] - .5f) * 2, at) { drawRect(colors[i % colors.size].copy(alpha = ((1 - v) * 3).coerceIn(0f, 1f)), at - Offset(s / 2, s / 4), Size(s, s / 2 * kotlin.math.abs(cos(v * 14 + i))) ) }
        }
    }
}
