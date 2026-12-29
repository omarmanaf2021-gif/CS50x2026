package com.waraqati.app.online

import com.anthropic.core.JsonValue
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.*
import com.waraqati.app.core.*

/**
 * A conversation about one exam. Every message carries the exam as it is now, so changes made by hand are seen too.
 * Earlier turns are sent back exactly as they were; a turn that failed or was stopped is not kept.
 */
class ClaudeEditor(key: String, baseUrl: String? = null) : AutoCloseable {
    class Answer(val reply: String, val edits: List<ExamEdit>)

    private val client = claudeClient(key, baseUrl)
    private val history = ArrayList<Pair<String, BetaMessage>>()

    fun ask(exam: Exam, request: String, cancelled: () -> Boolean, onReply: (String) -> Unit): Answer {
        if (history.size >= MAX_TURNS) history.clear()
        val turn = "<exam>\n${ExamEdits.describe(exam)}\n</exam>\n<request>\n$request\n</request>"
        val params = MessageCreateParams.builder()
            .model(ClaudeReader.MODEL).maxTokens(32000L).system(Prompts.EDIT)
            .cacheControl(BetaCacheControlEphemeral.builder().build())
            .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.MEDIUM).format(BetaJsonOutputFormat.builder().schema(SCHEMA).build()).build())
            .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01).fallbacksDefault()
            .apply { for ((q, a) in history) { addUserMessage(q); addMessage(a) }; addUserMessage(turn) }
            .build()
        val message = client.stream(params, cancelled, "") { onReply(partialReply(it)) }
        val answer = when (message.stopReason().orElse(null)) {
            BetaStopReason.REFUSAL -> throw ClaudeReader.Failure("اعتذر Claude عن هذا الطلب. جرّب صياغة أخرى.")
            BetaStopReason.MAX_TOKENS -> throw ClaudeReader.Failure("التعديل كبير جدًا. اطلبه على أجزاء.")
            BetaStopReason.END_TURN -> runCatching { ExamEdits.parse(message.text()) }.getOrNull()
            else -> null
        } ?: throw ClaudeReader.Failure("لم يكتمل الرد. أعد الإرسال.")
        if (cancelled()) throw java.util.concurrent.CancellationException()
        history += turn to message
        return Answer(answer.first, answer.second)
    }

    override fun close() = client.close()

    companion object {
        private const val MAX_TURNS = 40
        private val SCHEMA: BetaJsonOutputFormat.Schema = run {
            fun s(vararg p: Pair<String, Any>) = mapOf("type" to "object", "properties" to linkedMapOf(*p), "required" to p.map { it.first }, "additionalProperties" to false)
            val text = mapOf("type" to "string"); val number = mapOf("type" to "integer")
            val edit = s("op" to mapOf("type" to "string", "enum" to listOf("set", "insert", "delete", "move")), "id" to number, "after" to number,
                "kind" to mapOf("type" to "string", "enum" to Kind.entries.filter { it != Kind.FIGURE }.map { it.name }), "text" to text, "marks" to text)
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
