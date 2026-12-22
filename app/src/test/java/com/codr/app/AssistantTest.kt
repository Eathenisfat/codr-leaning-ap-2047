package com.codr.app

import com.codr.app.ai.AssistantEvent
import com.codr.app.ai.Claude
import com.codr.app.ai.ClaudeModel
import com.codr.app.ai.ToolSet
import com.codr.app.ai.WorkspaceAssistant
import com.codr.app.ai.WorkspaceTool
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket
import java.util.Collections
import kotlin.concurrent.thread

/**
 * Runs the assistant's tool loop against a tiny fake Messages API, so we can check what the SDK
 * sends and that tool calls go round correctly (no real API key or network needed).
 */
class AssistantTest {
    private class FakeApi(private val replies: List<String>) : AutoCloseable {
        val server = ServerSocket(0)
        val requests: MutableList<JSONObject> = Collections.synchronizedList(ArrayList())
        val headers: MutableList<String> = Collections.synchronizedList(ArrayList())
        private val t = thread(isDaemon = true) {
            var i = 0
            while (!server.isClosed) {
                val s = runCatching { server.accept() }.getOrNull() ?: break
                s.use { sock ->
                    val input = sock.getInputStream().bufferedReader()
                    var len = 0
                    val head = StringBuilder()
                    while (true) {
                        val line = input.readLine() ?: break
                        if (line.isEmpty()) break
                        head.append(line).append('\n')
                        if (line.lowercase().startsWith("content-length:")) len = line.substringAfter(':').trim().toInt()
                    }
                    val body = CharArray(len)
                    var read = 0
                    while (read < len) read += input.read(body, read, len - read)
                    headers.add(head.toString())
                    requests.add(JSONObject(String(body)))
                    val reply = replies[minOf(i++, replies.size - 1)].toByteArray()
                    val out = sock.getOutputStream()
                    out.write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${reply.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    out.write(reply)
                    out.flush()
                }
            }
        }
        val url get() = "http://127.0.0.1:${server.localPort}"
        override fun close() = server.close()
    }

    private fun message(stop: String, vararg content: JSONObject) = JSONObject()
        .put("id", "msg_1").put("type", "message").put("role", "assistant").put("model", "claude-opus-5-6")
        .put("content", JSONArray(content.toList())).put("stop_reason", stop).put("stop_sequence", JSONObject.NULL)
        .put("usage", JSONObject().put("input_tokens", 10).put("output_tokens", 5))
        .toString()

    @Test
    fun toolLoopRunsToolsAndSendsResultsBack() {
        val toolUse = JSONObject().put("type", "tool_use").put("id", "toolu_1").put("name", "write_script")
            .put("input", JSONObject().put("path", "ServerScriptService/Main").put("source", "print('hi')"))
        val api = FakeApi(listOf(
            message("tool_use", JSONObject().put("type", "text").put("text", "I'll update the script."), toolUse),
            message("end_turn", JSONObject().put("type", "text").put("text", "Done! It now prints hi.")),
        ))
        val calls = ArrayList<Pair<String, JSONObject>>()
        val tools = object : ToolSet {
            override val tools = listOf(
                WorkspaceTool("write_script", "Write a script", JSONObject()
                    .put("type", "object")
                    .put("properties", JSONObject().put("path", JSONObject().put("type", "string")).put("source", JSONObject().put("type", "string")))
                    .put("required", JSONArray(listOf("path", "source")))) { "Saved." },
            )
            override fun call(name: String, args: JSONObject): Pair<String, Boolean> {
                calls.add(name to args)
                return "Saved ${args.getString("path")}." to false
            }
        }
        val claude = Claude({ "test-key" }, { ClaudeModel("claude-opus-5-6", "Opus", "", true) }, api.url)
        val events = ArrayList<AssistantEvent>()
        api.use {
            runBlocking { WorkspaceAssistant(claude, tools).send("Make it print hi") { events.add(it) } }
        }
        // the tool ran with Claude's arguments
        assertEquals(1, calls.size)
        assertEquals("print('hi')", calls[0].second.getString("source"))
        // the second request carries the tool result for the right tool_use id
        assertEquals(2, api.requests.size)
        val second = api.requests[1].getJSONArray("messages")
        val last = second.getJSONObject(second.length() - 1)
        val result = last.getJSONArray("content").getJSONObject(0)
        assertEquals("tool_result", result.getString("type"))
        assertEquals("toolu_1", result.getString("tool_use_id"))
        // request settings: model, tool schema, fallbacks beta, medium effort
        val first = api.requests[0]
        assertEquals("claude-opus-5-6", first.getString("model"))
        assertEquals("write_script", first.getJSONArray("tools").getJSONObject(0).getString("name"))
        assertEquals("default", first.get("fallbacks").toString())
        assertEquals("medium", first.getJSONObject("output_config").getString("effort"))
        assertTrue(api.headers[0].contains("server-side-fallback-2026-07-01"))
        // the SDK sends the key itself (as x-api-key or a Bearer token, depending on API version)
        assertTrue(api.headers[0], api.headers[0].contains("Bearer test-key") || api.headers[0].lowercase().contains("x-api-key: test-key"))
        // what the learner sees
        assertTrue(events.any { it is AssistantEvent.UsedTool && it.summary == "Edited ServerScriptService/Main" })
        assertTrue(events.any { it is AssistantEvent.Said && it.text.startsWith("Done!") })
    }
}
