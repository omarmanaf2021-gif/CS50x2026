package app.nebras.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** A complete look for one exam: colours, lettering, shapes, scenery and the way questions change. */
enum class World(
    val label: String, val font: FontFamily, val ground: Color, val card: Color, val ink: Color, val accent: Color, val onAccent: Color,
    val good: Color, val bad: Color, val shape: Shape, val grid: Boolean, val turn: Turn,
) {
    Orbit("مدار", Fonts.Kufi, Color(0xFF0B1030), Color(0xFF1B2358), Color(0xFFEDEBFF), Color(0xFFFFC857), Color(0xFF0B1030),
        Color(0xFF7FE0B0), Color(0xFFFF9A8B), RoundedCornerShape(30.dp), false, Turn.Zoom),
    Tide("موج", Fonts.Marhey, Color(0xFFDDF1EE), Color(0xFFFFFFFF), Color(0xFF0B3B46), Color(0xFFC8431C), Color(0xFFFFFFFF),
        Color(0xFF0B7A55), Color(0xFFB3261E), RoundedCornerShape(26.dp, 26.dp, 26.dp, 4.dp), false, Turn.Rise),
    Folio("مخطوط", Fonts.Ruqaa, Color(0xFFF1E3C4), Color(0xFFFAF2DF), Color(0xFF3A2313), Color(0xFF9C2C1F), Color(0xFFFAF2DF),
        Color(0xFF2F6B3A), Color(0xFF9C2C1F), RoundedCornerShape(2.dp), false, Turn.Page),
    Lab("مختبر", Fonts.Changa, Color(0xFFCDEB8B), Color(0xFFF3FBDD), Color(0xFF17300F), Color(0xFF5B2BE0), Color(0xFFFFFFFF),
        Color(0xFF1E6B2C), Color(0xFFB0203A), CutCornerShape(14.dp), true, Turn.Drop),
    Arcade("أركيد", Fonts.Lalezar, Color(0xFF2A0F4A), Color(0xFF43206E), Color(0xFFFFF3FB), Color(0xFF4DE8E0), Color(0xFF2A0F4A),
        Color(0xFF7CF29A), Color(0xFFFF8FA8), RoundedCornerShape(0.dp), true, Turn.Slide),
    Dunes("كثبان", Fonts.Rakkas, Color(0xFFF7B977), Color(0xFFFFE3BF), Color(0xFF3B1020), Color(0xFF7A1F3D), Color(0xFFFFE9CF),
        Color(0xFF2C5E2E), Color(0xFF9E1B1B), RoundedCornerShape(20.dp, 6.dp, 20.dp, 6.dp), false, Turn.Fade);

    enum class Turn { Zoom, Rise, Page, Drop, Slide, Fade }
}

/** The moving backdrop. [seed] scatters its pieces, so two exams in one world still differ. */
@Composable
fun WorldScene(w: World, seed: Int, modifier: Modifier = Modifier) {
    val t by clock(60f)
    val bits = remember(w, seed) { Random(seed).let { r -> List(26) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat()) } } }
    Canvas(modifier.fillMaxSize().clipToBounds()) {
        drawRect(w.ground)
        when (w) {
            World.Orbit -> orbit(t, bits, w)
            World.Tide -> tide(t, bits)
            World.Folio -> folio(t, bits, w)
            World.Lab -> lab(t, bits, w)
            World.Arcade -> arcade(t, bits, w)
            World.Dunes -> dunes(t, bits)
        }
    }
}

// Every speed below is a whole number of cycles per 60 s, so the loop has no visible seam.
private const val TAU = (2 * PI).toFloat()
private fun turn(t: Float, cycles: Int) = t / 60f * cycles * TAU
private operator fun Size.times(f: FloatArray) = Offset(width * f[0], height * f[1])

private fun DrawScope.orbit(t: Float, bits: List<FloatArray>, w: World) {
    bits.forEach { b -> drawCircle(w.ink, (.6f + b[2] * 1.3f).dp.toPx(), size * b, alpha = .25f + .5f * (.5f + .5f * sin(turn(t, 6 + (b[3] * 12).toInt()) + b[2] * TAU))) }
    val c = Offset(size.width * .12f, size.height * .16f)
    val u = size.minDimension
    drawCircle(Brush.radialGradient(listOf(w.accent, w.accent.copy(alpha = 0f)), c, u * .24f), u * .24f, c, alpha = .45f)
    drawCircle(w.accent, u * .075f, c)
    for (i in 0 until 4) {
        val r = u * (.24f + i * .19f)
        drawCircle(w.ink, r, c, alpha = .16f, style = Stroke(1.dp.toPx()))
        val p = polar(c, r, turn(t, 5 - i) + bits[i][0] * TAU)
        drawCircle(listOf(Color(0xFFFF9A8B), Color(0xFF8FB8FF), w.accent, Color(0xFFB79CFF))[i], u * (.014f + bits[i][1] * .02f), p)
    }
}

private fun DrawScope.tide(t: Float, bits: List<FloatArray>) {
    val colors = listOf(Color(0xFFB4DFDB), Color(0xFF86C9C6), Color(0xFF4FA9AC))
    val sun = Offset(size.width * (.15f + bits[0][0] * .2f), size.height * .2f)
    drawCircle(Color(0xFFF4A37F), size.minDimension * .09f, sun, alpha = .8f)
    colors.forEachIndexed { i, c ->
        val base = size.height * (.76f + i * .08f)
        val amp = size.height * (.022f - i * .004f)
        val path = Path().apply {
            moveTo(0f, size.height)
            var x = 0f
            while (x <= size.width + 16) {
                lineTo(x, base + amp * sin(x / size.width * TAU * (1.2f + i * .4f) + turn(t, 8 + i * 4) * (if (i % 2 == 0) 1 else -1) + bits[i][2] * TAU))
                x += 16
            }
            lineTo(size.width, size.height); close()
        }
        drawPath(path, c)
    }
}

private fun DrawScope.folio(t: Float, bits: List<FloatArray>, w: World) {
    bits.take(9).forEach { b -> drawCircle(Color(0xFFD9BF8C), size.minDimension * (.02f + b[2] * .09f), size * b, alpha = .18f) }
    val m = 9.dp.toPx()
    listOf(m to 2.2f, m * 1.7f to .9f).forEach { (g, s) ->
        drawRect(w.accent, Offset(g, g), Size(size.width - 2 * g, size.height - 2 * g), alpha = .7f, style = Stroke(s.dp.toPx()))
    }
    // An illuminated medallion, turning as slowly as a page is read.
    val c = Offset(size.width * .14f, size.height * .9f)
    val r = size.minDimension * .3f
    for (i in 0 until 3) drawPath(starPath(c, r * (1 - i * .27f), .62f, turn(t, if (i % 2 == 0) 1 else -1) / 2f, 12), w.accent, alpha = .3f, style = Stroke(1.3.dp.toPx()))
}

private fun DrawScope.lab(t: Float, bits: List<FloatArray>, w: World) {
    bits.forEachIndexed { i, b ->
        val up = (b[1] + t / 60f * (2 + (b[3] * 5).toInt())) % 1f
        val r = size.minDimension * (.012f + b[2] * .055f)
        val x = size.width * b[0] + sin(turn(t, 12) + b[3] * TAU) * r * .6f
        val p = Offset(x, size.height * (1.08f - up * 1.2f))
        if (i % 3 == 0) drawCircle(w.accent, r, p, alpha = .16f) else drawCircle(w.ink, r, p, alpha = .22f, style = Stroke(1.6.dp.toPx()))
        drawCircle(Color.White, r * .22f, p + Offset(-r * .35f, -r * .35f), alpha = .8f)
    }
}

private fun DrawScope.arcade(t: Float, bits: List<FloatArray>, w: World) {
    val horizon = size.height * .68f
    val pink = Color(0xFFFF4F9A)
    bits.take(16).forEach { b ->
        val s = (2 + (b[2] * 3).toInt()).dp.toPx()
        if (sin(turn(t, 20 + (b[3] * 20).toInt()) + b[0] * TAU) > -.4f) drawRect(w.ink, Offset(size.width * b[0], horizon * b[1]), Size(s, s), alpha = .55f)
    }
    for (i in -9..9) drawLine(pink, Offset(size.width / 2 + i * size.width * .06f, horizon), Offset(size.width / 2 + i * size.width * .38f, size.height), 1.3.dp.toPx(), alpha = .55f)
    for (i in 0 until 9) {
        val k = ((i + (t * .5f) % 1f) / 9f).pow(2.2f)
        val y = horizon + (size.height - horizon) * k
        drawLine(pink, Offset(0f, y), Offset(size.width, y), 1.3.dp.toPx(), alpha = .15f + .5f * k)
    }
    drawLine(w.accent, Offset(0f, horizon), Offset(size.width, horizon), 2.dp.toPx())
}

private fun DrawScope.dunes(t: Float, bits: List<FloatArray>) {
    drawRect(Brush.verticalGradient(listOf(Color(0xFFFFD9A0), Color(0xFFF7A668))))
    val sun = Offset(size.width * (.16f + bits[0][0] * .15f), size.height * (.2f + .02f * sin(turn(t, 3))))
    for (i in 3 downTo 0) drawCircle(Color(0xFFFFF0CF), size.minDimension * (.09f + i * .045f), sun, alpha = if (i == 0) 1f else .2f)
    listOf(Color(0xFFF08F55), Color(0xFFDC6B45), Color(0xFFB9483F)).forEachIndexed { i, c ->
        val y = size.height * (.74f + i * .085f)
        val shift = size.width * (.12f * sin(turn(t, 1 + i) + bits[i + 1][0] * TAU))
        val h = size.height * .09f
        drawPath(Path().apply {
            moveTo(-size.width * .3f, size.height)
            lineTo(-size.width * .3f, y)
            cubicTo(size.width * .1f + shift, y - h, size.width * .3f + shift, y + h * .6f, size.width * .62f + shift, y - h * .2f)
            cubicTo(size.width * .8f + shift, y - h * .7f, size.width, y + h * .3f, size.width * 1.3f, y - h * .2f)
            lineTo(size.width * 1.3f, size.height); close()
        }, c)
    }
}

/** Star confetti for a strong result; [p] runs 0..1 once. */
@Composable
fun StarBurst(p: () -> Float, colors: List<Color>, modifier: Modifier = Modifier) {
    val bits = remember { List(54) { FloatArray(5) { Random.nextFloat() } } }
    Canvas(modifier.fillMaxSize()) {
        val k = p()
        if (k <= 0f || k >= 1f) return@Canvas
        val o = Offset(size.width / 2, size.height * .3f)
        bits.forEachIndexed { i, b ->
            val d = size.maxDimension * (.15f + b[0] * .5f) * (1 - (1 - k).pow(3))
            val q = polar(o, d, b[1] * TAU) + Offset(0f, size.height * .45f * k * k)
            drawPath(starPath(q, (4 + b[2] * 8).dp.toPx(), turn = k * 9 * (b[3] - .5f)), colors[i % colors.size], alpha = (1 - k).pow(.6f))
        }
    }
}

