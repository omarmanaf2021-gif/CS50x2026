package com.waraqati.app.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * One change the assistant asks for. [id] is the block it is about, [after] the block it goes behind (0 = the start).
 * [asked] quotes the words of the teacher that call for it: a change nobody asked for is not made.
 */
data class ExamEdit(val asked: String, val op: String, val id: Long, val after: Long, val kind: String, val text: String, val marks: String)

/** Applies the assistant's changes to an exam. With [said], the teacher's own words so far, a change that quotes none of them is refused. Whatever does not fit the exam is left out and counted, never guessed. */
object ExamEdits {
    class Result(val exam: Exam, val done: Int, val skipped: Int)

    /** The exam as the assistant sees it. Pictures are only mentioned. */
    fun describe(exam: Exam): String = JSONArray().apply {
        for (b in exam.blocks) put(JSONObject().put("id", b.id).put("kind", b.kind.name).put("text", if (b.kind == Kind.FIGURE && b.shape == null) PICTURE else b.text).put("marks", b.marks))
    }.toString()

    fun parse(json: String): Pair<String, List<ExamEdit>> {
        val o = JSONObject(json); val a = o.getJSONArray("edits")
        return o.getString("reply").trim() to List(a.length()) { i -> a.getJSONObject(i).run { ExamEdit(getString("asked"), getString("op"), getLong("id"), getLong("after"), getString("kind"), getString("text"), getString("marks")) } }
    }

    fun apply(exam: Exam, edits: List<ExamEdit>, pictures: Map<Int, ByteArray> = emptyMap(), said: String? = null): Result {
        val words = said?.let(::words)
        val out = exam.blocks.toMutableList(); val gone = HashSet<Long>(); var done = 0
        val tail = HashMap<Long, Long>()   // several pieces put behind the same block keep their order
        fun at(id: Long) = out.indexOfFirst { it.id == id }
        fun place(b: Block, after: Long): Boolean {
            val anchor = tail[after]?.takeIf { at(it) >= 0 } ?: after
            if (anchor != 0L && at(anchor) < 0) return false
            out.add(if (anchor == 0L) 0 else at(anchor) + 1, b); tail[after] = b.id; return true
        }
        for (e in edits) {
            val i = at(e.id)
            val ok = if (words != null && words(e.asked).none { it in words }) false else when (e.op) {
                "set" -> {
                    val old = out.getOrNull(i)
                    val new = when {
                        old == null -> null
                        old.kind == Kind.FIGURE && e.kind == Kind.FIGURE.name && (e.text == PICTURE || e.text.isBlank()) -> old.copy(marks = size(e.marks) ?: old.marks)
                        old.kind == Kind.FIGURE && e.kind != Kind.FIGURE.name -> null   // a picture never turns into text
                        old.kind != Kind.FIGURE && e.kind == Kind.FIGURE.name -> null
                        else -> make(e, pictures)?.let { n -> old.copy(n.kind, n.text, n.marks, n.image, doubts = if (n.text == old.text) old.doubts else old.doubts.filterTo(HashSet()) { w -> w in n.text }) }
                    }
                    if (new != null) out[i] = new
                    new != null
                }
                "insert" -> make(e, pictures)?.let { place(it, e.after) } ?: false
                "delete" -> i >= 0 && gone.add(e.id)
                "move" -> if (i < 0 || e.after == e.id || e.after != 0L && at(e.after) < 0) false else { val b = out.removeAt(i); tail.values.removeAll { it == e.id }; place(b, e.after) }
                else -> false
            }
            if (ok) done++
        }
        out.removeAll { it.id in gone }   // last, so that a piece can still be put where a deleted one was
        if (out.none { it.kind != Kind.FIGURE }) return Result(exam, 0, edits.size)
        return Result(if (done == 0) exam else Exam(out), done, edits.size - done)
    }

    private fun words(s: String) = Regex("""[\p{L}\p{N}]{2,}""").findAll(s.replace(Regex("[\u064B-\u0652\u0640]"), "")).mapTo(HashSet()) { it.value }
    private fun make(e: ExamEdit, pictures: Map<Int, ByteArray>): Block? {
        val k = Kind.entries.firstOrNull { it.name == e.kind } ?: return null; val t = e.text.trim('\n', ' ')
        if (k == Kind.FIGURE) {
            val marks = size(e.marks).orEmpty()
            FILE.matchEntire(t)?.let { return Block(k, "", marks, pictures[it.groupValues[1].toInt()] ?: return null) }
            return ShapeSpec.parse(t)?.let { Block(k, it.text, marks) }
        }
        if (k == Kind.ANSWER) return Block(k, (t.toIntOrNull() ?: return null).coerceIn(1, 30).toString())
        return if (t.isEmpty()) null else Block(k, t, e.marks.trim())
    }
    private fun size(s: String) = s.trim().trimEnd('%').toIntOrNull()?.coerceIn(Block.SIZE)?.toString()

    /** What differs between two versions, in words the teacher can check at a glance. */
    fun changes(before: Exam, after: Exam): List<Change> {
        val old = before.blocks.associateBy { it.id }; val new = after.blocks.associateBy { it.id }; val out = ArrayList<Change>()
        for (b in after.blocks) { val o = old[b.id]
            if (o == null) out += Change(null, say(b)) else if (o.text != b.text || o.kind != b.kind || o.image !== b.image) out += Change(say(o), say(b))
            else if (o.marks != b.marks) out += Change(if (b.kind == Kind.FIGURE) "حجم ${o.size}%" else o.marks.ifEmpty { "بلا درجة" }, if (b.kind == Kind.FIGURE) "حجم ${b.size}%" else b.marks.ifEmpty { "بلا درجة" }) }
        for (b in before.blocks) if (b.id !in new) out += Change(say(b), null)
        if (before.blocks.map { it.id }.filter { it in new } != after.blocks.map { it.id }.filter { it in old }) out += Change(null, "تغيّر ترتيب الفقرات")
        return out
    }
    /** [from] is null for something new, [to] for something removed. */
    class Change(val from: String?, val to: String?)
    private fun say(b: Block) = when (b.kind) { Kind.FIGURE -> b.shape?.let { "رسم: ${it.type.label}" } ?: "صورة"; Kind.ANSWER -> "سطور إجابة: ${b.text}"; else -> b.text.replace('\n', '،') + if (b.marks.isEmpty()) "" else " (${b.marks})" }

    private const val PICTURE = "[صورة]"
    private val FILE = Regex("""file:\s*(\d{1,3})""")
}
