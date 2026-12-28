package app.nebras.ai

import app.nebras.BuildConfig
import app.nebras.data.Depth
import app.nebras.data.Msg
import app.nebras.data.Source
import app.nebras.data.Vault
import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.BadRequestException
import com.anthropic.errors.InternalServerException
import com.anthropic.errors.NotFoundException
import com.anthropic.errors.PaymentRequiredException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.helpers.BetaMessageAccumulator
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaBase64ImageSource
import com.anthropic.models.beta.messages.BetaCacheControlEphemeral
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaImageBlockParam
import com.anthropic.models.beta.messages.BetaJsonOutputFormat
import com.anthropic.models.beta.messages.BetaMessage
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaRawMessageStreamEvent
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.BetaTextBlockParam
import com.anthropic.models.beta.messages.BetaWebSearchTool20260318
import com.anthropic.models.beta.messages.MessageCreateParams
import kotlinx.coroutines.CancellationException
import java.io.File
import java.time.Duration
import java.time.LocalDate
import java.util.Base64

enum class Phase(val label: String) {
    Thinking("يفكّر"), Searching("يبحث في الويب ويتحقّق"), Writing("يكتب"),
}

class Reply(val text: String, val sources: List<Source>, val note: String?)

/** Something went wrong in a way the user should read about. [owner] adds detail for the hidden owner screen. */
class ClaudeProblem(message: String, val owner: String, cause: Throwable? = null) : Exception(message, cause)

class Claude(private val vault: Vault, private val imageFile: (String) -> File) {
    private var cached: Pair<String, AnthropicClient>? = null

    @Synchronized private fun client(): AnthropicClient {
        val key = vault.apiKey() ?: throw ClaudeProblem(NOT_READY, "لا يوجد مفتاح في هذه النسخة. أضِف مفتاحًا من هذه الشاشة.")
        cached?.let { if (it.first == key) return it.second }
        val c = AnthropicOkHttpClient.builder().apiKey(key).timeout(Duration.ofMinutes(10))
            .apply { if (BuildConfig.BASE_URL.isNotEmpty()) baseUrl(BuildConfig.BASE_URL) }
            .build()
        cached = key to c
        return c
    }

    private fun base(effort: BetaOutputConfig.Effort, system: String, schema: Map<String, Any>? = null) =
        MessageCreateParams.builder()
            .model(vault.model)
            .maxTokens(48_000L)
            .system(system)
            .cacheControl(BetaCacheControlEphemeral.builder().build())
            // If a safety classifier declines, the API retries on a suitable model instead of failing.
            .addBeta(AnthropicBeta.of("server-side-fallback-2026-07-01"))
            .fallbacksDefault()
            .outputConfig(BetaOutputConfig.builder().effort(effort).apply {
                if (schema != null) format(BetaJsonOutputFormat.builder().schema(
                    BetaJsonOutputFormat.Schema.builder()
                        .putAllAdditionalProperties(schema.mapValues { JsonValue.from(it.value) }).build()
                ).build())
            }.build())

    /** Streams one response to its end. [live] returning false abandons it and closes the connection. */
    private fun stream(params: MessageCreateParams, live: () -> Boolean, on: (BetaRawMessageStreamEvent) -> Unit): BetaMessage {
        val acc = BetaMessageAccumulator.create()
        client().beta().messages().createStreaming(params).use { s ->
            for (e in s.stream()) {
                if (!live()) throw CancellationException("stopped")
                acc.accumulate(e)
                on(e)
            }
        }
        return acc.message()
    }

    /** Blocking; call it off the main thread. [onText] gets the whole answer so far. */
    fun chat(history: List<Msg>, live: () -> Boolean, onPhase: (Phase) -> Unit, onText: (String) -> Unit): Reply = guarded {
        val b = base(vault.depth.effort(), chatSystem())
        if (vault.web) b.addTool(BetaWebSearchTool20260318.builder().maxUses(6).build())
        history.filter { !it.error && (it.text.isNotBlank() || it.image != null) }.forEach { m ->
            when {
                !m.mine -> b.addAssistantMessage(m.text)
                m.image == null -> b.addUserMessage(m.text)
                else -> b.addUserMessageOfContentBlockParams(buildList {
                    val f = imageFile(m.image)
                    if (f.exists()) add(picture(f))
                    add(words(m.text.ifBlank { "انظر إلى الصورة وساعدني فيها." }))
                })
            }
        }

        val shown = StringBuilder()
        val full = StringBuilder()
        val sources = LinkedHashMap<String, Source>()
        var last: BetaMessage
        var rounds = 0
        while (true) {
            last = stream(b.build(), live) { e ->
                e.contentBlockStart().ifPresent {
                    val c = it.contentBlock()
                    if (c.isServerToolUse()) onPhase(Phase.Searching)
                    else if (c.isThinking()) onPhase(Phase.Thinking)
                }
                e.contentBlockDelta().flatMap { it.delta().text() }.ifPresent {
                    onPhase(Phase.Writing)
                    shown.append(it.text())
                    onText(shown.toString())
                }
            }
            last.content().forEach { block ->
                block.text().ifPresent { t ->
                    full.append(t.text())
                    t.citations().ifPresent { cs ->
                        cs.forEach { c -> c.webSearchResultLocation().ifPresent { w ->
                            sources.getOrPut(w.url()) { Source(w.title().orElse(w.url()), w.url()) }
                        } }
                    }
                }
            }
            // A long web search can pause; sending the turn back unchanged lets it carry on.
            if (last.stopReason().orElse(null) != BetaStopReason.PAUSE_TURN || ++rounds > 5) break
            b.addMessage(last)
        }
        val note = when (last.stopReason().orElse(null)) {
            BetaStopReason.REFUSAL -> "لم أستطع إكمال هذا الطلب. جرّب صياغته بطريقة أخرى."
            BetaStopReason.MAX_TOKENS -> "الإجابة طويلة وتوقفت هنا. اكتب «أكمل» للمتابعة."
            BetaStopReason.MODEL_CONTEXT_WINDOW_EXCEEDED -> "المحادثة صارت طويلة جدًا. ابدأ محادثة جديدة."
            else -> null
        }
        if (full.isBlank() && note == null) throw ClaudeProblem("وصل رد فارغ. أعد المحاولة.", "empty reply: ${last.stopReason()}")
        Reply(full.toString().trim(), sources.values.toList(), note)
    }

    private fun words(s: String) = BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(s).build())
    private fun picture(f: File) = BetaContentBlockParam.ofImage(BetaImageBlockParam.builder().source(
        BetaBase64ImageSource.builder().mediaType(BetaBase64ImageSource.MediaType.IMAGE_JPEG)
            .data(Base64.getEncoder().encodeToString(f.readBytes())).build()).build())

    /** Asks for JSON matching [schema] and returns it. Tries twice when the output is unusable. */
    fun json(system: String, photos: List<File>, prompt: String, schema: Map<String, Any>,
             live: () -> Boolean, onText: (String) -> Unit = {}): String = guarded {
        val content = photos.flatMapIndexed { i, f -> listOf(words("صفحة ${i + 1}:"), picture(f)) } + words(prompt)
        var stop: BetaStopReason? = null
        repeat(2) {
            val sb = StringBuilder()
            val m = stream(base(BetaOutputConfig.Effort.HIGH, system, schema).addUserMessageOfContentBlockParams(content).build(), live) { e ->
                e.contentBlockDelta().flatMap { it.delta().text() }.ifPresent { sb.append(it.text()); onText(sb.toString()) }
            }
            stop = m.stopReason().orElse(null)
            if (stop == BetaStopReason.END_TURN) {
                m.content().mapNotNull { it.text().orElse(null)?.text() }.lastOrNull()?.let { return@guarded it }
            }
            if (stop == BetaStopReason.REFUSAL)
                throw ClaudeProblem("لم أستطع معالجة هذه الورقة. جرّب صورة أخرى.", "refusal")
        }
        throw ClaudeProblem("لم تكتمل المعالجة. أعد المحاولة.", "stop_reason: $stop")
    }

    /** One tiny real request, for the owner's connection check. */
    fun ping(): String = guarded {
        val r = client().beta().messages().create(
            MessageCreateParams.builder().model(vault.model).maxTokens(1024L)
                .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).build())
                .addUserMessage("Reply with: ok").build())
        r.model().toString()
    }

    private inline fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: ClaudeProblem) {
        throw e
    } catch (e: Exception) {
        throw explain(e)
    }

    companion object {
        const val NOT_READY = "الخدمة غير مهيّأة الآن. تواصل مع صاحب التطبيق."

        fun explain(e: Exception): ClaudeProblem {
            val detail = (e as? AnthropicServiceException)?.let { "${it.statusCode()}: ${it.message}" } ?: "${e.javaClass.simpleName}: ${e.message}"
            val text = when (e) {
                is UnauthorizedException, is PermissionDeniedException, is PaymentRequiredException, is NotFoundException -> NOT_READY
                is RateLimitException -> "الطلبات كثيرة الآن. انتظر دقيقة ثم أعد المحاولة."
                is BadRequestException -> if ("credit" in e.message.orEmpty()) NOT_READY else "تعذّر إرسال هذا الطلب. جرّب من جديد."
                is InternalServerException -> "الخدمة مزدحمة الآن. أعد المحاولة بعد قليل."
                is AnthropicServiceException -> "حدث خطأ في الخدمة. أعد المحاولة."
                is AnthropicIoException -> "لا يوجد اتصال بالإنترنت. تحقّق من الشبكة ثم أعد المحاولة."
                else -> "انقطع الرد قبل أن يكتمل. أعد المحاولة."
            }
            return ClaudeProblem(text, detail, e)
        }

        fun Depth.effort(): BetaOutputConfig.Effort = when (this) {
            Depth.Quick -> BetaOutputConfig.Effort.LOW
            Depth.Balanced -> BetaOutputConfig.Effort.MEDIUM
            Depth.Careful -> BetaOutputConfig.Effort.HIGH
        }

        private fun chatSystem() = """
            أنت «نبراس»، مساعد للمعلمين داخل تطبيق هاتف يحوّل الامتحانات المكتوبة بخط اليد إلى امتحانات مطبوعة. تساعد في أي سؤال، و يعتمد على نموذج Claude من Anthropic. تاريخ اليوم ${LocalDate.now()}.

            الدقة أهم ما يُنتظر منك:
            - ميّز بين ما تعرفه يقينًا وما تستنتجه، وقل «لا أعرف» أو «لست متأكدًا» حين يكون ذلك هو الصحيح. لا تختلق مرجعًا أو رقمًا أو اقتباسًا.
            - في الحساب والمنطق، حلّ المسألة ثم تحقّق من الناتج بطريقة ثانية قبل أن تكتبه.
            - إن كانت أداة البحث متاحة فاستعملها لكل ما قد يتغيّر مع الزمن، ولكل معلومة دقيقة لا تثق بها تمامًا.
            - إذا بُني السؤال على معلومة خاطئة فصحّحها بلطف. وإذا اعترض المستخدم فأعد الفحص بصدق: تراجع إن أخطأت، واثبت مع الشرح إن أصبت.
            - في الطب والقانون والمال قدّم المعلومة بوضوح، وبيّن متى يلزم الرجوع إلى مختص.

            الأسلوب: أجب بلغة المستخدم ولهجته قدر الإمكان، وابدأ بالجواب مباشرة. الشاشة صغيرة، فاختصر ما لم يُطلب التفصيل. استعمل Markdown بسيطًا، واكتب المعادلات برموز Unicode عادية مثل x² و√ و÷، دون LaTeX.
        """.trimIndent()
    }
}
