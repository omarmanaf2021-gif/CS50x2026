package app.nebras.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebras.NebrasVm
import app.nebras.Screen
import app.nebras.ai.ExamAsk
import app.nebras.ai.ExamStep
import app.nebras.data.Exam
import app.nebras.data.Kind
import app.nebras.data.Question

private val Topics = listOf("تاريخ الأندلس", "جسم الإنسان", "الفضاء", "قواعد النحو", "الرياضيات", "البرمجة", "English vocabulary", "الجغرافيا")
private val Letters = listOf("أ", "ب", "ج", "د", "هـ")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExamSetupScreen(vm: NebrasVm) {
    val w = World.entries[vm.nextWorld]
    var topic by rememberSaveable { mutableStateOf("") }
    var level by rememberSaveable { mutableIntStateOf(1) }
    var count by rememberSaveable { mutableIntStateOf(1) }
    var instant by rememberSaveable { mutableIntStateOf(0) }
    val levels = listOf("سهل", "متوسط", "صعب", "تحدٍّ")
    val counts = listOf(5, 10, 15, 20)

    SystemIcons(w.ground)
    Box(Modifier.fillMaxSize()) {
        WorldScene(w, 7)
        val step = vm.examStep
        if (step != null) Making(vm, step, w)
        else Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            TopBar("", { vm.back() }, w.ink)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), Arrangement.spacedBy(10.dp)) {
                Text("فيمَ تختبر نفسك؟", style = MaterialTheme.typography.headlineLarge.copy(fontFamily = w.font, fontSize = 34.sp, lineHeight = 52.sp), color = w.ink)
                Box(Modifier.fillMaxWidth().clip(w.shape).background(w.card).border(1.5.dp, w.ink.copy(alpha = .35f), w.shape).padding(horizontal = 18.dp, vertical = 16.dp)) {
                    if (topic.isEmpty()) Text("موضوع، أو درس، أو فقرة تلصقها هنا", color = w.ink.copy(alpha = .7f), style = MaterialTheme.typography.bodyLarge)
                    BasicTextField(topic, { topic = it.take(6000) }, Modifier.fillMaxWidth().heightIn(max = 160.dp), maxLines = 6,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = w.ink), cursorBrush = SolidColor(w.accent))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Topics.forEach { Chip(it, topic == it, w) { topic = it } }
                }
                Label("المستوى", w); Choices(levels, level, w) { level = it }
                Label("عدد الأسئلة", w); Choices(counts.map { "$it" }, count, w) { count = it }
                Label("التصحيح", w); Choices(listOf("بعد كل سؤال", "في النهاية"), instant, w) { instant = it }
                vm.examError?.let {
                    Text(it, Modifier.fillMaxWidth().clip(w.shape).background(w.card).padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = w.bad, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(12.dp))
            }
            Pill("أعدّ الامتحان", { vm.makeExam(ExamAsk(topic.trim(), levels[level], counts[count], instant == 0)) },
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), enabled = topic.isNotBlank(), fill = w.accent, ink = w.onAccent, shape = w.shape, font = w.font, ground = w.ground)
        }
    }
}

@Composable private fun Label(t: String, w: World) = Text(t, Modifier.padding(top = 10.dp), color = w.ink, style = MaterialTheme.typography.titleMedium)

@Composable
private fun Chip(t: String, on: Boolean, w: World, modifier: Modifier = Modifier, click: () -> Unit) {
    val bg by animateColorAsState(if (on) w.accent else w.card, label = "chip")
    Box(modifier.semantics { selected = on }.press(role = Role.RadioButton, onClick = click).clip(w.shape).background(bg).heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp), Alignment.Center) {
        Text(t, color = if (on) w.onAccent else w.ink, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Choices(items: List<String>, at: Int, w: World, pick: (Int) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    items.forEachIndexed { i, s -> Chip(s, i == at, w, Modifier.weight(1f)) { pick(i) } }
}

@Composable
private fun Making(vm: NebrasVm, step: ExamStep, w: World) = Column(Modifier.fillMaxSize().safeDrawingPadding().padding(28.dp), Arrangement.Center, Alignment.CenterHorizontally) {
    val (title, note, p) = when (step) {
        is ExamStep.Writing -> Triple("أكتب الأسئلة", if (step.done == 0) "أفكّر في زوايا جديدة للموضوع" else "كتبت ${step.done} من ${step.of}", step.done / step.of.toFloat() * .6f)
        is ExamStep.Checking -> Triple("أراجعها", "أحلّ كل سؤال من جديد دون النظر إلى إجابته، وأستبعد ما فيه شك", .6f + step.done / step.of.toFloat() * .4f)
    }
    val shown by animateFloatAsState(.06f + p * .94f, tween(900, easing = FastOutSlowInEasing), label = "p")
    val t by clock(24f)
    Rosette({ shown }, Modifier.size(210.dp), line = w.accent, turn = { t / 24f * 360f })
    Text(title, Modifier.padding(top = 26.dp), style = MaterialTheme.typography.headlineLarge.copy(fontFamily = w.font, fontSize = 32.sp, lineHeight = 48.sp), color = w.ink)
    Text(note, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = w.ink, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
    Spacer(Modifier.height(30.dp))
    Pill("إلغاء", vm::cancelExam, fill = w.card, ink = w.ink, shape = w.shape)
}

private fun World.Turn.spec(): ContentTransform = when (this) {
    World.Turn.Zoom -> (scaleIn(tween(420), .7f) + fadeIn(tween(300))) togetherWith (scaleOut(tween(420), 1.5f) + fadeOut(tween(220)))
    World.Turn.Rise -> (slideInVertically(tween(450)) { it / 3 } + fadeIn(tween(350))) togetherWith (slideOutVertically(tween(350)) { it / 4 } + fadeOut(tween(200)))
    World.Turn.Page -> (expandHorizontally(tween(480), Alignment.End) + fadeIn(tween(300))) togetherWith (shrinkHorizontally(tween(480), Alignment.Start) + fadeOut(tween(300)))
    World.Turn.Drop -> (slideInVertically(spring(.6f, 260f)) { -it / 2 } + fadeIn(tween(200))) togetherWith (slideOutVertically(tween(260)) { it / 2 } + fadeOut(tween(200)))
    World.Turn.Slide -> slideInHorizontally(tween(300)) { -it } togetherWith slideOutHorizontally(tween(300)) { it }
    World.Turn.Fade -> (fadeIn(tween(600)) + slideInHorizontally(tween(600)) { -it / 8 }) togetherWith fadeOut(tween(350))
}

@Composable
fun ExamPlayScreen(vm: NebrasVm) {
    val e = vm.exam ?: return
    val w = World.entries[e.world]
    var at by rememberSaveable(e.id) { mutableIntStateOf(e.questions.indices.firstOrNull { it !in e.picks } ?: e.questions.lastIndex) }
    SystemIcons(w.ground)
    Box(Modifier.fillMaxSize()) {
        WorldScene(w, e.seed)
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            TopBar(e.title, { vm.back() }, w.ink) {
                Text("${at + 1}/${e.questions.size}", Modifier.padding(horizontal = 14.dp), color = w.ink, fontFamily = w.font, fontSize = 20.sp)
            }
            Progress(e, at, w)
            AnimatedContent(at, Modifier.weight(1f), transitionSpec = { w.turn.spec() }, label = "q") { i ->
                QuestionPane(e, i, w, e.picks[i], last = i == e.questions.lastIndex, onPick = { vm.pick(i, it) }) {
                    if (i == e.questions.lastIndex) vm.finishExam() else at = i + 1
                }
            }
        }
    }
}

@Composable
private fun Progress(e: Exam, at: Int, w: World) = Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), Arrangement.spacedBy(4.dp)) {
    e.questions.indices.forEach { i ->
        val c by animateColorAsState(when {
            i < at && e.instant -> if (e.right(i)) w.good else w.bad
            i < at -> w.accent
            i == at -> w.ink
            else -> w.ink.copy(alpha = .2f)
        }, label = "bar")
        Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(c))
    }
}

@Composable
private fun QuestionPane(e: Exam, i: Int, w: World, saved: List<Int>?, last: Boolean, onPick: (List<Int>) -> Unit, next: () -> Unit) {
    val q = e.questions[i]
    var draft by remember { mutableStateOf(saved.orEmpty()) }
    val need = if (q.kind == Kind.Order) q.options.size else 1
    val shown = saved != null && e.instant
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp)) {
            if (q.kind == Kind.Order) Text("اضغط العناصر بترتيبها الصحيح", Modifier.padding(bottom = 6.dp), color = w.ink, style = MaterialTheme.typography.bodyMedium)
            // Long prompts step down so the options stay on screen.
            val size = if (q.prompt.length < 90) 26 else if (q.prompt.length < 180) 21 else 18
            Text(isolateFormulas(q.prompt), color = w.ink, style = MaterialTheme.typography.headlineSmall.copy(fontFamily = w.font, fontSize = size.sp, lineHeight = (size * 1.6f).sp))
            Spacer(Modifier.height(22.dp))
            val tap = { k: Int ->
                if (!shown) draft = when {
                    q.kind != Kind.Order -> listOf(k)
                    k in draft -> draft - k
                    else -> draft + k
                }
            }
            val grid = w.grid && q.kind != Kind.Order && q.options.all { it.length < 34 }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                q.options.indices.chunked(if (grid) 2 else 1).forEach { row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
                        row.forEach { k -> OptionCard(q, k, draft, shown, w, i * 10 + k, Modifier.weight(1f).fillMaxHeight(), grid) { tap(k) } }
                    }
                }
            }
            if (shown) Why(q, saved == q.answer, w)
        }
        Pill(if (e.instant && !shown) "تحقّق" else if (last) "اعرض النتيجة" else "السؤال التالي",
            { if (shown) next() else { onPick(draft); if (!e.instant) next() } },
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), enabled = draft.size == need, fill = w.accent, ink = w.onAccent, shape = w.shape, font = w.font, ground = w.ground)
    }
}

@Composable
private fun OptionCard(q: Question, k: Int, draft: List<Int>, shown: Boolean, w: World, order: Int, modifier: Modifier, tall: Boolean, tap: () -> Unit) {
    val pos = draft.indexOf(k)
    val on = pos >= 0
    val right = if (q.kind == Kind.Order) q.answer.indexOf(k) == pos else k in q.answer
    val edge = when {
        shown && right -> w.good
        shown && on -> w.bad
        on -> w.accent
        else -> w.ink.copy(alpha = .22f)
    }
    val edgeNow by animateColorAsState(edge, label = "edge")
    val inn = remember { Animatable(0f) }
    LaunchedEffect(Unit) { inn.animateTo(1f, tween(380, 90 * (order % 10), FastOutSlowInEasing)) }
    val pop by animateFloatAsState(if (shown && right) 1.02f else 1f, spring(.35f, 300f), label = "pop")
    Row(
        modifier.graphicsLayer { alpha = inn.value; translationY = (1 - inn.value) * 50; scaleX = pop; scaleY = pop }
            .semantics { selected = on }.press(!shown, role = if (q.kind == Kind.Order) Role.Button else Role.RadioButton, onClick = tap)
            .clip(w.shape).background(w.card).border(if (on || shown && right) 2.5.dp else 1.dp, edgeNow, w.shape)
            .heightIn(min = if (tall) 104.dp else 60.dp).padding(horizontal = 14.dp, vertical = 12.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp).clip(StarShape()).background(if (on || shown && right) edgeNow else w.ink.copy(alpha = .12f)), Alignment.Center) {
            val tint = if (shown && (on || right)) w.card else if (on) w.onAccent else w.ink
            when {
                shown && right && q.kind != Kind.Order -> Icon(Icons.Check, "الإجابة الصحيحة", Modifier.size(18.dp), tint)
                shown && on && q.kind != Kind.Order -> Icon(Icons.Cross, "إجابتك، غير صحيحة", Modifier.size(18.dp), tint)
                q.kind == Kind.Order -> Text(if (shown) "${q.answer.indexOf(k) + 1}" else if (on) "${pos + 1}" else "", color = tint, style = MaterialTheme.typography.labelLarge)
                else -> Text(Letters[k], color = tint, style = MaterialTheme.typography.labelLarge)
            }
        }
        Text(isolateFormulas(q.options[k]), Modifier.weight(1f), color = w.ink, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Why(q: Question, ok: Boolean, w: World) {
    val inn = remember { Animatable(0f) }
    LaunchedEffect(Unit) { inn.animateTo(1f, spring(.7f, 260f)) }
    Column(Modifier.padding(top = 18.dp).fillMaxWidth().graphicsLayer { alpha = inn.value.coerceIn(0f, 1f); translationY = (1 - inn.value) * 60 }
        .clip(w.shape).background(w.card).padding(18.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(4.dp)) {
        Text(if (ok) "إجابة صحيحة" else if (q.kind == Kind.Order) "الترتيب الصحيح مبيّن بالأرقام" else "الصحيح: ${q.answer.joinToString("، ") { isolateFormulas(q.options[it]) }}",
            color = if (ok) w.good else w.bad, style = MaterialTheme.typography.titleMedium)
        Text(isolateFormulas(q.why), color = w.ink, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun ExamResultScreen(vm: NebrasVm) {
    val e = vm.exam ?: return
    val w = World.entries[e.world]
    val share = e.score / e.questions.size.toFloat()
    val p = remember { Animatable(0f) }
    val burst = remember { Animatable(0f) }
    LaunchedEffect(e.id) {
        p.animateTo(share, tween((700 + 1100 * share).toInt(), easing = FastOutSlowInEasing))
        if (share >= .8f) burst.animateTo(1f, tween(2600, easing = LinearEasing))
    }
    SystemIcons(w.ground)
    Box(Modifier.fillMaxSize()) {
        WorldScene(w, e.seed)
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            TopBar(e.title, { vm.back() }, w.ink)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) {
                    Rosette({ p.value }, Modifier.size(220.dp), line = w.accent)
                    Text("${(p.value * e.questions.size + .001f).toInt()}", Modifier.clip(StarShape()).background(w.card).padding(horizontal = 30.dp, vertical = 14.dp),
                        color = w.ink, style = MaterialTheme.typography.displayLarge.copy(fontFamily = w.font, fontSize = 48.sp, lineHeight = 64.sp))
                }
                Text(when { share == 1f -> "علامة كاملة"; share >= .8f -> "نتيجة قوية"; share >= .5f -> "أساس جيد، وبقي القليل"; else -> "هذه بداية، راجع الشرح ثم أعد المحاولة" },
                    Modifier.padding(top = 10.dp), textAlign = TextAlign.Center, color = w.ink, style = MaterialTheme.typography.headlineLarge.copy(fontFamily = w.font))
                Text("${e.score} من ${e.questions.size} إجابات صحيحة", color = w.ink, style = MaterialTheme.typography.bodyLarge)
                Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), Arrangement.spacedBy(10.dp)) {
                    Pill("امتحان جديد", { vm.back(); vm.go(Screen.ExamSetup) }, Modifier.weight(1f), fill = w.accent, ink = w.onAccent, shape = w.shape)
                    Pill("أعد هذا", vm::repeatExam, Modifier.weight(1f), fill = w.card, ink = w.ink, shape = w.shape)
                }
                e.questions.forEachIndexed { i, q -> Review(e, i, q, w) { vm.discuss(e, i) } }
                Text(if (e.dropped > 0) "حُلّت الأسئلة مرتين باستقلال، واستُبعد منها ${e.dropped} لوجود شك." else "حُلّت الأسئلة مرتين باستقلال وتطابقت الإجابات.",
                    Modifier.fillMaxWidth().padding(vertical = 14.dp).clip(w.shape).background(w.card).padding(14.dp), textAlign = TextAlign.Center, color = w.ink, style = MaterialTheme.typography.labelMedium)
            }
        }
        StarBurst({ burst.value }, listOf(w.accent, w.good, w.ink, w.card))
    }
}

@Composable
private fun Review(e: Exam, i: Int, q: Question, w: World, discuss: () -> Unit) {
    val ok = e.right(i)
    fun names(l: List<Int>) = l.joinToString(if (q.kind == Kind.Order) " ثم " else "، ") { isolateFormulas(q.options[it]) }
    Column(Modifier.padding(vertical = 6.dp).fillMaxWidth().clip(w.shape).background(w.card).padding(18.dp), Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(if (ok) Icons.Check else Icons.Cross, if (ok) "صحيحة" else "خاطئة", Modifier.padding(top = 3.dp).size(20.dp), tint = if (ok) w.good else w.bad)
            Text(isolateFormulas(q.prompt), color = w.ink, style = MaterialTheme.typography.titleMedium)
        }
        if (!ok) Text("إجابتك: ${e.picks[i]?.let(::names) ?: "لم تجب"}", color = w.bad, style = MaterialTheme.typography.bodyMedium)
        Text("الصحيح: ${names(q.answer)}", color = w.good, style = MaterialTheme.typography.bodyMedium)
        Text(isolateFormulas(q.why), color = w.ink, style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.press(onClick = discuss).heightIn(min = 48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Icon(Icons.Talk, null, Modifier.size(18.dp), tint = w.ink)
            Text("ناقش هذا السؤال", color = w.ink, style = MaterialTheme.typography.labelLarge)
        }
    }
}
