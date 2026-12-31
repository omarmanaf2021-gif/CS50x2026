package com.fasih.app

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.*
import androidx.core.app.ServiceCompat
import com.fasih.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** ضغط IMA ADPCM: ربع حجم الصوت الخام (نحو 40 م.ب للساعة)، وفكه لا يكلف المعالج شيئا. */
object Adpcm {
    const val RATE = 22050
    private val STEP = intArrayOf(7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767)
    private val MOVE = intArrayOf(-1, -1, -1, -1, 2, 4, 6, 8)

    fun encode(x: FloatArray): ByteArray { val o = ByteArray((x.size + 1) / 2); var p = 0; var ix = 0
        for (i in x.indices) { val s = STEP[ix]; var d = (x[i].coerceIn(-1f, 1f) * 32767).toInt() - p; var c = 0; if (d < 0) { c = 8; d = -d }
            var e = s shr 3; if (d >= s) { c = c or 4; d -= s; e += s }; if (d >= s shr 1) { c = c or 2; d -= s shr 1; e += s shr 1 }; if (d >= s shr 2) { c = c or 1; e += s shr 2 }
            p = (if (c and 8 != 0) p - e else p + e).coerceIn(-32768, 32767); ix = (ix + MOVE[c and 7]).coerceIn(0, 88); o[i / 2] = (o[i / 2].toInt() or (c shl (4 * (i and 1)))).toByte() }
        return o }

    fun decode(b: ByteArray, n: Int): FloatArray { val x = FloatArray(n); var p = 0; var ix = 0
        for (i in 0 until n) { val c = b[i / 2].toInt() shr (4 * (i and 1)) and 15; val s = STEP[ix]; var e = s shr 3
            if (c and 4 != 0) e += s; if (c and 2 != 0) e += s shr 1; if (c and 1 != 0) e += s shr 2
            p = (if (c and 8 != 0) p - e else p + e).coerceIn(-32768, 32767); ix = (ix + MOVE[c and 7]).coerceIn(0, 88); x[i] = p / 32768f }
        return x }

    private val FIR = FloatArray(63) { i -> val t = i - 31; val h = if (t == 0) .48 else sin(PI * .48 * t) / (PI * t); (h * (.54 + .46 * cos(PI * t / 31))).toFloat() }
    /** الأصوات الستة تولّد 44100؛ ننصّف المعدل بعد ترشيح ما فوق نصف المدى. */
    fun half(x: FloatArray) = FloatArray(x.size / 2) { i -> var s = 0f; for (k in FIR.indices) { val j = 2 * i + k - 31; if (j in x.indices) s += x[j] * FIR[k] }; s }
    fun normal(p: Pcm) = when (p.rate) { RATE -> p.samples; 2 * RATE -> half(p.samples); else -> error("rate ${p.rate}") }
}

/**
 * الصوت المحفوظ لكتاب بصوت واحد. البيانات تُلحق بآخر الملف، ولكل مقطع سجل ثابت الطول (جملة، موضع، عينات، أهو الأخير)،
 * فإن أُغلق التطبيق في أي لحظة بقي كل ما سبق صالحا.
 */
class AudioStore(private val dir: File, voice: String) {
    private class Seg(val off: Long, val n: Int)
    private val idx = File(dir, "$voice.idx"); private val dat = File(dir, "$voice.pcm")
    private val segs = HashMap<Int, ArrayList<Seg>>(); private val full = java.util.BitSet(); private val open = HashSet<Int>()

    init { if (idx.exists() && idx.length() % 17 != 0L) RandomAccessFile(idx, "rw").use { it.setLength(it.length() / 17 * 17) }      // سجل كُتب نصفه عند انقطاع
        if (idx.exists() && dat.exists()) java.io.DataInputStream(idx.inputStream().buffered()).use { d -> val max = dat.length()
        repeat((idx.length() / 17).toInt()) { val i = d.readInt(); val o = d.readLong(); val n = d.readInt(); val last = d.readByte().toInt() == 1
            if (n < 0) clear(i) else if (o + (n + 1) / 2 <= max) { if (i !in open) { clear(i); open.add(i) }; segs.getOrPut(i) { ArrayList() }.add(Seg(o, n)); if (last) { full.set(i); open.remove(i) } } }
        }; open.toList().forEach { clear(it); record(it, 0, -1, true) } }          // جملة لم يكتمل حفظها: تُلغى ويُسجّل ذلك

    private fun clear(i: Int) { segs.remove(i); full.clear(i); open.remove(i) }
    @Synchronized fun has(i: Int) = full[i]
    @Synchronized fun missing(from: Int) = full.nextClearBit(from)
    @Synchronized fun count(total: Int) = full.get(0, maxOf(0, total)).cardinality()
    @Synchronized fun parts(i: Int) = segs[i]?.size ?: 0
    val bytes get() = dat.length()

    /** [first] أول مقطع من الجملة، و[last] آخره. */
    @Synchronized fun put(i: Int, x: FloatArray, first: Boolean = true, last: Boolean = true) {
        dir.mkdirs(); if (first) clear(i); val o = dat.length()
        java.io.FileOutputStream(dat, true).use { it.write(Adpcm.encode(x)) }; record(i, o, x.size, last)
        segs.getOrPut(i) { ArrayList() }.add(Seg(o, x.size)); if (last) full.set(i)
    }
    private fun record(i: Int, o: Long, n: Int, last: Boolean) = java.io.FileOutputStream(idx, true).use { it.write(java.nio.ByteBuffer.allocate(17).putInt(i).putLong(o).putInt(n).put(if (last) 1 else 0).array()) }
    @Synchronized fun drop(i: Int) { if (segs.containsKey(i)) { clear(i); record(i, 0, -1, true) } }
    fun read(i: Int, part: Int): FloatArray? { val s = synchronized(this) { segs[i]?.getOrNull(part) } ?: return null
        val b = ByteArray((s.n + 1) / 2); RandomAccessFile(dat, "r").use { it.seek(s.off); it.readFully(b) }; return Adpcm.decode(b, s.n) }
    @Synchronized fun delete() { segs.clear(); full.clear(); idx.delete(); dat.delete() }

    companion object {
        private val open = HashMap<String, AudioStore>()
        @Synchronized fun of(lib: Library, id: String, v: Voice) = open.getOrPut("$id/${v.id}") { AudioStore(lib.audio(id), v.id) }
        @Synchronized fun forget(id: String) { open.keys.removeAll { it.startsWith("$id/") } }
    }
}

/** يجهّز صوت الكتاب المفتوح كله ويحفظه على الهاتف، بدءا مما يسمعه المستخدم الآن. */
object Maker {
    data class State(val doc: String? = null, val title: String = "", val voice: Voice = VOICES[0], val ready: Int = 0, val progress: Float = 0f, val running: Boolean = false, val done: Boolean = false, val eta: Long = -1, val line: String = "", val error: String? = null)
    val state = MutableStateFlow(State())
    @Volatile var want = 0
    private lateinit var app: Context; private val lib get() = (app as FasihApp).library
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO); private var job: Job? = null

    fun init(c: Context) { app = c }
    fun store(d: String, v: Voice) = AudioStore.of(lib, d, v)

    /** يعرض حالة ما جُهّز من قبل، ويكمله إن كان ناقصا. */
    fun attach(resume: Boolean = true) { val r = Reader.state.value; val d = r.doc ?: return; if (state.value.doc == d.id && state.value.voice == r.voice && state.value.running) return
        stop(); val s = store(d.id, r.voice); val n = s.count(r.items.size); state.value = State(d.id, d.title, r.voice, n, share(n, r), done = complete(s, r)); if (resume && n > 0 && !state.value.done) start() }

    @Synchronized fun start() {
        val r = Reader.state.value; val d = r.doc ?: return; val v = r.voice; val s = state.value
        if (s.running && s.doc == d.id && s.voice == v) return
        job?.cancel(); val st = store(d.id, v); if (complete(st, r)) { state.value = State(d.id, d.title, v, r.items.size, 1f, done = true); return }
        val n = st.count(r.items.size); state.value = State(d.id, d.title, v, n, share(n, r), true)
        lib.edit(d.id) { it.copy(voice = v.id) }
        runCatching { app.startForegroundService(Intent(app, MakerService::class.java)) }
        job = scope.launch { try { run(d, v, st) } catch (e: CancellationException) { throw e } catch (e: Throwable) { android.util.Log.e("Fasih", "maker", e)
            state.update { it.copy(running = false, error = if (e is java.io.IOException) "مساحة الهاتف لا تكفي لحفظ الصوت." else if (e is OutOfMemoryError) "ذاكرة الهاتف لا تكفي لهذا الصوت." else "توقف تجهيز الصوت: ${e.message}") } } }
    }
    @Synchronized fun stop() { job?.cancel(); job = null; state.update { it.copy(running = false) }; note() }

    private fun complete(s: AudioStore, r: ReaderState) = !r.more && r.items.isNotEmpty() && s.missing(0) >= r.items.size
    private fun share(n: Int, r: ReaderState) = if (r.items.isEmpty()) 0f else n.toFloat() / r.items.size * (if (r.more) Book.read else 1f)
    /** نسبة الجاهز تُحفظ مع الكتاب لتظهر في المكتبة. */
    private fun note() { val s = state.value; val d = s.doc ?: return; lib.edit(d) { it.copy(voice = s.voice.id, ready = if (s.done) 100 else (s.progress * 100).toInt().coerceAtMost(99)) } }

    private suspend fun run(d: DocMeta, v: Voice, st: AudioStore) = coroutineScope {
        val t0 = SystemClock.elapsedRealtime(); var made = 0L; var fails = 0; var k = 0
        while (true) {
            ensureActive(); val r = Reader.state.value; if (r.doc?.id != d.id) return@coroutineScope
            if (complete(st, r)) break
            var i = st.missing(want.coerceIn(0, r.items.size)); if (i >= r.items.size) i = st.missing(0)
            if (i >= r.items.size) { delay(100); continue }                                       // ننتظر بقية صفحات PDF
            dirty.remove(i); val now0 = Reader.state.value; if (now0.doc?.id != d.id || i >= now0.items.size) continue
            val u = now0.items[i]; val raw = now0.texts[u.paragraph].substring(u.start, u.end)
            state.update { it.copy(line = raw) }
            // إن كان المستمع ينتظر هذه الجملة نقسمها ليصله أولها سريعا
            val parts = (if (i == want && r.playing && r.loading) SpeechText.quickStart(raw) else listOf(raw)).filter { it.any(Char::isLetterOrDigit) }.ifEmpty { listOf(raw) }
            try { parts.forEachIndexed { q, x -> ensureActive(); val t = if (now0.done[u.paragraph]) x else Tashkeel.get(app).diacritize(x)
                val pcm = Adpcm.normal(Synth.speak(app, SpeechText.prepare(t, v.sid < 0), v, 1f)); ensureActive()
                if (dirty.remove(i)) return@forEachIndexed                                        // عدّل المستخدم الكلمة أثناء نطقها
                if (st.parts(i) == q || q == 0) st.put(i, pcm, q == 0, q == parts.lastIndex) }; fails = 0
            } catch (e: CancellationException) { throw e } catch (e: java.io.IOException) { throw e } catch (e: Exception) { if (++fails >= 3) throw e; android.util.Log.w("Fasih", "skip $i", e); st.put(i, FloatArray(0)) }
            made += raw.length; val now = Reader.state.value; val n = st.count(now.items.size)
            var left = 0L; if (k % 4 == 0) for (q in now.items.indices) if (!st.has(q)) left += now.items[q].end - now.items[q].start
            val eta = if (made < 60 || k % 4 != 0) state.value.eta else ((SystemClock.elapsedRealtime() - t0) / 1000.0 / made * left / (if (now.more) Book.read.coerceAtLeast(.02f) else 1f)).toLong()
            state.update { it.copy(ready = n, progress = maxOf(it.progress, share(n, now)), eta = eta) }; if (++k % 10 == 0) note()
        }
        state.update { it.copy(ready = Reader.state.value.items.size, progress = 1f, running = false, done = true, eta = 0, line = "") }; note()
    }

    private val dirty = java.util.Collections.synchronizedSet(HashSet<Int>())
    /** كلمات عُدّلت: صوت جملها يُعاد في كل الأصوات المحفوظة. */
    fun invalidate(id: String, paragraphs: Set<Int>) { val r = Reader.state.value; if (r.doc?.id != id || paragraphs.isEmpty()) return
        val ix = r.items.indices.filter { r.items[it].paragraph in paragraphs }; dirty.addAll(ix)
        for (v in VOICES) if (File(lib.audio(id), "${v.id}.idx").exists()) store(id, v).let { s -> ix.forEach(s::drop) }
        if (state.value.doc == id && state.value.done) { state.update { it.copy(done = false) }; start() } }

    /** للتصدير: ينتظر اكتمال الصوت. */
    suspend fun finish(progress: (Float) -> Unit) { start(); while (true) { val s = state.value; if (s.done) return; s.error?.let { e -> if (!s.running) { state.update { it.copy(error = null) }; throw UserError(e) } }; if (!s.running) throw UserError("توقف تجهيز الصوت."); progress(s.progress); delay(150) } }
    fun remove(id: String, v: Voice) { if (state.value.doc == id && state.value.voice == v) stop(); store(id, v).delete(); if (state.value.doc == id && state.value.voice == v) { state.value = State(id, state.value.title, v); lib.edit(id) { it.copy(ready = 0) } } }
}

/** يبقي التجهيز مستمرا والشاشة مطفأة، ويعرض نسبته في الإشعارات. */
class MakerService : Service() {
    private val scope = MainScope(); private lateinit var lock: PowerManager.WakeLock
    private val nm get() = getSystemService(NotificationManager::class.java)
    private var last = 0; private var making: Pair<String?, Voice>? = null
    override fun onBind(i: Intent?) = null
    override fun onCreate() { super.onCreate()
        nm.createNotificationChannel(NotificationChannel("make", "تجهيز الصوت", NotificationManager.IMPORTANCE_LOW)); nm.createNotificationChannel(NotificationChannel("ready", "اكتمال الصوت", NotificationManager.IMPORTANCE_DEFAULT))
        lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fasih:make").apply { setReferenceCounted(false) }
        scope.launch { Maker.state.map { Triple((it.progress * 100).toInt(), it.running, it.title) }.distinctUntilChanged().collect { (_, on, _) -> val s = Maker.state.value; if (on) { making = s.doc to s.voice; if (last > 0) nm.notify(2, note()) } else {
            if (s.done && making == s.doc to s.voice) nm.notify(3, base("ready").setContentTitle("اكتمل «${s.title}»").setContentText("بصوت ${s.voice.name}، محفوظ على هاتفك").setAutoCancel(true).build()); end() } } }
    }
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        last = id; if (i?.action == "stop") Maker.stop()
        ServiceCompat.startForeground(this, 2, note(), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        if (Maker.state.value.running) lock.acquire(12 * 3600_000L) else end()
        return START_NOT_STICKY
    }
    /** أندرويد 15 يحد هذه الخدمة بست ساعات؛ يستمر العمل ما دام التطبيق مفتوحا. */
    override fun onTimeout(startId: Int, type: Int) = end()
    /** لا نوقف الخدمة إن وصلها طلب بدء أحدث، وإلا أغلق النظام التطبيق. */
    private fun end() { if (last == 0) return; ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf(last) }
    private fun base(ch: String) = Notification.Builder(this, ch).setSmallIcon(R.drawable.ic_note).setColor(0xFF0E4A45.toInt()).setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
    private fun note() = Maker.state.value.let { s -> val p = (s.progress * 100).toInt(); base("make").setContentTitle("تجهيز «${s.title}»").setContentText("$p٪ بصوت ${s.voice.name}").setProgress(100, p, p == 0).setOngoing(true).setOnlyAlertOnce(true)
        .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, "إيقاف مؤقت", PendingIntent.getForegroundService(this, 7, Intent(this, MakerService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)).build()).build() }
    override fun onDestroy() { scope.cancel(); if (lock.isHeld) lock.release(); super.onDestroy() }
}
