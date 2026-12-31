package com.fasih.app

import android.content.Context
import com.fasih.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.BitSet

/**
 * الكتاب المفتوح. يُعرض ويُقرأ فورا، بينما تُستخرج بقية صفحاته وتُشكّل في الخلفية بدءا من موضع القارئ.
 * القارئ لا ينتظر هذا العمل: الجملة التي لم يصلها التشكيل يشكّلها وحدها قبل نطقها.
 */
object Book {
    data class State(val doc: DocMeta? = null, val texts: List<String> = emptyList(), val done: BitSet = BitSet(), val more: Boolean = false, val share: Float = 1f, val error: String? = null) {
        val complete get() = !more && done.nextClearBit(0) >= texts.size }

    val state = MutableStateFlow(State())
    @Volatile var focus = 0
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var app: Context; private val lib get() = (app as FasihApp).library
    private var job: Job? = null; private var next = -1; private var carry = ""; private val gate = kotlinx.coroutines.sync.Mutex()

    val running get() = job?.isActive == true

    fun init(c: Context) { app = c }

    suspend fun open(id: String) = withContext(Dispatchers.Default) { gate.lock(); try {
        if (state.value.doc?.id == id && job?.isActive == true || state.value.doc?.id == id && state.value.complete) return@withContext
        job?.cancelAndJoin(); save()
        val d = lib.meta(id); val r = lib.load(id); val items = SpeechText.split(r.texts); next = r.next; carry = r.carry
        focus = items.getOrNull(d.pos)?.paragraph ?: 0
        state.value = State(d, r.texts, r.done, r.next >= 0).let { it.copy(share = share(it)) }
        Reader.open(d, r.texts, items, r.done, r.next >= 0)
        if (!state.value.complete) job = scope.launch { try { run(id) } catch (e: CancellationException) { throw e } catch (e: Throwable) { android.util.Log.e("Fasih", "book", e)
            state.update { it.copy(more = false, error = if (e is OutOfMemoryError) "ذاكرة الهاتف لا تكفي لإكمال هذا الملف." else "توقف تجهيز الملف: ${e.message}") }; Reader.sync(emptyList(), state.value) } }
    } finally { gate.unlock() } }

    suspend fun close(id: String) { if (state.value.doc?.id == id) { job?.cancelAndJoin(); state.value = State() } }

    private suspend fun run(id: String) = coroutineScope {
        val me = coroutineContext.job; var saved = System.currentTimeMillis(); var size = 60
        // المستمع أولى بالمعالج: ننتظر إن كان واقفا على جملة لم تجهز
        val yieldToVoice = { while (Synth.active && Reader.state.value.loading && !me.isCancelled) Thread.sleep(20) }
        val pdf = if (next >= 0) PdfText(app, lib.pdf(id).readBytes(), carry) else null
        try {
            while (!state.value.complete) {
                ensureActive(); yieldToVoice()
                if (pdf != null && next >= 0) {
                    val add = pdf.read(next, next + 2); next += 2; if (next >= pdf.pages) next = -1; carry = pdf.carry
                    val s = state.updateAndGet { it.with(it.texts + add, it.done.plus(it.texts.size, add, it.doc?.raw == true), next >= 0, pdf.pages) }
                    Reader.sync(emptyList(), s)
                }
                val s = state.value; val batch = pick(s, size)
                if (batch.isNotEmpty()) {
                    val out = Tashkeel.get(app).diacritize(batch.map { s.texts[it] }, { me.isCancelled }) { yieldToVoice() }
                    apply(batch, s.texts, out)
                }
                size = if (Reader.state.value.playing) 120 else 400
                if (System.currentTimeMillis() - saved > 15000) { save(); saved = System.currentTimeMillis() }
            }
        } finally { pdf?.close() }
        save(); lib.pdf(id).delete(); lib.edit(id) { m -> m.copy(words = count(state.value.texts)) }
    }

    /** فقرات لم تُشكّل، من موضع القارئ إلى الأخير ثم من الأول. */
    private fun pick(s: State, words: Int): List<Int> {
        val out = ArrayList<Int>(); var n = 0; val f = focus.coerceIn(0, maxOf(0, s.texts.size - 1))
        for (r in listOf(f until s.texts.size, 0 until f)) { var i = s.done.nextClearBit(r.first)
            while (i <= r.last && n < words) { out.add(i); n += s.texts[i].length / 5 + 1; i = s.done.nextClearBit(i + 1) } }
        return out
    }

    /** إن عدّل المستخدم الفقرة أثناء تشكيلها فتعديله أولى، ونعيدها في الدورة التالية. */
    private fun apply(ix: List<Int>, from: List<String>, out: List<String>) {
        var hit = emptyList<Int>()
        val s = state.updateAndGet { s -> hit = ix.filter { s.texts[it] === from[it] }; val t = s.texts.toMutableList(); val d = s.done.clone() as BitSet
            ix.forEachIndexed { k, i -> if (t[i] === from[i]) { t[i] = out[k]; d.set(i) } }; s.with(t, d, s.more, pages = 0) }
        Reader.sync(hit, s)
    }
    fun edit(f: (List<String>) -> List<String>) { val old = state.value.texts; val s = state.updateAndGet { it.copy(texts = f(it.texts)) }
        val ch = s.texts.indices.filter { s.texts[it] !== old[it] }; Reader.sync(ch, s); s.doc?.let { Maker.invalidate(it.id, ch.toSet()) }; scope.launch { save() } }

    /** قبل الحفظ والتصدير: ينتظر اكتمال التشكيل. */
    suspend fun finish(progress: (Float) -> Unit) { while (!state.value.complete) { if (job?.isActive != true) { if (state.value.complete) return; throw UserError("لم يكتمل تجهيز الملف. أعد فتحه ثم حاول مرة أخرى.") }; progress(state.value.share); delay(150) } }

    private suspend fun save() = withContext(NonCancellable + Dispatchers.IO) { val s = state.value; val d = s.doc ?: return@withContext; runCatching { lib.store(d.id, Stored(s.texts, s.done, next, carry)) }; Unit }

    private var pages = 0
    private fun State.with(t: List<String>, d: BitSet, m: Boolean, pages: Int) = copy(texts = t, done = d, more = m).also { if (pages > 0) this@Book.pages = pages }.let { it.copy(share = share(it)) }
    /** نسبة ما استُخرج من صفحات PDF. */
    val read get() = if (next >= 0 && pages > 0) next.toFloat() / pages else if (state.value.more) .1f else 1f
    private fun share(s: State): Float { val read = if (next >= 0 && pages > 0) next.toFloat() / pages else if (s.more) 0f else 1f; return if (s.texts.isEmpty()) 0f else read * s.done.cardinality() / s.texts.size }
    fun count(t: List<String>) = t.sumOf { x -> x.split(' ', '\n').count { it.isNotBlank() } }
}

/** فقرات بلا حروف عربية لا تحتاج تشكيلا، ولا يُشكَّل شيء إن كان النص يُقرأ كما هو ([raw]). */
fun BitSet.plus(at: Int, t: List<String>, raw: Boolean = false): BitSet = (clone() as BitSet).also { b -> t.forEachIndexed { i, x -> if (raw || !Arabic.hasArabic(x)) b.set(at + i) } }
