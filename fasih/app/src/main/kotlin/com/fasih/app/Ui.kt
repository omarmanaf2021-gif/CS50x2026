package com.fasih.app

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.core.content.FileProvider
import com.fasih.core.*
import kotlin.math.roundToInt

val Amiri = FontFamily(Font(R.font.amiri))
private val Taj = FontFamily(Font(R.font.tajawal), Font(R.font.tajawal_medium, FontWeight.Medium), Font(R.font.tajawal_bold, FontWeight.Bold))
private val Ink = Color(0xFF0B3B39); val Saffron = Color(0xFFF2B134)
private val Light = lightColorScheme(primary = Ink, onPrimary = Color.White, secondary = Color(0xFF7D5200), background = Color(0xFFF1F6F4), onBackground = Color(0xFF10201F), surface = Color(0xFFF1F6F4), onSurface = Color(0xFF10201F),
    surfaceVariant = Color(0xFFDDE8E4), onSurfaceVariant = Color(0xFF4A5B58), primaryContainer = Color(0xFFCDE4DE), onPrimaryContainer = Ink, secondaryContainer = Color(0xFFFFE2A3), onSecondaryContainer = Color(0xFF332100),
    surfaceContainerLow = Color(0xFFF8FBFA), surfaceContainer = Color(0xFFFFFFFF), surfaceContainerHigh = Color(0xFFFFFFFF), surfaceContainerHighest = Color(0xFFE2ECE8), outlineVariant = Color(0xFFCBD9D5))
private val Dark = darkColorScheme(primary = Color(0xFF93D5CB), onPrimary = Color(0xFF00302E), secondary = Saffron, background = Color(0xFF071312), onBackground = Color(0xFFE4EEEB), surface = Color(0xFF071312), onSurface = Color(0xFFE4EEEB),
    surfaceVariant = Color(0xFF1E2F2D), onSurfaceVariant = Color(0xFFA9BBB7), primaryContainer = Color(0xFF16423F), onPrimaryContainer = Color(0xFFCDE4DE), secondaryContainer = Color(0xFF55400F), onSecondaryContainer = Color(0xFFFFE2A3),
    surfaceContainerLow = Color(0xFF0C1B1A), surfaceContainer = Color(0xFF102321), surfaceContainerHigh = Color(0xFF152B29), surfaceContainerHighest = Color(0xFF1D3734), outlineVariant = Color(0xFF2A4441))

@Composable fun FasihTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val b = Typography(); fun TextStyle.t() = copy(fontFamily = Taj, letterSpacing = 0.sp)
    val ty = Typography(b.displayLarge.t(), b.displayMedium.t(), b.displaySmall.t(), b.headlineLarge.t(), b.headlineMedium.t(), b.headlineSmall.t(), b.titleLarge.t(), b.titleMedium.t(), b.titleSmall.t(), b.bodyLarge.t(), b.bodyMedium.t(), b.bodySmall.t(), b.labelLarge.t(), b.labelMedium.t(), b.labelSmall.t())
    MaterialTheme(if (dark) Dark else Light, typography = ty) { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content) } }
}

private val MIMES = arrayOf("application/pdf", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/msword", "text/plain")
private fun Int.ar() = String.format(java.util.Locale.US, "%,d", this)

@Composable fun Root(vm: MainModel) {
    val ctx = LocalContext.current; val snack = remember { SnackbarHostState() }
    vm.message?.let { AlertDialog({ vm.message = null }, { TextButton({ vm.message = null }) { Text("حسنا") } }, text = { Text(it, style = MaterialTheme.typography.bodyLarge) }) }
    vm.crash?.let { c -> AlertDialog({ vm.crash = null }, { TextButton({ vm.crash = null }) { Text("متابعة") } }, dismissButton = { TextButton({ ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("فصيح", c)); vm.crash = null }) { Text("نسخ التفاصيل") } },
        title = { Text("توقف التطبيق في المرة السابقة") }, text = { Text("هذه تفاصيل الخطأ. انسخها وأرسلها للمطوّر إن تكرر:\n\n${c.take(600)}") }) }
    vm.saved?.let { s -> LaunchedEffect(s) { val r = snack.showSnackbar(if (s.inDownloads) "حُفظ في التنزيلات ← فصيح" else "الملف جاهز للمشاركة", "مشاركة", withDismissAction = true, duration = SnackbarDuration.Long); vm.saved = null
        if (r == SnackbarResult.ActionPerformed) { val u = FileProvider.getUriForFile(ctx, "com.fasih.app.files", s.file)
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(s.mime).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) } } }
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(vm.doc != null, transitionSpec = { val k = if (targetState) 1 else -1; slideInHorizontally(tween(420, easing = FastOutSlowInEasing)) { -k * it / 4 } + fadeIn(tween(320)) togetherWith slideOutHorizontally(tween(420, easing = FastOutSlowInEasing)) { k * it / 4 } + fadeOut(tween(220)) }, label = "nav") { if (it) DocScreen(vm) else Home(vm) }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 88.dp))
        var shown by remember { mutableStateOf<Busy?>(null) }; vm.busy?.let { shown = it }
        AnimatedVisibility(vm.busy != null, enter = fadeIn(tween(180, 120)), exit = fadeOut()) { shown?.let { BusyOverlay(it, vm::cancel) } }
    }
}

@Composable private fun BusyOverlay(b: Busy, cancel: () -> Unit) {
    val v = LocalView.current; DisposableEffect(Unit) { v.keepScreenOn = true; onDispose { v.keepScreenOn = false } }; BackHandler {}
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f)).pointerInput(Unit) { detectTapGestures {} }, Alignment.Center) {
        Card(Modifier.padding(32.dp).widthIn(max = 380.dp).fillMaxWidth(), shape = RoundedCornerShape(24.dp)) { Column(Modifier.padding(24.dp), Arrangement.spacedBy(16.dp)) {
            Text(b.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (b.progress == null) LinearProgressIndicator(Modifier.fillMaxWidth()) else LinearProgressIndicator({ b.progress }, Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Text(b.progress?.let { "${(it * 100).roundToInt()}٪" } ?: "", color = MaterialTheme.colorScheme.onSurfaceVariant); TextButton(cancel) { Text("إلغاء") } }
        } }
    }
}

@Composable private fun Home(vm: MainModel) {
    var target by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }; var raw by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }; var paste by remember { mutableStateOf(false) }; var del by remember { mutableStateOf<DocMeta?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { u -> vm.import(u, target, raw) } }
    val pick2 = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { it?.let { u -> vm.import(u, target, raw) } }
    // بعض الهواتف بلا منتقي المستندات القياسي أو عُطّل فيها
    val choose = { tab: Int, asIs: Boolean -> target = tab; raw = asIs; try { pick.launch(MIMES) } catch (e: android.content.ActivityNotFoundException) { try { pick2.launch("*/*") } catch (e: android.content.ActivityNotFoundException) { vm.message = "لا يوجد في هاتفك تطبيق لاختيار الملفات. افتح الملف من مدير الملفات واختر «فصيح»." } } }
    val m by Maker.state.collectAsState(); val rs by Reader.state.collectAsState(); val cs = MaterialTheme.colorScheme
    LazyColumn(Modifier.fillMaxSize(), contentPadding = WindowInsets.systemBars.asPaddingValues()) {
        item { Column(Modifier.padding(horizontal = 20.dp)) {
            Marked("فَصِيحٌ", TextStyle(fontFamily = Amiri, fontSize = 60.sp, lineHeight = 122.sp), cs.primary, Saffron, Modifier.padding(top = 14.dp), wait = 250, ms = 1300)
            Text("اختر ملفا وصوتا، واستمع إليه متى شئت دون إنترنت", Modifier.rise(1), style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(24.dp)); Hero(Modifier.rise(2)) { choose(1, false) }; Spacer(Modifier.height(12.dp))
            AsIs(Modifier.rise(3)) { choose(1, true) }; Spacer(Modifier.height(12.dp))
            Row(Modifier.height(IntrinsicSize.Min).rise(4), Arrangement.spacedBy(12.dp)) { Tile("تشكيل ملف", "Word أو PDF أو نص", { Text("ضَ", fontFamily = Amiri, fontSize = 30.sp, lineHeight = 44.sp, color = cs.secondary) }, Modifier.weight(1f)) { choose(0, false) }
                Tile("كتابة نص", "اكتبه أو الصقه", { Icon(Icons.Rounded.EditNote, null, Modifier.size(32.dp), tint = cs.secondary) }, Modifier.weight(1f)) { paste = true } }
        } }
        if (vm.docs.isNotEmpty()) item { Text("مكتبتي", Modifier.padding(20.dp, 28.dp, 20.dp, 8.dp).rise(5), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        itemsIndexed(vm.docs, { _, d -> d.id }) { i, d -> Book(d, m.takeIf { it.doc == d.id && (it.ready > 0 || it.running) }, rs.playing && rs.doc?.id == d.id, Modifier.animateItem().rise(minOf(i, 6) + 5), { vm.open(d, if (d.voice != null) 1 else 0) }) { del = d } }
        item { Spacer(Modifier.height(24.dp)) }
    }
    del?.let { d -> AlertDialog({ del = null }, { TextButton({ vm.delete(d); del = null }) { Text("حذف") } }, dismissButton = { TextButton({ del = null }) { Text("إبقاء") } }, title = { Text("حذف «${d.title}» من المكتبة؟") }, text = { Text("يُحذف الصوت المحفوظ والنسخة المشكولة وتعديلاتك عليها. ملفك الأصلي لا يتأثر.") }) }
    if (paste) PasteDialog({ paste = false }) { t, tab, asIs -> paste = false; vm.paste(t, tab, asIs) }
}

/** المدخل الرئيس: موجات بألوان الأصوات السبعة. */
@Composable private fun Hero(modifier: Modifier, onClick: () -> Unit) { val t = clock(); val path = remember { Path() }
    Press(onClick, modifier.fillMaxWidth(), RoundedCornerShape(28.dp), Ink, Color.White) { Box(Modifier.height(212.dp)) {
        Canvas(Modifier.fillMaxSize()) { val now = t.floatValue; VOICES.forEachIndexed { k, v -> path.rewind(); val base = size.height * (.60f + .045f * k); var x = 0f
            while (x <= size.width + 1) { val f = x / size.width; val y = base + size.height * .085f * kotlin.math.sin(f * (5 + k * .7f) + now * (.5f + .12f * k) + k * 1.3f) * (.5f + .5f * kotlin.math.sin(f * 3.14f)); if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y); x += 10 * density }
            drawPath(path, Color(v.tint.second).copy(alpha = .85f), style = androidx.compose.ui.graphics.drawscope.Stroke(2.2f * density)) } }
        Column(Modifier.padding(24.dp, 22.dp)) { Text("استمع إلى ملف", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Spacer(Modifier.height(6.dp)); Text("سبعة أصوات عربية، تُحفظ على هاتفك", style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = .85f)) }
    } } }

/** قسم الملفات المشكولة: نص المؤلف وحركاته كما هي. */
@Composable private fun AsIs(modifier: Modifier, onClick: () -> Unit) { val cs = MaterialTheme.colorScheme
    Press(onClick, modifier.fillMaxWidth(), RoundedCornerShape(24.dp), cs.secondaryContainer, cs.onSecondaryContainer) { Row(Modifier.padding(20.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text("قراءة بلا تشكيل", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold); Spacer(Modifier.height(2.dp)); Text("لملف مشكول أصلا، يُقرأ بحركاته كما هي", style = MaterialTheme.typography.bodyMedium) }
        Spacer(Modifier.width(12.dp)); Marked("نَصٌّ", TextStyle(fontFamily = Amiri, fontSize = 32.sp, lineHeight = 60.sp), cs.onSecondaryContainer, if (dark()) Saffron else Color(0xFFB4530A), wait = 900) } } }

@Composable private fun Tile(title: String, sub: String, icon: @Composable () -> Unit, modifier: Modifier, onClick: () -> Unit) = Press(onClick, modifier.fillMaxHeight(), RoundedCornerShape(24.dp), MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurface) { Column(Modifier.padding(18.dp, 14.dp)) {
    Box(Modifier.height(44.dp), Alignment.Center) { icon() }; Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold); Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }

/** كتاب في المكتبة: الحلقة حول غلافه نسبة ما جُهّز من صوته. */
@Composable private fun Book(d: DocMeta, m: Maker.State?, playing: Boolean, modifier: Modifier, open: () -> Unit, del: () -> Unit) { val cs = MaterialTheme.colorScheme; val v = m?.voice ?: VOICES.firstOrNull { it.id == d.voice }
    val share by animateFloatAsState(m?.let { if (it.done) 1f else it.progress } ?: (d.ready / 100f), tween(700), label = "share"); val pc = (share * 100).toInt()
    val a11y = "${d.words.ar()} كلمة" + if (d.raw) "، بتشكيلك" else ""; val state = when { v == null -> a11y; playing -> "يُقرأ الآن بصوت ${v.name}"; m?.running == true -> "يُجهّز بصوت ${v.name}، $pc٪"; pc >= 100 -> "جاهز بصوت ${v.name}" + if (d.total > 1 && d.pos > 0) "، سمعت ${d.pos * 100 / (d.total - 1)}٪" else ""; pc > 0 -> "توقف عند $pc٪ بصوت ${v.name}"; else -> a11y }
    Press(open, modifier.fillMaxWidth().padding(16.dp, 5.dp), RoundedCornerShape(22.dp), cs.surfaceContainer, cs.onSurface) { Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(56.dp), Alignment.Center) { if (v != null) { Orb(v, Modifier.size(50.dp), playing || m?.running == true); CircularProgressIndicator({ share }, Modifier.fillMaxSize(), Color(if (dark()) v.tint.second else v.tint.first), 3.dp, cs.surfaceContainerHighest) } else Box(Modifier.size(50.dp).clip(CircleShape).background(cs.primaryContainer), Alignment.Center) { Text(d.kind, style = MaterialTheme.typography.labelMedium, color = cs.onPrimaryContainer) } }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text(d.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium); Text(state, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant) }
        IconButton(del) { Icon(Icons.Rounded.DeleteOutline, "حذف ${d.title}", tint = cs.onSurfaceVariant) } } } }

@Composable private fun PasteDialog(close: () -> Unit, go: (String, Int, Boolean) -> Unit) {
    var t by remember { mutableStateOf("") }; var asIs by remember { mutableStateOf(false) }
    AlertDialog(close, { Row { TextButton({ go(t, 1, asIs) }, enabled = t.isNotBlank()) { Text("قراءة") }; TextButton({ go(t, 0, false) }, enabled = t.isNotBlank() && !asIs) { Text("تشكيل") } } }, dismissButton = { TextButton(close) { Text("إلغاء") } },
        text = { Column { OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth().height(220.dp), placeholder = { Text("النص العربي") }, textStyle = TextStyle(fontFamily = Amiri, fontSize = 19.sp, lineHeight = 34.sp, textDirection = TextDirection.Rtl))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { asIs = !asIs }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { Checkbox(asIs, null); Spacer(Modifier.width(10.dp)); Text("النص مشكول، اقرأه كما هو") } } })
}

private class Sel(val par: Int, val start: Int, val end: Int, val word: String)

@Composable private fun DocScreen(vm: MainModel) { var kept by remember { mutableStateOf(vm.doc) }; vm.doc?.let { kept = it }; val d = kept ?: return             // يبقى ظاهرا أثناء حركة الخروج
    val rs by Reader.state.collectAsState(); val m by Maker.state.collectAsState()
    AnimatedContent(if (vm.tab == 1) vm.stage else Step.READ, transitionSpec = { fadeIn(tween(450)) + scaleIn(tween(450, easing = FastOutSlowInEasing), .94f) togetherWith fadeOut(tween(250)) + scaleOut(tween(350), 1.05f) }, label = "stage") { when (it) { Step.PICK -> PickScreen(vm, d, rs); Step.MAKE -> MakeScreen(vm, m); Step.READ -> TextScreen(vm, d, rs, m) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun TextScreen(vm: MainModel, d: DocMeta, rs: ReaderState, m: Maker.State) {
    BackHandler { vm.back() }
    var sel by remember { mutableStateOf<Sel?>(null) }; var exp by remember { mutableStateOf(false) }
    val list = rememberLazyListState(); var size by rememberSaveableFloat(22f)
    val rows = remember(vm.texts) { vm.texts.indices.filter { vm.texts[it].isNotBlank() } }
    LaunchedEffect(d.id, vm.tab) { if (vm.tab == 0) snapshotFlow { list.firstVisibleItemIndex }.collect { k -> rows.getOrNull(k)?.let { Book.focus = it } } }
    val cur = if (vm.tab == 1 && rs.doc?.id == d.id) rs.items.getOrNull(rs.index) else null
    LaunchedEffect(cur?.paragraph, vm.tab) { cur?.let { c -> val i = rows.indexOf(c.paragraph); if (i >= 0) list.animateScrollToItem(i, -160) } }
    Scaffold(topBar = { Column { TopAppBar({ Text(d.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge) }, navigationIcon = { IconButton(vm::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "رجوع") } },
            actions = { IconButton({ size = if (size >= 34f) 18f else size + 4f }) { Icon(Icons.Rounded.FormatSize, "حجم الخط") }; IconButton({ exp = true }) { Icon(Icons.Rounded.IosShare, "حفظ ومشاركة") } }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
            PrimaryTabRow(vm.tab, containerColor = MaterialTheme.colorScheme.background) { listOf(if (d.raw) "النص" else "التشكيل", "القراءة").forEachIndexed { i, t -> Tab(vm.tab == i, { vm.tab = i }, text = { Text(t, style = MaterialTheme.typography.titleMedium) }) } }
            vm.pending?.let { p -> Row(Modifier.fillMaxWidth().padding(20.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Text(if (d.raw) "تُفتح بقية الصفحات" else "التشكيل يكتمل في الخلفية", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant); LinearProgressIndicator({ p }, Modifier.weight(1f)); Text("${(p * 100).toInt()}٪", style = MaterialTheme.typography.bodySmall) } } } },
        bottomBar = { if (vm.tab == 1) Player(vm, rs, m) else if (d.raw) RawNote() else Modes(vm) }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), list, contentPadding = PaddingValues(20.dp, 16.dp)) {
            items(rows, { it }) { i ->
                val full = vm.texts[i]; val text = remember(full, vm.mode, vm.tab) { if (vm.tab == 0) Arabic.applyMode(full, vm.mode) else full }; var lay by remember { mutableStateOf<TextLayoutResult?>(null) }
                val hot = cur?.paragraph == i; val glow = remember(cur?.start, hot) { Animatable(0f) }; LaunchedEffect(cur?.start, hot) { if (hot) glow.animateTo(1f, tween(420)) }
                val hl = Color(rs.voice.tint.second).copy(alpha = if (dark()) .28f else .42f)
                val itemsNow by rememberUpdatedState(rs.items); val dim by animateFloatAsState(if (vm.tab == 1 && rs.playing && cur != null && cur.paragraph != i) .42f else 1f, tween(600), label = "dim")
                Text(text, Modifier.graphicsLayer { alpha = dim }.drawBehind { val l = lay ?: return@drawBehind; if (cur == null || !hot || cur.end > l.layoutInput.text.length) return@drawBehind; val pad = 5.dp.toPx(); val g = glow.value          // شريط ناعم خلف الجملة ينفرش من اليمين
                    for (q in l.getLineForOffset(cur.start)..l.getLineForOffset(cur.end - 1)) { val r = if (cur.start <= l.getLineStart(q)) l.getLineRight(q) else l.getHorizontalPosition(cur.start, true); val e = if (cur.end >= l.getLineEnd(q, true)) l.getLineLeft(q) else l.getHorizontalPosition(cur.end, true)
                        val a = minOf(r, e) - pad; val b = maxOf(r, e) + pad; val y = l.getLineTop(q); val h = l.getLineBottom(q) - y; drawRoundRect(hl.copy(alpha = hl.alpha * g), Offset(b - (b - a) * g, y + h * .06f), Size((b - a) * g, h * .9f), CornerRadius(10.dp.toPx())) } }.fillMaxWidth().padding(bottom = 14.dp).pointerInput(text, vm.tab, vm.mode) { detectTapGestures { p ->
                    val l = lay ?: return@detectTapGestures; val o = l.getOffsetForPosition(p)
                    if (vm.tab == 1) { val k = itemsNow.indexOfFirst { it.paragraph == i && o < it.end }.let { if (it < 0) itemsNow.indexOfLast { u -> u.paragraph == i } else it }; if (k >= 0) { Reader.seek(k); if (!Reader.state.value.playing) Reader.play() } }
                    else if (vm.mode == TashkeelMode.FULL) {
                        val w = { c: Char -> Arabic.isLetter(c) || Arabic.isMark(c) }; var a = o.coerceAtMost(text.length); if (a == text.length || !w(text[a])) a--
                        if (a >= 0 && w(text[a])) { var b = a; while (a > 0 && w(text[a - 1])) a--; while (b < text.length && w(text[b])) b++; sel = Sel(i, a, b, text.substring(a, b)) } }
                } }, fontFamily = Amiri, fontSize = size.sp, lineHeight = (size * 1.95f).sp, onTextLayout = { lay = it }, style = LocalTextStyle.current.copy(textDirection = TextDirection.ContentOrRtl))
            }
        }
    }
    sel?.let { s -> WordSheet(s.word, { sel = null }) { w, all -> vm.editWord(s.par, s.start, s.end, w, all); sel = null } }
    if (exp) ModalBottomSheet({ exp = false }) { Column(Modifier.padding(bottom = 24.dp)) {
        Text("حفظ ومشاركة", Modifier.padding(24.dp, 0.dp, 24.dp, 8.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        @Composable fun Opt(k: String, t: String, sub: String, ic: ImageVector) = ListItem({ Text(t) }, Modifier.clickable { exp = false; vm.export(k, rs.voice) }, supportingContent = { Text(sub) }, leadingContent = { Icon(ic, null, tint = MaterialTheme.colorScheme.primary) }, colors = ListItemDefaults.colors(containerColor = Color.Transparent))
        Opt("docx", "ملف Word", if (d.kind == "Word") "بتنسيق ملفك الأصلي كما هو" else "مستند جديد من اليمين إلى اليسار", Icons.Rounded.Description)
        Opt("pdf", "ملف PDF", "بخط أميري وصفحات مرقّمة", Icons.Rounded.PictureAsPdf); Opt("txt", "نص", "للنسخ واللصق في أي مكان", Icons.AutoMirrored.Rounded.Notes)
        Opt("m4a", "كتاب صوتي", "بصوت ${rs.voice.name}، يعمل في أي مشغّل", Icons.Rounded.Headphones)
    } }
}
@Composable private fun rememberSaveableFloat(v: Float) = androidx.compose.runtime.saveable.rememberSaveable { mutableFloatStateOf(v) }

@Composable private fun RawNote() = Surface(color = MaterialTheme.colorScheme.surfaceContainer) { Text("هذا نصك كما كتبته، لم يغيّر التطبيق فيه حركة. المس كلمة إن أردت تعديلها.", Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp, 14.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }

@Composable private fun Modes(vm: MainModel) = Surface(color = MaterialTheme.colorScheme.surfaceContainer) { Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp, 10.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(TashkeelMode.FULL to "تام", TashkeelMode.NO_ENDINGS to "بلا أواخر", TashkeelMode.ENDINGS_ONLY to "الإعراب فقط").forEach { (m, t) -> FilterChip(vm.mode == m, { vm.mode = m }, { Text(t) }) } }
    Text(if (vm.mode == TashkeelMode.FULL) "المس أي كلمة لتعديل تشكيلها" else "للعرض والحفظ. عُد إلى «تام» لتعديل الكلمات", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
} }

/** تعديل تشكيل كلمة: اختر الحرف ثم الحركة. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable private fun WordSheet(word: String, close: () -> Unit, done: (String, Boolean) -> Unit) {
    val ls = remember { mutableStateListOf<Pair<Char, String>>().apply { for (c in word) if (Arabic.isMark(c)) { if (isNotEmpty()) this[size - 1] = last().first to last().second + c } else add(c to "") } }
    var k by remember { mutableIntStateOf(ls.lastIndex) }; var all by remember { mutableStateOf(false) }; val w = ls.joinToString("") { it.first + it.second }
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(true)) { Column(Modifier.fillMaxWidth().padding(24.dp, 0.dp, 24.dp, 24.dp), Arrangement.spacedBy(16.dp)) {
        Text(w, Modifier.fillMaxWidth(), fontFamily = Amiri, fontSize = 44.sp, lineHeight = 84.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.primary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { ls.forEachIndexed { i, (c, m) -> Cell(c + m, i == k) { k = i } } }
        Text("الحركة", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val (c, m) = ls[k]; val sh = Arabic.SHADDA in m; val v = m.filter { it != Arabic.SHADDA }
            Cell("ـّ", sh, "شدة") { ls[k] = c to (if (sh) "" else "\u0651") + v }
            listOf("\u064E" to "فتحة", "\u064F" to "ضمة", "\u0650" to "كسرة", "\u0652" to "سكون", "\u064B" to "تنوين فتح", "\u064C" to "تنوين ضم", "\u064D" to "تنوين كسر").forEach { (x, n) -> Cell("ـ$x", v == x, n) { ls[k] = c to (if (sh) "\u0651" else "") + if (v == x) "" else x } }
        }
        Row(Modifier.fillMaxWidth().clickable { all = !all }, verticalAlignment = Alignment.CenterVertically) { Checkbox(all, null); Spacer(Modifier.width(10.dp)); Text("طبّق على كل مواضع هذه الكلمة بالتشكيل نفسه") }
        Button({ done(w, all) }, Modifier.fillMaxWidth(), enabled = w != word) { Text("حفظ التعديل") }
    } }
}
@Composable private fun Cell(t: String, on: Boolean, name: String? = null, click: () -> Unit) = Surface(click, Modifier.size(52.dp, 60.dp).semantics { selected = on; name?.let { contentDescription = it } }, shape = RoundedCornerShape(12.dp), color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest) { Box(contentAlignment = Alignment.Center) { Text(t, fontFamily = Amiri, fontSize = 26.sp, lineHeight = 48.sp) } }
