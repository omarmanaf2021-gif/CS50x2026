package com.omar.sharara

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi")
class AppTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) =
        rule.onNode(isRoot()).captureRoboImage("build/screens/$name.png")

    @Test fun welcomeLeadsToNewsAndIsRemembered() {
        rule.onNodeWithText("أهلًا بك في شرارة").assertIsDisplayed()
        shot("welcome1")
        rule.onNodeWithText("التالي").performClick()
        rule.waitForIdle()
        shot("welcome2")
        rule.onNodeWithText("التالي").performClick()
        rule.waitForIdle()
        shot("welcome3")
        rule.onNodeWithText("ابدأ الآن").performClick()
        rule.waitForIdle()
        rule.onNode(hasText("الأسبوع")).assertIsDisplayed()
        assertTrue(rule.activity.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("welcomed", false))
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText("أهلًا بك في شرارة").assertDoesNotExist()
    }

    /** Uses the real feeds: LIVE=1 ./gradlew testDebugUnitTest */
    @Test fun realNewsFillsEveryScreen() {
        assumeTrue(System.getenv("LIVE") == "1")
        val repository = (rule.activity.application as App).repository
        rule.onNodeWithText("تخطٍّ").performClick()
        Thread.sleep(12_000)
        rule.waitForIdle()
        val state = repository.state.value
        println("LIVE failed=${state.failed} top=${state.top.size} today=${state.today.size} week=${state.week.map { it.second.size }}")
        state.top.forEach { println("LIVE %.2f %s | %s".format(it.score, it.article.source, it.article.title)) }
        assertEquals(20, state.top.size)
        shot("top")
        rule.onNode(hasText("اليوم")).performClick()
        rule.waitForIdle()
        shot("today")
        rule.onNode(hasText("الأسبوع")).performClick()
        rule.waitForIdle()
        shot("week")
        // One more source is checked for every 3 seconds on the clock.
        for (source in SOURCES.take(3)) {
            shadowOf(Looper.getMainLooper()).idleFor(3, TimeUnit.SECONDS)
            Thread.sleep(4_000)
            assertEquals(source.name, repository.state.value.lastChecked)
        }
        // A fresh start shows the saved week before anything is downloaded.
        val reopened = NewsRepository(rule.activity)
        Thread.sleep(2_000)
        assertEquals(20, reopened.state.value.top.size)
        assertEquals(null, reopened.state.value.lastChecked)
    }
}
