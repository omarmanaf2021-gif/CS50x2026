package com.omar.sharara

import kotlin.math.ln
import kotlin.math.sqrt

private const val SAME_STORY = 0.2

/** Different spellings and names for one thing. */
private val SAME = mapOf(
    "جوجل" to "غوغل", "google" to "غوغل", "انستجرام" to "انستغرام", "سامسونج" to "سامسونغ", "samsung" to "سامسونغ",
    "apple" to "ابل", "ايفون" to "ابل", "iphone" to "ابل", "nvidia" to "انفيديا", "spacex" to "سبيس",
    "meta" to "ميتا", "microsoft" to "مايكروسوفت", "ترمب" to "ترامب", "ميجاسبيد" to "ميغاسبيد", "oppo" to "اوبو",
    "امريكيه" to "امريكا", "اميركيه" to "امريكا", "اميركا" to "امريكا", "امريكي" to "امريكا", "اميركي" to "امريكا",
    "واشنطن" to "امريكا", "بكين" to "صين", "هولنديه" to "هولندا", "هولندي" to "هولندا", "فرنسيه" to "فرنسا",
)
private val ENDINGS = listOf("يه", "ات", "ين", "ون", "ها", "ه", "ا")

/** A rough Arabic stem: enough for "نظاراتها" and "نظارات" to match. */
fun root(word: String): String {
    var w = SAME[word] ?: word
    if (w[0] !in '\u0621'..'\u064a') return w
    if (w.length > 4 && w[0] in "وبلف") SAME[w.drop(1)]?.let { return it }
    if (w in SAME.values) return w
    repeat(2) {
        val ending = ENDINGS.firstOrNull { w.endsWith(it) && w.length - it.length >= 3 } ?: return w
        w = w.dropLast(ending.length)
    }
    return w
}

/** Group headlines that share enough rare words. Common words such as "ذكاء" count for little. */
fun groupReports(articles: List<Article>): List<List<Article>> {
    val uses = HashMap<String, Int>()
    for (article in articles) for (word in article.roots) uses.merge(word, 1, Int::plus)
    val weight = uses.mapValues { (_, n) -> ln((articles.size + 1.0) / n).let { it * it } }
    val length = articles.associateWith { a -> sqrt(a.roots.sumOf { weight.getValue(it) }) }

    fun similarity(a: Article, b: Article): Double {
        val shared = a.roots.sumOf { if (it in b.roots) weight.getValue(it) else 0.0 }
        return if (shared == 0.0) 0.0 else shared / (length.getValue(a) * length.getValue(b))
    }

    fun similarity(a: List<Article>, b: List<Article>) =
        a.sumOf { x -> b.sumOf { y -> similarity(x, y) } } / (a.size * b.size)

    val groups = mutableListOf<MutableList<Article>>()
    for (article in articles.sortedByDescending { it.time }) {
        val single = listOf(article)
        val best = groups.map { it to similarity(single, it) }.maxByOrNull { it.second }
        if (best != null && best.second >= SAME_STORY) best.first += article else groups += mutableListOf(article)
    }
    // Reports arrive in any order, so two halves of one story may have grown apart.
    var i = 0
    while (i < groups.size) {
        val twin = (i + 1 until groups.size).firstOrNull {
            groups[i].size + groups[it].size > 3 && similarity(groups[i], groups[it]) >= SAME_STORY
        }
        if (twin == null) i++ else groups[i] += groups.removeAt(twin)
    }
    return groups
}
