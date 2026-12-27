package com.fasih.app

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.draw.clip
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
private val Ink = Color(0xFF0F3D3E); private val Gold = Color(0xFFE0A93B)
private val Light = lightColorScheme(primary = Ink, onPrimary = Color(0xFFFBF7EF), secondary = Color(0xFF8A5A00), background = Color(0xFFFBF7EF), onBackground = Color(0xFF1D2322), surface = Color(0xFFFBF7EF), onSurface = Color(0xFF1D2322),
    surfaceVariant = Color(0xFFF0E9DA), onSurfaceVariant = Color(0xFF545D5A), primaryContainer = Color(0xFFD5E6E2), onPrimaryContainer = Ink, secondaryContainer = Color(0xFFF8E3B5), onSecondaryContainer = Color(0xFF402A00),
    surfaceContainerLow = Color(0xFFFFFDF8), surfaceContainer = Color(0xFFF5EFE2), surfaceContainerHigh = Color(0xFFF5EFE2), surfaceContainerHighest = Color(0xFFEDE5D4), outlineVariant = Color(0xFFDFD6C3))
private val Dark = darkColorScheme(primary = Color(0xFF9CD0C8), onPrimary = Color(0xFF00302F), secondary = Gold, background = Color(0xFF101615), onBackground = Color(0xFFE9E4D8), surface = Color(0xFF101615), onSurface = Color(0xFFE9E4D8),
    surfaceVariant = Color(0xFF26302E), onSurfaceVariant = Color(0xFFB6BDB8), primaryContainer = Color(0xFF1C4A48), onPrimaryContainer = Color(0xFFD5E6E2), secondaryContainer = Color(0xFF574012), onSecondaryContainer = Color(0xFFFFE3AC),
    surfaceContainerLow = Color(0xFF18201F), surfaceContainer = Color(0xFF1C2524), surfaceContainerHigh = Color(0xFF232D2B), surfaceContainerHighest = Color(0xFF2C3735), outlineVariant = Color(0xFF36423F))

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
        if (vm.doc == null) Home(vm) else DocScreen(vm)
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 88.dp))
        vm.busy?.let { BusyOverlay(it, vm::cancel) }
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
    var target by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }; var paste by remember { mutableStateOf(false) }; var del by remember { mutableStateOf<DocMeta?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { u -> vm.import(u, target) } }
    val pick2 = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { it?.let { u -> vm.import(u, target) } }
    // بعض الهواتف بلا منتقي المستندات القياسي أو عُطّل فيها
    val choose = { tab: Int -> target = tab; try { pick.launch(MIMES) } catch (e: android.content.ActivityNotFoundException) { try { pick2.launch("*/*") } catch (e: android.content.ActivityNotFoundException) { vm.message = "لا يوجد في هاتفك تطبيق لاختيار الملفات. افتح الملف من مدير الملفات واختر «فصيح»." } } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = WindowInsets.systemBars.asPaddingValues()) {
        item { Column(Modifier.padding(horizontal = 20.dp)) {
            Text("فَصِيح", Modifier.padding(top = 20.dp), fontFamily = Amiri, fontSize = 46.sp, lineHeight = 70.sp, color = MaterialTheme.colorScheme.primary)
            Text("شكّل كتبك واستمع إليها، دون إنترنت", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
            Big("تشكيل ملف", "Word أو PDF أو نص، مع الحفاظ على تنسيق Word", "ضَ", Ink, Color(0xFFFBF7EF), Gold) { choose(0) }
            Spacer(Modifier.height(12.dp))
            Big("قراءة ملف بصوت", "سبعة أصوات عربية، وتستمر والشاشة مطفأة", null, Gold, Color(0xFF2A1C00), Ink) { choose(1) }
            Spacer(Modifier.height(8.dp))
            TextButton({ paste = true }) { Icon(Icons.Rounded.EditNote, null); Spacer(Modifier.width(8.dp)); Text("أو اكتب نصا أو الصقه") }
        } }
        if (vm.docs.isNotEmpty()) item { Text("مكتبتي", Modifier.padding(20.dp, 20.dp, 20.dp, 8.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        items(vm.docs, { it.id }) { d ->
            Row(Modifier.fillMaxWidth().clickable { vm.open(d, if (d.pos > 0) 1 else 0) }.padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp, 52.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) { Text(d.kind, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer) }
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(d.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    Text("${d.words.ar()} كلمة" + if (d.total > 1 && d.pos > 0) " · قُرئ ${d.pos * 100 / (d.total - 1)}٪" else "", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton({ del = d }) { Icon(Icons.Rounded.DeleteOutline, "حذف ${d.title}", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
    del?.let { d -> AlertDialog({ del = null }, { TextButton({ vm.delete(d); del = null }) { Text("حذف") } }, dismissButton = { TextButton({ del = null }) { Text("إبقاء") } }, title = { Text("حذف «${d.title}» من المكتبة؟") }, text = { Text("تُحذف النسخة المشكولة وتعديلاتك عليها. ملفك الأصلي لا يتأثر.") }) }
    if (paste) PasteDialog({ paste = false }) { t, tab -> paste = false; vm.paste(t, tab) }
}

@Composable private fun Big(title: String, sub: String, glyph: String?, bg: Color, fg: Color, accent: Color, onClick: () -> Unit) {
    Surface(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = bg, contentColor = fg) { Row(Modifier.padding(22.dp, 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold); Spacer(Modifier.height(4.dp)); Text(sub, style = MaterialTheme.typography.bodyMedium, color = fg.copy(alpha = .82f)) }
        Box(Modifier.size(76.dp), Alignment.Center) { if (glyph != null) Text(glyph, fontFamily = Amiri, fontSize = 46.sp, lineHeight = 76.sp, color = accent, maxLines = 1, softWrap = false) else Icon(Icons.Rounded.GraphicEq, null, Modifier.size(52.dp), tint = accent) }
    } }
}

@Composable private fun PasteDialog(close: () -> Unit, go: (String, Int) -> Unit) {
    var t by remember { mutableStateOf("") }
    AlertDialog(close, { Row { TextButton({ go(t, 1) }, enabled = t.isNotBlank()) { Text("قراءة") }; TextButton({ go(t, 0) }, enabled = t.isNotBlank()) { Text("تشكيل") } } }, dismissButton = { TextButton(close) { Text("إلغاء") } },
        text = { OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth().height(220.dp), placeholder = { Text("النص العربي") }, textStyle = TextStyle(fontFamily = Amiri, fontSize = 19.sp, lineHeight = 34.sp, textDirection = TextDirection.Rtl)) })
}

private class Sel(val par: Int, val start: Int, val end: Int, val word: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun DocScreen(vm: MainModel) {
    val d = vm.doc!!; val rs by Reader.state.collectAsState(); BackHandler { vm.back() }
    var sel by remember { mutableStateOf<Sel?>(null) }; var exp by remember { mutableStateOf(false) }; var voices by remember { mutableStateOf(false) }
    val list = rememberLazyListState(); var size by rememberSaveableFloat(22f)
    val rows = remember(vm.texts) { vm.texts.indices.filter { vm.texts[it].isNotBlank() } }
    LaunchedEffect(d.id, vm.tab) { if (vm.tab == 0) snapshotFlow { list.firstVisibleItemIndex }.collect { k -> rows.getOrNull(k)?.let { Book.focus = it } } }
    val cur = if (vm.tab == 1 && rs.doc?.id == d.id) rs.items.getOrNull(rs.index) else null
    LaunchedEffect(cur?.paragraph, vm.tab) { cur?.let { c -> val i = rows.indexOf(c.paragraph); if (i >= 0) list.animateScrollToItem(i, -160) } }
    Scaffold(topBar = { Column { TopAppBar({ Text(d.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge) }, navigationIcon = { IconButton(vm::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "رجوع") } },
            actions = { IconButton({ size = if (size >= 34f) 18f else size + 4f }) { Icon(Icons.Rounded.FormatSize, "حجم الخط") }; IconButton({ exp = true }) { Icon(Icons.Rounded.IosShare, "حفظ ومشاركة") } }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
            PrimaryTabRow(vm.tab, containerColor = MaterialTheme.colorScheme.background) { listOf("التشكيل", "القراءة").forEachIndexed { i, t -> Tab(vm.tab == i, { vm.tab = i }, text = { Text(t, style = MaterialTheme.typography.titleMedium) }) } }
            vm.pending?.let { p -> Row(Modifier.fillMaxWidth().padding(20.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Text("التشكيل يكتمل في الخلفية", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant); LinearProgressIndicator({ p }, Modifier.weight(1f)); Text("${(p * 100).toInt()}٪", style = MaterialTheme.typography.bodySmall) } } } },
        bottomBar = { if (vm.tab == 1) Player(rs) { voices = true } else Modes(vm) }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), list, contentPadding = PaddingValues(20.dp, 16.dp)) {
            items(rows, { it }) { i ->
                val full = vm.texts[i]; val text = remember(full, vm.mode, vm.tab) { if (vm.tab == 0) Arabic.applyMode(full, vm.mode) else full }; var lay by remember { mutableStateOf<TextLayoutResult?>(null) }
                val hl = MaterialTheme.colorScheme.secondaryContainer; val hf = MaterialTheme.colorScheme.onSecondaryContainer
                val s = remember(text, cur, hl) { if (cur?.paragraph == i && cur.end <= text.length) buildAnnotatedString { append(text); addStyle(SpanStyle(background = hl, color = hf), cur.start, cur.end) } else AnnotatedString(text) }
                val itemsNow by rememberUpdatedState(rs.items)
                Text(s, Modifier.fillMaxWidth().padding(bottom = 14.dp).pointerInput(text, vm.tab, vm.mode) { detectTapGestures { p ->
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
    if (voices) VoiceSheet(rs) { voices = false }
    if (exp) ModalBottomSheet({ exp = false }) { Column(Modifier.padding(bottom = 24.dp)) {
        Text("حفظ ومشاركة", Modifier.padding(24.dp, 0.dp, 24.dp, 8.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        @Composable fun Opt(k: String, t: String, sub: String, ic: ImageVector) = ListItem({ Text(t) }, Modifier.clickable { exp = false; vm.export(k, rs.voice, rs.speed) }, supportingContent = { Text(sub) }, leadingContent = { Icon(ic, null, tint = MaterialTheme.colorScheme.primary) }, colors = ListItemDefaults.colors(containerColor = Color.Transparent))
        Opt("docx", "ملف Word", if (d.kind == "Word") "بتنسيق ملفك الأصلي كما هو" else "مستند جديد من اليمين إلى اليسار", Icons.Rounded.Description)
        Opt("pdf", "ملف PDF", "بخط أميري وصفحات مرقّمة", Icons.Rounded.PictureAsPdf); Opt("txt", "نص", "للنسخ واللصق في أي مكان", Icons.AutoMirrored.Rounded.Notes)
        Opt("m4a", "كتاب صوتي", "بصوت ${rs.voice.name}، يعمل في أي مشغّل", Icons.Rounded.Headphones)
    } }
}
@Composable private fun rememberSaveableFloat(v: Float) = androidx.compose.runtime.saveable.rememberSaveable { mutableFloatStateOf(v) }

@Composable private fun Modes(vm: MainModel) = Surface(color = MaterialTheme.colorScheme.surfaceContainer) { Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp, 10.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(TashkeelMode.FULL to "تام", TashkeelMode.NO_ENDINGS to "بلا أواخر", TashkeelMode.ENDINGS_ONLY to "الإعراب فقط").forEach { (m, t) -> FilterChip(vm.mode == m, { vm.mode = m }, { Text(t) }) } }
    Text(if (vm.mode == TashkeelMode.FULL) "المس أي كلمة لتعديل تشكيلها" else "للعرض والحفظ. عُد إلى «تام» لتعديل الكلمات", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
} }

@Composable private fun Player(rs: ReaderState, voices: () -> Unit) = Surface(color = MaterialTheme.colorScheme.surfaceContainer) { Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp, 8.dp)) {
    rs.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
    if (rs.slow) Row(verticalAlignment = Alignment.CenterVertically) { Text("صوت ${rs.voice.name} أثقل من قدرة هاتفك، فقد يتوقف بين الجمل", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant); TextButton({ Reader.voice(VOICES[0]) }) { Text("استعمل كريم") } }
    val n = maxOf(1, rs.items.size - 1); var drag by remember { mutableStateOf<Float?>(null) }
    Slider(drag ?: (rs.index.toFloat() / n), { drag = it }, onValueChangeFinished = { drag?.let { Reader.seek((it * n).roundToInt()) }; drag = null }, modifier = Modifier.semantics { contentDescription = "موضع القراءة" })
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        AssistChip(voices, { Text(rs.voice.name) }, leadingIcon = { Icon(Icons.Rounded.RecordVoiceOver, "اختر الصوت", Modifier.size(18.dp)) })
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ Reader.seek(rs.index - 1) }) { Icon(Icons.Rounded.SkipNext, "الجملة السابقة", Modifier.size(30.dp)) }
            Box(Modifier.size(64.dp), Alignment.Center) {
                FilledIconButton(Reader::toggle, Modifier.size(56.dp)) { Icon(if (rs.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (rs.playing) "إيقاف مؤقت" else "تشغيل", Modifier.size(32.dp)) }
                if (rs.loading) CircularProgressIndicator(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.secondary, strokeWidth = 3.dp)
            }
            IconButton({ Reader.seek(rs.index + 1) }) { Icon(Icons.Rounded.SkipPrevious, "الجملة التالية", Modifier.size(30.dp)) }
        }
        val sp = listOf(.8f, 1f, 1.2f, 1.5f, 1.8f)
        AssistChip({ Reader.speed(sp[(sp.indexOfFirst { it >= rs.speed - .01f } + 1).mod(sp.size)]) }, { Text("×${if (rs.speed == 1f) "1" else rs.speed}") }, leadingIcon = { Icon(Icons.Rounded.Speed, "السرعة", Modifier.size(18.dp)) })
    }
} }

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun VoiceSheet(rs: ReaderState, close: () -> Unit) = ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(true)) { LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
    item { Text("اختر الصوت", Modifier.padding(24.dp, 0.dp, 24.dp, 8.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
    items(VOICES, { it.id }) { v -> val on = rs.voice.id == v.id
        ListItem({ Text(v.name, fontWeight = if (on) FontWeight.Bold else null) }, Modifier.clickable { Reader.voice(v) }, supportingContent = { Text((if (v.female) "صوت نسائي · " else "صوت رجالي · ") + v.desc) },
            leadingContent = { RadioButton(on, null) }, trailingContent = { IconButton({ Reader.preview(v) }) { if (rs.loading && on) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) else Icon(Icons.AutoMirrored.Rounded.VolumeUp, "استمع إلى ${v.name}") } }, colors = ListItemDefaults.colors(containerColor = Color.Transparent)) }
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
