package com.waraqati.app.core

import org.json.JSONArray
import org.json.JSONObject

/** One change Claude asks for. [id] is the block it is about, [after] the block it goes behind (0 = the start). */
data class ExamEdit(val op: String, val id: Long, val after: Long, val kind: String, val text: String, val marks: String)

/** Applies Claude's changes to an exam. Whatever does not fit the exam is left out and counted, never guessed. */
object ExamEdits {
    class Result(val exam: Exam, val done: Int, val skipped: Int)

    /** The exam as Claude sees it. Drawings are only mentioned, since their picture cannot be edited by words. */
    fun describe(exam: Exam): String = JSONArray().apply {
        for (b in exam.blocks) put(JSONObject().put("id", b.id).put("kind", b.kind.name).put("text", if (b.kind == Kind.FIGURE) "[رسم من الورقة]" else b.text).put("marks", b.marks))
    }.toString()

    fun parse(json: String): Pair<String, List<ExamEdit>> {
        val o = JSONObject(json); val a = o.getJSONArray("edits")
        return o.getString("reply").trim() to List(a.length()) { i -> a.getJSONObject(i).run { ExamEdit(getString("op"), getLong("id"), getLong("after"), getString("kind"), getString("text"), getString("marks")) } }
    }

    fun apply(exam: Exam, edits: List<ExamEdit>): Result {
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
            val ok = when (e.op) {
                "set" -> {
                    val old = out.getOrNull(i); val new = old?.takeIf { it.kind != Kind.FIGURE }?.let { content(e)?.let { (k, t) -> old.copy(kind = k, text = t, marks = e.marks.trim(), doubts = if (t == old.text) old.doubts else old.doubts.filterTo(HashSet()) { w -> w in t }) } }
                    if (new != null) out[i] = new
                    new != null
                }
                "insert" -> content(e)?.let { (k, t) -> place(Block(k, t, e.marks.trim()), e.after) } ?: false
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

    private fun content(e: ExamEdit): Pair<Kind, String>? {
        val k = Kind.entries.firstOrNull { it.name == e.kind && it != Kind.FIGURE } ?: return null
        val t = e.text.trim('\n', ' ')
        if (k == Kind.ANSWER) return k to (t.toIntOrNull() ?: return null).coerceIn(1, 30).toString()
        return if (t.isEmpty()) null else k to t
    }
}
