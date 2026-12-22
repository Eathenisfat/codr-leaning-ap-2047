package com.codr.app.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codr.app.ui.AppState
import com.codr.app.ui.CodeBlock
import com.codr.app.ui.theme.extra

/** Settings section: let Claude Desktop, Claude Code or claude.ai use the 3D Workspace over MCP. */
@Composable
fun McpSection(state: AppState) {
    val context = LocalContext.current
    var error by remember { mutableStateOf<String?>(null) }
    var tunnelError by remember { mutableStateOf<String?>(null) }
    val server = state.mcp
    val main = remember { Handler(Looper.getMainLooper()) }

    fun copy(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Codr MCP", text))
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Connect Claude (MCP)", style = MaterialTheme.typography.titleLarge)
        Text(
            "Lets Claude on another device build in your 3D Workspace: read and edit scripts, add parts and GUIs, and run the game. " +
                "Keep Codr open while it's connected.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("MCP server", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Switch(checked = server != null, onCheckedChange = { on ->
                error = null
                if (on) {
                    try {
                        val s = McpServer(state.workspaceTools)
                        s.start()
                        state.mcp = s
                    } catch (e: Exception) {
                        error = "Couldn't start: ${e.message}"
                    }
                } else {
                    state.tunnel?.stop(); state.tunnel = null; state.tunnelUrl = null
                    server?.stop(); state.mcp = null
                }
            })
        }
        error?.let { Text(it, color = extra.error) }
        if (server != null) {
            val ips = McpServer.localAddresses()
            val url = "http://${ips.firstOrNull() ?: "PHONE-IP"}:${server.port}${server.path}"
            Text("On the same Wi-Fi, this is the address:", style = MaterialTheme.typography.bodyMedium)
            CodeBlock(url, "text")
            Row { TextButton(onClick = { copy(url) }) { Text("Copy address") } }
            if (ips.size > 1) Text("Other addresses: ${ips.drop(1).joinToString()}", style = MaterialTheme.typography.bodySmall, color = extra.muted)

            Text("Claude Code (on a computer):", style = MaterialTheme.typography.titleSmall)
            val cc = "claude mcp add --transport http codr $url"
            CodeBlock(cc, "text")
            TextButton(onClick = { copy(cc) }) { Text("Copy command") }

            Text("Claude Desktop: add this to claude_desktop_config.json (needs Node.js), then restart Claude Desktop:", style = MaterialTheme.typography.titleSmall)
            val desktop = """{
  "mcpServers": {
    "codr": {
      "command": "npx",
      "args": ["mcp-remote", "$url", "--allow-http"]
    }
  }
}"""
            CodeBlock(desktop, "javascript")
            TextButton(onClick = { copy(desktop) }) { Text("Copy config") }

            Text("Claude on your phone or claude.ai", style = MaterialTheme.typography.titleSmall)
            Text(
                "claude.ai connectors are reached from Anthropic's servers, so they need an internet address, not a Wi-Fi one. " +
                    "This switch opens a public tunnel through localhost.run (a free third-party service). Then add the https address as a custom connector " +
                    "in claude.ai Settings → Connectors (in a browser); it also works in the Claude app afterwards.",
                style = MaterialTheme.typography.bodySmall,
                color = extra.muted,
            )
            Text(
                "Experimental and untested. Anyone with the full address can change your selected project while the tunnel is on, so don't share it, and turn it off when you're done.",
                style = MaterialTheme.typography.bodySmall,
                color = extra.warn,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Public tunnel", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Switch(checked = state.tunnel != null, onCheckedChange = { on ->
                    tunnelError = null
                    if (on) {
                        val t = PublicTunnel(server.port)
                        state.tunnel = t
                        t.start(
                            onUrl = { u -> main.post { state.tunnelUrl = u + server.path } },
                            onError = { msg -> main.post { tunnelError = msg; state.tunnel = null; state.tunnelUrl = null } },
                        )
                    } else {
                        state.tunnel?.stop(); state.tunnel = null; state.tunnelUrl = null
                    }
                })
            }
            if (state.tunnel != null && state.tunnelUrl == null && tunnelError == null) Text("Opening…", color = extra.muted)
            state.tunnelUrl?.let { u ->
                CodeBlock(u, "text")
                TextButton(onClick = { copy(u) }) { Text("Copy connector address") }
            }
            tunnelError?.let { Text(it, color = extra.error) }
            Spacer(Modifier)
            Text("Requests so far: ${server.requestCount}", style = MaterialTheme.typography.bodySmall, color = extra.muted)
        }
    }
}
