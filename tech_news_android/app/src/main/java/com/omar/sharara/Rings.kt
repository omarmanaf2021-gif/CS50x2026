package com.omar.sharara

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val RINGS = 14

/** A ring in units of the drawing's radius. */
private class Ring(val x: Float, val width: Float, val height: Float, val alpha: Float)

/** Ring [i] as part of a turning globe, then of spreading waves, then of a chain of seven days. */
private fun ring(shape: Int, i: Int, time: Float): Ring = when (shape) {
    0 -> {
        val turn = cos(PI * (i.toFloat() / RINGS + time)).toFloat()
        Ring(0f, abs(turn), 1f, 0.35f + 0.65f * abs(turn))
    }
    1 -> {
        val reach = (i.toFloat() / RINGS + time) % 1f
        Ring(0f, reach, reach, 1 - reach)
    }
    else -> {
        val size = if (i < 7) 0.34f else 0.22f
        Ring((3 - i % 7) * 0.22f, size, size, if (i < 7) 0.9f else 0.45f)
    }
}

/** Fine gold rings that take a new shape as [shape] moves from 0 to 2. */
@Composable
fun Rings(modifier: Modifier, shape: () -> Float = { 0f }, grown: () -> Float = { 1f }) {
    val time by rememberInfiniteTransition(label = "rings")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(28_000, easing = LinearEasing)), label = "rings")
    Canvas(modifier) {
        val at = shape().coerceIn(0f, 2f)
        val from = at.toInt().coerceAtMost(1)
        val part = at - from
        val radius = minOf(size.width, size.height) / 2 * 0.92f * grown()
        val globe = (1 - at).coerceIn(0f, 1f)
        drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha = 0.16f), Color.Transparent), center, radius * 1.1f + 1f),
            radius * 1.1f)
        rotate(23f * globe) {
            for (i in 0 until RINGS) {
                val a = ring(from, i, time)
                val b = ring(from + 1, i, time)
                val half = Size(lerp(a.width, b.width, part) * radius, lerp(a.height, b.height, part) * radius)
                val middle = center + Offset(lerp(a.x, b.x, part) * radius, 0f)
                drawOval(GoldLeaf, middle - Offset(half.width, half.height), half * 2f,
                    lerp(a.alpha, b.alpha, part), Stroke(1.2.dp.toPx()))
            }
            // Two satellites circle the globe and fade as it opens.
            for (k in 0..1) {
                val angle = 2 * PI * (time * (3 - k) + k * 0.4)
                val spot = center + Offset(cos(angle).toFloat() * radius, sin(angle).toFloat() * radius * (0.35f + 0.3f * k))
                drawCircle(Gold, 9.dp.toPx(), spot, 0.2f * globe)
                drawCircle(Ivory, 3.dp.toPx(), spot, globe)
            }
        }
    }
}
