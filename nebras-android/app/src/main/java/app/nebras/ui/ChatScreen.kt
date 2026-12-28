package app.nebras.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nebras.NebrasVm
import app.nebras.Screen
import app.nebras.ai.Phase
import app.nebras.data.Msg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Starters = listOf(
    "اقترح خمسة أسئلة مقالية في درس سأخبرك به",
    "اكتب نموذج إجابة مختصرًا لسؤال سألصقه لك",
    "اشرح لي فكرة صعبة بمثال يناسب طلابي",
)

@Composable
fun ChatScreen(vm: NebrasVm) {
    val ctx = LocalContext.current
    val msgs = vm.chat?.msgs.orEmpty()
    val list = rememberLazyListState()
    val atEnd by remember { derivedStateOf { !list.canScrollForward } }
    var follow by remember { mutableStateOf(true) }
    // Follow the answer as it grows, unless the reader has scrolled up.
    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress) follow = false else if (atEnd) follow = true }
    LaunchedEffect(msgs.size, vm.phase == null) { follow = true }
    LaunchedEffect(msgs.size, vm.partial, vm.phase, follow) {
        val n = list.layoutInfo.totalItemsCount
        if (follow && n > 0) list.scrollToItem(n - 1, Int.MAX_VALUE / 2)
    }
    fun copy(s: String) {
        ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("نبراس", s))
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(ctx, "نُسخ", Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.fillMaxSize().background(Ink.Deep).safeDrawingPadding()) {
        TopBar(vm.chat?.title ?: "محادثة جديدة", { vm.back() }) {
            if (msgs.isNotEmpty()) IconBtn(Icons.Plus, "محادثة جديدة", { vm.openChat(null) })
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (msgs.isEmpty()) Empty { vm.send(it) }
            else LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(18.dp, 8.dp, 18.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                itemsIndexed(msgs, key = { _, m -> m.id }) { i, m ->
                    Bubble(vm, m, last = i == msgs.lastIndex && vm.phase == null, ::copy)
                }
                vm.phase?.let { p -> item("live") { Live(p, vm.partial, ::copy) } }
            }
        }
        Composer(vm)
    }
}

@Composable
private fun Empty(ask: (String) -> Unit) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState(), reverseScrolling = true).padding(24.dp), Arrangement.Bottom) {
    val draw = remember { Animatable(0f) }
    LaunchedEffect(Unit) { draw.animateTo(1f, androidx.compose.animation.core.tween(1600)) }
    Rosette({ draw.value }, Modifier.size(120.dp))
    Text("بماذا أساعدك؟", Modifier.padding(top = 18.dp, bottom = 14.dp), style = MaterialTheme.typography.headlineLarge)
    Starters.forEach { s ->
        Text(s, Modifier.padding(vertical = 5.dp).press { ask(s) }.clip(RoundedCornerShape(16.dp)).background(Ink.Panel).padding(horizontal = 16.dp, vertical = 13.dp),
            style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Bubble(vm: NebrasVm, m: Msg, last: Boolean, copy: (String) -> Unit) {
    val inn = remember { Animatable(if (last || m.mine) 0f else 1f) }
    LaunchedEffect(Unit) { inn.animateTo(1f, spring(dampingRatio = .75f, stiffness = 300f)) }
    val enter = Modifier.graphicsLayer { alpha = inn.value.coerceIn(0f, 1f); translationY = (1 - inn.value) * 40f }
    when {
        m.mine -> Row(Modifier.fillMaxWidth().then(enter), Arrangement.Start) {
            Column(Modifier.widthIn(max = 310.dp).clip(RoundedCornerShape(20.dp, 20.dp, 20.dp, 4.dp)).background(Ink.Cream)) {
                m.image?.let { Photo(vm, it, Modifier.fillMaxWidth().heightIn(max = 260.dp)) }
                if (m.text.isNotEmpty()) SelectionContainer { Text(m.text, Modifier.padding(horizontal = 16.dp, vertical = 11.dp), color = Ink.Deep, style = MaterialTheme.typography.bodyLarge) }
            }
        }
        m.error -> Column(Modifier.fillMaxWidth().then(enter).clip(RoundedCornerShape(16.dp)).background(Ink.Panel).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Text(m.text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Ink.Clay, style = MaterialTheme.typography.bodyLarge)
            if (last) Pill("أعد المحاولة", vm::retry, icon = Icons.Retry, fill = Ink.Raised, ink = Ink.Cream)
        }
        else -> Column(Modifier.fillMaxWidth()) {
            SelectionContainer { Markdown(m.text, copy) }
            if (m.sources.isNotEmpty()) Sources(m)
            Row {
                IconBtn(Icons.Copy, "نسخ الإجابة", { copy(m.text) }, tint = Ink.Mist)
                if (last) IconBtn(Icons.Retry, "إجابة أخرى", vm::retry, tint = Ink.Mist)
            }
        }
    }
}

@Composable
private fun Sources(m: Msg) {
    val uri = LocalUriHandler.current
    Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        m.sources.forEach { s ->
            Text(s.title, Modifier.widthIn(max = 210.dp).press { runCatching { uri.openUri(s.url) } }.clip(RoundedCornerShape(12.dp)).background(Ink.Panel)
                .padding(horizontal = 14.dp, vertical = 14.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, color = Ink.Saffron)
        }
    }
}

@Composable
private fun Live(p: Phase, text: String, copy: (String) -> Unit) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
    if (text.isNotEmpty()) Markdown(text, copy)
    val t by clock(3f)
    Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        // Draws itself, holds, then starts over.
        Rosette({ (t / 1.8f).coerceAtMost(1f) }, Modifier.size(34.dp), turn = { t / 3f * 90f })
        if (p != Phase.Writing) Text(p.label + "…", style = MaterialTheme.typography.bodyMedium, color = Ink.Mist)
    }
}

@Composable
fun Photo(vm: NebrasVm, name: String, modifier: Modifier) {
    val bmp by produceState<ImageBitmap?>(null, name) {
        value = withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(vm.store.image(name).path, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap()
        }
    }
    bmp?.let { Image(it, "صورة مرفقة", modifier, contentScale = ContentScale.Crop) }
}

@Composable
private fun Composer(vm: NebrasVm) {
    var text by rememberSaveable { mutableStateOf("") }
    var web by remember { mutableStateOf(vm.vault.web) }
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { it?.let(vm::attach) }
    val busy = vm.phase != null
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).clip(RoundedCornerShape(24.dp)).background(Ink.Panel).padding(6.dp)) {
        AnimatedVisibility(vm.photo != null) {
            vm.photo?.let {
                Box(Modifier.padding(6.dp)) {
                    Photo(vm, it, Modifier.size(84.dp).clip(RoundedCornerShape(14.dp)))
                    IconBtn(Icons.Cross, "إزالة الصورة", vm::detach, Modifier.align(Alignment.TopEnd), fill = Ink.Deep.copy(alpha = .7f), size = 40.dp)
                }
            }
        }
        BasicTextField(
            text, { text = it }, Modifier.fillMaxWidth().heightIn(max = 150.dp).padding(horizontal = 14.dp, vertical = 12.dp),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink.Cream), cursorBrush = SolidColor(Ink.Saffron), maxLines = 6,
            decorationBox = { inner -> Box { if (text.isEmpty()) Text("اكتب سؤالك", color = Ink.Mist, style = MaterialTheme.typography.bodyLarge); inner() } },
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Icons.Photo, "إرفاق صورة", { pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }, tint = Ink.Mist)
            Row(
                Modifier.semantics { stateDescription = if (web) "مفعّل" else "متوقف" }.press(role = androidx.compose.ui.semantics.Role.Switch) { web = !web; vm.vault.web = web }
                    .clip(RoundedCornerShape(14.dp)).background(if (web) Ink.Raised else Ink.Panel).heightIn(min = 48.dp).padding(horizontal = 14.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Icon(Icons.Globe, null, Modifier.size(18.dp), tint = if (web) Ink.Saffron else Ink.Mist)
                Text("بحث الويب", style = MaterialTheme.typography.labelMedium, color = if (web) Ink.Cream else Ink.Mist)
            }
            Box(Modifier.weight(1f))
            if (busy) IconBtn(Icons.Stop, "إيقاف", vm::stopChat, tint = Ink.Deep, fill = Ink.Clay)
            else IconBtn(Icons.Send, "إرسال", { vm.send(text); text = "" }, tint = Ink.Deep, fill = if (text.isBlank() && vm.photo == null) Ink.Line else Ink.Saffron,
                enabled = text.isNotBlank() || vm.photo != null)
        }
    }
}
