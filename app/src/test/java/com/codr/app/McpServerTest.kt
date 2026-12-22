package com.codr.app

import com.codr.app.ai.McpServer
import com.codr.app.ai.ToolSet
import com.codr.app.ai.WorkspaceTool
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

/** Talks to the MCP server over real HTTP the way an MCP client would. */
class McpServerTest {
    private val tools = object : ToolSet {
        override val tools = listOf(WorkspaceTool("get_tree", "Show the tree", JSONObject().put("type", "object").put("properties", JSONObject()).put("required", JSONArray())) { "" })
        override fun call(name: String, args: JSONObject) = if (name == "get_tree") "Workspace [Workspace]" to false else "Unknown tool $name" to true
    }

    private fun post(url: String, body: String): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("Accept", "application/json, text/event-stream")
        c.outputStream.use { it.write(body.toByteArray()) }
        val code = c.responseCode
        val text = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
        return code to text
    }

    @Test
    fun speaksMcpOverHttp() {
        val server = McpServer(tools, port = 0.let { java.net.ServerSocket(0).use { s -> s.localPort } })
        server.start(InetAddress.getLoopbackAddress())
        try {
            val base = "http://127.0.0.1:${server.port}${server.path}"
            val (c1, init) = post(base, """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"test","version":"1"}}}""")
            assertEquals(200, c1)
            assertEquals("2025-06-18", JSONObject(init).getJSONObject("result").getString("protocolVersion"))
            val (c2, _) = post(base, """{"jsonrpc":"2.0","method":"notifications/initialized"}""")
            assertEquals(202, c2)
            val (_, list) = post(base, """{"jsonrpc":"2.0","id":2,"method":"tools/list"}""")
            assertEquals("get_tree", JSONObject(list).getJSONObject("result").getJSONArray("tools").getJSONObject(0).getString("name"))
            val (_, call) = post(base, """{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"get_tree","arguments":{}}}""")
            val r = JSONObject(call).getJSONObject("result")
            assertEquals("Workspace [Workspace]", r.getJSONArray("content").getJSONObject(0).getString("text"))
            assertEquals(false, r.getBoolean("isError"))
            // the wrong token gets nothing
            val (c4, _) = post("http://127.0.0.1:${server.port}/mcp/wrong", """{"jsonrpc":"2.0","id":4,"method":"tools/list"}""")
            assertEquals(404, c4)
            assertTrue(server.requestCount >= 4)
        } finally {
            server.stop()
        }
    }

    /**
     * Optional: with CODR_MCP_CLIENT pointing at a script that uses the official MCP TypeScript SDK
     * client, check a real client can connect, list tools and call one.
     */
    @Test
    fun officialClientCanConnect() {
        val script = System.getenv("CODR_MCP_CLIENT") ?: return
        val port = java.net.ServerSocket(0).use { it.localPort }
        val server = McpServer(tools, port = port)
        server.start(InetAddress.getLoopbackAddress())
        try {
            val p = ProcessBuilder("node", script, "http://127.0.0.1:$port${server.path}")
                .directory(java.io.File(script).parentFile).redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText()
            p.waitFor()
            println("official client said: $out")
            assertTrue(out, out.contains("tools: get_tree"))
            assertTrue(out, out.contains("call: Workspace [Workspace] isError: false"))
        } finally {
            server.stop()
        }
    }
}
