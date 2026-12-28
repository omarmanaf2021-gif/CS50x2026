package app.nebras.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebras.NebrasVm
import app.nebras.Screen
import app.nebras.data.Chat
import app.nebras.data.Exam
import java.time.LocalTime

@Composable
fun HomeScreen(vm: NebrasVm) {
    var doomed by remember { mutableStateOf<Any?>(null) }
    val t by clock(62.83f)
    Box(Modifier.fillMaxSize().background(Ink.Deep)) {
        TileWall({ 1f }, { t }, strength = .35f)
        val inset = WindowInsets.safeDrawing.asPaddingValues()
        LazyColumn(
            Modifier.fillMaxSize().padding(screenPad),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = inset.calculateTopPadding() + 8.dp, bottom = inset.calculateBottomPadding() + 28.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Row(Modifier, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        Rosette({ 1f }, Modifier.size(38.dp), fill = { 1f })
                        Text("نبراس", style = MaterialTheme.typography.headlineSmall)
                    }
                    IconBtn(Icons.Gear, "الإعدادات", { vm.go(Screen.Settings) })
                }
                Text(greeting(), Modifier.padding(top = 26.dp), style = MaterialTheme.typography.headlineLarge.copy(fontSize = 34.sp, lineHeight = 48.sp))
                Row(
                    Modifier.padding(top = 16.dp).fillMaxWidth().press { vm.openChat(null) }.clip(RoundedCornerShape(22.dp))
                        .background(Ink.Cream).height(68.dp).padding(start = 20.dp, end = 10.dp),
                    Arrangement.SpaceBetween, Alignment.CenterVertically,
                ) {
                    Text("اسأل نبراس…", style = MaterialTheme.typography.bodyLarge, color = Ink.Deep.copy(alpha = .72f))
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(Ink.Saffron), Alignment.Center) { Icon(Icons.Send, null, tint = Ink.Deep) }
                }
                ExamDoor(vm)
            }
            if (vm.exams.isNotEmpty()) {
                item { Heading("امتحاناتك") }
                items(vm.exams.take(12), key = { "e" + it.id }) { e -> ExamRow(e, { vm.openExam(e) }, { doomed = e }, Modifier.animateItem()) }
            }
            if (vm.chats.isNotEmpty()) {
                item { Heading("محادثاتك") }
                items(vm.chats, key = { "c" + it.id }) { c -> ChatRow(c, { vm.openChat(c) }, { doomed = c }, Modifier.animateItem()) }
            }
        }
    }
    doomed?.let { d ->
        AlertDialog(
            onDismissRequest = { doomed = null },
            title = { Text(if (d is Chat) "حذف المحادثة؟" else "حذف الامتحان؟") },
            text = { Text("«${if (d is Chat) d.title else (d as Exam).title}» سيُحذف نهائيًا من هذا الجهاز.") },
            confirmButton = { TextButton({ if (d is Chat) vm.delete(d) else vm.delete(d as Exam); doomed = null }) { Text("حذف", color = Ink.Clay) } },
            dismissButton = { TextButton({ doomed = null }) { Text("إلغاء") } },
        )
    }
}

private fun greeting() = when (LocalTime.now().hour) {
    in 4..11 -> "صباح الخير"
    else -> "مساء الخير"
}

/** Wears the look of the next exam, so this card is different after every one. */
@Composable
private fun ExamDoor(vm: NebrasVm) {
    val w = World.entries[vm.nextWorld]
    Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(172.dp).press { vm.go(Screen.ExamSetup) }.clip(RoundedCornerShape(22.dp))) {
        WorldScene(w, seed = 7)
        Column(Modifier.fillMaxSize().padding(20.dp)) {
            Text("امتحان جديد", style = MaterialTheme.typography.headlineLarge.copy(fontFamily = w.font, fontSize = 32.sp, lineHeight = 48.sp), color = w.ink)
            Text(if (vm.examStep != null) "امتحانك قيد الإعداد…" else "طابع هذه المرة: ${w.label}", style = MaterialTheme.typography.labelLarge, color = w.ink)
        }
    }
}

@Composable
private fun Heading(t: String) = Text(t, Modifier.padding(top = 30.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium, color = Ink.Mist)

@Composable
private fun ChatRow(c: Chat, open: () -> Unit, del: () -> Unit, m: Modifier) = Row(
    m.padding(vertical = 4.dp).fillMaxWidth().press(onClick = open).clip(RoundedCornerShape(16.dp)).background(Ink.Panel).padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
        Text(c.msgs.lastOrNull { !it.error }?.text?.replace(Regex("[#*`>|\\s]+"), " ")?.trim().orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium, color = Ink.Mist)
    }
    IconBtn(Icons.Trash, "حذف المحادثة ${c.title}", del, tint = Ink.Mist)
}

@Composable
private fun ExamRow(e: Exam, open: () -> Unit, del: () -> Unit, m: Modifier) {
    val w = World.entries[e.world]
    Row(
        m.padding(vertical = 4.dp).fillMaxWidth().press(onClick = open).clip(RoundedCornerShape(16.dp)).background(Ink.Panel).padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(50.dp).clip(RoundedCornerShape(12.dp)).background(w.ground).border(1.dp, w.ink.copy(alpha = .3f), RoundedCornerShape(12.dp)), Alignment.Center) {
            Text(if (e.done) "${e.score}" else "…", color = w.ink, fontFamily = w.font, fontSize = 22.sp)
        }
        Column(Modifier.weight(1f)) {
            Text(e.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            Text(if (e.done) "${e.score} من ${e.questions.size}" else "أكمل من السؤال ${(e.picks.size + 1).coerceAtMost(e.questions.size)}", style = MaterialTheme.typography.bodyMedium, color = Ink.Mist)
        }
        IconBtn(Icons.Trash, "حذف الامتحان ${e.title}", del, tint = Ink.Mist)
    }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, ink: androidx.compose.ui.graphics.Color = Ink.Cream, trailing: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(Icons.Back, "رجوع", onBack, tint = ink)
        Text(title, Modifier.weight(1f).padding(horizontal = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium, color = ink)
        trailing()
    }
