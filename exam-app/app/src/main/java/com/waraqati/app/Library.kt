package com.waraqati.app

import android.util.Base64
import com.waraqati.app.core.Block
import com.waraqati.app.core.Exam
import com.waraqati.app.core.Kind
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Finished exams, kept on the phone only. */
class Library(private val dir: File) {
    class Entry(val id: String, val title: String, val time: Long)
    init { dir.mkdirs() }

    fun newId() = System.currentTimeMillis().toString()
    fun list(): List<Entry> = dir.listFiles { f -> f.extension == "json" }.orEmpty().sortedByDescending { it.nameWithoutExtension }
        .mapNotNull { f -> runCatching { Entry(f.nameWithoutExtension, JSONObject(f.readText()).getString("title"), f.nameWithoutExtension.toLong()) }.getOrNull() }

    fun save(id: String, e: Exam) {
        val arr = JSONArray()
        for (b in e.blocks) arr.put(JSONObject().put("k", b.kind.name).put("t", b.text).put("m", b.marks).putOpt("o", b.original).putOpt("d", b.doubts.takeIf { it.isNotEmpty() }?.let(::JSONArray)).putOpt("i", b.image?.let { Base64.encodeToString(it, Base64.NO_WRAP) }))
        val tmp = File(dir, "$id.tmp"); tmp.writeText(JSONObject().put("title", e.title).put("blocks", arr).toString()); tmp.renameTo(File(dir, "$id.json"))
    }

    fun load(id: String): Exam? = runCatching {
        val arr = JSONObject(File(dir, "$id.json").readText()).getJSONArray("blocks")
        Exam(List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Block(Kind.valueOf(o.getString("k")), o.getString("t"), o.optString("m"), if (o.has("i")) Base64.decode(o.getString("i"), Base64.NO_WRAP) else null, if (o.has("o")) o.getString("o") else null,
                o.optJSONArray("d")?.let { d -> List(d.length()) { d.getString(it) }.toSet() } ?: emptySet())
        })
    }.getOrNull()

    fun delete(id: String) { File(dir, "$id.json").delete() }
}
