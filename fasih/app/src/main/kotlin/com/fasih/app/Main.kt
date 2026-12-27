package com.fasih.app

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fasih.core.*
import kotlinx.coroutines.*
import java.io.File

class FasihApp : Application() { val library by lazy { Library(this) }; override fun onCreate() { super.onCreate(); Crash.init(this); Reader.init(this) } }

/** يحفظ سبب آخر توقف مفاجئ ليُعرض عند الفتح التالي؛ يبقى على الجهاز ولا يُرسل إلى أحد. */
object Crash {
    private lateinit var file: File
    fun init(c: Context) {
        file = File(c.filesDir, "crash.txt"); val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e -> runCatching { file.writeText(e.stackTraceToString().take(4000)) }; old?.uncaughtException(t, e) }
    }
    /** يُستدعى مرة عند فتح التطبيق: نص السبب أو null. */
    fun take(c: Context): String? = runCatching {
        val java = file.takeIf { it.exists() }?.readText(); file.delete()
        val p = c.getSharedPreferences("crash", 0); val first = !p.contains("seen"); var info: String? = null
        if (Build.VERSION.SDK_INT >= 30) c.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 1).firstOrNull()?.let { x ->
            val kind = when (x.reason) { ApplicationExitInfo.REASON_CRASH_NATIVE -> "native"; ApplicationExitInfo.REASON_CRASH -> "java"; ApplicationExitInfo.REASON_ANR -> "anr"; else -> null }
            if (kind != null && !first && x.timestamp > p.getLong("seen", 0)) info = "$kind signal=${x.status} ${x.description ?: ""} rss=${x.rss / 1024}MB"
        }
        p.edit().putLong("seen", System.currentTimeMillis()).apply()
        if (java == null && info == null) null else "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}, ${Build.SUPPORTED_ABIS.joinToString()}\n${info ?: ""}\n${java ?: ""}".trim()
    }.getOrNull()
}

class Busy(val title: String, val progress: Float?)
class Saved(val file: File, val mime: String, val inDownloads: Boolean)

class MainModel(app: Application) : AndroidViewModel(app) {
    private val lib = (app as FasihApp).library
    var docs by mutableStateOf(emptyList<DocMeta>()); private set
    var doc by mutableStateOf<DocMeta?>(null); private set
    var texts by mutableStateOf(emptyList<String>()); private set          // مشكولة تشكيلا تاما
    var mode by mutableStateOf(TashkeelMode.FULL)
    var tab by mutableIntStateOf(0)                                          // 0 تشكيل، 1 قراءة
    var busy by mutableStateOf<Busy?>(null); private set
    var message by mutableStateOf<String?>(null)
    var saved by mutableStateOf<Saved?>(null)
    var crash by mutableStateOf(Crash.take(app))
    private var job: Job? = null

    init { refresh() }
    fun refresh() = viewModelScope.launch { docs = withContext(Dispatchers.IO) { lib.list() } }

    private fun work(title: String, block: suspend CoroutineScope.() -> Unit) {
        if (busy != null) return
        busy = Busy(title, null)
        job = viewModelScope.launch {
            try { block() } catch (e: java.util.concurrent.CancellationException) { }
            catch (e: UserError) { message = e.message }
            catch (e: OutOfMemoryError) { message = "الملف أكبر من ذاكرة الجهاز. جرّب تقسيمه." }
            catch (e: Throwable) { android.util.Log.e("Fasih", title, e); message = "حدث خطأ غير متوقع:\n${e.javaClass.simpleName}: ${e.message}" }
            finally { busy = null }
        }
    }
    fun cancel() { job?.cancel() }

    fun import(uri: Uri, tab: Int) = work("أفتح الملف…") { process(tab) { lib.read(uri) } }
    fun paste(t: String, tab: Int) = work("أجهّز النص…") { process(tab) {
        if (!Arabic.hasArabic(t)) throw UserError("اكتب نصا عربيا أولا.")
        Library.Imported(Arabic.strip(t).trim().split(Regex("\\s+")).take(5).joinToString(" "), "نص", t.split('\n'), null) } }

    private suspend fun CoroutineScope.process(tab: Int, read: () -> Library.Imported) {
        val me = coroutineContext.job
        val m = withContext(Dispatchers.Default) {
            val f = read(); busy = Busy("أشكّل «${f.title}»", 0f)
            val out = Tashkeel.get(getApplication()).diacritize(f.paragraphs, { me.isCancelled }) { busy = Busy("أشكّل «${f.title}»", it) }
            lib.add(f.title, f.kind, out, f.docx) to out
        }
        this@MainModel.tab = tab; mode = TashkeelMode.FULL; doc = m.first; texts = m.second; refresh()
    }

    fun open(d: DocMeta, tab: Int = this.tab) = viewModelScope.launch {
        val r = runCatching { withContext(Dispatchers.IO) { lib.meta(d.id) to lib.texts(d.id) } }.getOrElse { message = "تعذر فتح المستند"; return@launch }
        texts = r.second; doc = r.first; this@MainModel.tab = tab; mode = TashkeelMode.FULL
    }
    fun back() { doc = null; refresh() }
    fun delete(d: DocMeta) = viewModelScope.launch { if (Reader.state.value.doc?.id == d.id) Reader.close(); withContext(Dispatchers.IO) { lib.delete(d.id) }; refresh() }

    /** يبدل كلمة في موضعها، أو كل مواضع الكلمة نفسها بالتشكيل نفسه. */
    fun editWord(par: Int, start: Int, end: Int, new: String, everywhere: Boolean) {
        val old = texts[par].substring(start, end)
        val t = if (!everywhere) texts.toMutableList().also { it[par] = it[par].replaceRange(start, end, new) }
        else { val rx = Regex("(?<![\u0621-\u0652])" + Regex.escape(old) + "(?![\u0621-\u0652])"); texts.map { rx.replace(it, Regex.escapeReplacement(new)) } }
        texts = t; val id = doc!!.id; viewModelScope.launch(Dispatchers.IO) { lib.saveTexts(id, t) }
    }

    fun export(kind: String, voice: Voice, speed: Float) {
        val d = doc ?: return; val t = if (kind == "m4a") texts else texts.map { Arabic.applyMode(it, mode) }
        if (kind == "m4a") Reader.pause()
        work(if (kind == "m4a") "أسجّل بصوت ${voice.name}" else "أحفظ الملف…") {
            val me = coroutineContext.job; val app = getApplication<Application>()
            saved = withContext(Dispatchers.IO) {
                val dir = File(app.cacheDir, "out").apply { deleteRecursively(); mkdirs() }
                val name = d.title.replace(Regex("[\\\\/:*?\"<>|\n]"), " ").take(60).trim().ifEmpty { "مستند" }
                val f = File(dir, if (kind == "m4a") "$name - ${voice.name}.m4a" else "$name - مشكول.$kind")
                val mime = when (kind) {
                    "docx" -> { f.outputStream().use { Export.docx(lib, d.id, t, it) }; "application/vnd.openxmlformats-officedocument.wordprocessingml.document" }
                    "pdf" -> { f.outputStream().use { Export.pdf(app, d.title, t, it) }; "application/pdf" }
                    "txt" -> { f.writeText(t.joinToString("\n")); "text/plain" }
                    else -> { Export.audio(app, t, voice, speed, f, { me.isCancelled }) { busy = Busy("أسجّل بصوت ${voice.name}", it) }; "audio/mp4" }
                }
                Saved(f, mime, Export.toDownloads(app, f, mime))
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    private val vm: MainModel by viewModels()
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        if (b == null) handle(intent)
        setContent { FasihTheme { Root(vm) } }
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); handle(i) }
    @Suppress("DEPRECATION")
    private fun handle(i: Intent?) {
        when (i?.action) {
            Intent.ACTION_VIEW -> i.data?.let { vm.import(it, 0) }
            Intent.ACTION_SEND -> i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let { vm.import(it, 0) } ?: i.getStringExtra(Intent.EXTRA_TEXT)?.let { vm.paste(it, 0) }
        }
    }
}
