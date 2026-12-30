package com.waraqati.app.ui

import android.content.Intent
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.waraqati.app.AppState
import com.waraqati.app.core.Block
import com.waraqati.app.core.Kind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

@Composable
fun ReviewScreen(state: AppState) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var export by remember { mutableStateOf(false) }
    val exam = state.exam ?: return
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Row(Modifier.padding(start = 4.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(state::close) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "رجوع") }
            Text(exam.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Button({ export = true }, contentPadding = PaddingValues(horizontal = 16.dp)) { Icon(Icons.Rounded.IosShare, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("تصدير") }
        }
        TabRow(tab, containerColor = Color.Transparent) {
            Tab(tab == 0, { tab = 0 }, text = { Text("المعاينة") }); Tab(tab == 1, { tab = 1 }, text = { Text("المراجعة") })
            Tab(tab == 2, { tab = 2 }, text = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp)); Text("المساعد") } })
        }
        AnimatedContent(tab, transitionSpec = { turn(targetState > initialState) }, label = "tab") { when (it) { 0 -> Preview(state); 1 -> Editor(state); else -> ChatTab(state) { tab = 0 } } }
    }
    if (export) ExportSheet(state) { export = false }
    if (state.celebrate) Confetti { state.celebrate = false }
}

@Composable
private fun Preview(state: AppState) {
    val exam = state.exam ?: return; val style = state.style
    val pages by produceState<List<ImageBitmap>>(emptyList(), exam, style) {
        value = withContext(Dispatchers.Default) { val r = state.renderer(exam, style); List(r.pageCount) { r.bitmap(it, 1100).asImageBitmap() } }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        itemsIndexed(pages) { i, p -> Image(p, "صفحة ${i + 1}", Modifier.printed(i).swing(style.look to style.color).fillMaxWidth().aspectRatio(595f / 842f).shadow(3.dp).background(Color.White)) }
        item { StyleControls(state) }
    }
}

@Composable
private fun Editor(state: AppState) {
    val blocks = state.exam?.blocks ?: return
    // What is being added and behind which block (null = the end); for a picture or shape being changed, its own block.
    var after by rememberSaveable { mutableStateOf<Long?>(null) }; var replace by rememberSaveable { mutableStateOf<Long?>(null) }; var shape by remember { mutableStateOf(false) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> u?.let { state.addPicture(it, after, replace) } }
    fun picture() { state.lock.errand(); gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    fun add(what: Int, behind: Long?) { after = behind; replace = null; when (what) { 0 -> state.insert(Block(Kind.ITEM, ""), behind); 1 -> picture(); else -> shape = true } }
    fun change(b: Block) { replace = b.id; if (b.shape != null) shape = true else picture() }
    if (shape) ShapeSheet(blocks.firstOrNull { it.id == replace }?.shape, { shape = false }) { s -> shape = false
        val id = replace; if (id == null) state.insert(Block(Kind.FIGURE, s.text), after) else state.edit { l -> l.map { if (it.id == id) it.copy(text = s.text) else it } } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("قارن كل فقرة بورقتك قبل الطباعة. الكلمات المظلّلة لم يكن التطبيق واثقًا من قراءتها، وقد توجد أخطاء في غيرها أيضًا. الفقرات التي صحّحها التطبيق تعرض النص كما قُرئ من الورقة.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        itemsIndexed(blocks, key = { _, b -> b.id }) { i, b -> Box(Modifier.animateItem()) { BlockCard(state, i, b, blocks.size, ::add, ::change) } }
        item { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { ADD.forEachIndexed { k, (name, icon) -> OutlinedButton({ add(k, null) }) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(name) } } } }
    }
}

private val ADD = listOf("فقرة" to Icons.Rounded.Add, "صورة" to Icons.Rounded.Image, "شكل هندسي" to Icons.Rounded.Category)

@Composable
private fun BlockCard(state: AppState, i: Int, b: Block, n: Int, add: (Int, Long?) -> Unit, change: (Block) -> Unit) {
    fun set(nb: Block) = state.edit { l -> l.map { if (it.id == b.id) nb else it } }
    fun move(d: Int) = state.edit { l -> l.toMutableList().apply { add(i + d, removeAt(i)) } }
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                TextButton({ menu = true }, contentPadding = PaddingValues(horizontal = 4.dp), enabled = b.kind != Kind.FIGURE) { Text(b.kind.label); if (b.kind != Kind.FIGURE) Icon(Icons.Rounded.ArrowDropDown, "تغيير النوع") }
                DropdownMenu(menu, { menu = false }) { Kind.entries.filter { it != Kind.FIGURE }.forEach { k -> DropdownMenuItem({ Text(k.label) }, { menu = false; set(b.copy(kind = k, text = if (k == Kind.ANSWER) "2" else b.text)) }) } }
            }
            Spacer(Modifier.weight(1f))
            IconButton({ move(-1) }, enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, "نقل لأعلى") }
            IconButton({ move(1) }, enabled = i < n - 1) { Icon(Icons.Rounded.KeyboardArrowDown, "نقل لأسفل") }
            Box { var more by remember { mutableStateOf(false) }
                IconButton({ more = true }) { Icon(Icons.Rounded.Add, "إضافة بعد هذه الفقرة") }
                DropdownMenu(more, { more = false }) { ADD.forEachIndexed { k, (name, icon) -> DropdownMenuItem({ Text(name) }, { more = false; add(k, b.id) }, leadingIcon = { Icon(icon, null) }) } } }
            IconButton({ state.edit { l -> l.filter { it.id != b.id } } }) { Icon(Icons.Rounded.DeleteOutline, "حذف الفقرة") }
        }
        if (b.kind == Kind.FIGURE) {
            b.image?.let { png -> remember(png) { BitmapFactory.decodeByteArray(png, 0, png.size, BitmapFactory.Options().apply { inSampleSize = if (png.size > 150_000) 2 else 1 })?.asImageBitmap() }?.let { Image(it, "صورة في الامتحان", Modifier.fillMaxWidth().heightIn(max = 220.dp)) } }
            b.shape?.let { ShapePicture(it, Modifier.fillMaxWidth().height(170.dp), 12f) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("الحجم", Modifier.weight(1f))
                IconButton({ set(b.copy(marks = "${b.size - 10}")) }, enabled = b.size > Block.SIZE.first) { Icon(Icons.Rounded.Remove, "تصغير الصورة") }
                Text("${b.size}%", style = MaterialTheme.typography.titleSmall)
                IconButton({ set(b.copy(marks = "${b.size + 10}")) }, enabled = b.size < Block.SIZE.last) { Icon(Icons.Rounded.Add, "تكبير الصورة") }
                TextButton({ change(b) }) { Text(if (b.shape != null) "تعديل" else "استبدال") }
            }
        }
        else {
            var text by remember(b.id, b.kind) { mutableStateOf(b.text) }
            LaunchedEffect(b.text) { if (b.text != text) text = b.text }   // changed from the conversation
            OutlinedTextField(text, { text = it; set(b.copy(text = it)) }, Modifier.fillMaxWidth(), visualTransformation = remember(b.doubts) { Highlight(b) }, supportingText = when (b.kind) {
                Kind.OPTIONS, Kind.INFO -> ({ Text("كل سطر خيار أو بيان مستقل") }); Kind.TABLE -> ({ Text("افصل بين الخانات بالرمز |") }); Kind.ANSWER -> ({ Text("عدد السطور") }); else -> null })
            if (b.kind == Kind.QUESTION) { var marks by remember(b.id) { mutableStateOf(b.marks) }
                OutlinedTextField(marks, { marks = it; set(b.copy(marks = it)) }, Modifier.width(180.dp), label = { Text("الدرجة") }, singleLine = true) }
        }
        val unsure = b.doubtful().map { b.text.substring(it) }.distinct()
        if (unsure.isNotEmpty()) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("تأكّد من: " + unsure.joinToString("، "), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Amber)
            TextButton({ set(b.copy(doubts = emptySet())) }) { Text("صحيحة") }
        }
        b.original?.let { Text("في الورقة: $it", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = Amber) }
    }
}

/** Shades the words the reader was unsure of while the text stays editable. */
private class Highlight(private val b: Block) : VisualTransformation {
    override fun filter(text: AnnotatedString) = TransformedText(AnnotatedString(text.text, b.doubtful(text.text).map { AnnotatedString.Range(SpanStyle(background = Color(0xFFFFE2A8)), it.first, it.last + 1) }), OffsetMapping.Identity)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportSheet(state: AppState, close: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    fun save(uri: android.net.Uri?, pdf: Boolean) { if (uri != null) scope.launch {
        val ok = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { if (pdf) state.writePdf(it) else state.writeDocx(it) } }.isSuccess }
        message = (if (ok) "حُفظ الملف." else "تعذّر الحفظ في هذا المكان. اختر مجلدًا آخر.") to ok
    } }
    val savePdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { save(it, true) }
    val saveDocx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(DOCX)) { save(it, false) }
    fun share(ext: String) = scope.launch {
        val f = withContext(Dispatchers.IO) { state.shareFile(ext) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        state.lock.errand(); ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(if (ext == "pdf") "application/pdf" else DOCX).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
    }
    ModalBottomSheet(close) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for ((name, note, ext) in listOf(Triple("PDF", "جاهز للطباعة مباشرة", "pdf"), Triple("Word", "قابل للتعديل على الكمبيوتر", "docx"))) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(name, style = MaterialTheme.typography.titleMedium); Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                OutlinedButton({ if (ext == "pdf") { state.lock.errand(); savePdf.launch(state.fileName(ext)) } else { state.lock.errand(); saveDocx.launch(state.fileName(ext)) } }) { Text("حفظ") }
                Spacer(Modifier.width(8.dp)); Button({ share(ext) }) { Text("مشاركة") }
            }
            message?.let { (text, ok) -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { if (ok) Tick(Modifier.size(28.dp)); Text(text, color = if (ok) Leaf else Amber) } }
        }
    }
}
