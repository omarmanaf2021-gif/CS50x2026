package app.nebras.ui

private const val LRI = '\u2066'
private const val PDI = '\u2069'

/** Marks a run as left-to-right, so Arabic around it cannot flip `1/x` into `x/1`. */
fun ltr(s: String) = "$LRI$s$PDI"

private const val ATOM = "A-Za-zα-ωΑ-Ω0-9٠-٩⁰¹²³⁴-⁹₀-₉√π∞.,()\\[\\]|°%"
private val FORMULA = Regex("[$ATOM−-](?:[$ATOM]|\\s?[+*/=<>≤≥≠≈×÷·^→−-]\\s?|\\s(?=[$ATOM−]))*")
private val OPERATOR = Regex("[+*/=<>≤≥≠≈×÷·^→−√-]")

/** Isolates formulas written inside Arabic text; prose and lone numbers pass through untouched. */
fun isolateFormulas(s: String): String = FORMULA.replace(s) { m ->
    // A run of dots is a blank to fill in and belongs to the formula; a single one ends the sentence.
    val core = m.value.trimEnd().let { if (it.endsWith("..")) it else it.trimEnd('.', ',') }
    if (core.length < 3 || !OPERATOR.containsMatchIn(core) || core.none { it.isLetterOrDigit() }) m.value
    else ltr(core) + m.value.substring(core.length)
}
