package app.nebras.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.nebras.BuildConfig
import app.nebras.NebrasVm
import app.nebras.Screen
import app.nebras.ai.ClaudeProblem
import app.nebras.data.Depth
import app.nebras.data.PinCheck
import kotlinx.coroutines.launch

@Composable
private fun Page(title: String, back: () -> Unit, content: @Composable () -> Unit) = Column(Modifier.fillMaxSize().background(Ink.Deep).safeDrawingPadding()) {
    TopBar(title, back)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), Arrangement.spacedBy(14.dp)) { content() }
}

@Composable
private fun Option(title: String, hint: String, on: Boolean, pick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (on) Ink.Raised else Ink.Panel).clickable(role = Role.RadioButton, onClick = pick).padding(horizontal = 8.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    RadioButton(on, null, Modifier.padding(12.dp))
    Column { Text(title, style = MaterialTheme.typography.titleMedium); Text(hint, style = MaterialTheme.typography.bodyMedium, color = Ink.Mist) }
}

@Composable
fun SettingsScreen(vm: NebrasVm) {
    var depth by remember { mutableStateOf(vm.vault.depth) }
    var wipe by remember { mutableStateOf(false) }
    var taps by remember { mutableIntStateOf(0) }
    Page("الإعدادات", vm::back) {
        Text("عمق التفكير في المحادثة", style = MaterialTheme.typography.titleMedium, color = Ink.Mist)
        Depth.entries.reversed().forEach { d -> Option(d.label, d.hint, d == depth) { depth = d; vm.vault.depth = d } }
        Text("الأمان", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium, color = Ink.Mist)
        Pill("تغيير الرمز", { vm.go(Screen.ChangePin) }, Modifier.fillMaxWidth(), fill = Ink.Panel, ink = Ink.Cream)
        Pill("حذف كل البيانات", { wipe = true }, Modifier.fillMaxWidth(), fill = Ink.Panel, ink = Ink.Clay)
        Text("قد يخطئ نبراس أحيانًا رغم المراجعة. تحقّق من المعلومات المهمة.", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyMedium, color = Ink.Mist)
        // Seven taps open the owner screen; nothing here hints at it.
        Text("الإصدار ${BuildConfig.VERSION_NAME}", Modifier.heightIn(min = 48.dp).clickable(remember { MutableInteractionSource() }, null) {
            if (++taps >= 7) { taps = 0; vm.go(Screen.Owner) }
        }.padding(vertical = 14.dp), style = MaterialTheme.typography.labelMedium, color = Ink.Mist)
    }
    if (wipe) AlertDialog(
        onDismissRequest = { wipe = false },
        title = { Text("حذف كل البيانات؟") },
        text = { Text("ستُحذف المحادثات والامتحانات والرمز من هذا الجهاز نهائيًا.") },
        confirmButton = { TextButton({ wipe = false; vm.wipeAll() }) { Text("احذف الكل", color = Ink.Clay) } },
        dismissButton = { TextButton({ wipe = false }) { Text("إلغاء") } },
    )
}

@Composable
fun ChangePinScreen(vm: NebrasVm) {
    var known by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(Ink.Deep).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        TopBar("تغيير الرمز", vm::back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
            if (known) NewPin("اختر الرمز الجديد", "ستة أرقام") { vm.changePin(it); vm.back() }
            else PinPad("أدخل رمزك الحالي", note, note != null, true) { pin ->
                when (val r = vm.check(pin)) {
                    PinCheck.Ok -> { known = true; true }
                    is PinCheck.Wrong -> { note = "الرمز غير صحيح"; false }
                    is PinCheck.Locked -> { note = "محاولات كثيرة. انتظر ${r.seconds} ثانية"; false }
                }
            }
        }
    }
}

/** For whoever publishes the app. It can replace or test the key, and never displays any part of it. */
@Composable
fun OwnerScreen(vm: NebrasVm) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var good by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(vm.vault.usesCustomKey) }
    var entry by remember { mutableStateOf("") }
    var model by remember { mutableStateOf(vm.vault.model) }
    Page("لوحة المالك", vm::back) {
        Text(when { custom -> "المفتاح: مخصّص لهذا الجهاز"; vm.vault.hasKey -> "المفتاح: المضمّن في التطبيق"; else -> "لا يوجد مفتاح" }, style = MaterialTheme.typography.titleMedium)
        Pill(if (busy) "يجري الفحص…" else "افحص الاتصال", {
            busy = true; status = null
            scope.launch {
                vm.ping().onSuccess { good = true; status = "الاتصال سليم. النموذج: $it" }
                    .onFailure { good = false; status = (it as? ClaudeProblem)?.owner ?: it.toString() }
                busy = false
            }
        }, Modifier.fillMaxWidth(), enabled = !busy)
        status?.let {
            Text(it, Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ink.Panel).padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
                color = if (good) Ink.Saffron else Ink.Clay, style = MaterialTheme.typography.bodyMedium)
        }
        Text("استبدال المفتاح", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium, color = Ink.Mist)
        OutlinedTextField(entry, { entry = it }, Modifier.fillMaxWidth(), label = { Text("مفتاح Claude API جديد") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), shape = RoundedCornerShape(16.dp))
        Pill("احفظ المفتاح", { vm.vault.replaceKey(entry); entry = ""; custom = true; status = null }, Modifier.fillMaxWidth(), enabled = entry.trim().startsWith("sk-ant-"), fill = Ink.Raised, ink = Ink.Cream)
        if (custom) TextButton({ vm.vault.restoreBuiltInKey(); custom = false; status = null }) { Text("العودة إلى المفتاح المضمّن", color = Ink.Mist) }
        Text("النموذج", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium, color = Ink.Mist)
        listOf(Triple("claude-opus-5-6", "Claude Opus 5.6", "الأدق، وهو الافتراضي"), Triple("claude-sonnet-5-6", "Claude Sonnet 5.6", "نصف تكلفة Opus")).forEach { (id, n, h) ->
            Option(n, h, model == id) { model = id; vm.vault.model = id }
        }
    }
}
