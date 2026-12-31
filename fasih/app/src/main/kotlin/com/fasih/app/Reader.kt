package com.fasih.app

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.*
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.*
import androidx.core.app.ServiceCompat
import com.fasih.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class ReaderState(val doc: DocMeta? = null, val texts: List<String> = emptyList(), val done: java.util.BitSet = java.util.BitSet(), val more: Boolean = false, val items: List<Utterance> = emptyList(), val index: Int = 0, val playing: Boolean = false, val loading: Boolean = false, val voice: Voice = VOICES[0], val preview: Voice? = null, val speed: Float = 1f, val error: String? = null)

/** قارئ واحد للتطبيق كله: يشغّل الصوت المحفوظ جملة جملة، وإن وصل إلى جملة لم تجهز انتظرها. */
object Reader {
    val state = MutableStateFlow(ReaderState())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var app: Context; private lateinit var prefs: SharedPreferences
    private var job: Job? = null; private var focus: AudioFocusRequest? = null
    /** شدة الصوت المسموع الآن (0..1)، لرسم الموجة. */
    @Volatile var level = 0f; private set
    private val audio get() = app.getSystemService(AudioManager::class.java)
    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

    fun init(c: Context) {
        app = c; prefs = c.getSharedPreferences("reader", 0)
        state.value = ReaderState(voice = VOICES.firstOrNull { it.id == prefs.getString("voice", "") } ?: VOICES[0], speed = prefs.getFloat("speed", 1f))
    }

    /** [items] تقسيم النص. [done] الفقرات المشكولة، و[more] هل بقيت صفحات تُستخرج. */
    fun open(d: DocMeta, t: List<String>, items: List<Utterance> = SpeechText.split(t), done: java.util.BitSet = java.util.BitSet().apply { set(0, t.size) }, more: Boolean = false) {
        pause(); Maker.stop(); finished = !more && items.size > 1 && d.pos >= items.size - 1      // كتاب خُتم من قبل يبدأ من أوله
        state.update { s -> s.copy(doc = d, voice = VOICES.firstOrNull { it.id == d.voice } ?: s.voice, texts = t, done = done, more = more, items = items, index = d.pos.coerceIn(0, maxOf(0, items.size - 1)), error = null) }
    }

    /** نص تغيّر أثناء القراءة (اكتمل تشكيل فقرات، أو أُضيفت صفحات، أو عُدّلت كلمة). الحركات لا تغيّر عدد الجمل فيبقى الموضع صحيحا. */
    fun sync(changed: List<Int>, b: Book.State) = state.update { s ->
        if (s.doc?.id != b.doc?.id) return@update s
        val it = ArrayList(s.items); var same = true
        for (p in changed) {
            val n = SpeechText.split(listOf(b.texts[p])); val a = it.binarySearchBy(p) { u -> u.paragraph }.let { k -> var q = k; while (q > 0 && it[q - 1].paragraph == p) q--; q }
            if (n.isEmpty() && a < 0) continue
            if (a < 0 || a + n.size > it.size || n.indices.any { k -> it[a + k].paragraph != p } || it.getOrNull(a + n.size)?.paragraph == p) { same = false; break }
            n.forEachIndexed { k, u -> it[a + k] = u.copy(paragraph = p) }
        }
        if (same) SpeechText.split(b.texts.subList(s.texts.size.coerceAtMost(b.texts.size), b.texts.size)).forEach { u -> it.add(u.copy(paragraph = u.paragraph + s.texts.size)) }
        val items = if (same) it else SpeechText.split(b.texts)
        s.copy(texts = b.texts, done = b.done, more = b.more, items = items, index = s.index.coerceIn(0, maxOf(0, items.size - 1)))
    }

    fun toggle() = if (state.value.playing) pause() else play()
    fun seek(i: Int) { val p = state.value.playing; stopJob(); finished = false; state.update { it.copy(index = i.coerceIn(0, maxOf(0, it.items.size - 1))) }; Maker.want = state.value.index; persist(); if (p) play() }
    fun voice(v: Voice) { prefs.edit().putString("voice", v.id).apply(); if (v != state.value.voice) restart { it.copy(voice = v) }; Maker.attach(); if (!state.value.playing) scope.launch(Dispatchers.IO) { Synth.warm(app, v) } }
    fun speed(f: Float) { prefs.edit().putFloat("speed", f).apply(); state.update { it.copy(speed = f) }; track?.let { tune(it) } }
    private fun restart(f: (ReaderState) -> ReaderState) { val p = state.value.playing; stopJob(); state.update(f); if (p) play() }

    fun pause() { stopJob(); state.update { it.copy(playing = false, loading = false, preview = null) }; level = 0f; focus?.let { audio.abandonAudioFocusRequest(it) }; focus = null; if (state.value.doc != null) persist() }
    fun close() { pause(); Maker.stop(); Maker.state.value = Maker.State(); state.update { it.copy(doc = null, items = emptyList(), index = 0) } }
    private fun stopJob() { job?.cancel(); job = null }
    private fun persist() { val s = state.value; val d = s.doc ?: return; val lib = (app as FasihApp).library
        scope.launch(Dispatchers.IO) { lib.edit(d.id) { it.copy(pos = s.index, total = s.items.size) } } }

    fun play() {
        val s = state.value; if (s.items.isEmpty()) return
        stopJob(); val start = if (s.index >= s.items.size - 1 && s.items.size > 1 && !s.playing && s.index != 0 && finished) 0 else s.index; finished = false
        val r = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs).setOnAudioFocusChangeListener { if (it < 0) pause() }.build()
        if (focus == null) { if (audio.requestAudioFocus(r) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return; focus = r }
        state.update { it.copy(playing = true, loading = true, index = start, error = null) }
        Maker.want = start
        runCatching { app.startForegroundService(Intent(app, ReaderService::class.java)) }
        job = scope.launch(Dispatchers.IO) {
            var tr: AudioTrack? = null; var i = start
            try {
                val store = Maker.store(s.doc!!.id, s.voice)
                while (true) {
                    ensureActive(); val now = state.value; if (i >= now.items.size) { if (!now.more) break; wait(); continue }
                    Maker.want = i; Book.focus = now.items[i].paragraph; var k = 0
                    while (true) {
                        val x = store.read(i, k)
                        if (x == null) { if (store.has(i)) break; Maker.state.value.let { m -> if (!m.running) { m.error?.let { e -> Maker.state.update { it.copy(error = null) }; throw UserError(e) }; Maker.start() } }; wait(); continue }
                        val t = tr ?: newTrack(Adpcm.RATE).also { tr = it; track = it; tune(it); it.play() }
                        if (state.value.index != i || state.value.loading) state.update { it.copy(index = i, loading = false) }
                        write(t, x); k++
                    }
                    if (state.value.index != i) state.update { it.copy(index = i) }
                    tr?.let { write(it, FloatArray(Adpcm.RATE * (state.value.items.getOrNull(i)?.pauseMs ?: 0) / 1000)) }
                    if (++i % 5 == 0) persist()
                }
                tr?.let { it.stop(); delay(600) }
                finished = true; level = 0f; withContext(NonCancellable) { state.update { it.copy(playing = false, loading = false) }; persist() }
            } catch (e: CancellationException) { throw e }
            catch (e: Throwable) { android.util.Log.e("Fasih", "tts", e); state.update { it.copy(playing = false, loading = false, error = (e as? UserError)?.message ?: "تعذر تشغيل الصوت: ${e.message}") } }
            finally { if (track === tr) track = null; tr?.let { runCatching { it.pause(); it.flush() }; it.release() } }
        }
    }
    @Volatile private var finished = false; @Volatile private var track: AudioTrack? = null
    private suspend fun wait() { if (!state.value.loading) state.update { it.copy(loading = true) }; level = 0f; delay(40) }
    /** السرعة تُغيَّر عند التشغيل دون تغيير طبقة الصوت، فلا يُعاد تجهيز شيء. */
    private fun tune(t: AudioTrack) { runCatching { t.playbackParams = PlaybackParams().setSpeed(state.value.speed).setPitch(1f) } }

    private fun newTrack(rate: Int) = AudioTrack.Builder().setAudioAttributes(attrs)
        .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setBufferSizeInBytes(maxOf(AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT) * 2, rate) / 4 * 4 + 4).build()   // لا بد أن يقبل القسمة على 4

    private suspend fun write(t: AudioTrack, x: FloatArray) { var p = 0
        while (p < x.size) { currentCoroutineContext().ensureActive(); val m = minOf(1024, x.size - p); var e = 0f; for (q in p until p + m step 4) e += x[q] * x[q]
            val n = t.write(x, p, m, AudioTrack.WRITE_BLOCKING); if (n < 0) error("audio $n"); if (n == 0) return; p += n; level = level * .55f + (kotlin.math.sqrt(e * 4 / m) * 4f).coerceAtMost(1f) * .45f } }

    /** عينة مسجلة لكل صوت داخل التطبيق، فتُسمع فورا. */
    fun preview(v: Voice) { pause(); state.update { it.copy(preview = v) }; job = scope.launch(Dispatchers.IO) {
        var t: AudioTrack? = null
        try { val b = app.assets.open("previews/${v.id}.bin").use { it.readBytes() }; t = newTrack(Adpcm.RATE); t.play(); write(t, Adpcm.decode(b, b.size * 2)); t.stop(); delay(400) }
        catch (e: CancellationException) { throw e } catch (e: Throwable) { android.util.Log.e("Fasih", "preview", e) }
        finally { t?.release(); level = 0f; state.update { if (it.preview == v) it.copy(preview = null) else it } } } }
}

/** يبقي القراءة تعمل والشاشة مطفأة، مع أزرار التحكم في الإشعار والسماعة. */
class ReaderService : Service() {
    private val scope = MainScope(); private lateinit var session: MediaSession; private lateinit var lock: PowerManager.WakeLock
    private val noisy = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = Reader.pause() }

    override fun onBind(i: Intent?) = null
    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("read", "القراءة الصوتية", NotificationManager.IMPORTANCE_LOW))
        lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fasih:read").apply { setReferenceCounted(false) }
        session = MediaSession(this, "fasih").apply { isActive = true; setCallback(object : MediaSession.Callback() {
            override fun onPlay() = Reader.play(); override fun onPause() = Reader.pause(); override fun onStop() = Reader.pause()
            override fun onSkipToNext() = Reader.seek(Reader.state.value.index + 1); override fun onSkipToPrevious() = Reader.seek(Reader.state.value.index - 1) }) }
        androidx.core.content.ContextCompat.registerReceiver(this, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        scope.launch { Reader.state.map { Triple(it.playing, it.doc?.title, it.index) }.distinctUntilChanged().drop(1).collect { update(it.first) } }
    }
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        when (i?.action) { "toggle" -> Reader.toggle(); "next" -> Reader.seek(Reader.state.value.index + 1); "prev" -> Reader.seek(Reader.state.value.index - 1) }
        ServiceCompat.startForeground(this, 1, notification(), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0)
        update(Reader.state.value.playing); return START_NOT_STICKY
    }
    private fun update(playing: Boolean) {
        if (playing) lock.acquire(6 * 3600_000L) else if (lock.isHeld) lock.release()
        val s = Reader.state.value
        session.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, s.doc?.title ?: "").putString(MediaMetadata.METADATA_KEY_ARTIST, "بصوت ${s.voice.name}").build())
        session.setPlaybackState(PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS)
            .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f).build())
        getSystemService(NotificationManager::class.java).notify(1, notification())
        if (!playing) { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH); if (s.doc == null) { getSystemService(NotificationManager::class.java).cancel(1); stopSelf() } }
    }
    private fun act(icon: Int, t: String, a: String) = Notification.Action.Builder(Icon.createWithResource(this, icon), t,
        PendingIntent.getForegroundService(this, a.hashCode(), Intent(this, ReaderService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE)).build()
    private fun notification(): Notification { val s = Reader.state.value
        return Notification.Builder(this, "read").setSmallIcon(R.drawable.ic_note).setContentTitle(s.doc?.title ?: "فصيح").setContentText("بصوت ${s.voice.name} — ${s.index + 1} من ${s.items.size}")
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).setOngoing(s.playing).setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(act(android.R.drawable.ic_media_previous, "السابق", "prev")).addAction(act(if (s.playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play, if (s.playing) "إيقاف" else "تشغيل", "toggle"))
            .addAction(act(android.R.drawable.ic_media_next, "التالي", "next")).setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, 2)).build() }
    override fun onDestroy() { scope.cancel(); unregisterReceiver(noisy); session.release(); if (lock.isHeld) lock.release(); super.onDestroy() }
}
