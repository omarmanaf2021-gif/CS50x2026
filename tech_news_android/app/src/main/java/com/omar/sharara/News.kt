package com.omar.sharara

import android.text.Html
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.net.URLEncoder
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.exp
import kotlin.math.ln

/** A feed and how often it may be asked for news, in milliseconds. */
data class Source(val name: String, val url: String, val every: Long) {
    /** Google blocks apps that ask too often, so its feeds take turns: one per tick. */
    val isGoogle get() = "news.google.com" in url
}

private const val GOOGLE_NEWS = "https://news.google.com/rss/"

private fun topic(country: String) = Source("جوجل $country",
    GOOGLE_NEWS + "headlines/section/topic/TECHNOLOGY?hl=ar&gl=$country&ceid=$country:ar", 2 * MINUTE)

private fun search(words: String, period: String = "1d", every: Long = 2 * MINUTE) = Source("جوجل $words $period",
    GOOGLE_NEWS + "search?hl=ar&gl=EG&ceid=EG:ar&q=" + URLEncoder.encode("$words when:$period", "UTF-8"), every)

// The first two answer "nothing new" with an empty reply, so they are asked on every tick.
val SOURCES = listOf(
    Source("عالم التقنية", "https://www.tech-wd.com/wd/feed/", TICK),
    Source("عرب هاردوير", "https://arabhardware.net/feed", TICK),
    Source("سكاي نيوز عربية", "https://www.skynewsarabia.com/rss/technology.xml", 2 * MINUTE),
    search("الذكاء الاصطناعي"),
    search("جوجل OR غوغل OR آبل OR مايكروسوفت OR ميتا OR أمازون"),
    search("إنفيديا OR رقائق OR إنتل OR OpenAI"),
    search("هجوم سيبراني OR اختراق OR ثغرة"),
    search("سبيس إكس OR ماسك OR تسلا"),
    search("هاتف OR هواتف OR آيفون OR سامسونج"),
    search("واتساب OR تيك توك OR إنستغرام OR يوتيوب"),
    topic("EG"), topic("SA"), topic("AE"),
    search("الذكاء الاصطناعي OR هجوم سيبراني OR جوجل OR آبل", "7d", 6 * HOUR), // fills the week on first use
)

const val TICK = 3_000L
private const val MINUTE = 60_000L
const val HOUR = 60 * MINUTE
const val DAY = 24 * HOUR
private const val MAX_PER_SOURCE = 4 // keep one busy site from filling a list

/** [time] is in milliseconds. */
data class Article(val title: String, val link: String, val source: String, val time: Long) {
    val words by lazy { tokenize(title) }
    val roots by lazy { words.map(::root).toSet() }
}

/** One story: the article shown for it, and how many publishers reported it. */
data class Story(val article: Article, val importance: Double, val coverage: Int) {
    /** Reported by a known publisher or by several, and either major or widely covered. */
    val isImportant get() = (isEstablished(article.source) || coverage > 1) && (importance > 0.45 || coverage > 2)

    /** Pass [now] to favour fresh news. */
    fun score(now: Long?): Double {
        val spread = minOf(1.0, ln(coverage.toDouble()) / ln(10.0))
        val fresh = if (now == null) 0.0 else exp(-(now - article.time).toDouble() / (DAY / 2))
        return 0.4 * importance + 0.45 * spread + 0.15 * fresh
    }
}

fun parseDate(text: String?): Long? {
    val clean = text?.trim().orEmpty()
    return runCatching { OffsetDateTime.parse(clean).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching {
            // The weekday is redundant, and some feeds get it wrong.
            ZonedDateTime.parse(clean.substringAfter(", "), DateTimeFormatter.RFC_1123_DATE_TIME)
                .toInstant().toEpochMilli()
        }.getOrNull()
}

/** Read the acceptable articles in an RSS or Atom document. Undated articles get [now], the time they were first seen. */
fun parseFeed(input: InputStream, source: String, now: Long): List<Article> {
    val xml = Xml.newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        setInput(input, null)
    }
    val articles = mutableListOf<Article>()
    var inside = false
    var itemDepth = 0
    var title = ""; var link = ""; var published: String? = null; var updated: String? = null
    var publisher = ""
    while (xml.next() != XmlPullParser.END_DOCUMENT) {
        val name = xml.name
        if (xml.eventType == XmlPullParser.START_TAG) {
            if (name == "item" || name == "entry") {
                inside = true; itemDepth = xml.depth
                title = ""; link = ""; published = null; updated = null; publisher = ""
            } else if (inside && xml.depth == itemDepth + 1 &&
                (xml.namespace.isNullOrEmpty() || xml.namespace == "http://www.w3.org/2005/Atom")
            ) when (name) {
                "title" -> title = xml.allText()
                "pubDate", "published" -> published = xml.allText()
                "source" -> publisher = xml.allText().trim() // Google News names the newspaper here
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
                .replace(Regex("\\s+"), " ").trim().removeSuffix(" - $publisher")
            val name = if (publisher.isEmpty()) source else arabicName(publisher)
            if (name != null && isAcceptable(clean) && (link.startsWith("https://") || link.startsWith("http://")))
                articles += Article(clean, link, name, minOf(parseDate(published ?: updated) ?: now, now))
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

/** Turn articles into stories, merging every report of the same event. */
fun toStories(articles: List<Article>, model: ImportanceModel): List<Story> =
    groupReports(articles).map { reports ->
        // Show the newest report from a known publisher when there is one.
        val lead = reports.filter { isEstablished(it.source) }.ifEmpty { reports }.maxBy { it.time }
        Story(lead, reports.maxOf { model.predict(it.words) }, reports.distinctBy { it.source }.size)
    }

/** The best [count] stories, going past the per-source limit only when there are too few. */
fun List<Story>.top(count: Int, now: Long? = null): List<Story> {
    val used = HashMap<String, Int>()
    val ranked = sortedWith(compareByDescending<Story> { it.isImportant }.thenByDescending { it.score(now) })
    val (within, extra) = ranked.partition { used.merge(it.article.source, 1, Int::plus)!! <= MAX_PER_SOURCE }
    return (within + extra).take(count).sortedByDescending { it.score(now) }
}
