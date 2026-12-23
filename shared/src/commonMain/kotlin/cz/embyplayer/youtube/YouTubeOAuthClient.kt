package cz.embyplayer.youtube

import io.ktor.client.HttpClient
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.parameters
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

sealed interface YouTubeTokenPollResult {
    data object Pending : YouTubeTokenPollResult
    data object SlowDown : YouTubeTokenPollResult
    data class Authorized(
        val accessToken: String,
        val refreshToken: String,
        val expiresAtMs: Long
    ) : YouTubeTokenPollResult
    data class Error(val message: String) : YouTubeTokenPollResult
}

/**
 * Klient pro Google OAuth 2.0 Device Flow (TVs and Limited Input devices)
 * a YouTube Data API v3 (pouze čtení: profil, odběry, playlisty, oblíbená videa).
 *
 * Aplikace nikdy neobsahuje hardcoded Client ID/Secret — uživatel si zadává vlastní
 * z Google Cloud Console a hodnoty se ukládají pouze lokálně v zařízení.
 */
class YouTubeOAuthClient {
    private val httpClient = HttpClient()
    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        private const val DEVICE_CODE_URL = "https://oauth2.googleapis.com/device/code"
        private const val TOKEN_URL = "https://oauth2.googleapis.com/token"
        private const val YOUTUBE_API_BASE = "https://www.googleapis.com/youtube/v3"
        private const val SCOPE = "https://www.googleapis.com/auth/youtube.readonly"
        private const val DEVICE_GRANT_TYPE = "urn:ietf:params:oauth:grant-type:device_code"
    }

    suspend fun requestDeviceCode(clientId: String): Result<YouTubeDeviceCodeInfo> = runCatching {
        val cleanId = clientId.trim()
        require(cleanId.isNotBlank()) { "Zadejte Google OAuth Client ID." }
        val resp = withTimeoutOrNull(12.seconds) {
            httpClient.submitForm(
                url = DEVICE_CODE_URL,
                formParameters = parameters {
                    append("client_id", cleanId)
                    append("scope", SCOPE)
                }
            )
        } ?: error("Vypršel časový limit při žádosti o Google kód.")

        val body = resp.bodyAsText()
        val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
        if (resp.status != HttpStatusCode.OK || obj == null) {
            val desc = obj?.get("error_description")?.jsonPrimitive?.content
                ?: obj?.get("error")?.jsonPrimitive?.content
                ?: "HTTP ${resp.status.value}"
            error("Google OAuth chyba: $desc")
        }

        val deviceCode = obj["device_code"]?.jsonPrimitive?.content.orEmpty()
        val userCode = obj["user_code"]?.jsonPrimitive?.content.orEmpty()
        val verificationUrl = obj["verification_url"]?.jsonPrimitive?.content.orEmpty()
            .ifBlank { "https://www.google.com/device" }
        val expiresIn = obj["expires_in"]?.jsonPrimitive?.intOrNull ?: 1800
        val interval = obj["interval"]?.jsonPrimitive?.intOrNull ?: 5
        if (deviceCode.isBlank() || userCode.isBlank()) {
            error("Neúplná odpověď od Google OAuth serveru.")
        }
        YouTubeDeviceCodeInfo(
            deviceCode = deviceCode,
            userCode = userCode,
            verificationUrl = verificationUrl,
            expiresInSeconds = expiresIn,
            intervalSeconds = interval.coerceAtLeast(3)
        )
    }

    suspend fun pollForToken(
        clientId: String,
        clientSecret: String,
        deviceCode: String
    ): YouTubeTokenPollResult {
        val resp = withTimeoutOrNull(12.seconds) {
            runCatching {
                httpClient.submitForm(
                    url = TOKEN_URL,
                    formParameters = parameters {
                        append("client_id", clientId.trim())
                        if (clientSecret.isNotBlank()) {
                            append("client_secret", clientSecret.trim())
                        }
                        append("device_code", deviceCode)
                        append("grant_type", DEVICE_GRANT_TYPE)
                    }
                )
            }.getOrNull()
        } ?: return YouTubeTokenPollResult.Pending

        val obj = runCatching { json.parseToJsonElement(resp.bodyAsText()).jsonObject }.getOrNull()
            ?: return YouTubeTokenPollResult.Error("Nečitelná odpověď od Google OAuth serveru.")

        if (resp.status == HttpStatusCode.OK) {
            val accessToken = obj["access_token"]?.jsonPrimitive?.content.orEmpty()
            val refreshToken = obj["refresh_token"]?.jsonPrimitive?.content.orEmpty()
            val expiresInSec = obj["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600L
            if (accessToken.isBlank()) {
                return YouTubeTokenPollResult.Error("Chybí access_token v odpovědi.")
            }
            val expiresAt = Clock.System.now().toEpochMilliseconds() + (expiresInSec * 1000L)
            return YouTubeTokenPollResult.Authorized(accessToken, refreshToken, expiresAt)
        }

        return when (val errCode = obj["error"]?.jsonPrimitive?.content.orEmpty()) {
            "authorization_pending" -> YouTubeTokenPollResult.Pending
            "slow_down" -> YouTubeTokenPollResult.SlowDown
            "access_denied" -> YouTubeTokenPollResult.Error("Přihlášení bylo zamítnuto.")
            "expired_token" -> YouTubeTokenPollResult.Error("Platnost kódu vypršela. Vygenerujte nový.")
            else -> {
                val desc = obj["error_description"]?.jsonPrimitive?.content.orEmpty().ifBlank { errCode }
                YouTubeTokenPollResult.Error("OAuth chyba: $desc")
            }
        }
    }

    suspend fun refreshAccessToken(auth: YouTubeAuthState): Result<YouTubeAuthState> = runCatching {
        require(auth.refreshToken.isNotBlank()) { "Chybí refresh token." }
        require(auth.clientId.isNotBlank()) { "Chybí Client ID." }
        val resp = withTimeoutOrNull(12.seconds) {
            httpClient.submitForm(
                url = TOKEN_URL,
                formParameters = parameters {
                    append("client_id", auth.clientId.trim())
                    if (auth.clientSecret.isNotBlank()) {
                        append("client_secret", auth.clientSecret.trim())
                    }
                    append("refresh_token", auth.refreshToken)
                    append("grant_type", "refresh_token")
                }
            )
        } ?: error("Timeout při obnovení Google tokenu.")

        val obj = json.parseToJsonElement(resp.bodyAsText()).jsonObject
        if (resp.status != HttpStatusCode.OK) {
            val desc = obj["error_description"]?.jsonPrimitive?.content
                ?: obj["error"]?.jsonPrimitive?.content
                ?: "HTTP ${resp.status.value}"
            error("Obnovení tokenu selhalo: $desc")
        }
        val newAccess = obj["access_token"]?.jsonPrimitive?.content.orEmpty()
        val expiresIn = obj["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600L
        auth.copy(
            accessToken = newAccess,
            expiresAtMs = Clock.System.now().toEpochMilliseconds() + (expiresIn * 1000L)
        )
    }

    suspend fun fetchMyProfile(accessToken: String): Result<Pair<String, String>> = runCatching {
        val resp = apiGet("$YOUTUBE_API_BASE/channels", accessToken) {
            parameter("part", "snippet")
            parameter("mine", "true")
        }
        val items = resp["items"]?.jsonArray.orEmpty()
        val snippet = items.firstOrNull()?.jsonObject?.get("snippet")?.jsonObject
        val name = snippet?.get("title")?.jsonPrimitive?.content.orEmpty().ifBlank { "Google účet" }
        val avatar = extractThumbnail(snippet?.get("thumbnails")?.jsonObject)
        name to avatar
    }

    suspend fun fetchMySubscriptions(accessToken: String): Result<List<YouTubeChannelItem>> = runCatching {
        val out = mutableListOf<YouTubeChannelItem>()
        var pageToken: String? = null
        repeat(3) {
            val resp = apiGet("$YOUTUBE_API_BASE/subscriptions", accessToken) {
                parameter("part", "snippet")
                parameter("mine", "true")
                parameter("maxResults", "50")
                parameter("order", "alphabetical")
                if (!pageToken.isNullOrBlank()) parameter("pageToken", pageToken)
            }
            val items = resp["items"]?.jsonArray.orEmpty()
            for (el in items) {
                val snippet = el.jsonObject["snippet"]?.jsonObject ?: continue
                val channelId = snippet["resourceId"]?.jsonObject?.get("channelId")?.jsonPrimitive?.content.orEmpty()
                if (channelId.isBlank()) continue
                out += YouTubeChannelItem(
                    url = "https://www.youtube.com/channel/$channelId",
                    name = snippet["title"]?.jsonPrimitive?.content.orEmpty(),
                    avatarUrl = extractThumbnail(snippet["thumbnails"]?.jsonObject),
                    description = snippet["description"]?.jsonPrimitive?.content.orEmpty()
                )
            }
            pageToken = resp["nextPageToken"]?.jsonPrimitive?.content
            if (pageToken.isNullOrBlank()) return@runCatching out
        }
        out
    }

    suspend fun fetchMyPlaylists(accessToken: String): Result<List<YouTubePlaylistItem>> = runCatching {
        val resp = apiGet("$YOUTUBE_API_BASE/playlists", accessToken) {
            parameter("part", "snippet,contentDetails")
            parameter("mine", "true")
            parameter("maxResults", "30")
        }
        resp["items"]?.jsonArray.orEmpty().mapNotNull { el ->
            val obj = el.jsonObject
            val id = obj["id"]?.jsonPrimitive?.content.orEmpty()
            if (id.isBlank()) return@mapNotNull null
            val snippet = obj["snippet"]?.jsonObject
            val count = obj["contentDetails"]?.jsonObject?.get("itemCount")?.jsonPrimitive?.intOrNull ?: 0
            YouTubePlaylistItem(
                id = id,
                title = snippet?.get("title")?.jsonPrimitive?.content.orEmpty().ifBlank { "Playlist" },
                thumbnailUrl = extractThumbnail(snippet?.get("thumbnails")?.jsonObject),
                itemCount = count
            )
        }
    }

    suspend fun fetchPlaylistVideos(accessToken: String, playlistId: String): Result<List<YouTubeVideoItem>> = runCatching {
        val resp = apiGet("$YOUTUBE_API_BASE/playlistItems", accessToken) {
            parameter("part", "snippet,contentDetails")
            parameter("playlistId", playlistId)
            parameter("maxResults", "50")
        }
        resp["items"]?.jsonArray.orEmpty().mapNotNull { el ->
            val obj = el.jsonObject
            val snippet = obj["snippet"]?.jsonObject ?: return@mapNotNull null
            val videoId = obj["contentDetails"]?.jsonObject?.get("videoId")?.jsonPrimitive?.content
                ?: snippet["resourceId"]?.jsonObject?.get("videoId")?.jsonPrimitive?.content
                ?: return@mapNotNull null
            if (videoId.isBlank()) return@mapNotNull null
            val title = snippet["title"]?.jsonPrimitive?.content.orEmpty()
            if (title == "Deleted video" || title == "Private video") return@mapNotNull null
            val channelId = snippet["videoOwnerChannelId"]?.jsonPrimitive?.content.orEmpty()
            YouTubeVideoItem(
                id = videoId,
                url = "https://www.youtube.com/watch?v=$videoId",
                title = title,
                uploaderName = snippet["videoOwnerChannelTitle"]?.jsonPrimitive?.content.orEmpty(),
                uploaderUrl = if (channelId.isNotBlank()) "https://www.youtube.com/channel/$channelId" else "",
                thumbnailUrl = extractThumbnail(snippet["thumbnails"]?.jsonObject),
                uploadDateText = snippet["publishedAt"]?.jsonPrimitive?.content.orEmpty().take(10)
            )
        }
    }

    suspend fun fetchLikedVideos(accessToken: String): Result<List<YouTubeVideoItem>> = runCatching {
        val resp = apiGet("$YOUTUBE_API_BASE/videos", accessToken) {
            parameter("part", "snippet,contentDetails,statistics")
            parameter("myRating", "like")
            parameter("maxResults", "40")
        }
        resp["items"]?.jsonArray.orEmpty().mapNotNull { el ->
            val obj = el.jsonObject
            val videoId = obj["id"]?.jsonPrimitive?.content.orEmpty()
            if (videoId.isBlank()) return@mapNotNull null
            val snippet = obj["snippet"]?.jsonObject ?: return@mapNotNull null
            val channelId = snippet["channelId"]?.jsonPrimitive?.content.orEmpty()
            val isoDuration = obj["contentDetails"]?.jsonObject?.get("duration")?.jsonPrimitive?.content.orEmpty()
            val views = obj["statistics"]?.jsonObject?.get("viewCount")?.jsonPrimitive?.longOrNull ?: -1L
            YouTubeVideoItem(
                id = videoId,
                url = "https://www.youtube.com/watch?v=$videoId",
                title = snippet["title"]?.jsonPrimitive?.content.orEmpty(),
                uploaderName = snippet["channelTitle"]?.jsonPrimitive?.content.orEmpty(),
                uploaderUrl = if (channelId.isNotBlank()) "https://www.youtube.com/channel/$channelId" else "",
                thumbnailUrl = extractThumbnail(snippet["thumbnails"]?.jsonObject),
                durationSeconds = parseIso8601DurationSeconds(isoDuration),
                viewCount = views,
                uploadDateText = snippet["publishedAt"]?.jsonPrimitive?.content.orEmpty().take(10)
            )
        }
    }

    private suspend fun apiGet(
        url: String,
        accessToken: String,
        block: io.ktor.client.request.HttpRequestBuilder.() -> Unit
    ): JsonObject {
        val resp = withTimeoutOrNull(12.seconds) {
            httpClient.get(url) {
                header(HttpHeaders.Authorization, "Bearer $accessToken")
                block()
            }
        } ?: error("Vypršel časový limit při komunikaci s YouTube API.")
        val body = resp.bodyAsText()
        val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
        if (resp.status != HttpStatusCode.OK || obj == null) {
            val apiMsg = obj?.get("error")?.jsonObject?.get("message")?.jsonPrimitive?.content
                ?: "HTTP ${resp.status.value}"
            error("YouTube API chyba: $apiMsg")
        }
        return obj
    }

    private fun extractThumbnail(thumbnails: JsonObject?): String {
        if (thumbnails == null) return ""
        return listOf("maxres", "standard", "high", "medium", "default")
            .firstNotNullOfOrNull { key -> thumbnails[key]?.jsonObject?.get("url")?.jsonPrimitive?.content }
            .orEmpty()
    }

    private fun parseIso8601DurationSeconds(iso: String): Long {
        if (iso.isBlank()) return 0L
        val m = Regex("""^P(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$""").matchEntire(iso) ?: return 0L
        val days = m.groupValues[1].toLongOrNull() ?: 0L
        val hours = m.groupValues[2].toLongOrNull() ?: 0L
        val minutes = m.groupValues[3].toLongOrNull() ?: 0L
        val seconds = m.groupValues[4].toLongOrNull() ?: 0L
        return days * 86_400L + hours * 3_600L + minutes * 60L + seconds
    }
}
