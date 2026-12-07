package com.example.export

import android.content.Context
import android.net.wifi.WifiManager
import com.example.data.AudioEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.Locale

class LocalWifiServer(private val context: Context) {

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    var currentServingRecord: AudioEntity? = null
        private set

    fun getLocalIpAddress(): String {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                val addresses = iface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val addr = addresses.nextElement()
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        return addr.hostAddress ?: "127.0.0.1"
                    }
                }
            }
        } catch (_: Exception) {}
        return "127.0.0.1"
    }

    private fun bindAvailableSocket(preferredPort: Int): ServerSocket {
        for (candidate in preferredPort..(preferredPort + 10)) {
            runCatching { return ServerSocket(candidate) }
        }
        return ServerSocket(0)
    }

    fun start(record: AudioEntity, port: Int = 8080, onStarted: (String) -> Unit, onError: (String) -> Unit) {
        stop()
        currentServingRecord = record

        serverJob = scope.launch {
            try {
                val server = bindAvailableSocket(port)
                serverSocket = server
                val ip = getLocalIpAddress()
                val shareUrl = "http://$ip:${server.localPort}"

                withContext(Dispatchers.Main) {
                    onStarted(shareUrl)
                }

                while (isActive && !server.isClosed) {
                    val client = try {
                        server.accept()
                    } catch (_: Exception) {
                        break
                    }
                    scope.launch {
                        handleClient(client, record)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onError("Could not start local Wi-Fi share: ${e.localizedMessage}")
                }
            }
        }
    }

    private suspend fun handleClient(client: Socket, record: AudioEntity) {
        try {
            client.soTimeout = 15_000
            client.use { socket ->
                val reader = socket.getInputStream().bufferedReader()
                val requestLine = reader.readLine() ?: return
                val output = socket.getOutputStream()

                val file = File(record.filePath)
                when {
                    requestLine.startsWith("GET /bundle.zip") -> {
                        val safeBundleName = record.title
                            .replace(Regex("""[^\w.-]"""), "_")
                            .ifBlank { "audio_bundle" } + "_bundle.zip"
                        val header = "HTTP/1.1 200 OK\r\n" +
                            "Content-Type: application/zip\r\n" +
                            "Content-Disposition: attachment; filename=\"$safeBundleName\"\r\n" +
                            "Connection: close\r\n\r\n"
                        output.write(header.toByteArray(Charsets.US_ASCII))
                        ZipPackager.writeBundleToStream(record, output)
                        output.flush()
                    }
                    requestLine.startsWith("GET /download") -> {
                        serveFileDownload(
                            output,
                            file,
                            record.outputFileName,
                            com.example.engine.EngineRouter.mimeForExtension(record.format)
                        )
                    }
                    else -> {
                        serveHtmlLandingPage(output, record)
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun serveHtmlLandingPage(output: OutputStream, record: AudioEntity) {
        val sizeFormatted = String.format(Locale.US, "%.1f MB", record.fileSizeBytes / (1024.0 * 1024.0))
        val safeTitle = escapeHtml(record.title)
        val safeArtist = escapeHtml(record.artist)
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>$safeTitle - Video to Audio Tool</title>
                <style>
                    body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; background: #000; color: #fff; text-align: center; padding: 40px 20px; }
                    .card { background: #111114; border: 1px solid #2c2c35; border-radius: 24px; padding: 32px 24px; max-width: 420px; margin: 0 auto; }
                    .icon { width: 64px; height: 64px; background: #0a84ff; color: #fff; border-radius: 50%; display: inline-flex; align-items: center; justify-content: center; font-size: 28px; margin-bottom: 16px; }
                    h2 { margin: 8px 0; font-size: 22px; }
                    p { color: #b8b8c2; font-size: 14px; margin-bottom: 24px; }
                    .btn { display: block; background: #0a84ff; color: #fff; padding: 14px 20px; border-radius: 30px; text-decoration: none; font-weight: bold; font-size: 16px; margin-bottom: 10px; }
                    .btn-sec { display: block; background: transparent; border: 1px solid #2c2c35; color: #0a84ff; padding: 12px 20px; border-radius: 30px; text-decoration: none; font-weight: 600; font-size: 14px; }
                    .footer { font-size: 12px; color: #8e8e98; margin-top: 24px; }
                    @media (prefers-color-scheme: light) {
                        body { background: #fff; color: #0b0b0f; }
                        .card { background: #f5f5f7; border-color: #e2e2e8; }
                        .icon, .btn { background: #007aff; }
                        .btn-sec { border-color: #d1d1d6; color: #007aff; }
                        p { color: #52525b; }
                        .footer { color: #767680; }
                    }
                </style>
            </head>
            <body>
                <div class="card">
                    <div class="icon">♪</div>
                    <h2>$safeTitle</h2>
                    <p>$safeArtist • ${record.format.uppercase()} ($sizeFormatted)</p>
                    <a class="btn" href="/download">Download Audio File</a>
                    <a class="btn-sec" href="/bundle.zip">Download Complete Bundle (.ZIP)</a>
                    <div class="footer">Transferred directly from Video to Audio Tool on Local Wi-Fi</div>
                </div>
            </body>
            </html>
        """.trimIndent()

        val bytes = html.toByteArray(Charsets.UTF_8)
        val response = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: text/html; charset=UTF-8\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"

        output.write(response.toByteArray(Charsets.UTF_8))
        output.write(bytes)
        output.flush()
    }

    private fun serveFileDownload(
        output: OutputStream,
        file: File,
        fileName: String,
        mimeType: String = "application/octet-stream"
    ) {
        if (!file.exists()) {
            val notFound = "HTTP/1.1 404 Not Found\r\nConnection: close\r\n\r\n"
            output.write(notFound.toByteArray())
            return
        }

        val safeName = fileName.replace(Regex("""[^\w.-]"""), "_").ifBlank { "audio_track" }
        val header = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: $mimeType\r\n" +
            "Content-Disposition: attachment; filename=\"$safeName\"\r\n" +
            "Content-Length: ${file.length()}\r\n" +
            "Connection: close\r\n\r\n"

        output.write(header.toByteArray())
        FileInputStream(file).use { it.copyTo(output) }
        output.flush()
    }

    fun stop() {
        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
        currentServingRecord = null
    }
}
