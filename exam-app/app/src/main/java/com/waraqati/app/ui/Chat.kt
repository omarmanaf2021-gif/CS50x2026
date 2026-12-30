package com.waraqati.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import com.waraqati.app.online.Attachment
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.waraqati.app.AppState
import com.waraqati.app.ChatLine

private val IDEAS = listOf("راجع الامتحان وأخبرني بالأخطاء دون تعديل", "صحّح الأخطاء الإملائية", "اعمل نموذج ب: غيّر ترتيب الفقرات والخيارات", "أضف سؤال صح أو خطأ من خمس عبارات")

/** The teacher asks in words and with files, the assistant changes the exam. */
@Composable
fun ChatTab(state: AppState, showExam: () -> Unit) {
    state.chatBlocked?.let { why -> Text(why, Modifier.padding(24.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    val list = rememberLazyListState(); val live = state.answering
    val count = state.chat.size + (if (live != null) 1 else 0) + (if (state.chatError != null) 1 else 0)
    LaunchedEffect(count, live?.length?.div(60)) { if (count > 0) list.animateScrollToItem(count - 1, Int.MAX_VALUE / 2) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { state.attach(it) }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (count == 0) {
                item { Text("اطلب أي تعديل بكلامك، وسيغيّره المساعد في الامتحان مباشرة ويعرض لك ما تغيّر. يمكنك إرفاق صورة أو ملف، والتراجع عن آخر تعديل.", style = MaterialTheme.typography.bodyLarge) }
                items(IDEAS) { idea -> Text(idea, Modifier.enter(IDEAS.indexOf(idea)).press { state.ask(idea) }.clip(RoundedCornerShape(14.dp)).background(Color.White).fillMaxWidth().padding(14.dp), color = Ink) }
                item { Text("يُرسل نص الامتحان وما ترفقه إلى خدمة ذكاء اصطناعي عبر الإنترنت، ولا تُرسل رسومات الامتحان.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(state.chat) { l -> Bubble(l.mine) { Reply(state, l, showExam) } }
            if (live != null) item { Bubble(false) { if (live.isEmpty()) Thinking() else Text(live) } }
            state.chatError?.let { e -> item { Text(e, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Amber) } }
        }
        if (state.attached.isNotEmpty() || state.attaching) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            state.attached.forEach { a -> FileChip(a, Color.White, MaterialTheme.colorScheme.onSurface) { state.detach(a) } }
            if (state.attaching) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
        }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
            IconButton({ state.lock.errand(); runCatching { pick.launch(Attachment.TYPES) } }, Modifier.size(52.dp), enabled = live == null && !state.attaching) { Icon(Icons.Rounded.AttachFile, "إرفاق ملف", tint = Ink) }
            OutlinedTextField(state.draft, { state.draft = it }, Modifier.weight(1f), placeholder = { Text("مثال: احذف الفقرة الثالثة") }, maxLines = 5, shape = RoundedCornerShape(20.dp))
            Spacer(Modifier.width(8.dp))
            if (live != null) FilledIconButton(state::stopAnswer, Modifier.size(52.dp)) { Icon(Icons.Rounded.Stop, "إيقاف") }
            else FilledIconButton({ state.ask(state.draft) }, Modifier.size(52.dp), enabled = state.draft.isNotBlank() && !state.attaching) { Icon(Icons.AutoMirrored.Rounded.Send, "إرسال") }
        }
    }
}

@Composable
private fun Reply(state: AppState, l: ChatLine, showExam: () -> Unit) {
    l.files.forEach { FileChip(it, Color(0x33FFFFFF), Color.White) ; Spacer(Modifier.height(6.dp)) }
    if (l.text.isNotEmpty()) Text(l.text)
    if (l.changes.isNotEmpty()) Column(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Sheet).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        var all by remember { mutableStateOf(false) }
        Text("ما تغيّر", style = MaterialTheme.typography.labelLarge, color = Ink)
        l.changes.take(if (all) Int.MAX_VALUE else 4).forEach { c -> Column {
            c.from?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textDecoration = TextDecoration.LineThrough) }
            c.to?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Leaf) } } }
        if (!all && l.changes.size > 4) TextButton({ all = true }) { Text("عرض ${l.changes.size - 4} أخرى") }
    }
    l.note?.let { Text(it, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, color = Amber) }
    if (l.after != null) Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(showExam) { Text("شاهد الامتحان") }
        if (state.canUndo(l)) TextButton({ state.undo(l) }) { Icon(Icons.AutoMirrored.Rounded.Undo, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("تراجع") }
        else if (l.before === state.exam) Text("تم التراجع", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FileChip(a: Attachment, back: Color, ink: Color, remove: (() -> Unit)? = null) = Row(Modifier.enter(0).clip(RoundedCornerShape(12.dp)).background(back).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
    if (a.kind == Attachment.Kind.IMAGE) remember(a) { android.graphics.BitmapFactory.decodeByteArray(a.data, 0, a.data.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 })?.asImageBitmap() }?.let { Image(it, null, Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop) }
    else Icon(if (a.kind == Attachment.Kind.PDF) Icons.Rounded.PictureAsPdf else Icons.Rounded.Description, null, Modifier.size(30.dp), tint = ink)
    Text(a.name, Modifier.padding(horizontal = 8.dp).widthIn(max = 150.dp), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
    if (remove != null) IconButton(remove, Modifier.size(40.dp)) { Icon(Icons.Rounded.Close, "إزالة ${a.name}", Modifier.size(18.dp), tint = ink) }
}

/** The teacher's messages sit on the leading side, the assistant's on the other; each slides in once. */
@Composable
private fun Bubble(mine: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Row(Modifier.enter(0).fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.Start else Arrangement.End) {
        CompositionLocalProvider(LocalContentColor provides if (mine) Color.White else MaterialTheme.colorScheme.onSurface) {
            Column(Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(18.dp, 18.dp, if (mine) 18.dp else 4.dp, if (mine) 4.dp else 18.dp)).background(if (mine) Ink else Color.White).animateContentSize().padding(horizontal = 14.dp, vertical = 10.dp), content = content)
        }
    }
}

/** Three dots that take turns rising while it thinks. */
@Composable
private fun Thinking() {
    val t by rememberInfiniteTransition(label = "dots").animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "t")
    Canvas(Modifier.size(42.dp, 18.dp).semantics { contentDescription = "المساعد يفكّر" }) {
        for (i in 0..2) { val p = ((t - i * .16f + 1) % 1f); val up = if (p < .4f) kotlin.math.sin(p / .4f * Math.PI).toFloat() else 0f
            drawCircle(Ink.copy(alpha = .45f + .55f * up), 3.5.dp.toPx(), Offset(size.width * (.15f + .35f * i), size.height * (.65f - .35f * up))) }
    }
}
