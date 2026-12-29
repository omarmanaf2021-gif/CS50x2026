package com.waraqati.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.waraqati.app.core.ExamParser
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Walks through the real app and saves what each screen looks like in build/out. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-w400dp-h860dp-xhdpi")
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) {
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); rule.runOnUiThread { v.draw(Canvas(b)) }
        File("build/out").mkdirs(); File("build/out/ui-$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Waits for work on other threads and lets its results reach the main thread, which only runs when told to. */
    private fun until(done: () -> Boolean) = rule.waitUntil(20000) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); done() }

    @Test fun walk() {
        val st = rule.activity.state
        shot("home")
        val id = st.library.newId(); st.library.save(id, ExamParser.parse(listOf(ExamParser.Part.Text(Samples.science, setOf("العلوم", "الماء")))))
        rule.runOnUiThread { st.open(id) }
        rule.waitUntil(20000) { rule.onAllNodesWithContentDescription("صفحة 1").fetchSemanticsNodes().isNotEmpty() }
        shot("preview")
        rule.onNodeWithText("المراجعة").performClick(); shot("edit")
        rule.runOnUiThread { st.close() }; rule.waitForIdle()
        rule.onNodeWithContentDescription("الإعدادات").performClick(); shot("settings")
    }

    /** The teacher asks, the exam changes, and one tap brings it back. */
    @Test fun conversation() {
        val server = okhttp3.mockwebserver.MockWebServer(); val st = rule.activity.state
        st.library.save("7", ExamParser.parse(Samples.science))
        val cm = rule.activity.getSystemService(android.net.ConnectivityManager::class.java)
        org.robolectric.Shadows.shadowOf(cm.getNetworkCapabilities(cm.activeNetwork)).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        st.vault.let { rule.activity.getSharedPreferences("vault", 0).edit().putString("c", "x").apply() }
        rule.runOnUiThread { st.open("7") }; rule.waitForIdle()
        val first = st.exam!!; val target = first.blocks.first { it.kind == com.waraqati.app.core.Kind.QUESTION }
        val json = org.json.JSONObject().put("reply", "غيّرت نص السؤال الأول.").put("edits", org.json.JSONArray().put(org.json.JSONObject().put("op", "set").put("id", target.id).put("after", 0).put("kind", "QUESTION").put("text", "السؤال الأول: أجب بصح أو خطأ").put("marks", target.marks))).toString()
        server.enqueue(ClaudeStream.answer(json)); server.enqueue(okhttp3.mockwebserver.MockResponse().setResponseCode(400).setBody("""{"type":"error","error":{"type":"invalid_request_error","message":"x"}}"""))
        server.enqueue(okhttp3.mockwebserver.MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.NO_RESPONSE)); server.start()
        st.newEditor = { com.waraqati.app.online.ClaudeEditor("k", "http://127.0.0.1:${server.port}") }
        rule.onNodeWithText("Claude").performClick(); shot("chat-start")
        rule.onNode(hasSetTextAction()).performTextInput("خلّي السؤال الأول أجب بصح أو خطأ"); rule.onNodeWithContentDescription("إرسال").performClick()
        until { st.answering == null }; org.junit.Assert.assertEquals(null, st.chatError); org.junit.Assert.assertEquals(2, st.chat.size)
        org.junit.Assert.assertTrue(st.exam!!.blocks.any { it.text == "السؤال الأول: أجب بصح أو خطأ" })
        org.junit.Assert.assertEquals(st.exam!!.blocks.map { it.text }, st.library.load("7")!!.blocks.map { it.text })
        shot("chat")
        rule.onNodeWithText("تراجع").performClick(); org.junit.Assert.assertSame(first, st.exam); rule.onNodeWithText("تم التراجع").assertExists()
        // a failure keeps the exam and gives the words back
        rule.runOnUiThread { st.ask("طلب ثان") }; until { st.chatError != null }
        org.junit.Assert.assertEquals("طلب ثان", st.draft); org.junit.Assert.assertEquals(2, st.chat.size); org.junit.Assert.assertSame(first, st.exam)
        // stopping works while the server is silent
        rule.runOnUiThread { st.ask("طلب ثالث") }; until { server.requestCount == 3 }; rule.runOnUiThread { st.stopAnswer() }
        rule.waitForIdle(); org.junit.Assert.assertEquals("طلب ثالث", st.draft); org.junit.Assert.assertNull(st.answering); org.junit.Assert.assertEquals(2, st.chat.size)
        rule.runOnUiThread { st.close() }; server.shutdown()
    }

    @Test fun working() {
        val photo = File.createTempFile("page", ".png").also { f -> Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFF3EEDD.toInt()); Canvas(this).drawText("ورقة", 200f, 100f, android.graphics.Paint().apply { textSize = 40f }) }.compress(Bitmap.CompressFormat.PNG, 100, f.outputStream()) }
        rule.runOnUiThread { rule.activity.setContent { com.waraqati.app.ui.WaraqatiTheme { com.waraqati.app.ui.WorkingScreen(Work.Reading("قراءة السطر 8 من 17", 1, 1, .6f, "اختبار مادة العلوم\nالسؤال الأول: ضع علامة", photo)) {} } } }
        rule.waitUntil(8000) { rule.onAllNodesWithContentDescription("الورقة أثناء قراءتها").fetchSemanticsNodes().isNotEmpty() }
        shot("working")
    }

    @Test fun openingPicture() {
        rule.runOnUiThread { rule.activity.setContent { androidx.compose.foundation.layout.Column { for (t in listOf(.25f, .58f, .85f)) com.waraqati.app.ui.HandToPrint(androidx.compose.ui.Modifier.fillMaxWidth().height(260.dp).padding(12.dp), t) } } }
        shot("opening")
    }
}
