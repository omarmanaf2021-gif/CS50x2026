package com.fasih.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.absoluteValue

private val Night = Color(0xFF071312)
val Voice.deep get() = lerp(Color(tint.first), Night, .55f)

/** خلفية بلون الصوت، وأيقونات النظام فاتحة فوقها. */
@Composable private fun Stage(v: Voice, body: @Composable ColumnScope.() -> Unit) {
    val top by animateColorAsState(v.deep, tween(700), label = "top"); val view = LocalView.current; val dark = dark()
    DisposableEffect(Unit) { val w = (view.context as? android.app.Activity)?.window; val c = w?.let { androidx.core.view.WindowInsetsControllerCompat(it, view) }; c?.isAppearanceLightStatusBars = false; c?.isAppearanceLightNavigationBars = false
        onDispose { c?.isAppearanceLightStatusBars = !dark; c?.isAppearanceLightNavigationBars = !dark } }
    CompositionLocalProvider(LocalContentColor provides Color.White) { Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, Night))).systemBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally, content = body) }
}
@Composable private fun Bar(title: String, back: () -> Unit, text: () -> Unit) = Row(Modifier.fillMaxWidth().padding(8.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
    IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "رجوع") }; Text(title, Modifier.weight(1f).padding(horizontal = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium); IconButton(text) { Icon(Icons.AutoMirrored.Rounded.Notes, "عرض النص") } }

@Composable private fun Cta(text: String, v: Voice, modifier: Modifier = Modifier, click: () -> Unit) { val c by animateColorAsState(Color(v.tint.second), tween(500), label = "cta")
    Press(click, modifier.fillMaxWidth(), RoundedCornerShape(20.dp), c, Night) { Box(Modifier.padding(20.dp, 17.dp), Alignment.Center) { AnimatedContent(text, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "cta") { Text(it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) } } } }

@Composable fun PickScreen(vm: MainModel, d: DocMeta, rs: ReaderState) {
    val pager = rememberPagerState(VOICES.indexOf(rs.voice)) { VOICES.size }; val v = VOICES[pager.currentPage]; val scope = rememberCoroutineScope()
    val had by produceState(emptyMap<String, Float>(), d.id, rs.items.size) { value = withContext(Dispatchers.IO) { VOICES.associate { it.id to if (rs.items.isEmpty()) 0f else Maker.store(d.id, it).count(rs.items.size).toFloat() / rs.items.size } } }
    LaunchedEffect(pager.currentPage) { if (Reader.state.value.preview.let { it != null && it != v }) Reader.pause() }
    val leave = { if (rs.preview != null) Reader.pause(); vm.leavePick() }; BackHandler { leave() }
    Stage(v) {
        Bar(d.title, leave) { vm.tab = 0 }
        Text("من يقرأ لك؟", Modifier.padding(top = 12.dp).rise(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 56.dp)) { i -> val x = VOICES[i]; val on = i == pager.currentPage
            Column(Modifier.fillMaxSize().graphicsLayer { val o = ((pager.currentPage - i) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f); alpha = 1 - .65f * o; scaleX = 1 - .28f * o; scaleY = scaleX }, Arrangement.Center, Alignment.CenterHorizontally) {
                Box(Modifier.weight(1f, false).widthIn(max = 300.dp), Alignment.Center) { Orb(x, live = on)
                    val playing = rs.preview == x; Press({ if (!on) scope.launch { pager.animateScrollToPage(i) } else if (playing) Reader.pause() else Reader.preview(x) }, Modifier.size(76.dp), CircleShape, Night.copy(alpha = .35f), Color.White) {
                        Box(contentAlignment = Alignment.Center) { AnimatedContent(playing, transitionSpec = { scaleIn() + fadeIn() togetherWith scaleOut() + fadeOut() }, label = "play") { Icon(if (it) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (it) "إيقاف العينة" else "اسمع ${x.name}", Modifier.size(38.dp)) } } } }
                Text(x.name, fontFamily = Amiri, fontSize = 44.sp, lineHeight = 70.sp); Text(x.desc, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = .82f), textAlign = TextAlign.Center)
            } }
        Row(Modifier.padding(vertical = 18.dp), Arrangement.spacedBy(7.dp)) { VOICES.forEachIndexed { i, x -> val w by animateDpAsState(if (i == pager.currentPage) 26.dp else 8.dp, spring(Spring.DampingRatioMediumBouncy), label = "dot"); Box(Modifier.size(w, 8.dp).clip(CircleShape).background(if (i == pager.currentPage) Color(x.tint.second) else Color.White.copy(alpha = .28f))) } }
        val h = had[v.id] ?: 0f
        Cta(if (h >= 1f) "استمع بصوت ${v.name}" else if (h > 0f) "أكمل بصوت ${v.name} (${(h * 100).toInt()}٪ جاهز)" else "جهّز الملف بصوت ${v.name}", v, Modifier.padding(horizontal = 24.dp).rise(3)) { if (rs.preview != null) Reader.pause(); vm.prepare(v) }
        Text("يُحفظ الصوت على هاتفك وتسمعه متى شئت دون إنترنت", Modifier.padding(24.dp, 12.dp, 24.dp, 20.dp), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = .72f), textAlign = TextAlign.Center)
    }
}

private fun eta(s: Long) = when { s < 0 -> "أقدّر الوقت المتبقي…"; s < 50 -> "بقي أقل من دقيقة"; s < 5400 -> "بقي نحو ${(s + 30) / 60} دقيقة"; else -> "بقي نحو ${"%.1f".format(java.util.Locale.US, s / 3600f)} ساعة" }

@Composable fun MakeScreen(vm: MainModel, m: Maker.State) {
    BackHandler { vm.back() }; val v = m.voice; val hap = LocalHapticFeedback.current; var opened by remember { mutableStateOf(false) }
    LaunchedEffect(m.done) { if (m.done && !opened) { opened = true; hap.performHapticFeedback(HapticFeedbackType.LongPress); delay(2200); vm.stage = Step.READ } }
    Stage(v) {
        Bar(m.title, vm::back) { vm.tab = 0 }
        Ring(m.progress, m.running, m.done, v, Modifier.weight(1f, false).padding(24.dp).widthIn(max = 360.dp).semantics(true) { liveRegion = LiveRegionMode.Polite }) {
            AnimatedContent(m.done, transitionSpec = { scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), .4f) + fadeIn() togetherWith fadeOut() }, label = "done") { ok ->
                if (ok) Icon(Icons.Rounded.CheckCircle, "اكتمل", Modifier.size(104.dp), tint = Color(v.tint.second)) else { val n by animateIntAsState((m.progress * 100).toInt(), tween(900), label = "n")
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("$n٪", fontSize = 64.sp, lineHeight = 72.sp, fontWeight = FontWeight.Bold, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")) } } } }
        Text(if (m.done) "اكتمل، وهو محفوظ على هاتفك" else if (m.running) "أجهّز الملف بصوت ${v.name}" else "التجهيز متوقف", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(if (m.done) "أفتحه لك…" else if (m.running) eta(m.eta) else "ما جُهّز محفوظ، وتكمل من حيث توقفت", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = .78f))
        Box(Modifier.weight(1f).fillMaxWidth().padding(28.dp, 12.dp), Alignment.Center) { AnimatedContent(m.line, transitionSpec = { slideInVertically { it / 2 } + fadeIn(tween(400)) togetherWith slideOutVertically { -it / 2 } + fadeOut(tween(250)) }, label = "line") { l ->
            if (l.isNotBlank() && !m.done) Marked(l, TextStyle(fontFamily = Amiri, fontSize = 23.sp, lineHeight = 44.sp, textAlign = TextAlign.Center, textDirection = TextDirection.Rtl), Color.White, Saffron, lines = 2) } }
        m.error?.let { Text(it, Modifier.padding(24.dp, 0.dp, 24.dp, 12.dp), color = Color(0xFFFFC9BD), textAlign = TextAlign.Center) }
        AnimatedVisibility(m.ready > 0 && !m.done) { Cta("استمع إلى ما جُهّز الآن", v, Modifier.padding(horizontal = 24.dp)) { vm.stage = Step.READ; Reader.play() } }
        if (!m.done) Row(Modifier.padding(16.dp, 8.dp, 16.dp, 14.dp), Arrangement.spacedBy(8.dp)) { val c = ButtonDefaults.textButtonColors(contentColor = Color.White)
            TextButton({ if (m.running) Maker.stop() else Maker.start() }, colors = c) { Icon(if (m.running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text(if (m.running) "إيقاف مؤقت" else "أكمل التجهيز") }
            TextButton({ vm.stage = Step.PICK }, colors = c) { Icon(Icons.Rounded.RecordVoiceOver, null); Spacer(Modifier.width(6.dp)); Text("صوت آخر") } } else Spacer(Modifier.height(70.dp))
    }
}

@Composable fun Player(vm: MainModel, rs: ReaderState, m: Maker.State) { val dark = dark(); val tint by animateColorAsState(Color(if (dark) rs.voice.tint.second else rs.voice.tint.first), tween(600), label = "tint"); val on = if (dark) Night else Color.White
    Surface(shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = MaterialTheme.colorScheme.surfaceContainer) { Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp, 14.dp, 20.dp, 10.dp)) {
        rs.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        AnimatedVisibility(!m.done) { Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { vm.stage = if (m.running || m.ready > 0) Step.MAKE else Step.PICK }.padding(4.dp, 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            CircularProgressIndicator({ m.progress }, Modifier.size(20.dp), tint, 3.dp); Text(if (rs.loading) "أنتظر تجهيز الجملة التالية…" else if (m.running) "جُهّز ${(m.progress * 100).toInt()}٪، والباقي يكتمل وأنت تسمع" else "جُهّز ${(m.progress * 100).toInt()}٪، والتجهيز متوقف", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "التفاصيل", tint = MaterialTheme.colorScheme.onSurfaceVariant) } }
        val n = rs.items.size; val st = remember(rs.doc?.id, rs.voice) { rs.doc?.let { Maker.store(it.id, rs.voice) } }; val flags = remember(st, m.ready, n) { st?.let { s -> BooleanArray(n) { s.has(it) } } }
        Wave(if (n > 1) rs.index / (n - 1f) else 0f, { f -> flags?.getOrNull((f * (n - 1)).toInt()) == true }, tint, rs.playing, label = "موضع القراءة") { Reader.seek((it * (n - 1)).toInt()) }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Press({ vm.stage = Step.PICK }, Modifier.widthIn(min = 72.dp), RoundedCornerShape(16.dp), Color.Transparent, MaterialTheme.colorScheme.onSurface) { Column(Modifier.padding(6.dp, 4.dp), horizontalAlignment = Alignment.CenterHorizontally) { Orb(rs.voice, Modifier.size(38.dp), rs.playing); Text(rs.voice.name, style = MaterialTheme.typography.labelLarge) } }
            IconButton({ Reader.seek(rs.index - 1) }, Modifier.size(52.dp)) { Icon(Icons.Rounded.SkipNext, "الجملة السابقة", Modifier.size(32.dp)) }
            Box(Modifier.size(78.dp), Alignment.Center) {
                Press(Reader::toggle, Modifier.size(68.dp), CircleShape, tint, on) { Box(contentAlignment = Alignment.Center) { AnimatedContent(rs.playing, transitionSpec = { scaleIn(initialScale = .5f) + fadeIn() togetherWith scaleOut(targetScale = .5f) + fadeOut() }, label = "pp") { Icon(if (it) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (it) "إيقاف مؤقت" else "تشغيل", Modifier.size(38.dp)) } } }
                if (rs.loading) CircularProgressIndicator(Modifier.fillMaxSize(), color = Saffron, strokeWidth = 3.dp) }
            IconButton({ Reader.seek(rs.index + 1) }, Modifier.size(52.dp)) { Icon(Icons.Rounded.SkipPrevious, "الجملة التالية", Modifier.size(32.dp)) }
            val sp = listOf(.8f, 1f, 1.2f, 1.5f, 1.8f)
            Press({ Reader.speed(sp[(sp.indexOfFirst { it >= rs.speed - .01f } + 1).mod(sp.size)]) }, Modifier.widthIn(min = 72.dp), RoundedCornerShape(16.dp), Color.Transparent, MaterialTheme.colorScheme.onSurface) { Column(Modifier.padding(6.dp, 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(38.dp), Alignment.Center) { AnimatedContent(rs.speed, transitionSpec = { slideInVertically { it } + fadeIn() togetherWith slideOutVertically { -it } + fadeOut() }, label = "sp") { Text("×${if (it == 1f) "1" else it}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) } }; Text("السرعة", style = MaterialTheme.typography.labelLarge) } }
        } } } }
