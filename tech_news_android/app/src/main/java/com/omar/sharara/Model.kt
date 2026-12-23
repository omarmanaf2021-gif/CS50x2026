package com.omar.sharara

import kotlin.math.exp
import kotlin.math.ln

private val STOP = ("a an the to of in on for and with is are at by its it as from your you " +
    "في من على الى عن مع هذا هذه التي الذي ان او").split(" ").toSet()
private val MARKS = Regex("[\u064b-\u065f\u0640]")
private val WORD = Regex("[\\p{L}\\p{N}]+")
private val PREFIX = Regex("^(?:وال|بال|لل|ال)(?=[\\p{L}\\p{N}]{3})")

/** Lowercase, unify Arabic letter variants, and drop common prefixes. */
fun tokenize(text: String): Set<String> {
    val plain = text.lowercase().replace(MARKS, "")
        .replace(Regex("[أإآ]"), "ا").replace('ى', 'ي').replace('ة', 'ه')
    return WORD.findAll(plain).map { it.value.replace(PREFIX, "") }
        .filter { it.length > 1 && it !in STOP }.toSet()
}

/** Naive Bayes: how likely is a headline to be major news? Trained on the device in milliseconds. */
class ImportanceModel(rows: List<Pair<Boolean, String>>) {
    private val major = HashMap<String, Int>()
    private val minor = HashMap<String, Int>()
    private val majorDocs = rows.count { it.first }
    private val minorDocs = rows.size - majorDocs

    init {
        for ((isMajor, title) in rows) for (word in tokenize(title))
            (if (isMajor) major else minor).merge(word, 1, Int::plus)
    }

    fun predict(words: Set<String>): Double {
        var logOdds = ln(majorDocs.toDouble() / minorDocs)
        for (word in words) {
            if (word !in major && word !in minor) continue
            logOdds += ln((major.getOrDefault(word, 0) + 1.0) / (majorDocs + 2))
            logOdds -= ln((minor.getOrDefault(word, 0) + 1.0) / (minorDocs + 2))
        }
        return 1 / (1 + exp(-logOdds))
    }

    companion object {
        fun parse(csv: String) = csv.lineSequence().drop(1).filter { it.isNotBlank() }
            .map { (it[0] == '1') to it.substring(2) }.toList()
    }
}
