package com.waraqati.app.online

import com.anthropic.core.JsonValue
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.*
import com.waraqati.app.core.*
import java.util.Base64

/**
 * A conversation about one exam. Every message carries the exam as it is now, so changes made by hand are seen too.
 * Earlier turns are sent back exactly as they were; a turn that failed or was stopped is not kept.
 */
class AiEditor(key: String, baseUrl: String? = null) : AutoCloseable {
    class Answer(val reply: String, val edits: List<ExamEdit>)

    private val client = aiClient(key, baseUrl)
    private val history = ArrayList<Pair<List<BetaContentBlockParam>, BetaMessage>>()
    private var weight = 0L

    fun ask(exam: Exam, request: String, files: List<Attachment>, cancelled: () -> Boolean, onReply: (String) -> Unit): Answer {
        val heavy = files.sumOf { it.weight }
        if (history.size >= MAX_TURNS || weight + heavy > MAX_WEIGHT) { history.clear(); weight = 0 }
        val turn = files.flatMap(::blocks) + BetaContentBlockParam.ofText("<exam>\n${ExamEdits.describe(exam)}\n</exam>\n" +
            (if (files.isEmpty()) "" else "<files>\n" + files.joinToString("\n") { "${it.id}: ${it.name} (${when (it.kind) { Attachment.Kind.IMAGE -> "صورة"; Attachment.Kind.PDF -> "PDF"; else -> "نص" }})" } + "\n</files>\n") + "<request>\n$request\n</request>")
        val params = MessageCreateParams.builder()
            .model(AiReader.MODEL).maxTokens(64000L).system(Prompts.EDIT)
            .cacheControl(BetaCacheControlEphemeral.builder().build())
            .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.HIGH).format(BetaJsonOutputFormat.builder().schema(SCHEMA).build()).build())
            .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01).fallbacksDefault()
            .apply { for ((q, a) in history) { addUserMessageOfContentBlockParams(q); addMessage(a) }; addUserMessageOfContentBlockParams(turn) }
            .build()
        val message = client.stream(params, cancelled) { onReply(partialReply(it)) }
        val answer = when (message.stopReason().orElse(null)) {
            BetaStopReason.REFUSAL -> throw AiReader.Failure("تعذّر تنفيذ هذا الطلب. جرّب صياغة أخرى.")
            BetaStopReason.MAX_TOKENS -> throw AiReader.Failure("التعديل كبير جدًا. اطلبه على أجزاء.")
            BetaStopReason.END_TURN -> runCatching { ExamEdits.parse(message.text()) }.getOrNull()
            else -> null
        } ?: throw AiReader.Failure("لم يكتمل الرد. أعد الإرسال.")
        if (cancelled()) throw java.util.concurrent.CancellationException()
        history += turn to message; weight += heavy
        return Answer(answer.first, answer.second)
    }

    private fun blocks(a: Attachment): List<BetaContentBlockParam> {
        val label = BetaContentBlockParam.ofText("الملف ${a.id}: ${a.name}")
        return listOf(label, when (a.kind) {
            Attachment.Kind.IMAGE -> BetaContentBlockParam.ofImage(BetaBase64ImageSource.builder().mediaType(BetaBase64ImageSource.MediaType.IMAGE_JPEG).data(Base64.getEncoder().encodeToString(a.data)).build())
            Attachment.Kind.PDF -> BetaContentBlockParam.ofDocument(BetaBase64PdfSource.builder().data(Base64.getEncoder().encodeToString(a.data)).build())
            Attachment.Kind.TEXT -> BetaContentBlockParam.ofText("<file>\n${a.text.ifBlank { "(فارغ)" }}\n</file>")
        })
    }

    override fun close() = client.close()

    companion object {
        private const val MAX_TURNS = 40
        /** Bytes of files one request may carry; the service refuses requests over 32 MB. */
        const val MAX_WEIGHT = 20L * 1024 * 1024
        private val SCHEMA: BetaJsonOutputFormat.Schema = run {
            fun s(vararg p: Pair<String, Any>) = mapOf("type" to "object", "properties" to linkedMapOf(*p), "required" to p.map { it.first }, "additionalProperties" to false)
            val text = mapOf("type" to "string"); val number = mapOf("type" to "integer")
            val edit = s("asked" to text, "op" to mapOf("type" to "string", "enum" to listOf("set", "insert", "delete", "move")), "id" to number, "after" to number,
                "kind" to mapOf("type" to "string", "enum" to Kind.entries.map { it.name }), "text" to text, "marks" to text)
            BetaJsonOutputFormat.Schema.builder().apply { s("reply" to text, "edits" to mapOf("type" to "array", "items" to edit)).forEach { (k, v) -> putAdditionalProperty(k, JsonValue.from(v)) } }.build()
        }

        /** The part of "reply" that has arrived so far, out of JSON that is still being written. */
        fun partialReply(json: String): String {
            val start = Regex("\"reply\"\\s*:\\s*\"").find(json)?.range?.last?.plus(1) ?: return ""
            val out = StringBuilder(); var i = start
            while (i < json.length && json[i] != '"') {
                if (json[i] != '\\') { out.append(json[i++]); continue }
                val c = json.getOrNull(i + 1) ?: break
                if (c == 'u') { val h = json.substring(i + 2, minOf(json.length, i + 6)); if (h.length < 4) break; out.append((h.toIntOrNull(16) ?: break).toChar()); i += 6 }
                else { out.append(when (c) { 'n' -> '\n'; 't' -> ' '; 'r', 'b', 'f' -> ""; else -> c }); i += 2 }
            }
            return out.toString()
        }
    }
}
