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
import com.waraqati.app.core.Style

@Composable
fun SettingsScreen(state: AppState, back: () -> Unit) {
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
