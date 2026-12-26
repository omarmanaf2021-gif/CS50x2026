package com.waraqati.app.online

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.*
import com.anthropic.helpers.BetaMessageAccumulator
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.*
import com.waraqati.app.core.Prompts
import java.time.Duration

/** Reads a page with Claude. */
class ClaudeReader(key: String, baseUrl: String? = null) : AutoCloseable {
    class Failure(message: String, cause: Throwable? = null) : Exception(message, cause)

    private val client: AnthropicClient = AnthropicOkHttpClient.builder().apiKey(key).timeout(Duration.ofMinutes(6)).maxRetries(2)
        .apply { if (baseUrl != null) baseUrl(baseUrl) }.build()

    fun read(jpegBase64: String, cancelled: () -> Boolean, onText: (String) -> Unit): String {
        val image = BetaContentBlockParam.ofImage(BetaImageBlockParam.builder().source(
            BetaBase64ImageSource.builder().mediaType(BetaBase64ImageSource.MediaType.IMAGE_JPEG).data(jpegBase64).build()).build())
        val text = BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(Prompts.TRANSCRIBE + Prompts.CLAUDE_EXTRA).build())
        val params = MessageCreateParams.builder()
            .model(MODEL).maxTokens(32000L)
            .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.MEDIUM).build())
            .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01).fallbacksDefault()
            .addUserMessageOfContentBlockParams(listOf(image, text))
            .build()
        try {
            val acc = BetaMessageAccumulator.create()
            val live = StringBuilder()
            client.beta().messages().createStreaming(params).use { stream ->
                for (event in stream.stream().iterator()) {
                    if (cancelled()) throw java.util.concurrent.CancellationException()
                    acc.accumulate(event)
                    event.contentBlockDelta().ifPresent { d -> d.delta().text().ifPresent { live.append(it.text()); onText(live.toString()) } }
                }
            }
            val message = acc.message()
            when (message.stopReason().orElse(null)) {
                BetaStopReason.REFUSAL -> throw Failure("اعتذر Claude عن قراءة هذه الصفحة. جرّب القراءة بلا إنترنت.")
                BetaStopReason.MAX_TOKENS -> throw Failure("الصفحة طويلة جدًا. صوّرها على جزأين.")
                else -> {}
            }
            return message.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("\n").ifBlank { throw Failure("لم يُعثر على نص في الصورة.") }
        } catch (e: UnauthorizedException) { throw Failure("خدمة الإنترنت غير مفعّلة حاليًا. راجع مسؤول التطبيق.", e)
        } catch (e: PermissionDeniedException) { throw Failure("خدمة الإنترنت غير متاحة لهذا الحساب أو هذه الشبكة.", e)
        } catch (e: RateLimitException) { throw Failure("الخدمة مزدحمة الآن. انتظر دقيقة ثم أعد المحاولة.", e)
        } catch (e: AnthropicServiceException) {
            throw Failure(if (e.statusCode() >= 500) "الخدمة متوقفة مؤقتًا. أعد المحاولة بعد قليل." else "رفضت الخدمة الطلب (رمز ${e.statusCode()}). راجع مسؤول التطبيق.", e)
        } catch (e: AnthropicIoException) { throw Failure("تعذّر الاتصال بالإنترنت. يمكنك استخدام القراءة بلا إنترنت.", e) }
    }

    override fun close() = client.close()

    companion object { const val MODEL = "claude-opus-5-6" }
}
