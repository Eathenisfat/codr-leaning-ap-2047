package com.codr.app.ai

import android.content.Context
import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.http.StreamResponse
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.helpers.BetaMessageAccumulator
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaRawMessageStreamEvent
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import com.codr.app.data.SecretBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The Claude models the learner can pick from in Settings. */
data class ClaudeModel(val id: String, val label: String, val note: String, val supportsFallback: Boolean)

val CLAUDE_MODELS = listOf(
    ClaudeModel("claude-opus-5-6", "Claude Opus 5.6", "Best explanations. Costs the most per question.", true),
    ClaudeModel("claude-sonnet-5-6", "Claude Sonnet 5.6", "Very good, about half the cost of Opus.", true),
    ClaudeModel("claude-haiku-5-5", "Claude Haiku 5.5", "Fast and cheapest; simpler answers.", false),
)

/** API key (encrypted) and model choice. */
class ClaudeSettings(context: Context) {
    private val box = SecretBox(context, "claude", "codr_claude_api_key")

    var apiKey: String
        get() = box.getSecret("apiKey")
        set(v) = box.putSecret("apiKey", v.trim())

    var modelId: String
        get() = box.getPlain("model", CLAUDE_MODELS.first().id)
        set(v) = box.putPlain("model", v)

    val hasKey get() = apiKey.isNotBlank()
    val model get() = CLAUDE_MODELS.firstOrNull { it.id == modelId } ?: CLAUDE_MODELS.first()
}

/** One message in a conversation with Claude, kept as plain text for the UI. */
data class ChatTurn(val fromUser: Boolean, val text: String)

class ClaudeException(message: String) : Exception(message)

/** Talks to Claude through the official Anthropic Java SDK. */
class Claude(
    private val apiKey: () -> String,
    private val modelChoice: () -> ClaudeModel,
    /** Only set in tests, to talk to a fake server. */
    private val baseUrl: String? = null,
) {
    constructor(settings: ClaudeSettings) : this({ settings.apiKey }, { settings.model })

    @Volatile private var cached: Pair<String, AnthropicClient>? = null

    fun client(): AnthropicClient {
        val key = apiKey()
        if (key.isBlank()) throw ClaudeException("Add an Anthropic API key in Settings → Claude first.")
        cached?.let { (k, c) -> if (k == key) return c }
        val b = AnthropicOkHttpClient.builder().apiKey(key)
        if (baseUrl != null) b.baseUrl(baseUrl)
        val c = b.build()
        cached = key to c
        return c
    }

    /** Request settings shared by every call: the chosen model, medium effort, and refusal fallbacks. */
    fun baseParams(system: String, maxTokens: Long = 16000L): MessageCreateParams.Builder {
        val model = modelChoice()
        val b = MessageCreateParams.builder()
            .model(model.id)
            .maxTokens(maxTokens)
            .system(system)
            .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.MEDIUM).build())
        if (model.supportsFallback) {
            // if a safety check declines, the server retries on a model that can answer
            b.fallbacksDefault().addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
        }
        return b
    }

    /**
     * Streams a reply to [history] (the last turn is the newest user message).
     * [onText] gets the reply so far, from a background thread.
     */
    suspend fun reply(system: String, history: List<ChatTurn>, onText: (String) -> Unit): String = withContext(Dispatchers.IO) {
        val params = baseParams(system).apply {
            for (t in history) {
                if (t.fromUser) addUserMessage(t.text) else addAssistantMessage(t.text)
            }
        }.build()
        val acc = BetaMessageAccumulator.create()
        val sb = StringBuilder()
        try {
            client().beta().messages().createStreaming(params).use { stream: StreamResponse<BetaRawMessageStreamEvent> ->
                stream.stream().forEach { event ->
                    acc.accumulate(event)
                    event.contentBlockDelta().ifPresent { d ->
                        d.delta().text().ifPresent { t ->
                            sb.append(t.text())
                            onText(sb.toString())
                        }
                    }
                }
            }
        } catch (e: UnauthorizedException) {
            throw ClaudeException("Anthropic didn't accept the API key. Check it in Settings → Claude.")
        } catch (e: PermissionDeniedException) {
            throw ClaudeException("This API key isn't allowed to use ${modelChoice().label}. Try another model in Settings.")
        } catch (e: RateLimitException) {
            throw ClaudeException("Too many requests right now. Wait a moment and try again.")
        } catch (e: AnthropicServiceException) {
            throw ClaudeException("Claude had a problem (${e.statusCode()}). Try again in a moment.")
        } catch (e: java.io.IOException) {
            throw ClaudeException("Couldn't reach Claude. Are you online?")
        }
        val message = acc.message()
        if (message.stopReason().orElse(null) == BetaStopReason.REFUSAL) {
            throw ClaudeException("Claude declined to answer that one.")
        }
        sb.toString().ifBlank {
            message.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("")
        }
    }

    companion object {
        /** How Bit should talk to learners. Kept short and fixed so it caches well. */
        val TUTOR = """
            You are Bit, the friendly tutor inside Codr, an app where people of any age learn to code (Luau for Roblox, Python, JavaScript, HTML/CSS, Java, C++, C#).
            Explain clearly and kindly, for a beginner unless the learner shows they know more. Use short paragraphs and small code examples in fenced blocks.
            When the learner got something wrong, explain why their answer doesn't work and why the right one does, without making them feel bad.
            Codr runs Luau with a small imitation of the Roblox API, not real Roblox; mention that only when it matters.
            Don't invent facts about Codr's features. If you aren't sure, say so.
        """.trimIndent()
    }
}
