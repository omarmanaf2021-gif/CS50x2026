package com.waraqati.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.waraqati.app.*
import com.waraqati.app.offline.ModelSpec
import com.waraqati.app.offline.format1

@Composable
fun SettingsScreen(state: AppState, back: () -> Unit) {
    val ctx = LocalContext.current
    var admin by remember { mutableStateOf(false) }; var taps by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Row(Modifier.padding(end = 20.dp, start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "رجوع") }
            Text("الإعدادات", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("القراءة بلا إنترنت", style = MaterialTheme.typography.titleMedium)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Text("القارئ السريع", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); Tick(Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text("جاهز", color = Leaf, style = MaterialTheme.typography.labelLarge) }
                Text("مدمج في التطبيق ولا يحتاج إلى تنزيل. يناسب كل الجوالات.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val big = ModelSpec.entries.filter { state.models.fits(it) || state.models.ready(it) }
            if (big.isNotEmpty()) {
            Text("لجوالك أيضًا نموذج أكبر اختياري، أدق وأبطأ. يُنزّل مرة واحدة عبر Wi‑Fi.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            big.forEach { ModelCard(state, it) }
            if (state.assetsVersion.let { state.models.active } != null) Toggle("استخدم النموذج الكبير", state.useBig, state::chooseBig)
            val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { if (it.isNotEmpty()) state.importModel(it) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ pick.launch(arrayOf("*/*")) }, enabled = state.work !is Work.Downloading) { Text("تركيب من ملفات") }
                state.assetsVersion.let { state.models.active }?.let { m ->
                    OutlinedButton({
                        val uris = ArrayList(m.parts.map { FileProvider.getUriForFile(ctx, ctx.packageName + ".files", state.models.file(it)) })
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND_MULTIPLE).setType("application/octet-stream").putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
                    }) { Text("إرسال لجوال آخر") }
                }
            }
            }
            HorizontalDivider()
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
            IconButton({ state.restyle(s.copy(fontSize = s.fontSize - 1)) }, enabled = s.fontSize > 11) { Icon(Icons.Rounded.Remove, "تصغير") }
            Text("${s.fontSize}", style = MaterialTheme.typography.titleMedium)
            IconButton({ state.restyle(s.copy(fontSize = s.fontSize + 1)) }, enabled = s.fontSize < 20) { Icon(Icons.Rounded.Add, "تكبير") }
        }
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, set: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().clickable { set(!on) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) { Text(label, Modifier.weight(1f)); Switch(on, set) }

@Composable
fun ModelCard(state: AppState, m: ModelSpec) {
    val w = state.work as? Work.Downloading
    val mine = w?.model == m
    val ready = state.assetsVersion.let { state.models.ready(m) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(m.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (ready) { Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp), tint = Leaf); Spacer(Modifier.width(4.dp)); Text("جاهز", color = Leaf, style = MaterialTheme.typography.labelLarge) }
            else if (m == state.models.recommended) Text("الأنسب لجوالك", color = Amber, style = MaterialTheme.typography.labelLarge)
        }
        Text(m.note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        when {
            mine -> {
                LinearProgressIndicator({ w!!.done.toFloat() / m.totalBytes }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), drawStopIndicator = {})
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (w!!.verifying) "التحقق من سلامة الملف…" else "${(w.done / 1e9).format1()} من ${(m.totalBytes / 1e9).format1()} جيجا", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(state::cancel) { Text("إيقاف مؤقت") }
                }
            }
            ready -> { var ask by remember { mutableStateOf(false) }
                TextButton({ ask = true }) { Text("حذف لتوفير ${(m.totalBytes / 1e9).format1()} جيجا") }
                if (ask) AlertDialog({ ask = false }, text = { Text("حذف ${m.title}؟ ستحتاج إلى تنزيله من جديد لاستخدامه.") }, confirmButton = { TextButton({ ask = false; state.deleteModel(m) }) { Text("حذف") } }, dismissButton = { TextButton({ ask = false }) { Text("إبقاء") } })
            }
            else -> Button({ state.download(m) }, enabled = w == null) { Icon(Icons.Rounded.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("تنزيل (${(m.totalBytes / 1e9).format1()} جيجا)") }
        }
    }
}

/** Reached by tapping the version seven times. The stored key can be replaced or removed, never shown. */
@Composable
private fun AdminDialog(state: AppState, close: () -> Unit) {
    var key by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(if (state.vault.saved) "يوجد مفتاح محفوظ ومشفّر على هذا الجوال." else if (state.vault.available) "يُستخدم المفتاح المدمج في التطبيق." else "لا يوجد مفتاح. القراءة عبر الإنترنت متوقفة.") }
    AlertDialog(close, title = { Text("إدارة الاتصال") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(status)
            OutlinedTextField(key, { key = it }, label = { Text("مفتاح جديد") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
        }
    }, confirmButton = { TextButton({ state.vault.save(key); key = ""; state.keyChanged(); status = "حُفظ المفتاح مشفّرًا." }, enabled = key.trim().length > 20) { Text("حفظ") } },
        dismissButton = { Row { if (state.vault.saved) TextButton({ state.vault.clear(); state.keyChanged(); status = "حُذف المفتاح المحفوظ." }) { Text("حذف المحفوظ") }; TextButton(close) { Text("إغلاق") } } })
}
