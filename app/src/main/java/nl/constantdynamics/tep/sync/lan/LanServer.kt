package nl.constantdynamics.tep.sync.lan

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

/**
 * A very small HTTP/1.1 server for the home network: one POST per connection, JSON in and out, nothing else.
 * The bodies are sealed end to end (see [PbLan]); this only carries them.
 */
class LanServer(private val handle: (path: String, body: String) -> Pair<Int, String>) {
    private var socket: ServerSocket? = null
    private val pool = Executors.newFixedThreadPool(2) { r -> Thread(r, "tep-lan").apply { isDaemon = true } }

    val port: Int get() = socket?.localPort ?: 0
    val running: Boolean get() = socket?.isClosed == false

    /** Listens on [preferred] when free, else on any free port (found through the network service anyway). */
    @Synchronized
    fun start(preferred: Int = PbLan.PORT): Int {
        socket?.takeIf { !it.isClosed }?.let { return it.localPort }
        val s = ServerSocket().apply { reuseAddress = true }
        try {
            s.bind(InetSocketAddress(preferred))
        } catch (e: IOException) {
            s.bind(InetSocketAddress(0))
        }
        socket = s
        Thread({ loop(s) }, "tep-lan-accept").apply { isDaemon = true; start() }
        return s.localPort
    }

    @Synchronized
    fun stop() {
        runCatching { socket?.close() }
        socket = null
    }

    private fun loop(s: ServerSocket) {
        while (!s.isClosed) {
            val c = try {
                s.accept()
            } catch (e: IOException) {
                break
            }
            pool.execute { runCatching { serve(c) } }
        }
    }

    private fun serve(c: Socket) = c.use {
        it.soTimeout = 8_000
        val input = BufferedInputStream(it.getInputStream())
        val request = readLine(input) ?: return
        val parts = request.split(' ')
        if (parts.size < 2) return respond(it, 400, """{"error":"bad"}""")
        var length = 0
        while (true) {
            val line = readLine(input) ?: return
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0 && line.substring(0, colon).trim().equals("Content-Length", ignoreCase = true)) {
                length = line.substring(colon + 1).trim().toIntOrNull() ?: return respond(it, 400, """{"error":"bad"}""")
            }
        }
        if (parts[0] != "POST") return respond(it, 405, """{"error":"method"}""")
        if (length !in 0..MAX_BODY) return respond(it, 413, """{"error":"too-big"}""")
        val body = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(body, read, length - read)
            if (n < 0) return
            read += n
        }
        val (code, text) = try {
            handle(parts[1], String(body, Charsets.UTF_8))
        } catch (e: Exception) {
            500 to """{"error":"bad"}"""
        }
        respond(it, code, text)
    }

    private fun respond(c: Socket, code: Int, body: String) {
        val bytes = body.toByteArray()
        val head = "HTTP/1.1 $code ${reason(code)}\r\nContent-Type: application/json; charset=utf-8\r\n" +
            "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        c.getOutputStream().apply {
            write(head.toByteArray())
            write(bytes)
            flush()
        }
    }

    private fun reason(code: Int) = when (code) {
        200 -> "OK"; 400 -> "Bad Request"; 404 -> "Not Found"; 405 -> "Method Not Allowed"; 409 -> "Conflict"
        413 -> "Payload Too Large"; else -> "Error"
    }

    /** One header line without CRLF; null at the end of the stream or when a line is unreasonably long. */
    private fun readLine(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return if (out.size() == 0) null else out.toString("UTF-8")
            if (b == '\n'.code) return out.toString("UTF-8").trimEnd('\r')
            out.write(b)
            if (out.size() > 8_192) return null
        }
    }

    companion object {
        const val MAX_BODY = 512 * 1024
    }
}
