package com.example.export

import android.content.Context
import android.net.wifi.WifiManager
import com.example.data.AudioEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
    private val scope = CoroutineScope(Dispatchers.IO)

    var currentServingRecord: AudioEntity? = null
        private set

    fun getLocalIpAddress(): String {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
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

    fun start(record: AudioEntity, port: Int = 8080, onStarted: (String) -> Unit, onError: (String) -> Unit) {
        stop()
        currentServingRecord = record

        serverJob = scope.launch {
            try {
                val server = ServerSocket(port)
                serverSocket = server
                val ip = getLocalIpAddress()
                val shareUrl = "http://$ip:$port"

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

    private fun handleClient(client: Socket, record: AudioEntity) {
        try {
            client.use { socket ->
                val reader = socket.getInputStream().bufferedReader()
                val requestLine = reader.readLine() ?: return
                val output = socket.getOutputStream()

                val file = File(record.filePath)
                if (requestLine.startsWith("GET /download")) {
                    serveFileDownload(output, file, record.outputFileName)
                } else {
                    serveHtmlLandingPage(output, record)
                }
            }
        } catch (_: Exception) {}
    }

    private fun serveHtmlLandingPage(output: OutputStream, record: AudioEntity) {
        val sizeFormatted = String.format(Locale.US, "%.1f MB", record.fileSizeBytes / (1024.0 * 1024.0))
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>${record.title} - Video to Audio Tool</title>
                <style>
                    body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; background: #000; color: #fff; text-align: center; padding: 40px 20px; }
                    .card { background: #1c1c1e; border: 1px solid #333; border-radius: 24px; padding: 32px 24px; max-width: 420px; margin: 0 auto; box-shadow: 0 10px 30px rgba(0,0,0,0.5); }
                    .icon { width: 64px; height: 64px; background: #007aff; border-radius: 50%; display: inline-flex; align-items: center; justify-content: center; font-size: 28px; margin-bottom: 16px; }
                    h2 { margin: 8px 0; font-size: 22px; }
                    p { color: #8e8e93; font-size: 14px; margin-bottom: 24px; }
                    .btn { display: block; background: #007aff; color: #fff; padding: 14px 20px; border-radius: 30px; text-decoration: none; font-weight: bold; font-size: 16px; transition: 0.2s; }
                    .btn:hover { background: #0056b3; }
                    .footer { font-size: 12px; color: #636366; margin-top: 24px; }
                </style>
            </head>
            <body>
                <div class="card">
                    <div class="icon">🎵</div>
                    <h2>${record.title}</h2>
                    <p>${record.artist} • ${record.format.uppercase()} ($sizeFormatted)</p>
                    <a class="btn" href="/download">Download Audio File</a>
                    <div class="footer">Transferred directly from Video to Audio Tool on Local Wi-Fi</div>
                </div>
            </body>
            </html>
        """.trimIndent()

        val response = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: text/html; charset=UTF-8\r\n" +
            "Content-Length: ${html.toByteArray().size}\r\n" +
            "Connection: close\r\n\r\n" + html

        output.write(response.toByteArray())
        output.flush()
    }

    private fun serveFileDownload(output: OutputStream, file: File, fileName: String) {
        if (!file.exists()) {
            val notFound = "HTTP/1.1 404 Not Found\r\nConnection: close\r\n\r\n"
            output.write(notFound.toByteArray())
            return
        }

        val header = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: application/octet-stream\r\n" +
            "Content-Disposition: attachment; filename=\"$fileName\"\r\n" +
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
