package app.nebras

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.nebras.ai.Claude
import app.nebras.ai.ClaudeProblem
import app.nebras.ai.PaperReader
import app.nebras.ai.PaperStep
import app.nebras.ai.Phase
import app.nebras.data.Chat
import app.nebras.data.Doc
import app.nebras.data.Issue
import app.nebras.data.Look
import app.nebras.data.Msg
import app.nebras.data.Paper
import app.nebras.data.PinCheck
import app.nebras.data.Store
import app.nebras.data.Vault
import app.nebras.data.follow
import app.nebras.ui.PaperStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

const val MAX_PAGES = 8

class NebrasApp : Application()

sealed interface Screen {
    data object Home : Screen
    data object ChatView : Screen
    data object Scan : Screen
    data object PaperView : Screen
    data object Settings : Screen
    data object ChangePin : Screen
    data object Owner : Screen
}

class NebrasVm(app: Application) : AndroidViewModel(app) {
    val vault = Vault(app)
    val store = Store(app)
    private val claude = Claude(vault, store::image)
    private val reader = PaperReader(claude)
    /** One writer at a time, so an older save can never land on top of a newer one. */
    private val disk = Dispatchers.IO.limitedParallelism(1)

    // --- Lock ---
    var unlocked by mutableStateOf(false); private set
    var hasPin by mutableStateOf(vault.hasPin); private set
    private var leftAt = 0L

    suspend fun createPin(pin: String) {
        withContext(Dispatchers.Default) { vault.setPin(pin) }
        hasPin = true; unlocked = true
    }
    suspend fun changePin(pin: String) = withContext(Dispatchers.Default) { vault.setPin(pin) }
    suspend fun check(pin: String): PinCheck = withContext(Dispatchers.Default) { vault.checkPin(pin) }
    fun unlock() { unlocked = true }
    fun left() { leftAt = SystemClock.elapsedRealtime() }
    fun returned() { if (leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > RELOCK_MS) unlocked = false }

    fun wipeAll() {
        stopChat(); cancelScan(); cancelEdit()
        vault.forgetPin()
        chats.clear(); papers.clear(); draft.clear(); past.clear(); stack.clear(); stack.add(Screen.Home); chat = null; paper = null
        viewModelScope.launch(disk) { store.wipe() }
        hasPin = false; unlocked = false
    }

    // --- Navigation ---
    val stack = mutableStateListOf<Screen>(Screen.Home)
    fun go(s: Screen) { if (stack.last() != s) stack.add(s) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    // --- Chat ---
    val chats = mutableStateListOf<Chat>()
    var chat by mutableStateOf<Chat?>(null); private set
    var phase by mutableStateOf<Phase?>(null); private set
    var partial by mutableStateOf(""); private set
    var photo by mutableStateOf<String?>(null); private set
    private var chatJob: Job? = null

    fun openChat(c: Chat?) {
        if (c?.id != chat?.id) stopChat()
        photo = null
        chat = c
        go(Screen.ChatView)
    }

    fun attach(uri: Uri) = viewModelScope.launch {
        photo = withContext(Dispatchers.IO) { runCatching { store.importImage(uri) }.getOrNull() }
    }
    fun detach() { photo = null }

    fun send(text: String) {
        val body = text.trim()
        if (phase != null || (body.isEmpty() && photo == null)) return
        val m = Msg(mine = true, text = body, image = photo)
        photo = null
        val c = chat ?: Chat(title = body.lineSequence().first().take(48).ifBlank { "صورة" }, at = 0, msgs = emptyList())
        update(c.copy(msgs = c.msgs + m, at = System.currentTimeMillis()))
        run()
    }

    /** Drops the last answer (or failure notice) and asks again. */
    fun retry() {
        val c = chat ?: return
        if (phase != null) return
        update(c.copy(msgs = c.msgs.dropLastWhile { !it.mine }))
        run()
    }

    private fun run() {
        val c = chat ?: return
        partial = ""; phase = Phase.Thinking
        chatJob = viewModelScope.launch {
            val job = coroutineContext[Job]!!
            val answer: List<Msg> = try {
                val r = withContext(Dispatchers.IO) {
                    var last = 0L
                    claude.chat(c.msgs, { job.isActive }, { p -> post(job) { phase = p } }) { t ->
                        val now = SystemClock.uptimeMillis()
                        if (now - last > 50) { last = now; post(job) { partial = t } }
                    }
                }
                buildList<Msg> {
                    if (r.text.isNotEmpty()) add(Msg(mine = false, text = r.text, sources = r.sources))
                    r.note?.let { add(Msg(mine = false, text = it, error = true)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ClaudeProblem) {
                buildList<Msg> {
                    if (partial.isNotBlank()) add(Msg(mine = false, text = partial))
                    add(Msg(mine = false, text = e.message!!, error = true))
                }
            }
            finish(c, answer)
        }
    }

    private fun post(job: Job, f: () -> Unit) {
        viewModelScope.launch { if (job.isActive && phase != null) f() }
    }

    private fun finish(c: Chat, answer: List<Msg>) {
        phase = null; partial = ""
        update(c.copy(msgs = c.msgs + answer, at = System.currentTimeMillis()))
    }

    /** Keeps whatever was written so far. */
    fun stopChat() {
        val c = chat
        val text = partial
        val was = phase != null
        chatJob?.cancel(); chatJob = null
        if (was && c != null) finish(c, if (text.isBlank()) emptyList() else listOf(Msg(mine = false, text = text)))
    }

    private fun update(c: Chat) {
        chat = c
        chats.removeAll { it.id == c.id }
        chats.add(0, c)
        viewModelScope.launch(disk) { store.save(c) }
    }

    fun delete(c: Chat) {
        if (chat?.id == c.id) { stopChat(); chat = null }
        chats.removeAll { it.id == c.id }
        viewModelScope.launch(disk) { store.delete(c) }
    }

    // --- Paper exams ---
    val papers = mutableStateListOf<Paper>()
    val draft = mutableStateListOf<String>()
    var paper by mutableStateOf<Paper?>(null); private set
    var step by mutableStateOf<PaperStep?>(null); private set
    var written by mutableIntStateOf(0); private set
    var importing by mutableStateOf(false); private set
    var revising by mutableStateOf(false); private set
    var paperError by mutableStateOf<String?>(null)
    val past = mutableStateListOf<Paper>()
    private var scanJob: Job? = null
    private var editJob: Job? = null

    fun addPages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        importing = true; paperError = null
        viewModelScope.launch {
            for (u in uris.take(MAX_PAGES - draft.size)) {
                val n = withContext(Dispatchers.IO) { runCatching { store.importImage(u) }.onFailure { android.util.Log.w("Nebras", "photo import failed", it) }.getOrNull() }
                if (n != null) draft.add(n) else paperError = "تعذّر فتح إحدى الصور."
            }
            importing = false
        }
    }
    fun dropPage(n: String) { draft.remove(n); viewModelScope.launch(disk) { store.image(n).delete() } }

    fun convert() {
        if (draft.isEmpty() || step != null) return
        val pages = draft.toList()
        paperError = null; written = 0; step = PaperStep.Reading
        scanJob = viewModelScope.launch {
            val job = coroutineContext[Job]!!
            try {
                val photos = pages.map(store::image)
                val sizes = withContext(Dispatchers.IO) { pages.map(store::size) }
                val doc = withContext(Dispatchers.IO) {
                    reader.read(photos, sizes, { job.isActive }) { n -> viewModelScope.launch { if (job.isActive) written = n } }
                }
                step = PaperStep.Checking
                // A failed review must not cost the teacher a finished transcription.
                val issues = try {
                    withContext(Dispatchers.IO) { reader.check(photos, doc) { job.isActive } }
                } catch (e: ClaudeProblem) { null } catch (e: JSONException) { null }
                val style = (vault.lastStyle + 1) % PaperStyle.entries.size
                vault.lastStyle = style
                draft.clear()
                val made = Paper(at = System.currentTimeMillis(), pages = pages, doc = doc, issues = issues.orEmpty(), reviewed = issues != null, look = Look(style = style))
                record(made)
                // Do not pull the teacher out of whatever they opened meanwhile; it waits in the list.
                if (stack.last() == Screen.Scan) { back(); openPaper(made) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ClaudeProblem) {
                paperError = e.message
            } catch (e: JSONException) {
                paperError = "لم تكتمل المعالجة. أعد المحاولة."
            } finally {
                if (scanJob === job) step = null
            }
        }
    }
    fun cancelScan() { scanJob?.cancel(); scanJob = null; step = null }
    fun cancelEdit() { editJob?.cancel(); editJob = null; revising = false }

    private fun keep(p: Paper) { paper = p; record(p) }
    private fun record(p: Paper) {
        val i = papers.indexOfFirst { it.id == p.id }
        if (i < 0) papers.add(0, p) else papers[i] = p
        viewModelScope.launch(disk) { store.save(p) }
    }

    fun openPaper(p: Paper) { cancelEdit(); past.clear(); paperError = null; paper = p; go(Screen.PaperView) }
    fun restyle(l: Look) { paper?.let { keep(it.copy(look = l)) } }

    /** Any change to the content goes through here, so it can be undone. */
    private fun change(p: Paper) { paper?.let { past.add(it) }; keep(p) }
    fun undo() { past.removeLastOrNull()?.let { old -> keep(old.copy(look = paper!!.look)) } }

    fun setText(path: String, v: String) {
        val p = paper ?: return
        change(p.copy(doc = Doc.set(p.doc, path, v), issues = p.issues.filter { it.path != path }))
    }
    fun dismiss(i: Issue) { paper?.let { change(it.copy(issues = it.issues - i)) } }

    /** Moving or removing questions shifts paths, so remarks are matched up again by the text they were about. */
    fun restructure(f: (JSONObject) -> JSONObject) {
        val p = paper ?: return
        val doc = f(p.doc)
        change(p.copy(doc = doc, issues = follow(p.issues, p.doc, doc)))
    }

    fun revise(request: String) {
        val p = paper ?: return
        if (revising || request.isBlank()) return
        revising = true; paperError = null
        editJob = viewModelScope.launch {
            val job = coroutineContext[Job]!!
            try {
                val doc = withContext(Dispatchers.IO) { reader.revise(p.doc, request.trim(), p.pages.map(store::size)) { job.isActive } }
                paper?.takeIf { it.id == p.id }?.let { now -> change(now.copy(doc = doc, issues = follow(now.issues, now.doc, doc))) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ClaudeProblem) {
                paperError = e.message
            } catch (e: JSONException) {
                paperError = "لم يكتمل التعديل. أعد المحاولة."
            } finally {
                if (editJob === job) revising = false
            }
        }
    }

    fun delete(p: Paper) {
        papers.removeAll { it.id == p.id }
        viewModelScope.launch(disk) { store.delete(p) }
    }

    // --- Owner ---
    suspend fun ping(): Result<String> = withContext(Dispatchers.IO) { runCatching { claude.ping() } }

    init {
        viewModelScope.launch {
            val (c, e) = withContext(Dispatchers.IO) { store.chats() to store.papers() }
            chats.addAll(c); papers.addAll(e)
        }
    }

    private companion object { const val RELOCK_MS = 120_000L }
}
