package cz.embyplayer.youtube

import java.awt.FileDialog
import java.awt.Frame
import java.io.BufferedInputStream
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities
import kotlin.concurrent.thread

actual fun canPickOAuthJsonFile(): Boolean = true

actual fun pickOAuthJsonFile(
    onResult: (clientId: String, clientSecret: String) -> Unit,
    onError: (String) -> Unit
) {
    thread(name = "yt-oauth-file-picker", isDaemon = true) {
        try {
            var chosenFile: File? = null
            SwingUtilities.invokeAndWait {
                val dialog = FileDialog(null as Frame?, "Vyber Google OAuth JSON (client_secret.json)", FileDialog.LOAD)
                dialog.setFilenameFilter { _, name -> name.endsWith(".json", ignoreCase = true) }
                dialog.isVisible = true
                val dir = dialog.directory
                val file = dialog.file
                if (!dir.isNullOrBlank() && !file.isNullOrBlank()) {
                    chosenFile = File(dir, file)
                }
                dialog.dispose()
            }
            val file = chosenFile ?: return@thread
            val content = file.readText(Charsets.UTF_8)
            val creds = parseGoogleOAuthClientJson(content)
            SwingUtilities.invokeLater {
                if (creds != null) {
                    onResult(creds.first, creds.second)
                } else {
                    onError("Vybraný soubor neobsahuje platný Google OAuth Client ID.")
                }
            }
        } catch (t: Throwable) {
            SwingUtilities.invokeLater {
                onError("Nepodařilo se načíst JSON soubor: ${t.message ?: t}")
            }
        }
    }
}

actual fun startYouTubeOAuthLanServer(
    onCredentialsReceived: (clientId: String, clientSecret: String) -> Unit
): YouTubeLanSetupHandle? {
    val lanIp = findLocalLanIpv4() ?: return null
    val serverSocket = runCatching { ServerSocket(0) }.getOrNull() ?: return null
    val token = randomSessionToken()
    val htmlBytes = buildYouTubeOAuthSetupHtml(token).toByteArray(Charsets.UTF_8)
    val running = AtomicBoolean(true)

    val handle = object : YouTubeLanSetupHandle {
        override val url: String = "http://$lanIp:${serverSocket.localPort}/$token"
        override fun stop() {
            running.set(false)
            runCatching { serverSocket.close() }
        }
    }

    thread(name = "yt-oauth-lan", isDaemon = true) {
        try {
            while (running.get() && !serverSocket.isClosed) {
                val client = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(name = "yt-oauth-lan-conn", isDaemon = true) {
                    client.use { sock ->
                        runCatching {
                            sock.soTimeout = 10_000
                            val input = BufferedInputStream(sock.getInputStream())
                            val output = sock.getOutputStream()
                            val headerText = readHttpHeaders(input) ?: return@use
                            val lines = headerText.split("\r\n")
                            val requestLine = lines.firstOrNull().orEmpty()
                            val parts = requestLine.split(" ")
                            val method = parts.getOrNull(0).orEmpty()
                            val path = parts.getOrNull(1).orEmpty().substringBefore('?')
                            val contentLength = lines.drop(1)
                                .firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
                                ?.substringAfter(':')
                                ?.trim()
                                ?.toIntOrNull()
                                ?.coerceIn(0, 65_536)
                                ?: 0

                            when {
                                method == "GET" && (path == "/$token" || path == "/$token/") -> {
                                    writeHttpResponse(output, 200, "OK", "text/html; charset=utf-8", htmlBytes)
                                }
                                method == "POST" && path == "/$token/submit" -> {
                                    val bodyBytes = ByteArray(contentLength)
                                    var offset = 0
                                    while (offset < contentLength) {
                                        val read = input.read(bodyBytes, offset, contentLength - offset)
                                        if (read <= 0) break
                                        offset += read
                                    }
                                    val body = String(bodyBytes, 0, offset, Charsets.UTF_8)
                                    val creds = parseGoogleOAuthClientJson(body) ?: parseFormCredentials(body)
                                    if (creds == null) {
                                        writeHttpResponse(
                                            output,
                                            400,
                                            "Bad Request",
                                            "text/plain; charset=utf-8",
                                            "Chybí platné client_id.".toByteArray(Charsets.UTF_8)
                                        )
                                    } else {
                                        writeHttpResponse(
                                            output,
                                            200,
                                            "OK",
                                            "text/plain; charset=utf-8",
                                            "OK".toByteArray(Charsets.UTF_8)
                                        )
                                        SwingUtilities.invokeLater {
                                            onCredentialsReceived(creds.first, creds.second)
                                        }
                                        handle.stop()
                                    }
                                }
                                else -> {
                                    writeHttpResponse(
                                        output,
                                        404,
                                        "Not Found",
                                        "text/plain; charset=utf-8",
                                        "Not found".toByteArray(Charsets.UTF_8)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } finally {
            runCatching { serverSocket.close() }
        }
    }

    return handle
}

private fun randomSessionToken(): String {
    val chars = "abcdefghijkmnpqrstuvwxyz23456789"
    val rng = SecureRandom()
    return buildString(12) { repeat(12) { append(chars[rng.nextInt(chars.length)]) } }
}

private fun findLocalLanIpv4(): String? {
    val fallback = mutableListOf<String>()
    val interfaces = runCatching { NetworkInterface.getNetworkInterfaces() }.getOrNull() ?: return null
    while (interfaces.hasMoreElements()) {
        val ni = interfaces.nextElement()
        val name = ni.name.lowercase()
        if (!ni.isUp || ni.isLoopback || ni.isVirtual) continue
        if (name.startsWith("tun") || name.startsWith("docker") || name.startsWith("veth") || name.startsWith("wsl")) continue
        val addrs = ni.inetAddresses
        while (addrs.hasMoreElements()) {
            val addr = addrs.nextElement()
            if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                val ip = addr.hostAddress.orEmpty()
                if (ip.startsWith("192.168.")) return ip
                fallback.add(ip)
            }
        }
    }
    return fallback.firstOrNull()
}

private fun readHttpHeaders(input: BufferedInputStream): String? {
    val buf = ArrayList<Byte>(512)
    var prev3 = 0
    var prev2 = 0
    var prev1 = 0
    while (buf.size < 16_384) {
        val b = input.read()
        if (b < 0) return if (buf.isEmpty()) null else String(buf.toByteArray(), Charsets.ISO_8859_1)
        buf.add(b.toByte())
        if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
            return String(buf.toByteArray(), Charsets.ISO_8859_1)
        }
        prev3 = prev2
        prev2 = prev1
        prev1 = b
    }
    return null
}

private fun writeHttpResponse(
    out: java.io.OutputStream,
    code: Int,
    reason: String,
    contentType: String,
    body: ByteArray
) {
    val header = "HTTP/1.1 $code $reason\r\nContent-Type: $contentType\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
    out.write(header.toByteArray(Charsets.ISO_8859_1))
    out.write(body)
    out.flush()
}

private fun parseFormCredentials(body: String): Pair<String, String>? {
    val params = body.split('&').mapNotNull { pair ->
        val idx = pair.indexOf('=')
        if (idx <= 0) return@mapNotNull null
        val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
        val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
        k to v
    }.toMap()
    val id = params["client_id"]?.trim().orEmpty()
    val secret = params["client_secret"]?.trim().orEmpty()
    return if (id.isNotBlank()) id to secret else null
}
