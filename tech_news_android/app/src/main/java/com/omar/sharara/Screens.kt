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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

private val TABS = listOf("أهم 20", "اليوم", "الأسبوع")
private val ARABIC = Locale.forLanguageTag("ar-u-nu-latn")
private val CLOCK = SimpleDateFormat("h:mm:ss", Locale.US)
private val HOURS = SimpleDateFormat("H:mm", Locale.US)
private val FULL_DATE = DateTimeFormatter.ofPattern("EEEE d MMMM", ARABIC)
private val DAY_NAME = DateTimeFormatter.ofPattern("EEEE", ARABIC)
private val Gilded = TextStyle(brush = GoldLeaf, fontFamily = Display, textDirection = TextDirection.Rtl)

@Composable
fun NewsApp(state: NewsState) {
    val pager = rememberPagerState { TABS.size }
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize().background(Sky)) {
        Column(Modifier.statusBarsPadding()) {
            Header(state)
            HorizontalPager(pager, Modifier.weight(1f)) { page ->
                when (page) {
                    0 -> TopScreen(state)
                    1 -> TodayScreen(state)
                    else -> WeekScreen(state)
                }
            }
        }
        // Stories fade out beneath the floating tab bar.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Night)))
            .navigationBarsPadding().padding(24.dp, 28.dp, 24.dp, 14.dp)) {
            TabBar(pager.targetPage, { pager.currentPage + pager.currentPageOffsetFraction }) {
                scope.launch { pager.animateScrollToPage(it) }
            }
        }
    }
}

@Composable
private fun Header(state: NewsState) {
    Row(Modifier.fillMaxWidth().padding(24.dp, 12.dp, 24.dp, 14.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column {
            Text("شرارة", fontSize = 30.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, style = Gilded)
            Text(FULL_DATE.format(state.now.toDate()), color = Mist, fontSize = 13.sp)
        }
        Row(Modifier.border(1.dp, Hairline, CircleShape).padding(14.dp, 8.dp),
            Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
            // A ring spreads from the dot on every update.
            val pulse = remember { Animatable(1f) }
            LaunchedEffect(state.now) {
                pulse.snapTo(0f)
                pulse.animateTo(1f, tween(1400))
            }
            Box(Modifier.size(7.dp).drawBehind {
                if (!state.offline) drawCircle(Gold, size.minDimension * (0.5f + 1.3f * pulse.value), alpha = 0.6f * (1 - pulse.value))
                drawCircle(if (state.offline) Mist else Gold)
            })
            Text(when {
                state.offline -> "لا يوجد اتصال"
                state.updated == null -> "جارٍ جمع الأخبار"
                else -> "تحدّث ${CLOCK.format(Date(state.updated))}"
            }, color = Mist, fontSize = 12.sp, maxLines = 1)
        }
    }
}

@Composable
private fun TabBar(selected: Int, position: () -> Float, onSelect: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(60.dp).clip(CircleShape).background(Panel)
        .border(1.dp, Hairline, CircleShape).padding(5.dp)) {
        val width = maxWidth / TABS.size
        // The gold pill follows the finger while swiping between pages.
        Box(Modifier.offset(x = width * position()).width(width).fillMaxHeight().background(GoldLeaf, CircleShape))
        Row {
            TABS.forEachIndexed { i, label ->
                val ink by animateColorAsState(if (i == selected) Night else Mist, tween(250), label = "ink")
                Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                    .selectable(i == selected, role = Role.Tab) { onSelect(i) }, Alignment.Center) {
                    Text(label, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun TopScreen(state: NewsState) = StoryList(state.top, state, "أهم 20 خبر اليوم") { i, story ->
    if (i == 0) HeroCard(story, state.now) else RankedCard(story, state.now, i + 1)
}

@Composable
private fun TodayScreen(state: NewsState) =
    StoryList(state.today, state, "كل أخبار اليوم المهمة", "${state.today.size} خبر في آخر 24 ساعة، الأحدث أولًا") { _, story ->
        TimelineRow(story, state.now)
    }

@Composable
private fun WeekScreen(state: NewsState) {
    if (state.week.isEmpty()) return Empty(state)
    var day by rememberSaveable { mutableIntStateOf(6) }
    Column {
        DayPicker(state.week.map { it.first }, day) { day = it }
        AnimatedContent(day, label = "day", transitionSpec = {
            (slideInVertically(tween(400)) { it / 10 } + fadeIn(tween(400))) togetherWith fadeOut(tween(150))
        }) { shown ->
            val (date, stories) = state.week[shown]
            StoryList(stories, state, "أهم أخبار ${DAY_NAME.format(date)}",
                empty = "لم تُجمع أخبار لهذا اليوم. يمتلئ السجل يومًا بعد يوم.") { i, story ->
                RankedCard(story, state.now, i + 1)
            }
        }
    }
}

@Composable
private fun DayPicker(days: List<LocalDate>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(20.dp, 0.dp, 20.dp, 14.dp), Arrangement.spacedBy(5.dp)) {
        days.forEachIndexed { i, date ->
            val on = i == selected
            val gold by animateFloatAsState(if (on) 1f else 0f, tween(300), label = "gold")
            val ink by animateColorAsState(if (on) Night else Ivory, label = "ink")
            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Panel)
                .drawBehind { drawRect(GoldLeaf, alpha = gold) }
                .border(1.dp, Hairline, RoundedCornerShape(16.dp))
                .selectable(on, role = Role.Tab) { onSelect(i) }.padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(DAY_NAME.format(date).removePrefix("ال"), color = if (on) Night else Mist, fontSize = 11.sp,
                    maxLines = 1, softWrap = false)
                Text("${date.dayOfMonth}", color = ink, fontSize = 19.sp, fontFamily = Display, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Empty(state: NewsState, message: String? = null) {
    Column(Modifier.fillMaxSize().padding(40.dp, 20.dp, 40.dp, 120.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Rings(Modifier.size(150.dp))
        Text(when {
            state.offline -> "تعذّر الوصول إلى الأخبار. تأكد من اتصالك بالإنترنت، وسنحاول تلقائيًا."
            state.updated == null -> "نجمع لك أخبار اليوم…"
            else -> message ?: "لا توجد أخبار مهمة بعد."
        }, Modifier.padding(top = 28.dp), Mist, 16.sp, lineHeight = 28.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun StoryList(
    stories: List<Story>, state: NewsState, title: String, note: String? = null, empty: String? = null,
    row: @Composable (Int, Story) -> Unit,
) {
    if (stories.isEmpty()) return Empty(state, empty)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 130.dp)) {
        item("title") {
            Column(Modifier.padding(4.dp, 0.dp, 4.dp, 16.dp)) {
                Text(title, fontFamily = Display, fontSize = 25.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
                if (note != null) Text(note, color = Mist, fontSize = 13.sp)
            }
        }
        itemsIndexed(stories, key = { _, story -> story.article.link }) { i, story ->
            // Stories glide to their new place when the order changes.
            Box(Modifier.animateItem(placementSpec = spring(0.8f, 180f)).entrance(i)) { row(i, story) }
        }
    }
}

/** The first stories rise into place one after another, once. */
@Composable
private fun Modifier.entrance(index: Int): Modifier {
    var seen by rememberSaveable { mutableStateOf(index > 7) }
    val shown = remember { Animatable(if (seen) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!seen) {
            seen = true
            delay(index * 70L)
            shown.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
        }
    }
    return graphicsLayer {
        alpha = shown.value
        translationY = (1 - shown.value) * 36.dp.toPx()
    }
}

@Composable
private fun Modifier.opens(story: Story, corner: Int): Modifier {
    val context = LocalContext.current
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(0.6f, 500f), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(RoundedCornerShape(corner.dp))
        .clickable(touch, null, role = Role.Button) { context.open(story.article.link) }
}

private fun Context.open(link: String) = try {
    CustomTabsIntent.Builder().build().launchUrl(this, Uri.parse(link))
} catch (e: ActivityNotFoundException) {
    Toast.makeText(this, "لا يوجد متصفح لفتح الخبر", Toast.LENGTH_SHORT).show()
}

@Composable
private fun HeroCard(story: Story, now: Long) {
    // A band of light crosses the card, then rests.
    val light by rememberInfiniteTransition(label = "light")
        .animateFloat(-0.5f, 4f, infiniteRepeatable(tween(9_000, easing = LinearEasing)), label = "light")
    Box(Modifier.padding(bottom = 12.dp).fillMaxWidth().opens(story, 28)
        .background(Brush.linearGradient(listOf(Dusk, Panel)))
        .border(1.dp, GoldLeaf, RoundedCornerShape(28.dp))
        .drawWithContent {
            drawContent()
            val x = size.width * light
            val band = size.width * 0.3f
            drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.09f), Color.Transparent),
                Offset(x - band, 0f), Offset(x + band, band)))
        }) {
        Rings(Modifier.align(Alignment.TopEnd).offset(x = 34.dp, y = (-34).dp).size(190.dp).graphicsLayer { alpha = 0.7f })
        Column(Modifier.padding(24.dp, 14.dp, 24.dp, 24.dp)) {
            Text("1", fontSize = 76.sp, lineHeight = 96.sp, fontWeight = FontWeight.Bold, style = Gilded)
            Text(story.article.title, Modifier.fillMaxWidth().padding(top = 26.dp), fontFamily = Display, fontSize = 25.sp,
                lineHeight = 40.sp, fontWeight = FontWeight.Bold)
            Details(story, now)
        }
    }
}

@Composable
private fun RankedCard(story: Story, now: Long, rank: Int) {
    Row(Modifier.padding(bottom = 10.dp).fillMaxWidth().opens(story, 22).background(Panel.copy(alpha = 0.8f))
        .border(1.dp, Hairline, RoundedCornerShape(22.dp)).padding(18.dp, 16.dp)) {
        Text("$rank", Modifier.width(46.dp), fontSize = 29.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, style = Gilded)
        Column(Modifier.weight(1f)) {
            Text(story.article.title, fontSize = 16.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold)
            Details(story, now)
        }
    }
}

@Composable
private fun TimelineRow(story: Story, now: Long) {
    Row(Modifier.fillMaxWidth().opens(story, 14).drawBehind {
        val x = size.width - 62.dp.toPx()
        drawLine(Hairline, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
        val dot = Offset(x, 25.dp.toPx())
        // Widely covered stories shine.
        if (story.coverage > 2) drawCircle(Gold, 9.dp.toPx(), dot, 0.22f)
        drawCircle(if (story.coverage > 2) Gold else Dusk, 4.dp.toPx(), dot)
    }.padding(4.dp, 12.dp)) {
        Text(HOURS.format(Date(story.article.time)), Modifier.width(76.dp), Gold, 13.sp, lineHeight = 27.sp)
        Column(Modifier.weight(1f)) {
            Text(story.article.title, fontSize = 16.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold)
            Details(story, now)
        }
    }
}

@Composable
private fun Details(story: Story, now: Long) {
    val coverage = when (val n = story.coverage) {
        1 -> ""
        2 -> " · نشره مصدران"
        in 3..10 -> " · نشرته $n مصادر"
        else -> " · نشره $n مصدرًا"
    }
    Text("المصدر: ${story.article.source} · ${ago(now - story.article.time)}$coverage",
        Modifier.padding(top = 8.dp), Mist, 12.sp, lineHeight = 20.sp)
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
