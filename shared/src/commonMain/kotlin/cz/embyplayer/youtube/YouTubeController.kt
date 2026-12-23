package cz.embyplayer.youtube

import androidx.compose.runtime.Immutable
import cz.embyplayer.emby.ExternalSubtitle
import cz.embyplayer.emby.ResolvedPlayback
import cz.embyplayer.model.EmbyItem
import cz.embyplayer.model.EmbyMediaSource
import cz.embyplayer.model.PlaybackMethod
import cz.embyplayer.storage.PreferencesStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class YouTubeTab(val label: String) {
    TRENDING("Trendy"),
    SUBSCRIPTIONS("Odběry"),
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
    val selectedVideoDetail: YouTubeStreamInfo? = null,
    val detailDislikes: YouTubeDislikeInfo? = null,
    val detailSponsorSegments: List<YouTubeSponsorSegment> = emptyList(),
    val detailComments: List<YouTubeComment> = emptyList(),
    val isLoadingComments: Boolean = false,
    val commentsLoadedForVideoId: String? = null,
    val commentsError: String? = null,
    val localState: YouTubeLocalState = YouTubeLocalState()
)

class YouTubeController(
    private val service: YouTubeService,
    private val storage: PreferencesStorage,
    private val scope: CoroutineScope,
    private val onPlayResolved: (ResolvedPlayback) -> Unit
) {
    private val extrasClient = YouTubeExtrasClient()
    private val _state = MutableStateFlow(YouTubeUiState())
    val state: StateFlow<YouTubeUiState> = _state.asStateFlow()

    private var hasInitialized = false
    private var activeVideoId: String? = null
    private var activeSponsorSegments: List<YouTubeSponsorSegment> = emptyList()
    private val skippedSegmentUuids = mutableSetOf<String>()

    fun ensureLoaded() {
        if (hasInitialized) return
        hasInitialized = true
        scope.launch {
            val saved = storage.loadYouTubeState()
            _state.update { it.copy(localState = saved) }
            loadTrending(force = true)
        }
    }

    fun selectTab(tab: YouTubeTab) {
        _state.update {
            it.copy(
                activeTab = tab,
                selectedChannel = null,
                channelVideos = emptyList(),
                errorMessage = null
            )
        }
        if (tab == YouTubeTab.TRENDING && _state.value.trendingVideos.isEmpty()) {
            loadTrending(force = true)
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
        _state.update { it.copy(isLoading = true, errorMessage = null) }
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
                    // Načíst Return YouTube Dislike a SponsorBlock paralelně na pozadí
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
        _state.update {
            it.copy(
                isLoadingComments = true,
                commentsError = null
            )
        }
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

        // Připravit SponsorBlock segmenty pro aktivní přehrávání
        val videoId = info.video.id
        activeVideoId = videoId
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
            overview = info.description.take(400),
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
            extraHttpHeaders = mapOf(
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:136.0) Gecko/20100101 Firefox/136.0"
            )
        )
        clearDetailState()
        onPlayResolved(resolved)
    }

    /**
     * Vrací `(targetEndMs, labelCs)`, pokud přehrávání právě vstoupilo do SponsorBlock segmentu,
     * který ještě nebyl přeskočen.
     */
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
        if (cur.selectedVideoDetail != null) {
            closeVideoDetail()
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
