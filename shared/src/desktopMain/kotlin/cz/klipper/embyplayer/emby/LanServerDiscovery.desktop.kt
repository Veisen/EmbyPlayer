package cz.klipper.embyplayer.emby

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
        runCatching {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = timeoutMs.toInt().coerceIn(500, 5000)

                val message = "who is EmbyServer?".toByteArray(Charsets.UTF_8)
                val packet = DatagramPacket(
                    message,
                    message.size,
                    InetAddress.getByName("255.255.255.255"),
                    7359
                )
                socket.send(packet)

                val deadline = System.currentTimeMillis() + timeoutMs
                val buf = ByteArray(2048)
                while (System.currentTimeMillis() < deadline) {
                    val receivePacket = DatagramPacket(buf, buf.size)
                    runCatching {
                        socket.receive(receivePacket)
                        val raw = String(receivePacket.data, 0, receivePacket.length, Charsets.UTF_8).trim()
                        val server = discoveryJson.decodeFromString<DiscoveredEmbyServer>(raw)
                        val normalizedAddr = server.address.ifBlank {
                            "http://${receivePacket.address.hostAddress}:8096"
                        }
                        found[normalizedAddr] = server.copy(address = normalizedAddr)
                    }.onFailure {
                        break
                    }
                }
            }
        }
        found.values.toList()
    }
