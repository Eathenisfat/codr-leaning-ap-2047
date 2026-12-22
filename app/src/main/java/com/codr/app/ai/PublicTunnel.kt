package com.codr.app.ai

import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import kotlin.concurrent.thread

/**
 * Makes the MCP server reachable from the internet through localhost.run, a free SSH tunnel
 * service, so a claude.ai custom connector (and the Claude phone app) can use it.
 *
 * Experimental: it depends on that third-party service, and anyone who learns the full URL
 * (which includes the secret token) can change the selected project while it's on.
 */
class PublicTunnel(private val localPort: Int) {
    @Volatile private var session: Session? = null

    fun start(onUrl: (String) -> Unit, onError: (String) -> Unit) {
        thread(name = "codr-tunnel", isDaemon = true) {
            try {
                val s = JSch().getSession("nokey", "localhost.run", 22)
                // localhost.run's host key isn't pinned here, so the tunnel's identity isn't verified
                s.setConfig("StrictHostKeyChecking", "no")
                s.setConfig("PreferredAuthentications", "none,keyboard-interactive,password")
                s.setServerAliveInterval(20_000)
                s.connect(20_000)
                session = s
                s.setPortForwardingR(80, "localhost", localPort)
                val shell = s.openChannel("shell") as ChannelShell
                val input = shell.inputStream
                shell.connect(15_000)
                val reader = input.bufferedReader()
                val url = Regex("""https://[A-Za-z0-9.-]+\.(lhr\.life|localhost\.run)""")
                var found = false
                while (s.isConnected) {
                    val line = reader.readLine() ?: break
                    val m = url.find(line)
                    if (m != null && !found) {
                        found = true
                        onUrl(m.value)
                    }
                }
                if (!found) onError("The tunnel service didn't give an address. It may be down; try again later.")
            } catch (e: Exception) {
                onError("Couldn't open the tunnel: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun stop() {
        runCatching { session?.disconnect() }
        session = null
    }
}
