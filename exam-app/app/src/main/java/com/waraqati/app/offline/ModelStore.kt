package com.waraqati.app.offline

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/** The reading models. Files are content-addressed: the SHA-256 is both the address and the integrity check. */
enum class ModelSpec(val key: String, val title: String, val note: String, val minRamGb: Double, /** Image size this model reads best, measured. */ val pixels: Double, private val weights: Pair<String, Long>, private val vision: Pair<String, Long>) {
    STRONG("4b", "النموذج القوي", "الأدق في قراءة خط اليد. يحتاج جوالًا بذاكرة 8 جيجا أو أكثر.", 7.0, 2.6e6,
        "00fe7986ff5f6b463e62455821146049db6f9313603938a70800d1fb69ef11a4" to 2740937888L, "cd88edcf8d031894960bb0c9c5b9b7e1fea6ebee02b9f7ce925a00d12891f864" to 672423616L),
    LIGHT("2b", "النموذج الخفيف", "أسرع وأصغر، للجوالات ذات ذاكرة 6 جيجا.", 5.2, 2.0e6,
        "aaf42c8b7c3cab2bf3d69c355048d4a0ee9973d48f16c731c0520ee914699223" to 1280835840L, "7035e9cb8d7c6a9681d07eef9a364783e86ea4cd73faab2eabb4f43a101830c7" to 668227264L);

    class Part(val fileName: String, val sha256: String, val size: Long)
    val parts = listOf(Part("waraqati-$key-model.gguf", weights.first, weights.second), Part("waraqati-$key-vision.gguf", vision.first, vision.second))
    val totalBytes = parts.sumOf { it.size }
}

class ModelStore(private val context: Context) {
    private val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "models").apply { mkdirs() }

    fun file(p: ModelSpec.Part) = File(dir, p.fileName)
    fun ready(m: ModelSpec) = m.parts.all { file(it).length() == it.size }
    fun delete(m: ModelSpec) = m.parts.forEach { file(it).delete(); File(dir, it.fileName + ".part").delete() }

    val ramGb: Double by lazy {
        val mi = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi)
        mi.totalMem / 1e9
    }
    /** These models need a 64-bit system; many low-cost phones run a 32-bit one. */
    fun fits(m: ModelSpec) = android.os.Process.is64Bit() && android.os.Build.SUPPORTED_ABIS[0] == "arm64-v8a" && ramGb >= m.minRamGb
    val recommended get() = ModelSpec.entries.firstOrNull(::fits)
    /** The best installed model that fits this phone. */
    val active get() = ModelSpec.entries.firstOrNull { fits(it) && ready(it) }

    /** Downloads what is missing. Interrupted downloads continue where they stopped. */
    suspend fun download(m: ModelSpec, onProgress: (Long) -> Unit) = withContext(Dispatchers.IO) {
        val missing = m.parts.filter { file(it).length() != it.size }
        val need = missing.sumOf { it.size - File(dir, it.fileName + ".part").length() }
        if (dir.usableSpace < need + 200_000_000) throw IOException("مساحة التخزين لا تكفي. حرّر ${(need / 1e9 + 0.3).format1()} جيجا ثم أعد المحاولة.")
        var before = m.totalBytes - missing.sumOf { it.size }
        for (p in missing) {
            fetch(p) { onProgress(before + it) }
            before += p.size
        }
    }

    private suspend fun fetch(p: ModelSpec.Part, onProgress: (Long) -> Unit) {
        val part = File(dir, p.fileName + ".part")
        if (part.length() > p.size) part.delete()
        var attempts = 0
        while (part.length() < p.size) {
            coroutineContext.ensureActive()
            val have = part.length()
            try {
                val c = open(p, have)
                val append = c.responseCode == HttpURLConnection.HTTP_PARTIAL
                c.inputStream.use { input ->
                    java.io.FileOutputStream(part, append).use { out ->
                        val buf = ByteArray(1 shl 18); var done = if (append) have else 0L; var shown = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf); if (n < 0) break
                            out.write(buf, 0, n); done += n
                            if (done - shown > 2_000_000) { shown = done; onProgress(done) }
                        }
                    }
                }
            } catch (e: IOException) {
                if (part.length() > have) attempts = 0 // it is moving, keep going
                if (++attempts >= 6) throw IOException("انقطع الاتصال. أعد المحاولة وسيُستكمل التنزيل من حيث توقف.", e)
                kotlinx.coroutines.delay(2000L * attempts)
            }
        }
        install(p, part)
    }

    private suspend fun install(p: ModelSpec.Part, part: File) {
        if (sha256(part) != p.sha256) { part.delete(); throw IOException("ملف النموذج تالف وحُذف. أعد التنزيل.") }
        if (!part.renameTo(file(p))) throw IOException("تعذّر حفظ ملف النموذج.")
    }

    /** Registry blobs redirect to a signed storage URL, which must not receive the registry token. */
    private fun open(p: ModelSpec.Part, from: Long): HttpURLConnection {
        val token = (URL("https://auth.docker.io/token?service=registry.docker.io&scope=repository:$REPO:pull").openConnection() as HttpURLConnection).run {
            connectTimeout = 20000; readTimeout = 20000
            JSONObject(inputStream.bufferedReader().readText()).getString("token")
        }
        var url = URL("https://registry-1.docker.io/v2/$REPO/blobs/sha256:${p.sha256}")
        repeat(5) { hop ->
            val c = url.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false; c.connectTimeout = 20000; c.readTimeout = 60000
            if (hop == 0) c.setRequestProperty("Authorization", "Bearer $token")
            if (from > 0) c.setRequestProperty("Range", "bytes=$from-")
            when (val code = c.responseCode) {
                in 300..399 -> { url = URL(url, c.getHeaderField("Location")); c.disconnect() }
                200, 206 -> return c
                else -> { c.disconnect(); throw IOException("HTTP $code") }
            }
        }
        throw IOException("redirects")
    }

    /** Installs model files copied from another phone (cable, SD card, Bluetooth), so no internet is needed at all. */
    suspend fun import(uris: List<Uri>, onProgress: (Long) -> Unit): Int = withContext(Dispatchers.IO) {
        var count = 0; var base = 0L
        for (uri in uris) {
            val size = context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else -1 } ?: -1
            val p = ModelSpec.entries.flatMap { it.parts }.firstOrNull { it.size == size } ?: continue
            val part = File(dir, p.fileName + ".part")
            (context.contentResolver.openInputStream(uri) ?: continue).use { input -> part.outputStream().use { copy(input, it) { n -> onProgress(base + n) } } }
            install(p, part); base += p.size; count++
        }
        if (count == 0) throw IOException("الملفات المختارة ليست ملفات نموذج ورقتي.")
        count
    }

    private suspend fun copy(input: InputStream, out: java.io.OutputStream, onProgress: (Long) -> Unit) {
        val buf = ByteArray(1 shl 20); var done = 0L
        while (true) { coroutineContext.ensureActive(); val n = input.read(buf); if (n < 0) break; out.write(buf, 0, n); done += n; onProgress(done) }
    }

    private suspend fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val buf = ByteArray(1 shl 20); while (true) { coroutineContext.ensureActive(); val n = s.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    companion object { private const val REPO = "ai/qwen3.5" }
}

fun Double.format1(): String = String.format(java.util.Locale.US, "%.1f", this)
