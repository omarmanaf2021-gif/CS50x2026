package com.omar.sharara

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val PAGES = listOf(
    "أهلًا بك في شرارة" to "كل ما يحدث في عالم التكنولوجيا، من عشرة مواقع عربية وعالمية، في مكان واحد.",
    "أهم 20 خبر" to "موديل ذكاء اصطناعي داخل هاتفك يرتّب الأخبار حسب أهميتها، ويفحص المصادر كل 3 ثوانٍ.",
    "أسبوعك محفوظ" to "فاتك يوم؟ ارجع إلى أهم أخبار كل يوم من آخر سبعة أيام.",
)

@Composable
fun Welcome(onDone: () -> Unit) {
    val pager = rememberPagerState { PAGES.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == PAGES.lastIndex
    Column(Modifier.fillMaxSize().background(Ground).safeDrawingPadding().padding(vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 12.dp), Arrangement.End) {
            if (!last) TextButton(onDone) { Text("تخطٍّ", color = Soft, fontFamily = Alexandria) }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            Sparks({ pager.currentPage + pager.currentPageOffsetFraction }, Modifier.fillMaxSize().padding(24.dp))
        }
        HorizontalPager(pager, Modifier.fillMaxWidth().height(250.dp)) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp, 16.dp, 28.dp, 0.dp)) {
                Text(PAGES[page].first, fontSize = 34.sp, lineHeight = 48.sp, fontWeight = FontWeight.ExtraBold)
                Text(PAGES[page].second, Modifier.padding(top = 18.dp), Soft, 17.sp, lineHeight = 29.sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(PAGES.size) { i ->
                    val width by animateDpAsState(if (i == pager.currentPage) 28.dp else 8.dp, label = "dot")
                    Box(Modifier.width(width).height(8.dp)
                        .background(if (i == pager.currentPage) Spark else Moss, CircleShape))
                }
            }
            Button(onClick = {
                if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            }, Modifier.height(56.dp)) {
                AnimatedContent(last, label = "button") {
                    Text(if (it) "ابدأ الآن" else "التالي", Modifier.padding(horizontal = 12.dp),
                        fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = Alexandria)
                }
            }
        }
    }
}

private const val LINES = 20

/** Ends of line [i], from -0.5 to 0.5: a spark, then twenty ranked bars, then seven columns of days. */
private fun line(page: Int, i: Int): Pair<Offset, Offset> = when (page) {
    0 -> {
        val angle = 2 * PI * i / LINES - PI / 2
        val direction = Offset(cos(angle).toFloat(), sin(angle).toFloat())
        direction * 0.15f to direction * if (i % 2 == 0) 0.48f else 0.32f
    }
    1 -> {
        val y = -0.46f + 0.0484f * i
        Offset(0.45f, y) to Offset(0.45f - 0.9f * (1 - i * 0.042f), y)
    }
    else -> {
        val x = 0.42f - 0.14f * (i % 7)
        val y = 0.4f - 0.3f * (i / 7)
        Offset(x, y) to Offset(x, y - 0.17f)
    }
}

/** The same twenty lines take a new shape as the pages are swiped. */
@Composable
private fun Sparks(page: () -> Float, modifier: Modifier) {
    val burst = remember { Animatable(0f) }
    LaunchedEffect(Unit) { burst.animateTo(1f, spring(0.45f, Spring.StiffnessVeryLow)) }
    val turn by rememberInfiniteTransition(label = "turn")
        .animateFloat(0f, 360f, infiniteRepeatable(tween(40_000, easing = LinearEasing)), label = "turn")
    Canvas(modifier) {
        val at = page().coerceIn(0f, 2f)
        val from = at.toInt().coerceAtMost(1)
        val part = at - from
        val side = minOf(size.width, size.height, 360.dp.toPx())
        val widths = listOf(9f, 7f, 16f)
        val round = (1 - at).coerceIn(0f, 1f) // only the spark turns; bars settle upright
        rotate(turn * round) {
            for (i in 0 until LINES) {
                val a = line(from, i)
                val b = line(from + 1, i)
                val start = lerp(a.first, b.first, part)
                val end = lerp(start, lerp(a.second, b.second, part), burst.value)
                drawLine(if (i < 3) Ember else Spark, center + start * side, center + end * side,
                    lerp(widths[from], widths[from + 1], part).dp.toPx(), StrokeCap.Round,
                    alpha = burst.value.coerceIn(0f, 1f))
            }
        }
    }
}
