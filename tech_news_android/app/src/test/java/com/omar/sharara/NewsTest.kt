package com.omar.sharara

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class NewsTest {
    private val now = 1_800_000_000_000
    private val rows = ImportanceModel.parse(File("src/main/assets/training_data.csv").readText())
    private val model = ImportanceModel(rows)

    private fun article(title: String, source: String = "A", age: Long = 60_000) =
        Article(title, "https://x.test/$source/$title", source, now - age)

    @Test fun modelBeatsGuessing() {
        val mixed = rows.shuffled(Random(50))
        val right = (0 until 5).sumOf { fold ->
            val trained = ImportanceModel(mixed.filterIndexed { i, _ -> i % 5 != fold })
            mixed.filterIndexed { i, _ -> i % 5 == fold }
                .count { (trained.predict(tokenize(it.second)) >= 0.5) == it.first }
        }
        println("MODEL ${rows.size} rows, accuracy ${100 * right / rows.size}%")
        assertTrue(right > rows.size * 0.65)
    }

    @Test fun readsRssAndSkipsUnsafeLinks() {
        val rss = """<rss xmlns:media="http://search.yahoo.com/mrss/"><channel><title>Site</title>
            <item><title>A &amp;amp; B</title><link>https://x.test/1</link>
              <media:content><media:title>photo</media:title></media:content>
              <pubDate>Mon, 23 Dec 2026 10:00:00 +0200</pubDate></item>
            <item><title>Bad</title><link>javascript:alert(1)</link></item></channel></rss>"""
        assertEquals(listOf(Article("A & B", "https://x.test/1", "A", 1_798_012_800_000)),
            parseFeed(rss.byteInputStream(), "A", now))
    }

    @Test fun readsAtom() {
        val atom = """<feed xmlns="http://www.w3.org/2005/Atom"><entry><title type="html"><![CDATA[Hi &#8217;x]]></title>
            <link rel="alternate" href="https://x.test/2"/><link rel="replies" href="https://x.test/no"/>
            <updated>2026-12-23T09:00:00Z</updated><published>2026-12-23T08:00:00Z</published></entry></feed>"""
        assertEquals(listOf(Article("Hi ’x", "https://x.test/2", "A", 1_798_012_800_000)),
            parseFeed(atom.byteInputStream(), "A", now))
    }

    @Test fun mergesTheSameStory() {
        val stories = score(listOf(article("Google buys chip startup Foo", "A"),
            article("Google buys the chip startup Foo", "B")), model, now)
        assertEquals(listOf(2), stories.map { it.coverage })
    }

    @Test fun topTwentyLimitsEachSource() {
        val top = score((0 until 60).map { article("unique$it word$it thing$it", "S${it % 6}") }, model, now).top(20)
        assertEquals(20, top.size)
        assertTrue(top.groupBy { it.article.source }.values.all { it.size <= 4 })
    }

    @Test fun majorNewsBeatsDeals() {
        val first = score(listOf(article("Best deals on headphones today"),
            article("Hackers steal millions of records", age = HOUR)), model, now).first()
        assertTrue("Hackers" in first.article.title)
    }
}
