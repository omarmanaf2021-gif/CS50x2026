package app.nebras.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** Inner-to-outer radius of the khatam, the star made by two squares turned 45° apart. */
const val KHATAM = .7654f

fun polar(c: Offset, r: Float, a: Float) = Offset(c.x + r * cos(a), c.y + r * sin(a))

fun starPath(c: Offset, r: Float, inner: Float = KHATAM, turn: Float = 0f, points: Int = 8, into: Path = Path()): Path {
    for (i in 0 until points * 2) {
        val p = polar(c, if (i % 2 == 0) r else r * inner, turn + (PI / points * i - PI / 2).toFloat())
        if (i == 0) into.moveTo(p.x, p.y) else into.lineTo(p.x, p.y)
    }
    into.close()
    return into
}

class StarShape(private val fraction: Float = 1f, private val cover: Boolean = false, private val turn: Float = 0f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val full = if (cover) hypot(size.width, size.height) / 2 / KHATAM else size.minDimension / 2
        return Outline.Generic(starPath(Offset(size.width / 2, size.height / 2), full * fraction, turn = turn))
    }
}

/** Seconds, looping over [period]. Holds still when the system has animations turned off. */
@Composable
fun clock(period: Float): State<Float> = rememberInfiniteTransition(label = "clock")
    .animateFloat(0f, period, infiniteRepeatable(tween((period * 1000).toInt(), easing = LinearEasing), RepeatMode.Restart), label = "t")

/**
 * An eight-fold rosette drawn the way a craftsman lays it out: circle, two squares, the crossing star, then petals.
 * [draw] runs 0..1 over the construction and [fill] fades in the finished tile.
 */
@Composable
fun Rosette(draw: () -> Float, modifier: Modifier = Modifier, line: Color = Ink.Saffron, fill: () -> Float = { 0f }, turn: () -> Float = { 0f }) {
    val cache = remember { RosetteCache() }
    Canvas(modifier) {
        val parts = cache.at(size)
        val p = draw()
        val c = center
        val r = size.minDimension / 2 * .96f
        rotate(turn()) {
            val f = fill()
            if (f > 0) {
                drawPath(starPath(c, r * .78f), Ink.Panel, alpha = f)
                drawPath(starPath(c, r * .40f), line, alpha = f)
            }
            parts.forEachIndexed { i, ring ->
                val span = 1f / (parts.size * .62f)
                val start = i * (1f - span) / (parts.size - 1)
                val k = ((p - start) / span).coerceIn(0f, 1f)
                if (k > 0) ring.forEach { m ->
                    val seg = Path()
                    m.getSegment(0f, m.length * k, seg, true)
                    drawPath(seg, if (i == 0) line.copy(alpha = .55f) else line,
                        style = Stroke((if (i == 1) 2.4f else 1.4f).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}

private class RosetteCache {
    private var size = Size.Zero
    private var parts = emptyList<List<PathMeasure>>()

    /** One entry per stage; the loops within a stage are drawn together. */
    fun at(s: Size): List<List<PathMeasure>> {
        if (s == size) return parts
        size = s
        val c = Offset(s.width / 2, s.height / 2)
        val r = s.minDimension / 2 * .96f
        fun ring(rad: Float, step: Int, n: Int = 8, from: Float = -PI.toFloat() / 2): List<Path> {
            // {n/step} star polygon, split into as many closed loops as it needs.
            val seen = BooleanArray(n)
            return (0 until n).mapNotNull { s0 ->
                if (seen[s0]) return@mapNotNull null
                Path().apply {
                    var i = s0
                    do {
                        val q = polar(c, rad, from + (2 * PI / n * i).toFloat())
                        if (i == s0) moveTo(q.x, q.y) else lineTo(q.x, q.y)
                        seen[i] = true; i = (i + step) % n
                    } while (i != s0)
                    close()
                }
            }
        }
        val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }
        val h = (PI / 8 * .55).toFloat()
        val petals = (0 until 8).map { i ->
            val a = (PI / 4 * i - PI / 2).toFloat()
            Path().apply {
                listOf(polar(c, r, a), polar(c, r * .72f, a - h), polar(c, r * .5f, a), polar(c, r * .72f, a + h))
                    .forEachIndexed { k, q -> if (k == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }
                close()
            }
        }
        // PathMeasure only sees the first loop of a path, so every loop gets its own.
        parts = listOf(listOf(circle), ring(r * .78f, 2), ring(r * .78f, 3), listOf(starPath(c, r * .40f)), petals)
            .map { stage -> stage.map { PathMeasure().apply { setPath(it, false) } } }
        return parts
    }
}

/**
 * The classic star-and-cross tiling. A wave leaves the middle and turns each tile into place as it passes;
 * [wave] runs 0..1 and [time] keeps the settled wall faintly alive.
 */
@Composable
fun TileWall(wave: () -> Float, time: () -> Float, modifier: Modifier = Modifier, strength: Float = 1f, tile: Float = 74f) {
    Canvas(modifier.fillMaxSize()) { tileWall(wave(), time(), strength, tile.dp.toPx()) }
}

private fun DrawScope.tileWall(w: Float, t: Float, strength: Float, step: Float) {
    if (w <= 0f) return
    val r = step / 2
    val reach = hypot(size.width, size.height) / 2 + step
    val cols = (size.width / step).toInt() / 2 + 2
    val rows = (size.height / step).toInt() / 2 + 2
    val path = Path()
    for (i in -cols..cols) for (j in -rows..rows) {
        val c = Offset(center.x + i * step, center.y + j * step)
        val d = sqrt(((i * i) + (j * j)).toFloat()) * step / reach
        val k = ((w * 1.35f - d) / .35f).coerceIn(0f, 1f)
        if (k <= 0f) continue
        val ease = 1 - (1 - k) * (1 - k)
        path.reset()
        starPath(c, r * ease, turn = (1 - ease) * PI.toFloat() / 4, into = path)
        val crest = (1 - k) * .9f
        val breathe = .5f + .5f * sin(t * .8f + (i * 1.7f + j * 2.3f))
        drawPath(path, Ink.Raised, alpha = strength * (.16f + .16f * breathe) * ease)
        drawPath(path, if (crest > .02f) Ink.Saffron else Ink.Line, alpha = (strength * (.35f + crest)).coerceAtMost(1f), style = Stroke(1.2.dp.toPx()))
    }
}
