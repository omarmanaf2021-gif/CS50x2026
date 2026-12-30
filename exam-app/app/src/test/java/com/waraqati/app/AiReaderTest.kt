package com.waraqati.app

import com.waraqati.app.online.AiReader
import okhttp3.mockwebserver.*
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the real SDK client against a local stand-in for the Messages API. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class AiReaderTest {
    private val server = MockWebServer()
    private var request = JSONObject(); private var key: String? = null
    private val requests = ArrayList<JSONObject>(); private var second: String? = null
    private var status = 200; private var stop = "end_turn"

    @Before fun up() {
        server.dispatcher = object : Dispatcher() { override fun dispatch(request: RecordedRequest): MockResponse {
            this@AiReaderTest.request = JSONObject(request.body.readUtf8()); requests += this@AiReaderTest.request; key = request.getHeader("x-api-key") ?: request.getHeader("Authorization")?.removePrefix("Bearer ")
            if (requests.size == 2 && second != null) return AiStream.answer(second!!)
            val body = if (status != 200) """{"type":"error","error":{"type":"authentication_error","message":"secret-key"}}""" else buildString {
                fun e(t: String, d: String) { append("event: $t\ndata: {\"type\":\"$t\",$d}\n\n") }
                e("message_start", """"message":{"id":"m","type":"message","role":"assistant","model":"m","content":[],"stop_reason":null,"stop_sequence":null,"usage":{"input_tokens":1,"output_tokens":1}}""")
                e("content_block_start", """"index":0,"content_block":{"type":"text","text":""}""")
                for (t in listOf("اختبار العلوم\\n", "س1: علل")) e("content_block_delta", """"index":0,"delta":{"type":"text_delta","text":"$t"}""")
                e("content_block_stop", "\"index\":0"); e("message_delta", """"delta":{"stop_reason":"$stop","stop_sequence":null},"usage":{"output_tokens":9}""")
                append("event: message_stop\ndata: {\"type\":\"message_stop\"}\n\n")
            }
            return MockResponse().setResponseCode(status).setHeader("Content-Type", if (status == 200) "text/event-stream" else "application/json").setBody(body)
        } }
        server.start()
    }
    @After fun down() = server.shutdown()
    private fun reader() = AiReader("secret-key", "http://127.0.0.1:${server.port}")

    @Test fun streamsText() {
        val live = ArrayList<String>()
        assertEquals("اختبار العلوم\nس1: علل", reader().use { it.read("AAAA", { false }) { t, _ -> live += t } })
        assertEquals(4, live.size); assertEquals(2, requests.size)
        assertEquals("claude-opus-5-6", request.getString("model"))
        assertEquals("high", request.getJSONObject("output_config").getString("effort"))
        assertEquals("default", request.getString("fallbacks"))
        assertEquals("secret-key", key)
        assertEquals("image", request.getJSONArray("messages").getJSONObject(0).getJSONArray("content").getJSONObject(0).getString("type"))
    }
    @Test fun errorsNeverShowTheKey() {
        status = 401
        try { reader().use { it.read("AAAA", { false }) { _, _ -> } }; fail() } catch (e: AiReader.Failure) { assertFalse("secret" in e.message!!); assertTrue("مسؤول" in e.message!!) }
    }
    @Test fun refusal() {
        stop = "refusal"
        try { reader().use { it.read("AAAA", { false }) { _, _ -> } }; fail() } catch (e: AiReader.Failure) { assertFalse("Claude" in e.message!!) }
    }
    /** The second look sees the same photo and the first reading; its text is used unless it lost half the page. */
    @Test fun readingIsChecked() {
        second = "اختبار العلوم\nس1: علّل"
        assertEquals(second, reader().use { it.read("AAAA", { false }) { _, _ -> } })
        val m = requests[1].getJSONArray("messages"); assertEquals(3, m.length()); assertEquals(requests[0].getJSONArray("messages").getJSONObject(0).toString(), m.getJSONObject(0).toString()); assertEquals("assistant", m.getJSONObject(1).getString("role"))
        requests.clear(); second = "اختبار"
        assertEquals("اختبار العلوم\nس1: علل", reader().use { it.read("AAAA", { false }) { _, _ -> } })
    }
}
