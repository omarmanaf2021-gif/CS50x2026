package com.omar.sharara

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val TABS = listOf(
    "أهم 20" to R.drawable.ic_top, "اليوم" to R.drawable.ic_today, "الأسبوع" to R.drawable.ic_week)

@Composable
fun NewsApp(state: NewsState, startTab: Int = 0) {
    val pager = rememberPagerState(startTab) { TABS.size }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(Ground).statusBarsPadding()) {
        Header(state)
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            when (page) {
                0 -> TopScreen(state)
                1 -> TodayScreen(state)
                else -> WeekScreen(state)
            }
        }
        TabBar(pager.targetPage) { scope.launch { pager.animateScrollToPage(it) } }
    }
}

@Composable
private fun Header(state: NewsState) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text("شرارة", color = Spark, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Row(Modifier.weight(1f).padding(start = 16.dp), Arrangement.spacedBy(8.dp, Alignment.End),
            Alignment.CenterVertically) {
            val status = when {
                state.offline -> "لا يوجد اتصال"
                state.lastChecked == null -> "جارٍ جمع الأخبار"
                else -> "فُحص ${state.lastChecked}"
            }
            AnimatedContent(status, label = "status", transitionSpec = {
                (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut())
            }) { Text(it, color = Soft, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            // Flashes each time a source has been checked.
            val flash = remember { Animatable(1f) }
            LaunchedEffect(state.now) {
                flash.snapTo(2f)
                flash.animateTo(1f, tween(900))
            }
            Box(Modifier.size(9.dp).graphicsLayer { scaleX = flash.value; scaleY = flash.value }
                .background(if (state.offline) Soft else Ember, CircleShape))
        }
    }
}

@Composable
private fun TabBar(selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Surface).navigationBarsPadding().padding(10.dp),
        Arrangement.spacedBy(6.dp)) {
        TABS.forEachIndexed { i, (label, icon) ->
            val on = i == selected
            val fill by animateColorAsState(if (on) Spark else Surface, label = "fill")
            val ink by animateColorAsState(if (on) Ground else Soft, label = "ink")
            val turn by animateFloatAsState(if (on) 0f else -45f, spring(0.4f), label = "turn")
            Row(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(16.dp)).background(fill)
                .selectable(on, role = Role.Tab) { onSelect(i) },
                Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                Icon(painterResource(icon), null,
                    Modifier.size(20.dp).graphicsLayer { if (i == 0) rotationZ = turn }, ink)
                Text(label, color = ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun TopScreen(state: NewsState) = StoryList(state.top, state, "أهم 20 خبر", hero = true, ranked = true)

@Composable
private fun TodayScreen(state: NewsState) =
    StoryList(state.today, state, "كل الأخبار المهمة اليوم", note = "${state.today.size} خبر في آخر 24 ساعة، الأحدث أولًا")

@Composable
private fun WeekScreen(state: NewsState) {
    if (state.week.isEmpty()) return Empty(state)
    var day by rememberSaveable { mutableIntStateOf(6) }
    Column {
        DayPicker(state.week, day) { day = it }
        AnimatedContent(day, label = "day", transitionSpec = {
            (slideInVertically(tween(350)) { it / 8 } + fadeIn(tween(350))) togetherWith fadeOut(tween(150))
        }) { shown ->
            val (date, stories) = state.week[shown]
            StoryList(stories, state, if (shown == 6) "أهم أخبار اليوم" else "أهم أخبار ${date.dayName()}",
                ranked = true, empty = "لم تُجمع أخبار لهذا اليوم. يمتلئ السجل يومًا بعد يوم.")
        }
    }
}

fun LocalDate.dayName(): String = dayOfWeek.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("ar"))

@Composable
private fun DayPicker(week: List<Pair<LocalDate, List<Story>>>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().height(124.dp).padding(horizontal = 12.dp)) {
        week.forEachIndexed { i, (date, stories) ->
            val on = i == selected
            val height by animateFloatAsState(0.12f + 0.88f * stories.size / 10f, spring(0.55f, 120f), label = "bar")
            val color by animateColorAsState(if (on) Spark else Moss, label = "color")
            Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp))
                .selectable(on, role = Role.Tab) { onSelect(i) }.padding(vertical = 6.dp),
                Arrangement.Bottom, Alignment.CenterHorizontally) {
                Box(Modifier.weight(1f), Alignment.BottomCenter) {
                    Box(Modifier.width(20.dp).fillMaxHeight(height).background(color, RoundedCornerShape(10.dp)))
                }
                Text(date.dayName().removePrefix("ال"), Modifier.padding(top = 6.dp), if (on) Spark else Soft,
                    11.sp, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun Empty(state: NewsState, message: String? = null) {
    Box(Modifier.fillMaxSize().padding(40.dp), Alignment.Center) {
        Text(when {
            state.offline -> "تعذّر الوصول إلى الأخبار. تأكد من اتصالك بالإنترنت، وسنحاول تلقائيًا."
            state.lastChecked == null -> "نجمع لك الأخبار الآن…"
            else -> message ?: "لا توجد أخبار مهمة بعد."
        }, color = Soft, fontSize = 16.sp, lineHeight = 28.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun StoryList(
    stories: List<Story>, state: NewsState, title: String, note: String? = null,
    hero: Boolean = false, ranked: Boolean = false, empty: String? = null,
) {
    if (stories.isEmpty()) return Empty(state, empty)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp, 6.dp, 20.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item("title") {
            Column(Modifier.padding(bottom = 12.dp)) {
                Text(title, fontSize = 24.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold)
                if (note != null) Text(note, Modifier.padding(top = 10.dp), color = Soft, fontSize = 13.sp, lineHeight = 22.sp)
            }
        }
        itemsIndexed(stories, key = { _, story -> story.article.link }) { i, story ->
            // Rows glide to their new rank when the order changes.
            Box(Modifier.animateItem(placementSpec = spring(0.7f, 200f)).entrance(i)) {
                if (hero && i == 0) HeroCard(story, state.now)
                else StoryRow(story, state.now, if (ranked) i + 1 else null)
            }
        }
        if (state.failed.isNotEmpty() && !state.offline) item("failed") {
            Text("لا تستجيب الآن: ${state.failed.joinToString("، ")}", Modifier.padding(top = 16.dp),
                Soft, 12.sp, lineHeight = 20.sp)
        }
    }
}

/** The first rows rise into place one after another, once. */
@Composable
private fun Modifier.entrance(index: Int): Modifier {
    var seen by rememberSaveable { mutableStateOf(index > 9) }
    val shown = remember { Animatable(if (seen) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!seen) {
            seen = true
            delay(index * 55L)
            shown.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
        }
    }
    return graphicsLayer {
        alpha = shown.value
        translationY = (1 - shown.value) * 48.dp.toPx()
    }
}

@Composable
private fun Modifier.opens(story: Story): Modifier {
    val context = LocalContext.current
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(0.5f, 500f), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(RoundedCornerShape(20.dp))
        .clickable(touch, null, role = Role.Button) { context.open(story.article.link) }
}

private fun Context.open(link: String) = try {
    CustomTabsIntent.Builder().build().launchUrl(this, Uri.parse(link))
} catch (e: ActivityNotFoundException) {
    Toast.makeText(this, "لا يوجد متصفح لفتح الخبر", Toast.LENGTH_SHORT).show()
}

@Composable
private fun HeroCard(story: Story, now: Long) {
    val turn by rememberInfiniteTransition(label = "hero")
        .animateFloat(0f, 360f, infiniteRepeatable(tween(60_000, easing = LinearEasing)), label = "hero")
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).opens(story).background(Spark).drawBehind {
        val middle = Offset(size.width * 0.1f, size.height * 0.08f)
        rotate(turn, middle) {
            for (i in 0 until 16) {
                val angle = 2 * PI * i / 16
                val ray = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                drawLine(Ember, middle + ray * 26.dp.toPx(),
                    middle + ray * (if (i % 2 == 0) 92 else 62).dp.toPx(), 9.dp.toPx(), StrokeCap.Round)
            }
        }
    }.padding(22.dp)) {
        Text("1", color = Ground, fontSize = 72.sp, lineHeight = 80.sp, fontWeight = FontWeight.ExtraBold)
        Text(story.article.title, Modifier.fillMaxWidth().padding(top = 20.dp), Ground, 23.sp,
            lineHeight = 35.sp, fontWeight = FontWeight.ExtraBold, style = headlineStyle(story.article.title))
        Text(story.details(now), Modifier.padding(top = 12.dp), Ground, 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun StoryRow(story: Story, now: Long, rank: Int?) {
    Row(Modifier.fillMaxWidth().opens(story).padding(vertical = 14.dp)) {
        if (rank != null) Text("$rank", Modifier.width(52.dp), if (rank <= 3) Ember else Spark,
            28.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold)
        Column(Modifier.weight(1f)) {
            Text(story.article.title, Modifier.fillMaxWidth(), fontSize = 16.sp, lineHeight = 26.sp,
                fontWeight = FontWeight.SemiBold, style = headlineStyle(story.article.title))
            Text(story.details(now), Modifier.padding(top = 6.dp), Soft, 12.sp)
        }
    }
}

/** The leading mark keeps the line right to left even when the source name is English. */
private fun Story.details(now: Long) = buildString {
    append('\u200f').append(article.source).append(" · ").append(ago(now - article.time))
    if (coverage > 1) append(" · عدد المصادر: ").append(coverage)
}

fun ago(elapsed: Long): String {
    val minutes = elapsed / 60_000
    return when {
        minutes < 1 -> "الآن"
        minutes < 60 -> "قبل $minutes د"
        minutes < 24 * 60 -> "قبل ${minutes / 60} س"
        else -> "قبل ${minutes / (24 * 60)} ي"
    }
}
