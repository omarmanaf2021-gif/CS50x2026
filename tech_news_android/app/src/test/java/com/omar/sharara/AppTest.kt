package com.omar.sharara

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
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
        rule.onNode(hasText("الأسبوع") and isSelectable()).assertIsDisplayed()
        assertTrue(rule.activity.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("welcomed", false))
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText("أهلًا بك في شرارة").assertDoesNotExist()
    }

    /** Uses the real feeds: LIVE=1 ./gradlew testDebugUnitTest */
    @Test fun realNewsFillsEveryScreen() {
        assumeTrue(System.getenv("LIVE") == "1")
        val repository = (rule.activity.application as App).repository
        rule.onNodeWithText("تخطٍّ").performClick()
        // One Google feed is read per tick, so every source has answered after a dozen.
        repeat(13) {
            shadowOf(Looper.getMainLooper()).idleFor(3, TimeUnit.SECONDS)
            Thread.sleep(2_500)
        }
        rule.waitForIdle()
        val state = repository.state.value
        println("LIVE top=${state.top.size} today=${state.today.size} week=${state.week.map { it.second.size }}")
        state.top.forEach { println("LIVE TOP %.2f x%d %s | %s".format(it.score(state.now), it.coverage, it.article.source, it.article.title)) }
        state.today.forEach { println("LIVE DAY %.2f %s | %s".format(it.importance, it.article.source, it.article.title)) }
        for (story in state.top + state.today + state.week.flatMap { it.second }) {
            assertTrue(story.article.title, isAcceptable(story.article.title))
            assertTrue(story.article.source, story.article.source.isArabic())
        }
        assertEquals(20, state.top.size)
        assertTrue("only today", (state.top + state.today).all { state.now - it.article.time <= DAY })
        shot("top")
        rule.onNode(hasText("اليوم") and isSelectable()).performClick()
        rule.waitForIdle()
        shot("today")
        rule.onNode(hasText("الأسبوع") and isSelectable()).performClick()
        rule.waitForIdle()
        shot("week")
        // Every 3 seconds the sources answer again and the screens are refreshed.
        repeat(3) {
            val before = repository.state.value
            Thread.sleep(3_000)
            shadowOf(Looper.getMainLooper()).idleFor(3, TimeUnit.SECONDS)
            // The clock above is simulated but the network is real, so allow for a slow reply.
            val deadline = System.nanoTime() + 10_000_000_000
            while (repository.state.value.let { it.updated == before.updated || it.now == before.now } &&
                System.nanoTime() < deadline) Thread.sleep(100)
            val after = repository.state.value
            assertTrue("no source answered", after.updated!! > before.updated!!)
            assertTrue("screens not refreshed", after.now > before.now)
        }
        // A fresh start shows the saved week before anything is downloaded.
        val reopened = NewsRepository(rule.activity)
        Thread.sleep(2_000)
        assertEquals(20, reopened.state.value.top.size)
        assertEquals(null, reopened.state.value.updated)
    }
}
