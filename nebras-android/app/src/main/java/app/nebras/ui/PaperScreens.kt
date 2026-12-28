package app.nebras.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Base64
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.nebras.MAX_PAGES
import app.nebras.NebrasVm
import app.nebras.ai.PaperStep
import app.nebras.data.Doc
import app.nebras.data.Flag
import app.nebras.data.Issue
import app.nebras.data.Paper
import app.nebras.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
fun ScanScreen(vm: NebrasVm) {
    val ctx = LocalContext.current
    val camera = rememberLauncherForActivityResult(TakePicture()) { ok -> if (ok) vm.addPages(listOf(vm.store.shotUri())) }
    val gallery = rememberLauncherForActivityResult(PickMultipleVisualMedia(MAX_PAGES)) { vm.addPages(it) }
    val shoot = {
        runCatching { camera.launch(vm.store.shotUri()) }.onFailure { Toast.makeText(ctx, "لا يوجد تطبيق كاميرا", Toast.LENGTH_SHORT).show() }
        Unit
    }
    val choose = { gallery.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }

    vm.step?.let { return Working(vm, it) }
    Column(Modifier.fillMaxSize().background(Ink.Deep).safeDrawingPadding()) {
        TopBar("تصوير الامتحان", vm::back)
        if (vm.draft.isEmpty()) Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(12.dp)) {
            SheetArt(Modifier.align(Alignment.CenterHorizontally).size(170.dp, 210.dp))
            Text("صوّر الورقة كما هي", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.headlineLarge)
            Text("ضعها على سطح مستوٍ في إضاءة جيدة، وصوّرها من أعلى حتى تظهر الحواف الأربع. تستطيع إضافة $MAX_PAGES صفحات.", style = MaterialTheme.typography.bodyLarge, color = Ink.Mist)
        } else LazyVerticalGrid(GridCells.Fixed(2), Modifier.weight(1f).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(vm.draft, key = { _, n -> n }) { i, n ->
                Box(Modifier.animateItem().aspectRatio(.75f).clip(RoundedCornerShape(16.dp)).background(Ink.Panel)) {
                    Photo(vm, n, Modifier.fillMaxSize())
                    Text("صفحة ${i + 1}", Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(10.dp)).background(Ink.Deep.copy(alpha = .85f)).padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
                    IconBtn(Icons.Cross, "إزالة الصفحة ${i + 1}", { vm.dropPage(n) }, Modifier.align(Alignment.TopEnd).padding(4.dp), fill = Ink.Deep.copy(alpha = .85f))
                }
            }
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp)) {
            vm.paperError?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Ink.Clay, style = MaterialTheme.typography.bodyMedium) }
            if (vm.importing) Text("أفتح الصور…", color = Ink.Mist, style = MaterialTheme.typography.bodyMedium)
            val some = vm.draft.isNotEmpty()
            val room = vm.draft.size < MAX_PAGES && !vm.importing
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(if (some) "صفحة أخرى" else "افتح الكاميرا", shoot, Modifier.weight(1f), Icons.Camera, room, if (some) Ink.Raised else Ink.Saffron, if (some) Ink.Cream else Ink.Deep)
                Pill("من الصور", choose, Modifier.weight(1f), Icons.Photo, room, Ink.Raised, Ink.Cream)
            }
            if (some) Pill("حوّله إلى امتحان مطبوع", vm::convert, Modifier.fillMaxWidth(), enabled = !vm.importing)
        }
    }
}

/** Handwriting above the light bar, print below it. */
@Composable
fun SheetArt(modifier: Modifier = Modifier) {
    val t by clock(6f)
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width; val h = size.height
        val y = h * (.12f + .76f * (if (t < 3f) t / 3f else 2f - t / 3f).let { it * it * (3 - 2 * it) })
        drawRoundRect(Ink.Cream, cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * .05f))
        for (i in 0 until 8) {
            val ly = h * (.14f + i * .105f)
            val end = w * (if (i % 3 == 2) .45f else .12f)
            if (ly > y) {
                val p = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * .88f, ly)
                    var x = w * .88f; var k = i
                    while (x > end) { val s = w * .055f; quadraticTo(x - s / 2, ly + (if (k % 2 == 0) -1 else 1) * h * (.018f + (k * 7 % 5) * .004f), x - s, ly); x -= s; k++ }
                }
                drawPath(p, Color(0xFF2B5C8A), style = androidx.compose.ui.graphics.drawscope.Stroke(w * .014f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            } else drawLine(Ink.Deep, Offset(w * .88f, ly), Offset(end, ly), h * .022f)
        }
        drawRect(Brush.verticalGradient(listOf(Ink.Saffron.copy(alpha = 0f), Ink.Saffron.copy(alpha = .45f)), y - h * .1f, y), Offset(0f, y - h * .1f), Size(w, h * .1f))
        drawRect(Ink.Saffron, Offset(-w * .04f, y), Size(w * 1.08f, h * .012f))
    }
}

@Composable
private fun Working(vm: NebrasVm, step: PaperStep) = Column(
    Modifier.fillMaxSize().background(Ink.Deep).safeDrawingPadding().padding(28.dp), Arrangement.Center, Alignment.CenterHorizontally,
) {
    val t by clock(4f)
    vm.draft.firstOrNull()?.let { n ->
        Photo(vm, n, Modifier.heightIn(max = 300.dp).aspectRatio(.75f).clip(RoundedCornerShape(14.dp)).drawWithContent {
            drawContent()
            val y = size.height * (if (t < 2f) t / 2f else 2f - t / 2f)
            drawRect(Ink.Deep, alpha = .25f)
            drawRect(Brush.verticalGradient(listOf(Ink.Saffron.copy(alpha = 0f), Ink.Saffron.copy(alpha = .55f)), y - 120f, y), Offset(0f, y - 120f), Size(size.width, 120f))
            drawRect(Ink.Saffron, Offset(0f, y), Size(size.width, 5f))
        })
    }
    // Length is unknown while reading, so the rosette eases towards, but never claims, completion.
    val goal = if (step == PaperStep.Reading) .7f * (1 - 1 / (1 + vm.written / 1800f)) + .05f else .9f
    val p by animateFloatAsState(goal, tween(1200, easing = FastOutSlowInEasing), label = "p")
    Rosette({ p }, Modifier.padding(top = 26.dp).size(72.dp))
    Text(step.title, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineLarge)
    Text(step.note, Modifier.semantics { liveRegion = LiveRegionMode.Polite }.padding(bottom = 24.dp), textAlign = TextAlign.Center, color = Ink.Mist, style = MaterialTheme.typography.bodyLarge)
    Pill("إلغاء", vm::cancelScan, fill = Ink.Raised, ink = Ink.Cream)
}

private const val HOME = "file:///android_asset/print/"

/** Offline by construction: scripts and fonts come from the app, and the network is blocked. */
@SuppressLint("SetJavaScriptEnabled")
private fun web(ctx: Context) = WebView(ctx).apply {
    settings.javaScriptEnabled = true
    settings.blockNetworkLoads = true
    settings.allowContentAccess = false
    settings.useWideViewPort = true
    settings.loadWithOverviewMode = true
    settings.builtInZoomControls = true
    settings.displayZoomControls = false
    settings.textZoom = 100
    settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
    setBackgroundColor(0xFF08262B.toInt())
}

private fun figures(store: Store, p: Paper): (JSONObject) -> String? = { f ->
    p.pages.getOrNull(f.getInt("page") - 1)?.let { store.figure(it, f.getInt("x0"), f.getInt("y0"), f.getInt("x1"), f.getInt("y1")) }
        ?.let { "data:image/png;base64," + Base64.encodeToString(it, Base64.NO_WRAP) }
}

@Composable
private fun Sheet(html: String?, onTap: (String) -> Unit, modifier: Modifier) {
    val tap by rememberUpdatedState(onTap)
    // The page engine is a separate process that the system may kill. Start a new one, but not forever.
    var crashes by remember { mutableIntStateOf(0) }
    if (crashes > 2) return Box(modifier, Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("تعذّر عرض الورقة. امتحانك محفوظ.", style = MaterialTheme.typography.bodyLarge)
            Pill("أعد العرض", { crashes = 0 }, fill = Ink.Raised, ink = Ink.Cream)
        }
    }
    key(crashes) { AndroidView({ c ->
        web(c).apply {
            webViewClient = object : WebViewClient() {
                private var scroll = 0
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    if (r.url.scheme == "nebras") tap(r.url.path.orEmpty().trim('/'))
                    return true
                }
                override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean { crashes++; return true }
                override fun onPageStarted(v: WebView, u: String?, b: android.graphics.Bitmap?) { scroll = v.scrollY }
                override fun onPageCommitVisible(v: WebView, u: String?) { v.scrollTo(0, scroll) }
            }
        }
    }, modifier.clipToBounds(), onRelease = { it.destroy() }) { v ->
        if (html != null && v.tag != html) { v.tag = html; v.loadDataWithBaseURL(HOME, html, "text/html", "utf-8", null) }
    } }
}

/** Opens the system print dialog, which also offers "Save as PDF". Keeps the page alive until the dialog has it. */
private class Printer(private val act: Activity) {
    private var page: WebView? = null
    fun print(name: String, html: String) {
        val pm = act.getSystemService(PrintManager::class.java) ?: return Toast.makeText(act, "الطباعة غير متاحة على هذا الجهاز", Toast.LENGTH_LONG).show()
        page = web(act).apply {
            webViewClient = object : WebViewClient() {
                override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean {
                    v.destroy(); page = null
                    Toast.makeText(act, "تعذّر تجهيز الطباعة. أعد المحاولة.", Toast.LENGTH_LONG).show()
                    return true
                }
            }
            webChromeClient = object : WebChromeClient() {
                private var sent = false
                // The page names itself "ready" once its fonts and equations are in place.
                override fun onReceivedTitle(v: WebView, title: String?) {
                    if (title != "ready" || sent) return
                    sent = true
                    pm.print(name, v.createPrintDocumentAdapter(name), PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
                }
            }
            loadDataWithBaseURL(HOME, html, "text/html", "utf-8", null)
        }
    }
}

@Composable
fun PaperScreen(vm: NebrasVm) {
    val p = vm.paper ?: return
    val act = LocalContext.current as Activity
    val scope = rememberCoroutineScope()
    val printer = remember { Printer(act) }
    var open by remember { mutableStateOf<String?>(null) }
    var missing by remember { mutableStateOf<Issue?>(null) }
    var original by remember { mutableStateOf(false) }
    var ask by rememberSaveable { mutableStateOf("") }
    val html by produceState<String?>(null, p, original) {
        value = withContext(Dispatchers.Default) {
            if (original) p.pages.joinToString("", "<meta name=viewport content='width=900'><body style='margin:0;background:#08262B'>") {
                "<img style='width:100%;margin-bottom:12px' src='data:image/jpeg;base64,${Base64.encodeToString(vm.store.image(it).readBytes(), Base64.NO_WRAP)}'>"
            } else paperHtml(p.doc, p.look, p.issues, true, figures(vm.store, p))
        }
    }

    Column(Modifier.fillMaxSize().background(Ink.Deep).safeDrawingPadding()) {
        TopBar(p.title, vm::back) {
            if (vm.past.isNotEmpty()) IconBtn(Icons.Undo, "تراجع", vm::undo)
            Chip(if (original) "المطبوع" else "الورقة", original) { original = !original }
        }
        Remarks(p) { if (!vm.revising) { if (it.path.isEmpty()) missing = it else { original = false; open = it.path } } }
        Sheet(html, { if (!original && !vm.revising) open = it }, Modifier.weight(1f).fillMaxWidth())
        Column(Modifier.background(Ink.Panel).padding(horizontal = 12.dp, vertical = 10.dp), Arrangement.spacedBy(10.dp)) {
            val l = p.look
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                PaperStyle.entries.forEachIndexed { i, s -> Chip(s.label, l.style == i) { vm.restyle(l.copy(style = i)) } }
                Chip("أ−", false, "تصغير الخط") { vm.restyle(l.copy(size = (l.size - 1).coerceAtLeast(9))) }
                Chip("أ+", false, "تكبير الخط") { vm.restyle(l.copy(size = (l.size + 1).coerceAtMost(22))) }
                Chip("عمودان", l.columns == 2) { vm.restyle(l.copy(columns = 3 - l.columns)) }
                Chip("أسطر الإجابة", l.lines) { vm.restyle(l.copy(lines = !l.lines)) }
            }
            vm.paperError?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Ink.Clay, style = MaterialTheme.typography.bodyMedium) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Ink.Deep).heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 12.dp), Alignment.CenterStart) {
                    if (ask.isEmpty()) Text(if (vm.revising) "أعدّل الامتحان…" else "اطلب تعديلًا: اصنع نموذج ب", color = Ink.Mist, style = MaterialTheme.typography.bodyMedium)
                    BasicTextField(ask, { ask = it }, Modifier.fillMaxWidth(), enabled = !vm.revising, maxLines = 3,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = Ink.Cream), cursorBrush = SolidColor(Ink.Saffron))
                }
                when {
                    vm.revising -> IconBtn(Icons.Stop, "إيقاف", vm::cancelEdit, tint = Ink.Deep, fill = Ink.Clay, size = 52.dp)
                    ask.isNotBlank() -> IconBtn(Icons.Send, "نفّذ التعديل", { vm.revise(ask); ask = "" }, tint = Ink.Deep, fill = Ink.Saffron, size = 52.dp)
                    else -> Pill("طباعة", {
                        scope.launch {
                            val h = withContext(Dispatchers.Default) { paperHtml(p.doc, p.look, emptyList(), false, figures(vm.store, p)) }
                            printer.print(p.title.take(60), h)
                        }
                    }, icon = Icons.Print)
                }
            }
        }
    }
    open?.let { path -> Editor(vm, p, path) { open = null } }
    missing?.let { i ->
        AlertDialog({ missing = null }, title = { Text("نص ناقص") }, text = { Text(i.note + "\n\n" + i.fix, Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodyLarge) },
            confirmButton = { TextButton({ vm.dismiss(i); vm.revise("أضف هذا النص الناقص في مكانه.\nالنص: ${i.fix}\nالمكان: ${i.note}"); missing = null }) { Text("أضفه إلى الامتحان") } },
            dismissButton = { TextButton({ vm.dismiss(i); missing = null }) { Text("تجاهله") } })
    }
}

/** What the second look turned up. Each remark opens the text it is about. */
@Composable
private fun Remarks(p: Paper, open: (Issue) -> Unit) = AnimatedVisibility(p.issues.isNotEmpty() || !p.reviewed) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        if (!p.reviewed) Text("لم تكتمل المراجعة الآلية. قارن النص بالورقة قبل الطباعة.", Modifier.padding(8.dp), color = Ink.Clay, style = MaterialTheme.typography.bodyMedium)
        p.issues.forEach { i ->
            val (label, tint) = when (i.flag) {
                Flag.Misread -> "تصويب" to Ink.Saffron
                Flag.Unclear -> "خط غير واضح" to Ink.Saffron
                Flag.Slip -> "سهو محتمل" to Ink.Clay
                Flag.Missing -> "نص ناقص" to Ink.Clay
            }
            Column(Modifier.size(230.dp, 104.dp).press { open(i) }.clip(RoundedCornerShape(14.dp)).background(Ink.Panel).border(1.dp, tint.copy(alpha = .6f), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text(label, color = tint, style = MaterialTheme.typography.labelMedium)
                Text(if (i.path.isEmpty()) "${i.note}: ${i.fix}" else i.note, maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Editor(vm: NebrasVm, p: Paper, path: String, close: () -> Unit) {
    val item = Doc.itemOf(path)
    fun act(f: (JSONObject) -> JSONObject) { vm.restructure(f); close() }
    if ("/figures/" in path) {
        if (Doc.node(p.doc, path) == null) return close()
        return AlertDialog(close, title = { Text("الرسم") }, confirmButton = { TextButton(close) { Text("تم") } }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("مقصوص من صورة ورقتك. إن قُصّ جزء منه فوسّع الإطار.", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("وسّع", { vm.restructure { Doc.growFigure(it, path, .08) } }, fill = Ink.Raised, ink = Ink.Cream)
                    Pill("ضيّق", { vm.restructure { Doc.growFigure(it, path, -.08) } }, fill = Ink.Raised, ink = Ink.Cream)
                }
                TextButton({ act { Doc.removeFigure(it, path) } }) { Text("احذف الرسم", color = Ink.Clay) }
            }
        })
    }
    val now = Doc.text(p.doc, path) ?: return close()
    var text by remember(path) { mutableStateOf(now) }
    val issue = p.issues.firstOrNull { it.path == path }
    AlertDialog(
        close, title = { Text("تعديل النص") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), textStyle = MaterialTheme.typography.bodyLarge, shape = RoundedCornerShape(14.dp), maxLines = 7)
                if ('$' in text) Text("ما بين علامتي $ معادلة رياضية.", style = MaterialTheme.typography.labelMedium, color = Ink.Mist)
                issue?.let { i ->
                    Text(i.note, color = Ink.Saffron, style = MaterialTheme.typography.bodyMedium)
                    if (i.fix != now) {
                        Text("المقترح: ${i.fix}", style = MaterialTheme.typography.bodyMedium)
                        Pill("اعتمد المقترح", { vm.setText(path, i.fix); close() }, Modifier.fillMaxWidth(), Icons.Check)
                    }
                    TextButton({ vm.dismiss(i); close() }) { Text("النص الحالي صحيح") }
                }
                if (item != null) Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    Chip("سؤال بعده", false) { act { Doc.addAfter(it, item) } }
                    Chip("أعلى", false, "انقل السؤال إلى أعلى") { act { Doc.moveItem(it, item, -1) } }
                    Chip("أسفل", false, "انقل السؤال إلى أسفل") { act { Doc.moveItem(it, item, 1) } }
                    Chip("حذف السؤال", false) { act { Doc.removeItem(it, item) } }
                }
            }
        },
        confirmButton = { TextButton({ if (text != now) vm.setText(path, text); close() }) { Text("حفظ") } },
        dismissButton = { TextButton(close) { Text("إلغاء") } },
    )
}

@Composable
private fun Chip(t: String, on: Boolean, label: String? = null, click: () -> Unit) = Box(
    Modifier.semantics { selected = on }.press(label = label, role = Role.Button, onClick = click).clip(RoundedCornerShape(14.dp))
        .background(if (on) Ink.Saffron else Ink.Raised).heightIn(min = 48.dp).padding(horizontal = 14.dp), Alignment.Center,
) { Text(t, color = if (on) Ink.Deep else Ink.Cream, style = MaterialTheme.typography.bodyMedium) }
