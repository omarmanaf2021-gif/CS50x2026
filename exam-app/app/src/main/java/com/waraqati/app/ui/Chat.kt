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
import androidx.compose.material.icons.rounded.Stop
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

/** The teacher asks in words, Claude changes the exam. */
@Composable
fun ChatTab(state: AppState, showExam: () -> Unit) {
    state.chatBlocked?.let { why -> Text(why, Modifier.padding(24.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    val list = rememberLazyListState(); val live = state.answering
    val count = state.chat.size + (if (live != null) 1 else 0) + (if (state.chatError != null) 1 else 0)
    LaunchedEffect(count, live?.length?.div(60)) { if (count > 0) list.animateScrollToItem(count - 1, Int.MAX_VALUE / 2) }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (count == 0) {
                item { Text("اطلب أي تعديل بكلامك، وسيغيّره Claude في الامتحان مباشرة. يمكنك التراجع عن آخر تعديل.", style = MaterialTheme.typography.bodyLarge) }
                items(IDEAS) { idea -> Text(idea, Modifier.enter(IDEAS.indexOf(idea)).press { state.ask(idea) }.clip(RoundedCornerShape(14.dp)).background(Color.White).fillMaxWidth().padding(14.dp), color = Ink) }
                item { Text("يُرسل نص الامتحان إلى Claude عبر الإنترنت، ولا تُرسل الرسومات.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(state.chat) { l -> Bubble(l.mine) { Reply(state, l, showExam) } }
            if (live != null) item { Bubble(false) { if (live.isEmpty()) Thinking() else Text(live) } }
            state.chatError?.let { e -> item { Text(e, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Amber) } }
        }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
            OutlinedTextField(state.draft, { state.draft = it }, Modifier.weight(1f), placeholder = { Text("مثال: احذف الفقرة الثالثة") }, maxLines = 5, shape = RoundedCornerShape(20.dp))
            Spacer(Modifier.width(8.dp))
            if (live != null) FilledIconButton(state::stopAnswer, Modifier.size(52.dp)) { Icon(Icons.Rounded.Stop, "إيقاف") }
            else FilledIconButton({ state.ask(state.draft) }, Modifier.size(52.dp), enabled = state.draft.isNotBlank()) { Icon(Icons.AutoMirrored.Rounded.Send, "إرسال") }
        }
    }
}

@Composable
private fun Reply(state: AppState, l: ChatLine, showExam: () -> Unit) {
    if (l.text.isNotEmpty()) Text(l.text)
    l.note?.let { Text(it, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, color = Amber) }
    if (l.after != null) Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(showExam) { Text("شاهد الامتحان") }
        if (state.canUndo(l)) TextButton({ state.undo(l) }) { Icon(Icons.AutoMirrored.Rounded.Undo, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("تراجع") }
        else if (l.before === state.exam) Text("تم التراجع", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The teacher's messages sit on the leading side, Claude's on the other; each slides in once. */
@Composable
private fun Bubble(mine: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Row(Modifier.enter(0).fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.Start else Arrangement.End) {
        CompositionLocalProvider(LocalContentColor provides if (mine) Color.White else MaterialTheme.colorScheme.onSurface) {
            Column(Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(18.dp, 18.dp, if (mine) 18.dp else 4.dp, if (mine) 4.dp else 18.dp)).background(if (mine) Ink else Color.White).animateContentSize().padding(horizontal = 14.dp, vertical = 10.dp), content = content)
        }
    }
}

/** Three dots that take turns rising while Claude thinks. */
@Composable
private fun Thinking() {
    val t by rememberInfiniteTransition(label = "dots").animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "t")
    Canvas(Modifier.size(42.dp, 18.dp).semantics { contentDescription = "Claude يفكّر" }) {
        for (i in 0..2) { val p = ((t - i * .16f + 1) % 1f); val up = if (p < .4f) kotlin.math.sin(p / .4f * Math.PI).toFloat() else 0f
            drawCircle(Ink.copy(alpha = .45f + .55f * up), 3.5.dp.toPx(), Offset(size.width * (.15f + .35f * i), size.height * (.65f - .35f * up))) }
    }
}
