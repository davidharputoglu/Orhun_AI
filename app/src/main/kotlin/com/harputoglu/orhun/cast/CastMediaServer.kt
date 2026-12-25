package com.harputoglu.orhun.cast

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/**
 * Mini-serveur HTTP local qui sert un fichier choisi sur le téléphone au Chromecast
 * ou à l'Android TV. Il accepte les requêtes Range pour la lecture et le déplacement.
 */
object CastMediaServer {

    private data class Source(val uri: Uri, val mime: String, val size: Long)

    private val sources = ConcurrentHashMap<String, Source>()
    private var serverSocket: ServerSocket? = null
    private var localIp: String? = null
    private var localPort: Int = 0
    @Volatile private var appContext: Context? = null

    /** Enregistre un média local et retourne son URL HTTP accessible sur le Wi-Fi. */
    @Synchronized
    fun serve(context: Context, uri: Uri, mime: String): String? {
        val app = context.applicationContext
        val ip = findLocalIpv4() ?: return null
        appContext = app
        if (serverSocket == null) {
            val socket = runCatching { ServerSocket(0) }.getOrNull() ?: return null
            serverSocket = socket
            localPort = socket.localPort
            localIp = ip
            thread(isDaemon = true, name = "OrhunCastHttp") { acceptLoop(socket) }
        }
        val token = UUID.randomUUID().toString().replace("-", "")
        sources[token] = Source(uri, mime, querySize(app, uri))
        val base = "http://${localIp ?: ip}:$localPort/media/$token"
        return base
    }

    @Synchronized
    fun isServing(): Boolean = serverSocket?.isClosed == false && sources.isNotEmpty()

    @Synchronized
    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        localPort = 0
        localIp = null
        sources.clear()
    }

    private fun acceptLoop(server: ServerSocket) {
        while (!server.isClosed) {
            val client = runCatching { server.accept() }.getOrNull() ?: break
            thread(isDaemon = true, name = "OrhunCastHttpClient") {
                runCatching { handle(client) }
                runCatching { client.close() }
            }
        }
    }

    private fun handle(socket: Socket) {
        socket.soTimeout = 5_000
        val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.ISO_8859_1))
        val requestLine = reader.readLine() ?: return
        var rangeHeader: String? = null
        var headerCount = 0
        while (headerCount < 64) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
            headerCount++
            if (line.startsWith("Range:", ignoreCase = true)) {
                rangeHeader = line.substringAfter(':').trim()
            }
        }
        val parts = requestLine.split(" ")
        if (parts.size < 2) return
        val method = parts[0].uppercase()
        if (method != "GET" && method != "HEAD") {
            writeError(socket.getOutputStream(), "405 Method Not Allowed")
            return
        }
        val path = parts[1].substringBefore('?')
        val token = path.removePrefix("/media/").takeIf { path.startsWith("/media/") && it.isNotEmpty() }
        val source = token?.let { sources[it] }
        if (source == null) {
            writeError(socket.getOutputStream(), "404 Not Found")
            return
        }

        val range = CastHttp.parseRange(rangeHeader, source.size)
        val output = socket.getOutputStream()
        if (range is CastRange.Unsatisfiable) {
            val response = "HTTP/1.1 416 Range Not Satisfiable\r\n" +
                "Content-Range: bytes */${source.size}\r\n" +
                "Connection: close\r\n\r\n"
            output.write(response.toByteArray(Charsets.ISO_8859_1))
            output.flush()
            return
        }
        val start: Long
        val end: Long
        val status: String
        when (range) {
            is CastRange.Partial -> {
                start = range.start
                end = range.endInclusive
                status = "206 Partial Content"
            }
            else -> {
                start = 0L
                end = if (source.size > 0) source.size - 1L else 0L
                status = "200 OK"
            }
        }
        val length = if (source.size >= 0) (end - start + 1L).coerceAtLeast(0L) else -1L
        val headers = buildString {
            append("HTTP/1.1 ").append(status).append("\r\n")
            append("Content-Type: ").append(source.mime).append("\r\n")
            append("Accept-Ranges: bytes\r\n")
            if (length >= 0) append("Content-Length: ").append(length).append("\r\n")
            if (range is CastRange.Partial) {
                append("Content-Range: ")
                    .append(CastHttp.contentRange(start, end, source.size))
                    .append("\r\n")
            }
            append("Access-Control-Allow-Origin: *\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(Charsets.ISO_8859_1))
        if (method == "HEAD") {
            output.flush()
            return
        }
        var input: InputStream? = null
        try {
            input = openAt(source.uri, start) ?: return
            val buffer = ByteArray(16 * 1024)
            var remaining = length
            while (remaining != 0L) {
                val toRead = if (remaining < 0L) buffer.size else minOf(buffer.size.toLong(), remaining).toInt()
                val read = input.read(buffer, 0, toRead)
                if (read <= 0) break
                output.write(buffer, 0, read)
                if (remaining > 0L) remaining -= read
            }
            output.flush()
        } finally {
            runCatching { input?.close() }
        }
    }

    private fun openAt(uri: Uri, start: Long): InputStream? {
        val context = appContext ?: return null
        val stream = context.contentResolver.openInputStream(uri) ?: return null
        val buffered = BufferedInputStream(stream)
        if (start > 0) skipFully(buffered, start)
        return buffered
    }

    private fun skipFully(input: InputStream, count: Long) {
        var remaining = count
        val buffer = ByteArray(16 * 1024)
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
                continue
            }
            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (read <= 0) break
            remaining -= read
        }
    }

    private fun writeError(output: OutputStream, status: String) {
        val response = "HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        output.write(response.toByteArray(Charsets.ISO_8859_1))
        output.flush()
    }

    private fun querySize(context: Context, uri: Uri): Long {
        var size = -1L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) size = cursor.getLong(0)
            }
        }
        if (size < 0) {
            runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { descriptor ->
                    if (descriptor.length >= 0) size = descriptor.length
                }
            }
        }
        return size
    }

    /** Adresse IPv4 locale du Wi-Fi, sans dépendre d'une adresse publique. */
    fun findLocalIpv4(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val candidates = interfaces
                .filter { it.isUp && !it.isLoopback }
                .sortedByDescending { iface ->
                    val name = iface.name.lowercase()
                    when {
                        "wlan" in name || "wifi" in name || "wi-fi" in name -> 3
                        "eth" in name -> 2
                        else -> 1
                    }
                }
                .flatMap { iface -> iface.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
            candidates.firstOrNull { it.isSiteLocalAddress }?.hostAddress
        }.getOrNull()
    }
}
