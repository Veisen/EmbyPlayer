package cz.embyplayer.emby

import cz.embyplayer.model.ServerKind
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class DiscoveredEmbyServer(
    @SerialName("Address") val address: String,
    @SerialName("Id") val id: String = "",
    @SerialName("Name") val name: String = "Emby Server",
    @SerialName("ServerKind") val serverKind: ServerKind = ServerKind.EMBY
)

expect suspend fun discoverLocalEmbyServers(timeoutMs: Long = 1800L): List<DiscoveredEmbyServer>
