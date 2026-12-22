package cz.embyplayer.emby

import kotlin.concurrent.Volatile

object CloudflareAccessHeaderStore {
    const val HEADER_CLIENT_ID = "CF-Access-Client-Id"
    const val HEADER_CLIENT_SECRET = "CF-Access-Client-Secret"

    private data class Entry(
        val origin: String,
        val headers: Map<String, String>
    )

    @Volatile
    private var activeEntry: Entry? = null

    fun update(serverUrl: String, clientId: String, clientSecret: String) {
        val origin = extractOrigin(serverUrl)
        val id = clientId.trim()
        val secret = clientSecret.trim()
        activeEntry = if (origin != null && id.isNotEmpty() && secret.isNotEmpty()) {
            Entry(
                origin = origin,
                headers = mapOf(
                    HEADER_CLIENT_ID to id,
                    HEADER_CLIENT_SECRET to secret
                )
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
        return if (targetOrigin == entry.origin) entry.headers else emptyMap()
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
