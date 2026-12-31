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
import kotlinx.coroutines.flow.update
import java.io.File

class FasihApp : Application() { val library by lazy { Library(this) }; override fun onCreate() { super.onCreate(); Crash.init(this); Reader.init(this); Maker.init(this); Book.init(this) } }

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

/** خطوات الاستماع: اختيار الصوت، ثم التجهيز، ثم القراءة. */
enum class Step { PICK, MAKE, READ }

class MainModel(app: Application) : AndroidViewModel(app) {
    private val lib = (app as FasihApp).library
    var docs by mutableStateOf(emptyList<DocMeta>()); private set
    var doc by mutableStateOf<DocMeta?>(null); private set
    var texts by mutableStateOf(emptyList<String>()); private set          // مشكولة تشكيلا تاما
    var mode by mutableStateOf(TashkeelMode.FULL)
    var tab by mutableIntStateOf(0)                                          // 0 تشكيل، 1 قراءة
    var stage by mutableStateOf(Step.PICK)
    var busy by mutableStateOf<Busy?>(null); private set
    var message by mutableStateOf<String?>(null)
    var saved by mutableStateOf<Saved?>(null)
    var crash by mutableStateOf(Crash.take(app))
    private var job: Job? = null

    /** نسبة ما اكتمل تجهيزه في الخلفية، أو null إن اكتمل. */
    var pending by mutableStateOf<Float?>(null); private set

    init { refresh(); viewModelScope.launch { Book.state.collect(::show) } }
    private fun show(b: Book.State) { if (b.doc == null || b.doc.id != doc?.id) return; texts = b.texts; pending = if (b.complete || !Book.running) null else b.share; if (b.error != null) { message = b.error; Book.state.update { it.copy(error = null) } } }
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

    fun import(uri: Uri, tab: Int, raw: Boolean = false) = work("أفتح الملف…") { process(tab) { lib.import(uri, raw) } }
    fun paste(t: String, tab: Int, raw: Boolean = false) = work("أجهّز النص…") { process(tab) {
        if (!Arabic.hasArabic(t)) throw UserError("اكتب نصا عربيا أولا.")
        val p = t.replace("\r", "").split('\n')
        lib.add(Arabic.strip(t).trim().split(Regex("\\s+")).take(5).joinToString(" "), "نص", Stored(p, java.util.BitSet().plus(0, p, raw)), null, raw) } }

    /** يُفتح المستند حالا، وللاستماع يُسأل أولا عن الصوت. */
    private suspend fun process(tab: Int, add: () -> DocMeta) { val d = withContext(Dispatchers.Default) { add() }; enter(d, tab); refresh()
        if (d.raw && Arabic.markRatio(texts.joinToString(" ")) < .25f) message = "هذا الملف قليل الحركات أو بلا تشكيل، وستنطقه الأصوات كما هو فتخطئ في كلمات كثيرة. إن أردت أن يشكّله التطبيق فاحذفه وافتحه من «استمع إلى ملف»." }

    private suspend fun enter(d: DocMeta, tab: Int) { Book.open(d.id); Maker.attach(); stage = Maker.state.value.let { m -> if (m.done || m.ready > 0 && d.pos > 0) Step.READ else if (m.ready > 0 || m.running) Step.MAKE else Step.PICK }; this.tab = tab; mode = TashkeelMode.FULL; doc = d; texts = Book.state.value.texts; show(Book.state.value) }

    fun open(d: DocMeta, tab: Int = this.tab) = viewModelScope.launch { try { enter(d, tab) } catch (e: CancellationException) { throw e } catch (e: Throwable) { android.util.Log.e("Fasih", "open", e); message = "تعذر فتح المستند" } }
    fun prepare(v: Voice) { Reader.voice(v); Maker.start(); stage = if (Maker.state.value.done) Step.READ else Step.MAKE }
    fun leavePick() { val m = Maker.state.value; if (m.done) stage = Step.READ else if (m.running || m.ready > 0) stage = Step.MAKE else back() }
    fun back() { doc = null; refresh() }
    fun delete(d: DocMeta) = viewModelScope.launch { if (Reader.state.value.doc?.id == d.id) Reader.close(); Book.close(d.id); withContext(Dispatchers.IO) { lib.delete(d.id) }; refresh() }

    /** يبدل كلمة في موضعها، أو كل مواضع الكلمة نفسها بالتشكيل نفسه. */
    fun editWord(par: Int, start: Int, end: Int, new: String, everywhere: Boolean) {
        val old = texts[par].substring(start, end); val rx = Regex("(?<![\u0621-\u0652])" + Regex.escape(old) + "(?![\u0621-\u0652])")
        Book.edit { b -> if (!everywhere) b.toMutableList().also { if (it[par] === texts[par]) it[par] = it[par].replaceRange(start, end, new) } else b.map { p -> if (old in p) rx.replace(p, Regex.escapeReplacement(new)) else p } }
        texts = Book.state.value.texts
    }

    fun export(kind: String, voice: Voice) {
        val d = doc ?: return; val mode = mode; if (pending != null) Reader.pause()
        work(if (kind == "m4a") "أجهّز الكتاب الصوتي" else "أحفظ الملف…") {
            val me = coroutineContext.job; val app = getApplication<Application>()
            Book.finish { busy = Busy(if (d.raw) "أفتح بقية الصفحات…" else "أكمل التشكيل أولا…", it) }; val full = Book.state.value.texts; if (kind == "m4a") Maker.finish { busy = Busy("أجهّز الصوت كاملا بصوت ${voice.name}", it) }
            saved = withContext(Dispatchers.IO) {
                val t = if (kind == "m4a") full else full.map { Arabic.applyMode(it, mode) }
                val dir = File(app.cacheDir, "out").apply { deleteRecursively(); mkdirs() }
                val name = d.title.replace(Regex("[\\\\/:*?\"<>|\n]"), " ").take(60).trim().ifEmpty { "مستند" }
                val f = File(dir, if (kind == "m4a") "$name - ${voice.name}.m4a" else if (d.raw) "$name - فصيح.$kind" else "$name - مشكول.$kind")
                val mime = when (kind) {
                    "docx" -> { f.outputStream().use { Export.docx(lib, d.id, t, it) }; "application/vnd.openxmlformats-officedocument.wordprocessingml.document" }
                    "pdf" -> { f.outputStream().use { Export.pdf(app, d.title, t, it) }; "application/pdf" }
                    "txt" -> { f.writeText(t.joinToString("\n")); "text/plain" }
                    else -> { Export.audio(SpeechText.split(t), Maker.store(d.id, voice), f, { me.isCancelled }) { busy = Busy("أكتب الكتاب الصوتي", it) }; "audio/mp4" }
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
        kotlin.concurrent.thread { Thread.sleep(400); runCatching { Tashkeel.get(applicationContext) }; Synth.warm(applicationContext, Reader.state.value.voice) }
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
