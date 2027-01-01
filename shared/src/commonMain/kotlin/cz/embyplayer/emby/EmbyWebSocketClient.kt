package cz.embyplayer.emby

import cz.embyplayer.model.ServerSession
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.header
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.encodedPath
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

data class EmbyServerMessage(
    val header: String,
    val text: String,
    val timeoutMs: Long? = null
)

class EmbyWebSocketClient {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = HttpClient {
        install(WebSockets) {
            pingIntervalMillis = 25_000L
        }
    }

    suspend fun listen(
        session: ServerSession,
        onConnected: (suspend () -> Unit)? = null,
        onMessage: (EmbyServerMessage) -> Unit
    ) {
        if (session.serverUrl.isBlank() || session.accessToken.isBlank() || session.deviceId.isBlank()) return
        var backoffMs = 3_000L
        while (true) {
            var connectedSuccessfully = false
            try {
                val baseUrl = Url(session.serverUrl.trimEnd('/'))
                val wsProtocol = if (baseUrl.protocol == URLProtocol.HTTPS || baseUrl.protocol == URLProtocol.WSS) {
                    URLProtocol.WSS
                } else {
                    URLProtocol.WS
                }
                val basePath = baseUrl.encodedPath.trimEnd('/')
                val wsPath = if (session.isJellyfin) "$basePath/socket" else "$basePath/embywebsocket"
                client.webSocket(
                    request = {
                        url {
                            protocol = wsProtocol
                            host = baseUrl.host
                            port = baseUrl.port
                            encodedPath = wsPath
                            parameters.append("api_key", session.accessToken)
                            parameters.append("deviceId", session.deviceId)
                        }
                        if (session.isJellyfin) {
                            header(
                                "Authorization",
                                "MediaBrowser Client=\"SferaPlay\", Device=\"Multiplatform\", DeviceId=\"${session.deviceId}\", Version=\"${cz.embyplayer.system.AppUpdateChecker.CURRENT_APP_VERSION}\", Token=\"${session.accessToken}\""
                            )
                        }
                        if (session.shouldAttachRemoteToken()) {
                            val name = session.remoteAuthHeaderName.trim()
                                .ifBlank { RemoteAuthHeaderStore.DEFAULT_HEADER_NAME }
                            val value = session.remoteAuthToken.trim()
                            if (name.isNotEmpty() && value.isNotEmpty()) {
                                header(name, value)
                            }
                        }
                    }
                ) {
                    connectedSuccessfully = true
                    backoffMs = 3_000L
                    println("[${session.serverKind.displayName}WS] connected to ${baseUrl.host}")
                    coroutineScope {
                        launch {
                            runCatching { onConnected?.invoke() }
                                .onFailure { println("[EmbyWS] capabilities report failed: ${it.message}") }
                        }
                        var keepAliveIntervalMs = 30_000L
                        val keepAliveJob = launch {
                            while (isActive) {
                                delay(keepAliveIntervalMs)
                                runCatching { send(Frame.Text("""{"MessageType":"KeepAlive"}""")) }
                            }
                        }
                        try {
                            for (frame in incoming) {
                                if (frame !is Frame.Text) continue
                                val raw = frame.readText()
                                val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
                                    ?: continue
                                val messageType = root.stringIgnoreCase("MessageType") ?: continue
                                when {
                                    messageType.equals("ForceKeepAlive", ignoreCase = true) -> {
                                        val sec = (root.valueIgnoreCase("Data") as? JsonPrimitive)
                                            ?.doubleOrNull
                                        if (sec != null && sec > 0) {
                                            keepAliveIntervalMs = ((sec / 2.0) * 1000.0)
                                                .toLong()
                                                .coerceIn(10_000L, 60_000L)
                                        }
                                    }
                                    messageType.equals("GeneralCommand", ignoreCase = true) -> {
                                        val data = root.valueIgnoreCase("Data") as? JsonObject ?: continue
                                        val cmdName = data.stringIgnoreCase("Name") ?: continue
                                        if (cmdName.equals("DisplayMessage", ignoreCase = true)) {
                                            val args = data.valueIgnoreCase("Arguments") as? JsonObject ?: data
                                            parseDisplayMessage(args)?.let(onMessage)
                                        }
                                    }
                                    messageType.equals("DisplayMessage", ignoreCase = true) -> {
                                        val data = (root.valueIgnoreCase("Data") as? JsonObject) ?: root
                                        parseDisplayMessage(data)?.let(onMessage)
                                    }
                                }
                            }
                        } finally {
                            keepAliveJob.cancel()
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Reconnect silently with backoff
            }
            if (!connectedSuccessfully) {
                backoffMs = (backoffMs * 2).coerceAtMost(30_000L)
            }
            delay(backoffMs)
        }
    }

    private fun parseDisplayMessage(obj: JsonObject): EmbyServerMessage? {
        val header = obj.stringIgnoreCase("Header")?.trim().orEmpty()
        val text = obj.stringIgnoreCase("Text")?.trim().orEmpty()
        if (header.isEmpty() && text.isEmpty()) return null
        val timeoutMs = (obj.valueIgnoreCase("TimeoutMs") as? JsonPrimitive)?.let { prim ->
            prim.longOrNull ?: prim.contentOrNull?.trim()?.toLongOrNull()
        }?.takeIf { it > 0L }
        return EmbyServerMessage(
            header = header,
            text = text,
            timeoutMs = timeoutMs
        )
    }

    private fun JsonObject.valueIgnoreCase(key: String) =
        entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value

    private fun JsonObject.stringIgnoreCase(key: String): String? =
        (valueIgnoreCase(key) as? JsonPrimitive)?.contentOrNull
}
