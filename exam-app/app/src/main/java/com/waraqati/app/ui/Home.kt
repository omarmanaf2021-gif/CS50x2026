package com.waraqati.app.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.waraqati.app.*
import com.waraqati.app.offline.format1
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun Root(state: AppState) {
    var settings by rememberSaveable { mutableStateOf(false) }
    val work = state.work
    val view = LocalView.current
    val busy = work is Work.Reading || work is Work.Downloading
    DisposableEffect(busy) { view.keepScreenOn = busy; onDispose { view.keepScreenOn = false } }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when {
            work is Work.Reading -> WorkingScreen(work, state::cancel)
            settings -> { BackHandler { settings = false }; SettingsScreen(state) { settings = false } }
            state.exam != null -> { BackHandler { state.close() }; ReviewScreen(state) }
            else -> HomeScreen(state) { settings = true }
        }
    }
    if (work is Work.Failed) AlertDialog(
        onDismissRequest = state::dismissError,
        icon = { Icon(Icons.Rounded.Info, null) },
        text = { Text(work.message, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
            if (work.offerOffline && state.models.active != null && state.pages.isNotEmpty()) Button({ state.dismissError(); state.choose(Engine.OFFLINE); state.convert() }) { Text("اقرأ بلا إنترنت") }
            else if (state.models.active == null && state.engine == Engine.OFFLINE) Button({ state.dismissError(); settings = true }) { Text("فتح الإعدادات") }
            else Button(state::dismissError) { Text("حسنًا") }
        },
        dismissButton = { TextButton(state::dismissError) { Text("إغلاق") } },
    )
}

@Composable
fun HomeScreen(state: AppState, openSettings: () -> Unit) {
    val ctx = LocalContext.current
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> pending?.let { if (ok) state.addPhoto(File(it)) }; pending = null }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(12)) { state.addUris(it) }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { state.convert() }
    fun shoot() { val f = state.newPhotoFile(); pending = f.path; runCatching { camera.launch(FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)) } }

    Scaffold(
        topBar = {
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).statusBarsPadding().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("ورقتي", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, color = Ink)
                IconButton(openSettings) { Icon(Icons.Rounded.Settings, "الإعدادات") }
            }
        },
        bottomBar = {
            if (state.pages.isNotEmpty()) Surface(color = Color.White, shadowElevation = 10.dp) {
                Button({
                    if (android.os.Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) notify.launch(android.Manifest.permission.POST_NOTIFICATIONS) else state.convert()
                }, Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(54.dp), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Rounded.AutoFixHigh, null); Spacer(Modifier.width(10.dp)); Text("حوّلها إلى امتحان مطبوع", style = MaterialTheme.typography.titleMedium)
                }
            }
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(20.dp, 8.dp, 20.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                if (state.pages.isEmpty()) Text("صوّر ورقة الامتحان المكتوبة بخط يدك، واستلمها مطبوعة ومنسّقة بصيغتي PDF و Word.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.pages.toList().forEachIndexed { i, f -> Thumb(f, i + 1) { state.removePhoto(f) } }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BigButton(Icons.Rounded.PhotoCamera, if (state.pages.isEmpty()) "صوّر الورقة" else "صفحة أخرى", true, Modifier.weight(1f), ::shoot)
                    BigButton(Icons.Rounded.PhotoLibrary, "من المعرض", false, Modifier.weight(1f)) { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                }
            }
            item { EnginePicker(state) }
            state.assetsVersion.let { if (state.engine == Engine.OFFLINE && state.models.active == null || state.work is Work.Downloading) item { ModelCard(state, state.models.recommended) } }
            if (state.saved.isNotEmpty()) {
                item { Text("امتحاناتك", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleMedium) }
                items(state.saved, key = { it.id }) { e ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White).clickable { state.open(e.id) }.padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Description, null, tint = Ink); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                            Text(SimpleDateFormat("d/M/yyyy", Locale.US).format(Date(e.time)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        var ask by remember { mutableStateOf(false) }
                        IconButton({ ask = true }) { Icon(Icons.Rounded.DeleteOutline, "حذف", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        if (ask) AlertDialog({ ask = false }, text = { Text("حذف «${e.title}» نهائيًا؟") }, confirmButton = { TextButton({ ask = false; state.remove(e.id) }) { Text("حذف") } }, dismissButton = { TextButton({ ask = false }) { Text("إبقاء") } })
                    }
                }
            }
        }
    }
}

@Composable
private fun BigButton(icon: ImageVector, label: String, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val fg = if (primary) Color.White else Ink
    Column(modifier.height(112.dp).clip(RoundedCornerShape(18.dp)).background(if (primary) Ink else Color.White).then(if (primary) Modifier else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))).clickable(onClick = onClick), Arrangement.Center, Alignment.CenterHorizontally) {
        Icon(icon, null, Modifier.size(34.dp), tint = fg); Spacer(Modifier.height(8.dp)); Text(label, color = fg, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Thumb(f: File, n: Int, remove: () -> Unit) {
    val bmp by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, f) {
        value = withContext(Dispatchers.IO) { runCatching { com.waraqati.app.offline.Photos.loadUpright(f, 500).asImageBitmap() }.getOrNull() }
    }
    Box(Modifier.size(118.dp, 156.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        bmp?.let { Image(it, "الصفحة $n", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Text("$n", Modifier.align(Alignment.BottomStart).padding(6.dp).background(Ink, RoundedCornerShape(8.dp)).padding(horizontal = 9.dp), color = Color.White, style = MaterialTheme.typography.labelMedium)
        FilledTonalIconButton(remove, Modifier.align(Alignment.TopEnd).size(40.dp).padding(4.dp)) { Icon(Icons.Rounded.Close, "إزالة الصفحة $n", Modifier.size(18.dp)) }
    }
}

@Composable
private fun EnginePicker(state: AppState) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(state.engine == Engine.OFFLINE, { state.choose(Engine.OFFLINE) }, SegmentedButtonDefaults.itemShape(0, 2), icon = { Icon(Icons.Rounded.PhoneAndroid, null, Modifier.size(18.dp)) }) { Text("بلا إنترنت") }
            SegmentedButton(state.engine == Engine.ONLINE, { state.choose(Engine.ONLINE) }, SegmentedButtonDefaults.itemShape(1, 2), icon = { Icon(Icons.Rounded.Cloud, null, Modifier.size(18.dp)) }) { Text("بالإنترنت (Claude)") }
        }
        Text(if (state.engine == Engine.OFFLINE) "تتم القراءة داخل جوالك ولا تغادره الورقة. تستغرق الصفحة عدة دقائق حسب سرعة الجوال." else "تُرسل صورة الورقة إلى Claude لقراءتها. أسرع، وأدق مع الخطوط الصعبة.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun WorkingScreen(w: Work.Reading, cancel: () -> Unit) {
    BackHandler { }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp)) {
        Text(if (w.pages > 1) "الصفحة ${w.page} من ${w.pages}" else "قراءة الورقة", style = MaterialTheme.typography.headlineSmall, color = Ink)
        Spacer(Modifier.height(6.dp)); Text(w.step, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        LinearProgressIndicator({ w.progress }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), drawStopIndicator = {})
        Spacer(Modifier.height(20.dp))
        val scroll = rememberScrollState(); LaunchedEffect(w.text.length) { scroll.scrollTo(scroll.maxValue) }
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).padding(18.dp)) {
            if (w.text.isBlank()) Text("سيظهر النص هنا فور قراءته. يمكنك قفل الشاشة أو استخدام تطبيق آخر أثناء العمل.", Modifier.align(Alignment.Center), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else Text(w.text, Modifier.fillMaxWidth().verticalScroll(scroll), style = MaterialTheme.typography.bodyLarge)
        }
        TextButton(cancel, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)) { Text("إلغاء") }
    }
}
