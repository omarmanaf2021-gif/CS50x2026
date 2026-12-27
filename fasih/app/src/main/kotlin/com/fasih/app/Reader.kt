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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*

data class ReaderState(val doc: DocMeta? = null, val texts: List<String> = emptyList(), val done: java.util.BitSet = java.util.BitSet(), val more: Boolean = false, val slow: Boolean = false, val items: List<Utterance> = emptyList(), val index: Int = 0, val playing: Boolean = false, val loading: Boolean = false, val voice: Voice = VOICES[0], val speed: Float = 1f, val error: String? = null)

/** قارئ واحد للتطبيق كله: يولّد الجمل مسبقا في الخلفية ويشغّلها متصلة. */
object Reader {
    val state = MutableStateFlow(ReaderState())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var app: Context; private lateinit var prefs: SharedPreferences
    private var job: Job? = null; private var focus: AudioFocusRequest? = null
    private val cache = object : LinkedHashMap<String, Pcm>(16, .75f, true) { override fun removeEldestEntry(e: Map.Entry<String, Pcm>) = size > 8 }
    private val audio get() = app.getSystemService(AudioManager::class.java)
    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

    fun init(c: Context) {
        app = c; prefs = c.getSharedPreferences("reader", 0)
        state.value = ReaderState(voice = VOICES.firstOrNull { it.id == prefs.getString("voice", "") } ?: VOICES[0], speed = prefs.getFloat("speed", 1f))
    }

    /** [items] تقسيم النص. [done] الفقرات المشكولة، و[more] هل بقيت صفحات تُستخرج. */
    fun open(d: DocMeta, t: List<String>, items: List<Utterance> = SpeechText.split(t), done: java.util.BitSet = java.util.BitSet().apply { set(0, t.size) }, more: Boolean = false) {
        pause(); synchronized(cache) { cache.clear() }
        state.update { s -> s.copy(doc = d, texts = t, done = done, more = more, items = items, index = d.pos.coerceIn(0, maxOf(0, items.size - 1)), error = null) }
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
    fun seek(i: Int) { val p = state.value.playing; stopJob(); state.update { it.copy(index = i.coerceIn(0, maxOf(0, it.items.size - 1))) }; persist(); if (p) play() }
    fun voice(v: Voice) { prefs.edit().putString("voice", v.id).apply(); restart { it.copy(voice = v, slow = v.sid >= 0 && Synth.slow) }; if (!state.value.playing) scope.launch(Dispatchers.IO) { Synth.warm(app, v) } }
    fun speed(f: Float) { prefs.edit().putFloat("speed", f).apply(); restart { it.copy(speed = f) } }
    private fun restart(f: (ReaderState) -> ReaderState) { val p = state.value.playing; stopJob(); state.update(f); if (p) play() }

    fun pause() { stopJob(); state.update { it.copy(playing = false, loading = false) }; focus?.let { audio.abandonAudioFocusRequest(it) }; focus = null; if (state.value.doc != null) persist() }
    fun close() { pause(); state.update { it.copy(doc = null, items = emptyList(), index = 0) } }
    private fun stopJob() { job?.cancel(); job = null }
    private fun persist() { val s = state.value; val d = s.doc ?: return; val lib = (app as FasihApp).library
        scope.launch(Dispatchers.IO) { lib.edit(d.id) { it.copy(pos = s.index, total = s.items.size) } } }

    private fun speak(text: String, par: Int, s: ReaderState): Pcm {
        val t = if (s.done[par]) text else Tashkeel.get(app).diacritize(text)        // لم يصلها التشكيل بعد: نشكّل هذه الجملة وحدها الآن
        return Synth.speak(app, SpeechText.prepare(t, s.voice.sid < 0), s.voice, s.speed)
    }
    private class Part(val i: Int, val pcm: Pcm, val last: Boolean)

    fun play() {
        val s = state.value; if (s.items.isEmpty()) return
        stopJob(); val start = if (s.index >= s.items.size - 1 && s.items.size > 1 && !s.playing && s.index != 0 && finished) 0 else s.index; finished = false
        val r = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs).setOnAudioFocusChangeListener { if (it < 0) pause() }.build()
        if (focus == null) { if (audio.requestAudioFocus(r) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return; focus = r }
        state.update { it.copy(playing = true, loading = true, index = start, error = null) }
        runCatching { app.startForegroundService(Intent(app, ReaderService::class.java)) }
        job = scope.launch(Dispatchers.IO) {
            var track: AudioTrack? = null; val ch = Channel<Part>(3)
            try {
                launch { var i = start
                    while (true) {
                        ensureActive(); val now = state.value
                        if (i >= now.items.size) { if (!now.more) break; delay(100); continue }
                        val u = now.items[i]; val key = "${s.voice.id}|${s.speed}|$i|${now.texts[u.paragraph].substring(u.start, u.end).let(Arabic::strip).hashCode()}"
                        val hit = synchronized(cache) { cache[key] }
                        if (hit != null) ch.send(Part(i, hit, true)) else {
                            val text = now.texts[u.paragraph].substring(u.start, u.end); val parts = if (i == start) SpeechText.quickStart(text).filter { x -> x.any(Char::isLetterOrDigit) } else listOf(text)
                            parts.forEachIndexed { k, x -> ensureActive(); val p = speak(x, u.paragraph, now.copy(voice = s.voice, speed = s.speed))
                                if (parts.size == 1) synchronized(cache) { cache[key] = p }; ch.send(Part(i, p, k == parts.lastIndex)) }
                        }
                        state.update { it.copy(slow = s.voice.sid >= 0 && Synth.slow) }; i++
                    }
                    ch.close() }
                for (x in ch) {
                    val i = x.i; val p = x.pcm; val tr = track ?: newTrack(p.rate).also { track = it; it.play() }
                    ensureActive(); if (state.value.index != i || state.value.loading) state.update { it.copy(index = i, loading = false) }; Book.focus = state.value.items.getOrNull(i)?.paragraph ?: 0; if (i % 5 == 0) persist()
                    write(tr, p.samples); if (x.last) write(tr, FloatArray((p.rate * (state.value.items.getOrNull(i)?.pauseMs ?: 0) / 1000 / s.speed).toInt()))
                    if (ch.isEmpty && (i < state.value.items.size - 1 || !x.last)) state.update { it.copy(loading = true) }
                }
                track?.let { it.stop(); delay(500) }
                finished = true; withContext(NonCancellable) { state.update { it.copy(playing = false, loading = false) }; persist() }
            } catch (e: CancellationException) { throw e }
            catch (e: Throwable) { android.util.Log.e("Fasih", "tts", e); state.update { it.copy(playing = false, loading = false, error = "تعذر توليد الصوت: ${e.message ?: "ذاكرة الجهاز غير كافية"}") } }
            finally { track?.let { runCatching { it.pause(); it.flush() }; it.release() } }
        }
    }
    @Volatile private var finished = false

    private fun newTrack(rate: Int) = AudioTrack.Builder().setAudioAttributes(attrs)
        .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setBufferSizeInBytes(maxOf(AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT), rate) / 4 * 4 + 4).build()   // لا بد أن يقبل القسمة على 4

    private suspend fun write(t: AudioTrack, x: FloatArray) { var p = 0; while (p < x.size) { currentCoroutineContext().ensureActive(); val n = t.write(x, p, minOf(2048, x.size - p), AudioTrack.WRITE_BLOCKING); if (n <= 0) return; p += n } }

    /** عينة قصيرة لصوت معين. */
    fun preview(v: Voice) { pause(); job = scope.launch(Dispatchers.IO) {
        state.update { it.copy(voice = v, loading = true) }; prefs.edit().putString("voice", v.id).apply()
        var t: AudioTrack? = null
        try { val p = Synth.speak(app, SpeechText.prepare("مَرْحَبًا، أَنَا ${NAMES[v.id]}. يَسُرُّنِي أَنْ أَقْرَأَ لَكَ كُتُبَكَ.", v.sid < 0), v, 1f); ensureActive(); state.update { it.copy(loading = false) }
            t = newTrack(p.rate); t.play(); write(t, p.samples); t.stop(); delay(600) }
        catch (e: CancellationException) { throw e } catch (e: Throwable) { state.update { it.copy(error = "تعذر توليد الصوت: ${e.message}") } }
        finally { t?.release(); if (!state.value.playing) state.update { it.copy(loading = false) } } } }
    private val NAMES = mapOf("kareem" to "كَرِيمٌ", "salma" to "سَلْمَى", "noor" to "نُورٌ", "layla" to "لَيْلَى", "yusuf" to "يُوسُفُ", "omar" to "عُمَرُ", "saleem" to "سَلِيمٌ")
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
