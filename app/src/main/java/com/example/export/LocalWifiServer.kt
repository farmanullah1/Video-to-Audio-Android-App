package com.example.export

import android.content.Context
import com.example.data.AudioEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class WifiShareSession(
    val baseUrl: String,
    val qrUrl: String,
    val pin: String
)

class LocalWifiServer(
    private val context: Context,
    private val bindAddressOverride: InetAddress? = null
) {

    companion object {
        const val IDLE_TIMEOUT_MS: Long = 5 * 60 * 1000L

        internal enum class Endpoint {
            LANDING,
            DOWNLOAD,
            BUNDLE_ZIP
        }

        internal data class ParsedRequest(
            val endpoint: Endpoint,
            val pin: String?
        )

        internal fun generatePin(random: SecureRandom = SecureRandom()): String {
            return String.format(Locale.US, "%04d", random.nextInt(10_000))
        }

        internal fun parseRequestLine(requestLine: String): ParsedRequest {
            val parts = requestLine.trim().split(' ')
            val rawTarget = parts.getOrNull(1) ?: "/"
            val path = rawTarget.substringBefore('?')
            val query = rawTarget.substringAfter('?', "")
            val pin = query.split('&')
                .asSequence()
                .mapNotNull { pair ->
                    val eqIdx = pair.indexOf('=')
                    if (eqIdx <= 0) null
                    else {
                        val key = runCatching {
                            URLDecoder.decode(pair.substring(0, eqIdx), "UTF-8")
                        }.getOrNull()
                        val value = runCatching {
                            URLDecoder.decode(pair.substring(eqIdx + 1), "UTF-8")
                        }.getOrNull()
                        if (key == "pin") value?.trim() else null
                    }
                }
                .firstOrNull()

            val endpoint = when (path) {
                "/download" -> Endpoint.DOWNLOAD
                "/bundle.zip" -> Endpoint.BUNDLE_ZIP
                else -> Endpoint.LANDING
            }
            return ParsedRequest(endpoint = endpoint, pin = pin)
        }

        internal fun isPinAuthorized(providedPin: String?, expectedPin: String): Boolean {
            if (expectedPin.isBlank() || providedPin.isNullOrBlank()) return false
            if (providedPin.length != expectedPin.length) return false
            var diff = 0
            for (i in expectedPin.indices) {
                diff = diff or (expectedPin[i].code xor providedPin[i].code)
            }
            return diff == 0
        }

        internal fun handleHttpRequest(
            requestLine: String,
            record: AudioEntity,
            sessionPin: String,
            output: OutputStream,
            onAuthorizedActivity: () -> Unit = {}
        ): Int {
            val parsed = parseRequestLine(requestLine)
            val authorized = isPinAuthorized(parsed.pin, sessionPin)
            return when (parsed.endpoint) {
                Endpoint.BUNDLE_ZIP -> {
                    if (!authorized) {
                        writeUnauthorized(output)
                        401
                    } else {
                        onAuthorizedActivity()
                        val safeBundleName = record.title
                            .replace(Regex("""[^\w.-]"""), "_")
                            .ifBlank { "audio_bundle" } + "_bundle.zip"
                        val header = "HTTP/1.1 200 OK\r\n" +
                            "Content-Type: application/zip\r\n" +
                            "Content-Disposition: attachment; filename=\"$safeBundleName\"\r\n" +
                            "Cache-Control: no-store\r\n" +
                            "Connection: close\r\n\r\n"
                        output.write(header.toByteArray(Charsets.US_ASCII))
                        ZipPackager.writeBundleToStream(record, output)
                        output.flush()
                        200
                    }
                }

                Endpoint.DOWNLOAD -> {
                    if (!authorized) {
                        writeUnauthorized(output)
                        401
                    } else {
                        onAuthorizedActivity()
                        val file = File(record.filePath)
                        serveFileDownload(
                            output = output,
                            file = file,
                            fileName = record.outputFileName,
                            mimeType = com.example.engine.EngineRouter.mimeForExtension(record.format)
                        )
                    }
                }

                Endpoint.LANDING -> {
                    if (authorized) {
                        onAuthorizedActivity()
                        serveAuthenticatedLandingPage(output, record, sessionPin)
                    } else {
                        servePinEntryPage(output, record, badPinAttempt = !parsed.pin.isNullOrBlank())
                    }
                    200
                }
            }
        }

        private fun writeUnauthorized(output: OutputStream) {
            val body = "401 Unauthorized: Valid 4-digit ?pin= parameter required.\n".toByteArray(Charsets.UTF_8)
            val header = "HTTP/1.1 401 Unauthorized\r\n" +
                "Content-Type: text/plain; charset=UTF-8\r\n" +
                "Content-Length: ${body.size}\r\n" +
                "Cache-Control: no-store\r\n" +
                "Connection: close\r\n\r\n"
            output.write(header.toByteArray(Charsets.US_ASCII))
            output.write(body)
            output.flush()
        }

        private fun escapeHtml(text: String): String = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

        private fun servePinEntryPage(
            output: OutputStream,
            record: AudioEntity,
            badPinAttempt: Boolean
        ) {
            val safeTitle = escapeHtml(record.title)
            val errorNote = if (badPinAttempt) {
                "<p class=\"err\">Incorrect PIN. Check the 4-digit code shown on your phone.</p>"
            } else {
                ""
            }
            val html = """
                <!DOCTYPE html>
                <html>
                <head>
                    <meta name="viewport" content="width=device-width, initial-scale=1">
                    <title>$safeTitle - Enter PIN</title>
                    <style>
                        body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; background: #000; color: #fff; text-align: center; padding: 40px 20px; }
                        .card { background: #111114; border: 1px solid #2c2c35; border-radius: 24px; padding: 32px 24px; max-width: 420px; margin: 0 auto; }
                        h2 { margin: 8px 0; font-size: 20px; }
                        p { color: #b8b8c2; font-size: 14px; }
                        .err { color: #ff453a; font-weight: 600; }
                        input { width: 140px; font-size: 24px; letter-spacing: 6px; text-align: center; padding: 10px 14px; border-radius: 14px; border: 1px solid #2c2c35; background: #1c1c24; color: #fff; margin: 12px 0 18px; }
                        button { display: block; width: 100%; background: #0a84ff; color: #fff; border: 0; padding: 14px 20px; border-radius: 30px; font-weight: bold; font-size: 16px; cursor: pointer; }
                        @media (prefers-color-scheme: light) {
                            body { background: #fff; color: #0b0b0f; }
                            .card { background: #f5f5f7; border-color: #e2e2e8; }
                            input { background: #fff; color: #0b0b0f; border-color: #d1d1d6; }
                            button { background: #007aff; }
                            p { color: #52525b; }
                        }
                    </style>
                </head>
                <body>
                    <div class="card">
                        <h2>Unlock Local Transfer</h2>
                        <p>Enter the 4-digit PIN displayed in Video to Audio Tool for <strong>$safeTitle</strong>.</p>
                        $errorNote
                        <form method="GET" action="/">
                            <input type="text" name="pin" inputmode="numeric" pattern="[0-9]{4}" maxlength="4" placeholder="••••" required autofocus />
                            <button type="submit">Unlock Downloads</button>
                        </form>
                    </div>
                </body>
                </html>
            """.trimIndent()
            writeHtml(output, html)
        }

        private fun serveAuthenticatedLandingPage(
            output: OutputStream,
            record: AudioEntity,
            sessionPin: String
        ) {
            val sizeFormatted = String.format(Locale.US, "%.1f MB", record.fileSizeBytes / (1024.0 * 1024.0))
            val safeTitle = escapeHtml(record.title)
            val safeArtist = escapeHtml(record.artist)
            val safePin = escapeHtml(sessionPin)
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
                        <a class="btn" href="/download?pin=$safePin">Download Audio File</a>
                        <a class="btn-sec" href="/bundle.zip?pin=$safePin">Download Complete Bundle (.ZIP)</a>
                        <div class="footer">Transferred directly from Video to Audio Tool on Local Wi-Fi</div>
                    </div>
                </body>
                </html>
            """.trimIndent()
            writeHtml(output, html)
        }

        private fun writeHtml(output: OutputStream, html: String) {
            val bytes = html.toByteArray(Charsets.UTF_8)
            val response = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: text/html; charset=UTF-8\r\n" +
                "Content-Length: ${bytes.size}\r\n" +
                "Cache-Control: no-store\r\n" +
                "Connection: close\r\n\r\n"

            output.write(response.toByteArray(Charsets.US_ASCII))
            output.write(bytes)
            output.flush()
        }

        private fun serveFileDownload(
            output: OutputStream,
            file: File,
            fileName: String,
            mimeType: String = "application/octet-stream"
        ): Int {
            if (!file.exists()) {
                val notFound = "HTTP/1.1 404 Not Found\r\nConnection: close\r\n\r\n"
                output.write(notFound.toByteArray(Charsets.US_ASCII))
                output.flush()
                return 404
            }

            val safeName = fileName.replace(Regex("""[^\w.-]"""), "_").ifBlank { "audio_track" }
            val header = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: $mimeType\r\n" +
                "Content-Disposition: attachment; filename=\"$safeName\"\r\n" +
                "Content-Length: ${file.length()}\r\n" +
                "Cache-Control: no-store\r\n" +
                "Connection: close\r\n\r\n"

            output.write(header.toByteArray(Charsets.US_ASCII))
            FileInputStream(file).use { it.copyTo(output) }
            output.flush()
            return 200
        }
    }

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var idleWatchdogJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lastActivityMs = AtomicLong(0L)
    private val secureRandom = SecureRandom()

    var currentServingRecord: AudioEntity? = null
        private set

    var currentPin: String = ""
        private set

    val isRunning: Boolean
        get() = serverSocket?.isClosed == false

    internal fun resolveWifiIpv4Address(): InetAddress {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }

            val preferredWifi = interfaces.firstOrNull { iface ->
                val name = iface.name.lowercase(Locale.US)
                name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan")
            }
            val prioritized = if (preferredWifi != null) {
                listOf(preferredWifi) + interfaces.filter { it != preferredWifi }
            } else {
                interfaces
            }

            prioritized.asSequence()
                .flatMap { it.inetAddresses.toList().asSequence() }
                .firstOrNull { addr -> !addr.isLoopbackAddress && addr is Inet4Address }
                ?: InetAddress.getLoopbackAddress()
        }.getOrElse { InetAddress.getLoopbackAddress() }
    }

    private fun bindAvailableSocket(preferredPort: Int, bindAddr: InetAddress): ServerSocket {
        for (candidate in preferredPort..(preferredPort + 10)) {
            runCatching {
                return ServerSocket(candidate, 50, bindAddr)
            }
        }
        return ServerSocket(0, 50, bindAddr)
    }

    fun start(
        record: AudioEntity,
        port: Int = 8080,
        onStarted: (WifiShareSession) -> Unit,
        onIdleTimeout: () -> Unit = {},
        onError: (String) -> Unit
    ) {
        stop()
        currentServingRecord = record
        val pin = generatePin(secureRandom)
        currentPin = pin
        lastActivityMs.set(System.currentTimeMillis())

        serverJob = scope.launch {
            try {
                val bindAddr = bindAddressOverride ?: resolveWifiIpv4Address()
                val server = bindAvailableSocket(port, bindAddr)
                serverSocket = server
                val ip = bindAddr.hostAddress ?: "127.0.0.1"
                val baseUrl = "http://$ip:${server.localPort}"
                val session = WifiShareSession(
                    baseUrl = baseUrl,
                    qrUrl = "$baseUrl/?pin=$pin",
                    pin = pin
                )

                withContext(Dispatchers.Main) {
                    onStarted(session)
                }

                idleWatchdogJob = scope.launch {
                    while (isActive && !server.isClosed) {
                        delay(5_000L)
                        val idleMs = System.currentTimeMillis() - lastActivityMs.get()
                        if (idleMs >= IDLE_TIMEOUT_MS) {
                            stop()
                            withContext(Dispatchers.Main) {
                                onIdleTimeout()
                            }
                            break
                        }
                    }
                }

                while (isActive && !server.isClosed) {
                    val client = try {
                        server.accept()
                    } catch (_: Exception) {
                        break
                    }
                    scope.launch {
                        handleClient(client, record, pin)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onError("Could not start local Wi-Fi share: ${e.localizedMessage}")
                }
            }
        }
    }

    private fun handleClient(client: Socket, record: AudioEntity, sessionPin: String) {
        try {
            client.soTimeout = 15_000
            client.use { socket ->
                val reader = socket.getInputStream().bufferedReader()
                val requestLine = reader.readLine() ?: return
                val output = socket.getOutputStream()
                handleHttpRequest(
                    requestLine = requestLine,
                    record = record,
                    sessionPin = sessionPin,
                    output = output,
                    onAuthorizedActivity = { lastActivityMs.set(System.currentTimeMillis()) }
                )
            }
        } catch (_: Exception) {}
    }

    fun stop() {
        idleWatchdogJob?.cancel()
        idleWatchdogJob = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
        currentServingRecord = null
        currentPin = ""
    }
}
