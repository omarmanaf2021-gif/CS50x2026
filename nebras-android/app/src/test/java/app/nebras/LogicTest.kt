package app.nebras

import app.nebras.ai.ExamMaker
import app.nebras.data.*
import app.nebras.ui.Block
import app.nebras.ui.isolateFormulas
import app.nebras.ui.parseMarkdown
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class LogicTest {
    private val raw = JSONArray("""[
      {"kind":"choice","prompt":"p1","options":["A","B","C","D"],"why":"w"},
      {"kind":"true_false","prompt":"p2","options":["خطأ"],"why":"w"},
      {"kind":"order","prompt":"p3","options":["one","two","three"],"why":"w"},
      {"kind":"choice","prompt":"dup","options":["A","A","C","D"],"why":"w"},
      {"kind":"choice","prompt":"short","options":["A","B"],"why":"w"},
      {"kind":"true_false","prompt":"odd","options":["ربما"],"why":"w"}]""")

    @Test fun parsingKeepsTheRightAnswerThroughAnyShuffle() = repeat(200) { seed ->
        val q = ExamMaker.parse(raw, Random(seed))
        assertEquals(listOf("p1", "p2", "p3"), q.map { it.prompt })
        assertEquals("A", q[0].options[q[0].answer.single()])
        assertEquals("خطأ", q[1].options[q[1].answer.single()])
        assertEquals(listOf("one", "two", "three"), q[2].answer.map { q[2].options[it] })
        assertNotEquals(listOf(0, 1, 2), q[2].answer)
    }

    @Test fun onlyAgreedSoundQuestionsSurvive() {
        val q = ExamMaker.parse(raw, Random(1))
        val a = JSONArray().put(o(0, q[0].answer, true)).put(o(1, q[1].answer, false)).put(o(2, q[2].answer.reversed(), true))
        assertEquals(listOf("p1"), ExamMaker.agreed(q, a).map { it.prompt })
        assertTrue(ExamMaker.agreed(q, JSONArray()).isEmpty())
    }
    private fun o(id: Int, p: List<Int>, s: Boolean) = org.json.JSONObject().put("id", id).put("picks", JSONArray(p)).put("sound", s)

    @Test fun blindPromptDoesNotLeakAnswersOrReasons() {
        val q = listOf(Question(Kind.Choice, "p", listOf("a", "b", "c", "d"), listOf(2), "SECRET"))
        assertFalse("SECRET" in ExamMaker.blind(q))
    }

    @Test fun lockoutGrowsAndIsCapped() {
        assertEquals(listOf(0, 0, 0, 0, 30, 60, 120), (1..7).map(Vault::lockSecondsAfter))
        assertEquals(3600, Vault.lockSecondsAfter(500))
    }

    @Test fun recordsRoundTrip() {
        val c = Chat(title = "t", at = 5, msgs = listOf(Msg(mine = true, text = "س", image = "x.jpg"),
            Msg(mine = false, text = "ج", sources = listOf(Source("t", "https://e.org")))))
        assertEquals(c, Codec.chat(org.json.JSONObject(Codec.chat(c).toString())))
        val e = Exam(topic = "t", title = "x", world = 2, seed = -4, at = 1, instant = true, dropped = 1,
            questions = ExamMaker.parse(raw, Random(3)), picks = mapOf(0 to listOf(1), 2 to listOf(2, 0, 1)))
        assertEquals(e, Codec.exam(org.json.JSONObject(Codec.exam(e).toString())))
    }

    @Test fun markdownBlocks() {
        val b = parseMarkdown("# عنوان\nنص\nتابع\n\n- أ\n  - ب\n1. ج\n\n```kotlin\nval x = 1\n\n# no\n```\n| a | b |\n|---|:-:|\n| 1 | 2 |\n\n> قول\n---")
        assertEquals(Block.Heading(1, "عنوان"), b[0])
        assertEquals(Block.Text("نص\nتابع"), b[1])
        assertEquals(Block.Item("•", "ب", 1), b[3])
        assertEquals(Block.Item("1.", "ج", 0), b[4])
        assertEquals(Block.Code("kotlin", "val x = 1\n\n# no"), b[5])
        assertEquals(Block.Table(listOf(listOf("a", "b"), listOf("1", "2"))), b[6])
        assertEquals(Block.Quote("قول"), b[7])
        assertEquals(Block.Rule, b[8])
        // A fence still being streamed must render as code rather than vanish.
        assertEquals(Block.Code("", "abc"), parseMarkdown("```\nabc").single())
    }

    @Test fun formulasAreIsolatedAndProseIsNot() {
        fun shown(s: String) = isolateFormulas(s).replace('\u2066', '⟦').replace('\u2069', '⟧')
        assertEquals("تتناسب مع ⟦1/λ⁴⟧.", shown("تتناسب مع 1/λ⁴."))
        assertEquals("إذا كان ⟦x² + 3x − 4 = 0⟧، فما x؟", shown("إذا كان x² + 3x − 4 = 0، فما x؟"))
        for (s in listOf("نص عربي عادي، بلا معادلات.", "عام 1492", "- بند", "لغة Kotlin حديثة")) assertEquals(s, shown(s))
    }
}
