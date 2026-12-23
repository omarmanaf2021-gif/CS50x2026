package com.omar.sharara

import kotlin.math.exp
import kotlin.math.sqrt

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

private const val ROUNDS = 60
private const val STEP = 0.3
private const val SHRINK = 0.3 // pulls weights towards zero, so rare words cannot dominate

/** Logistic regression: how likely is a headline to be major news? Trained on the device. */
class ImportanceModel(rows: List<Pair<Boolean, String>>) {
    private val weights = HashMap<String, Double>()
    private var bias = 0.0

    init {
        val examples = rows.map { (major, title) -> major to tokenize(title) }.filter { it.second.isNotEmpty() }
        val majors = examples.count { it.first }
        // Both kinds count equally, although minor news is far more common.
        val majorShare = examples.size / 2.0 / majors
        val minorShare = examples.size / 2.0 / (examples.size - majors)
        repeat(ROUNDS) {
            val change = HashMap<String, Double>()
            var biasChange = 0.0
            for ((major, words) in examples) {
                val error = if (major) majorShare * (1 - predict(words)) else -minorShare * predict(words)
                biasChange += error
                for (word in words) change.merge(word, error / sqrt(words.size.toDouble()), Double::plus)
            }
            for ((word, amount) in change) {
                val old = weights[word] ?: 0.0
                weights[word] = old + STEP * (amount - SHRINK * old)
            }
            bias += STEP * biasChange / examples.size
        }
    }

    fun predict(words: Set<String>): Double {
        val sum = words.sumOf { weights[it] ?: 0.0 } / sqrt(words.size.coerceAtLeast(1).toDouble())
        return 1 / (1 + exp(-(bias + sum)))
    }

    companion object {
        fun parse(csv: String) = csv.lineSequence().drop(1).filter { it.isNotBlank() }
            .map { (it[0] == '1') to it.substring(2) }.toList()
    }
}
