package cz.embyplayer.emby

import cz.embyplayer.model.ServerSession
import kotlin.concurrent.Volatile

object RemoteAuthHeaderStore {
    const val DEFAULT_HEADER_NAME = "X-EmbyPlayer-Token"

    private data class Entry(
        val origins: Set<String>,
        val headers: Map<String, String>
    )

    @Volatile
    private var activeEntry: Entry? = null

    fun update(serverUrl: String, headerName: String, token: String) {
        val origin = extractOrigin(serverUrl)
        val cleanHeader = headerName.trim().ifBlank { DEFAULT_HEADER_NAME }
        val cleanToken = token.trim()
        activeEntry = if (origin != null && cleanToken.isNotEmpty()) {
            Entry(
                origins = setOf(origin),
                headers = mapOf(cleanHeader to cleanToken)
            )
        } else {
            null
        }
    }

    fun updateForSession(session: ServerSession) {
        if (!session.hasRemoteToken()) {
            activeEntry = null
            return
        }
        val origins = buildSet {
            if (session.remoteServerUrl.isNotBlank()) {
                extractOrigin(session.remoteServerUrl)?.let(this::add)
            }
            if (session.isUsingRemoteUrl || session.remoteServerUrl.isBlank()) {
                extractOrigin(session.serverUrl)?.let(this::add)
            }
        }
        activeEntry = if (origins.isNotEmpty()) {
            Entry(
                origins = origins,
                headers = session.remoteAuthHeaders()
            )
        } else {
            null
        }
    }

    fun clear() {
        activeEntry = null
    }

    fun headersForUrl(url: String): Map<String, String> {
        val entry = activeEntry ?: return emptyMap()
        val targetOrigin = extractOrigin(url) ?: return emptyMap()
        return if (targetOrigin in entry.origins) entry.headers else emptyMap()
    }

    fun extractOrigin(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val schemeIdx = trimmed.indexOf("://")
        if (schemeIdx <= 0) return null
        val scheme = trimmed.substring(0, schemeIdx).lowercase()
        val rest = trimmed.substring(schemeIdx + 3)
        val authorityEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
        val authority = (if (authorityEnd >= 0) rest.substring(0, authorityEnd) else rest).lowercase()
        if (authority.isEmpty()) return null
        return "$scheme://$authority"
    }
}

expect fun generateSecureRemoteToken(byteLength: Int = 24): String
