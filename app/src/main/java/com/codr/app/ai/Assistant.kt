package com.codr.app.ai

import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.BetaTool
import com.anthropic.models.beta.messages.BetaToolResultBlockParam
import com.anthropic.models.beta.messages.MessageCreateParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Something to show in the assistant panel. */
sealed interface AssistantEvent {
    data class Said(val text: String) : AssistantEvent
    data class UsedTool(val summary: String, val failed: Boolean) : AssistantEvent
}

/**
 * Bit helping in the 3D Workspace: Claude with tools that read and change the project.
 * The conversation is kept so follow-ups have context.
 */
class WorkspaceAssistant(private val claude: Claude, private val tools: ToolSet) {
    private var conversation: MessageCreateParams? = null

    private fun toPlain(v: Any?): Any? = when (v) {
        is JSONObject -> v.keys().asSequence().associateWith { toPlain(v.get(it)) }
        is JSONArray -> (0 until v.length()).map { toPlain(v.get(it)) }
        JSONObject.NULL -> null
        else -> v
    }

    private val betaTools: List<BetaTool> by lazy {
        tools.tools.map { t ->
            BetaTool.builder()
                .name(t.name)
                .description(t.description)
                .inputSchema(
                    BetaTool.InputSchema.builder()
                        .properties(JsonValue.from(toPlain(t.schema.getJSONObject("properties"))))
                        .required((0 until t.schema.getJSONArray("required").length()).map { t.schema.getJSONArray("required").getString(it) })
                        .build()
                )
                .build()
        }
    }

    fun reset() {
        conversation = null
    }

    /** Sends [text] and runs tools until Claude is done. [onEvent] is called from a background thread. */
    suspend fun send(text: String, onEvent: (AssistantEvent) -> Unit) = withContext(Dispatchers.IO) {
        var params = (conversation?.toBuilder() ?: claude.baseParams(SYSTEM).apply { betaTools.forEach { addTool(it) } })
            .addUserMessage(text)
            .build()
        try {
            for (round in 0 until 16) {
                val response = claude.client().beta().messages().create(params)
                val builder = params.toBuilder().addMessage(response)
                for (block in response.content()) {
                    block.text().ifPresent { if (it.text().isNotBlank()) onEvent(AssistantEvent.Said(it.text())) }
                }
                val stop = response.stopReason().orElse(null)
                if (stop == BetaStopReason.REFUSAL) {
                    onEvent(AssistantEvent.Said("(Claude declined to help with that.)"))
                    params = builder.build()
                    break
                }
                if (stop != BetaStopReason.TOOL_USE) {
                    params = builder.build()
                    break
                }
                // run every tool call from this turn, and send all results back together
                val results = ArrayList<BetaContentBlockParam>()
                for (block in response.content()) {
                    block.toolUse().ifPresent { use ->
                        @Suppress("UNCHECKED_CAST")
                        val input = JSONObject(use._input().convert(Map::class.java) as Map<String, Any?>)
                        val (out, failed) = tools.call(use.name(), input)
                        onEvent(AssistantEvent.UsedTool(describe(use.name(), input), failed))
                        results.add(
                            BetaContentBlockParam.ofToolResult(
                                BetaToolResultBlockParam.builder().toolUseId(use.id()).content(out).isError(failed).build()
                            )
                        )
                    }
                }
                params = builder.addUserMessageOfContentBlockParams(results).build()
            }
            conversation = params
        } catch (e: UnauthorizedException) {
            throw ClaudeException("Anthropic didn't accept the API key. Check it in Settings → Claude.")
        } catch (e: RateLimitException) {
            throw ClaudeException("Too many requests right now. Wait a moment and try again.")
        } catch (e: AnthropicServiceException) {
            throw ClaudeException("Claude had a problem (${e.statusCode()}). Try again in a moment.")
        } catch (e: java.io.IOException) {
            throw ClaudeException("Couldn't reach Claude. Are you online?")
        }
    }

    private fun describe(tool: String, a: JSONObject): String = when (tool) {
        "write_script" -> "Edited ${a.optString("path")}"
        "read_script" -> "Read ${a.optString("path")}"
        "create_instance" -> "Added ${a.optString("class_name")} ${a.optString("name")} in ${a.optString("parent_path")}"
        "set_properties" -> "Changed ${a.optString("path")}"
        "delete_instance" -> "Deleted ${a.optString("path")}"
        "run_project" -> "Ran the game"
        "get_tree" -> "Looked at the Explorer"
        "create_project" -> "Created project ${a.optString("name")}"
        "select_project" -> "Opened project ${a.optString("project")}"
        else -> tool.replace('_', ' ')
    }

    companion object {
        val SYSTEM = """
            You are Bit, the helper inside Codr's 3D Workspace, where learners build Roblox-style games on their phone with Luau.
            You can read and change the selected project with tools. Look at the tree before changing things, keep edits small and focused on what was asked, and run the game to check your work when it helps.
            Codr imitates the Roblox API: parts, models, scripts and LocalScripts, ModuleScripts with require, Players and characters with Humanoid, ScreenGuis (Frame, TextLabel, TextButton), ClickDetector, ProximityPrompt, RemoteEvents, TweenService, RunService, DataStoreService (saved on the phone), CollectionService and workspace:Raycast. Meshes, terrain, sounds and physics constraints aren't supported.
            The learner is here to learn: after changing code, explain briefly what you did and why, in plain words. If they ask how to do something themselves, guide them instead of doing all of it.
        """.trimIndent()
    }
}
