package cz.embyplayer.youtube

import androidx.compose.runtime.Immutable
import cz.embyplayer.emby.ExternalSubtitle
import cz.embyplayer.emby.ResolvedPlayback
import cz.embyplayer.model.EmbyItem
import cz.embyplayer.model.EmbyMediaSource
import cz.embyplayer.model.PlaybackMethod
import cz.embyplayer.storage.PreferencesStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Clock

enum class YouTubeTab(val label: String) {
    TRENDING("Trendy"),
    SUBSCRIPTIONS("Odběry"),
    LIBRARY("Knihovna"),
    HISTORY("Historie"),
    SEARCH("Hledat")
}

@Immutable
data class YouTubeUiState(
    val activeTab: YouTubeTab = YouTubeTab.TRENDING,
    val trendingCategory: YouTubeTrendingCategory = YouTubeTrendingCategory.ALL,
    val isLoading: Boolean = false,
    val isResolvingVideo: Boolean = false,
    val errorMessage: String? = null,
    val trendingVideos: List<YouTubeVideoItem> = emptyList(),
    val searchQuery: String = "",
    val searchResults: List<YouTubeVideoItem> = emptyList(),
    val selectedChannel: YouTubeChannelItem? = null,
    val channelVideos: List<YouTubeVideoItem> = emptyList(),
    val selectedPlaylist: YouTubePlaylistItem? = null,
    val playlistVideos: List<YouTubeVideoItem> = emptyList(),
    val selectedVideoDetail: YouTubeStreamInfo? = null,
    val detailDislikes: YouTubeDislikeInfo? = null,
    val detailSponsorSegments: List<YouTubeSponsorSegment> = emptyList(),
    val detailComments: List<YouTubeComment> = emptyList(),
    val isLoadingComments: Boolean = false,
    val commentsLoadedForVideoId: String? = null,
    val commentsError: String? = null,
    val showAuthDialog: Boolean = false,
    val deviceCodeInfo: YouTubeDeviceCodeInfo? = null,
    val isAuthLoading: Boolean = false,
    val authStatusMessage: String? = null,
    val isSyncingAccount: Boolean = false,
    val googleSubscriptions: List<YouTubeChannelItem> = emptyList(),
    val googlePlaylists: List<YouTubePlaylistItem> = emptyList(),
    val googleLikedVideos: List<YouTubeVideoItem> = emptyList(),
    val localState: YouTubeLocalState = YouTubeLocalState()
)

class YouTubeController(
    private val service: YouTubeService,
    private val storage: PreferencesStorage,
    private val scope: CoroutineScope,
    private val onPlayResolved: (ResolvedPlayback) -> Unit
) {
    private val extrasClient = YouTubeExtrasClient()
    private val oauthClient = YouTubeOAuthClient()
    private val _state = MutableStateFlow(YouTubeUiState())
    val state: StateFlow<YouTubeUiState> = _state.asStateFlow()

    private var hasInitialized = false
    private var activeVideoId: String? = null
    private var activeVideoUrl: String? = null
    private var activeSponsorSegments: List<YouTubeSponsorSegment> = emptyList()
    private val skippedSegmentUuids = mutableSetOf<String>()
    private var authPollJob: Job? = null

    fun ensureLoaded() {
        if (hasInitialized) return
        hasInitialized = true
        scope.launch {
            val saved = storage.loadYouTubeState()
            _state.update { it.copy(localState = saved) }
            loadTrending(force = true)
            if (saved.auth.isSignedIn) {
                syncGoogleAccount()
            }
        }
    }

    fun selectTab(tab: YouTubeTab) {
        _state.update {
            it.copy(
                activeTab = tab,
                selectedChannel = null,
                channelVideos = emptyList(),
                selectedPlaylist = null,
                playlistVideos = emptyList(),
                errorMessage = null
            )
        }
        if (tab == YouTubeTab.TRENDING && _state.value.trendingVideos.isEmpty()) {
            loadTrending(force = true)
        }
        if ((tab == YouTubeTab.SUBSCRIPTIONS || tab == YouTubeTab.LIBRARY) &&
            _state.value.localState.auth.isSignedIn &&
            _state.value.googleSubscriptions.isEmpty() &&
            _state.value.googlePlaylists.isEmpty() &&
            !_state.value.isSyncingAccount
        ) {
            syncGoogleAccount()
        }
    }

    fun selectTrendingCategory(category: YouTubeTrendingCategory) {
        if (_state.value.trendingCategory == category && _state.value.trendingVideos.isNotEmpty()) return
        _state.update { it.copy(trendingCategory = category, activeTab = YouTubeTab.TRENDING) }
        loadTrending(force = true, category = category)
    }

    fun loadTrending(
        force: Boolean = false,
        category: YouTubeTrendingCategory = _state.value.trendingCategory
    ) {
        if (!force && _state.value.trendingVideos.isNotEmpty()) return
        scope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null, trendingCategory = category) }
            val result = service.getTrending(category)
            _state.update { prev ->
                if (prev.trendingCategory != category) return@update prev
                result.fold(
                    onSuccess = { list ->
                        prev.copy(isLoading = false, trendingVideos = list)
                    },
                    onFailure = { err ->
                        prev.copy(
                            isLoading = false,
                            errorMessage = "Nepodařilo se načíst YouTube Trendy: ${err.message ?: err}"
                        )
                    }
                )
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun search(query: String = _state.value.searchQuery) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        _state.update {
            it.copy(
                activeTab = YouTubeTab.SEARCH,
                searchQuery = trimmed,
                selectedChannel = null,
                channelVideos = emptyList(),
                selectedPlaylist = null,
                playlistVideos = emptyList(),
                isLoading = true,
                errorMessage = null
            )
        }
        scope.launch {
            val result = service.searchVideos(trimmed)
            _state.update { prev ->
                result.fold(
                    onSuccess = { list ->
                        prev.copy(isLoading = false, searchResults = list)
                    },
                    onFailure = { err ->
                        prev.copy(
                            isLoading = false,
                            errorMessage = "Chyba vyhledávání na YouTube: ${err.message ?: err}"
                        )
                    }
                )
            }
        }
    }

    fun openChannel(channelUrl: String) {
        if (channelUrl.isBlank()) return
        clearDetailState()
        _state.update { it.copy(selectedPlaylist = null, playlistVideos = emptyList(), isLoading = true, errorMessage = null) }
        scope.launch {
            val result = service.getChannelVideos(channelUrl)
            _state.update { prev ->
                result.fold(
                    onSuccess = { pair ->
                        prev.copy(
                            isLoading = false,
                            selectedChannel = pair.first,
                            channelVideos = pair.second
                        )
                    },
                    onFailure = { err ->
                        prev.copy(
                            isLoading = false,
                            errorMessage = "Nepodařilo se načíst kanál: ${err.message ?: err}"
                        )
                    }
                )
            }
        }
    }

    fun closeChannel() {
        _state.update { it.copy(selectedChannel = null, channelVideos = emptyList()) }
    }

    fun openPlaylist(playlist: YouTubePlaylistItem) {
        _state.update { it.copy(selectedChannel = null, channelVideos = emptyList(), isLoading = true, errorMessage = null) }
        scope.launch {
            val token = ensureValidAccessToken()
            if (token == null) {
                _state.update { it.copy(isLoading = false, errorMessage = "Přihlášení k Google účtu vypršelo.") }
                return@launch
            }
            val result = oauthClient.fetchPlaylistVideos(token, playlist.id)
            _state.update { prev ->
                result.fold(
                    onSuccess = { list ->
                        prev.copy(
                            isLoading = false,
                            selectedPlaylist = playlist,
                            playlistVideos = list
                        )
                    },
                    onFailure = { err ->
                        prev.copy(
                            isLoading = false,
                            errorMessage = "Nepodařilo se načíst playlist: ${err.message ?: err}"
                        )
                    }
                )
            }
        }
    }

    fun closePlaylist() {
        _state.update { it.copy(selectedPlaylist = null, playlistVideos = emptyList()) }
    }

    fun openAuthDialog() {
        _state.update {
            it.copy(
                showAuthDialog = true,
                authStatusMessage = null
            )
        }
    }

    fun dismissAuthDialog() {
        authPollJob?.cancel()
        authPollJob = null
        _state.update {
            it.copy(
                showAuthDialog = false,
                deviceCodeInfo = null,
                isAuthLoading = false,
                authStatusMessage = null
            )
        }
    }

    fun startGoogleDeviceLogin(clientId: String, clientSecret: String) {
        val cleanId = clientId.trim()
        val cleanSecret = clientSecret.trim()
        if (cleanId.isBlank()) {
            _state.update { it.copy(authStatusMessage = "Zadejte Google OAuth Client ID.") }
            return
        }
        authPollJob?.cancel()
        _state.update {
            it.copy(
                isAuthLoading = true,
                deviceCodeInfo = null,
                authStatusMessage = "Žádám Google o přihlašovací kód…"
            )
        }
        updateLocalState {
            it.copy(auth = it.auth.copy(clientId = cleanId, clientSecret = cleanSecret))
        }

        authPollJob = scope.launch {
            val codeResult = oauthClient.requestDeviceCode(cleanId)
            val info = codeResult.getOrElse { err ->
                _state.update {
                    it.copy(
                        isAuthLoading = false,
                        authStatusMessage = err.message ?: "Nepodařilo se získat kód."
                    )
                }
                return@launch
            }

            _state.update {
                it.copy(
                    isAuthLoading = false,
                    deviceCodeInfo = info,
                    authStatusMessage = "Čekám na potvrzení v prohlížeči…"
                )
            }

            var intervalSec = info.intervalSeconds.coerceAtLeast(3)
            val deadlineMs = Clock.System.now().toEpochMilliseconds() + (info.expiresInSeconds * 1000L)

            while (isActive && Clock.System.now().toEpochMilliseconds() < deadlineMs) {
                delay(intervalSec * 1000L)
                when (val poll = oauthClient.pollForToken(cleanId, cleanSecret, info.deviceCode)) {
                    is YouTubeTokenPollResult.Pending -> Unit
                    is YouTubeTokenPollResult.SlowDown -> intervalSec += 2
                    is YouTubeTokenPollResult.Error -> {
                        _state.update {
                            it.copy(
                                deviceCodeInfo = null,
                                authStatusMessage = poll.message
                            )
                        }
                        return@launch
                    }
                    is YouTubeTokenPollResult.Authorized -> {
                        val profile = oauthClient.fetchMyProfile(poll.accessToken).getOrNull()
                        updateLocalState { prev ->
                            prev.copy(
                                auth = prev.auth.copy(
                                    clientId = cleanId,
                                    clientSecret = cleanSecret,
                                    accessToken = poll.accessToken,
                                    refreshToken = poll.refreshToken.ifBlank { prev.auth.refreshToken },
                                    expiresAtMs = poll.expiresAtMs,
                                    accountName = profile?.first ?: "Google účet",
                                    accountAvatarUrl = profile?.second.orEmpty()
                                )
                            )
                        }
                        _state.update {
                            it.copy(
                                deviceCodeInfo = null,
                                authStatusMessage = "Přihlášeno jako ${profile?.first ?: "Google účet"}."
                            )
                        }
                        syncGoogleAccount()
                        return@launch
                    }
                }
            }
            if (isActive) {
                _state.update {
                    it.copy(
                        deviceCodeInfo = null,
                        authStatusMessage = "Platnost kódu vypršela. Zkuste to znovu."
                    )
                }
            }
        }
    }

    fun signOutGoogle() {
        authPollJob?.cancel()
        authPollJob = null
        updateLocalState { prev ->
            prev.copy(
                auth = YouTubeAuthState(
                    clientId = prev.auth.clientId,
                    clientSecret = prev.auth.clientSecret
                )
            )
        }
        _state.update {
            it.copy(
                deviceCodeInfo = null,
                googleSubscriptions = emptyList(),
                googlePlaylists = emptyList(),
                googleLikedVideos = emptyList(),
                selectedPlaylist = null,
                playlistVideos = emptyList(),
                authStatusMessage = "Účet odhlášen."
            )
        }
    }

    fun syncGoogleAccount() {
        if (!_state.value.localState.auth.isSignedIn || _state.value.isSyncingAccount) return
        scope.launch {
            _state.update { it.copy(isSyncingAccount = true, errorMessage = null) }
            val token = ensureValidAccessToken()
            if (token == null) {
                _state.update {
                    it.copy(
                        isSyncingAccount = false,
                        errorMessage = "Google relace vypršela. Přihlaste se prosím znovu."
                    )
                }
                return@launch
            }

            val subsDef = async { oauthClient.fetchMySubscriptions(token) }
            val playlistsDef = async { oauthClient.fetchMyPlaylists(token) }
            val likedDef = async { oauthClient.fetchLikedVideos(token) }

            val subsRes = subsDef.await()
            val playlistsRes = playlistsDef.await()
            val likedRes = likedDef.await()

            val firstError = subsRes.exceptionOrNull() ?: playlistsRes.exceptionOrNull() ?: likedRes.exceptionOrNull()
            _state.update { prev ->
                prev.copy(
                    isSyncingAccount = false,
                    googleSubscriptions = subsRes.getOrDefault(prev.googleSubscriptions),
                    googlePlaylists = playlistsRes.getOrDefault(prev.googlePlaylists),
                    googleLikedVideos = likedRes.getOrDefault(prev.googleLikedVideos),
                    errorMessage = if (firstError != null && subsRes.isFailure && playlistsRes.isFailure) {
                        "Synchronizace Google účtu selhala: ${firstError.message ?: firstError}"
                    } else prev.errorMessage
                )
            }
        }
    }

    private suspend fun ensureValidAccessToken(): String? {
        val auth = _state.value.localState.auth
        if (!auth.isSignedIn) return null
        val nowMs = Clock.System.now().toEpochMilliseconds()
        if (auth.accessToken.isNotBlank() && auth.expiresAtMs > nowMs + 60_000L) {
            return auth.accessToken
        }
        if (auth.refreshToken.isBlank()) return auth.accessToken.ifBlank { null }
        val refreshed = oauthClient.refreshAccessToken(auth).getOrNull() ?: return null
        updateLocalState { it.copy(auth = refreshed) }
        return refreshed.accessToken
    }

    fun toggleSubscribe(channel: YouTubeChannelItem) {
        if (channel.url.isBlank()) return
        val current = _state.value.localState.subscribedChannels
        val exists = current.any { it.url.equals(channel.url, ignoreCase = true) }
        val updated = if (exists) {
            current.filterNot { it.url.equals(channel.url, ignoreCase = true) }
        } else {
            (listOf(channel) + current).distinctBy { it.url }
        }
        updateLocalState { it.copy(subscribedChannels = updated) }
    }

    fun toggleHideShorts() {
        updateLocalState { it.copy(hideShorts = !it.hideShorts) }
    }

    fun toggleSponsorBlock() {
        updateLocalState { it.copy(sponsorBlockEnabled = !it.sponsorBlockEnabled) }
    }

    fun setMaxQualityHeight(height: Int) {
        updateLocalState { it.copy(maxQualityHeight = height) }
    }

    fun clearHistory() {
        updateLocalState { it.copy(watchHistory = emptyList()) }
    }

    fun openVideoDetail(video: YouTubeVideoItem) {
        if (video.url.isBlank()) return
        _state.update {
            it.copy(
                isResolvingVideo = true,
                errorMessage = null,
                detailDislikes = null,
                detailSponsorSegments = emptyList(),
                detailComments = emptyList(),
                isLoadingComments = false,
                commentsLoadedForVideoId = null,
                commentsError = null
            )
        }
        scope.launch {
            val maxH = _state.value.localState.maxQualityHeight
            val result = service.resolveVideo(video.url, maxHeight = maxH)
            result.fold(
                onSuccess = { info ->
                    _state.update {
                        it.copy(isResolvingVideo = false, selectedVideoDetail = info)
                    }
                    val targetId = info.video.id
                    scope.launch {
                        val dislikeInfo = extrasClient.fetchReturnYouTubeDislike(targetId)
                        _state.update { prev ->
                            if (prev.selectedVideoDetail?.video?.id == targetId) {
                                prev.copy(detailDislikes = dislikeInfo)
                            } else prev
                        }
                    }
                    scope.launch {
                        val segments = extrasClient.fetchSponsorBlockSegments(targetId)
                        _state.update { prev ->
                            if (prev.selectedVideoDetail?.video?.id == targetId) {
                                prev.copy(detailSponsorSegments = segments)
                            } else prev
                        }
                    }
                },
                onFailure = { err ->
                    _state.update { prev ->
                        prev.copy(
                            isResolvingVideo = false,
                            errorMessage = "Nepodařilo se načíst video: ${err.message ?: err}"
                        )
                    }
                }
            )
        }
    }

    fun loadCommentsForDetail(videoId: String, videoUrl: String) {
        if (_state.value.isLoadingComments) return
        _state.update { it.copy(isLoadingComments = true, commentsError = null) }
        scope.launch {
            val result = service.getComments(videoUrl)
            _state.update { prev ->
                if (prev.selectedVideoDetail?.video?.id != videoId) return@update prev
                result.fold(
                    onSuccess = { list ->
                        prev.copy(
                            isLoadingComments = false,
                            detailComments = list,
                            commentsLoadedForVideoId = videoId,
                            commentsError = null
                        )
                    },
                    onFailure = { err ->
                        prev.copy(
                            isLoadingComments = false,
                            commentsLoadedForVideoId = videoId,
                            commentsError = "Nepodařilo se načíst komentáře: ${err.message ?: err}"
                        )
                    }
                )
            }
        }
    }

    fun closeVideoDetail() {
        clearDetailState()
    }

    fun quickPlay(video: YouTubeVideoItem) {
        if (video.url.isBlank()) return
        _state.update { it.copy(isResolvingVideo = true, errorMessage = null) }
        scope.launch {
            val maxH = _state.value.localState.maxQualityHeight
            val result = service.resolveVideo(video.url, maxHeight = maxH)
            result.fold(
                onSuccess = { info ->
                    _state.update { it.copy(isResolvingVideo = false) }
                    playStreamInfo(info, quality = null, startSeconds = 0)
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            isResolvingVideo = false,
                            errorMessage = "Nepodařilo se spustit video: ${err.message ?: err}"
                        )
                    }
                }
            )
        }
    }

    fun retryPlayback(
        videoId: String,
        startPositionMs: Long = 0L,
        lowerQuality: Boolean = false
    ) {
        val url = activeVideoUrl?.takeIf { activeVideoId == videoId && it.isNotBlank() }
            ?: "https://www.youtube.com/watch?v=$videoId"
        val maxH = if (lowerQuality) 480 else _state.value.localState.maxQualityHeight
        _state.update { it.copy(isResolvingVideo = true, errorMessage = null) }
        scope.launch {
            val result = service.resolveVideo(url, maxHeight = maxH)
            result.fold(
                onSuccess = { info ->
                    _state.update { it.copy(isResolvingVideo = false) }
                    val selectedQuality = if (lowerQuality) {
                        info.availableQualities.firstOrNull { !it.isVideoOnly && it.height in 1..480 }
                            ?: info.availableQualities.firstOrNull { !it.isVideoOnly }
                            ?: info.availableQualities.firstOrNull { it.height in 1..480 }
                            ?: info.availableQualities.lastOrNull()
                    } else {
                        null
                    }
                    playStreamInfo(
                        info = info,
                        quality = selectedQuality,
                        startSeconds = (startPositionMs / 1000L).toInt().coerceAtLeast(0)
                    )
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            isResolvingVideo = false,
                            errorMessage = "Nepodařilo se obnovit video: ${err.message ?: err}"
                        )
                    }
                }
            )
        }
    }

    fun playStreamInfo(
        info: YouTubeStreamInfo,
        quality: YouTubeQualityOption? = null,
        startSeconds: Int = 0
    ) {
        val streamUrl = if (info.isHls) info.videoUrl else (quality?.videoUrl ?: info.videoUrl)
        val audioUrl = if (info.isHls) null else (quality?.audioUrl ?: info.audioUrl)
        val videoCodec = if (info.isHls) "HLS" else (quality?.videoCodec ?: info.videoCodec)
        val audioCodec = if (info.isHls) "" else (quality?.audioCodec ?: info.audioCodec)

        val historyUpdated = (listOf(info.video) + _state.value.localState.watchHistory.filterNot { it.id == info.video.id }).take(100)
        updateLocalState { it.copy(watchHistory = historyUpdated) }

        val videoId = info.video.id
        activeVideoId = videoId
        activeVideoUrl = info.video.url.ifBlank { "https://www.youtube.com/watch?v=$videoId" }
        skippedSegmentUuids.clear()
        val cachedSegments = if (_state.value.selectedVideoDetail?.video?.id == videoId) {
            _state.value.detailSponsorSegments
        } else {
            emptyList()
        }
        activeSponsorSegments = cachedSegments
        if (cachedSegments.isEmpty() && _state.value.localState.sponsorBlockEnabled && !info.isHls) {
            scope.launch {
                val fetched = extrasClient.fetchSponsorBlockSegments(videoId)
                if (activeVideoId == videoId) {
                    activeSponsorSegments = fetched
                }
            }
        }

        val externalSubs = info.subtitles.mapIndexed { idx, sub ->
            ExternalSubtitle(
                streamIndex = idx + 100,
                language = sub.languageCode,
                label = if (sub.isAutoGenerated) "${sub.languageName} (auto)" else sub.languageName,
                codec = sub.format,
                url = sub.url,
                isDefault = sub.languageCode.startsWith("cs", ignoreCase = true) && !sub.isAutoGenerated,
                isForced = false
            )
        }

        val item = EmbyItem(
            id = "yt:${info.video.id}",
            name = info.video.title,
            type = "Video",
            seriesName = info.video.uploaderName,
            overview = cleanYouTubeHtmlText(info.description).take(400),
            runTimeTicks = info.video.durationSeconds.coerceAtLeast(0L) * 10_000_000L
        )

        val resolved = ResolvedPlayback(
            item = item,
            mediaSource = EmbyMediaSource(
                id = "yt-${info.video.id}",
                name = if (info.isHls) "YouTube Live (HLS)" else "YouTube ${quality?.label ?: if (info.height > 0) "${info.height}p" else ""}".trim(),
                container = if (info.isHls) "hls" else "mp4"
            ),
            streamUrl = streamUrl,
            playbackMethod = PlaybackMethod.DIRECT_PLAY,
            playSessionId = null,
            selectedAudioStreamIndex = null,
            selectedSubtitleStreamIndex = null,
            isPassthroughEligible = false,
            audioCodec = audioCodec.ifBlank { null },
            videoCodec = videoCodec.ifBlank { null },
            externalSubtitles = externalSubs,
            startPositionMs = startSeconds.coerceAtLeast(0) * 1000L,
            separateAudioUrl = audioUrl,
            extraHttpHeaders = info.httpHeaders
        )
        clearDetailState()
        onPlayResolved(resolved)
    }

    fun checkSponsorBlockSkip(videoId: String, positionMs: Long): Pair<Long, String>? {
        if (!_state.value.localState.sponsorBlockEnabled) return null
        if (activeVideoId != videoId) return null
        val segments = activeSponsorSegments
        if (segments.isEmpty()) return null
        for (seg in segments) {
            if (seg.uuid in skippedSegmentUuids) continue
            if (positionMs in seg.startMs until (seg.endMs - 800L)) {
                skippedSegmentUuids.add(seg.uuid)
                return seg.endMs to seg.labelCs
            }
        }
        return null
    }

    fun handleBack(): Boolean {
        val cur = _state.value
        if (cur.showAuthDialog) {
            dismissAuthDialog()
            return true
        }
        if (cur.selectedVideoDetail != null) {
            closeVideoDetail()
            return true
        }
        if (cur.selectedPlaylist != null) {
            closePlaylist()
            return true
        }
        if (cur.selectedChannel != null) {
            closeChannel()
            return true
        }
        return false
    }

    fun dismissError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private fun clearDetailState() {
        _state.update {
            it.copy(
                selectedVideoDetail = null,
                detailDislikes = null,
                detailSponsorSegments = emptyList(),
                detailComments = emptyList(),
                isLoadingComments = false,
                commentsLoadedForVideoId = null,
                commentsError = null
            )
        }
    }

    private fun updateLocalState(transform: (YouTubeLocalState) -> YouTubeLocalState) {
        val updated = transform(_state.value.localState)
        _state.update { it.copy(localState = updated) }
        scope.launch { storage.saveYouTubeState(updated) }
    }
}
