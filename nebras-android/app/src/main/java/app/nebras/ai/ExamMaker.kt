package app.nebras.ai

import app.nebras.data.Exam
import app.nebras.data.Kind
import app.nebras.data.Question
import com.anthropic.models.beta.messages.BetaOutputConfig.Effort
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

data class ExamAsk(val topic: String, val level: String, val count: Int, val instant: Boolean)

sealed interface ExamStep {
    data class Writing(val done: Int, val of: Int) : ExamStep
    data class Checking(val done: Int, val of: Int) : ExamStep
}

/**
 * Writes an exam, then has Claude sit it blind: a second request sees the questions without their answers.
 * Only questions where both passes agree are kept.
 */
class ExamMaker(private val claude: Claude) {

    fun make(ask: ExamAsk, seen: List<String>, world: Int, live: () -> Boolean, on: (ExamStep) -> Unit): Exam {
        val seed = Random.nextInt()
        val rnd = Random(seed)
        val spare = ask.count + maxOf(2, ask.count / 4)
        on(ExamStep.Writing(0, spare))
        val drafted = claude.json(WRITER, writePrompt(ask, spare, seen, rnd), EXAM_SCHEMA, Effort.HIGH, live) { t ->
            on(ExamStep.Writing(t.split("\"why\"").size - 1, spare))
        }
        val root = JSONObject(drafted)
        val questions = parse(root.getJSONArray("questions"), rnd)
        if (questions.isEmpty()) throw ClaudeProblem("لم يكتمل الإعداد. أعد المحاولة.", "no valid questions")

        on(ExamStep.Checking(0, questions.size))
        val solved = claude.json(SOLVER, blind(questions), SOLVE_SCHEMA, Effort.HIGH, live) { t ->
            on(ExamStep.Checking((t.split("\"sound\"").size - 1).coerceAtMost(questions.size), questions.size))
        }
        val agreed = agreed(questions, JSONObject(solved).getJSONArray("answers"))
        if (agreed.size < minOf(3, ask.count))
            throw ClaudeProblem("لم تجتز الأسئلة المراجعة. حدّد الموضوع أكثر ثم أعد المحاولة.", "agreed ${agreed.size}/${questions.size}")
        return Exam(topic = ask.topic, title = root.getString("title"), world = world, seed = seed,
            at = System.currentTimeMillis(), instant = ask.instant, dropped = questions.size - agreed.size,
            questions = agreed.take(ask.count))
    }

    companion object {
        private val ANGLES = listOf(
            "مواقف من الحياة اليومية", "أخطاء شائعة يقع فيها المتعلّمون", "المقارنة بين مفهومين متقاربين",
            "السبب والنتيجة", "تطبيق القاعدة على حالة جديدة", "لغز أو تحقيق تُستنتج إجابته من قرائن",
            "التاريخ والقصة وراء الفكرة", "ماذا يحدث لو تغيّر شرط واحد", "قراءة بيانات أو نص قصير ثم الاستنتاج",
        )

        private const val WRITER = """أنت واضع امتحانات خبير ودقيق. اكتب بالعربية الفصحى الواضحة ما لم يكن الموضوع لغة أخرى.
شروط كل سؤال:
- له إجابة صحيحة واحدة لا يختلف عليها مختصان، ويُفهم وحده دون سياق خارجي.
- المشتّتات معقولة لكنها خاطئة قطعًا، ومتقاربة الطول مع الإجابة. لا تستعمل «كل ما سبق» ولا «لا شيء مما سبق».
- احسب كل ناتج رقمي وتحقّق منه بطريقة ثانية قبل كتابته. إن شككت في معلومة فاترك السؤال واكتب غيره.
أنواع الأسئلة:
- choice: أربعة خيارات في options، والصحيح دائمًا أولها؛ التطبيق يخلطها.
- true_false: ضع في options عنصرًا واحدًا هو «صواب» أو «خطأ» بحسب الحكم الصحيح.
- order: من ثلاثة إلى خمسة عناصر في options مكتوبة بترتيبها الصحيح، ويحدّد prompt أساس الترتيب واتجاهه؛ التطبيق يخلطها.
لا ترقّم الخيارات ولا تشر إلى مواضعها. why شرح قصير يعلّم السبب. اكتب المعادلات برموز Unicode دون LaTeX ودون Markdown."""

        private const val SOLVER = """أنت مراجع امتحانات صارم. حُلّ كل سؤال بنفسك من الصفر.
لكل سؤال أعد: id كما هو، و picks وهي أرقام الخيارات التي تختارها (رقم واحد، أو كل الأرقام بالترتيب الصحيح في أسئلة الترتيب)، و sound.
اجعل sound = false إن كان السؤال غامضًا، أو له أكثر من إجابة مقبولة، أو فيه خطأ علمي، أو كنت غير واثق من الإجابة."""

        private fun obj(vararg p: Pair<String, Any>) = mapOf(
            "type" to "object", "properties" to mapOf(*p), "required" to p.map { it.first }, "additionalProperties" to false)
        private fun arr(items: Any) = mapOf("type" to "array", "items" to items)
        private val str = mapOf("type" to "string")

        private val EXAM_SCHEMA = obj("title" to str, "questions" to arr(obj(
            "kind" to mapOf("type" to "string", "enum" to listOf("choice", "true_false", "order")),
            "prompt" to str, "options" to arr(str), "why" to str)))
        private val SOLVE_SCHEMA = obj("answers" to arr(obj(
            "id" to mapOf("type" to "integer"), "picks" to arr(mapOf("type" to "integer")), "sound" to mapOf("type" to "boolean"))))

        private fun writePrompt(ask: ExamAsk, n: Int, seen: List<String>, rnd: Random) = buildString {
            append("الموضوع: ${ask.topic}\nالمستوى: ${ask.level}\nعدد الأسئلة: $n\n")
            append("ليكن لهذا الامتحان طابع خاص به. ركّز على زاويتين: ${ANGLES.shuffled(rnd).take(2).joinToString("، ثم ")}.\n")
            append("نوّع بين الأنواع الثلاثة، ولا يزد true_false على الربع. أعطِ الامتحان عنوانًا قصيرًا جذابًا.\n")
            if (seen.isNotEmpty()) {
                append("\nهذه أسئلة سبق أن رآها الطالب، فلا تكررها ولا تعد صياغتها:\n")
                seen.takeLast(60).forEach { append("- ").append(it.take(160)).append('\n') }
            }
        }

        /** Drops malformed questions and shuffles the rest, so the right answer has no favourite position. */
        fun parse(a: JSONArray, rnd: Random): List<Question> = (0 until a.length()).mapNotNull { i ->
            val q = a.getJSONObject(i)
            val raw = q.getJSONArray("options").let { o -> (0 until o.length()).map { o.getString(it).trim() } }
            val prompt = q.getString("prompt").trim()
            val why = q.getString("why").trim()
            if (prompt.isEmpty() || raw.any { it.isEmpty() } || raw.toSet().size != raw.size) return@mapNotNull null
            when (q.getString("kind")) {
                "true_false" -> TRUE_FALSE.indexOf(raw.singleOrNull()).takeIf { it >= 0 }
                    ?.let { Question(Kind.TrueFalse, prompt, TRUE_FALSE, listOf(it), why) }
                "choice" -> if (raw.size != 4) null else {
                    val o = raw.shuffled(rnd)
                    Question(Kind.Choice, prompt, o, listOf(o.indexOf(raw[0])), why)
                }
                "order" -> if (raw.size !in 3..5) null else {
                    var o = raw.shuffled(rnd)
                    while (o == raw) o = raw.shuffled(rnd)
                    Question(Kind.Order, prompt, o, raw.map(o::indexOf), why)
                }
                else -> null
            }
        }

        fun blind(qs: List<Question>) = qs.withIndex().joinToString("\n\n") { (i, q) ->
            val type = when (q.kind) { Kind.Choice -> "اختيار"; Kind.TrueFalse -> "صواب أو خطأ"; Kind.Order -> "ترتيب" }
            "سؤال id=$i ($type)\n${q.prompt}\n" + q.options.withIndex().joinToString("\n") { (k, o) -> "[$k] $o" }
        }

        fun agreed(qs: List<Question>, answers: JSONArray): List<Question> {
            val by = (0 until answers.length()).map(answers::getJSONObject).associateBy { it.getInt("id") }
            return qs.filterIndexed { i, q ->
                val s = by[i] ?: return@filterIndexed false
                val p = s.getJSONArray("picks")
                s.getBoolean("sound") && (0 until p.length()).map(p::getInt) == q.answer
            }
        }

        val TRUE_FALSE = listOf("صواب", "خطأ")
    }
}
