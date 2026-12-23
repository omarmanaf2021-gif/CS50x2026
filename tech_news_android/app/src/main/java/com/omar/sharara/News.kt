package com.omar.sharara

import android.text.Html
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.exp

data class Source(val name: String, val url: String)

val SOURCES = listOf(
    Source("TechCrunch", "https://techcrunch.com/feed/"),
    Source("عالم التقنية", "https://www.tech-wd.com/wd/feed/"),
    Source("The Verge", "https://www.theverge.com/rss/index.xml"),
    Source("BBC", "https://feeds.bbci.co.uk/news/technology/rss.xml"),
    Source("Ars Technica", "https://feeds.arstechnica.com/arstechnica/index"),
    Source("البوابة التقنية", "https://aitnews.com/feed/"),
    Source("Wired", "https://www.wired.com/feed/rss"),
    Source("Engadget", "https://www.engadget.com/rss.xml"),
    Source("The Guardian", "https://www.theguardian.com/technology/rss"),
    Source("Hacker News", "https://news.ycombinator.com/rss"),
)

const val HOUR = 3_600_000L
const val DAY = 24 * HOUR
private const val MAX_PER_SOURCE = 4 // keep one busy site from filling a list

/** [time] is in milliseconds. */
data class Article(val title: String, val link: String, val source: String, val time: Long) {
    val words by lazy { tokenize(title) }
}

data class Story(val article: Article, val importance: Double, val score: Double, val coverage: Int)

fun parseDate(text: String?): Long? {
    val clean = text?.trim().orEmpty()
    return runCatching { OffsetDateTime.parse(clean).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching {
            // The weekday is redundant, and some feeds get it wrong.
            ZonedDateTime.parse(clean.substringAfter(", "), DateTimeFormatter.RFC_1123_DATE_TIME)
                .toInstant().toEpochMilli()
        }.getOrNull()
}

/** Read an RSS or Atom document. Undated articles get [now], the time they were first seen. */
fun parseFeed(input: InputStream, source: String, now: Long): List<Article> {
    val xml = Xml.newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        setInput(input, null)
    }
    val articles = mutableListOf<Article>()
    var inside = false
    var itemDepth = 0
    var title = ""; var link = ""; var published: String? = null; var updated: String? = null
    while (xml.next() != XmlPullParser.END_DOCUMENT) {
        val name = xml.name
        if (xml.eventType == XmlPullParser.START_TAG) {
            if (name == "item" || name == "entry") {
                inside = true; itemDepth = xml.depth
                title = ""; link = ""; published = null; updated = null
            } else if (inside && xml.depth == itemDepth + 1 &&
                (xml.namespace.isNullOrEmpty() || xml.namespace == "http://www.w3.org/2005/Atom")
            ) when (name) {
                "title" -> title = xml.allText()
                "pubDate", "published" -> published = xml.allText()
                "updated" -> updated = xml.allText()
                "link" -> {
                    val href = xml.getAttributeValue(null, "href")
                    val rel = xml.getAttributeValue(null, "rel") ?: "alternate"
                    if (href == null) link = xml.allText().trim()
                    else if (rel == "alternate") link = href.trim()
                }
            }
        } else if (xml.eventType == XmlPullParser.END_TAG && inside && xml.depth == itemDepth) {
            inside = false
            val clean = Html.fromHtml(title, Html.FROM_HTML_MODE_COMPACT).toString()
                .replace(Regex("\\s+"), " ").trim()
            if (clean.isNotEmpty() && (link.startsWith("https://") || link.startsWith("http://")))
                articles += Article(clean, link, source, minOf(parseDate(published ?: updated) ?: now, now))
        }
    }
    return articles
}

/** Text of the current element, including any nested markup. Ends on its closing tag. */
private fun XmlPullParser.allText(): String {
    val start = depth
    val text = StringBuilder()
    while (!(next() == XmlPullParser.END_TAG && depth == start)) {
        if (eventType == XmlPullParser.END_DOCUMENT) break
        if (eventType == XmlPullParser.TEXT) text.append(this.text)
    }
    return text.toString()
}

private fun sameStory(a: Set<String>, b: Set<String>): Boolean {
    val shared = a.count { it in b }
    val smaller = minOf(a.size, b.size)
    return shared >= 3 && shared >= 0.6 * smaller || shared >= 4 && shared >= 0.5 * smaller
}

/** Merge reports of the same story and score each one. Pass [now] to favour fresh news. */
fun score(articles: List<Article>, model: ImportanceModel, now: Long?): List<Story> {
    val groups = mutableListOf<Pair<Article, MutableSet<String>>>()
    for (article in articles.sortedByDescending { it.time }) {
        val match = groups.firstOrNull { sameStory(it.first.words, article.words) }
        if (match != null) match.second += article.source
        else groups += article to mutableSetOf(article.source)
    }
    return groups.map { (article, sources) ->
        val importance = model.predict(article.words)
        val coverage = minOf(sources.size - 1, 3) / 3.0
        val fresh = if (now == null) 0.0 else exp(-(now - article.time).toDouble() / (DAY / 2))
        Story(article, importance, 0.5 * importance + 0.3 * coverage + 0.2 * fresh, sources.size)
    }.sortedByDescending { it.score }
}

/** The best [count] stories, going past the per-source limit only when there are too few. */
fun List<Story>.top(count: Int): List<Story> {
    val used = HashMap<String, Int>()
    val (within, extra) = partition { used.merge(it.article.source, 1, Int::plus)!! <= MAX_PER_SOURCE }
    return (within + extra).take(count).sortedByDescending { it.score }
}
