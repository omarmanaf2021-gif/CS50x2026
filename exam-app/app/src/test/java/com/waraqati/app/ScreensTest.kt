package com.waraqati.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

    @Test fun walk() {
        val st = rule.activity.state
        shot("home")
        val id = st.library.newId(); st.library.save(id, ExamParser.parse(listOf(ExamParser.Part.Text(Samples.science, setOf("العلوم", "الماء")))))
        rule.runOnUiThread { st.open(id) }
        rule.waitUntil(20000) { rule.onAllNodesWithContentDescription("صفحة 1").fetchSemanticsNodes().isNotEmpty() }
        shot("preview")
        rule.onNodeWithText("المراجعة والتعديل").performClick(); shot("edit")
        rule.runOnUiThread { st.close() }; rule.waitForIdle()
        rule.onNodeWithContentDescription("الإعدادات").performClick(); shot("settings")
    }
}
