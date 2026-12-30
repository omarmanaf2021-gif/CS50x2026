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
import com.waraqati.app.export.Shapes
import com.waraqati.app.photo.PagePrep
import com.waraqati.app.online.AiEditor
import com.waraqati.app.online.AiReader
import com.waraqati.app.online.Attachment
import com.waraqati.app.online.KeyVault
import com.waraqati.app.photo.Photos
import kotlinx.coroutines.*
import java.io.File
import java.io.OutputStream

class App : Application() {
    lateinit var state: AppState private set
    override fun onCreate() { super.onCreate(); state = AppState(this) }
}

val Context.state get() = (applicationContext as App).state

sealed interface Work {
    data object Idle : Work
    data class Reading(val step: String, val page: Int, val pages: Int, val progress: Float, val text: String, val photo: File? = null) : Work
    data class Failed(val message: String) : Work
}

/** One bubble of the conversation. A reply that changed the exam remembers it before and after, so it can be undone. */
class ChatLine(val mine: Boolean, val text: String, val note: String? = null, val before: Exam? = null, val after: Exam? = null, val files: List<Attachment> = emptyList()) {
    val changes = if (before != null && after != null) ExamEdits.changes(before, after) else emptyList()
}

/** Everything the screens show. Long jobs run here, not in the activity, so rotating or leaving the screen never loses work. */
class AppState(private val app: Application) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    val vault = KeyVault(app)
    val lock = Lock(app.getSharedPreferences("lock", Context.MODE_PRIVATE))
    val library = Library(File(app.filesDir, "exams"))

    val pages = mutableStateListOf<File>()
    var work by mutableStateOf<Work>(Work.Idle); private set
    var exam by mutableStateOf<Exam?>(null); private set
    var examId by mutableStateOf<String?>(null); private set
    var saved by mutableStateOf(library.list()); private set
    /** Bumped when the key changes, so screens re-check it. */
    var keyVersion by mutableStateOf(0); private set
    var style by mutableStateOf(Style(prefs.getBoolean("eastern", false), prefs.getInt("size", 14).coerceIn(Style.SIZES), prefs.getBoolean("frame", true), prefs.getString("school", "")!!,
        Look.entries.firstOrNull { it.name == prefs.getString("look", null) } ?: Look.CLASSIC, prefs.getInt("color", Style.COLORS[0]))); private set
    var inSettings by mutableStateOf(false)
    /** Set when a page has just been read, until its confetti has fallen. */
    var celebrate by mutableStateOf(false)
    private var job: Job? = null

    /** Versions before 1.4 could read on the phone itself; frees the space their models took. */
    init { scope.launch(Dispatchers.IO) { File(app.getExternalFilesDir(null) ?: app.filesDir, "models").deleteRecursively() } }

    fun restyle(s: Style) {
        style = s
        prefs.edit().putBoolean("eastern", s.easternDigits).putInt("size", s.fontSize).putBoolean("frame", s.frame).putString("school", s.school).putString("look", s.look.name).putInt("color", s.color).apply()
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
        if (!vault.available) { work = Work.Failed("القراءة غير مفعّلة في هذه النسخة. راجع مسؤول التطبيق."); return }
        if (!online) { work = Work.Failed("لا يوجد اتصال بالإنترنت. اتصل ثم أعد المحاولة. صورك محفوظة هنا."); return }
        launchJob(Work.Reading("تجهيز الصفحات", 1, files.size, 0f, "", files[0])) {
            val parts = read(files)
            val result = withContext(Dispatchers.Default) { ExamParser.parse(parts) }
            if (result.blocks.none { it.kind != Kind.FIGURE }) throw AiReader.Failure("لم أجد كتابة واضحة في الصورة. أعد التصوير من الأعلى وبإضاءة جيدة.")
            exam = result; examId = library.newId(); persist()
            pages.clear(); celebrate = true
        }
    }

    private suspend fun read(files: List<File>): List<ExamParser.Part> = withContext(Dispatchers.IO) {
        AiReader(vault.key() ?: throw AiReader.Failure("القراءة عبر الإنترنت غير مفعّلة.")).use { reader ->
            files.flatMapIndexed { i, f ->
                report("تقويم الصفحة وتنقيتها", i, files, .05f, "")
                val page = PagePrep(app).use { it.prepare(f) }
                report("المساعد الذكي يقرأ الصفحة", i, files, .2f, "")
                val me = coroutineContext
                val text = reader.read(Base64.encodeToString(page.jpeg(), Base64.NO_WRAP), { !me.isActive }) { t, checking -> val p = (t.length / 1500f).coerceAtMost(1f)
                    if (checking) report("يراجع القراءة على ورقتك سطرًا سطرًا", i, files, .6f + .37f * p, t) else report("المساعد الذكي يقرأ الصفحة", i, files, .2f + .4f * p, t) }
                page.interleave(ExamParser.Part.Text(text))
            }
        }
    }

    private fun report(step: String, page: Int, files: List<File>, p: Float, text: String) { scope.launch { if (job?.isActive == true) work = Work.Reading(step, page + 1, files.size, (page + p) / files.size, text, files[page]) } }

    fun keyChanged() { endChat(); keyVersion++ }

    private fun launchJob(first: Work, block: suspend () -> Unit) {
        val previous = job
        if (previous?.isActive == true) return
        work = first
        WorkService.start(app)
        scope.launch(start = CoroutineStart.LAZY) {
            var end: Work = Work.Idle
            try { previous?.join(); block() } catch (e: CancellationException) {
            } catch (e: AiReader.Failure) { end = Work.Failed(e.message!!)
            } catch (e: OutOfMemoryError) { end = Work.Failed("ذاكرة الجوال لا تكفي الآن. أغلق التطبيقات الأخرى ثم أعد المحاولة.")
            } catch (e: Exception) { android.util.Log.e("waraqati", "job failed", e); end = Work.Failed(e.message?.takeIf { m -> m.any { it in '\u0600'..'\u06FF' } } ?: "حدث خطأ غير متوقع. أعد المحاولة.")
            } finally { if (job === coroutineContext[Job]) { work = end; WorkService.stop(app) } }
        }.also { job = it }
        job?.start()
    }

    fun cancel() { job?.cancel(); work = Work.Idle }
    fun dismissError() { if (work is Work.Failed) work = Work.Idle }

    // ---- talking to the assistant about the exam -------------------------------------------------------------------------

    val chat = mutableStateListOf<ChatLine>()
    /** What the assistant has written so far, or null when it is not answering. */
    var answering by mutableStateOf<String?>(null); private set
    var chatError by mutableStateOf<String?>(null); private set
    /** What the teacher is writing; a message that could not be sent comes back here. */
    var draft by mutableStateOf("")
    /** Files waiting to go with the next message. */
    val attached = mutableStateListOf<Attachment>()
    var attaching by mutableStateOf(false); private set
    private var fileCount = 0
    /** Pictures of this conversation, by number, for edits that place them in the exam. */
    private val pictures = HashMap<Int, ByteArray>()
    private var editor: AiEditor? = null
    private var chatJob: Job? = null

    /** Why the conversation cannot be used on this phone, or null. */
    val chatBlocked: String? get() = when {
        !keyVersion.let { vault.available } -> "المحادثة مع المساعد غير مفعّلة في هذه النسخة. يمكنك التعديل بيدك من «المراجعة»."
        else -> null
    }

    fun attach(uris: List<Uri>) {
        if (uris.isEmpty() || attaching) return
        val id = examId; attaching = true; chatError = null
        scope.launch {
            try {
                for (u in uris) {
                    if (attached.size >= MAX_FILES) { chatError = "يمكن إرفاق $MAX_FILES ملفات مع كل رسالة."; break }
                    val n = ++fileCount
                    val a = withContext(Dispatchers.IO) { Attachment.load(app.contentResolver, u, n, newPhotoFile()) }
                    if (examId != id) return@launch
                    if (attached.sumOf { it.weight } + a.weight > AiEditor.MAX_WEIGHT) { chatError = "حجم الملفات معًا كبير. أرسلها في رسائل منفصلة."; break }
                    attached += a
                }
            } catch (e: AiReader.Failure) { chatError = e.message
            } catch (e: OutOfMemoryError) { chatError = "الملف كبير على ذاكرة الجوال."
            } finally { attaching = false }
        }
    }
    fun detach(a: Attachment) { attached -= a }

    fun ask(text: String) {
        val now = exam ?: return; val request = text.trim()
        if (request.isEmpty() || answering != null || attaching || chatBlocked != null) return
        chatError = null
        if (!online) { draft = request; chatError = "لا يوجد اتصال بالإنترنت. المحادثة تحتاج إلى إنترنت."; return }
        val files = attached.toList(); val line = ChatLine(true, request, files = files); chat += line; attached.clear(); draft = ""; answering = ""
        val previous = chatJob
        chatJob = scope.launch {
            val me = coroutineContext[Job]!!; var failed: String? = null
            try {
                previous?.join()
                val answer = runInterruptible(Dispatchers.IO) {
                    val e = editor ?: newEditor().also { editor = it }
                    e.ask(now, request, files, { !me.isActive }) { t -> scope.launch { if (me.isActive && answering != null) answering = t } }
                }
                val before = exam ?: return@launch; files.forEach { if (it.kind == Attachment.Kind.IMAGE) pictures[it.id] = it.data }
                val r = ExamEdits.apply(before, answer.edits, pictures, chat.filter { it.mine }.joinToString(" ") { it.text })
                if (r.done > 0) { exam = r.exam; persist() }
                val note = when { r.done == 0 && r.skipped > 0 -> "لم يُطبَّق أي تعديل لأنه لا يطابق الامتحان أو لم يكن في طلبك. أعد الطلب بصياغة أوضح."; r.skipped > 0 -> "طُبّق بعض التعديل فقط. راجع الامتحان."; else -> null }
                chat += ChatLine(false, answer.reply, note, before.takeIf { r.done > 0 }, r.exam.takeIf { r.done > 0 })
            } catch (e: CancellationException) { throw e
            } catch (e: AiReader.Failure) { failed = e.message
            } catch (e: Throwable) { if (e is OutOfMemoryError || e is LinkageError || e is Exception) { android.util.Log.e("waraqati", "chat failed", e); failed = "حدث خطأ غير متوقع. أعد المحاولة." } else throw e
            } finally { if (me.isActive) { if (failed != null) { chatError = failed; chat -= line; if (draft.isEmpty()) draft = request; if (attached.isEmpty()) attached += files }; answering = null } }
        }
    }

    /** Tests put a stand-in server here. */
    internal var newEditor: () -> AiEditor = { AiEditor(vault.key() ?: throw AiReader.Failure("المحادثة مع المساعد غير مفعّلة.")) }

    fun stopAnswer() {
        if (answering == null) return
        chatJob?.cancel(); answering = null
        chat.lastOrNull()?.takeIf { it.mine }?.let { chat -= it; if (draft.isEmpty()) draft = it.text; if (attached.isEmpty()) attached += it.files }
    }

    /** A change can be undone as long as nothing was changed after it. */
    fun canUndo(l: ChatLine) = answering == null && l.after != null && l.after === exam
    fun undo(l: ChatLine) { if (canUndo(l)) { exam = l.before; persist() } }

    private fun endChat() {
        chatJob?.cancel(); answering = null; chatError = null; draft = ""; chat.clear(); attached.clear(); pictures.clear()
        val e = editor; editor = null
        if (e != null) scope.launch(Dispatchers.IO) { runCatching { e.close() } }
    }

    // ---- the exam -----------------------------------------------------------------------------------------------

    fun edit(change: (List<Block>) -> List<Block>) { exam = exam?.let { Exam(change(it.blocks)) }; persist() }
    /** Puts a block behind the one with id [after], or at the end. */
    fun insert(b: Block, after: Long?) = edit { l -> val i = l.indexOfFirst { it.id == after }; if (i < 0) l + b else l.take(i + 1) + b + l.drop(i + 1) }
    /** A picture from the gallery: put behind [after], or in place of the picture [replace]. */
    fun addPicture(uri: Uri, after: Long?, replace: Long? = null) {
        val id = examId
        scope.launch {
            val png = withContext(Dispatchers.IO) { runCatching { val f = newPhotoFile(); try { app.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }; Photos.shrink(f, 1500) } finally { f.delete() } }.getOrNull() }
            if (examId != id) return@launch
            if (png == null) work = Work.Failed("تعذّر فتح هذه الصورة. اختر صورة أخرى.")
            else if (replace != null) edit { l -> l.map { if (it.id == replace) it.copy(text = "", image = png) else it } } else insert(Block(Kind.FIGURE, "", image = png), after)
        }
    }
    fun open(id: String) { endChat(); exam = library.load(id); examId = id }
    fun close() { endChat(); celebrate = false; exam = null; examId = null }
    fun remove(id: String) { library.delete(id); saved = library.list() }
    private fun persist() { val e = exam ?: return; examId?.let { library.save(it, e); saved = library.list() } }

    private val boldFont get() = ResourcesCompat.getFont(app, R.font.amiri_bold) ?: Typeface.DEFAULT_BOLD
    fun renderer(e: Exam, s: Style) = PageRenderer(e, s, ResourcesCompat.getFont(app, R.font.amiri_regular)!!, boldFont)
    fun writePdf(out: OutputStream) = renderer(exam!!, style).writePdf(out)
    fun writeDocx(out: OutputStream) = DocxWriter(exam!!, style) { Shapes.png(it, 1100, boldFont) }.write(out)
    fun fileName(ext: String) = exam!!.title.replace(Regex("""[\\/:*?"<>|\n]"""), " ").trim().take(60).ifEmpty { "امتحان" } + ".$ext"
    fun shareFile(ext: String): File = File(File(app.cacheDir, "shared").apply { mkdirs() }, fileName(ext)).also { f -> f.outputStream().use { if (ext == "pdf") writePdf(it) else writeDocx(it) } }

    private companion object { const val MAX_FILES = 5 }
}
