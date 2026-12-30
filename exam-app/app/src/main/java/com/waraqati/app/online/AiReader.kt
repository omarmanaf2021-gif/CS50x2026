package com.waraqati.app.online

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.*
import com.anthropic.helpers.BetaMessageAccumulator
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.*
import com.waraqati.app.core.Prompts
import java.time.Duration

/** Reads a page, then has the reading checked against the same photo before it is used. */
class AiReader(key: String, baseUrl: String? = null) : AutoCloseable {
    class Failure(message: String, cause: Throwable? = null) : Exception(message, cause)

    private val client: AnthropicClient = aiClient(key, baseUrl)

    fun read(jpegBase64: String, cancelled: () -> Boolean, onText: (String, Boolean) -> Unit): String {
        val image = BetaContentBlockParam.ofImage(BetaImageBlockParam.builder().source(
            BetaBase64ImageSource.builder().mediaType(BetaBase64ImageSource.MediaType.IMAGE_JPEG).data(jpegBase64).build()).build())
        val text = BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(Prompts.TRANSCRIBE + Prompts.ONLINE_EXTRA).build())
        fun ask(effort: BetaOutputConfig.Effort) = MessageCreateParams.builder()
            .model(MODEL).maxTokens(64000L)
            .outputConfig(BetaOutputConfig.builder().effort(effort).build())
            .cacheControl(BetaCacheControlEphemeral.builder().build())
            .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01).fallbacksDefault()
            .addUserMessageOfContentBlockParams(listOf(image, text))
        val first = client.stream(ask(BetaOutputConfig.Effort.HIGH).build(), cancelled) { onText(it, false) }
        when (first.stopReason().orElse(null)) {
            BetaStopReason.REFUSAL -> throw Failure("تعذّرت قراءة هذه الصفحة. اكتبها بيدك أو صوّرها من جديد.")
            BetaStopReason.MAX_TOKENS -> throw Failure("الصفحة طويلة جدًا. صوّرها على جزأين.")
            else -> {}
        }
        val draft = first.text().ifBlank { throw Failure("لم يُعثر على نص في الصورة.") }
        if (cancelled()) return draft
        // A check that breaks off must not cost the teacher a reading that is already there.
        val checked = try { client.stream(ask(BetaOutputConfig.Effort.HIGH).addMessage(first).addUserMessage(Prompts.CHECK).build(), cancelled) { onText(it, true) } } catch (e: Failure) { return draft }
        return checked.text().takeIf { checked.stopReason().orElse(null) == BetaStopReason.END_TURN && it.length > draft.length / 2 } ?: draft
    }

    override fun close() = client.close()

    companion object { const val MODEL = "claude-opus-5-6" }
}

internal fun aiClient(key: String, baseUrl: String?): AnthropicClient = AnthropicOkHttpClient.builder().apiKey(key).timeout(Duration.ofMinutes(10)).maxRetries(2)
    .apply { if (baseUrl != null) baseUrl(baseUrl) }.build()

internal fun BetaMessage.text() = content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("\n")

/** Sends one request and returns the finished message. [onText] gets the text so far; errors become sentences a teacher can act on. */
internal fun AnthropicClient.stream(params: MessageCreateParams, cancelled: () -> Boolean, onText: (String) -> Unit): BetaMessage {
    try {
        val acc = BetaMessageAccumulator.create(); val live = StringBuilder()
        beta().messages().createStreaming(params).use { stream ->
            for (event in stream.stream().iterator()) {
                if (cancelled()) throw java.util.concurrent.CancellationException()
                acc.accumulate(event)
                event.contentBlockDelta().ifPresent { d -> d.delta().text().ifPresent { live.append(it.text()); onText(live.toString()) } }
            }
        }
        return acc.message()
    } catch (e: UnauthorizedException) { throw AiReader.Failure("خدمة الإنترنت غير مفعّلة حاليًا. راجع مسؤول التطبيق.", e)
    } catch (e: PermissionDeniedException) { throw AiReader.Failure("خدمة الإنترنت غير متاحة لهذا الحساب أو هذه الشبكة.", e)
    } catch (e: RateLimitException) { throw AiReader.Failure("الخدمة مزدحمة الآن. انتظر دقيقة ثم أعد المحاولة.", e)
    } catch (e: AnthropicServiceException) {
        throw AiReader.Failure(if (e.statusCode() >= 500) "الخدمة متوقفة مؤقتًا. أعد المحاولة بعد قليل." else "رفضت الخدمة الطلب (رمز ${e.statusCode()}). راجع مسؤول التطبيق.", e)
    } catch (e: AnthropicIoException) { throw AiReader.Failure("تعذّر الاتصال بالإنترنت. أعد المحاولة.", e) }
}
