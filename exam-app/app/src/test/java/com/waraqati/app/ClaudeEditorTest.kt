package com.waraqati.app

import com.waraqati.app.core.*
import com.waraqati.app.online.ClaudeEditor
import com.waraqati.app.online.ClaudeReader
import okhttp3.mockwebserver.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the Messages API sends for one text answer, in small pieces, with a thinking block first. */
object ClaudeStream {
    fun answer(text: String, stop: String = "end_turn"): MockResponse = MockResponse().setHeader("Content-Type", "text/event-stream").setBody(buildString {
        fun e(t: String, d: String) { append("event: $t\ndata: {\"type\":\"$t\",$d}\n\n") }
        e("message_start", """"message":{"id":"m","type":"message","role":"assistant","model":"m","content":[],"stop_reason":null,"stop_sequence":null,"usage":{"input_tokens":1,"output_tokens":1}}""")
        e("content_block_start", """"index":0,"content_block":{"type":"thinking","thinking":"","signature":""}"""); e("content_block_delta", """"index":0,"delta":{"type":"signature_delta","signature":"SIG"}"""); e("content_block_stop", "\"index\":0")
        e("content_block_start", """"index":1,"content_block":{"type":"text","text":""}""")
        for (t in text.chunked(7)) e("content_block_delta", """"index":1,"delta":{"type":"text_delta","text":${JSONObject.quote(t)}}""")
        e("content_block_stop", "\"index\":1"); e("message_delta", """"delta":{"stop_reason":"$stop","stop_sequence":null},"usage":{"output_tokens":9}""")
        append("event: message_stop\ndata: {\"type\":\"message_stop\"}\n\n")
    })
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ClaudeEditorTest {
    private val png = byteArrayOf(1, 2, 3)
    private val exam = Exam(listOf(Block(Kind.TITLE, "اختبار"), Block(Kind.QUESTION, "السؤال الأول: احسب", "5 درجات"), Block(Kind.TEXT, "-٢ + ٥ = ........"), Block(Kind.FIGURE, "", image = png), Block(Kind.ITEM, "1- اذكر", doubts = setOf("اذكر"))))
    private fun id(i: Int) = exam.blocks[i].id
    private fun edit(op: String, id: Long = 0, after: Long = 0, kind: String = "TEXT", text: String = "", marks: String = "") = ExamEdit(op, id, after, kind, text, marks)
    private fun texts(r: ExamEdits.Result) = r.exam.blocks.map { it.text }

    @Test fun changesLandWhereAsked() {
        val r = ExamEdits.apply(exam, listOf(edit("set", id(1), kind = "QUESTION", text = "السؤال الأول: أوجد", marks = "٦ درجات"), edit("delete", id(2)), edit("insert", after = id(2), text = "أولى"), edit("insert", after = id(2), kind = "ANSWER", text = "3"), edit("move", id(3), after = 0)))
        assertEquals(listOf("", "اختبار", "السؤال الأول: أوجد", "أولى", "3", "1- اذكر"), texts(r)); assertEquals(5, r.done); assertEquals(0, r.skipped)
        assertArrayEquals(png, r.exam.blocks[0].image); assertEquals("٦ درجات", r.exam.blocks[2].marks); assertEquals(setOf("اذكر"), r.exam.blocks.last().doubts)
    }

    @Test fun nonsenseNeverHurtsTheExam() {
        val r = ExamEdits.apply(exam, listOf(edit("set", 999999, text = "س"), edit("set", id(3), text = "س"), edit("set", id(2), kind = "ANSWER", text = "ثلاثة"), edit("set", id(2), text = " "), edit("insert", after = 999999, text = "س"), edit("move", id(1), after = id(1)), edit("move", id(1), after = 999999), edit("insert", kind = "FIGURE", text = "س"), edit("burn", id(1))))
        assertSame(exam, r.exam); assertEquals(9, r.skipped)
        val all = ExamEdits.apply(exam, exam.blocks.map { edit("delete", it.id) }); assertSame(exam, all.exam); assertEquals(0, all.done)
    }

    @Test fun twoTurnsAndAFailure() {
        val server = MockWebServer(); val reply = JSONObject().put("reply", "تم \"التغيير\"\nسطر").put("edits", JSONArray().put(JSONObject().put("op", "delete").put("id", id(4)).put("after", 0).put("kind", "TEXT").put("text", "").put("marks", ""))).toString()
        server.enqueue(ClaudeStream.answer(reply)); server.enqueue(ClaudeStream.answer("{\"reply\":\"", "max_tokens")); server.enqueue(ClaudeStream.answer("""{"reply":"لا تغيير","edits":[]}""")); server.enqueue(ClaudeStream.answer("", "refusal")); server.enqueue(ClaudeStream.answer("{\"rep", "schema_enforcement_failed")); server.start()
        ClaudeEditor("secret-key", "http://127.0.0.1:${server.port}").use { c ->
            val live = ArrayList<String>(); val a = c.ask(exam, "احذف الأخيرة", { false }) { live += it }
            assertEquals("تم \"التغيير\"\nسطر", a.reply); assertEquals(a.reply, live.last()); assertEquals(4, ExamEdits.apply(exam, a.edits).exam.blocks.size)
            for (i in 1 until live.size) assertTrue(live[i].startsWith(live[i - 1]))
            val r1 = JSONObject(server.takeRequest().body.readUtf8())
            assertEquals("json_schema", r1.getJSONObject("output_config").getJSONObject("format").getString("type")); assertFalse("temperature" in r1.toString() || "tool_choice" in r1.toString())
            assertFalse(r1.getJSONObject("output_config").getJSONObject("format").getJSONObject("schema").getBoolean("additionalProperties"))
            assertTrue("احذف الأخيرة" in r1.getJSONArray("messages").toString())
            try { c.ask(exam, "طلب فاشل", { false }) {}; fail() } catch (e: ClaudeReader.Failure) { assertTrue("أجزاء" in e.message!!) }; server.takeRequest()
            assertEquals("لا تغيير", c.ask(exam, "ثانية", { false }) {}.reply)
            val m = JSONObject(server.takeRequest().body.readUtf8()).getJSONArray("messages")
            assertEquals(3, m.length()); assertEquals(r1.getJSONArray("messages").getJSONObject(0).toString(), m.getJSONObject(0).toString())   // earlier turns untouched, the failed one gone
            val back = m.getJSONObject(1).getJSONArray("content"); assertEquals("SIG", back.getJSONObject(0).getString("signature")); assertEquals(reply, back.getJSONObject(1).getString("text"))
            for (word in listOf("صياغة", "لم يكتمل")) try { c.ask(exam, "س", { false }) {}; fail() } catch (e: ClaudeReader.Failure) { assertTrue(word in e.message!!) }
        }
        server.shutdown()
    }
}
