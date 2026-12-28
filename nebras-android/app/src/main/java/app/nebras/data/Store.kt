package app.nebras.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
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

enum class Kind { Choice, TrueFalse, Order }

/** [options] are in display order; [answer] holds the right index, or the right sequence for [Kind.Order]. */
data class Question(
    val kind: Kind, val prompt: String, val options: List<String>, val answer: List<Int>, val why: String,
)

data class Exam(
    val id: String = newId(), val topic: String, val title: String, val world: Int, val seed: Int, val at: Long,
    val instant: Boolean, val dropped: Int, val questions: List<Question>, val picks: Map<Int, List<Int>> = emptyMap(),
    val done: Boolean = false,
) {
    fun right(i: Int) = picks[i] == questions[i].answer
    val score get() = questions.indices.count(::right)
}

private fun <T> JSONArray.map(f: (Int) -> T) = (0 until length()).map(f)
private fun JSONArray.ints() = map { getInt(it) }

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

    fun exam(e: Exam): JSONObject = JSONObject().put("id", e.id).put("topic", e.topic).put("title", e.title)
        .put("world", e.world).put("seed", e.seed).put("at", e.at).put("instant", e.instant)
        .put("dropped", e.dropped).put("done", e.done)
        .put("questions", JSONArray(e.questions.map { q ->
            JSONObject().put("kind", q.kind.name).put("prompt", q.prompt).put("why", q.why)
                .put("options", JSONArray(q.options)).put("answer", JSONArray(q.answer))
        }))
        .put("picks", JSONObject().also { o -> e.picks.forEach { (k, v) -> o.put("$k", JSONArray(v)) } })

    fun exam(o: JSONObject): Exam {
        val qs = o.getJSONArray("questions")
        val p = o.getJSONObject("picks")
        return Exam(o.getString("id"), o.getString("topic"), o.getString("title"), o.getInt("world"), o.getInt("seed"),
            o.getLong("at"), o.getBoolean("instant"), o.getInt("dropped"),
            qs.map { i ->
                val q = qs.getJSONObject(i)
                val opts = q.getJSONArray("options")
                Question(Kind.valueOf(q.getString("kind")), q.getString("prompt"), opts.map { opts.getString(it) },
                    q.getJSONArray("answer").ints(), q.getString("why"))
            },
            p.keys().asSequence().associate { it.toInt() to p.getJSONArray(it).ints() }, o.getBoolean("done"))
    }
}

/** One JSON file per chat and per exam, in app-private storage. */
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
    fun exams() = load("exams") { Codec.exam(it) }.sortedByDescending { it.at }
    fun save(c: Chat) = write("chats", c.id, Codec.chat(c))
    fun save(e: Exam) = write("exams", e.id, Codec.exam(e))
    fun delete(e: Exam) { File(dir("exams"), "${e.id}.json").delete() }
    fun delete(c: Chat) {
        File(dir("chats"), "${c.id}.json").delete()
        c.msgs.forEach { m -> m.image?.let { image(it).delete() } }
    }
    fun wipe() = listOf("chats", "exams", "img").forEach { dir(it).deleteRecursively() }

    fun image(name: String) = File(dir("img"), name)

    /** Copies a picked photo, upright and at most 1568 px on its long side. */
    fun importImage(uri: Uri): String {
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val k = 1568f / maxOf(info.size.width, info.size.height)
            if (k < 1) d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
        }
        val name = newId() + ".jpg"
        image(name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 86, it) }
        return name
    }
}
