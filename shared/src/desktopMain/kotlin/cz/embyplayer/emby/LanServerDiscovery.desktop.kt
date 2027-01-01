package cz.embyplayer.emby

import cz.embyplayer.model.ServerKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

private val discoveryJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

actual suspend fun discoverLocalEmbyServers(timeoutMs: Long): List<DiscoveredEmbyServer> =
    withContext(Dispatchers.IO) {
        val found = LinkedHashMap<String, DiscoveredEmbyServer>()
        val probes = listOf(
            "who is EmbyServer?" to ServerKind.EMBY,
            "who is JellyfinServer?" to ServerKind.JELLYFIN
        )
        val perProbeTimeoutMs = (timeoutMs / probes.size).coerceIn(500L, 2500L)
        for ((query, kind) in probes) {
            runCatching {
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    socket.soTimeout = perProbeTimeoutMs.toInt()

                    val message = query.toByteArray(Charsets.UTF_8)
                    val packet = DatagramPacket(
                        message,
                        message.size,
                        InetAddress.getByName("255.255.255.255"),
                        7359
                    )
                    socket.send(packet)

                    val deadline = System.currentTimeMillis() + perProbeTimeoutMs
                    val buf = ByteArray(2048)
                    while (System.currentTimeMillis() < deadline) {
                        val receivePacket = DatagramPacket(buf, buf.size)
                        runCatching {
                            socket.receive(receivePacket)
                            val raw = String(receivePacket.data, 0, receivePacket.length, Charsets.UTF_8).trim()
                            val server = discoveryJson.decodeFromString<DiscoveredEmbyServer>(raw)
                            val normalizedAddr = server.address.trimEnd('/').ifBlank {
                                "http://${receivePacket.address.hostAddress}:8096"
                            }
                            val resolvedKind = if (kind == ServerKind.JELLYFIN ||
                                server.name.contains("jellyfin", ignoreCase = true)
                            ) {
                                ServerKind.JELLYFIN
                            } else {
                                ServerKind.EMBY
                            }
                            val key = normalizedAddr.lowercase()
                            if (!found.containsKey(key) || resolvedKind == ServerKind.JELLYFIN) {
                                found[key] = server.copy(
                                    address = normalizedAddr,
                                    serverKind = resolvedKind
                                )
                            }
                        }.onFailure {
                            break
                        }
                    }
                }
            }
        }
        found.values.toList()
    }
