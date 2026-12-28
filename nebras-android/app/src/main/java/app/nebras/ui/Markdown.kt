package app.nebras.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed interface Block {
    data class Heading(val level: Int, val text: String) : Block
    data class Text(val text: String) : Block
    data class Item(val mark: String, val text: String, val depth: Int) : Block
    data class Quote(val text: String) : Block
    data class Code(val lang: String, val text: String) : Block
    data class Table(val rows: List<List<String>>) : Block
    data object Rule : Block
}

private val HEAD = Regex("^(#{1,6})\\s+(.*)$")
private val ITEM = Regex("^(\\s*)([-*+•]|\\d+[.)])\\s+(.*)$")
private val RULE = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")
private val SPLIT = Regex("^\\s*\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)*\\|?\\s*$")

/** Covers the Markdown Claude actually writes in chat, and tolerates text that is still streaming in. */
fun parseMarkdown(src: String): List<Block> {
    val out = mutableListOf<Block>()
    val para = mutableListOf<String>()
    fun flush() { if (para.isNotEmpty()) { out += Block.Text(para.joinToString("\n")); para.clear() } }
    fun cells(l: String) = l.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }
    val lines = src.lines()
    var i = 0
    while (i < lines.size) {
        val l = lines[i]
        val head = HEAD.find(l)
        val item = ITEM.find(l)
        when {
            l.trimStart().startsWith("```") -> {
                flush()
                val lang = l.trim().removePrefix("```").trim()
                val body = mutableListOf<String>()
                while (++i < lines.size && !lines[i].trimStart().startsWith("```")) body += lines[i]
                out += Block.Code(lang, body.joinToString("\n"))
            }
            l.isBlank() -> flush()
            RULE.matches(l) -> { flush(); out += Block.Rule }
            head != null -> { flush(); out += Block.Heading(head.groupValues[1].length, head.groupValues[2].trim()) }
            item != null -> {
                flush()
                val (pad, mark, text) = item.destructured
                out += Block.Item(if (mark[0].isDigit()) mark else "•", text, (pad.replace("\t", "  ").length / 2).coerceAtMost(3))
            }
            l.trimStart().startsWith(">") -> {
                flush()
                val body = mutableListOf(l)
                while (i + 1 < lines.size && lines[i + 1].trimStart().startsWith(">")) body += lines[++i]
                out += Block.Quote(body.joinToString("\n") { it.trimStart().removePrefix(">").trim() })
            }
            "|" in l && i + 1 < lines.size && "|" in lines[i + 1] && SPLIT.matches(lines[i + 1]) -> {
                flush()
                val rows = mutableListOf(cells(l)); i++
                while (i + 1 < lines.size && "|" in lines[i + 1]) rows += cells(lines[++i])
                out += Block.Table(rows)
            }
            else -> para += l.trim()
        }
        i++
    }
    flush()
    return out
}

private val INLINE = Regex("`([^`]+)`|\\*\\*(.+?)\\*\\*|__(.+?)__|(?<![*\\w])\\*([^*\\s][^*]*?)\\*(?![*\\w])|\\[([^\\]]+)]\\((https?://[^\\s)]+)\\)")

fun inline(s: String): AnnotatedString = buildAnnotatedString {
    var at = 0
    for (m in INLINE.findAll(s)) {
        append(isolateFormulas(s.substring(at, m.range.first)))
        at = m.range.last + 1
        val g = m.groupValues
        when {
            g[1].isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Ink.Raised, fontSize = 14.sp)) { append(ltr(g[1])) }
            g[2].isNotEmpty() || g[3].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(inline(g[2] + g[3])) }
            g[4].isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(isolateFormulas(g[4])) }
            else -> withLink(LinkAnnotation.Url(g[6], TextLinkStyles(SpanStyle(color = Ink.Saffron, textDecoration = TextDecoration.Underline)))) { append(g[5]) }
        }
    }
    append(isolateFormulas(s.substring(at)))
}

@Composable
fun Markdown(text: String, onCopy: (String) -> Unit, modifier: Modifier = Modifier) {
    val blocks = remember(text) { parseMarkdown(text) }
    val body = MaterialTheme.typography.bodyLarge
    Column(modifier, Arrangement.spacedBy(10.dp)) {
        for (b in blocks) when (b) {
            is Block.Heading -> Text(inline(b.text), style = MaterialTheme.typography.headlineSmall.copy(fontSize = if (b.level <= 2) 21.sp else 18.sp), color = Ink.Saffron)
            is Block.Text -> Text(inline(b.text), style = body)
            is Block.Item -> Row(Modifier.padding(start = (b.depth * 18).dp), Arrangement.spacedBy(10.dp)) {
                Text(b.mark, style = body, color = Ink.Saffron)
                Text(inline(b.text), Modifier.weight(1f), style = body)
            }
            is Block.Quote -> Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
                Box(Modifier.width(2.dp).fillMaxHeight().background(Ink.Saffron))
                Text(inline(b.text), style = body, color = Ink.Mist)
            }
            is Block.Code -> CodeBox(b, onCopy)
            is Block.Table -> TableBox(b, body)
            Block.Rule -> Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
        }
    }
}

@Composable
private fun CodeBox(b: Block.Code, onCopy: (String) -> Unit) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Ink.Deep).border(1.dp, Ink.Line, RoundedCornerShape(14.dp))) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(b.lang, style = MaterialTheme.typography.labelMedium, color = Ink.Mist)
            IconBtn(Icons.Copy, "نسخ الكود", { onCopy(b.text) }, tint = Ink.Mist)
        }
        Text(b.text, Modifier.horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = 14.dp), softWrap = false,
            style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 21.sp, textDirection = TextDirection.Ltr))
    }
}

@Composable
private fun TableBox(t: Block.Table, body: TextStyle) {
    val cols = t.rows.maxOf { it.size }
    Row(Modifier.horizontalScroll(rememberScrollState()).clip(RoundedCornerShape(12.dp)).border(1.dp, Ink.Line, RoundedCornerShape(12.dp))) {
        // Column by column, so each is as wide as its widest cell; rows line up because cells never wrap.
        for (c in 0 until cols) Column(Modifier.width(IntrinsicSize.Max)) {
            t.rows.forEachIndexed { r, row ->
                Text(inline(row.getOrElse(c) { "" }), Modifier.fillMaxWidth().background(if (r == 0) Ink.Raised else if (r % 2 == 0) Ink.Panel else Ink.Deep)
                    .padding(horizontal = 14.dp, vertical = 8.dp), softWrap = false, maxLines = 1,
                    style = body.copy(fontSize = 14.sp, fontWeight = if (r == 0) FontWeight.SemiBold else FontWeight.Normal))
            }
        }
    }
}
