package com.waraqati.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.waraqati.app.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import com.waraqati.app.core.Exam
import com.waraqati.app.core.ExamParser
import com.waraqati.app.core.Look
import com.waraqati.app.core.Style
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(state: AppState, back: () -> Unit) {
    var pin by remember { mutableStateOf<Boolean?>(null) }   // true: choose a new code, false: prove the old one first
    var then by remember { mutableStateOf({}) }
    pin?.let { create -> PinScreen(state.lock, create, if (create) "اختر رمزًا من 4 أرقام" else "اكتب رمزك الحالي", back = { pin = null }) { if (create) pin = null else then() }; return }
    var admin by remember { mutableStateOf(false) }; var taps by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Row(Modifier.padding(end = 20.dp, start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "رجوع") }
            Text("الإعدادات", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("شكل الامتحان", style = MaterialTheme.typography.titleMedium)
            var school by remember { mutableStateOf(state.style.school) }
            OutlinedTextField(school, { school = it; state.restyle(state.style.copy(school = it)) }, Modifier.fillMaxWidth(), label = { Text("بيانات المدرسة (سطر لكل بيان)") }, placeholder = { Text("وزارة التربية والتعليم\nمدرسة ...") }, minLines = 2)
            StyleControls(state)
            Text("الحماية", style = MaterialTheme.typography.titleMedium)
            Toggle("رمز من 4 أرقام عند فتح التطبيق", state.lock.hasPin) { on -> if (on) pin = true else { then = { state.lock.removePin(); pin = null }; pin = false } }
            if (state.lock.hasPin) OutlinedButton({ then = { pin = true }; pin = false }) { Text("تغيير الرمز") }
            Spacer(Modifier.height(8.dp))
            Text("ورقتي ${BuildConfig.VERSION_NAME}", Modifier.align(Alignment.CenterHorizontally).clickable(null, null) { if (++taps >= 7) { taps = 0; admin = true } }.padding(12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (admin) AdminDialog(state) { admin = false }
}

@Composable
fun StyleControls(state: AppState) {
    val s = state.style
    Column {
        LookPicker(state)
        Toggle("أرقام عربية (١٢٣)", s.easternDigits) { state.restyle(s.copy(easternDigits = it)) }
        Toggle("إطار حول الصفحة", s.frame) { state.restyle(s.copy(frame = it)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("حجم الخط", Modifier.weight(1f))
            IconButton({ state.restyle(s.copy(fontSize = s.fontSize - 1)) }, enabled = s.fontSize > Style.SIZES.first) { Icon(Icons.Rounded.Remove, "تصغير") }
            Text("${s.fontSize}", style = MaterialTheme.typography.titleMedium)
            IconButton({ state.restyle(s.copy(fontSize = s.fontSize + 1)) }, enabled = s.fontSize < Style.SIZES.last) { Icon(Icons.Rounded.Add, "تكبير") }
        }
    }
}

private val SAMPLE by lazy { ExamParser.parse("بسم الله الرحمن الرحيم\nاختبار الرياضيات\nالصف: السابع\nالاسم: ........\nالسؤال الأول: اختر الإجابة الصحيحة: (5 درجات)\n1- ناتج ٣ × ٤ =\nأ- ٧ ب- ١٢ ج- ٩ د- ١\nالسؤال الثاني: أكمل الفراغ: (5 درجات)\n1- مجموع زوايا المثلث ........\n2- نصف العدد ٢٠ هو ........") }

/** Every look is shown on the exam itself, in the chosen colour. */
@Composable
fun LookPicker(state: AppState) {
    val s = state.style; val exam: Exam = state.exam ?: SAMPLE
    Text("ستايل الورقة", style = MaterialTheme.typography.titleSmall); Spacer(Modifier.height(8.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 6.dp, horizontal = 4.dp)) {
        items(Look.entries) { look ->
            val on = s.look == look; val z by animateFloatAsState(if (on) 1.05f else .95f, spring(.45f, 350f), label = "look"); val edge by animateColorAsState(if (on) Ink else Color(0xFFD5D9E3), label = "edge")
            val image by produceState<ImageBitmap?>(null, exam, s, look) { kotlinx.coroutines.delay(if (value == null) 0 else 350); value = withContext(Dispatchers.Default) { runCatching { state.renderer(exam, s.copy(look = look)).bitmap(0, 330).asImageBitmap() }.getOrNull() } }
            Column(Modifier.graphicsLayer { scaleX = z; scaleY = z }.press { state.restyle(state.style.copy(look = look)) }.semantics { selected = on }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(104.dp, 147.dp).clip(RoundedCornerShape(10.dp)).background(Color.White).border(if (on) 2.5.dp else 1.dp, edge, RoundedCornerShape(10.dp)).padding(3.dp)) { image?.let { Image(it, null, Modifier.fillMaxSize()) } }
                Text(look.label, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelLarge, color = if (on) Ink else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (s.look != Look.OFFICIAL) Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("اللون", Modifier.weight(1f))
        Style.COLORS.zip(listOf("كحلي", "أخضر", "عنابي", "بنفسجي", "برتقالي", "أسود")).forEach { (c, name) -> val on = s.color == c; val z by animateFloatAsState(if (on) 1f else .74f, spring(.4f, 400f), label = "color")
            Box(Modifier.press { state.restyle(state.style.copy(color = c)) }.size(40.dp).semantics { contentDescription = name; selected = on }, Alignment.Center) { Box(Modifier.size(34.dp).graphicsLayer { scaleX = z; scaleY = z }.background(Color(c or 0xFF000000.toInt()), CircleShape)); if (on) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = Color.White) } }
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, set: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().clickable { set(!on) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) { Text(label, Modifier.weight(1f)); Switch(on, set) }

/** Reached by tapping the version seven times. The stored key can be replaced or removed, never shown. */
@Composable
private fun AdminDialog(state: AppState, close: () -> Unit) {
    var key by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(if (state.vault.saved) "يوجد مفتاح محفوظ ومشفّر على هذا الجوال." else if (state.vault.available) "يُستخدم المفتاح المدمج في التطبيق." else "لا يوجد مفتاح. القراءة متوقفة.") }
    AlertDialog(close, title = { Text("إدارة الاتصال") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(status)
            OutlinedTextField(key, { key = it }, label = { Text("مفتاح جديد") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
        }
    }, confirmButton = { TextButton({ state.vault.save(key); key = ""; state.keyChanged(); status = "حُفظ المفتاح مشفّرًا." }, enabled = key.trim().length > 20) { Text("حفظ") } },
        dismissButton = { Row { if (state.vault.saved) TextButton({ state.vault.clear(); state.keyChanged(); status = "حُذف المفتاح المحفوظ." }) { Text("حذف المحفوظ") }; TextButton(close) { Text("إغلاق") } } })
}
