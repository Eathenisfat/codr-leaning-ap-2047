package com.codr.app.ai

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.Executors

/**
 * A small MCP server (Streamable HTTP transport, JSON responses) so Claude Desktop, Claude Code
 * or a claude.ai connector can use the 3D Workspace tools.
 *
 * Only requests to /mcp/<token> are answered; the token is random and shown in the app.
 */
class McpServer(private val tools: ToolSet, val port: Int = 8765, val token: String = newToken()) {
    @Volatile private var socket: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()
    @Volatile var lastClient: String? = null
        private set
    @Volatile var requestCount = 0
        private set

    val path get() = "/mcp/$token"
    val running get() = socket?.isClosed == false

    fun start(bind: InetAddress? = null) {
        if (running) return
        val s = ServerSocket(port, 50, bind)
        socket = s
        pool.execute {
            while (!s.isClosed) {
                val client = try { s.accept() } catch (e: SocketException) { break }
                pool.execute { handle(client) }
            }
        }
    }

    fun stop() {
        socket?.close()
        socket = null
    }

    private fun handle(sock: Socket) {
        sock.use {
            sock.soTimeout = 30_000
            val input = BufferedInputStream(sock.getInputStream())
            val out = sock.getOutputStream()
            val requestLine = readLine(input) ?: return
            val headers = HashMap<String, String>()
            while (true) {
                val line = readLine(input) ?: return
                if (line.isEmpty()) break
                val i = line.indexOf(':')
                if (i > 0) headers[line.substring(0, i).trim().lowercase()] = line.substring(i + 1).trim()
            }
            val parts = requestLine.split(' ')
            val method = parts.getOrNull(0) ?: ""
            val target = parts.getOrNull(1)?.substringBefore('?') ?: ""
            if (target != path && target != "$path/") {
                respond(out, 404, "text/plain", "Not found")
                return
            }
            when (method) {
                "POST" -> {
                    val len = headers["content-length"]?.toIntOrNull() ?: 0
                    if (len > 5_000_000) { respond(out, 413, "text/plain", "Too large"); return }
                    val body = ByteArray(len)
                    var read = 0
                    while (read < len) {
                        val n = input.read(body, read, len - read)
                        if (n < 0) break
                        read += n
                    }
                    requestCount++
                    lastClient = sock.inetAddress.hostAddress
                    val reply = runCatching { dispatch(String(body, Charsets.UTF_8)) }.getOrElse { e ->
                        error(JSONObject.NULL, -32700, "Parse error: ${e.message}")
                    }
                    if (reply == null) respond(out, 202, "text/plain", "")
                    else respond(out, 200, "application/json", reply.toString(), mapOf("Mcp-Session-Id" to session))
                }
                "DELETE" -> respond(out, 200, "text/plain", "")
                // no server-to-client stream: tell clients to use plain POSTs
                else -> respond(out, 405, "text/plain", "Method not allowed", mapOf("Allow" to "POST, DELETE"))
            }
        }
    }

    private val session = UUID.randomUUID().toString()

    /** Handles one JSON-RPC message or a batch. Returns null for notifications. */
    fun dispatch(text: String): Any? {
        val trimmed = text.trim()
        if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            val out = JSONArray()
            for (i in 0 until arr.length()) handleOne(arr.getJSONObject(i))?.let { out.put(it) }
            return if (out.length() == 0) null else out
        }
        return handleOne(JSONObject(trimmed))
    }

    private fun handleOne(msg: JSONObject): JSONObject? {
        if (!msg.has("id")) return null // notification, e.g. notifications/initialized
        val id = msg.get("id")
        val params = msg.optJSONObject("params") ?: JSONObject()
        return when (msg.optString("method")) {
            "initialize" -> {
                val asked = params.optString("protocolVersion")
                val version = if (asked in SUPPORTED) asked else SUPPORTED.first()
                result(id, JSONObject()
                    .put("protocolVersion", version)
                    .put("capabilities", JSONObject().put("tools", JSONObject().put("listChanged", false)))
                    .put("serverInfo", JSONObject().put("name", "codr").put("title", "Codr 3D Workspace").put("version", "1.0"))
                    .put("instructions", INSTRUCTIONS))
            }
            "ping" -> result(id, JSONObject())
            "tools/list" -> result(id, JSONObject().put("tools", JSONArray().apply {
                for (t in tools.tools) put(JSONObject().put("name", t.name).put("description", t.description).put("inputSchema", t.schema))
            }))
            "tools/call" -> {
                val name = params.optString("name")
                val args = params.optJSONObject("arguments") ?: JSONObject()
                val (text, failed) = tools.call(name, args)
                result(id, JSONObject()
                    .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", text)))
                    .put("isError", failed))
            }
            "resources/list" -> result(id, JSONObject().put("resources", JSONArray()))
            "prompts/list" -> result(id, JSONObject().put("prompts", JSONArray()))
            else -> error(id, -32601, "Method not found: ${msg.optString("method")}")
        }
    }

    private fun result(id: Any, r: JSONObject) = JSONObject().put("jsonrpc", "2.0").put("id", id).put("result", r)
    private fun error(id: Any, code: Int, message: String) =
        JSONObject().put("jsonrpc", "2.0").put("id", id).put("error", JSONObject().put("code", code).put("message", message))

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val c = input.read()
            if (c < 0) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(c.toChar())
            if (sb.length > 16_384) return null
        }
    }

    private fun respond(out: OutputStream, code: Int, type: String, body: String, extra: Map<String, String> = emptyMap()) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val status = when (code) { 200 -> "OK"; 202 -> "Accepted"; 404 -> "Not Found"; 405 -> "Method Not Allowed"; 413 -> "Payload Too Large"; else -> "Error" }
        val head = StringBuilder("HTTP/1.1 $code $status\r\nContent-Type: $type\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n")
        for ((k, v) in extra) head.append("$k: $v\r\n")
        head.append("\r\n")
        out.write(head.toString().toByteArray())
        out.write(bytes)
        out.flush()
    }

    companion object {
        val SUPPORTED = listOf("2025-06-18", "2025-11-25", "2025-03-26")

        val INSTRUCTIONS = "These tools edit the learner's Codr 3D Workspace project on their phone: Roblox-style parts, " +
            "scripts and GUIs in Luau. Call get_tree first, keep changes focused, run_project to check, and explain what you changed."

        fun newToken(): String {
            val b = ByteArray(18)
            SecureRandom().nextBytes(b)
            return b.joinToString("") { "%02x".format(it) }
        }

        /** The phone's addresses on the local network (Wi-Fi), for showing the connect URL. */
        fun localAddresses(): List<String> = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .map { it.hostAddress ?: "" }
                .filter { it.isNotEmpty() }
        }.getOrDefault(emptyList())
    }
}
