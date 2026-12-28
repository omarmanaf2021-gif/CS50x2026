package app.nebras

import app.nebras.ai.PaperReader
import app.nebras.data.*
import app.nebras.ui.Block
import app.nebras.ui.PaperStyle
import app.nebras.ui.isolateFormulas
import app.nebras.ui.paperHtml
import app.nebras.ui.parseMarkdown
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class LogicTest {
    private val doc = JSONObject(javaClass.getResource("/exam.json")!!.readText())

    @Test fun editsAreCopiesAndHitTheRightText() {
        val p = "sections/0/items/1/options/2/text"
        val d = Doc.set(doc, p, "جديد")
        assertEquals("جديد", Doc.text(d, p)); assertNotEquals("جديد", Doc.text(doc, p))
        assertEquals("ع", Doc.text(Doc.set(doc, "title", "ع"), "title"))
        assertEquals("sections/0/items/1", Doc.itemOf(p)); assertNull(Doc.itemOf("sections/0/heading"))
        assertNull(Doc.text(doc, "sections/9/items/x/text"))
    }

    @Test fun movingAndRemovingQuestionsCarriesRemarksAlong() {
        val was = Doc.text(doc, "sections/0/items/1/text")!!
        val note = listOf(Issue("sections/0/items/1/text", Flag.Unclear, "x", "n"), Issue("", Flag.Missing, "y", "n"))
        val moved = Doc.moveItem(doc, "sections/0/items/1", -1)
        assertEquals(was, Doc.text(moved, "sections/0/items/0/text"))
        assertEquals(listOf("sections/0/items/0/text", ""), follow(note, doc, moved).map { it.path })
        assertEquals(listOf(""), follow(note, doc, Doc.removeItem(doc, "sections/0/items/1")).map { it.path })
        assertEquals(doc.toString(), Doc.moveItem(doc, "sections/0/items/0", -1).toString())
        assertEquals("سؤال جديد", Doc.text(Doc.addAfter(doc, "sections/0/items/0"), "sections/0/items/1/text"))
    }

    @Test fun figuresOffThePageAreDroppedOrClamped() {
        val kept = Doc.node(Doc.tidy(doc, listOf(1000 to 400)), "sections/2/items/0/figures") as JSONArray
        assertEquals(0, kept.length())
        val f = Doc.node(Doc.tidy(doc, listOf(900 to 5000)), "sections/2/items/0/figures/0") as JSONObject
        assertTrue(f.getInt("x1") <= 900)
        assertEquals(0, (Doc.node(Doc.tidy(doc, emptyList()), "sections/2/items/0/figures") as JSONArray).length())
    }

    @Test fun onlyRemarksAboutRealTextSurvive() {
        val t = Doc.text(doc, "title")!!
        val a = JSONArray("""[{"path":"title","kind":"misread","fix":"$t","note":""},{"path":"nope/3","kind":"slip","fix":"a","note":""},
          {"path":"title","kind":"slip","fix":"$t","note":"k"},{"path":"x","kind":"missing","fix":"b","note":""}]""")
        assertEquals(listOf(Flag.Slip, Flag.Missing), PaperReader.issues(a, doc).map { it.flag })
    }

    @Test fun pageEscapesTextAndPrintsWithoutMarks() {
        val d = Doc.set(doc, "title", "<script>alert(1)</script> \"&' $" + "a<b$")
        val issues = listOf(Issue("title", Flag.Unclear, "x", "n"))
        val screen = paperHtml(d, Look(), issues, true) { null }
        val print = paperHtml(d, Look(), issues, false) { null }
        assertFalse("<script>alert" in screen); assertTrue("<span class=m>a&lt;b</span>" in screen)
        assertTrue("data-p=\"title\" class=\"e flag\"" in screen)
        assertFalse("data-p" in print); assertFalse("class=\"e" in print); assertFalse("nebras://" in print)
    }

    /** Leaves the four looks in build/pages, for viewing or printing from a desktop browser. */
    @Test fun writesEveryLook() {
        val out = java.io.File("build/pages").apply { mkdirs() }
        PaperStyle.entries.forEachIndexed { i, s ->
            java.io.File(out, "${s.name}.html").writeText(paperHtml(doc, Look(style = i), emptyList(), false) { null })
            java.io.File(out, "${s.name}-screen.html").writeText(paperHtml(doc, Look(style = i), listOf(Issue("title", Flag.Unclear, "x", "n")), true) { null })
        }
        assertEquals(8, out.listFiles()!!.count { it.extension == "html" })
    }

    @Test fun drawingsKeepEveryStrokeAndLoseTheShadow() {
        val w = 400; val h = 300
        val ink = { x: Int, y: Int -> kotlin.math.abs(y - (40 + x * 220 / w)) <= 2 || x in 60..64 || y in 250..254 }
        val px = IntArray(w * h) { i -> val x = i % w; val y = i / w; val light = 235 - x * 110 / w - y * 30 / h; if (ink(x, y)) light * 35 / 100 else light }
        whiten(px, w, h)
        for (y in 0 until h) for (x in 0 until w) if (ink(x, y)) assertEquals("ink $x,$y", 0, px[y * w + x]) else assertTrue("paper $x,$y ${px[y * w + x]}", px[y * w + x] > 200)
    }

    @Test fun visionSizesFitTheModel() {
        assertEquals(1000 to 800, visionSize(1000, 800))
        for ((w, h) in listOf(4000 to 3000, 3000 to 4000, 9000 to 1000, 3024 to 4032)) {
            val (a, b) = visionSize(w, h)
            assertTrue((a + 27) / 28 * ((b + 27) / 28) <= 4784 && maxOf(a, b) <= 2576)
            assertEquals(w.toDouble() / h, a.toDouble() / b, .02 * w / h)
        }
    }

    @Test fun lockoutGrowsAndIsCapped() {
        assertEquals(listOf(0, 0, 0, 0, 30, 60, 120), (1..7).map(Vault::lockSecondsAfter))
        assertEquals(3600, Vault.lockSecondsAfter(500))
    }

    @Test fun recordsRoundTrip() {
        val c = Chat(title = "t", at = 5, msgs = listOf(Msg(mine = true, text = "س", image = "x.jpg"),
            Msg(mine = false, text = "ج", sources = listOf(Source("t", "https://e.org")))))
        assertEquals(c, Codec.chat(org.json.JSONObject(Codec.chat(c).toString())))
        val p = Paper(at = 3, pages = listOf("a.jpg"), doc = doc, issues = listOf(Issue("title", Flag.Slip, "f", "n")), look = Look(2, 12, 2, false), reviewed = true)
        val q = Doc.decode(JSONObject(Doc.encode(p).toString()))
        assertEquals(p.copy(doc = q.doc), q); assertEquals(p.doc.toString(), q.doc.toString())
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
        assertEquals("ناتج ⟦5 + 4 = .....⟧", shown("ناتج 5 + 4 = ....."))
        assertEquals("إذا كان ⟦x² + 3x − 4 = 0⟧، فما x؟", shown("إذا كان x² + 3x − 4 = 0، فما x؟"))
        for (s in listOf("نص عربي عادي، بلا معادلات.", "عام 1492", "- بند", "لغة Kotlin حديثة")) assertEquals(s, shown(s))
    }
}
