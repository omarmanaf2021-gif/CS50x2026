package com.waraqati.app

import android.app.Application
import android.content.Context
import android.graphics.Typeface
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.res.ResourcesCompat
import com.waraqati.app.core.*
import com.waraqati.app.export.DocxWriter
import com.waraqati.app.export.PageRenderer
import com.waraqati.app.offline.FastReader
import com.waraqati.app.offline.ModelSpec
import com.waraqati.app.offline.ModelStore
import com.waraqati.app.offline.OfflineReader
import com.waraqati.app.offline.PagePrep
import com.waraqati.app.offline.PageReader
import com.waraqati.app.online.ClaudeEditor
import com.waraqati.app.online.ClaudeReader
import com.waraqati.app.online.KeyVault
import kotlinx.coroutines.*
import java.io.File
import java.io.OutputStream

class App : Application() {
    lateinit var state: AppState private set
    override fun onCreate() { super.onCreate(); state = AppState(this) }
}

val Context.state get() = (applicationContext as App).state

enum class Engine { OFFLINE, ONLINE }

sealed interface Work {
    data object Idle : Work
    data class Reading(val step: String, val page: Int, val pages: Int, val progress: Float, val text: String, val photo: File? = null) : Work
    data class Downloading(val model: ModelSpec, val done: Long, val verifying: Boolean = false) : Work
    data class Failed(val message: String, val offerOffline: Boolean = false) : Work
}

/** One bubble of the conversation. A reply that changed the exam remembers it before and after, so it can be undone. */
class ChatLine(val mine: Boolean, val text: String, val note: String? = null, val before: Exam? = null, val after: Exam? = null)

/** Everything the screens show. Long jobs run here, not in the activity, so rotating or leaving the screen never loses work. */
class AppState(private val app: Application) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    val models = ModelStore(app)
    val vault = KeyVault(app)
    val library = Library(File(app.filesDir, "exams"))

    val pages = mutableStateListOf<File>()
    var work by mutableStateOf<Work>(Work.Idle); private set
    var exam by mutableStateOf<Exam?>(null); private set
    var examId by mutableStateOf<String?>(null); private set
    var saved by mutableStateOf(library.list()); private set
    /** Bumped when model files or the key change, so screens re-check them. */
    var assetsVersion by mutableStateOf(0); private set
    var engine by mutableStateOf(runCatching { Engine.valueOf(prefs.getString("engine", "")!!) }.getOrDefault(Engine.OFFLINE)); private set
    var style by mutableStateOf(Style(prefs.getBoolean("eastern", false), prefs.getInt("size", 14), prefs.getBoolean("frame", true), prefs.getString("school", "")!!)); private set
    private var job: Job? = null

    /** The big model reads offline pages when it is installed, unless the user prefers the quick reader. */
    var useBig by mutableStateOf(prefs.getBoolean("big", true)); private set
    fun chooseBig(on: Boolean) { useBig = on; prefs.edit().putBoolean("big", on).apply() }
    val careful get() = assetsVersion.let { useBig && models.active != null }

    fun choose(e: Engine) { engine = e; prefs.edit().putString("engine", e.name).apply() }
    fun restyle(s: Style) {
        style = s
        prefs.edit().putBoolean("eastern", s.easternDigits).putInt("size", s.fontSize).putBoolean("frame", s.frame).putString("school", s.school).apply()
    }

    // ---- photos -------------------------------------------------------------------------------------------------

    fun newPhotoFile(): File = File(File(app.cacheDir, "shared").apply { mkdirs() }, "photo_${System.currentTimeMillis()}.jpg")
    fun addPhoto(f: File) { if (f.length() > 0) pages += f }
    fun addUris(uris: List<Uri>) {
        scope.launch {
            for (u in uris) withContext(Dispatchers.IO) {
                runCatching { newPhotoFile().also { f -> app.contentResolver.openInputStream(u)!!.use { i -> f.outputStream().use { i.copyTo(it) } } } }.getOrNull()
            }?.let(::addPhoto)
        }
    }
    fun removePhoto(f: File) { pages -= f; f.delete() }

    // ---- jobs ---------------------------------------------------------------------------------------------------

    val online: Boolean get() {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return cm.getNetworkCapabilities(cm.activeNetwork ?: return false)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    fun convert() {
        val files = pages.toList(); if (files.isEmpty()) return
        val e = engine
        if (e == Engine.ONLINE && android.os.Build.VERSION.SDK_INT < 26) { work = Work.Failed("القراءة عبر Claude تحتاج إلى أندرويد 8 أو أحدث. استخدم القراءة بلا إنترنت.", true); return } // the SDK's JSON library needs it
        if (e == Engine.ONLINE && !vault.available) { work = Work.Failed("القراءة عبر الإنترنت غير مفعّلة. استخدم القراءة بلا إنترنت.", true); return }
        if (e == Engine.ONLINE && !online) { work = Work.Failed("لا يوجد اتصال بالإنترنت. يمكنك القراءة بلا إنترنت.", true); return }
        launchJob(Work.Reading("تجهيز الصفحات", 1, files.size, 0f, "", files[0])) {
            val parts = if (e == Engine.OFFLINE) readOffline(files) else readOnline(files)
            val result = withContext(Dispatchers.Default) { ExamParser.parse(parts) }
            if (result.blocks.none { it.kind != Kind.FIGURE }) throw ClaudeReader.Failure("لم أجد كتابة واضحة في الصورة. أعد التصوير من الأعلى وبإضاءة جيدة.")
            exam = result; examId = library.newId(); persist()
            pages.clear()
        }
    }

    private suspend fun readOffline(files: List<File>): List<ExamParser.Part> {
        val spec = if (careful) models.active else null
        val open: () -> PageReader = { if (spec == null) FastReader(app) else OfflineReader(app, models.file(spec.parts[0]), models.file(spec.parts[1]), spec.pixels) }
        return withContext(Dispatchers.Default) { open() }.use { reader ->
            files.flatMapIndexed { i, f -> reader.read(f) { step, p, text -> report(step, i, files, p, text) } }
        }
    }

    private suspend fun readOnline(files: List<File>): List<ExamParser.Part> = withContext(Dispatchers.IO) {
        ClaudeReader(vault.key() ?: throw ClaudeReader.Failure("القراءة عبر الإنترنت غير مفعّلة.")).use { reader ->
            files.flatMapIndexed { i, f ->
                report("تقويم الصفحة وتنقيتها", i, files, .05f, "")
                val page = PagePrep(app).use { it.prepare(f) }
                report("Claude يقرأ الصفحة", i, files, .2f, "")
                val me = coroutineContext
                val text = reader.read(Base64.encodeToString(page.jpeg(), Base64.NO_WRAP), { !me.isActive }) { t -> report("Claude يقرأ الصفحة", i, files, .2f + .75f * (t.length / 1500f).coerceAtMost(1f), t) }
                page.interleave(ExamParser.Part.Text(text))
            }
        }
    }

    private fun report(step: String, page: Int, files: List<File>, p: Float, text: String) { scope.launch { if (job?.isActive == true) work = Work.Reading(step, page + 1, files.size, (page + p) / files.size, text, files[page]) } }

    fun download(m: ModelSpec) = launchJob(Work.Downloading(m, 0)) {
        models.download(m) { d -> scope.launch { if (job?.isActive == true) work = Work.Downloading(m, d, d >= m.totalBytes - 2_000_000) } }
        assetsVersion++
    }

    fun importModel(uris: List<Uri>) = launchJob(Work.Downloading(models.recommended ?: ModelSpec.LIGHT, 0)) {
        val m = models.recommended ?: ModelSpec.LIGHT
        models.import(uris) { d -> scope.launch { if (job?.isActive == true) work = Work.Downloading(m, d.coerceAtMost(m.totalBytes)) } }
        assetsVersion++
    }

    fun deleteModel(m: ModelSpec) { models.delete(m); assetsVersion++ }
    fun keyChanged() { endChat(); assetsVersion++ }

    private fun launchJob(first: Work, block: suspend () -> Unit) {
        val previous = job
        if (previous?.isActive == true) return
        work = first
        WorkService.start(app)
        scope.launch(start = CoroutineStart.LAZY) {
            var end: Work = Work.Idle
            try { previous?.join(); block() } catch (e: CancellationException) {
            } catch (e: ClaudeReader.Failure) { end = Work.Failed(e.message!!, true)
            } catch (e: OutOfMemoryError) { end = Work.Failed("ذاكرة الجوال لا تكفي الآن. أغلق التطبيقات الأخرى، أو أوقف «النموذج الكبير» من الإعدادات.")
            } catch (e: LinkageError) { android.util.Log.e("waraqati", "unsupported", e); end = Work.Failed("هذه الطريقة لا تعمل على إصدار أندرويد في جوالك. جرّب القراءة بلا إنترنت.", true)
            } catch (e: Exception) { android.util.Log.e("waraqati", "job failed", e); end = Work.Failed(e.message?.takeIf { m -> m.any { it in '\u0600'..'\u06FF' } } ?: "حدث خطأ غير متوقع. أعد المحاولة.")
            } finally { if (job === coroutineContext[Job]) { work = end; WorkService.stop(app) } }
        }.also { job = it }
        job?.start()
    }

    fun cancel() { job?.cancel(); work = Work.Idle }
    fun dismissError() { if (work is Work.Failed) work = Work.Idle }

    // ---- talking to Claude about the exam -------------------------------------------------------------------------

    val chat = mutableStateListOf<ChatLine>()
    /** What Claude has written so far, or null when it is not answering. */
    var answering by mutableStateOf<String?>(null); private set
    var chatError by mutableStateOf<String?>(null); private set
    /** What the teacher is writing; a message that could not be sent comes back here. */
    var draft by mutableStateOf("")
    private var editor: AutoCloseable? = null   // a ClaudeEditor, whose library does not load on old phones
    private var chatJob: Job? = null

    /** Why the conversation cannot be used on this phone, or null. */
    val chatBlocked: String? get() = when {
        android.os.Build.VERSION.SDK_INT < 26 -> "المحادثة مع Claude تحتاج إلى أندرويد 8 أو أحدث. يمكنك التعديل بيدك من «المراجعة»."
        !assetsVersion.let { vault.available } -> "المحادثة مع Claude غير مفعّلة في هذه النسخة. يمكنك التعديل بيدك من «المراجعة»."
        else -> null
    }

    fun ask(text: String) {
        val now = exam ?: return; val request = text.trim()
        if (request.isEmpty() || answering != null || chatBlocked != null) return
        chatError = null
        if (!online) { draft = request; chatError = "لا يوجد اتصال بالإنترنت. المحادثة تحتاج إلى إنترنت."; return }
        val line = ChatLine(true, request); chat += line; draft = ""; answering = ""
        val previous = chatJob
        chatJob = scope.launch {
            val me = coroutineContext[Job]!!; var failed: String? = null
            try {
                previous?.join()
                val answer = runInterruptible(Dispatchers.IO) {
                    val e = editor as ClaudeEditor? ?: newEditor().also { editor = it }
                    e.ask(now, request, { !me.isActive }) { t -> scope.launch { if (me.isActive && answering != null) answering = t } }
                }
                val before = exam ?: return@launch; val r = ExamEdits.apply(before, answer.edits)
                if (r.done > 0) { exam = r.exam; persist() }
                val note = when { r.done == 0 && r.skipped > 0 -> "لم يُطبَّق أي تعديل لأنه لا يطابق الامتحان. أعد الطلب بصياغة أوضح."; r.skipped > 0 -> "طُبّق بعض التعديل فقط. راجع الامتحان."; else -> null }
                chat += ChatLine(false, answer.reply, note, before.takeIf { r.done > 0 }, r.exam.takeIf { r.done > 0 })
            } catch (e: CancellationException) { throw e
            } catch (e: ClaudeReader.Failure) { failed = e.message
            } catch (e: Throwable) { if (e is OutOfMemoryError || e is LinkageError || e is Exception) { android.util.Log.e("waraqati", "chat failed", e); failed = "حدث خطأ غير متوقع. أعد المحاولة." } else throw e
            } finally { if (me.isActive) { if (failed != null) { chatError = failed; chat -= line; if (draft.isEmpty()) draft = request }; answering = null } }
        }
    }

    /** Tests put a stand-in server here. */
    internal var newEditor: () -> ClaudeEditor = { ClaudeEditor(vault.key() ?: throw ClaudeReader.Failure("المحادثة مع Claude غير مفعّلة.")) }

    fun stopAnswer() {
        if (answering == null) return
        chatJob?.cancel(); answering = null
        chat.lastOrNull()?.takeIf { it.mine }?.let { chat -= it; if (draft.isEmpty()) draft = it.text }
    }

    /** A change can be undone as long as nothing was changed after it. */
    fun canUndo(l: ChatLine) = answering == null && l.after != null && l.after === exam
    fun undo(l: ChatLine) { if (canUndo(l)) { exam = l.before; persist() } }

    private fun endChat() {
        chatJob?.cancel(); answering = null; chatError = null; draft = ""; chat.clear()
        val e = editor; editor = null
        if (e != null) scope.launch(Dispatchers.IO) { runCatching { e.close() } }
    }

    // ---- the exam -----------------------------------------------------------------------------------------------

    fun edit(change: (List<Block>) -> List<Block>) { exam = exam?.let { Exam(change(it.blocks)) }; persist() }
    fun open(id: String) { endChat(); exam = library.load(id); examId = id }
    fun close() { endChat(); exam = null; examId = null }
    fun remove(id: String) { library.delete(id); saved = library.list() }
    private fun persist() { val e = exam ?: return; examId?.let { library.save(it, e); saved = library.list() } }

    fun renderer(e: Exam, s: Style) = PageRenderer(e, s, ResourcesCompat.getFont(app, R.font.amiri_regular)!!, ResourcesCompat.getFont(app, R.font.amiri_bold) ?: Typeface.DEFAULT_BOLD)
    fun writePdf(out: OutputStream) = renderer(exam!!, style).writePdf(out)
    fun writeDocx(out: OutputStream) = DocxWriter(exam!!, style).write(out)
    fun fileName(ext: String) = exam!!.title.replace(Regex("""[\\/:*?"<>|\n]"""), " ").trim().take(60).ifEmpty { "امتحان" } + ".$ext"
    fun shareFile(ext: String): File = File(File(app.cacheDir, "shared").apply { mkdirs() }, fileName(ext)).also { f -> f.outputStream().use { if (ext == "pdf") writePdf(it) else writeDocx(it) } }
}
