package cz.sferaplay.emby

import cz.sferaplay.model.AudioCodec
import cz.sferaplay.model.AudioPassthroughSettings
import cz.sferaplay.model.AuthenticateRequest
import cz.sferaplay.model.AuthenticationResult
import cz.sferaplay.model.DetectedAudioCapabilities
import cz.sferaplay.model.EmbyItem
import cz.sferaplay.model.EmbyItemsResponse
import cz.sferaplay.model.EmbyMediaSegment
import cz.sferaplay.model.EmbyMediaSegmentsResponse
import cz.sferaplay.model.EmbyMediaSource
import cz.sferaplay.model.EmbyMediaStream
import cz.sferaplay.model.EmbyUser
import cz.sferaplay.model.PlatformKind
import cz.sferaplay.model.PlaybackInfoRequest
import cz.sferaplay.model.PlaybackInfoResponse
import cz.sferaplay.model.PlaybackMethod
import cz.sferaplay.model.PlaybackProgressRequest
import cz.sferaplay.model.PlaybackSettings
import cz.sferaplay.model.PlaybackStartRequest
import cz.sferaplay.model.PlaybackStopRequest
import cz.sferaplay.model.PublicSystemInfo
import cz.sferaplay.model.ServerKind
import cz.sferaplay.model.ServerSession
import cz.sferaplay.system.AppUpdateChecker
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.random.Random

@Serializable
data class RemoteSubtitleInfo(
    @SerialName("Id") val id: String = "",
    @SerialName("Name") val name: String = "",
    @SerialName("ProviderName") val providerName: String? = null,
    @SerialName("Author") val author: String? = null,
    @SerialName("Format") val format: String? = null,
    @SerialName("CommunityRating") val communityRating: Float? = null,
    @SerialName("DownloadCount") val downloadCount: Int? = null,
    @SerialName("IsHashMatch") val isHashMatch: Boolean? = null,
    @SerialName("Language") val language: String? = null
)

data class ExternalSubtitle(
    val streamIndex: Int,
    val label: String,
    val language: String?,
    val codec: String?,
    val url: String,
    val isDefault: Boolean,
    val isForced: Boolean
)

@Serializable
private data class CreatePlaylistRequest(
    @SerialName("Name") val name: String,
    @SerialName("Ids") val ids: List<String>,
    @SerialName("UserId") val userId: String
)

data class ResolvedPlayback(
    val item: EmbyItem,
    val mediaSource: EmbyMediaSource,
    val streamUrl: String,
    val playbackMethod: PlaybackMethod,
    val playSessionId: String?,
    val selectedAudioStreamIndex: Int?,
    val selectedSubtitleStreamIndex: Int?,
    val isPassthroughEligible: Boolean,
    val audioCodec: String?,
    val videoCodec: String?,
    val externalSubtitles: List<ExternalSubtitle> = emptyList(),
    val startPositionMs: Long = 0L,
    val separateAudioUrl: String? = null,
    val extraHttpHeaders: Map<String, String> = emptyMap(),
    val mediaSegments: List<EmbyMediaSegment> = emptyList()
)

class EmbyApiClient {
    internal val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    internal val client = HttpClient {
        install(ContentNegotiation) {
            json(this@EmbyApiClient.json)
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 8_000L
            requestTimeoutMillis = 15_000L
            socketTimeoutMillis = 15_000L
        }
    }

    fun normalizeServerUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    private fun authHeader(deviceId: String, token: String? = null): String {
        val base = "MediaBrowser Client=\"SferaPlay\", Device=\"Multiplatform\", DeviceId=\"$deviceId\", Version=\"${AppUpdateChecker.CURRENT_APP_VERSION}\""
        return if (token.isNullOrBlank()) base else "$base, Token=\"$token\""
    }

    private fun HttpRequestBuilder.applyRemoteAuthHeaders(headerName: String, token: String) {
        val name = headerName.trim().ifBlank { RemoteAuthHeaderStore.DEFAULT_HEADER_NAME }
        val value = token.trim()
        if (name.isNotEmpty() && value.isNotEmpty()) {
            header(name, value)
        }
    }

    internal fun HttpRequestBuilder.applySessionHeaders(session: ServerSession) {
        val authHeaderName = if (session.isJellyfin) "Authorization" else "X-Emby-Authorization"
        header(authHeaderName, authHeader(session.deviceId, session.accessToken))
        if (session.shouldAttachRemoteToken()) {
            applyRemoteAuthHeaders(session.remoteAuthHeaderName, session.remoteAuthToken)
        }
    }

    suspend fun testServer(
        rawUrl: String,
        remoteAuthHeaderName: String = RemoteAuthHeaderStore.DEFAULT_HEADER_NAME,
        remoteAuthToken: String = "",
        timeoutMs: Long? = null
    ): PublicSystemInfo {
        val baseUrl = normalizeServerUrl(rawUrl)
        return client.get("$baseUrl/System/Info/Public") {
            applyRemoteAuthHeaders(remoteAuthHeaderName, remoteAuthToken)
            if (timeoutMs != null) {
                timeout {
                    connectTimeoutMillis = timeoutMs
                    requestTimeoutMillis = timeoutMs
                    socketTimeoutMillis = timeoutMs
                }
            }
        }.body()
    }

    suspend fun getPublicUsers(
        rawUrl: String,
        remoteAuthHeaderName: String = RemoteAuthHeaderStore.DEFAULT_HEADER_NAME,
        remoteAuthToken: String = "",
        timeoutMs: Long? = null
    ): List<EmbyUser> {
        val baseUrl = normalizeServerUrl(rawUrl)
        return client.get("$baseUrl/Users/Public") {
            applyRemoteAuthHeaders(remoteAuthHeaderName, remoteAuthToken)
            if (timeoutMs != null) {
                timeout {
                    connectTimeoutMillis = timeoutMs
                    requestTimeoutMillis = timeoutMs
                    socketTimeoutMillis = timeoutMs
                }
            }
        }.body()
    }

    fun userImageUrl(rawServerUrl: String, user: EmbyUser, maxWidth: Int = 200): String? {
        val tag = user.primaryImageTag ?: return null
        val baseUrl = normalizeServerUrl(rawServerUrl)
        return "$baseUrl/Users/${user.id}/Images/Primary?maxWidth=$maxWidth&tag=$tag&quality=90"
    }

    suspend fun authenticate(
        rawUrl: String,
        username: String,
        password: String,
        existingDeviceId: String? = null,
        localServerUrl: String = "",
        remoteServerUrl: String = "",
        remoteAuthHeaderName: String = RemoteAuthHeaderStore.DEFAULT_HEADER_NAME,
        remoteAuthToken: String = "",
        isUsingRemoteUrl: Boolean = false
    ): ServerSession {
        val baseUrl = normalizeServerUrl(rawUrl)
        val deviceId = existingDeviceId ?: "sferaplay-${Random.nextInt(100_000, 999_999)}"
        val sendToken = isUsingRemoteUrl || remoteServerUrl.isBlank()
        val systemInfo = runCatching {
            testServer(
                rawUrl = baseUrl,
                remoteAuthHeaderName = remoteAuthHeaderName,
                remoteAuthToken = if (sendToken) remoteAuthToken else ""
            )
        }.getOrNull()
        val serverKind = systemInfo?.detectedServerKind() ?: ServerKind.EMBY
        val authHeaderName = if (serverKind == ServerKind.JELLYFIN) "Authorization" else "X-Emby-Authorization"
        val defaultServerName = if (serverKind == ServerKind.JELLYFIN) "Jellyfin Server" else "Emby Server"
        val result: AuthenticationResult = client.post("$baseUrl/Users/AuthenticateByName") {
            header(authHeaderName, authHeader(deviceId))
            if (sendToken) {
                applyRemoteAuthHeaders(remoteAuthHeaderName, remoteAuthToken)
            }
            contentType(ContentType.Application.Json)
            setBody(AuthenticateRequest(username = username, pw = password))
        }.body()

        val normalizedLocal = localServerUrl.trim().takeIf { it.isNotBlank() }?.let(::normalizeServerUrl)
            ?: if (!isUsingRemoteUrl) baseUrl else ""
        val normalizedRemote = remoteServerUrl.trim().takeIf { it.isNotBlank() }?.let(::normalizeServerUrl)
            ?: if (isUsingRemoteUrl) baseUrl else ""

        return ServerSession(
            serverUrl = baseUrl,
            userId = result.user.id,
            username = result.user.name.ifBlank { username },
            accessToken = result.accessToken,
            serverName = systemInfo?.serverName?.ifBlank { defaultServerName } ?: defaultServerName,
            serverId = result.serverId.ifBlank { systemInfo?.id ?: "" },
            deviceId = deviceId,
            localServerUrl = normalizedLocal,
            remoteServerUrl = normalizedRemote,
            remoteAuthHeaderName = remoteAuthHeaderName.trim().ifBlank { RemoteAuthHeaderStore.DEFAULT_HEADER_NAME },
            remoteAuthToken = remoteAuthToken.trim(),
            isUsingRemoteUrl = isUsingRemoteUrl,
            serverKind = serverKind
        )
    }

    suspend fun searchRemoteSubtitles(
        session: ServerSession,
        itemId: String,
        language: String = "ces"
    ): List<RemoteSubtitleInfo> {
        return client.get("${session.serverUrl}/Items/$itemId/RemoteSearch/Subtitles/$language") {
            applySessionHeaders(session)
        }.body()
    }

    suspend fun downloadRemoteSubtitle(
        session: ServerSession,
        itemId: String,
        subtitleId: String
    ) {
        client.post("${session.serverUrl}/Items/$itemId/RemoteSearch/Subtitles/$subtitleId") {
            applySessionHeaders(session)
        }
    }

    suspend fun getLocalTrailers(session: ServerSession, itemId: String): List<EmbyItem> {
        return client.get("${session.serverUrl}/Users/${session.userId}/Items/$itemId/LocalTrailers") {
            applySessionHeaders(session)
            parameter("Fields", DEFAULT_ITEM_FIELDS)
        }.body()
    }

    suspend fun getPlaylists(session: ServerSession): List<EmbyItem> {
        val response: EmbyItemsResponse = client.get("${session.serverUrl}/Users/${session.userId}/Items") {
            applySessionHeaders(session)
            parameter("Recursive", true)
            parameter("IncludeItemTypes", "Playlist")
            parameter("SortBy", "SortName")
            parameter("SortOrder", "Ascending")
            parameter("Limit", 100)
        }.body()
        return response.items
    }

    suspend fun addItemToPlaylist(session: ServerSession, playlistId: String, itemId: String) {
        client.post("${session.serverUrl}/Playlists/$playlistId/Items") {
            applySessionHeaders(session)
            parameter("Ids", itemId)
            parameter("UserId", session.userId)
        }
    }

    suspend fun createPlaylist(session: ServerSession, name: String, itemId: String): String {
        val response: Map<String, kotlinx.serialization.json.JsonElement> =
            client.post("${session.serverUrl}/Playlists") {
                applySessionHeaders(session)
                if (session.isJellyfin) {
                    contentType(ContentType.Application.Json)
                    setBody(
                        CreatePlaylistRequest(
                            name = name.trim(),
                            ids = listOf(itemId),
                            userId = session.userId
                        )
                    )
                } else {
                    parameter("Name", name.trim())
                    parameter("Ids", itemId)
                    parameter("UserId", session.userId)
                }
            }.body()
        return response["Id"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }.orEmpty()
    }

    suspend fun getMediaSegments(session: ServerSession, itemId: String): List<EmbyMediaSegment> {
        if (!session.isJellyfin) return emptyList()
        return runCatching {
            val response: EmbyMediaSegmentsResponse = client.get("${session.serverUrl}/MediaSegments/$itemId") {
                applySessionHeaders(session)
            }.body()
            response.items
        }.getOrDefault(emptyList())
    }

    fun itemDownloadUrl(session: ServerSession, itemId: String): String =
        "${session.serverUrl}/Items/$itemId/Download?api_key=${session.accessToken}"

    suspend fun getLibraries(session: ServerSession): List<EmbyItem> {
        val response: EmbyItemsResponse = client.get("${session.serverUrl}/Users/${session.userId}/Views") {
            applySessionHeaders(session)
        }.body()
        return response.items
    }

    suspend fun getResumeItems(
        session: ServerSession,
        limit: Int = 16,
        parentId: String? = null
    ): List<EmbyItem> {
        val response: EmbyItemsResponse = client.get("${session.serverUrl}/Users/${session.userId}/Items/Resume") {
            applySessionHeaders(session)
            parameter("Recursive", true)
            if (!parentId.isNullOrBlank()) {
                parameter("ParentId", parentId)
            }
            parameter("Fields", LIST_ITEM_FIELDS)
            parameter("MediaTypes", "Video")
            parameter("Limit", limit)
        }.body()
        return response.items
    }

    suspend fun getNextUp(session: ServerSession, limit: Int = 16): List<EmbyItem> {
        val response: EmbyItemsResponse = client.get("${session.serverUrl}/Shows/NextUp") {
            applySessionHeaders(session)
            parameter("UserId", session.userId)
            parameter("Fields", LIST_ITEM_FIELDS)
            parameter("Limit", limit)
        }.body()
        return response.items
    }

    suspend fun getLatestItems(session: ServerSession, parentId: String, limit: Int = 16): List<EmbyItem> {
        return client.get("${session.serverUrl}/Users/${session.userId}/Items/Latest") {
            applySessionHeaders(session)
            parameter("ParentId", parentId)
            parameter("Fields", LIST_ITEM_FIELDS)
            parameter("Limit", limit)
        }.body()
    }

    suspend fun getItems(
        session: ServerSession,
        parentId: String? = null,
        includeItemTypes: String? = null,
        searchTerm: String? = null,
        personIds: String? = null,
        genres: String? = null,
        years: String? = null,
        studios: String? = null,
        filters: String? = null,
        minCommunityRating: Double? = null,
        sortBy: String = "SortName",
        sortOrder: String = "Ascending",
        isFavorite: Boolean? = null,
        isUnplayed: Boolean? = null,
        isPlayed: Boolean? = null,
        hasSubtitles: Boolean? = null,
        startIndex: Int = 0,
        limit: Int = 60,
        recursive: Boolean = true,
        fields: String = LIST_ITEM_FIELDS
    ): EmbyItemsResponse = withContext(Dispatchers.Default) {
        client.get("${session.serverUrl}/Users/${session.userId}/Items") {
            applySessionHeaders(session)
            parameter("Recursive", recursive)
            parameter("Fields", fields)
            if (!parentId.isNullOrBlank()) parameter("ParentId", parentId)
            if (!includeItemTypes.isNullOrBlank()) parameter("IncludeItemTypes", includeItemTypes)
            if (!searchTerm.isNullOrBlank()) parameter("SearchTerm", searchTerm)
            if (!personIds.isNullOrBlank()) parameter("PersonIds", personIds)
            if (!genres.isNullOrBlank()) parameter("Genres", genres)
            if (!years.isNullOrBlank()) parameter("Years", years)
            if (!studios.isNullOrBlank()) parameter("Studios", studios)
            if (!filters.isNullOrBlank()) parameter("Filters", filters)
            if (minCommunityRating != null) parameter("MinCommunityRating", minCommunityRating)
            if (isFavorite == true) parameter("IsFavorite", true)
            if (isPlayed == true) parameter("IsPlayed", true)
            else if (isUnplayed == true) parameter("IsPlayed", false)
            if (hasSubtitles != null) parameter("HasSubtitles", hasSubtitles)
            parameter("SortBy", sortBy)
            parameter("SortOrder", sortOrder)
            parameter("StartIndex", startIndex)
            parameter("Limit", limit)
        }.body()
    }

    suspend fun getPersons(
        session: ServerSession,
        searchTerm: String? = null,
        limit: Int = 500
    ): EmbyItemsResponse = withContext(Dispatchers.Default) {
        client.get("${session.serverUrl}/Persons") {
            applySessionHeaders(session)
            parameter("UserId", session.userId)
            if (!searchTerm.isNullOrBlank()) parameter("SearchTerm", searchTerm)
            parameter("Limit", limit)
        }.body()
    }

    suspend fun getGenres(
        session: ServerSession,
        includeItemTypes: String? = null
    ): EmbyItemsResponse = withContext(Dispatchers.Default) {
        client.get("${session.serverUrl}/Genres") {
            applySessionHeaders(session)
            parameter("UserId", session.userId)
            parameter("Recursive", true)
            if (!includeItemTypes.isNullOrBlank()) parameter("IncludeItemTypes", includeItemTypes)
        }.body()
    }

    suspend fun getStudios(
        session: ServerSession,
        includeItemTypes: String? = null,
        searchTerm: String? = null
    ): EmbyItemsResponse = withContext(Dispatchers.Default) {
        client.get("${session.serverUrl}/Studios") {
            applySessionHeaders(session)
            parameter("UserId", session.userId)
            parameter("Recursive", true)
            if (!includeItemTypes.isNullOrBlank()) parameter("IncludeItemTypes", includeItemTypes)
            if (!searchTerm.isNullOrBlank()) parameter("SearchTerm", searchTerm)
        }.body()
    }

    suspend fun getAllItems(
        session: ServerSession,
        parentId: String? = null,
        includeItemTypes: String? = null,
        sortBy: String = "SortName",
        sortOrder: String = "Ascending",
        pageSize: Int = 500,
        recursive: Boolean = true,
        fields: String = LIST_ITEM_FIELDS,
        onPageLoaded: (loaded: List<EmbyItem>, total: Int) -> Unit = { _, _ -> }
    ): List<EmbyItem> = withContext(Dispatchers.Default) {
        val all = ArrayList<EmbyItem>()
        val seenIds = HashSet<String>()
        var startIndex = 0
        var total = Int.MAX_VALUE
        var page = 0
        while (startIndex < total && page < 60) {
            page++
            val response = getItems(
                session = session,
                parentId = parentId,
                includeItemTypes = includeItemTypes,
                sortBy = sortBy,
                sortOrder = sortOrder,
                startIndex = startIndex,
                limit = pageSize,
                recursive = recursive,
                fields = fields
            )
            if (response.items.isEmpty()) break
            var addedThisPage = 0
            for (item in response.items) {
                if (seenIds.add(item.id)) {
                    all.add(item)
                    addedThisPage++
                }
            }
            // Guard against Emby virtual folders (e.g. BoxSets) that ignore StartIndex and repeat items
            if (addedThisPage == 0) break
            total = if (response.totalRecordCount > 0) response.totalRecordCount else all.size
            onPageLoaded(all.toList(), total.coerceAtLeast(all.size))
            startIndex += response.items.size
            if (response.items.size < pageSize) break
        }
        all
    }

    suspend fun getAlbumTracks(session: ServerSession, albumId: String): List<EmbyItem> {
        val response: EmbyItemsResponse = client.get("${session.serverUrl}/Users/${session.userId}/Items") {
            applySessionHeaders(session)
            parameter("ParentId", albumId)
            parameter("IncludeItemTypes", "Audio")
            parameter("SortBy", "ParentIndexNumber,IndexNumber,SortName")
            parameter("SortOrder", "Ascending")
            parameter("Fields", LIST_ITEM_FIELDS)
        }.body()
        return response.items
    }

    suspend fun getSeasons(session: ServerSession, seriesId: String): List<EmbyItem> {
        val response: EmbyItemsResponse = client.get("${session.serverUrl}/Shows/$seriesId/Seasons") {
            applySessionHeaders(session)
            parameter("UserId", session.userId)
            parameter("Fields", LIST_ITEM_FIELDS)
        }.body()
        return response.items
    }

    suspend fun getEpisodes(session: ServerSession, seriesId: String, seasonId: String? = null): List<EmbyItem> {
        val response: EmbyItemsResponse = client.get("${session.serverUrl}/Shows/$seriesId/Episodes") {
            applySessionHeaders(session)
            parameter("UserId", session.userId)
            if (!seasonId.isNullOrBlank()) parameter("SeasonId", seasonId)
            parameter("Fields", LIST_ITEM_FIELDS)
        }.body()
        return response.items
    }

    suspend fun getSimilarItems(
        session: ServerSession,
        itemId: String,
        limit: Int = 24,
        fields: String = AI_CATALOG_FIELDS
    ): List<EmbyItem> = withContext(Dispatchers.Default) {
        val response: EmbyItemsResponse = client.get("${session.serverUrl}/Items/$itemId/Similar") {
            applySessionHeaders(session)
            parameter("UserId", session.userId)
            parameter("Limit", limit)
            parameter("Fields", fields)
        }.body()
        response.items
    }

    suspend fun getItemDetails(session: ServerSession, itemId: String): EmbyItem {
        return client.get("${session.serverUrl}/Users/${session.userId}/Items/$itemId") {
            applySessionHeaders(session)
            parameter("Fields", DEFAULT_ITEM_FIELDS)
        }.body()
    }

    suspend fun markPlayed(session: ServerSession, itemId: String, played: Boolean) {
        val url = "${session.serverUrl}/Users/${session.userId}/PlayedItems/$itemId"
        if (played) {
            client.post(url) {
                applySessionHeaders(session)
            }
        } else {
            client.delete(url) {
                applySessionHeaders(session)
            }
        }
    }

    suspend fun markFavorite(session: ServerSession, itemId: String, favorite: Boolean) {
        val url = "${session.serverUrl}/Users/${session.userId}/FavoriteItems/$itemId"
        if (favorite) {
            client.post(url) {
                applySessionHeaders(session)
            }
        } else {
            client.delete(url) {
                applySessionHeaders(session)
            }
        }
    }

    suspend fun resolvePlayback(
        session: ServerSession,
        item: EmbyItem,
        audioSettings: AudioPassthroughSettings,
        playbackSettings: PlaybackSettings,
        capabilities: DetectedAudioCapabilities,
        platformKind: PlatformKind,
        mediaSourceId: String? = null,
        audioStreamIndex: Int? = null,
        subtitleStreamIndex: Int? = null,
        explicitSubtitleSelection: Boolean = false,
        startPositionTicks: Long = item.userData?.playbackPositionTicks ?: 0L
    ): ResolvedPlayback {
        val profile = EmbyDeviceProfileBuilder.build(
            audioSettings = audioSettings,
            playbackSettings = playbackSettings,
            detectedCapabilities = capabilities,
            platformKind = platformKind
        )

        val request = PlaybackInfoRequest(
            userId = session.userId,
            maxStreamingBitrate = profile.maxStreamingBitrate,
            startTimeTicks = startPositionTicks,
            audioStreamIndex = audioStreamIndex,
            subtitleStreamIndex = subtitleStreamIndex,
            mediaSourceId = mediaSourceId,
            enableDirectPlay = !playbackSettings.forceTranscoding,
            enableDirectStream = !playbackSettings.forceTranscoding,
            enableTranscoding = true,
            deviceProfile = profile
        )

        val response: PlaybackInfoResponse = client.post("${session.serverUrl}/Items/${item.id}/PlaybackInfo") {
            applySessionHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

        val source = response.mediaSources.firstOrNull { mediaSourceId == null || it.id == mediaSourceId }
            ?: response.mediaSources.firstOrNull()
            ?: error("${session.serverKind.displayName} server nevrátil žádný dostupný zdroj média (${response.errorCode ?: "neznámá chyba"}). ")

        val videoStreamEarly = source.mediaStreams.firstOrNull { it.type == "Video" }
        val maxHeight = playbackSettings.maxDirectPlayHeight
        val maxWidth = when (maxHeight) {
            2160 -> 3840
            1080 -> 1920
            720 -> 1280
            480 -> 854
            else -> 0
        }
        val exceedsMaxResolution = maxHeight > 0 && videoStreamEarly != null && (
            (videoStreamEarly.height ?: 0) > maxHeight ||
                (maxWidth > 0 && (videoStreamEarly.width ?: 0) > maxWidth)
            )
        val allowDirect = !playbackSettings.forceTranscoding && !exceedsMaxResolution

        println(
            "[EmbyPlayback] item=${item.name} maxH=$maxHeight forceT=${playbackSettings.forceTranscoding} " +
                "exceedsRes=$exceedsMaxResolution video=${videoStreamEarly?.width}x${videoStreamEarly?.height} " +
                "maxBps=${profile.maxStreamingBitrate} dp=${source.supportsDirectPlay} " +
                "ds=${source.supportsDirectStream} hasTranscode=${!source.transcodingUrl.isNullOrBlank()} " +
                "err=${response.errorCode}"
        )

        val method: PlaybackMethod
        val streamUrl: String

        when {
            allowDirect && source.supportsDirectPlay -> {
                method = PlaybackMethod.DIRECT_PLAY
                streamUrl = buildDirectPlayUrl(session, item, source)
            }
            allowDirect && source.supportsDirectStream && !source.directStreamUrl.isNullOrBlank() -> {
                method = PlaybackMethod.DIRECT_STREAM
                streamUrl = absolutizeUrl(session.serverUrl, source.directStreamUrl)
            }
            !source.transcodingUrl.isNullOrBlank() -> {
                method = PlaybackMethod.TRANSCODE
                var tUrl = absolutizeUrl(session.serverUrl, source.transcodingUrl)
                if (maxHeight > 0) {
                    val sep = if (tUrl.contains('?')) '&' else '?'
                    if (!tUrl.contains("MaxHeight=", ignoreCase = true)) {
                        tUrl += "${sep}MaxHeight=$maxHeight"
                    }
                    if (maxWidth > 0 && !tUrl.contains("MaxWidth=", ignoreCase = true)) {
                        tUrl += "&MaxWidth=$maxWidth"
                    }
                }
                streamUrl = tUrl
            }
            !source.directStreamUrl.isNullOrBlank() -> {
                method = PlaybackMethod.DIRECT_STREAM
                streamUrl = absolutizeUrl(session.serverUrl, source.directStreamUrl)
            }
            else -> {
                method = PlaybackMethod.DIRECT_PLAY
                streamUrl = buildDirectPlayUrl(session, item, source)
            }
        }

        val audioStreams = source.mediaStreams.filter { it.type == "Audio" }
        val subtitleStreams = source.mediaStreams.filter { it.type == "Subtitle" }

        val resolvedAudioIdx = audioStreamIndex
            ?: pickPreferredAudioStream(audioStreams, playbackSettings)?.index
            ?: source.defaultAudioStreamIndex
            ?: audioStreams.firstOrNull()?.index

        val selectedAudio = audioStreams.firstOrNull { it.index == resolvedAudioIdx }

        val resolvedSubIdx = if (explicitSubtitleSelection) {
            subtitleStreamIndex
        } else {
            subtitleStreamIndex ?: pickPreferredSubtitleStream(
                subtitleStreams = subtitleStreams,
                settings = playbackSettings,
                serverDefaultIndex = source.defaultSubtitleStreamIndex,
                selectedAudio = selectedAudio
            )
        }

        val videoStream = source.mediaStreams.firstOrNull { it.type == "Video" }
        val audioCodecLower = selectedAudio?.codec?.lowercase()
        val isPassthroughEligible = audioSettings.passthroughEnabled &&
            method != PlaybackMethod.TRANSCODE &&
            audioCodecLower != null &&
            AudioCodec.entries.any { codec ->
                val codecAllowed = audioSettings.isCodecEnabled(codec) && AudioCodec.embyAliases(codec).contains(audioCodecLower)
                val hardwareSupported = platformKind == PlatformKind.DESKTOP ||
                    (capabilities.isExternalOrHdmi && capabilities.supportedPassthroughCodecs.contains(codec))
                codecAllowed && hardwareSupported
            }

        val externalSubtitles = source.mediaStreams
            .filter { it.type == "Subtitle" && it.isExternal }
            .mapNotNull { sub ->
                val rawDelivery = sub.deliveryUrl
                    ?: "/Videos/${item.id}/${source.id}/Subtitles/${sub.index}/0/Stream.${sub.codec ?: "srt"}?api_key=${session.accessToken}"
                ExternalSubtitle(
                    streamIndex = sub.index,
                    label = sub.label(),
                    language = sub.language,
                    codec = sub.codec,
                    url = absolutizeUrl(session.serverUrl, rawDelivery),
                    isDefault = sub.isDefault,
                    isForced = sub.isForced
                )
            }

        val isVideoItem = !item.mediaType.equals("Audio", ignoreCase = true) &&
            !item.type.equals("Audio", ignoreCase = true)
        val mediaSegments = if (session.isJellyfin && isVideoItem) {
            getMediaSegments(session, item.id)
        } else {
            emptyList()
        }

        return ResolvedPlayback(
            item = item,
            mediaSource = source,
            streamUrl = streamUrl,
            playbackMethod = method,
            playSessionId = response.playSessionId,
            selectedAudioStreamIndex = resolvedAudioIdx,
            selectedSubtitleStreamIndex = resolvedSubIdx,
            isPassthroughEligible = isPassthroughEligible,
            audioCodec = selectedAudio?.codec?.uppercase(),
            videoCodec = videoStream?.codec?.uppercase(),
            externalSubtitles = externalSubtitles,
            startPositionMs = (startPositionTicks / 10_000L).coerceAtLeast(0L),
            mediaSegments = mediaSegments
        )
    }

    fun pickPreferredAudioStream(
        audioStreams: List<EmbyMediaStream>,
        settings: PlaybackSettings
    ): EmbyMediaStream? {
        if (audioStreams.isEmpty()) return null
        val primary = settings.preferredAudioLanguage.trim().lowercase()
        val fallback = settings.fallbackAudioLanguage.trim().lowercase()
        if (primary == "auto") return null

        findMatchingStream(audioStreams, primary)?.let { return it }
        if (fallback.isNotBlank() && fallback != "auto" && fallback != primary) {
            findMatchingStream(audioStreams, fallback)?.let { return it }
        }
        return null
    }

    fun pickPreferredSubtitleStream(
        subtitleStreams: List<EmbyMediaStream>,
        settings: PlaybackSettings,
        serverDefaultIndex: Int?,
        selectedAudio: EmbyMediaStream? = null
    ): Int? {
        val primary = settings.preferredSubtitleLanguage.trim().lowercase()
        val fallback = settings.fallbackSubtitleLanguage.trim().lowercase()

        if (primary == "off") return null

        if (primary == "auto") {
            val serverDefault = serverDefaultIndex?.let { idx -> subtitleStreams.firstOrNull { it.index == idx } }
            if (serverDefault != null && selectedAudio != null && !serverDefault.isForced) {
                val audioLang = selectedAudio.language?.trim()?.lowercase()
                if (!audioLang.isNullOrBlank() && matchesLanguage(serverDefault, languageAliases(audioLang))) {
                    return findForcedSubtitle(subtitleStreams, audioLang)?.index
                }
            }
            return serverDefaultIndex
        }

        val primaryAliases = languageAliases(primary)
        if (selectedAudio != null && matchesLanguage(selectedAudio, primaryAliases)) {
            return findForcedSubtitle(subtitleStreams, primary)?.index
        }

        findMatchingSubtitle(subtitleStreams, primary)?.index?.let { return it }
        return when (fallback) {
            "off", "" -> null
            "auto" -> serverDefaultIndex
            else -> {
                val fallbackAliases = languageAliases(fallback)
                if (selectedAudio != null && matchesLanguage(selectedAudio, fallbackAliases)) {
                    findForcedSubtitle(subtitleStreams, fallback)?.index
                } else {
                    findMatchingSubtitle(subtitleStreams, fallback)?.index
                }
            }
        }
    }

    private fun findMatchingStream(streams: List<EmbyMediaStream>, langCode: String): EmbyMediaStream? {
        val aliases = languageAliases(langCode)
        return streams.firstOrNull { stream ->
            matchesLanguage(stream, aliases) &&
                stream.title?.contains("commentary", ignoreCase = true) != true
        } ?: streams.firstOrNull { matchesLanguage(it, aliases) }
    }

    private fun findForcedSubtitle(streams: List<EmbyMediaStream>, langCode: String): EmbyMediaStream? {
        val aliases = languageAliases(langCode)
        return streams.firstOrNull { matchesLanguage(it, aliases) && it.isForced }
    }

    private fun findMatchingSubtitle(streams: List<EmbyMediaStream>, langCode: String): EmbyMediaStream? {
        val aliases = languageAliases(langCode)
        return streams.firstOrNull { matchesLanguage(it, aliases) && !it.isForced }
            ?: streams.firstOrNull { matchesLanguage(it, aliases) }
    }

    private fun matchesLanguage(stream: EmbyMediaStream, aliases: Set<String>): Boolean {
        val lang = stream.language?.trim()?.lowercase()
        if (lang != null && aliases.contains(lang)) return true
        val title = stream.title?.trim()?.lowercase()
        if (title != null && aliases.any { it.length >= 3 && title.contains(it) }) return true
        val display = stream.displayTitle?.trim()?.lowercase()
        if (display != null && aliases.any { it.length >= 3 && display.contains(it) }) return true
        return false
    }

    private fun languageAliases(code: String): Set<String> = when (code.lowercase()) {
        "ces", "cze", "cs" -> setOf("ces", "cze", "cs", "czech", "čeština", "cestina", "cz")
        "slk", "slo", "sk" -> setOf("slk", "slo", "sk", "slovak", "slovenština", "slovencina")
        "eng", "en" -> setOf("eng", "en", "english", "angličtina", "anglictina")
        "deu", "ger", "de" -> setOf("deu", "ger", "de", "german", "němčina", "nemcina", "deutsch")
        "pol", "pl" -> setOf("pol", "pl", "polish", "polština", "polstina")
        "fra", "fre", "fr" -> setOf("fra", "fre", "fr", "french", "francouzština")
        "spa", "es" -> setOf("spa", "es", "spanish", "španělština")
        "jpn", "ja" -> setOf("jpn", "ja", "japanese", "japonština")
        "rus", "ru" -> setOf("rus", "ru", "russian", "ruština")
        else -> setOf(code.lowercase())
    }

    private fun buildDirectPlayUrl(
        session: ServerSession,
        item: EmbyItem,
        source: EmbyMediaSource
    ): String {
        val isAudio = item.mediaType.equals("Audio", ignoreCase = true) ||
            item.type.equals("Audio", ignoreCase = true)
        val container = source.container?.takeIf { it.isNotBlank() } ?: if (isAudio) "mp3" else "mkv"
        val endpoint = if (isAudio) "Audio/${item.id}/stream.$container" else "Videos/${item.id}/stream.$container"
        return "${session.serverUrl}/$endpoint?Static=true&MediaSourceId=${source.id}&DeviceId=${session.deviceId}&api_key=${session.accessToken}"
    }

    private fun absolutizeUrl(baseUrl: String, relativeOrAbsolute: String): String {
        return if (relativeOrAbsolute.startsWith("http://", ignoreCase = true) ||
            relativeOrAbsolute.startsWith("https://", ignoreCase = true)
        ) {
            relativeOrAbsolute
        } else {
            val path = relativeOrAbsolute.trimStart('/')
            "$baseUrl/$path"
        }
    }

    suspend fun reportPlaybackStart(session: ServerSession, request: PlaybackStartRequest) {
        runCatching {
            client.post("${session.serverUrl}/Sessions/Playing") {
                applySessionHeaders(session)
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }
    }

    suspend fun reportPlaybackProgress(session: ServerSession, request: PlaybackProgressRequest) {
        runCatching {
            client.post("${session.serverUrl}/Sessions/Playing/Progress") {
                applySessionHeaders(session)
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }
    }

    suspend fun reportPlaybackStopped(session: ServerSession, request: PlaybackStopRequest) {
        runCatching {
            client.post("${session.serverUrl}/Sessions/Playing/Stopped") {
                applySessionHeaders(session)
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }
    }

    fun primaryImageUrl(session: ServerSession, item: EmbyItem, maxWidth: Int = 500): String? {
        val tag = item.imageTags["Primary"] ?: return null
        return "${session.serverUrl}/Items/${item.id}/Images/Primary?maxWidth=$maxWidth&tag=$tag&quality=90&api_key=${session.accessToken}"
    }

    fun backdropImageUrl(session: ServerSession, item: EmbyItem, maxWidth: Int = 1920): String? {
        val directTag = item.backdropImageTags.firstOrNull()
        if (directTag != null) {
            return "${session.serverUrl}/Items/${item.id}/Images/Backdrop/0?maxWidth=$maxWidth&tag=$directTag&quality=85&api_key=${session.accessToken}"
        }
        val parentId = item.parentBackdropItemId
        val parentTag = item.parentBackdropImageTags.firstOrNull()
        if (parentId != null && parentTag != null) {
            return "${session.serverUrl}/Items/$parentId/Images/Backdrop/0?maxWidth=$maxWidth&tag=$parentTag&quality=85&api_key=${session.accessToken}"
        }
        return primaryImageUrl(session, item, maxWidth)
    }

    fun thumbOrPrimaryUrl(session: ServerSession, item: EmbyItem, maxWidth: Int = 640): String? {
        val thumbTag = item.imageTags["Thumb"]
        if (thumbTag != null) {
            return "${session.serverUrl}/Items/${item.id}/Images/Thumb?maxWidth=$maxWidth&tag=$thumbTag&quality=90&api_key=${session.accessToken}"
        }
        return backdropImageUrl(session, item, maxWidth) ?: primaryImageUrl(session, item, maxWidth)
    }

    fun chapterImageUrl(
        session: ServerSession,
        itemId: String,
        chapterIndex: Int,
        imageTag: String?,
        maxWidth: Int = 360
    ): String? {
        if (imageTag.isNullOrBlank()) return null
        return "${session.serverUrl}/Items/$itemId/Images/Chapter/$chapterIndex?maxWidth=$maxWidth&tag=$imageTag&quality=90&api_key=${session.accessToken}"
    }

    suspend fun reportSessionCapabilities(session: ServerSession) {
        client.post("${session.serverUrl}/Sessions/Capabilities/Full") {
            applySessionHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(
                """{"PlayableMediaTypes":["Audio","Video"],"SupportedCommands":["DisplayMessage"],"SupportsMediaControl":true,"SupportsPersistentIdentifier":true}"""
            )
        }
    }

    companion object {
        private const val LIST_ITEM_FIELDS =
            "Overview,OriginalTitle,Taglines,Genres,Tags,MediaSources,ParentId,SeriesId,SeasonId,PrimaryImageAspectRatio,UserData,DateCreated,PremiereDate,ChildCount,RecursiveItemCount,RunTimeTicks,CommunityRating"
        private const val DEFAULT_ITEM_FIELDS =
            "Overview,OriginalTitle,Taglines,Genres,Tags,MediaSources,People,Chapters,ParentId,SeriesId,SeasonId,PrimaryImageAspectRatio,UserData,DateCreated,PremiereDate,ChildCount,RecursiveItemCount,LocalTrailerCount,RemoteTrailers"
        const val AI_CATALOG_FIELDS =
            "Overview,OriginalTitle,Taglines,Genres,Tags,People,ParentId,SeriesId,PrimaryImageAspectRatio,UserData,DateCreated,PremiereDate,RunTimeTicks,CommunityRating"
    }
}
