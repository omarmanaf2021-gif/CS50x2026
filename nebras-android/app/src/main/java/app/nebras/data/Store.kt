package app.nebras.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

data class Source(val title: String, val url: String)

data class Msg(
    val id: String = newId(),
    val mine: Boolean,
    val text: String,
    val image: String? = null,
    val sources: List<Source> = emptyList(),
    /** A failure notice shown to the user; never sent back to the model. */
    val error: Boolean = false,
)

data class Chat(val id: String = newId(), val title: String, val at: Long, val msgs: List<Msg>)

private fun <T> JSONArray.map(f: (Int) -> T) = (0 until length()).map(f)

object Codec {
    fun chat(c: Chat): JSONObject = JSONObject().put("id", c.id).put("title", c.title).put("at", c.at)
        .put("msgs", JSONArray(c.msgs.map { m ->
            JSONObject().put("id", m.id).put("mine", m.mine).put("text", m.text).put("error", m.error)
                .putOpt("image", m.image)
                .put("sources", JSONArray(m.sources.map { JSONObject().put("t", it.title).put("u", it.url) }))
        }))

    fun chat(o: JSONObject) = Chat(o.getString("id"), o.getString("title"), o.getLong("at"),
        o.getJSONArray("msgs").let { a ->
            a.map { i ->
                val m = a.getJSONObject(i)
                val s = m.getJSONArray("sources")
                Msg(m.getString("id"), m.getBoolean("mine"), m.getString("text"),
                    if (m.has("image")) m.getString("image") else null,
                    s.map { s.getJSONObject(it).run { Source(getString("t"), getString("u")) } }, m.getBoolean("error"))
            }
        })
}

/** One JSON file per chat and per printed exam, in app-private storage. */
class Store(private val ctx: Context) {
    private fun dir(n: String) = File(ctx.filesDir, n).apply { mkdirs() }

    private fun <T> load(d: String, parse: (JSONObject) -> T): List<T> =
        dir(d).listFiles { f -> f.extension == "json" }.orEmpty()
            .mapNotNull { f -> runCatching { parse(JSONObject(f.readText())) }.getOrNull() }

    @Synchronized private fun write(d: String, id: String, o: JSONObject) {
        val tmp = File(dir(d), "$id.tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(File(dir(d), "$id.json"))
    }

    fun chats() = load("chats") { Codec.chat(it) }.sortedByDescending { it.at }
    fun papers() = load("papers") { Doc.decode(it) }.sortedByDescending { it.at }
    fun save(c: Chat) = write("chats", c.id, Codec.chat(c))
    fun save(p: Paper) = write("papers", p.id, Doc.encode(p))
    fun delete(p: Paper) { File(dir("papers"), "${p.id}.json").delete(); p.pages.forEach { image(it).delete() } }
    fun delete(c: Chat) {
        File(dir("chats"), "${c.id}.json").delete()
        c.msgs.forEach { m -> m.image?.let { image(it).delete() } }
    }
    fun wipe() = listOf("chats", "papers", "exams", "img").forEach { dir(it).deleteRecursively() }

    fun image(name: String) = File(dir("img"), name)

    /** Copies a photo upright, at the largest size Claude can read, so its coordinates match ours. */
    fun importImage(uri: Uri): String {
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val (w, h) = visionSize(info.size.width, info.size.height)
            d.setTargetSize(w, h)
        }
        val name = newId() + ".jpg"
        image(name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return name
    }

    fun size(name: String): Pair<Int, Int> = BitmapFactory.Options().run {
        inJustDecodeBounds = true
        BitmapFactory.decodeFile(image(name).path, this)
        outWidth to outHeight
    }

    /** Where the camera app writes; the copy in [importImage] is what we keep. */
    fun shotUri(): Uri = File(ctx.cacheDir, "shots").run {
        mkdirs()
        FileProvider.getUriForFile(ctx, ctx.packageName + ".files", File(this, "shot.jpg"))
    }

    /** Cuts a drawing out of a page and lifts it off the paper: even white behind, dark strokes in front. */
    fun figure(page: String, x0: Int, y0: Int, x1: Int, y1: Int): ByteArray? {
        val full = BitmapFactory.decodeFile(image(page).path) ?: return null
        val l = x0.coerceIn(0, full.width - 1); val t = y0.coerceIn(0, full.height - 1)
        val cut = Bitmap.createBitmap(full, l, t, (x1 - l).coerceIn(1, full.width - l), (y1 - t).coerceIn(1, full.height - t))
        val w = cut.width; val h = cut.height
        val a = IntArray(w * h).also { cut.getPixels(it, 0, w, 0, 0, w, h) }
        for (i in a.indices) a[i] = (Color.red(a[i]) * 3 + Color.green(a[i]) * 6 + Color.blue(a[i])) / 10
        whiten(a, w, h)
        for (i in a.indices) a[i] = Color.rgb(a[i], a[i], a[i])
        val out = Bitmap.createBitmap(a, w, h, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }
}

/**
 * Turns photographed paper white and keeps the strokes, in place, on brightness values 0..255.
 * The paper's own brightness is read per tile from its lighter pixels, so neither ink nor shadows count as paper.
 */
fun whiten(px: IntArray, w: Int, h: Int, tile: Int = 24) {
    val tw = (w + tile - 1) / tile; val th = (h + tile - 1) / tile
    val raw = IntArray(tw * th)
    for (ty in 0 until th) for (tx in 0 until tw) {
        val hist = IntArray(256); var n = 0
        for (y in ty * tile until minOf(h, (ty + 1) * tile)) for (x in tx * tile until minOf(w, (tx + 1) * tile)) { hist[px[y * w + x]]++; n++ }
        var left = n / 5; var v = 255
        while (v > 0 && hist[v] <= left) { left -= hist[v]; v-- }
        raw[ty * tw + tx] = v
    }
    // A tile may be mostly ink; its brightest neighbour knows better.
    val paper = IntArray(tw * th) { i ->
        var m = 1
        for (y in maxOf(0, i / tw - 1)..minOf(th - 1, i / tw + 1)) for (x in maxOf(0, i % tw - 1)..minOf(tw - 1, i % tw + 1)) m = maxOf(m, raw[y * tw + x])
        m
    }
    for (y in 0 until h) {
        val fy = ((y + .5f) / tile - .5f).coerceIn(0f, th - 1f); val y0 = fy.toInt(); val y1 = minOf(y0 + 1, th - 1); val dy = fy - y0
        for (x in 0 until w) {
            val fx = ((x + .5f) / tile - .5f).coerceIn(0f, tw - 1f); val x0 = fx.toInt(); val x1 = minOf(x0 + 1, tw - 1); val dx = fx - x0
            val top = paper[y0 * tw + x0] * (1 - dx) + paper[y0 * tw + x1] * dx
            val low = paper[y1 * tw + x0] * (1 - dx) + paper[y1 * tw + x1] * dx
            val i = y * w + x
            px[i] = ((px[i] / (top * (1 - dy) + low * dy) - .5f) / .38f * 255).toInt().coerceIn(0, 255)
        }
    }
}
