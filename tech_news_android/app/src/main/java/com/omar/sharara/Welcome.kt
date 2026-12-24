package com.omar.sharara

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val PAGES = listOf(
    "أهلًا بك في شرارة" to "عالم التكنولوجيا بالعربية، من عشرات الصحف، ومع كل خبر مصدره.",
    "أهم ما حدث اليوم" to "ذكاء اصطناعي داخل هاتفك يجمع أخبار اليوم ويختار أهم 20 منها، ويتحدّث كل 3 ثوانٍ.",
    "أسبوعك محفوظ" to "فاتك يوم؟ ارجع إلى أهم أخبار كل يوم من آخر سبعة أيام.",
)

@Composable
fun Welcome(onDone: () -> Unit) {
    val pager = rememberPagerState { PAGES.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == PAGES.lastIndex
    val grown = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) { grown.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) }

    Column(Modifier.fillMaxSize().background(Sky).safeDrawingPadding().padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 12.dp), Arrangement.End) {
            if (!last) TextButton(onDone) { Text("تخطٍّ", color = Mist, fontFamily = Body) }
        }
        Rings(Modifier.weight(1f).fillMaxWidth().padding(20.dp),
            { pager.currentPage + pager.currentPageOffsetFraction }, { grown.value })
        HorizontalPager(pager, Modifier.fillMaxWidth().height(230.dp)) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp, 16.dp, 32.dp, 0.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(PAGES[page].first, fontSize = 34.sp, lineHeight = 50.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, style = TextStyle(brush = GoldLeaf, fontFamily = Display))
                Text(PAGES[page].second, Modifier.padding(top = 12.dp), Ivory.copy(alpha = 0.8f), 17.sp,
                    lineHeight = 30.sp, textAlign = TextAlign.Center)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(PAGES.size) { i ->
                val width by animateDpAsState(if (i == pager.currentPage) 26.dp else 6.dp, label = "dot")
                Box(Modifier.width(width).height(6.dp)
                    .background(if (i == pager.currentPage) Gold else Dusk, CircleShape))
            }
        }
        Box(Modifier.padding(24.dp, 24.dp, 24.dp, 8.dp).fillMaxWidth().height(58.dp).clip(CircleShape)
            .background(GoldLeaf).clickable(role = Role.Button) {
                if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            }, Alignment.Center) {
            AnimatedContent(last, label = "button") {
                Text(if (it) "ابدأ الآن" else "التالي", color = Night, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
