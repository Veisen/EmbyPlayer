package cz.sferaplay.state

import androidx.compose.runtime.Immutable
import cz.sferaplay.emby.DiscoveredEmbyServer
import cz.sferaplay.emby.EmbyApiClient
import cz.sferaplay.emby.EmbyWebSocketClient
import cz.sferaplay.emby.RemoteAuthHeaderStore
import cz.sferaplay.emby.RemoteSubtitleInfo
import cz.sferaplay.emby.discoverLocalEmbyServers
import cz.sferaplay.emby.getUserById
import cz.sferaplay.i18n.AppStringsRegistry
import cz.sferaplay.i18n.VoiceAiRuntimeText
import cz.sferaplay.model.AiAssistantSettings
import cz.sferaplay.model.AiProviderPreset
import cz.sferaplay.model.AudioCodec
import cz.sferaplay.model.AudioPassthroughSettings
import cz.sferaplay.model.DetectedAudioCapabilities
import cz.sferaplay.model.EmbyItem
import cz.sferaplay.model.EmbyMediaStream
import cz.sferaplay.model.EmbyUser
import cz.sferaplay.model.EmbyUserData
import cz.sferaplay.model.PlatformKind
import cz.sferaplay.model.PlaybackMethod
import cz.sferaplay.model.PlaybackProgressRequest
import cz.sferaplay.model.PlaybackSettings
import cz.sferaplay.model.PlaybackStartRequest
import cz.sferaplay.model.PlaybackStopRequest
import cz.sferaplay.model.RemoteActionKind
import cz.sferaplay.model.ServerSession
import cz.sferaplay.model.ServerStatus
import cz.sferaplay.player.PlayerController
import cz.sferaplay.player.PlayerUiState
import cz.sferaplay.storage.CacheStats
import cz.sferaplay.storage.CachedHomeData
import cz.sferaplay.storage.CachedHomeSection
import cz.sferaplay.storage.CachedLibraryData
import cz.sferaplay.storage.CachedPreviewData
import cz.sferaplay.storage.CachedSeriesData
import cz.sferaplay.storage.DownloadStatus
import cz.sferaplay.storage.LibraryCacheStorage
import cz.sferaplay.storage.NoOpLibraryCacheStorage
import cz.sferaplay.storage.NoOpOfflineDownloadStorage
import cz.sferaplay.storage.OfflineDownloadItem
import cz.sferaplay.storage.OfflineDownloadStorage
import cz.sferaplay.storage.PreferencesStorage
import cz.sferaplay.system.RemoteKeyMapper
import cz.sferaplay.system.SystemControls
import cz.sferaplay.system.UnsupportedSystemControls
import cz.sferaplay.weather.GeocodingCity
import cz.sferaplay.weather.WeatherClient
import cz.sferaplay.weather.WeatherData
import cz.sferaplay.youtube.YouTubeController
import cz.sferaplay.youtube.createPlatformYouTubeService
import cz.sferaplay.voice.AiAssistantClient
import cz.sferaplay.voice.AiChatTurn
import cz.sferaplay.voice.AiDecisionDto
import cz.sferaplay.voice.AiScreenContext
import cz.sferaplay.voice.LocalCatalogRecommender
import cz.sferaplay.voice.UserTasteProfile
import cz.sferaplay.voice.UnsupportedVoiceSearchController
import cz.sferaplay.voice.VoiceAction
import cz.sferaplay.voice.VoiceCommandProcessor
import cz.sferaplay.voice.VoiceSearchController
import cz.sferaplay.voice.WebMovieCandidate
import cz.sferaplay.voice.WebMovieSearchClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

enum class LibraryFilterPreset {
    NONE,
    MENU_ROOT,
    GENRES,
    YEARS,
    RATINGS,
    UNWATCHED,
    IN_PROGRESS,
    FAVORITES
}

fun libraryYearBucket(year: Int?): String? = when {
    year == null || year <= 0 -> null
    year >= 2020 -> "2020–2026"
    year >= 2010 -> "2010–2019"
    year >= 2000 -> "2000–2009"
    year >= 1990 -> "1990–1999"
    else -> "Starší (< 1990)"
}

sealed interface AppRoute {
    data object Home : AppRoute
    data object Favorites : AppRoute
    data class Library(
        val libraryId: String,
        val title: String,
        val collectionType: String?,
        val initialFilterPreset: LibraryFilterPreset = LibraryFilterPreset.NONE
    ) : AppRoute
    data class Seasons(val seriesId: String, val seriesName: String) : AppRoute
    data class Episodes(
        val seriesId: String,
        val seriesName: String,
        val seasonId: String,
        val seasonName: String
    ) : AppRoute
    data class Detail(val itemId: String) : AppRoute
    data object Search : AppRoute
    data object Settings : AppRoute
    data object ServerAdmin : AppRoute
    data object SystemControls : AppRoute
    data object YouTube : AppRoute
    data object Apps : AppRoute
    data object FileManager : AppRoute
    data object Weather : AppRoute
}

@Immutable
data class HomeSection(
    val id: String,
    val title: String,
    val items: List<EmbyItem>,
    val isLandscape: Boolean = false,
    val serverLabel: String? = null
)

@Immutable
data class SavedHomeFocus(
    val sectionId: String,
    val itemId: String,
    val fallbackSecIdx: Int = 0,
    val fallbackColIdx: Int = 0,
    val appPackageName: String? = null
)

data class EmbyAppUiState(
    val isBootstrapping: Boolean = true,
    val session: ServerSession? = null,
    val savedSessions: List<ServerSession> = emptyList(),
    val discoveredServers: List<DiscoveredEmbyServer> = emptyList(),
    val isDiscoveringServers: Boolean = false,
    val publicUsers: List<EmbyUser> = emptyList(),
    val isLoadingPublicUsers: Boolean = false,
    val publicUsersServerUrl: String = "",
    val hasLoadedPublicUsers: Boolean = false,
    val loginError: String? = null,
    val isLoggingIn: Boolean = false,
    val serverTestInfo: String? = null,
    val currentRoute: AppRoute = AppRoute.Home,
    val backStack: List<AppRoute> = emptyList(),
    val libraries: List<EmbyItem> = emptyList(),
    val homeSections: List<HomeSection> = emptyList(),
    val isHomeLoading: Boolean = false,
    val previewSectionsByLibraryId: Map<String, List<HomeSection>> = emptyMap(),
    val loadingPreviewLibraryId: String? = null,
    val allFavoriteItems: List<EmbyItem> = emptyList(),
    val favoriteItems: List<EmbyItem> = emptyList(),
    val isFavoritesLoading: Boolean = false,
    val focusedItem: EmbyItem? = null,
    val allLibraryItems: List<EmbyItem> = emptyList(),
    val libraryItems: List<EmbyItem> = emptyList(),
    val libraryTotalCount: Int = 0,
    val activeLibraryId: String? = null,
    val librarySortBy: String = "SortName",
    val libraryOnlyFavorites: Boolean = false,
    val libraryOnlyUnwatched: Boolean = false,
    val libraryOnlyInProgress: Boolean = false,
    val librarySelectedGenre: String? = null,
    val librarySelectedYearBucket: String? = null,
    val librarySelectedMinRating: Int? = null,
    val libraryTextFilter: String = "",
    val isLibraryLoading: Boolean = false,
    val isLibrarySyncing: Boolean = false,
    val currentSeriesItem: EmbyItem? = null,
    val activeSeriesKey: String? = null,
    val seriesSeasons: List<EmbyItem> = emptyList(),
    val seasonEpisodes: List<EmbyItem> = emptyList(),
    val isSeriesLoading: Boolean = false,
    val detailItem: EmbyItem? = null,
    val detailSeasons: List<EmbyItem> = emptyList(),
    val detailEpisodes: List<EmbyItem> = emptyList(),
    val detailTracks: List<EmbyItem> = emptyList(),
    val selectedSeasonId: String? = null,
    val selectedMediaSourceId: String? = null,
    val selectedAudioStreamIndex: Int? = null,
    val selectedSubtitleStreamIndex: Int? = null,
    val isDetailLoading: Boolean = false,
    val remoteSubtitles: List<RemoteSubtitleInfo> = emptyList(),
    val isSearchingSubtitles: Boolean = false,
    val isDownloadingSubtitleId: String? = null,
    val subtitleSearchStatus: String? = null,
    val subtitleSearchLanguage: String = "ces",
    val playlists: List<EmbyItem> = emptyList(),
    val isLoadingPlaylists: Boolean = false,
    val playlistActionStatus: String? = null,
    val offlineDownloads: List<OfflineDownloadItem> = emptyList(),
    val downloadToast: DownloadToast? = null,
    val downloadDirectoryPath: String = "",
    val canOpenDownloadDirectory: Boolean = false,
    val canChangeDownloadDirectory: Boolean = false,
    val hasCustomDownloadDirectory: Boolean = false,
    val connectionTestStatus: String? = null,
    val isTestingConnection: Boolean = false,
    val pendingPinPromptTitle: String? = null,
    val pinError: String? = null,
    val searchQuery: String = "",
    val searchResults: List<EmbyItem> = emptyList(),
    val isSearching: Boolean = false,
    val voiceSearchSupported: Boolean = false,
    val isVoiceListening: Boolean = false,
    val voiceStatusMessage: String? = null,
    val cacheStats: CacheStats = CacheStats(),
    val audioSettings: AudioPassthroughSettings = AudioPassthroughSettings(),
    val playbackSettings: PlaybackSettings = PlaybackSettings(),
    val playbackQualityOverride: Int? = null,
    val playbackNotice: String? = null,
    val playbackNoticeTick: Int = 0,
    val aiSettings: AiAssistantSettings = AiAssistantSettings(),
    val aiTestStatus: String? = null,
    val isTestingAi: Boolean = false,
    val aiAssistantState: AiAssistantUiState = AiAssistantUiState(),
    val nextQueueItem: EmbyItem? = null,
    val stillWatchingPrompt: StillWatchingPrompt? = null,
    val pendingStreamSelectionItem: EmbyItem? = null,
    val pendingResumeSelection: PendingResumeChoice? = null,
    val contextMenuItem: EmbyItem? = null,
    val infoModalItem: EmbyItem? = null,
    val infoModalSeasons: List<EmbyItem> = emptyList(),
    val infoModalEpisodes: List<EmbyItem> = emptyList(),
    val infoModalTracks: List<EmbyItem> = emptyList(),
    val isInfoModalLoading: Boolean = false,
    val isServerAdmin: Boolean = false,
    val serverVideoTranscodingAllowed: Boolean = true,
    val activeServerMessage: ServerMessageItem? = null,
    val weatherData: WeatherData? = null,
    val isWeatherLoading: Boolean = false,
    val weatherError: String? = null,
    val weatherCityResults: List<GeocodingCity> = emptyList(),
    val isSearchingWeatherCity: Boolean = false,
    val serverStatuses: Map<String, ServerStatus> = emptyMap(),
    val showAddServerModal: Boolean = false,
    val multiServerBadgeByItemId: Map<String, String> = emptyMap(),
    val errorBanner: String? = null
)

@Immutable
data class ServerMessageItem(
    val id: Long,
    val header: String,
    val text: String,
    val timeoutMs: Long? = null
)

data class AiChatMessage(
    val isUser: Boolean,
    val text: String,
    val recommendedTitles: List<String> = emptyList()
)

data class AiRecommendationItem(
    val item: EmbyItem,
    val reason: String
)

data class AiAssistantUiState(
    val isOpen: Boolean = false,
    val isThinking: Boolean = false,
    val thinkingStatus: String? = null,
    val usingLlm: Boolean = false,
    val providerLabel: String = "",
    val messages: List<AiChatMessage> = emptyList(),
    val recommendations: List<AiRecommendationItem> = emptyList(),
    val errorMessage: String? = null
)

data class PendingResumeChoice(
    val item: EmbyItem,
    val mediaSourceId: String? = null
)

data class StillWatchingPrompt(
    val nextItem: EmbyItem,
    val autoPlayedCount: Int,
    val remainingSeconds: Int = 60
)

enum class DownloadToastKind { STARTED, COMPLETED, FAILED }

data class DownloadToast(
    val id: Long,
    val itemId: String,
    val title: String,
    val message: String,
    val kind: DownloadToastKind,
    val playableEntry: OfflineDownloadItem? = null
)

class SferaAppViewModel(
    val apiClient: EmbyApiClient,
    private val storage: PreferencesStorage,
    val playerController: PlayerController,
    val platformKind: PlatformKind,
    private val cacheStorage: LibraryCacheStorage = NoOpLibraryCacheStorage,
    private val voiceSearchController: VoiceSearchController = UnsupportedVoiceSearchController,
    private val downloadStorage: OfflineDownloadStorage = NoOpOfflineDownloadStorage,
    val systemControls: SystemControls = UnsupportedSystemControls
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val webSocketClient = EmbyWebSocketClient()
    val weatherClient = WeatherClient()
    private var weatherJob: Job? = null
    private var weatherSearchJob: Job? = null
    private var webSocketJob: Job? = null
    private var lastWebSocketSessionKey: String? = null
    private val serverMessageQueue = ArrayDeque<ServerMessageItem>()
    private var serverMessageSeq = 0L
    private val multiServerOriginByItemId = mutableMapOf<String, ServerSession>()

    private val _uiState = MutableStateFlow(
        EmbyAppUiState(voiceSearchSupported = voiceSearchController.isSupported)
    )
    val uiState: StateFlow<EmbyAppUiState> = _uiState.asStateFlow()

    private val _backdropItem = MutableStateFlow<EmbyItem?>(null)
    val backdropItem: StateFlow<EmbyItem?> = _backdropItem.asStateFlow()

    val playerState: StateFlow<PlayerUiState> = playerController.state
    val detectedAudioCapabilities: StateFlow<DetectedAudioCapabilities> = playerController.detectedCapabilities
    val serverAdmin: ServerAdminController by lazy {
        ServerAdminController(
            apiClient = apiClient,
            scope = scope,
            sessionProvider = { _uiState.value.session },
            onLibrariesChanged = { loadHome() }
        )
    }
    val youTubeController: YouTubeController by lazy {
        YouTubeController(
            service = createPlatformYouTubeService(),
            storage = storage,
            scope = scope,
            onPlayResolved = { resolved ->
                val session = _uiState.value.session ?: ServerSession(
                    serverUrl = "http://localhost",
                    userId = "youtube",
                    username = "YouTube",
                    accessToken = ""
                )
                playerController.play(
                    resolved = resolved,
                    session = session.copy(isUsingRemoteUrl = false, remoteAuthToken = ""),
                    audioSettings = _uiState.value.audioSettings,
                    playbackSettings = _uiState.value.playbackSettings
                )
            }
        )
    }

    private var progressJob: Job? = null
    private var libraryLoadJob: Job? = null
    private var favoritesLoadJob: Job? = null
    private var previewLoadJob: Job? = null
    private val previewLoadedAtMs = mutableMapOf<String, Long>()
    private var seriesLoadJob: Job? = null
    private var activeStopReportJob: Job? = null
    private var voiceNoticeJob: Job? = null
    private var lastReportedItemId: String? = null
    private var lastReportedSessionId: String? = null
    private var lastReportedMediaSourceId: String? = null
    private var lastReportedPlayMethod: String = "DirectPlay"
    private var lastReportedPlayingState: Boolean? = null
    private var lastReportedSeekPosMs: Long = 0L
    private var lastReportedAudioIdx: Int? = null
    private var lastReportedSubIdx: Int? = null
    private var lastAutoTranscodeItemId: String? = null
    private var playbackQueue: List<EmbyItem> = emptyList()
    private var returnToInfoModalItem: EmbyItem? = null
    private val aiAssistantClient = AiAssistantClient()
    private val webMovieSearchClient = WebMovieSearchClient()
    private var aiJob: Job? = null
    private var pendingPinAction: (() -> Unit)? = null
    private val activeDownloadJobs = mutableMapOf<String, Job>()
    private var downloadToastJob: Job? = null
    private var downloadToastCounter: Long = 0L
    private var autoPlayStreakCount: Int = 0
    private var stillWatchingCountdownJob: Job? = null
    var playerBackIntercept: (() -> Boolean)? = null
    var customKeyboardBackIntercept: (() -> Boolean)? = null
    var screensaverBackIntercept: (() -> Boolean)? = null
    var fileManagerBackIntercept: (() -> Boolean)? = null
    var onGoHomeUiReset: (() -> Unit)? = null
    var onOpenSettingsCategory: ((String) -> Unit)? = null
    var onHomeDataUpdated: ((ServerSession, List<EmbyItem>, List<HomeSection>) -> Unit)? = null
    var onLoggedOut: (() -> Unit)? = null

    private data class PendingDeepLink(
        val action: String,
        val itemId: String,
        val resume: Boolean
    )

    private var pendingDeepLink: PendingDeepLink? = null
    private var pendingRemoteAction: Pair<String, String?>? = null
    private val lastSelectedItemIdByRouteKey = mutableMapOf<String, String>()
    private val lastHomeFocusByKey = mutableMapOf<String, SavedHomeFocus>()
    private val lastDetailEpisodeIdBySeriesId = mutableMapOf<String, String>()

    fun rememberSelectedItem(routeKey: String, itemId: String) {
        if (routeKey.isNotBlank() && itemId.isNotBlank()) {
            lastSelectedItemIdByRouteKey[routeKey] = itemId
        }
    }

    fun getRememberedSelectedItemId(routeKey: String): String? =
        lastSelectedItemIdByRouteKey[routeKey]

    fun rememberHomeFocus(previewKey: String, focus: SavedHomeFocus) {
        if (previewKey.isNotBlank()) {
            lastHomeFocusByKey[previewKey] = focus
        }
    }

    fun getRememberedHomeFocus(previewKey: String): SavedHomeFocus? =
        lastHomeFocusByKey[previewKey]

    fun rememberDetailEpisode(seriesId: String, episodeId: String) {
        if (seriesId.isNotBlank() && episodeId.isNotBlank()) {
            lastDetailEpisodeIdBySeriesId[seriesId] = episodeId
        }
    }

    fun getRememberedDetailEpisodeId(seriesId: String): String? =
        lastDetailEpisodeIdBySeriesId[seriesId]

    init {
        voiceSearchController.statusMessage?.let { statusFlow ->
            scope.launch {
                statusFlow.collect { msg ->
                    _uiState.update { it.copy(voiceStatusMessage = msg) }
                }
            }
        }
        scope.launch {
            val savedAudio = storage.loadAudioSettings()
            val savedPlayback = storage.loadPlaybackSettings()
            val savedAi = storage.loadAiSettings()
            val savedSession = storage.loadSession()
            val savedSessions = storage.loadSavedSessions()
            val initialSession = savedSession
                ?: savedSessions.firstOrNull { it.isDefault }
                ?: savedSessions.firstOrNull()
            val stats = cacheStorage.getCacheStats()
            val savedDownloads = downloadStorage.loadIndex().map { entry ->
                if (entry.status == DownloadStatus.DOWNLOADING) {
                    entry.copy(status = DownloadStatus.FAILED, errorMessage = "Přerušeno při restartu")
                } else {
                    entry
                }
            }
            playerController.applyAudioSettings(savedAudio)
            RemoteKeyMapper.syncSettings(
                savedPlayback.remoteRemappingEnabled,
                savedPlayback.remoteKeyMappings
            )
            _uiState.update {
                it.copy(
                    isBootstrapping = false,
                    session = initialSession,
                    savedSessions = savedSessions,
                    audioSettings = savedAudio,
                    playbackSettings = savedPlayback,
                    aiSettings = savedAi,
                    cacheStats = stats,
                    offlineDownloads = savedDownloads,
                    downloadDirectoryPath = downloadStorage.downloadDirectoryPath,
                    canOpenDownloadDirectory = downloadStorage.canOpenDirectory,
                    canChangeDownloadDirectory = downloadStorage.canChangeDirectory,
                    hasCustomDownloadDirectory = downloadStorage.hasCustomDirectory,
                    voiceSearchSupported = voiceSearchController.isSupported
                )
            }
            if (initialSession != null) {
                RemoteAuthHeaderStore.updateForSession(initialSession)
                val resolvedSession = resolveBestEndpointForSession(initialSession)
                if (resolvedSession != initialSession) {
                    RemoteAuthHeaderStore.updateForSession(resolvedSession)
                    storage.saveSession(resolvedSession)
                    _uiState.update { it.copy(session = resolvedSession) }
                }
                loadHome()
                pendingDeepLink?.let { link ->
                    pendingDeepLink = null
                    handleDeepLink(link.action, link.itemId, link.resume)
                }
                pendingRemoteAction?.let { (actionId, pkg) ->
                    pendingRemoteAction = null
                    executeRemoteAction(actionId, pkg)
                }
            } else {
                RemoteAuthHeaderStore.clear()
                discoverServers()
            }
        }
        observePlayerForEmbyReporting()
        observeSessionForWebSocket()
    }

    private fun observeSessionForWebSocket() {
        scope.launch {
            _uiState.collect { st ->
                val sess = st.session
                val key = if (sess != null && sess.serverUrl.isNotBlank() && sess.accessToken.isNotBlank()) {
                    "${sess.serverUrl}|${sess.accessToken}|${sess.deviceId}"
                } else {
                    null
                }
                if (key == lastWebSocketSessionKey) return@collect
                lastWebSocketSessionKey = key
                webSocketJob?.cancel()
                webSocketJob = null
                if (sess != null && key != null) {
                    webSocketJob = scope.launch {
                        webSocketClient.listen(
                            session = sess,
                            onConnected = {
                                runCatching { apiClient.reportSessionCapabilities(sess) }
                            },
                            onMessage = { msg ->
                                enqueueServerMessage(msg.header, msg.text, msg.timeoutMs)
                            }
                        )
                    }
                }
            }
        }
    }

    private fun enqueueServerMessage(header: String, text: String, timeoutMs: Long?) {
        val item = ServerMessageItem(
            id = ++serverMessageSeq,
            header = header,
            text = text,
            timeoutMs = timeoutMs
        )
        if (_uiState.value.activeServerMessage == null) {
            _uiState.update { it.copy(activeServerMessage = item) }
        } else {
            serverMessageQueue.addLast(item)
        }
    }

    fun dismissServerMessage() {
        val next = serverMessageQueue.removeFirstOrNull()
        _uiState.update { it.copy(activeServerMessage = next) }
    }

    private fun observePlayerForEmbyReporting() {
        scope.launch {
            playerState.collect { pState ->
                if (pState.isActive && pState.currentItem?.id?.startsWith("yt:") == true) {
                    val ytVideoId = pState.currentItem.id.removePrefix("yt:")
                    val skip = youTubeController.checkSponsorBlockSkip(ytVideoId, pState.positionMs)
                    if (skip != null) {
                        playerController.seekTo(skip.first)
                        showVoiceNotice("SponsorBlock: přeskočen segment (${skip.second})")
                    }
                    return@collect
                }
                val session = _uiState.value.session ?: return@collect
                if (pState.isActive && pState.currentItem != null && pState.resolvedPlayback != null) {
                    val resolved = pState.resolvedPlayback
                    if (pState.decodeFallbackRequested && lastAutoTranscodeItemId != pState.currentItem.id) {
                        lastAutoTranscodeItemId = pState.currentItem.id
                        retryWithServerTranscode(resolved, pState.positionMs)
                        return@collect
                    }
                    val isNewPlayback = lastReportedItemId != pState.currentItem.id ||
                        lastReportedSessionId != resolved.playSessionId

                    if (isNewPlayback) {
                        lastReportedItemId = pState.currentItem.id
                        lastReportedSessionId = resolved.playSessionId
                        lastReportedMediaSourceId = resolved.mediaSource.id
                        lastReportedPlayMethod = resolved.playbackMethod.apiValue
                        lastReportedPlayingState = pState.isPlaying
                        lastReportedSeekPosMs = pState.positionMs
                        lastReportedAudioIdx = resolved.selectedAudioStreamIndex
                        lastReportedSubIdx = resolved.selectedSubtitleStreamIndex

                        scope.launch {
                            apiClient.reportPlaybackStart(
                                session,
                                PlaybackStartRequest(
                                    itemId = pState.currentItem.id,
                                    mediaSourceId = resolved.mediaSource.id,
                                    playSessionId = resolved.playSessionId,
                                    playMethod = resolved.playbackMethod.apiValue,
                                    positionTicks = pState.positionMs * 10_000L,
                                    isPaused = !pState.isPlaying,
                                    audioStreamIndex = resolved.selectedAudioStreamIndex,
                                    subtitleStreamIndex = resolved.selectedSubtitleStreamIndex
                                )
                            )
                        }
                        startProgressTicker()
                    } else {
                        val playStateChanged = lastReportedPlayingState != pState.isPlaying
                        val jumpedSignificantly = !pState.isPlaying &&
                            kotlin.math.abs(pState.positionMs - lastReportedSeekPosMs) >= 2_000L
                        val tracksChanged = lastReportedAudioIdx != resolved.selectedAudioStreamIndex ||
                            lastReportedSubIdx != resolved.selectedSubtitleStreamIndex

                        if (playStateChanged || jumpedSignificantly || tracksChanged) {
                            lastReportedPlayingState = pState.isPlaying
                            lastReportedSeekPosMs = pState.positionMs
                            lastReportedAudioIdx = resolved.selectedAudioStreamIndex
                            lastReportedSubIdx = resolved.selectedSubtitleStreamIndex
                            val ticks = pState.positionMs * 10_000L
                            updateLocalPlaybackPosition(pState.currentItem.id, ticks, pState.durationMs, completed = false)
                            scope.launch {
                                apiClient.reportPlaybackProgress(
                                    session,
                                    PlaybackProgressRequest(
                                        itemId = pState.currentItem.id,
                                        mediaSourceId = resolved.mediaSource.id,
                                        playSessionId = resolved.playSessionId,
                                        playMethod = resolved.playbackMethod.apiValue,
                                        positionTicks = ticks,
                                        isPaused = !pState.isPlaying,
                                        audioStreamIndex = resolved.selectedAudioStreamIndex,
                                        subtitleStreamIndex = resolved.selectedSubtitleStreamIndex
                                    )
                                )
                            }
                        }
                    }
                } else if (!pState.isActive && lastReportedItemId != null) {
                    val itemId = lastReportedItemId!!
                    val mediaSourceId = lastReportedMediaSourceId ?: ""
                    val playSessionId = lastReportedSessionId
                    val finalPosMs = if (pState.completedNaturally && pState.durationMs > 0L) {
                        pState.durationMs
                    } else {
                        pState.positionMs
                    }
                    val ticks = finalPosMs * 10_000L

                    lastReportedItemId = null
                    lastReportedSessionId = null
                    lastReportedMediaSourceId = null
                    lastReportedPlayingState = null
                    lastReportedSeekPosMs = 0L
                    lastReportedAudioIdx = null
                    lastReportedSubIdx = null
                    progressJob?.cancel()

                    updateLocalPlaybackPosition(itemId, ticks, pState.durationMs, completed = pState.completedNaturally)

                    val shouldAutoPlayNext = pState.completedNaturally &&
                        _uiState.value.playbackSettings.autoPlayNextEpisode &&
                        _uiState.value.nextQueueItem != null &&
                        _uiState.value.stillWatchingPrompt == null

                    val returnItem = if (!shouldAutoPlayNext) {
                        returnToInfoModalItem.also { returnToInfoModalItem = null }
                    } else {
                        null
                    }
                    if (returnItem != null) {
                        // Restore immediately using updated local state to avoid flashing the screen underneath
                        _uiState.update { state ->
                            val fresh = if (returnItem.id == itemId) {
                                state.focusedItem?.takeIf { it.id == itemId }
                                    ?: state.aiAssistantState.recommendations.firstOrNull { it.item.id == itemId }?.item
                                    ?: returnItem
                            } else {
                                returnItem
                            }
                            state.copy(
                                infoModalItem = fresh,
                                isInfoModalLoading = true
                            )
                        }
                    }

                    activeStopReportJob = scope.launch {
                        apiClient.reportPlaybackStopped(
                            session,
                            PlaybackStopRequest(
                                itemId = itemId,
                                mediaSourceId = mediaSourceId,
                                playSessionId = playSessionId,
                                positionTicks = ticks
                            )
                        )
                        if (!shouldAutoPlayNext) {
                            previewLoadedAtMs.clear()
                            loadHome()
                            if (returnItem != null && _uiState.value.infoModalItem?.id == returnItem.id) {
                                openDetailedInfo(returnItem)
                            }
                        }
                    }

                    if (shouldAutoPlayNext) {
                        playNextInQueue(isAutomatic = true)
                    }
                }
            }
        }
    }

    suspend fun flushPlaybackStopForShutdown() {
        val session = _uiState.value.session ?: return
        val pState = playerState.value
        val itemId = lastReportedItemId ?: pState.currentItem?.id
        val mediaSourceId = lastReportedMediaSourceId ?: pState.resolvedPlayback?.mediaSource?.id
        val playSessionId = lastReportedSessionId ?: pState.resolvedPlayback?.playSessionId
        val posMs = pState.positionMs
        playerController.stop()
        if (itemId != null && mediaSourceId != null) {
            lastReportedItemId = null
            lastReportedSessionId = null
            lastReportedMediaSourceId = null
            progressJob?.cancel()
            val ticks = posMs * 10_000L
            updateLocalPlaybackPosition(itemId, ticks, pState.durationMs, completed = false)
            apiClient.reportPlaybackStopped(
                session,
                PlaybackStopRequest(
                    itemId = itemId,
                    mediaSourceId = mediaSourceId,
                    playSessionId = playSessionId,
                    positionTicks = ticks
                )
            )
        }
        activeStopReportJob?.join()
    }

    private fun updateLocalPlaybackPosition(
        itemId: String,
        positionTicks: Long,
        durationMs: Long,
        completed: Boolean
    ) {
        val durationTicks = (durationMs.coerceAtLeast(0L)) * 10_000L
        val pct = if (completed) {
            100.0
        } else if (durationTicks > 0L) {
            ((positionTicks.toDouble() / durationTicks.toDouble()) * 100.0).coerceIn(0.0, 100.0)
        } else {
            null
        }
        val markedPlayed = completed || (pct != null && pct >= 90.0)
        val storedTicks = if (markedPlayed) 0L else positionTicks.coerceAtLeast(0L)

        updateItemInState(itemId) { item ->
            val oldUserData = item.userData ?: EmbyUserData()
            val newPlayed = oldUserData.played || markedPlayed
            item.copy(
                userData = oldUserData.copy(
                    playbackPositionTicks = storedTicks,
                    playedPercentage = pct ?: oldUserData.playedPercentage,
                    played = newPlayed
                )
            )
        }
    }

    private fun currentFocusedItem(state: EmbyAppUiState = _uiState.value): EmbyItem? =
        _backdropItem.value ?: state.focusedItem

    private fun updateItemInState(itemId: String, transform: (EmbyItem) -> EmbyItem) {
        _backdropItem.value = _backdropItem.value?.let { if (it.id == itemId) transform(it) else it }
        _uiState.update { state ->
            fun mapList(list: List<EmbyItem>): List<EmbyItem> =
                list.map { if (it.id == itemId) transform(it) else it }

            val updatedAllLib = mapList(state.allLibraryItems)
            state.copy(
                homeSections = state.homeSections.map { sec -> sec.copy(items = mapList(sec.items)) },
                previewSectionsByLibraryId = state.previewSectionsByLibraryId.mapValues { (_, secs) ->
                    secs.map { sec -> sec.copy(items = mapList(sec.items)) }
                },
                allFavoriteItems = mapList(state.allFavoriteItems),
                favoriteItems = mapList(state.favoriteItems),
                allLibraryItems = updatedAllLib,
                libraryItems = mapList(state.libraryItems),
                seriesSeasons = mapList(state.seriesSeasons),
                seasonEpisodes = mapList(state.seasonEpisodes),
                detailItem = state.detailItem?.let { if (it.id == itemId) transform(it) else it },
                detailSeasons = mapList(state.detailSeasons),
                detailEpisodes = mapList(state.detailEpisodes),
                detailTracks = mapList(state.detailTracks),
                infoModalItem = state.infoModalItem?.let { if (it.id == itemId) transform(it) else it },
                infoModalSeasons = mapList(state.infoModalSeasons),
                infoModalEpisodes = mapList(state.infoModalEpisodes),
                infoModalTracks = mapList(state.infoModalTracks),
                contextMenuItem = state.contextMenuItem?.let { if (it.id == itemId) transform(it) else it },
                pendingStreamSelectionItem = state.pendingStreamSelectionItem?.let { if (it.id == itemId) transform(it) else it },
                focusedItem = state.focusedItem?.let { if (it.id == itemId) transform(it) else it },
                searchResults = mapList(state.searchResults),
                aiAssistantState = state.aiAssistantState.copy(
                    recommendations = state.aiAssistantState.recommendations.map { rec ->
                        if (rec.item.id == itemId) rec.copy(item = transform(rec.item)) else rec
                    }
                )
            )
        }
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                delay(10.seconds)
                val session = _uiState.value.session ?: continue
                val pState = playerState.value
                val itemId = lastReportedItemId ?: continue
                val mediaSourceId = lastReportedMediaSourceId ?: continue
                lastReportedSeekPosMs = pState.positionMs
                val ticks = pState.positionMs * 10_000L
                updateLocalPlaybackPosition(itemId, ticks, pState.durationMs, completed = false)
                apiClient.reportPlaybackProgress(
                    session,
                    PlaybackProgressRequest(
                        itemId = itemId,
                        mediaSourceId = mediaSourceId,
                        playSessionId = lastReportedSessionId,
                        playMethod = lastReportedPlayMethod,
                        positionTicks = ticks,
                        isPaused = !pState.isPlaying,
                        audioStreamIndex = pState.resolvedPlayback?.selectedAudioStreamIndex,
                        subtitleStreamIndex = pState.resolvedPlayback?.selectedSubtitleStreamIndex
                    )
                )
            }
        }
    }

    fun discoverServers() {
        scope.launch {
            _uiState.update { it.copy(isDiscoveringServers = true) }
            val servers = runCatching { discoverLocalEmbyServers() }.getOrDefault(emptyList())
            _uiState.update { it.copy(discoveredServers = servers, isDiscoveringServers = false) }
            val firstServer = servers.firstOrNull()
            if (firstServer != null && _uiState.value.publicUsers.isEmpty()) {
                loadPublicUsers(firstServer.address, silentIfError = true)
            }
        }
    }

    fun loadPublicUsers(
        serverUrl: String,
        silentIfError: Boolean = false,
        remoteServerUrl: String = "",
        remoteAuthHeaderName: String = RemoteAuthHeaderStore.DEFAULT_HEADER_NAME,
        remoteAuthToken: String = ""
    ) {
        val localTrimmed = serverUrl.trim()
        val remoteTrimmed = remoteServerUrl.trim()
        if (localTrimmed.isBlank() && remoteTrimmed.isBlank()) return
        val normalizedLocal = if (localTrimmed.isNotBlank()) apiClient.normalizeServerUrl(localTrimmed) else ""
        val normalizedRemote = if (remoteTrimmed.isNotBlank()) apiClient.normalizeServerUrl(remoteTrimmed) else ""
        val headerName = remoteAuthHeaderName.trim().ifBlank { RemoteAuthHeaderStore.DEFAULT_HEADER_NAME }
        val token = remoteAuthToken.trim()

        scope.launch {
            _uiState.update {
                it.copy(
                    isLoadingPublicUsers = true,
                    loginError = if (silentIfError) it.loginError else null
                )
            }
            var targetUrl = normalizedLocal.ifBlank { normalizedRemote }
            var usedRemote = normalizedLocal.isBlank()
            var infoResult: Result<cz.sferaplay.model.PublicSystemInfo>

            if (normalizedLocal.isNotBlank()) {
                val probeTimeout = if (normalizedRemote.isNotBlank()) 2_000L else null
                infoResult = runCatching {
                    apiClient.testServer(
                        rawUrl = normalizedLocal,
                        remoteAuthHeaderName = headerName,
                        remoteAuthToken = if (normalizedRemote.isBlank()) token else "",
                        timeoutMs = probeTimeout
                    )
                }
                if (infoResult.isFailure && normalizedRemote.isNotBlank()) {
                    targetUrl = normalizedRemote
                    usedRemote = true
                    RemoteAuthHeaderStore.update(normalizedRemote, headerName, token)
                    infoResult = runCatching {
                        apiClient.testServer(
                            rawUrl = normalizedRemote,
                            remoteAuthHeaderName = headerName,
                            remoteAuthToken = token
                        )
                    }
                } else if (normalizedRemote.isBlank()) {
                    RemoteAuthHeaderStore.update(normalizedLocal, headerName, token)
                } else {
                    RemoteAuthHeaderStore.update(normalizedRemote, headerName, token)
                }
            } else {
                RemoteAuthHeaderStore.update(normalizedRemote, headerName, token)
                infoResult = runCatching {
                    apiClient.testServer(
                        rawUrl = normalizedRemote,
                        remoteAuthHeaderName = headerName,
                        remoteAuthToken = token
                    )
                }
            }

            val usersResult = runCatching {
                apiClient.getPublicUsers(
                    rawUrl = targetUrl,
                    remoteAuthHeaderName = headerName,
                    remoteAuthToken = if (usedRemote || normalizedRemote.isBlank()) token else ""
                )
            }

            val info = infoResult.getOrNull()
            val users = usersResult.getOrNull()
            val modeLabel = if (usedRemote) "vzdálená adresa" else "LAN"

            if (users != null || info != null) {
                _uiState.update { state ->
                    state.copy(
                        isLoadingPublicUsers = false,
                        publicUsers = users ?: state.publicUsers,
                        publicUsersServerUrl = targetUrl,
                        hasLoadedPublicUsers = users != null,
                        serverTestInfo = info?.let {
                            "Nalezen server: ${it.serverName} (${it.detectedServerKind().displayName} ${it.version}, $modeLabel)"
                        } ?: state.serverTestInfo
                    )
                }
            } else {
                val err = usersResult.exceptionOrNull() ?: infoResult.exceptionOrNull()
                _uiState.update { state ->
                    state.copy(
                        isLoadingPublicUsers = false,
                        hasLoadedPublicUsers = false,
                        loginError = if (silentIfError) {
                            state.loginError
                        } else {
                            "Nepodařilo se načíst uživatele ze serveru: ${err?.message ?: err}"
                        }
                    )
                }
            }
        }
    }

    fun testServer(
        url: String,
        remoteServerUrl: String = "",
        remoteAuthHeaderName: String = RemoteAuthHeaderStore.DEFAULT_HEADER_NAME,
        remoteAuthToken: String = ""
    ) {
        loadPublicUsers(
            serverUrl = url,
            silentIfError = false,
            remoteServerUrl = remoteServerUrl,
            remoteAuthHeaderName = remoteAuthHeaderName,
            remoteAuthToken = remoteAuthToken
        )
    }

    fun login(
        serverUrl: String,
        username: String,
        password: String,
        remoteServerUrl: String = "",
        remoteAuthHeaderName: String = RemoteAuthHeaderStore.DEFAULT_HEADER_NAME,
        remoteAuthToken: String = ""
    ) {
        val localTrimmed = serverUrl.trim()
        val remoteTrimmed = remoteServerUrl.trim()
        if ((localTrimmed.isBlank() && remoteTrimmed.isBlank()) || username.isBlank()) {
            _uiState.update { it.copy(loginError = "Zadej adresu serveru a vyber nebo zadej uživatele.") }
            return
        }
        val normalizedLocal = if (localTrimmed.isNotBlank()) apiClient.normalizeServerUrl(localTrimmed) else ""
        val normalizedRemote = if (remoteTrimmed.isNotBlank()) apiClient.normalizeServerUrl(remoteTrimmed) else ""
        val headerName = remoteAuthHeaderName.trim().ifBlank { RemoteAuthHeaderStore.DEFAULT_HEADER_NAME }
        val token = remoteAuthToken.trim()

        scope.launch {
            _uiState.update { it.copy(isLoggingIn = true, loginError = null) }
            runCatching {
                var targetUrl = normalizedLocal.ifBlank { normalizedRemote }
                var useRemote = normalizedLocal.isBlank()
                if (normalizedLocal.isNotBlank() && normalizedRemote.isNotBlank()) {
                    val localOk = runCatching {
                        apiClient.testServer(rawUrl = normalizedLocal, timeoutMs = 2_000L)
                    }.isSuccess
                    if (!localOk) {
                        targetUrl = normalizedRemote
                        useRemote = true
                    }
                }
                val session = apiClient.authenticate(
                    rawUrl = targetUrl,
                    username = username,
                    password = password,
                    localServerUrl = normalizedLocal,
                    remoteServerUrl = normalizedRemote,
                    remoteAuthHeaderName = headerName,
                    remoteAuthToken = token,
                    isUsingRemoteUrl = useRemote
                )
                activateSession(session)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoggingIn = false,
                        loginError = "Přihlášení selhalo: ${err.message ?: err}"
                    )
                }
            }
        }
    }

    private suspend fun resolveBestEndpointForSession(session: ServerSession): ServerSession {
        val local = session.effectiveLocalUrl()
        val remote = session.remoteServerUrl.trim().trimEnd('/')
        if (local.isBlank() || remote.isBlank()) return session
        val localReachable = runCatching {
            apiClient.testServer(rawUrl = local, timeoutMs = 2_000L)
        }.isSuccess
        if (localReachable) {
            return session.copy(
                serverUrl = local,
                localServerUrl = local,
                remoteServerUrl = remote,
                isUsingRemoteUrl = false
            )
        }
        val remoteReachable = runCatching {
            apiClient.testServer(
                rawUrl = remote,
                remoteAuthHeaderName = session.remoteAuthHeaderName,
                remoteAuthToken = session.remoteAuthToken,
                timeoutMs = 5_000L
            )
        }.isSuccess
        return if (remoteReachable) {
            session.copy(
                serverUrl = remote,
                localServerUrl = local,
                remoteServerUrl = remote,
                isUsingRemoteUrl = true
            )
        } else {
            session
        }
    }

    fun requestParentalPin(title: String, onUnlocked: () -> Unit) {
        val pin = _uiState.value.playbackSettings.parentalPin
        if (pin.isBlank()) {
            onUnlocked()
            return
        }
        pendingPinAction = onUnlocked
        _uiState.update { it.copy(pendingPinPromptTitle = title, pinError = null) }
    }

    fun submitParentalPin(enteredPin: String) {
        val expected = _uiState.value.playbackSettings.parentalPin
        if (enteredPin == expected) {
            val action = pendingPinAction
            pendingPinAction = null
            _uiState.update { it.copy(pendingPinPromptTitle = null, pinError = null) }
            action?.invoke()
        } else {
            _uiState.update { it.copy(pinError = "Nesprávný PIN kód") }
        }
    }

    fun dismissParentalPin() {
        pendingPinAction = null
        _uiState.update { it.copy(pendingPinPromptTitle = null, pinError = null) }
    }

    fun updateConnectionConfig(
        localServerUrl: String,
        remoteServerUrl: String,
        remoteAuthHeaderName: String,
        remoteAuthToken: String
    ) {
        val current = _uiState.value.session ?: return
        val normalizedLocal = localServerUrl.trim().takeIf { it.isNotBlank() }?.let(apiClient::normalizeServerUrl).orEmpty()
        val normalizedRemote = remoteServerUrl.trim().takeIf { it.isNotBlank() }?.let(apiClient::normalizeServerUrl).orEmpty()
        val headerName = remoteAuthHeaderName.trim().ifBlank { RemoteAuthHeaderStore.DEFAULT_HEADER_NAME }
        val token = remoteAuthToken.trim()
        val useRemote = when {
            normalizedLocal.isBlank() && normalizedRemote.isNotBlank() -> true
            normalizedRemote.isBlank() -> false
            else -> current.isUsingRemoteUrl
        }
        val activeUrl = if (useRemote) normalizedRemote.ifBlank { current.serverUrl } else normalizedLocal.ifBlank { current.serverUrl }
        val updated = current.copy(
            serverUrl = activeUrl,
            localServerUrl = normalizedLocal,
            remoteServerUrl = normalizedRemote,
            remoteAuthHeaderName = headerName,
            remoteAuthToken = token,
            isUsingRemoteUrl = useRemote
        )
        scope.launch {
            RemoteAuthHeaderStore.updateForSession(updated)
            storage.saveSession(updated)
            val saved = (listOf(updated) + _uiState.value.savedSessions.filterNot { it.profileKey() == updated.profileKey() }).take(6)
            storage.saveSavedSessions(saved)
            _uiState.update {
                it.copy(
                    session = updated,
                    savedSessions = saved,
                    connectionTestStatus = "Nastavení připojení uloženo."
                )
            }
        }
    }

    fun switchConnectionEndpoint(useRemote: Boolean) {
        val current = _uiState.value.session ?: return
        val targetUrl = if (useRemote) current.remoteServerUrl.trim().trimEnd('/') else current.effectiveLocalUrl()
        if (targetUrl.isBlank()) {
            _uiState.update {
                it.copy(
                    connectionTestStatus = if (useRemote) {
                        "Chyba: Vzdálená adresa není nastavena."
                    } else {
                        "Chyba: Lokální LAN adresa není nastavena."
                    }
                )
            }
            return
        }
        scope.launch {
            _uiState.update { it.copy(isTestingConnection = true, connectionTestStatus = null) }
            val probe = runCatching {
                apiClient.testServer(
                    rawUrl = targetUrl,
                    remoteAuthHeaderName = current.remoteAuthHeaderName,
                    remoteAuthToken = if (useRemote) current.remoteAuthToken else "",
                    timeoutMs = 5_000L
                )
            }
            probe.onSuccess { info ->
                val updated = current.copy(
                    serverUrl = targetUrl,
                    isUsingRemoteUrl = useRemote,
                    serverKind = info.detectedServerKind()
                )
                RemoteAuthHeaderStore.updateForSession(updated)
                storage.saveSession(updated)
                val saved = (listOf(updated) + _uiState.value.savedSessions.filterNot { it.profileKey() == updated.profileKey() }).take(6)
                storage.saveSavedSessions(saved)
                val mode = if (useRemote) "Vzdálená" else "LAN"
                _uiState.update {
                    it.copy(
                        isTestingConnection = false,
                        session = updated,
                        savedSessions = saved,
                        connectionTestStatus = "Přepnuto na $mode (${info.serverName})"
                    )
                }
                loadHome()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isTestingConnection = false,
                        connectionTestStatus = "Chyba připojení: ${err.message ?: err}"
                    )
                }
            }
        }
    }

    fun testRemoteConnection(
        remoteServerUrl: String,
        remoteAuthHeaderName: String,
        remoteAuthToken: String
    ) {
        val trimmed = remoteServerUrl.trim()
        if (trimmed.isBlank()) {
            _uiState.update { it.copy(connectionTestStatus = "Chyba: Zadej vzdálenou adresu.") }
            return
        }
        val normalized = apiClient.normalizeServerUrl(trimmed)
        val headerName = remoteAuthHeaderName.trim().ifBlank { RemoteAuthHeaderStore.DEFAULT_HEADER_NAME }
        val token = remoteAuthToken.trim()
        scope.launch {
            _uiState.update { it.copy(isTestingConnection = true, connectionTestStatus = null) }
            runCatching {
                apiClient.testServer(
                    rawUrl = normalized,
                    remoteAuthHeaderName = headerName,
                    remoteAuthToken = token,
                    timeoutMs = 6_000L
                )
            }.onSuccess { info ->
                _uiState.update {
                    it.copy(
                        isTestingConnection = false,
                        connectionTestStatus = "OK: ${info.serverName} (${info.detectedServerKind().displayName} ${info.version})"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isTestingConnection = false,
                        connectionTestStatus = "Chyba: ${err.message ?: err}"
                    )
                }
            }
        }
    }

    fun switchSession(session: ServerSession) {
        requestParentalPin("Zadej rodičovský PIN pro přepnutí profilu") {
            scope.launch {
                _uiState.update { it.copy(isLoggingIn = true, loginError = null) }
                runCatching {
                    val resolved = resolveBestEndpointForSession(session)
                    activateSession(resolved)
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoggingIn = false,
                            loginError = "Obnovení profilu selhalo: ${err.message ?: err}"
                        )
                    }
                }
            }
        }
    }

    fun resolveSessionForItem(item: EmbyItem): ServerSession {
        val current = _uiState.value.session
        val origin = multiServerOriginByItemId[item.id]
        return origin ?: current ?: error("No active session")
    }

    fun multiServerBadgeForItem(item: EmbyItem): String? =
        _uiState.value.multiServerBadgeByItemId[item.id]

    fun openAddServerDialog() {
        _uiState.update { it.copy(showAddServerModal = true, loginError = null, serverTestInfo = null) }
        discoverServers()
    }

    fun dismissAddServerDialog() {
        _uiState.update { it.copy(showAddServerModal = false, loginError = null, serverTestInfo = null) }
    }

    fun renameSavedSession(target: ServerSession, newName: String) {
        val clean = newName.trim()
        scope.launch {
            val key = target.profileKey()
            val updatedList = _uiState.value.savedSessions.map { s ->
                if (s.profileKey() == key) s.copy(displayName = clean) else s
            }
            val updatedActive = _uiState.value.session?.let { cur ->
                if (cur.profileKey() == key) cur.copy(displayName = clean) else cur
            }
            storage.saveSavedSessions(updatedList)
            if (updatedActive != null && updatedActive.profileKey() == key) {
                storage.saveSession(updatedActive)
            }
            _uiState.update { it.copy(savedSessions = updatedList, session = updatedActive) }
        }
    }

    fun setDefaultSavedSession(target: ServerSession) {
        scope.launch {
            val key = target.profileKey()
            val updatedList = _uiState.value.savedSessions.map { s ->
                s.copy(isDefault = s.profileKey() == key)
            }
            val updatedActive = _uiState.value.session?.let { cur ->
                cur.copy(isDefault = cur.profileKey() == key)
            }
            storage.saveSavedSessions(updatedList)
            if (updatedActive != null) {
                storage.saveSession(updatedActive)
            }
            _uiState.update { it.copy(savedSessions = updatedList, session = updatedActive) }
        }
    }

    fun refreshServerStatuses() {
        val allSessions = buildList {
            _uiState.value.session?.let(::add)
            addAll(_uiState.value.savedSessions)
        }.distinctBy { it.profileKey() }
        if (allSessions.isEmpty()) return

        _uiState.update { state ->
            val checking = state.serverStatuses.toMutableMap()
            allSessions.forEach { s ->
                val prev = checking[s.profileKey()] ?: ServerStatus()
                checking[s.profileKey()] = prev.copy(isChecking = true)
            }
            state.copy(serverStatuses = checking)
        }

        scope.launch {
            val results = coroutineScope {
                allSessions.map { s ->
                    async {
                        val key = s.profileKey()
                        val startMs = Clock.System.now().toEpochMilliseconds()
                        val ok = runCatching {
                            apiClient.testServer(
                                rawUrl = s.serverUrl,
                                remoteAuthHeaderName = s.remoteAuthHeaderName,
                                remoteAuthToken = if (s.shouldAttachRemoteToken()) s.remoteAuthToken else "",
                                timeoutMs = 2_500L
                            )
                        }.isSuccess
                        val elapsed = (Clock.System.now().toEpochMilliseconds() - startMs).coerceAtLeast(1L)
                        key to ServerStatus(
                            isOnline = ok,
                            latencyMs = if (ok) elapsed else null,
                            isChecking = false
                        )
                    }
                }.awaitAll()
            }
            _uiState.update { state ->
                state.copy(serverStatuses = state.serverStatuses + results.toMap())
            }
        }
    }

    fun setMultiServerModeEnabled(enabled: Boolean) {
        val updated = _uiState.value.playbackSettings.copy(multiServerModeEnabled = enabled)
        updatePlaybackSettings(updated)
        if (!enabled) {
            multiServerOriginByItemId.clear()
            _uiState.update { it.copy(multiServerBadgeByItemId = emptyMap()) }
        }
        if (_uiState.value.session != null) {
            loadHome()
        }
    }

    private fun switchSessionAndAct(target: ServerSession, onReady: () -> Unit) {
        scope.launch {
            val resolved = runCatching { resolveBestEndpointForSession(target) }.getOrDefault(target)
            RemoteAuthHeaderStore.updateForSession(resolved)
            storage.saveSession(resolved)
            serverAdmin.reset()
            _uiState.update { it.copy(session = resolved, isServerAdmin = false) }
            refreshAdminStatus(resolved)
            onReady()
        }
    }

    fun removeSavedSession(session: ServerSession) {
        scope.launch {
            val updated = _uiState.value.savedSessions.filterNot {
                it.profileKey() == session.profileKey()
            }
            storage.saveSavedSessions(updated)
            _uiState.update { it.copy(savedSessions = updated) }
        }
    }

    private suspend fun activateSession(session: ServerSession) {
        val existingMeta = _uiState.value.savedSessions.firstOrNull { it.profileKey() == session.profileKey() }
        val mergedSession = session.copy(
            displayName = session.displayName.ifBlank { existingMeta?.displayName.orEmpty() },
            isDefault = session.isDefault || (existingMeta?.isDefault == true)
        )
        RemoteAuthHeaderStore.updateForSession(mergedSession)
        storage.saveSession(mergedSession)
        serverAdmin.reset()
        lastSelectedItemIdByRouteKey.clear()
        lastHomeFocusByKey.clear()
        lastDetailEpisodeIdBySeriesId.clear()
        multiServerOriginByItemId.clear()
        val updatedSaved = (listOf(mergedSession) + _uiState.value.savedSessions.filterNot { it.profileKey() == mergedSession.profileKey() })
            .take(12)
        storage.saveSavedSessions(updatedSaved)
        _uiState.update {
            it.copy(
                isLoggingIn = false,
                showAddServerModal = false,
                session = mergedSession,
                savedSessions = updatedSaved,
                multiServerBadgeByItemId = emptyMap(),
                isServerAdmin = false,
                currentRoute = AppRoute.Home,
                backStack = emptyList()
            )
        }
        refreshAdminStatus(mergedSession)
        loadHome()
    }

    private fun refreshAdminStatus(session: ServerSession) {
        scope.launch {
            val policy = runCatching {
                apiClient.getUserById(session, session.userId).policy
            }.getOrNull()
            if (_uiState.value.session?.profileKey() == session.profileKey() && policy != null) {
                _uiState.update {
                    it.copy(
                        isServerAdmin = policy.isAdministrator,
                        serverVideoTranscodingAllowed = policy.enableVideoPlaybackTranscoding
                    )
                }
            }
        }
    }

    fun openServerAdmin() {
        if (!_uiState.value.isServerAdmin) return
        requestParentalPin("Zadej rodičovský PIN pro správu serveru") {
            navigateTo(AppRoute.ServerAdmin)
        }
    }

    fun logout() {
        requestParentalPin("Zadej rodičovský PIN pro odhlášení") {
            scope.launch {
                playerController.stop()
                webSocketJob?.cancel()
                webSocketJob = null
                lastWebSocketSessionKey = null
                serverMessageQueue.clear()
                RemoteAuthHeaderStore.clear()
                storage.saveSession(null)
                pendingDeepLink = null
                lastSelectedItemIdByRouteKey.clear()
                lastHomeFocusByKey.clear()
                lastDetailEpisodeIdBySeriesId.clear()
                serverAdmin.reset()
                onLoggedOut?.invoke()
                _uiState.update {
                    EmbyAppUiState(
                        isBootstrapping = false,
                        session = null,
                        savedSessions = it.savedSessions,
                        audioSettings = it.audioSettings,
                        playbackSettings = it.playbackSettings,
                        aiSettings = it.aiSettings,
                        cacheStats = it.cacheStats,
                        voiceSearchSupported = voiceSearchController.isSupported
                    )
                }
                discoverServers()
            }
        }
    }

    private fun homeCacheKey(session: ServerSession): String =
        "${session.serverUrl}|${session.userId}|home"

    private fun previewCacheKey(session: ServerSession, previewId: String): String =
        "${session.serverUrl}|${session.userId}|preview|$previewId"

    private fun libraryCacheKey(session: ServerSession, libraryId: String): String =
        "${session.serverUrl}|${session.userId}|lib|$libraryId"

    private fun seriesCacheKey(session: ServerSession, seriesId: String): String =
        "${session.serverUrl}|${session.userId}|series|$seriesId"

    private fun isPreviewFresh(previewId: String, nowMs: Long = Clock.System.now().toEpochMilliseconds()): Boolean {
        val loadedAt = previewLoadedAtMs[previewId] ?: return false
        return (nowMs - loadedAt) < PREVIEW_CACHE_TTL_MS
    }

    private suspend fun persistPreviewSections(session: ServerSession, previewId: String, sections: List<HomeSection>) {
        if (sections.isEmpty()) return
        val nowMs = Clock.System.now().toEpochMilliseconds()
        previewLoadedAtMs[previewId] = nowMs
        cacheStorage.savePreview(
            previewCacheKey(session, previewId),
            CachedPreviewData(
                savedAtEpochMs = nowMs,
                sections = sections.map { CachedHomeSection(it.id, it.title, it.items, it.isLandscape) }
            )
        )
    }

    private var hasAttemptedEndpointFailover = false

    fun loadHome() {
        val session = _uiState.value.session ?: return
        val cacheKey = homeCacheKey(session)
        scope.launch {
            // Instant display from disk cache if available
            if (_uiState.value.homeSections.isEmpty()) {
                val cached = cacheStorage.loadHome(cacheKey)
                if (cached != null) {
                    val sections = cached.sections.map {
                        HomeSection(it.id, it.title, it.items, it.isLandscape)
                    }
                    _uiState.update { state ->
                        state.copy(
                            libraries = cached.libraries,
                            homeSections = sections,
                            focusedItem = state.focusedItem ?: sections.firstOrNull()?.items?.firstOrNull()
                        )
                    }
                }
            }

            _uiState.update { it.copy(isHomeLoading = _uiState.value.homeSections.isEmpty(), errorBanner = null) }
            runCatching {
                val libs = apiClient.getLibraries(session)
                val resume = runCatching { apiClient.getResumeItems(session) }.getOrDefault(emptyList())
                val nextUp = runCatching { apiClient.getNextUp(session) }.getOrDefault(emptyList())
                val playlists = runCatching { apiClient.getPlaylists(session) }.getOrDefault(emptyList())

                val sections = buildList {
                    if (resume.isNotEmpty()) {
                        add(HomeSection("resume", "Rozkoukané", resume, isLandscape = true))
                    }
                    if (nextUp.isNotEmpty()) {
                        add(HomeSection("nextup", "Další epizody (Next Up)", nextUp, isLandscape = true))
                    }
                    if (playlists.isNotEmpty()) {
                        add(HomeSection("playlists", "Playlisty", playlists, isLandscape = false))
                    }
                    libs.filter { it.collectionType in setOf("movies", "tvshows", "music", null) }
                        .take(5)
                        .forEach { lib ->
                            val latest = runCatching { apiClient.getLatestItems(session, lib.id) }.getOrDefault(emptyList())
                            if (latest.isNotEmpty()) {
                                add(
                                    HomeSection(
                                        id = "latest-${lib.id}",
                                        title = "Nedávno přidané: ${lib.name}",
                                        items = latest,
                                        isLandscape = true
                                    )
                                )
                            }
                        }
                }
                val otherSessions = if (_uiState.value.playbackSettings.multiServerModeEnabled) {
                    _uiState.value.savedSessions.filter { it.profileKey() != session.profileKey() }
                } else {
                    emptyList()
                }
                val newOrigins = mutableMapOf<String, ServerSession>()
                val newBadges = mutableMapOf<String, String>()
                val extraSections = if (otherSessions.isNotEmpty()) {
                    coroutineScope {
                        otherSessions.map { other ->
                            async {
                                withTimeoutOrNull(4_000L) {
                                    runCatching {
                                        val otherLabel = other.effectiveLabel()
                                        val otherResume = runCatching { apiClient.getResumeItems(other) }.getOrDefault(emptyList())
                                        val otherLibs = runCatching { apiClient.getLibraries(other) }.getOrDefault(emptyList())
                                        val otherLatest = otherLibs
                                            .filter { it.collectionType in setOf("movies", "tvshows", null) }
                                            .take(2)
                                            .flatMap { lib ->
                                                runCatching { apiClient.getLatestItems(other, lib.id) }.getOrDefault(emptyList())
                                            }
                                            .distinctBy { it.id }
                                            .take(20)
                                        Triple(other, otherLabel, otherResume to otherLatest)
                                    }.getOrNull()
                                }
                            }
                        }.awaitAll().filterNotNull()
                    }.flatMap { (other, otherLabel, pair) ->
                        val (otherResume, otherLatest) = pair
                        (otherResume + otherLatest).forEach { item ->
                            newOrigins[item.id] = other
                            newBadges[item.id] = otherLabel
                        }
                        buildList {
                            if (otherResume.isNotEmpty()) {
                                add(
                                    HomeSection(
                                        id = "ms-${other.profileKey()}-resume",
                                        title = "$otherLabel • Rozkoukané",
                                        items = otherResume,
                                        isLandscape = true,
                                        serverLabel = otherLabel
                                    )
                                )
                            }
                            if (otherLatest.isNotEmpty()) {
                                add(
                                    HomeSection(
                                        id = "ms-${other.profileKey()}-latest",
                                        title = "$otherLabel • Nedávno přidané",
                                        items = otherLatest,
                                        isLandscape = true,
                                        serverLabel = otherLabel
                                    )
                                )
                            }
                        }
                    }
                } else {
                    emptyList()
                }
                val combinedSections = sections + extraSections
                multiServerOriginByItemId.clear()
                multiServerOriginByItemId.putAll(newOrigins)
                cacheStorage.saveHome(
                    cacheKey,
                    CachedHomeData(
                        savedAtEpochMs = Clock.System.now().toEpochMilliseconds(),
                        libraries = libs,
                        sections = sections.map { CachedHomeSection(it.id, it.title, it.items, it.isLandscape) }
                    )
                )
                val stats = cacheStorage.getCacheStats()
                Triple(libs, combinedSections to newBadges, stats)
            }.onSuccess { (libs, secAndBadges, stats) ->
                val (sections, newBadges) = secAndBadges
                hasAttemptedEndpointFailover = false
                val initialFocus = sections.firstOrNull()?.items?.firstOrNull()
                _uiState.update { state ->
                    state.copy(
                        libraries = libs,
                        homeSections = sections,
                        multiServerBadgeByItemId = state.multiServerBadgeByItemId + newBadges,
                        isHomeLoading = false,
                        cacheStats = stats,
                        focusedItem = state.focusedItem ?: initialFocus
                    )
                }
                onHomeDataUpdated?.invoke(session, libs, sections)
                refreshAdminStatus(session)
            }.onFailure { err ->
                // Automatic LAN <-> Remote failover on connection failure (e.g., Wi-Fi -> mobile data)
                val hasBoth = session.effectiveLocalUrl().isNotBlank() && session.hasRemoteServer()
                if (hasBoth && !hasAttemptedEndpointFailover) {
                    hasAttemptedEndpointFailover = true
                    val tryRemote = !session.isUsingRemoteUrl
                    val altUrl = if (tryRemote) session.remoteServerUrl.trim().trimEnd('/') else session.effectiveLocalUrl()
                    val altOk = runCatching {
                        apiClient.testServer(
                            rawUrl = altUrl,
                            remoteAuthHeaderName = session.remoteAuthHeaderName,
                            remoteAuthToken = if (tryRemote) session.remoteAuthToken else "",
                            timeoutMs = 3_500L
                        )
                    }.isSuccess
                    if (altOk) {
                        val switched = session.copy(serverUrl = altUrl, isUsingRemoteUrl = tryRemote)
                        RemoteAuthHeaderStore.updateForSession(switched)
                        storage.saveSession(switched)
                        _uiState.update { it.copy(session = switched, isHomeLoading = false) }
                        loadHome()
                        return@launch
                    }
                }
                _uiState.update { state ->
                    state.copy(
                        isHomeLoading = false,
                        errorBanner = if (state.homeSections.isEmpty()) {
                            "Chyba při načítání domovské obrazovky: ${err.message}"
                        } else {
                            state.errorBanner
                        }
                    )
                }
            }
        }
    }

    fun loadLibraryPreview(
        libraryId: String,
        title: String,
        collectionType: String?,
        forceRefresh: Boolean = false
    ) {
        val session = _uiState.value.session ?: return
        val hasMemory = !_uiState.value.previewSectionsByLibraryId[libraryId].isNullOrEmpty()
        if (!forceRefresh && hasMemory && isPreviewFresh(libraryId)) return

        previewLoadJob?.cancel()
        previewLoadJob = scope.launch {
            val cacheKey = previewCacheKey(session, libraryId)
            var hasDisplayedData = hasMemory

            // Instant display from disk cache on cold start / first hover
            if (!hasDisplayedData) {
                val cached = cacheStorage.loadPreview(cacheKey)
                if (cached != null && cached.sections.isNotEmpty()) {
                    val isMoviesPreview = collectionType.equals("movies", ignoreCase = true)
                    val cachedSections = cached.sections.mapNotNull { sec ->
                        val items = if (isMoviesPreview) {
                            sec.items.filterNot { it.type.equals("BoxSet", ignoreCase = true) }
                        } else {
                            sec.items
                        }
                        if (items.isEmpty()) null else HomeSection(sec.id, sec.title, items, sec.isLandscape)
                    }
                    if (cachedSections.isNotEmpty()) {
                        hasDisplayedData = true
                        _uiState.update { state ->
                            state.copy(
                                previewSectionsByLibraryId = state.previewSectionsByLibraryId + (libraryId to cachedSections),
                                loadingPreviewLibraryId = if (state.loadingPreviewLibraryId == libraryId) null else state.loadingPreviewLibraryId
                            )
                        }
                        val ageMs = Clock.System.now().toEpochMilliseconds() - cached.savedAtEpochMs
                        if (!forceRefresh && ageMs < PREVIEW_CACHE_TTL_MS) {
                            previewLoadedAtMs[libraryId] = cached.savedAtEpochMs
                            return@launch
                        }
                    }
                }
            }

            if (!hasDisplayedData) {
                _uiState.update { it.copy(loadingPreviewLibraryId = libraryId) }
            }

            val currentState = _uiState.value
            // If this library is already in memory, build preview sections on background dispatcher without touching full-library JSON
            if (!forceRefresh && currentState.activeLibraryId == libraryId && currentState.allLibraryItems.isNotEmpty()) {
                val quickSections = withContext(Dispatchers.Default) {
                    buildLibraryPreviewSectionsFromItems(
                        libraryId = libraryId,
                        title = title,
                        collectionType = collectionType,
                        items = currentState.allLibraryItems,
                        homeSections = currentState.homeSections
                    )
                }
                if (quickSections.isNotEmpty()) {
                    persistPreviewSections(session, libraryId, quickSections)
                    val stats = cacheStorage.getCacheStats()
                    _uiState.update { state ->
                        state.copy(
                            previewSectionsByLibraryId = state.previewSectionsByLibraryId + (libraryId to quickSections),
                            cacheStats = stats,
                            loadingPreviewLibraryId = if (state.loadingPreviewLibraryId == libraryId) null else state.loadingPreviewLibraryId
                        )
                    }
                    return@launch
                }
            }

            // Fast parallel Emby queries (12 items max) so sidebar hovering never parses full-library JSON caches
            val itemTypes = when (collectionType?.lowercase()) {
                "movies" -> "Movie"
                "tvshows" -> "Series"
                "music" -> "MusicAlbum"
                else -> null
            }
            val cachedLatestFromHome = currentState.homeSections
                .firstOrNull { it.id == "latest-$libraryId" }
                ?.items
                .orEmpty()
                .take(12)

            val cTypeLower = collectionType?.lowercase()
            val (latest, topRated, resumeItems) = coroutineScope {
                val latestDeferred = async {
                    if (!forceRefresh && cachedLatestFromHome.isNotEmpty()) {
                        cachedLatestFromHome
                    } else {
                        runCatching { apiClient.getLatestItems(session, libraryId, limit = 12) }.getOrDefault(emptyList())
                    }
                }
                val topRatedDeferred = async {
                    if (cTypeLower in setOf("movies", "tvshows", "music")) {
                        runCatching {
                            apiClient.getItems(
                                session = session,
                                parentId = libraryId,
                                includeItemTypes = itemTypes,
                                sortBy = if (collectionType.equals("music", ignoreCase = true)) "DateCreated" else "CommunityRating,SortName",
                                sortOrder = "Descending",
                                limit = 12
                            ).items
                        }.getOrDefault(emptyList())
                    } else {
                        emptyList()
                    }
                }
                val resumeDeferred = async {
                    if (cTypeLower in setOf("music", "boxsets", "playlists")) {
                        emptyList()
                    } else {
                        runCatching { apiClient.getResumeItems(session, limit = 14, parentId = libraryId) }.getOrDefault(emptyList())
                    }
                }
                Triple(latestDeferred.await(), topRatedDeferred.await(), resumeDeferred.await())
            }

            val alphaOrDefault = if (latest.isEmpty() && topRated.isEmpty() && resumeItems.isEmpty()) {
                runCatching {
                    apiClient.getItems(
                        session = session,
                        parentId = libraryId,
                        includeItemTypes = itemTypes,
                        sortBy = "SortName",
                        sortOrder = "Ascending",
                        limit = 14,
                        recursive = cTypeLower != "boxsets"
                    ).items
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }

            val built = withContext(Dispatchers.Default) {
                buildLibraryPreviewSectionsFromRemote(
                    libraryId = libraryId,
                    title = title,
                    collectionType = collectionType,
                    resumeItems = resumeItems,
                    latest = latest,
                    topRated = topRated,
                    fallbackItems = alphaOrDefault,
                    homeSections = _uiState.value.homeSections
                )
            }

            if (built.isNotEmpty()) {
                persistPreviewSections(session, libraryId, built)
                val stats = cacheStorage.getCacheStats()
                _uiState.update { state ->
                    state.copy(
                        previewSectionsByLibraryId = state.previewSectionsByLibraryId + (libraryId to built),
                        cacheStats = stats,
                        loadingPreviewLibraryId = if (state.loadingPreviewLibraryId == libraryId) null else state.loadingPreviewLibraryId
                    )
                }
            } else {
                _uiState.update { state ->
                    state.copy(
                        loadingPreviewLibraryId = if (state.loadingPreviewLibraryId == libraryId) null else state.loadingPreviewLibraryId
                    )
                }
            }
        }
    }

    fun loadFavoritesPreview(forceRefresh: Boolean = false) {
        val session = _uiState.value.session ?: return
        val hasMemory = !_uiState.value.previewSectionsByLibraryId[FAVORITES_PREVIEW_ID].isNullOrEmpty()
        if (!forceRefresh && hasMemory && isPreviewFresh(FAVORITES_PREVIEW_ID)) return

        previewLoadJob?.cancel()
        previewLoadJob = scope.launch {
            val cacheKey = previewCacheKey(session, FAVORITES_PREVIEW_ID)
            var hasDisplayedData = hasMemory

            if (!hasDisplayedData) {
                val cached = cacheStorage.loadPreview(cacheKey)
                if (cached != null && cached.sections.isNotEmpty()) {
                    val cachedSections = cached.sections.map {
                        HomeSection(it.id, it.title, it.items, it.isLandscape)
                    }
                    hasDisplayedData = true
                    _uiState.update { state ->
                        state.copy(
                            previewSectionsByLibraryId = state.previewSectionsByLibraryId + (FAVORITES_PREVIEW_ID to cachedSections),
                            loadingPreviewLibraryId = if (state.loadingPreviewLibraryId == FAVORITES_PREVIEW_ID) null else state.loadingPreviewLibraryId
                        )
                    }
                    val ageMs = Clock.System.now().toEpochMilliseconds() - cached.savedAtEpochMs
                    if (!forceRefresh && ageMs < PREVIEW_CACHE_TTL_MS) {
                        previewLoadedAtMs[FAVORITES_PREVIEW_ID] = cached.savedAtEpochMs
                        return@launch
                    }
                }
            }

            if (!hasDisplayedData) {
                _uiState.update { it.copy(loadingPreviewLibraryId = FAVORITES_PREVIEW_ID) }
            }

            val existingFavs = _uiState.value.allFavoriteItems
            val items = if (!forceRefresh && existingFavs.isNotEmpty()) {
                existingFavs
            } else {
                runCatching {
                    apiClient.getItems(
                        session = session,
                        includeItemTypes = "Movie,Series,Episode,BoxSet,MusicAlbum,Audio",
                        isFavorite = true,
                        sortBy = "DateCreated,SortName",
                        sortOrder = "Descending",
                        limit = 40
                    ).items
                }.getOrDefault(emptyList())
            }

            val built = withContext(Dispatchers.Default) {
                buildFavoritesPreviewSections(items)
            }
            if (built.isNotEmpty()) {
                persistPreviewSections(session, FAVORITES_PREVIEW_ID, built)
                val stats = cacheStorage.getCacheStats()
                _uiState.update { state ->
                    state.copy(
                        previewSectionsByLibraryId = state.previewSectionsByLibraryId + (FAVORITES_PREVIEW_ID to built),
                        cacheStats = stats,
                        loadingPreviewLibraryId = if (state.loadingPreviewLibraryId == FAVORITES_PREVIEW_ID) null else state.loadingPreviewLibraryId
                    )
                }
            } else {
                _uiState.update { state ->
                    state.copy(
                        loadingPreviewLibraryId = if (state.loadingPreviewLibraryId == FAVORITES_PREVIEW_ID) null else state.loadingPreviewLibraryId
                    )
                }
            }
        }
    }

    fun loadFavoritesLibrary() {
        val session = _uiState.value.session ?: return
        favoritesLoadJob?.cancel()
        _uiState.update { state ->
            state.copy(
                isFavoritesLoading = state.allFavoriteItems.isEmpty(),
                errorBanner = null,
                focusedItem = state.favoriteItems.firstOrNull() ?: state.focusedItem
            )
        }
        favoritesLoadJob = scope.launch {
            runCatching {
                apiClient.getItems(
                    session = session,
                    includeItemTypes = "Movie,Series,Episode,BoxSet,MusicAlbum,Audio",
                    isFavorite = true,
                    sortBy = "SortName",
                    sortOrder = "Ascending",
                    limit = 500
                ).items
            }.onSuccess { rawFavs ->
                val cur = _uiState.value
                val (filtered, previewSections) = withContext(Dispatchers.Default) {
                    val sorted = applyLibrarySortAndFilter(
                        items = rawFavs,
                        sortBy = cur.librarySortBy,
                        onlyFavorites = false,
                        onlyUnwatched = cur.libraryOnlyUnwatched,
                        textFilter = cur.libraryTextFilter
                    )
                    sorted to buildFavoritesPreviewSections(rawFavs)
                }
                _uiState.update { state ->
                    state.copy(
                        allFavoriteItems = rawFavs,
                        favoriteItems = filtered,
                        isFavoritesLoading = false,
                        previewSectionsByLibraryId = state.previewSectionsByLibraryId + (FAVORITES_PREVIEW_ID to previewSections),
                        focusedItem = if (state.currentRoute is AppRoute.Favorites) {
                            filtered.firstOrNull() ?: state.focusedItem
                        } else {
                            state.focusedItem
                        }
                    )
                }
            }.onFailure { err ->
                _uiState.update { state ->
                    state.copy(
                        isFavoritesLoading = false,
                        errorBanner = if (state.favoriteItems.isEmpty()) {
                            "Chyba při načítání oblíbených: ${err.message}"
                        } else {
                            state.errorBanner
                        }
                    )
                }
            }
        }
    }

    private fun buildFavoritesPreviewSections(items: List<EmbyItem>): List<HomeSection> {
        if (items.isEmpty()) return emptyList()
        val movies = items.filter { it.type.equals("Movie", ignoreCase = true) }.take(16)
        val series = items.filter { it.type.equals("Series", ignoreCase = true) }.take(16)
        val episodes = items.filter { it.type.equals("Episode", ignoreCase = true) }.take(16)
        val other = items.filter {
            !it.type.equals("Movie", ignoreCase = true) &&
                !it.type.equals("Series", ignoreCase = true) &&
                !it.type.equals("Episode", ignoreCase = true)
        }.take(16)

        return buildList {
            if (movies.isNotEmpty()) {
                add(HomeSection("fav-movies", "Oblíbené filmy", movies, true))
            }
            if (series.isNotEmpty()) {
                add(HomeSection("fav-series", "Oblíbené seriály", series, true))
            }
            if (episodes.isNotEmpty()) {
                add(HomeSection("fav-episodes", "Oblíbené epizody", episodes, true))
            }
            if (other.isNotEmpty()) {
                add(HomeSection("fav-other", "Oblíbená hudba a kolekce", other, true))
            }
            if (isEmpty()) {
                add(HomeSection("fav-all", "Oblíbené položky", items.take(18), true))
            }
        }
    }

    private fun buildLibraryPreviewSectionsFromItems(
        libraryId: String,
        title: String,
        collectionType: String?,
        items: List<EmbyItem>,
        homeSections: List<HomeSection>
    ): List<HomeSection> {
        val cType = collectionType?.lowercase()
        val effectiveItems = if (cType == "movies") {
            items.filterNot { it.type.equals("BoxSet", ignoreCase = true) }
        } else {
            items
        }
        val resumeFromItems = effectiveItems.filter { it.resumePositionMs > 5_000L }.take(14)
        val homeResume = if (cType == "tvshows") {
            homeSections.firstOrNull { it.id == "nextup" }?.items.orEmpty()
        } else {
            emptyList()
        }
        val latest = effectiveItems.sortedByDescending { it.dateCreated.orEmpty() }.take(14)
        val topRated = effectiveItems.filter { (it.communityRating ?: 0f) > 0f }
            .sortedByDescending { it.communityRating ?: 0f }
            .take(14)
        val unwatched = effectiveItems.filter { it.userData?.played != true }.take(14)

        return buildList {
            if (resumeFromItems.isNotEmpty()) {
                add(HomeSection("prev-$libraryId-resume", "Rozkoukané: $title", resumeFromItems, true))
            } else if (homeResume.isNotEmpty()) {
                add(HomeSection("prev-$libraryId-nextup", "Další epizody (Next Up)", homeResume, true))
            }
            if (latest.isNotEmpty()) {
                add(HomeSection("prev-$libraryId-latest", "Nedávno přidané: $title", latest, true))
            }
            if (topRated.isNotEmpty()) {
                add(HomeSection("prev-$libraryId-top", "Nejlépe hodnocené: $title", topRated, true))
            } else if (unwatched.isNotEmpty()) {
                add(HomeSection("prev-$libraryId-unwatched", "Neshlédnuté: $title", unwatched, true))
            }
            if (isEmpty() && effectiveItems.isNotEmpty()) {
                add(HomeSection("prev-$libraryId-all", title, effectiveItems.take(16), true))
            }
        }
    }

    private fun buildLibraryPreviewSectionsFromRemote(
        libraryId: String,
        title: String,
        collectionType: String?,
        resumeItems: List<EmbyItem>,
        latest: List<EmbyItem>,
        topRated: List<EmbyItem>,
        fallbackItems: List<EmbyItem>,
        homeSections: List<HomeSection>
    ): List<HomeSection> {
        val cType = collectionType?.lowercase()
        val isMovies = cType == "movies"
        val cleanResume = if (isMovies) resumeItems.filterNot { it.type.equals("BoxSet", ignoreCase = true) } else resumeItems
        val cleanLatest = if (isMovies) latest.filterNot { it.type.equals("BoxSet", ignoreCase = true) } else latest
        val cleanTopRated = if (isMovies) topRated.filterNot { it.type.equals("BoxSet", ignoreCase = true) } else topRated
        val cleanFallback = if (isMovies) fallbackItems.filterNot { it.type.equals("BoxSet", ignoreCase = true) } else fallbackItems
        val homeNextUp = if (cType == "tvshows") {
            homeSections.firstOrNull { it.id == "nextup" }?.items.orEmpty()
        } else {
            emptyList()
        }
        return buildList {
            if (cleanResume.isNotEmpty()) {
                add(HomeSection("prev-$libraryId-resume", "Rozkoukané: $title", cleanResume, true))
            }
            if (homeNextUp.isNotEmpty()) {
                add(HomeSection("prev-$libraryId-nextup", "Další epizody (Next Up)", homeNextUp, true))
            }
            if (cleanLatest.isNotEmpty()) {
                add(HomeSection("prev-$libraryId-latest", "Nedávno přidané: $title", cleanLatest, true))
            }
            if (cleanTopRated.isNotEmpty()) {
                val topLabel = if (cType == "music") "Doporučená alba" else "Nejlépe hodnocené: $title"
                add(HomeSection("prev-$libraryId-top", topLabel, cleanTopRated, true))
            }
            if (isEmpty() && cleanFallback.isNotEmpty()) {
                add(HomeSection("prev-$libraryId-all", title, cleanFallback, true))
            }
        }
    }

    fun navigateTo(route: AppRoute, addToBackStack: Boolean = true) {
        returnToInfoModalItem = null
        _uiState.update { state ->
            val newStack = if (addToBackStack && state.currentRoute != route) {
                state.backStack + state.currentRoute
            } else {
                state.backStack
            }
            state.copy(currentRoute = route, backStack = newStack)
        }
        when (route) {
            is AppRoute.Home -> loadHome()
            is AppRoute.Favorites -> loadFavoritesLibrary()
            is AppRoute.Library -> loadLibrary(
                libraryId = route.libraryId,
                collectionType = route.collectionType,
                forceRefresh = false,
                initialFilterPreset = route.initialFilterPreset
            )
            is AppRoute.Seasons -> loadSeriesSeasons(route.seriesId)
            is AppRoute.Episodes -> loadSeasonEpisodes(route.seriesId, route.seasonId)
            is AppRoute.Detail -> loadDetail(route.itemId)
            is AppRoute.Search -> Unit
            is AppRoute.Settings -> {
                playerController.refreshAudioCapabilities()
                refreshCacheStats()
            }
            is AppRoute.ServerAdmin -> {
                serverAdmin.refreshCurrentTab()
            }
            is AppRoute.SystemControls -> {
                systemControls.refreshAll()
            }
            is AppRoute.YouTube -> {
                youTubeController.ensureLoaded()
            }
            is AppRoute.Apps -> {
                cz.sferaplay.system.TvAppsLauncher.refreshStatus()
                cz.sferaplay.system.TvAppsLauncher.refreshApps()
            }
            is AppRoute.FileManager -> Unit
            is AppRoute.Weather -> refreshWeather(force = false)
        }
    }

    fun goHomeFromLauncher() {
        screensaverBackIntercept?.invoke()
        customKeyboardBackIntercept?.invoke()
        if (playerState.value.isActive) {
            stopPlayback()
        }
        returnToInfoModalItem = null
        dismissContextMenu()
        dismissDetailedInfo()
        dismissStreamSelection()
        dismissResumeSelection()
        dismissAiAssistantDialog()
        dismissParentalPin()
        clearErrorBanner()
        onGoHomeUiReset?.invoke()
        if (_uiState.value.session != null) {
            _uiState.update { state ->
                state.copy(currentRoute = AppRoute.Home, backStack = emptyList())
            }
            loadHome()
        }
    }

    fun executeRemoteAction(actionId: String, targetPackageName: String? = null): Boolean {
        val kind = RemoteActionKind.fromId(actionId)
        if (kind == RemoteActionKind.DEFAULT) return false
        if (kind == RemoteActionKind.NONE) return true
        val state = _uiState.value
        if (state.isBootstrapping) {
            pendingRemoteAction = actionId to targetPackageName
            return true
        }
        if (kind == RemoteActionKind.GO_HOME) {
            goHomeFromLauncher()
            return true
        }
        if (kind == RemoteActionKind.LAUNCH_APP) {
            val pkg = targetPackageName?.takeIf { it.isNotBlank() } ?: return false
            return cz.sferaplay.system.TvAppsLauncher.launchApp(pkg)
        }
        if (kind == RemoteActionKind.TOGGLE_PLAY_PAUSE && playerState.value.isActive) {
            playerController.togglePlayPause()
            return true
        }
        val session = state.session ?: return false
        screensaverBackIntercept?.invoke()
        customKeyboardBackIntercept?.invoke()
        when (kind) {
            RemoteActionKind.VOICE_SEARCH -> {
                if (state.voiceSearchSupported) {
                    startVoiceSearch()
                } else {
                    if (playerState.value.isActive) stopPlayback()
                    navigateTo(AppRoute.Search)
                }
            }
            RemoteActionKind.AI_ASSISTANT -> {
                if (playerState.value.isActive) stopPlayback()
                if (state.aiAssistantState.isOpen) dismissAiAssistantDialog()
                else openAiAssistantDialog()
            }
            RemoteActionKind.SEARCH -> {
                if (playerState.value.isActive) stopPlayback()
                navigateTo(AppRoute.Search)
            }
            RemoteActionKind.FAVORITES -> {
                if (playerState.value.isActive) stopPlayback()
                navigateTo(AppRoute.Favorites)
            }
            RemoteActionKind.YOUTUBE -> {
                if (playerState.value.isActive) stopPlayback()
                navigateTo(AppRoute.YouTube)
            }
            RemoteActionKind.FILE_MANAGER -> {
                if (playerState.value.isActive) stopPlayback()
                navigateTo(AppRoute.FileManager)
            }
            RemoteActionKind.APPS_DRAWER -> {
                if (playerState.value.isActive) stopPlayback()
                navigateTo(AppRoute.Apps)
            }
            RemoteActionKind.SETTINGS -> {
                if (playerState.value.isActive) stopPlayback()
                navigateTo(AppRoute.Settings)
            }
            RemoteActionKind.WEATHER -> {
                if (playerState.value.isActive) stopPlayback()
                navigateTo(AppRoute.Weather)
            }
            RemoteActionKind.TOGGLE_PLAY_PAUSE -> {
                val target = state.infoModalItem
                    ?: (if (state.currentRoute is AppRoute.Detail) state.detailItem else null)
                    ?: state.focusedItem
                    ?: return false
                openMediaItem(target)
            }
            RemoteActionKind.DEFAULT,
            RemoteActionKind.GO_HOME,
            RemoteActionKind.LAUNCH_APP,
            RemoteActionKind.LOCK_SCREEN,
            RemoteActionKind.NONE -> {
                if (session.userId.isEmpty()) return false
            }
        }
        return true
    }

    fun navigateBack(): Boolean {
        if (screensaverBackIntercept?.invoke() == true) {
            return true
        }
        if (customKeyboardBackIntercept?.invoke() == true) {
            return true
        }
        val state = _uiState.value
        if (state.currentRoute is AppRoute.YouTube && !playerState.value.isActive && youTubeController.handleBack()) {
            return true
        }
        if (state.currentRoute is AppRoute.FileManager && !playerState.value.isActive && fileManagerBackIntercept?.invoke() == true) {
            return true
        }
        if (state.stillWatchingPrompt != null) {
            stopPlayback()
            return true
        }
        if (playerState.value.isActive) {
            if (playerBackIntercept?.invoke() == true) {
                return true
            }
            stopPlayback()
            return true
        }
        if (state.infoModalItem != null) {
            dismissDetailedInfo()
            return true
        }
        if (state.contextMenuItem != null) {
            dismissContextMenu()
            return true
        }
        if (state.pendingResumeSelection != null) {
            dismissResumeSelection()
            return true
        }
        if (state.pendingStreamSelectionItem != null) {
            dismissStreamSelection()
            return true
        }
        if (state.aiAssistantState.isOpen) {
            dismissAiAssistantDialog()
            return true
        }
        val stack = state.backStack
        if (stack.isEmpty()) {
            if (state.currentRoute != AppRoute.Home) {
                _uiState.update { it.copy(currentRoute = AppRoute.Home) }
                loadHome()
                return true
            }
            return false
        }
        val previous = stack.last()
        _uiState.update { it.copy(currentRoute = previous, backStack = stack.dropLast(1)) }
        when (previous) {
            is AppRoute.Detail -> loadDetail(previous.itemId)
            is AppRoute.Seasons -> loadSeriesSeasons(previous.seriesId)
            is AppRoute.Episodes -> loadSeasonEpisodes(previous.seriesId, previous.seasonId)
            is AppRoute.Favorites -> loadFavoritesLibrary()
            is AppRoute.Library -> loadLibrary(previous.libraryId, previous.collectionType, forceRefresh = false)
            is AppRoute.Home -> loadHome()
            else -> Unit
        }
        return true
    }

    fun onItemFocused(item: EmbyItem) {
        _backdropItem.value = item
    }

    fun handleDeepLink(action: String, itemId: String, resume: Boolean = true) {
        val cleanId = itemId.trim()
        if (cleanId.isEmpty()) return
        val state = _uiState.value
        val session = state.session
        if (session == null) {
            if (state.isBootstrapping) {
                pendingDeepLink = PendingDeepLink(action = action, itemId = cleanId, resume = resume)
            }
            return
        }
        scope.launch {
            val detailed = runCatching { apiClient.getItemDetails(session, cleanId) }.getOrNull() ?: return@launch
            if (action.equals("play", ignoreCase = true)) {
                playItem(item = detailed, resumeFromSaved = resume)
            } else {
                if (playerState.value.isActive) {
                    playerController.stop()
                }
                when {
                    detailed.type.equals("Series", ignoreCase = true) -> {
                        navigateTo(AppRoute.Seasons(detailed.id, detailed.name))
                    }
                    detailed.type.equals("Season", ignoreCase = true) -> {
                        val seriesId = detailed.seriesId
                        if (!seriesId.isNullOrBlank()) {
                            navigateTo(
                                AppRoute.Episodes(
                                    seriesId = seriesId,
                                    seriesName = detailed.seriesName ?: "Seriál",
                                    seasonId = detailed.id,
                                    seasonName = detailed.name
                                )
                            )
                        } else {
                            navigateTo(AppRoute.Detail(detailed.id))
                        }
                    }
                    detailed.type.equals("BoxSet", ignoreCase = true) ||
                        detailed.type.equals("Playlist", ignoreCase = true) -> {
                        navigateTo(
                            AppRoute.Library(
                                libraryId = detailed.id,
                                title = detailed.name,
                                collectionType = if (detailed.type.equals("Playlist", ignoreCase = true)) "playlists" else null
                            )
                        )
                    }
                    else -> {
                        navigateTo(AppRoute.Detail(detailed.id))
                    }
                }
            }
        }
    }

    fun openMediaItem(item: EmbyItem) {
        val currentSession = _uiState.value.session
        val origin = multiServerOriginByItemId[item.id]
        if (currentSession != null && origin != null && origin.profileKey() != currentSession.profileKey()) {
            switchSessionAndAct(origin) { openMediaItem(item) }
            return
        }
        when {
            item.type.equals("Series", ignoreCase = true) -> {
                navigateTo(AppRoute.Seasons(item.id, item.name))
            }
            item.type.equals("Season", ignoreCase = true) -> {
                val seriesId = item.seriesId ?: _uiState.value.currentSeriesItem?.id ?: return
                val seriesName = item.seriesName ?: _uiState.value.currentSeriesItem?.name ?: "Seriál"
                navigateTo(AppRoute.Episodes(seriesId, seriesName, item.id, item.name))
            }
            item.type.equals("BoxSet", ignoreCase = true) ||
                item.type.equals("Playlist", ignoreCase = true) ||
                (item.isFolder && item.type.equals("Folder", ignoreCase = true)) -> {
                navigateTo(AppRoute.Library(item.id, item.name, if (item.type.equals("Playlist", ignoreCase = true)) "playlists" else null))
            }
            item.type.equals("MusicAlbum", ignoreCase = true) -> {
                playItem(item, resumeFromSaved = false)
            }
            else -> {
                // Playable item: fetch fresh details when needed, ask stream if >1, ask resume if partially watched
                val session = _uiState.value.session ?: return
                scope.launch {
                    val detailed = runCatching { apiClient.getItemDetails(session, item.id) }.getOrDefault(item)
                    val mergedResumeTicks = maxOf(
                        item.userData?.playbackPositionTicks ?: 0L,
                        detailed.userData?.playbackPositionTicks ?: 0L
                    )
                    val mergedItem = if (mergedResumeTicks > (detailed.userData?.playbackPositionTicks ?: 0L)) {
                        detailed.copy(userData = (detailed.userData ?: EmbyUserData()).copy(playbackPositionTicks = mergedResumeTicks))
                    } else {
                        detailed
                    }

                    if (mergedItem.mediaSources.size > 1) {
                        _uiState.update { it.copy(pendingStreamSelectionItem = mergedItem) }
                    } else if (mergedItem.resumePositionMs > 5_000L) {
                        _uiState.update {
                            it.copy(
                                pendingResumeSelection = PendingResumeChoice(
                                    item = mergedItem,
                                    mediaSourceId = mergedItem.mediaSources.firstOrNull()?.id
                                )
                            )
                        }
                    } else {
                        playItem(mergedItem, resumeFromSaved = false)
                    }
                }
            }
        }
    }

    fun dismissStreamSelection() {
        _uiState.update { it.copy(pendingStreamSelectionItem = null) }
        if (!playerState.value.isActive) {
            returnToInfoModalItem?.let { returnItem ->
                returnToInfoModalItem = null
                openDetailedInfo(returnItem)
            }
        }
    }

    fun playWithMediaSource(
        item: EmbyItem,
        mediaSourceId: String,
        resumeFromSaved: Boolean = true,
        askResumeIfAvailable: Boolean = false
    ) {
        _uiState.value.infoModalItem?.let { returnToInfoModalItem = it }
        _uiState.update { it.copy(pendingStreamSelectionItem = null, contextMenuItem = null, infoModalItem = null) }
        if (askResumeIfAvailable && item.resumePositionMs > 5_000L) {
            _uiState.update {
                it.copy(pendingResumeSelection = PendingResumeChoice(item = item, mediaSourceId = mediaSourceId))
            }
        } else {
            playItem(item = item, resumeFromSaved = resumeFromSaved, explicitMediaSourceId = mediaSourceId)
        }
    }

    fun dismissResumeSelection() {
        _uiState.update { it.copy(pendingResumeSelection = null) }
        if (!playerState.value.isActive) {
            returnToInfoModalItem?.let { returnItem ->
                returnToInfoModalItem = null
                openDetailedInfo(returnItem)
            }
        }
    }

    fun confirmResumeSelection(resumeFromSaved: Boolean) {
        val choice = _uiState.value.pendingResumeSelection ?: return
        _uiState.update { it.copy(pendingResumeSelection = null) }
        playItem(
            item = choice.item,
            resumeFromSaved = resumeFromSaved,
            explicitMediaSourceId = choice.mediaSourceId
        )
    }

    fun playFromDetailedInfo(item: EmbyItem, resumeFromSaved: Boolean) {
        returnToInfoModalItem = _uiState.value.infoModalItem ?: item
        if (item.mediaSources.size > 1) {
            _uiState.update { it.copy(infoModalItem = null, isInfoModalLoading = false) }
            openMediaItem(item)
        } else {
            playItem(item, resumeFromSaved = resumeFromSaved)
        }
    }

    fun openContextMenu(item: EmbyItem) {
        _uiState.update { it.copy(contextMenuItem = item) }
    }

    fun dismissContextMenu() {
        _uiState.update { it.copy(contextMenuItem = null) }
    }

    fun openDetailedInfo(item: EmbyItem) {
        val session = _uiState.value.session ?: return
        val origin = multiServerOriginByItemId[item.id]
        if (origin != null && origin.profileKey() != session.profileKey()) {
            switchSessionAndAct(origin) { openDetailedInfo(item) }
            return
        }
        _uiState.update {
            it.copy(
                contextMenuItem = null,
                infoModalItem = item,
                infoModalSeasons = emptyList(),
                infoModalEpisodes = emptyList(),
                infoModalTracks = emptyList(),
                isInfoModalLoading = true
            )
        }
        scope.launch {
            runCatching {
                val full = apiClient.getItemDetails(session, item.id)
                val seasons = if (full.type.equals("Series", ignoreCase = true)) {
                    apiClient.getSeasons(session, full.id)
                } else {
                    emptyList()
                }
                val firstSeasonId = seasons.firstOrNull()?.id
                val episodes = if (full.type.equals("Series", ignoreCase = true)) {
                    apiClient.getEpisodes(session, full.id, firstSeasonId)
                } else {
                    emptyList()
                }
                val tracks = if (full.type.equals("MusicAlbum", ignoreCase = true)) {
                    apiClient.getAlbumTracks(session, full.id)
                } else {
                    emptyList()
                }
                DetailPayload(full, seasons, episodes, tracks)
            }.onSuccess { payload ->
                _uiState.update { state ->
                    if (state.infoModalItem?.id == item.id) {
                        state.copy(
                            infoModalItem = payload.item,
                            infoModalSeasons = payload.seasons,
                            infoModalEpisodes = payload.episodes,
                            infoModalTracks = payload.tracks,
                            isInfoModalLoading = false
                        )
                    } else {
                        state
                    }
                }
            }.onFailure {
                _uiState.update { it.copy(isInfoModalLoading = false) }
            }
        }
    }

    fun dismissDetailedInfo() {
        returnToInfoModalItem = null
        _uiState.update { it.copy(infoModalItem = null, isInfoModalLoading = false) }
    }

    fun loadLibrary(
        libraryId: String,
        collectionType: String?,
        forceRefresh: Boolean = false,
        initialFilterPreset: LibraryFilterPreset = LibraryFilterPreset.NONE
    ) {
        val session = _uiState.value.session ?: return
        val isMoviesLib = collectionType.equals("movies", ignoreCase = true)
        val itemTypes = when (collectionType?.lowercase()) {
            "movies" -> "Movie"
            "tvshows" -> "Series"
            "music" -> "MusicAlbum,Audio"
            else -> null
        }
        val cacheKey = libraryCacheKey(session, libraryId)
        libraryLoadJob?.cancel()

        // Synchronously switch activeLibraryId and clear stale items from any previous library
        // so Compose never flashes the previous library's items while disk cache / network loads.
        _uiState.update { state ->
            val isSameLibrary = state.activeLibraryId == libraryId
            val shouldResetForPreset = initialFilterPreset != LibraryFilterPreset.NONE
            val nextFav = if (shouldResetForPreset) initialFilterPreset == LibraryFilterPreset.FAVORITES else if (isSameLibrary) state.libraryOnlyFavorites else false
            val nextUnwatched = if (shouldResetForPreset) initialFilterPreset == LibraryFilterPreset.UNWATCHED else if (isSameLibrary) state.libraryOnlyUnwatched else false
            val nextInProgress = if (shouldResetForPreset) initialFilterPreset == LibraryFilterPreset.IN_PROGRESS else if (isSameLibrary) state.libraryOnlyInProgress else false
            val nextGenre = if (shouldResetForPreset || !isSameLibrary) null else state.librarySelectedGenre
            val nextYear = if (shouldResetForPreset || !isSameLibrary) null else state.librarySelectedYearBucket
            val nextMinRating = if (shouldResetForPreset || !isSameLibrary) null else state.librarySelectedMinRating
            val nextText = if (shouldResetForPreset || !isSameLibrary) "" else state.libraryTextFilter

            if (isSameLibrary) {
                val nextFiltered = if (shouldResetForPreset && state.allLibraryItems.isNotEmpty()) {
                    applyLibrarySortAndFilter(
                        items = state.allLibraryItems,
                        sortBy = state.librarySortBy,
                        onlyFavorites = nextFav,
                        onlyUnwatched = nextUnwatched,
                        onlyInProgress = nextInProgress,
                        selectedGenre = nextGenre,
                        selectedYearBucket = nextYear,
                        selectedMinRating = nextMinRating,
                        textFilter = nextText
                    )
                } else {
                    state.libraryItems
                }
                state.copy(
                    libraryOnlyFavorites = nextFav,
                    libraryOnlyUnwatched = nextUnwatched,
                    libraryOnlyInProgress = nextInProgress,
                    librarySelectedGenre = nextGenre,
                    librarySelectedYearBucket = nextYear,
                    librarySelectedMinRating = nextMinRating,
                    libraryTextFilter = nextText,
                    libraryItems = nextFiltered,
                    isLibraryLoading = state.allLibraryItems.isEmpty(),
                    isLibrarySyncing = forceRefresh
                )
            } else {
                _backdropItem.value = null
                state.copy(
                    activeLibraryId = libraryId,
                    allLibraryItems = emptyList(),
                    libraryItems = emptyList(),
                    libraryTotalCount = 0,
                    libraryOnlyFavorites = nextFav,
                    libraryOnlyUnwatched = nextUnwatched,
                    libraryOnlyInProgress = nextInProgress,
                    librarySelectedGenre = nextGenre,
                    librarySelectedYearBucket = nextYear,
                    librarySelectedMinRating = nextMinRating,
                    libraryTextFilter = nextText,
                    focusedItem = null,
                    isLibraryLoading = true,
                    isLibrarySyncing = true
                )
            }
        }

        libraryLoadJob = scope.launch {
            val cached = cacheStorage.loadLibrary(cacheKey)
            if (_uiState.value.activeLibraryId != libraryId) return@launch

            val cachedItems = if (cached != null && isMoviesLib) {
                cached.items.filterNot { it.type.equals("BoxSet", ignoreCase = true) }
            } else {
                cached?.items.orEmpty()
            }
            val hadStaleBoxSets = cached != null && cachedItems.size != cached.items.size
            val ageMs = if (cached != null) Clock.System.now().toEpochMilliseconds() - cached.savedAtEpochMs else Long.MAX_VALUE
            val needsNetworkSync = cached == null || cachedItems.isEmpty() || hadStaleBoxSets || forceRefresh || ageMs >= LIBRARY_CACHE_TTL_MS

            if (cached != null && cachedItems.isNotEmpty()) {
                val snap = _uiState.value
                val filtered = withContext(Dispatchers.Default) {
                    applyLibrarySortAndFilter(
                        items = cachedItems,
                        sortBy = snap.librarySortBy,
                        onlyFavorites = snap.libraryOnlyFavorites,
                        onlyUnwatched = snap.libraryOnlyUnwatched,
                        onlyInProgress = snap.libraryOnlyInProgress,
                        selectedGenre = snap.librarySelectedGenre,
                        selectedYearBucket = snap.librarySelectedYearBucket,
                        selectedMinRating = snap.librarySelectedMinRating,
                        textFilter = snap.libraryTextFilter
                    )
                }
                _uiState.update { state ->
                    if (state.activeLibraryId != libraryId) {
                        state
                    } else {
                        state.copy(
                            allLibraryItems = cachedItems,
                            libraryItems = filtered,
                            libraryTotalCount = if (hadStaleBoxSets) cachedItems.size else cached.totalCount.coerceAtLeast(cachedItems.size),
                            isLibraryLoading = false,
                            isLibrarySyncing = needsNetworkSync,
                            focusedItem = filtered.firstOrNull()
                        )
                    }
                }
                if (!needsNetworkSync) {
                    return@launch
                }
            } else {
                _uiState.update { state ->
                    if (state.activeLibraryId != libraryId) {
                        state
                    } else {
                        state.copy(
                            allLibraryItems = emptyList(),
                            libraryItems = emptyList(),
                            libraryTotalCount = 0,
                            isLibraryLoading = true,
                            isLibrarySyncing = true
                        )
                    }
                }
            }

            runCatching {
                apiClient.getAllItems(
                    session = session,
                    parentId = libraryId,
                    includeItemTypes = itemTypes,
                    sortBy = "SortName",
                    sortOrder = "Ascending",
                    pageSize = 500
                ) { partial, total ->
                    if (_uiState.value.activeLibraryId != libraryId) return@getAllItems
                    if (cached == null || cached.items.isEmpty() || forceRefresh) {
                        val snap = _uiState.value
                        val filteredPartial = applyLibrarySortAndFilter(
                            items = partial,
                            sortBy = snap.librarySortBy,
                            onlyFavorites = snap.libraryOnlyFavorites,
                            onlyUnwatched = snap.libraryOnlyUnwatched,
                            onlyInProgress = snap.libraryOnlyInProgress,
                            selectedGenre = snap.librarySelectedGenre,
                            selectedYearBucket = snap.librarySelectedYearBucket,
                            selectedMinRating = snap.librarySelectedMinRating,
                            textFilter = snap.libraryTextFilter
                        )
                        _uiState.update { state ->
                            if (state.activeLibraryId != libraryId) {
                                state
                            } else {
                                state.copy(
                                    allLibraryItems = partial,
                                    libraryItems = filteredPartial,
                                    libraryTotalCount = total,
                                    isLibraryLoading = false,
                                    focusedItem = state.focusedItem ?: filteredPartial.firstOrNull()
                                )
                            }
                        }
                    }
                }
            }.onSuccess { fullList ->
                cacheStorage.saveLibrary(
                    cacheKey,
                    CachedLibraryData(
                        savedAtEpochMs = Clock.System.now().toEpochMilliseconds(),
                        totalCount = fullList.size,
                        items = fullList
                    )
                )
                val stats = cacheStorage.getCacheStats()
                if (_uiState.value.activeLibraryId != libraryId) {
                    _uiState.update { it.copy(cacheStats = stats) }
                    return@onSuccess
                }
                val snap = _uiState.value
                val filtered = withContext(Dispatchers.Default) {
                    applyLibrarySortAndFilter(
                        items = fullList,
                        sortBy = snap.librarySortBy,
                        onlyFavorites = snap.libraryOnlyFavorites,
                        onlyUnwatched = snap.libraryOnlyUnwatched,
                        onlyInProgress = snap.libraryOnlyInProgress,
                        selectedGenre = snap.librarySelectedGenre,
                        selectedYearBucket = snap.librarySelectedYearBucket,
                        selectedMinRating = snap.librarySelectedMinRating,
                        textFilter = snap.libraryTextFilter
                    )
                }
                _uiState.update { state ->
                    if (state.activeLibraryId != libraryId) {
                        state.copy(cacheStats = stats)
                    } else {
                        state.copy(
                            allLibraryItems = fullList,
                            libraryItems = filtered,
                            libraryTotalCount = fullList.size,
                            isLibraryLoading = false,
                            isLibrarySyncing = false,
                            cacheStats = stats,
                            focusedItem = if (state.focusedItem != null && filtered.any { it.id == state.focusedItem.id }) {
                                state.focusedItem
                            } else {
                                filtered.firstOrNull() ?: state.focusedItem
                            }
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update { state ->
                    if (state.activeLibraryId != libraryId) {
                        state
                    } else {
                        state.copy(
                            isLibraryLoading = false,
                            isLibrarySyncing = false,
                            errorBanner = if (state.allLibraryItems.isEmpty()) {
                                "Chyba načítání knihovny: ${err.message}"
                            } else {
                                state.errorBanner
                            }
                        )
                    }
                }
            }
        }
    }

    fun resetLibraryFilters() {
        updateLibraryFilters(
            onlyFavorites = false,
            onlyUnwatched = false,
            onlyInProgress = false,
            selectedGenre = null,
            selectedYearBucket = null,
            selectedMinRating = null,
            textFilter = ""
        )
    }

    fun updateLibraryFilters(
        sortBy: String = _uiState.value.librarySortBy,
        onlyFavorites: Boolean = _uiState.value.libraryOnlyFavorites,
        onlyUnwatched: Boolean = _uiState.value.libraryOnlyUnwatched,
        onlyInProgress: Boolean = _uiState.value.libraryOnlyInProgress,
        selectedGenre: String? = _uiState.value.librarySelectedGenre,
        selectedYearBucket: String? = _uiState.value.librarySelectedYearBucket,
        selectedMinRating: Int? = _uiState.value.librarySelectedMinRating,
        textFilter: String = _uiState.value.libraryTextFilter
    ) {
        _uiState.update { state ->
            val filtered = applyLibrarySortAndFilter(
                items = state.allLibraryItems,
                sortBy = sortBy,
                onlyFavorites = onlyFavorites,
                onlyUnwatched = onlyUnwatched,
                onlyInProgress = onlyInProgress,
                selectedGenre = selectedGenre,
                selectedYearBucket = selectedYearBucket,
                selectedMinRating = selectedMinRating,
                textFilter = textFilter
            )
            val filteredFavs = if (state.allFavoriteItems.isNotEmpty() || state.currentRoute is AppRoute.Favorites) {
                applyLibrarySortAndFilter(
                    items = state.allFavoriteItems,
                    sortBy = sortBy,
                    onlyFavorites = false,
                    onlyUnwatched = onlyUnwatched,
                    onlyInProgress = onlyInProgress,
                    selectedGenre = selectedGenre,
                    selectedYearBucket = selectedYearBucket,
                    selectedMinRating = selectedMinRating,
                    textFilter = textFilter
                )
            } else {
                state.favoriteItems
            }
            val newFocus = if (state.currentRoute is AppRoute.Favorites) {
                filteredFavs.firstOrNull() ?: state.focusedItem
            } else {
                filtered.firstOrNull() ?: state.focusedItem
            }
            state.copy(
                librarySortBy = sortBy,
                libraryOnlyFavorites = onlyFavorites,
                libraryOnlyUnwatched = onlyUnwatched,
                libraryOnlyInProgress = onlyInProgress,
                librarySelectedGenre = selectedGenre,
                librarySelectedYearBucket = selectedYearBucket,
                librarySelectedMinRating = selectedMinRating,
                libraryTextFilter = textFilter,
                libraryItems = filtered,
                favoriteItems = filteredFavs,
                focusedItem = newFocus
            )
        }
    }

    private fun applyLibrarySortAndFilter(
        items: List<EmbyItem>,
        sortBy: String,
        onlyFavorites: Boolean,
        onlyUnwatched: Boolean,
        onlyInProgress: Boolean = false,
        selectedGenre: String? = null,
        selectedYearBucket: String? = null,
        selectedMinRating: Int? = null,
        textFilter: String
    ): List<EmbyItem> {
        val needle = textFilter.trim()
        val filtered = items.filter { item ->
            (!onlyFavorites || item.userData?.isFavorite == true) &&
                (!onlyUnwatched || item.userData?.played != true) &&
                (!onlyInProgress || (item.playedPercentage > 0.01f && item.userData?.played != true)) &&
                (selectedGenre == null || item.genres.any { it.equals(selectedGenre, ignoreCase = true) }) &&
                (selectedYearBucket == null || libraryYearBucket(item.productionYear) == selectedYearBucket) &&
                (selectedMinRating == null || (item.communityRating ?: 0f) >= selectedMinRating.toFloat()) &&
                (needle.isEmpty() || item.name.contains(needle, ignoreCase = true) ||
                    (item.originalTitle?.contains(needle, ignoreCase = true) == true))
        }
        return when (sortBy) {
            "DateCreated" -> filtered.sortedByDescending { it.dateCreated.orEmpty() }
            "PremiereDate" -> filtered.sortedWith(
                compareByDescending<EmbyItem> { it.premiereDate.orEmpty() }
                    .thenByDescending { it.productionYear ?: 0 }
            )
            "CommunityRating" -> filtered.sortedByDescending { it.communityRating ?: 0f }
            else -> filtered.sortedBy { czechLibrarySortKey(it.name) }
        }
    }

    private fun czechLibrarySortKey(raw: String): String {
        val cleaned = raw.trimStart { ch ->
            ch.isWhitespace() || ch == '"' || ch == '\'' || ch == '(' || ch == '[' || ch == '„' || ch == '-'
        }.lowercase()
        val sb = StringBuilder(cleaned.length)
        for (ch in cleaned) {
            val mapped = when (ch) {
                'á', 'à', 'â', 'ä' -> 'a'
                'č' -> 'c'
                'ď' -> 'd'
                'é', 'ě', 'è', 'ê', 'ë' -> 'e'
                'í', 'ì', 'î', 'ï' -> 'i'
                'ň' -> 'n'
                'ó', 'ô', 'ö', 'ò' -> 'o'
                'ř' -> 'r'
                'š' -> 's'
                'ť' -> 't'
                'ú', 'ů', 'ü', 'ù', 'û' -> 'u'
                'ý', 'ÿ' -> 'y'
                'ž' -> 'z'
                else -> ch
            }
            sb.append(mapped)
        }
        return sb.toString()
    }

    fun loadSeriesSeasons(seriesId: String) {
        val session = _uiState.value.session ?: return
        val cacheKey = seriesCacheKey(session, seriesId)
        val seriesKey = "seasons|$seriesId"
        seriesLoadJob?.cancel()
        _uiState.update { state ->
            val same = state.activeSeriesKey == seriesKey
            if (same) {
                state.copy(isSeriesLoading = state.seriesSeasons.isEmpty())
            } else {
                _backdropItem.value = null
                state.copy(
                    activeSeriesKey = seriesKey,
                    seriesSeasons = emptyList(),
                    focusedItem = null,
                    isSeriesLoading = true
                )
            }
        }
        seriesLoadJob = scope.launch {
            val cached = cacheStorage.loadSeries(cacheKey)
            if (_uiState.value.activeSeriesKey != seriesKey) return@launch
            if (cached != null) {
                _uiState.update { state ->
                    if (state.activeSeriesKey != seriesKey) state
                    else state.copy(
                        currentSeriesItem = cached.series,
                        seriesSeasons = cached.seasons,
                        isSeriesLoading = false,
                        focusedItem = cached.seasons.firstOrNull() ?: cached.series
                    )
                }
            } else {
                _uiState.update { state ->
                    if (state.activeSeriesKey != seriesKey) state
                    else state.copy(isSeriesLoading = true, seriesSeasons = emptyList())
                }
            }

            runCatching {
                val series = apiClient.getItemDetails(session, seriesId)
                val seasons = apiClient.getSeasons(session, seriesId)
                val allEps = runCatching { apiClient.getEpisodes(session, seriesId, null) }.getOrDefault(emptyList())
                val grouped = allEps.groupBy { it.seasonId.orEmpty() }
                cacheStorage.saveSeries(
                    cacheKey,
                    CachedSeriesData(
                        savedAtEpochMs = Clock.System.now().toEpochMilliseconds(),
                        series = series,
                        seasons = seasons,
                        episodesBySeasonId = grouped,
                        allEpisodes = allEps
                    )
                )
                series to seasons
            }.onSuccess { (series, seasons) ->
                _uiState.update { state ->
                    if (state.activeSeriesKey != seriesKey) state
                    else state.copy(
                        currentSeriesItem = series,
                        seriesSeasons = seasons,
                        isSeriesLoading = false,
                        focusedItem = seasons.firstOrNull() ?: series
                    )
                }
            }.onFailure { err ->
                _uiState.update { state ->
                    if (state.activeSeriesKey != seriesKey) state
                    else state.copy(
                        isSeriesLoading = false,
                        errorBanner = if (state.seriesSeasons.isEmpty()) "Chyba načítání sezón: ${err.message}" else state.errorBanner
                    )
                }
            }
        }
    }

    fun loadSeasonEpisodes(seriesId: String, seasonId: String) {
        val session = _uiState.value.session ?: return
        val cacheKey = seriesCacheKey(session, seriesId)
        val seriesKey = "episodes|$seriesId|$seasonId"
        seriesLoadJob?.cancel()
        _uiState.update { state ->
            val same = state.activeSeriesKey == seriesKey
            if (same) {
                state.copy(isSeriesLoading = state.seasonEpisodes.isEmpty())
            } else {
                _backdropItem.value = null
                state.copy(
                    activeSeriesKey = seriesKey,
                    seasonEpisodes = emptyList(),
                    focusedItem = null,
                    isSeriesLoading = true
                )
            }
        }
        seriesLoadJob = scope.launch {
            val cached = cacheStorage.loadSeries(cacheKey)
            if (_uiState.value.activeSeriesKey != seriesKey) return@launch
            val cachedEps = cached?.episodesBySeasonId?.get(seasonId)
                ?: cached?.allEpisodes?.filter { it.seasonId == seasonId }
            if (!cachedEps.isNullOrEmpty()) {
                _uiState.update { state ->
                    if (state.activeSeriesKey != seriesKey) state
                    else state.copy(
                        currentSeriesItem = cached?.series ?: state.currentSeriesItem,
                        seasonEpisodes = cachedEps,
                        detailEpisodes = cachedEps,
                        isSeriesLoading = false,
                        focusedItem = cachedEps.firstOrNull() ?: state.focusedItem
                    )
                }
            } else {
                _uiState.update { state ->
                    if (state.activeSeriesKey != seriesKey) state
                    else state.copy(isSeriesLoading = true, seasonEpisodes = emptyList())
                }
            }

            runCatching {
                apiClient.getEpisodes(session, seriesId, seasonId)
            }.onSuccess { episodes ->
                _uiState.update { state ->
                    if (state.activeSeriesKey != seriesKey) state
                    else state.copy(
                        seasonEpisodes = episodes,
                        detailEpisodes = episodes,
                        isSeriesLoading = false,
                        focusedItem = if (state.focusedItem != null && episodes.any { it.id == state.focusedItem.id }) {
                            state.focusedItem
                        } else {
                            episodes.firstOrNull() ?: state.focusedItem
                        }
                    )
                }
                if (cached != null) {
                    val updatedMap = cached.episodesBySeasonId.toMutableMap()
                    updatedMap[seasonId] = episodes
                    cacheStorage.saveSeries(cacheKey, cached.copy(episodesBySeasonId = updatedMap))
                }
            }.onFailure { err ->
                _uiState.update { state ->
                    if (state.activeSeriesKey != seriesKey) state
                    else state.copy(
                        isSeriesLoading = false,
                        errorBanner = if (state.seasonEpisodes.isEmpty()) "Chyba načítání epizod: ${err.message}" else state.errorBanner
                    )
                }
            }
        }
    }

    fun loadDetail(itemId: String) {
        val session = _uiState.value.session ?: return
        scope.launch {
            _uiState.update {
                it.copy(
                    isDetailLoading = true,
                    detailItem = null,
                    detailSeasons = emptyList(),
                    detailEpisodes = emptyList(),
                    detailTracks = emptyList(),
                    remoteSubtitles = emptyList(),
                    subtitleSearchStatus = null,
                    playlistActionStatus = null
                )
            }
            runCatching {
                val item = apiClient.getItemDetails(session, itemId)
                val seasons = if (item.type.equals("Series", ignoreCase = true)) {
                    apiClient.getSeasons(session, item.id)
                } else {
                    emptyList()
                }
                val firstSeasonId = seasons.firstOrNull()?.id
                val episodes = if (item.type.equals("Series", ignoreCase = true)) {
                    apiClient.getEpisodes(session, item.id, firstSeasonId)
                } else {
                    emptyList()
                }
                val tracks = if (item.type.equals("MusicAlbum", ignoreCase = true)) {
                    apiClient.getAlbumTracks(session, item.id)
                } else {
                    emptyList()
                }
                DetailPayload(item, seasons, episodes, tracks)
            }.onSuccess { payload ->
                val defaultSource = payload.item.mediaSources.firstOrNull()
                _uiState.update { current ->
                    val audioStreams = defaultSource?.mediaStreams?.filter { s -> s.type == "Audio" }.orEmpty()
                    val subtitleStreams = defaultSource?.mediaStreams?.filter { s -> s.type == "Subtitle" }.orEmpty()
                    val chosenAudioIdx = apiClient.pickPreferredAudioStream(audioStreams, current.playbackSettings)?.index
                        ?: defaultSource?.defaultAudioStreamIndex
                        ?: audioStreams.firstOrNull()?.index
                    val chosenAudio = audioStreams.firstOrNull { s -> s.index == chosenAudioIdx }
                    val chosenSubIdx = apiClient.pickPreferredSubtitleStream(
                        subtitleStreams = subtitleStreams,
                        settings = current.playbackSettings,
                        serverDefaultIndex = defaultSource?.defaultSubtitleStreamIndex,
                        selectedAudio = chosenAudio
                    )
                    current.copy(
                        isDetailLoading = false,
                        detailItem = payload.item,
                        focusedItem = payload.item,
                        detailSeasons = payload.seasons,
                        detailEpisodes = payload.episodes,
                        detailTracks = payload.tracks,
                        selectedSeasonId = payload.seasons.firstOrNull()?.id,
                        selectedMediaSourceId = defaultSource?.id,
                        selectedAudioStreamIndex = chosenAudioIdx,
                        selectedSubtitleStreamIndex = chosenSubIdx
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isDetailLoading = false, errorBanner = "Chyba načítání detailu: ${err.message}")
                }
            }
        }
    }

    private data class DetailPayload(
        val item: EmbyItem,
        val seasons: List<EmbyItem>,
        val episodes: List<EmbyItem>,
        val tracks: List<EmbyItem>
    )

    fun selectSeason(seriesId: String, seasonId: String) {
        val session = _uiState.value.session ?: return
        scope.launch {
            _uiState.update { it.copy(selectedSeasonId = seasonId) }
            runCatching { apiClient.getEpisodes(session, seriesId, seasonId) }
                .onSuccess { episodes ->
                    _uiState.update { it.copy(detailEpisodes = episodes) }
                }
        }
    }

    fun selectMediaSource(mediaSourceId: String) {
        val source = _uiState.value.detailItem?.mediaSources?.firstOrNull { it.id == mediaSourceId } ?: return
        _uiState.update { state ->
            val audioStreams = source.mediaStreams.filter { s -> s.type == "Audio" }
            val subtitleStreams = source.mediaStreams.filter { s -> s.type == "Subtitle" }
            val chosenAudioIdx = apiClient.pickPreferredAudioStream(audioStreams, state.playbackSettings)?.index
                ?: source.defaultAudioStreamIndex
                ?: audioStreams.firstOrNull()?.index
            val chosenAudio = audioStreams.firstOrNull { s -> s.index == chosenAudioIdx }
            val chosenSubIdx = apiClient.pickPreferredSubtitleStream(
                subtitleStreams = subtitleStreams,
                settings = state.playbackSettings,
                serverDefaultIndex = source.defaultSubtitleStreamIndex,
                selectedAudio = chosenAudio
            )
            state.copy(
                selectedMediaSourceId = mediaSourceId,
                selectedAudioStreamIndex = chosenAudioIdx,
                selectedSubtitleStreamIndex = chosenSubIdx
            )
        }
    }

    fun selectDetailAudioStream(index: Int) {
        _uiState.update { it.copy(selectedAudioStreamIndex = index) }
    }

    fun selectDetailSubtitleStream(index: Int?) {
        _uiState.update { it.copy(selectedSubtitleStreamIndex = index) }
    }

    fun searchRemoteSubtitles(itemId: String, language: String = _uiState.value.subtitleSearchLanguage) {
        val session = _uiState.value.session ?: return
        scope.launch {
            _uiState.update {
                it.copy(
                    isSearchingSubtitles = true,
                    subtitleSearchLanguage = language,
                    subtitleSearchStatus = null
                )
            }
            runCatching {
                apiClient.searchRemoteSubtitles(session, itemId, language)
            }.onSuccess { results ->
                _uiState.update {
                    it.copy(
                        isSearchingSubtitles = false,
                        remoteSubtitles = results,
                        subtitleSearchStatus = if (results.isEmpty()) {
                            "Pro zvolený jazyk nebyly nalezeny žádné titulky."
                        } else {
                            "Nalezeno ${results.size} titulků."
                        }
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSearchingSubtitles = false,
                        subtitleSearchStatus = "Chyba hledání titulků: ${err.message ?: err}"
                    )
                }
            }
        }
    }

    fun downloadRemoteSubtitle(itemId: String, subtitleId: String) {
        val session = _uiState.value.session ?: return
        scope.launch {
            _uiState.update {
                it.copy(isDownloadingSubtitleId = subtitleId, subtitleSearchStatus = null)
            }
            runCatching {
                apiClient.downloadRemoteSubtitle(session, itemId, subtitleId)
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isDownloadingSubtitleId = null,
                        subtitleSearchStatus = "Titulky staženy – obnovuji detail…"
                    )
                }
                delay(800)
                runCatching { apiClient.getItemDetails(session, itemId) }.onSuccess { updated ->
                    _uiState.update { state ->
                        if (state.detailItem?.id == itemId) {
                            state.copy(
                                detailItem = updated,
                                subtitleSearchStatus = "Titulky úspěšně staženy a přidány."
                            )
                        } else {
                            state.copy(subtitleSearchStatus = "Titulky úspěšně staženy.")
                        }
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isDownloadingSubtitleId = null,
                        subtitleSearchStatus = "Chyba stahování titulků: ${err.message ?: err}"
                    )
                }
            }
        }
    }

    fun loadPlaylists() {
        val session = _uiState.value.session ?: return
        scope.launch {
            _uiState.update { it.copy(isLoadingPlaylists = true, playlistActionStatus = null) }
            runCatching { apiClient.getPlaylists(session) }
                .onSuccess { list ->
                    _uiState.update { it.copy(isLoadingPlaylists = false, playlists = list) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingPlaylists = false,
                            playlistActionStatus = "Chyba načítání playlistů: ${err.message ?: err}"
                        )
                    }
                }
        }
    }

    fun addItemToPlaylist(playlist: EmbyItem, itemId: String) {
        val session = _uiState.value.session ?: return
        scope.launch {
            _uiState.update { it.copy(playlistActionStatus = null) }
            runCatching { apiClient.addItemToPlaylist(session, playlist.id, itemId) }
                .onSuccess {
                    _uiState.update { it.copy(playlistActionStatus = "Přidáno do playlistu „${playlist.name}“.") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(playlistActionStatus = "Chyba: ${err.message ?: err}") }
                }
        }
    }

    fun createPlaylistAndAdd(name: String, itemId: String) {
        val session = _uiState.value.session ?: return
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            _uiState.update { it.copy(playlistActionStatus = "Chyba: Zadej název playlistu.") }
            return
        }
        scope.launch {
            _uiState.update { it.copy(isLoadingPlaylists = true, playlistActionStatus = null) }
            runCatching {
                apiClient.createPlaylist(session, cleanName, itemId)
                apiClient.getPlaylists(session)
            }.onSuccess { refreshed ->
                _uiState.update {
                    it.copy(
                        isLoadingPlaylists = false,
                        playlists = refreshed,
                        playlistActionStatus = "Vytvořen playlist „$cleanName“ a položka přidána."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingPlaylists = false,
                        playlistActionStatus = "Chyba: ${err.message ?: err}"
                    )
                }
            }
        }
    }

    fun playLocalTrailer(itemId: String) {
        val session = _uiState.value.session ?: return
        scope.launch {
            runCatching { apiClient.getLocalTrailers(session, itemId) }
                .onSuccess { trailers ->
                    val first = trailers.firstOrNull()
                    if (first != null) {
                        playItem(first, resumeFromSaved = false)
                    } else {
                        _uiState.update { it.copy(errorBanner = "Lokální trailer nebyl na serveru nalezen.") }
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorBanner = "Chyba načítání traileru: ${err.message ?: err}") }
                }
        }
    }

    fun applyImportedAiConfig(bundle: cz.sferaplay.model.SharedConfigBundle) {
        val current = _uiState.value.aiSettings
        val hasAi = !bundle.aiApiKey.isNullOrBlank() || !bundle.aiApiBaseUrl.isNullOrBlank()
        if (!hasAi && bundle.aiEnabled == null) return
        val next = current.copy(
            enabled = bundle.aiEnabled ?: current.enabled,
            providerPreset = bundle.aiProviderPreset ?: current.providerPreset,
            apiBaseUrl = bundle.aiApiBaseUrl ?: current.apiBaseUrl,
            modelName = bundle.aiModelName ?: current.modelName,
            apiKey = bundle.aiApiKey ?: current.apiKey
        )
        updateAiSettings(next)
    }

    fun startOfflineDownload(item: EmbyItem) {
        val session = _uiState.value.session ?: return
        if (activeDownloadJobs.containsKey(item.id)) return
        val container = item.mediaSources.firstOrNull()?.container?.takeIf { it.isNotBlank() } ?: "mkv"
        val displayTitle = if (!item.seriesName.isNullOrBlank() && item.indexNumber != null) {
            "${item.seriesName} - S${item.parentIndexNumber ?: 1}E${item.indexNumber} - ${item.name}"
        } else {
            item.name
        }
        val destPath = downloadStorage.targetFilePath(item.id, displayTitle, container)
        if (destPath.isBlank()) {
            _uiState.update { it.copy(errorBanner = "Stahování není na této platformě podporováno.") }
            return
        }
        val url = apiClient.itemDownloadUrl(session, item.id)
        val headers = buildMap {
            putAll(session.activeRemoteAuthHeaders())
            if (session.isJellyfin) {
                put("Authorization", "MediaBrowser Token=\"${session.accessToken}\"")
            } else {
                put("X-Emby-Token", session.accessToken)
            }
        }
        val initialEntry = OfflineDownloadItem(
            itemId = item.id,
            title = displayTitle,
            seriesName = item.seriesName,
            type = item.type,
            container = container,
            filePath = destPath,
            totalBytes = 0L,
            downloadedBytes = 0L,
            status = DownloadStatus.DOWNLOADING,
            addedAtEpochMs = Clock.System.now().toEpochMilliseconds()
        )
        val job = scope.launch {
            val updatedList = listOf(initialEntry) + _uiState.value.offlineDownloads.filterNot { it.itemId == item.id }
            _uiState.update { it.copy(offlineDownloads = updatedList) }
            downloadStorage.saveIndex(updatedList)
            downloadStorage.onDownloadStarted(item.id, displayTitle)
            showDownloadToast(
                itemId = item.id,
                title = displayTitle,
                message = "Stahování zahájeno",
                kind = DownloadToastKind.STARTED,
                autoDismissMs = 3500L
            )
            runCatching {
                downloadStorage.downloadFile(
                    url = url,
                    headers = headers,
                    destPath = destPath,
                    onDestinationResolved = { resolvedPath ->
                        val updated = _uiState.value.offlineDownloads.map {
                            if (it.itemId == item.id && it.filePath != resolvedPath) {
                                it.copy(filePath = resolvedPath)
                            } else {
                                it
                            }
                        }
                        _uiState.update { it.copy(offlineDownloads = updated) }
                        scope.launch { downloadStorage.saveIndex(updated) }
                    },
                    onProgress = { downloaded, total ->
                        downloadStorage.onDownloadProgress(item.id, displayTitle, downloaded, total)
                        _uiState.update { state ->
                            state.copy(
                                offlineDownloads = state.offlineDownloads.map {
                                    if (it.itemId == item.id) {
                                        it.copy(downloadedBytes = downloaded, totalBytes = total)
                                    } else {
                                        it
                                    }
                                }
                            )
                        }
                    }
                )
            }.onSuccess { bytes ->
                activeDownloadJobs.remove(item.id)
                var completedEntry: OfflineDownloadItem? = null
                var finalBytes = bytes
                val finalList = _uiState.value.offlineDownloads.map {
                    if (it.itemId == item.id) {
                        finalBytes = if (it.totalBytes > 0L) it.totalBytes else bytes
                        val done = it.copy(
                            status = DownloadStatus.COMPLETED,
                            downloadedBytes = bytes,
                            totalBytes = finalBytes,
                            errorMessage = null
                        )
                        completedEntry = done
                        done
                    } else {
                        it
                    }
                }
                _uiState.update { it.copy(offlineDownloads = finalList) }
                downloadStorage.saveIndex(finalList)
                downloadStorage.onDownloadCompleted(item.id, displayTitle, finalBytes)
                showDownloadToast(
                    itemId = item.id,
                    title = displayTitle,
                    message = "Staženo — klepnutím přehraješ offline",
                    kind = DownloadToastKind.COMPLETED,
                    playableEntry = completedEntry,
                    autoDismissMs = 6500L
                )
            }.onFailure { err ->
                activeDownloadJobs.remove(item.id)
                if (err is kotlinx.coroutines.CancellationException) return@onFailure
                val errMsg = err.message ?: err.toString()
                val finalList = _uiState.value.offlineDownloads.map {
                    if (it.itemId == item.id) {
                        it.copy(status = DownloadStatus.FAILED, errorMessage = errMsg)
                    } else {
                        it
                    }
                }
                _uiState.update { it.copy(offlineDownloads = finalList) }
                downloadStorage.saveIndex(finalList)
                downloadStorage.onDownloadFailed(item.id, displayTitle, errMsg)
                showDownloadToast(
                    itemId = item.id,
                    title = displayTitle,
                    message = "Chyba stahování: ${errMsg.take(80)}",
                    kind = DownloadToastKind.FAILED,
                    autoDismissMs = 6500L
                )
            }
        }
        activeDownloadJobs[item.id] = job
    }

    private fun showDownloadToast(
        itemId: String,
        title: String,
        message: String,
        kind: DownloadToastKind,
        playableEntry: OfflineDownloadItem? = null,
        autoDismissMs: Long = 4500L
    ) {
        downloadToastJob?.cancel()
        val toast = DownloadToast(
            id = ++downloadToastCounter,
            itemId = itemId,
            title = title,
            message = message,
            kind = kind,
            playableEntry = playableEntry
        )
        _uiState.update { it.copy(downloadToast = toast) }
        downloadToastJob = scope.launch {
            delay(autoDismissMs)
            _uiState.update { state ->
                if (state.downloadToast?.id == toast.id) state.copy(downloadToast = null) else state
            }
        }
    }

    fun dismissDownloadToast() {
        downloadToastJob?.cancel()
        downloadToastJob = null
        _uiState.update { it.copy(downloadToast = null) }
    }

    fun cancelOrDeleteDownload(itemId: String) {
        activeDownloadJobs.remove(itemId)?.cancel()
        downloadStorage.onDownloadCancelled(itemId)
        val target = _uiState.value.offlineDownloads.firstOrNull { it.itemId == itemId }
        if (target != null) {
            downloadStorage.deleteFile(target.filePath)
        }
        scope.launch {
            val remaining = _uiState.value.offlineDownloads.filterNot { it.itemId == itemId }
            _uiState.update { state ->
                state.copy(
                    offlineDownloads = remaining,
                    downloadToast = if (state.downloadToast?.itemId == itemId) null else state.downloadToast
                )
            }
            downloadStorage.saveIndex(remaining)
        }
    }

    fun openDownloadDirectory() {
        downloadStorage.openDownloadDirectory()
    }

    fun pickDownloadDirectory() {
        downloadStorage.pickDownloadDirectory { result ->
            result.onSuccess { newPath ->
                _uiState.update {
                    it.copy(
                        downloadDirectoryPath = newPath,
                        canOpenDownloadDirectory = downloadStorage.canOpenDirectory,
                        hasCustomDownloadDirectory = downloadStorage.hasCustomDirectory,
                        errorBanner = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorBanner = err.message ?: "Nepodařilo se vybrat složku pro stahování.")
                }
            }
        }
    }

    fun resetDownloadDirectory() {
        downloadStorage.resetDownloadDirectory { defaultPath ->
            _uiState.update {
                it.copy(
                    downloadDirectoryPath = defaultPath,
                    canOpenDownloadDirectory = downloadStorage.canOpenDirectory,
                    hasCustomDownloadDirectory = downloadStorage.hasCustomDirectory
                )
            }
        }
    }

    fun playOfflineDownload(entry: OfflineDownloadItem) {
        if (!downloadStorage.fileExists(entry.filePath)) {
            _uiState.update { it.copy(errorBanner = "Stažený soubor už na disku neexistuje.") }
            return
        }
        val session = _uiState.value.session ?: ServerSession(
            serverUrl = "http://localhost",
            userId = "offline",
            username = "Offline",
            accessToken = ""
        )
        val localSession = session.copy(isUsingRemoteUrl = false, remoteAuthToken = "")
        val offlineItem = EmbyItem(
            id = entry.itemId,
            name = entry.title,
            type = entry.type,
            seriesName = entry.seriesName
        )
        val fileUrl = when {
            entry.filePath.startsWith("content://") -> entry.filePath
            entry.filePath.startsWith("file://") -> entry.filePath
            else -> "file://${entry.filePath.replace('\\', '/')}"
        }
        val resolved = cz.sferaplay.emby.ResolvedPlayback(
            item = offlineItem,
            mediaSource = cz.sferaplay.model.EmbyMediaSource(
                id = "offline-${entry.itemId}",
                name = "Offline soubor",
                container = entry.container
            ),
            streamUrl = fileUrl,
            playbackMethod = cz.sferaplay.model.PlaybackMethod.DIRECT_PLAY,
            playSessionId = null,
            selectedAudioStreamIndex = null,
            selectedSubtitleStreamIndex = null,
            isPassthroughEligible = false,
            audioCodec = null,
            videoCodec = null,
            startPositionMs = 0L
        )
        playerController.play(
            resolved = resolved,
            session = localSession,
            audioSettings = _uiState.value.audioSettings,
            playbackSettings = _uiState.value.playbackSettings
        )
    }

    fun playLocalOrSmbFile(title: String, streamUrl: String, container: String?) {
        val session = _uiState.value.session ?: ServerSession(
            serverUrl = "http://localhost",
            userId = "local",
            username = "Local",
            accessToken = ""
        )
        val localSession = session.copy(isUsingRemoteUrl = false, remoteAuthToken = "")
        val itemType = when (container?.lowercase()) {
            "mp3", "flac", "aac", "m4a", "ogg", "opus", "wav", "wma", "ac3", "dts", "eac3" -> "Audio"
            else -> "Movie"
        }
        val mediaItem = EmbyItem(
            id = "fm-${streamUrl.hashCode()}",
            name = title,
            type = itemType
        )
        val resolved = cz.sferaplay.emby.ResolvedPlayback(
            item = mediaItem,
            mediaSource = cz.sferaplay.model.EmbyMediaSource(
                id = "fm-src-${streamUrl.hashCode()}",
                name = if (streamUrl.startsWith("http://127.0.0.1")) "SMB síťový soubor" else "Lokální soubor",
                container = container
            ),
            streamUrl = streamUrl,
            playbackMethod = cz.sferaplay.model.PlaybackMethod.DIRECT_PLAY,
            playSessionId = null,
            selectedAudioStreamIndex = null,
            selectedSubtitleStreamIndex = null,
            isPassthroughEligible = false,
            audioCodec = null,
            videoCodec = null,
            startPositionMs = 0L
        )
        playerController.play(
            resolved = resolved,
            session = localSession,
            audioSettings = _uiState.value.audioSettings,
            playbackSettings = _uiState.value.playbackSettings
        )
    }

    fun toggleWatched(item: EmbyItem) {
        val session = _uiState.value.session ?: return
        val newPlayed = !(item.userData?.played ?: false)
        scope.launch {
            runCatching { apiClient.markPlayed(session, item.id, newPlayed) }
                .onSuccess {
                    updateItemInState(item.id) { current ->
                        val base = current.userData ?: EmbyUserData()
                        current.copy(
                            userData = base.copy(
                                played = newPlayed,
                                playbackPositionTicks = if (newPlayed) 0L else base.playbackPositionTicks,
                                playedPercentage = if (newPlayed) 100.0 else 0.0
                            )
                        )
                    }
                }
        }
    }

    fun toggleFavorite(item: EmbyItem) {
        val session = _uiState.value.session ?: return
        val newFav = !(item.userData?.isFavorite ?: false)
        scope.launch {
            runCatching { apiClient.markFavorite(session, item.id, newFav) }
                .onSuccess {
                    val updatedItem = item.copy(
                        userData = (item.userData ?: EmbyUserData()).copy(isFavorite = newFav)
                    )
                    updateItemInState(item.id) { current ->
                        val base = current.userData ?: EmbyUserData()
                        current.copy(userData = base.copy(isFavorite = newFav))
                    }
                    _uiState.update { state ->
                        val newAllFavs = if (newFav) {
                            listOf(updatedItem) + state.allFavoriteItems.filterNot { it.id == item.id }
                        } else {
                            state.allFavoriteItems.filterNot { it.id == item.id }
                        }
                        val filteredFavs = applyLibrarySortAndFilter(
                            items = newAllFavs,
                            sortBy = state.librarySortBy,
                            onlyFavorites = false,
                            onlyUnwatched = state.libraryOnlyUnwatched,
                            textFilter = state.libraryTextFilter
                        )
                        val updatedPreviews = if (state.previewSectionsByLibraryId.containsKey(FAVORITES_PREVIEW_ID)) {
                            state.previewSectionsByLibraryId + (FAVORITES_PREVIEW_ID to buildFavoritesPreviewSections(newAllFavs))
                        } else {
                            state.previewSectionsByLibraryId
                        }
                        state.copy(
                            allFavoriteItems = newAllFavs,
                            favoriteItems = filteredFavs,
                            previewSectionsByLibraryId = updatedPreviews
                        )
                    }
                    showVoiceNotice(
                        if (newFav) "Přidáno do oblíbených: ${item.name}"
                        else "Odebráno z oblíbených: ${item.name}"
                    )
                }
        }
    }

    fun search(query: String, mediaTypeFilter: String? = null) {
        _uiState.update { it.copy(searchQuery = query) }
        val session = _uiState.value.session ?: return
        if (query.trim().length < 2) {
            _uiState.update { it.copy(searchResults = emptyList()) }
            return
        }
        val includeTypes = when {
            mediaTypeFilter.equals("BoxSet", ignoreCase = true) -> "BoxSet"
            mediaTypeFilter.equals("Series", ignoreCase = true) -> "Series"
            mediaTypeFilter.equals("Movie", ignoreCase = true) -> "Movie"
            mediaTypeFilter.equals("Episode", ignoreCase = true) -> "Episode,Series"
            else -> "Movie,Series,BoxSet,Episode,MusicAlbum,Audio"
        }
        scope.launch {
            _uiState.update { it.copy(isSearching = true) }
            val otherSessions = if (_uiState.value.playbackSettings.multiServerModeEnabled) {
                _uiState.value.savedSessions.filter { it.profileKey() != session.profileKey() }
            } else {
                emptyList()
            }
            val primaryItems = runCatching {
                val resp = apiClient.getItems(
                    session = session,
                    searchTerm = query.trim(),
                    includeItemTypes = includeTypes,
                    limit = 80
                )
                if (resp.items.isNotEmpty()) {
                    resp.items
                } else {
                    val pQuery = VoiceCommandProcessor.phoneticCzech(query)
                    val pTokens = pQuery.split(" ").filter { it.length >= 2 }.toSet()
                    val pool = runCatching {
                        apiClient.getItems(
                            session = session,
                            includeItemTypes = includeTypes,
                            limit = 1000
                        ).items
                    }.getOrDefault(emptyList())
                    pool.filter { item ->
                        val pName = VoiceCommandProcessor.phoneticCzech(item.name)
                        val pOrig = VoiceCommandProcessor.phoneticCzech(item.originalTitle.orEmpty())
                        val tokens = (pName.split(" ") + pOrig.split(" ")).filter { it.length >= 2 }.toSet()
                        (pQuery.isNotBlank() && (pName.contains(pQuery) || pOrig.contains(pQuery))) ||
                            (pTokens.isNotEmpty() && tokens.containsAll(pTokens))
                    }
                }
            }.getOrDefault(emptyList())

            val extraBadges = mutableMapOf<String, String>()
            val extraItems = if (otherSessions.isNotEmpty()) {
                coroutineScope {
                    otherSessions.map { other ->
                        async {
                            withTimeoutOrNull(4_000L) {
                                runCatching {
                                    val found = apiClient.getItems(
                                        session = other,
                                        searchTerm = query.trim(),
                                        includeItemTypes = includeTypes,
                                        limit = 40
                                    ).items
                                    other to found
                                }.getOrNull()
                            }
                        }
                    }.awaitAll().filterNotNull()
                }.flatMap { (other, found) ->
                    val lbl = other.effectiveLabel()
                    found.forEach { item ->
                        if (primaryItems.none { it.id == item.id }) {
                            multiServerOriginByItemId[item.id] = other
                            extraBadges[item.id] = lbl
                        }
                    }
                    found
                }
            } else {
                emptyList()
            }

            val merged = (primaryItems + extraItems).distinctBy { it.id }
            _uiState.update {
                it.copy(
                    searchResults = merged,
                    multiServerBadgeByItemId = it.multiServerBadgeByItemId + extraBadges,
                    isSearching = false
                )
            }
        }
    }

    fun startVoiceSearch() {
        startVoiceSearchInternal(directYouTubeSearch = false)
    }

    fun startYouTubeVoiceSearch() {
        startVoiceSearchInternal(directYouTubeSearch = true)
    }

    private fun startVoiceSearchInternal(directYouTubeSearch: Boolean) {
        if (!voiceSearchController.isSupported) {
            _uiState.update { it.copy(errorBanner = "Hlasové vyhledávání není na tomto zařízení dostupné.") }
            return
        }
        if (_uiState.value.isVoiceListening) {
            if (_uiState.value.aiSettings.isGeminiAudioReady() && voiceSearchController.supportsDirectAudioRecording && !directYouTubeSearch) {
                voiceSearchController.finishAudioRecordingIfActive()
            } else {
                voiceSearchController.cancelVoiceSearch()
                _uiState.update { it.copy(isVoiceListening = false, voiceStatusMessage = null) }
            }
            return
        }
        voiceNoticeJob?.cancel()
        val useDirectGeminiAudio = !directYouTubeSearch &&
            _uiState.value.aiSettings.isGeminiAudioReady() &&
            voiceSearchController.supportsDirectAudioRecording

        _uiState.update { it.copy(isVoiceListening = true, errorBanner = null) }

        if (useDirectGeminiAudio) {
            voiceSearchController.startAudioRecording(
                onAudioReady = { clip ->
                    _uiState.update { it.copy(isVoiceListening = false, voiceStatusMessage = "Gemini AI přemýšlí…") }
                    submitGeminiAudioClip(clip, openedFromDialog = _uiState.value.aiAssistantState.isOpen)
                },
                onError = { errMsg ->
                    _uiState.update {
                        it.copy(
                            isVoiceListening = false,
                            voiceStatusMessage = null,
                            errorBanner = errMsg.ifBlank { null }
                        )
                    }
                }
            )
            return
        }

        voiceSearchController.startVoiceSearch(
            onResult = { spokenText ->
                _uiState.update { it.copy(isVoiceListening = false, voiceStatusMessage = null) }
                if (directYouTubeSearch) {
                    val query = stripYouTubeVoicePrefix(spokenText)
                    if (query.isNotBlank()) {
                        youTubeController.search(query)
                        showVoiceNotice("YouTube: „$query“")
                    }
                } else if (_uiState.value.aiAssistantState.isOpen) {
                    val norm = VoiceCommandProcessor.normalizeCzech(spokenText)
                    if (norm in setOf("zavrit", "zpet", "konec")) {
                        dismissAiAssistantDialog()
                    } else {
                        submitAiQuery(spokenText, openedFromDialog = true)
                    }
                } else {
                    handleVoiceCommand(spokenText)
                }
            },
            onError = { errMsg ->
                _uiState.update {
                    it.copy(
                        isVoiceListening = false,
                        voiceStatusMessage = null,
                        errorBanner = errMsg.ifBlank { null }
                    )
                }
            }
        )
    }

    private fun submitGeminiAudioClip(clip: cz.sferaplay.voice.RecordedVoiceClip, openedFromDialog: Boolean) {
        val currentState = _uiState.value
        val session = currentState.session ?: run {
            _uiState.update { it.copy(voiceStatusMessage = null) }
            return
        }
        scope.launch {
            val catalog = withContext(Dispatchers.Default) {
                (currentState.allLibraryItems + currentState.homeSections.flatMap { it.items })
                    .distinctBy { it.id }
                    .take(120)
            }
            val tasteProfile = withContext(Dispatchers.Default) { UserTasteProfile.fromCatalog(catalog) }
            val candidates = catalog.take(60).map { cz.sferaplay.voice.ScoredCatalogItem(item = it, score = 1, matchedReasons = emptyList()) }
            val context = AiScreenContext(
                currentScreen = when (currentState.currentRoute) {
                    is AppRoute.Home -> "Home"
                    is AppRoute.Library -> "Library"
                    is AppRoute.Detail -> "Detail"
                    is AppRoute.Seasons -> "Series"
                    is AppRoute.Episodes -> "Episodes"
                    is AppRoute.Search -> "Search"
                    is AppRoute.Favorites -> "Favorites"
                    is AppRoute.Settings -> "Settings"
                    is AppRoute.ServerAdmin -> "Server Admin"
                    is AppRoute.SystemControls -> "System Controls"
                    is AppRoute.YouTube -> "YouTube"
                    is AppRoute.Apps -> "Apps"
                    is AppRoute.FileManager -> "File Manager"
                    is AppRoute.Weather -> "Weather"
                },
                focusedItemId = currentFocusedItem(currentState)?.id,
                focusedItemName = currentFocusedItem(currentState)?.name,
                isPlayerActive = playerState.value.isActive,
                playingItemName = playerState.value.currentItem?.name,
                responseLanguage = resolveAiResponseLanguage(currentState.playbackSettings.appLanguage)
            )

            runCatching {
                aiAssistantClient.askAssistantWithAudio(
                    settings = currentState.aiSettings,
                    audioBytes = clip.bytes,
                    mimeType = clip.mimeType,
                    history = currentState.aiAssistantState.messages.takeLast(6).map {
                        AiChatTurn(
                            isUser = it.isUser,
                            text = it.text,
                            recommendedTitles = it.recommendedTitles
                        )
                    },
                    libraries = currentState.libraries,
                    candidates = candidates,
                    context = context,
                    tasteProfile = tasteProfile
                )
            }.onSuccess { decision ->
                _uiState.update { it.copy(voiceStatusMessage = null) }
                val extra = if (decision.suggestedTitles.isNotEmpty()) {
                    searchTitlesOnServer(session, decision.suggestedTitles, catalog)
                } else {
                    emptyList()
                }
                val known = (catalog + extra).distinctBy { it.id }
                applyAiDecision(
                    decision = decision,
                    allKnownItems = known,
                    itemMap = known.associateBy { it.id },
                    openedFromDialog = openedFromDialog,
                    warningMessage = null
                )
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        voiceStatusMessage = null,
                        errorBanner = "Gemini hlas: ${err.message ?: err.javaClass.simpleName}"
                    )
                }
            }
        }
    }

    private fun stripYouTubeVoicePrefix(raw: String): String {
        val trimmed = raw.trim().trimEnd('.', '!', '?')
        val lower = VoiceCommandProcessor.normalizeCzech(trimmed)
        val prefixes = listOf(
            "vyhledej na youtube ",
            "najdi na youtube ",
            "hledej na youtube ",
            "pust na youtube ",
            "na youtube ",
            "vyhledej ",
            "najdi ",
            "hledej "
        )
        for (prefix in prefixes) {
            if (lower.startsWith(prefix) && trimmed.length > prefix.length) {
                return trimmed.substring(prefix.length).trim()
            }
        }
        return trimmed
    }

    private fun showVoiceNotice(message: String) {
        voiceNoticeJob?.cancel()
        _uiState.update { it.copy(voiceStatusMessage = message) }
        voiceNoticeJob = scope.launch {
            delay(2800L)
            if (!_uiState.value.isVoiceListening) {
                _uiState.update {
                    if (it.voiceStatusMessage == message) it.copy(voiceStatusMessage = null) else it
                }
            }
        }
    }

    fun stopPlayback() {
        val wasActive = playerState.value.isActive
        playerBackIntercept = null
        autoPlayStreakCount = 0
        clearStillWatchingPrompt()
        playbackQueue = emptyList()
        _uiState.update {
            it.copy(
                nextQueueItem = null,
                playbackQualityOverride = null,
                playbackNotice = null
            )
        }
        playerController.stop()
        if (!wasActive && _uiState.value.session != null) {
            previewLoadedAtMs.clear()
            loadHome()
        }
    }

    fun openAiAssistantDialog() {
        val aiSettings = _uiState.value.aiSettings
        val preset = AiProviderPreset.fromId(aiSettings.providerPreset)
        _uiState.update {
            it.copy(
                aiAssistantState = it.aiAssistantState.copy(
                    isOpen = true,
                    usingLlm = aiSettings.isLlmConfigured(),
                    providerLabel = if (aiSettings.isLlmConfigured()) {
                        "${preset.label} • ${aiSettings.modelName}"
                    } else {
                        VoiceAiRuntimeText.current.localProviderLabel
                    },
                    errorMessage = null
                )
            )
        }
    }

    fun dismissAiAssistantDialog() {
        _uiState.update {
            it.copy(aiAssistantState = it.aiAssistantState.copy(isOpen = false))
        }
    }

    fun clearAiConversation() {
        aiJob?.cancel()
        _uiState.update {
            it.copy(
                aiAssistantState = it.aiAssistantState.copy(
                    isThinking = false,
                    messages = emptyList(),
                    recommendations = emptyList(),
                    errorMessage = null
                )
            )
        }
    }

    fun submitAiQuery(query: String, openedFromDialog: Boolean = true) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        val session = _uiState.value.session ?: return
        val aiSettings = _uiState.value.aiSettings
        val llmReady = aiSettings.isLlmConfigured()
        val preset = AiProviderPreset.fromId(aiSettings.providerPreset)
        val rt = VoiceAiRuntimeText.current
        val providerLabel = if (llmReady) {
            "${preset.label} • ${aiSettings.modelName}"
        } else {
            rt.localProviderLabel
        }

        aiJob?.cancel()
        val existingHistory = _uiState.value.aiAssistantState.messages

        _uiState.update { state ->
            state.copy(
                aiAssistantState = state.aiAssistantState.copy(
                    isOpen = true,
                    isThinking = true,
                    thinkingStatus = rt.loadingCatalog,
                    usingLlm = llmReady,
                    providerLabel = providerLabel,
                    messages = state.aiAssistantState.messages + AiChatMessage(isUser = true, text = trimmed),
                    errorMessage = null
                )
            )
        }

        aiJob = scope.launch {
            val catalog = collectCatalogForAi(session)

            _uiState.update { state ->
                state.copy(
                    aiAssistantState = state.aiAssistantState.copy(
                        thinkingStatus = rt.searchingPlots(catalog.size)
                    )
                )
            }

            val (queryAnalysis, tasteProfile, initialSeedItems) = withContext(Dispatchers.Default) {
                val analysis = LocalCatalogRecommender.analyzeQuery(trimmed)
                val taste = UserTasteProfile.fromCatalog(catalog)
                val seeds = LocalCatalogRecommender.findSeedItems(analysis.similarToQuery, catalog)
                Triple(analysis, taste, seeds)
            }

            // For "similar to X" queries, also ask Emby's native /Items/{id}/Similar endpoint
            val embySimilarIds = LinkedHashSet<String>()
            var mergedCatalog = catalog
            if (initialSeedItems.isNotEmpty()) {
                _uiState.update { state ->
                    state.copy(
                        aiAssistantState = state.aiAssistantState.copy(
                            thinkingStatus = rt.searchingSimilarOnServer
                        )
                    )
                }
                val fetchedSimilar = mutableListOf<EmbyItem>()
                for (seed in initialSeedItems.take(2)) {
                    val sim = runCatching {
                        withTimeoutOrNull(4_000L) {
                            apiClient.getSimilarItems(session = session, itemId = seed.id, limit = 24)
                        } ?: emptyList()
                    }.getOrDefault(emptyList())
                    sim.forEach { embySimilarIds.add(it.id) }
                    fetchedSimilar.addAll(sim)
                }
                if (fetchedSimilar.isNotEmpty()) {
                    mergedCatalog = (mergedCatalog + fetchedSimilar).distinctBy { it.id }
                }
            }

            val localCandidates = withContext(Dispatchers.Default) {
                LocalCatalogRecommender.scoreCatalog(
                    query = trimmed,
                    items = mergedCatalog,
                    maxResults = 75,
                    tasteProfile = tasteProfile,
                    similarSeedItems = initialSeedItems,
                    embySimilarIds = embySimilarIds
                )
            }
            val strongLocalCount = localCandidates.count { scored ->
                if (queryAnalysis.conceptCount >= 2) scored.conceptHits >= 2 else scored.conceptHits >= 1
            }

            // If local Emby overviews/similarity/taste already yielded enough strong matches, skip web lookup.
            var webCandidates: List<WebMovieCandidate> = emptyList()
            val shouldSearchWeb = !queryAnalysis.isOpenEndedRecommendation &&
                initialSeedItems.isEmpty() &&
                strongLocalCount < 4 &&
                queryAnalysis.webKeywords.isNotEmpty()
            val candidates = if (shouldSearchWeb) {
                _uiState.update { state ->
                    state.copy(
                        aiAssistantState = state.aiAssistantState.copy(
                            thinkingStatus = rt.supplementingWeb
                        )
                    )
                }
                webCandidates = runCatching {
                    withTimeoutOrNull(7_000L) {
                        webMovieSearchClient.searchByPlot(queryAnalysis.webKeywords, trimmed)
                    } ?: emptyList()
                }.getOrDefault(emptyList())
                val webTitleHits = searchTitlesOnServer(
                    session = session,
                    titles = webCandidates.map { it.title }.take(10),
                    existingCatalog = mergedCatalog
                )
                withContext(Dispatchers.Default) {
                    mergedCatalog = (mergedCatalog + webTitleHits).distinctBy { it.id }
                    LocalCatalogRecommender.scoreCatalog(
                        query = trimmed,
                        items = mergedCatalog,
                        webCandidates = webCandidates,
                        maxResults = 75,
                        tasteProfile = tasteProfile,
                        similarSeedItems = initialSeedItems,
                        embySimilarIds = embySimilarIds
                    )
                }
            } else {
                localCandidates
            }

            if (llmReady) {
                _uiState.update { state ->
                    state.copy(
                        aiAssistantState = state.aiAssistantState.copy(
                            thinkingStatus = rt.aiEvaluating
                        )
                    )
                }
            }

            val currentState = _uiState.value
            val context = AiScreenContext(
                currentScreen = when (val r = currentState.currentRoute) {
                    is AppRoute.Home -> "Home"
                    is AppRoute.Favorites -> "Favorites"
                    is AppRoute.Library -> "Library ${r.title}"
                    is AppRoute.Seasons -> "Seasons of ${r.seriesName}"
                    is AppRoute.Episodes -> "Episodes ${r.seriesName} / ${r.seasonName}"
                    is AppRoute.Detail -> "Detail ${currentState.detailItem?.name ?: ""}"
                    is AppRoute.Search -> "Search"
                    is AppRoute.Settings -> "Settings"
                    is AppRoute.ServerAdmin -> "Server Admin"
                    is AppRoute.SystemControls -> "System Controls"
                    is AppRoute.YouTube -> "YouTube"
                    is AppRoute.Apps -> "Apps"
                    is AppRoute.FileManager -> "File Manager"
                    is AppRoute.Weather -> "Weather"
                },
                focusedItemId = currentFocusedItem(currentState)?.id,
                focusedItemName = currentFocusedItem(currentState)?.name,
                isPlayerActive = playerState.value.isActive,
                playingItemName = playerState.value.currentItem?.name,
                responseLanguage = resolveAiResponseLanguage(currentState.playbackSettings.appLanguage)
            )

            var llmError: String? = null
            val decision: AiDecisionDto = if (llmReady) {
                runCatching {
                    aiAssistantClient.askAssistant(
                        settings = aiSettings,
                        userPrompt = trimmed,
                        history = existingHistory.map {
                            AiChatTurn(
                                isUser = it.isUser,
                                text = it.text,
                                recommendedTitles = it.recommendedTitles
                            )
                        },
                        libraries = currentState.libraries,
                        candidates = candidates,
                        context = context,
                        tasteProfile = tasteProfile,
                        analysisSummary = queryAnalysis.toConstraintSummary()
                    )
                }.getOrElse { err ->
                    llmError = rt.llmFallbackWarning(err.message ?: err.toString())
                    withContext(Dispatchers.Default) {
                        LocalCatalogRecommender.buildLocalRecommendationDecision(
                            query = trimmed,
                            items = mergedCatalog,
                            webCandidates = webCandidates,
                            hasLlmConfigured = true,
                            tasteProfile = tasteProfile,
                            similarSeedItems = initialSeedItems,
                            embySimilarIds = embySimilarIds
                        )
                    }
                }
            } else {
                withContext(Dispatchers.Default) {
                    LocalCatalogRecommender.buildLocalRecommendationDecision(
                        query = trimmed,
                        items = mergedCatalog,
                        webCandidates = webCandidates,
                        hasLlmConfigured = false,
                        tasteProfile = tasteProfile,
                        similarSeedItems = initialSeedItems,
                        embySimilarIds = embySimilarIds
                    )
                }
            }

            val extraFoundForSuggestions = if (decision.suggestedTitles.isNotEmpty()) {
                _uiState.update { state ->
                    state.copy(
                        aiAssistantState = state.aiAssistantState.copy(
                            thinkingStatus = rt.verifyingSuggestions
                        )
                    )
                }
                searchTitlesOnServer(session, decision.suggestedTitles, mergedCatalog)
            } else {
                emptyList()
            }

            val (allKnownItems, itemMap) = withContext(Dispatchers.Default) {
                val known = (mergedCatalog + extraFoundForSuggestions).distinctBy { it.id }
                known to known.associateBy { it.id }
            }

            applyAiDecision(
                decision = decision,
                allKnownItems = allKnownItems,
                itemMap = itemMap,
                openedFromDialog = openedFromDialog,
                warningMessage = llmError
            )
        }
    }

    private fun resolveAiResponseLanguage(langCode: String): String = when (langCode.lowercase()) {
        "cs" -> "Czech"
        "sk" -> "Slovak"
        "de" -> "German"
        "pl" -> "Polish"
        "es" -> "Spanish"
        "fr" -> "French"
        "uk" -> "Ukrainian"
        "ru" -> "Russian"
        "en" -> "English"
        else -> "Czech (or match the user's message language)"
    }

    private suspend fun collectCatalogForAi(session: ServerSession): List<EmbyItem> {
        val state = _uiState.value
        val byId = LinkedHashMap<String, EmbyItem>()
        fun addItems(items: List<EmbyItem>) {
            for (item in items) {
                val prev = byId[item.id]
                if (prev == null) {
                    byId[item.id] = item
                } else {
                    val prevRichness = (if (!prev.overview.isNullOrBlank()) 2 else 0) + (if (prev.people.isNotEmpty()) 3 else 0) + (if (prev.tags.isNotEmpty()) 1 else 0)
                    val newRichness = (if (!item.overview.isNullOrBlank()) 2 else 0) + (if (item.people.isNotEmpty()) 3 else 0) + (if (item.tags.isNotEmpty()) 1 else 0)
                    if (newRichness > prevRichness) {
                        byId[item.id] = item
                    }
                }
            }
        }

        addItems(state.allLibraryItems)
        state.homeSections.forEach { addItems(it.items) }
        addItems(state.searchResults)

        val allLibs = state.libraries.ifEmpty {
            runCatching { apiClient.getLibraries(session) }.getOrDefault(emptyList())
        }
        // Skip virtual 'boxsets' / Kolekce folders because their movies are already synced from 'movies'
        // libraries and Emby virtual boxset queries with Recursive=true can hang or repeat items.
        val mediaLibs = allLibs.filter { lib ->
            val cType = lib.collectionType?.lowercase()
            cType == "movies" || cType == "tvshows" ||
                (cType == null && !lib.name.equals("Kolekce", ignoreCase = true) && !lib.name.equals("Collections", ignoreCase = true))
        }

        val nowMs = Clock.System.now().toEpochMilliseconds()
        val aiCacheTtlMs = 24L * 60L * 60L * 1000L

        for (lib in mediaLibs) {
            val cacheKey = libraryCacheKey(session, lib.id)
            val aiCacheKey = "${cacheKey}__ai"
            // Prefer the dedicated AI cache (which includes People, Tags, RunTimeTicks & Overview)
            val aiCached = cacheStorage.loadLibrary(aiCacheKey)
            val hasFreshRichAiCache = aiCached != null &&
                aiCached.items.isNotEmpty() &&
                (nowMs - aiCached.savedAtEpochMs) < aiCacheTtlMs &&
                aiCached.items.any { it.people.isNotEmpty() || !it.overview.isNullOrBlank() }

            if (hasFreshRichAiCache) {
                withContext(Dispatchers.Default) { addItems(aiCached.items) }
            } else {
                // Seed immediately from stale cache if available so fallback is never empty if offline
                if (aiCached != null && aiCached.items.isNotEmpty()) {
                    withContext(Dispatchers.Default) { addItems(aiCached.items) }
                } else {
                    cacheStorage.loadLibrary(cacheKey)?.items?.takeIf { it.isNotEmpty() }?.let {
                        withContext(Dispatchers.Default) { addItems(it) }
                    }
                }
                _uiState.update { s ->
                    s.copy(
                        aiAssistantState = s.aiAssistantState.copy(
                            thinkingStatus = VoiceAiRuntimeText.current.syncingLibrary(lib.name)
                        )
                    )
                }
                val itemTypes = when (lib.collectionType?.lowercase()) {
                    "movies" -> "Movie,BoxSet"
                    "tvshows" -> "Series"
                    else -> "Movie,Series"
                }
                val fullList = runCatching {
                    withTimeoutOrNull(20_000L) {
                        apiClient.getAllItems(
                            session = session,
                            parentId = lib.id,
                            includeItemTypes = itemTypes,
                            sortBy = "SortName",
                            sortOrder = "Ascending",
                            pageSize = 500,
                            fields = EmbyApiClient.AI_CATALOG_FIELDS
                        ) { loaded, total ->
                            _uiState.update { s ->
                                s.copy(
                                    aiAssistantState = s.aiAssistantState.copy(
                                        thinkingStatus = VoiceAiRuntimeText.current.syncingProgress(lib.name, loaded.size, total)
                                    )
                                )
                            }
                        }
                    } ?: emptyList()
                }.getOrDefault(emptyList())
                if (fullList.isNotEmpty()) {
                    withContext(Dispatchers.Default) { addItems(fullList) }
                    cacheStorage.saveLibrary(
                        aiCacheKey,
                        CachedLibraryData(
                            savedAtEpochMs = nowMs,
                            totalCount = fullList.size,
                            items = fullList
                        )
                    )
                }
            }
        }
        return byId.values.toList()
    }

    private suspend fun searchTitlesOnServer(
        session: ServerSession,
        titles: List<String>,
        existingCatalog: List<EmbyItem>
    ): List<EmbyItem> = withContext(Dispatchers.Default) {
        if (titles.isEmpty()) return@withContext emptyList()
        val found = LinkedHashMap<String, EmbyItem>()
        for (title in titles.distinct().take(10)) {
            if (title.trim().length < 2) continue
            val localMatches = existingCatalog.filter { item ->
                item.type in setOf("Movie", "Series", "BoxSet") &&
                    LocalCatalogRecommender.matchesSuggestedTitle(item, title)
            }
            if (localMatches.isNotEmpty()) {
                localMatches.take(3).forEach { found[it.id] = it }
            } else {
                val remote = runCatching {
                    apiClient.getItems(
                        session = session,
                        searchTerm = title,
                        includeItemTypes = "Movie,Series,BoxSet",
                        limit = 8,
                        fields = EmbyApiClient.AI_CATALOG_FIELDS
                    ).items
                }.getOrDefault(emptyList())
                remote.filter { LocalCatalogRecommender.matchesSuggestedTitle(it, title) }
                    .take(3)
                    .forEach { found[it.id] = it }
            }
        }
        found.values.toList()
    }

    private fun applyAiDecision(
        decision: AiDecisionDto,
        allKnownItems: List<EmbyItem>,
        itemMap: Map<String, EmbyItem>,
        openedFromDialog: Boolean,
        warningMessage: String?
    ) {
        val resolvedById = LinkedHashMap<String, AiRecommendationItem>()

        val rt = VoiceAiRuntimeText.current
        // 1. Direct recommendations returned by LLM / Local recommender
        decision.recommendations.forEach { rec ->
            val found = itemMap[rec.itemId] ?: return@forEach
            resolvedById[found.id] = AiRecommendationItem(
                item = found,
                reason = rec.reason.ifBlank {
                    found.genres.take(3).joinToString(", ").ifBlank { rt.reasonFromServer }
                }
            )
        }

        // 2. Match suggestedTitles against all known server items using word-boundary-safe matching
        for (suggested in decision.suggestedTitles) {
            if (suggested.trim().length < 2) continue
            val matches = allKnownItems.filter { item ->
                item.type in setOf("Movie", "Series", "BoxSet") &&
                    LocalCatalogRecommender.matchesSuggestedTitle(item, suggested)
            }.sortedByDescending { it.communityRating ?: 0f }

            matches.take(2).forEach { match ->
                if (!resolvedById.containsKey(match.id)) {
                    val genres = match.genres.take(3).joinToString(", ")
                    val rating = match.communityRating?.let { "★ ${((it * 10).toInt() / 10.0)}" }
                    val reason = listOfNotNull(
                        rt.reasonTipMatch(suggested),
                        genres.takeIf { it.isNotBlank() },
                        rating
                    ).joinToString(" • ")
                    resolvedById[match.id] = AiRecommendationItem(item = match, reason = reason)
                }
            }
        }

        val resolvedRecs = resolvedById.values.toList().take(50)

        val replyText = if (decision.action == "recommend" && resolvedRecs.isEmpty() && decision.suggestedTitles.isNotEmpty()) {
            val tipList = decision.suggestedTitles.take(6).joinToString(", ")
            val baseReply = decision.reply.takeIf { it.isNotBlank() } ?: tipList
            "$baseReply${rt.replySuggestedNotFound(tipList)}"
        } else {
            decision.reply.ifBlank {
                if (resolvedRecs.isNotEmpty()) rt.replyDefaultRecs else rt.replyDone
            }
        }

        val isNavOrPlayerAction = decision.action in setOf(
            "navigate_home", "navigate_back", "open_settings", "open_search", "logout", "refresh",
            "open_weather", "open_youtube", "open_file_manager", "open_apps", "open_favorites",
            "open_server_admin", "open_system_controls",
            "open_library", "filter_library", "play_item", "open_detail", "mark_watched",
            "toggle_favorite", "player_pause", "player_resume", "player_stop", "player_next",
            "player_seek", "player_audio", "player_subtitle", "search"
        )

        val rememberedTitles = resolvedRecs.take(20).map { rec ->
            val yr = rec.item.productionYear?.toString()?.let { " ($it)" }.orEmpty()
            "${rec.item.name}$yr"
        }

        _uiState.update { state ->
            state.copy(
                aiAssistantState = state.aiAssistantState.copy(
                    isOpen = if (isNavOrPlayerAction && !openedFromDialog) false else true,
                    isThinking = false,
                    thinkingStatus = null,
                    messages = state.aiAssistantState.messages + AiChatMessage(
                        isUser = false,
                        text = replyText,
                        recommendedTitles = rememberedTitles
                    ),
                    recommendations = if (decision.action == "recommend" || decision.action == "clarify") {
                        resolvedRecs
                    } else if (resolvedRecs.isNotEmpty()) {
                        resolvedRecs
                    } else {
                        state.aiAssistantState.recommendations
                    },
                    errorMessage = warningMessage
                )
            )
        }

        if (isNavOrPlayerAction) {
            showVoiceNotice("AI: $replyText")
        }

        when (decision.action) {
            "navigate_home" -> {
                if (playerState.value.isActive) stopPlayback()
                navigateTo(AppRoute.Home, addToBackStack = false)
            }
            "navigate_back" -> navigateBack()
            "open_settings" -> {
                if (playerState.value.isActive) stopPlayback()
                decision.settingsCategory?.takeIf { it.isNotBlank() }?.let { onOpenSettingsCategory?.invoke(it) }
                navigateTo(AppRoute.Settings)
            }
            "open_weather" -> {
                if (playerState.value.isActive) stopPlayback()
                navigateTo(AppRoute.Weather)
            }
            "open_youtube" -> {
                if (playerState.value.isActive) stopPlayback()
                navigateTo(AppRoute.YouTube)
                decision.searchQuery?.takeIf { it.isNotBlank() }?.let(youTubeController::search)
            }
            "open_file_manager" -> {
                if (playerState.value.isActive) stopPlayback()
                navigateTo(AppRoute.FileManager)
            }
            "open_apps" -> {
                if (playerState.value.isActive) stopPlayback()
                navigateTo(AppRoute.Apps)
            }
            "open_favorites" -> {
                if (playerState.value.isActive) stopPlayback()
                loadFavoritesLibrary()
                navigateTo(AppRoute.Favorites)
            }
            "open_server_admin" -> {
                if (playerState.value.isActive) stopPlayback()
                openServerAdmin()
            }
            "open_system_controls" -> {
                if (playerState.value.isActive) stopPlayback()
                if (systemControls.isSupported) navigateTo(AppRoute.SystemControls)
            }
            "open_search" -> {
                if (playerState.value.isActive) stopPlayback()
                navigateTo(AppRoute.Search)
            }
            "logout" -> logout()
            "refresh" -> when (val r = _uiState.value.currentRoute) {
                is AppRoute.Library -> loadLibrary(r.libraryId, r.collectionType, forceRefresh = true)
                is AppRoute.Favorites -> loadFavoritesLibrary()
                is AppRoute.Seasons -> loadSeriesSeasons(r.seriesId)
                is AppRoute.Episodes -> loadSeasonEpisodes(r.seriesId, r.seasonId)
                else -> loadHome()
            }
            "open_library" -> {
                if (playerState.value.isActive) stopPlayback()
                val libs = _uiState.value.libraries
                val lib = libs.firstOrNull { it.id == decision.libraryId }
                    ?: libs.firstOrNull { it.collectionType.equals("movies", ignoreCase = true) }
                    ?: libs.firstOrNull()
                if (lib != null) {
                    _uiState.update {
                        it.copy(
                            librarySortBy = decision.sortBy ?: "SortName",
                            libraryOnlyFavorites = decision.onlyFavorites ?: false,
                            libraryOnlyUnwatched = decision.onlyUnwatched ?: false,
                            libraryTextFilter = ""
                        )
                    }
                    navigateTo(AppRoute.Library(lib.id, lib.name, lib.collectionType))
                }
            }
            "filter_library" -> {
                val cur = _uiState.value
                updateLibraryFilters(
                    sortBy = decision.sortBy ?: cur.librarySortBy,
                    onlyFavorites = decision.onlyFavorites ?: cur.libraryOnlyFavorites,
                    onlyUnwatched = decision.onlyUnwatched ?: cur.libraryOnlyUnwatched,
                    textFilter = cur.libraryTextFilter
                )
            }
            "play_item" -> {
                val target = decision.itemId?.let { itemMap[it] }
                if (target != null) {
                    dismissAiAssistantDialog()
                    if (playerState.value.isActive) stopPlayback()
                    if (target.type.equals("Series", ignoreCase = true)) {
                        if (decision.seasonNumber != null || decision.episodeNumber != null) {
                            playSpecificEpisodeOfSeries(
                                series = target,
                                seasonNumber = decision.seasonNumber,
                                episodeNumber = decision.episodeNumber,
                                resumeFromSaved = true
                            )
                        } else {
                            openMediaItem(target)
                            showVoiceNotice("Otevírám seriál: ${target.name}")
                        }
                    } else {
                        openMediaItem(target)
                    }
                } else if (!decision.searchQuery.isNullOrBlank()) {
                    dismissAiAssistantDialog()
                    searchAndActOnBestMatch(
                        query = decision.searchQuery,
                        openInfoOnly = false,
                        resumeFromSaved = true,
                        mediaTypeHint = decision.mediaType,
                        seasonNumber = decision.seasonNumber,
                        episodeNumber = decision.episodeNumber
                    )
                }
            }
            "open_detail" -> {
                val target = decision.itemId?.let { itemMap[it] }
                if (target != null) {
                    dismissAiAssistantDialog()
                    openDetailedInfo(target)
                } else if (!decision.searchQuery.isNullOrBlank()) {
                    dismissAiAssistantDialog()
                    searchAndActOnBestMatch(
                        query = decision.searchQuery,
                        openInfoOnly = true,
                        resumeFromSaved = true,
                        mediaTypeHint = decision.mediaType,
                        seasonNumber = decision.seasonNumber,
                        episodeNumber = decision.episodeNumber
                    )
                }
            }
            "mark_watched" -> {
                val target = currentFocusedItem() ?: _uiState.value.detailItem
                if (target != null) {
                    val desired = decision.watched ?: true
                    if ((target.userData?.played == true) != desired) toggleWatched(target)
                }
            }
            "toggle_favorite" -> {
                val target = currentFocusedItem() ?: _uiState.value.detailItem
                if (target != null) toggleFavorite(target)
            }
            "player_pause" -> playerController.pause()
            "player_resume" -> playerController.resume()
            "player_stop" -> stopPlayback()
            "player_next" -> playNextInQueue()
            "player_seek" -> playerController.seekBy((decision.seekSeconds ?: 30L) * 1000L)
            "player_audio" -> decision.langCode?.let { lang ->
                val streams = playerState.value.resolvedPlayback?.mediaSource?.mediaStreams
                    ?.filter { it.type == "Audio" }.orEmpty()
                streams.firstOrNull { streamMatchesLang(it, lang) }?.let(::switchActiveAudioStream)
            }
            "player_subtitle" -> {
                val lang = decision.langCode
                if (lang == null || lang == "off") {
                    switchActiveSubtitleStream(null)
                } else {
                    val streams = playerState.value.resolvedPlayback?.mediaSource?.mediaStreams
                        ?.filter { it.type == "Subtitle" }.orEmpty()
                    streams.firstOrNull { streamMatchesLang(it, lang) }?.let(::switchActiveSubtitleStream)
                }
            }
            "search" -> {
                val q = decision.searchQuery.orEmpty()
                if (q.isNotBlank()) {
                    if (playerState.value.isActive) stopPlayback()
                    if (_uiState.value.currentRoute !is AppRoute.Search) navigateTo(AppRoute.Search)
                    search(q, mediaTypeFilter = decision.mediaType)
                }
            }
            else -> Unit
        }
    }

    fun handleVoiceCommand(spokenText: String) {
        val state = _uiState.value
        val isPlayerActive = playerState.value.isActive
        val isInLibraryScreen = state.currentRoute is AppRoute.Library
        val action = VoiceCommandProcessor.parse(
            rawTranscript = spokenText,
            isPlayerActive = isPlayerActive,
            libraries = state.libraries,
            isInLibraryScreen = isInLibraryScreen,
            alwaysUseAi = state.aiSettings.enabled && state.aiSettings.alwaysUseAiForVoice
        )

        when (action) {
            is VoiceAction.SwitchServer -> {
                val targetNorm = VoiceCommandProcessor.normalizeCzech(action.serverQuery)
                val match = state.savedSessions.firstOrNull { s ->
                    val labelNorm = VoiceCommandProcessor.normalizeCzech(s.effectiveLabel())
                    val nameNorm = VoiceCommandProcessor.normalizeCzech(s.serverName)
                    val kindNorm = VoiceCommandProcessor.normalizeCzech(s.serverKind.displayName)
                    val urlNorm = VoiceCommandProcessor.normalizeCzech(s.serverUrl)
                    labelNorm.contains(targetNorm) || nameNorm.contains(targetNorm) ||
                        kindNorm == targetNorm || urlNorm.contains(targetNorm)
                }
                if (match != null) {
                    showVoiceNotice("Přepínám na server: ${match.effectiveLabel()}")
                    switchSession(match)
                } else {
                    showVoiceNotice("Server „${action.serverQuery}“ nenalezen.")
                }
            }

            is VoiceAction.AskAiAssistant -> {
                submitAiQuery(action.query, openedFromDialog = false)
            }

            is VoiceAction.GoHome -> {
                if (isPlayerActive) stopPlayback()
                navigateTo(AppRoute.Home, addToBackStack = false)
                showVoiceNotice(VoiceAiRuntimeText.current.voiceHome)
            }

            is VoiceAction.GoBack -> {
                navigateBack()
                showVoiceNotice(VoiceAiRuntimeText.current.voiceBack)
            }

            is VoiceAction.OpenSettings -> {
                if (isPlayerActive) stopPlayback()
                action.categoryHint?.takeIf { it.isNotBlank() }?.let { onOpenSettingsCategory?.invoke(it) }
                navigateTo(AppRoute.Settings)
                showVoiceNotice(VoiceAiRuntimeText.current.voiceSettings)
            }

            is VoiceAction.OpenWeather -> {
                if (isPlayerActive) stopPlayback()
                navigateTo(AppRoute.Weather)
                showVoiceNotice("Počasí")
            }

            is VoiceAction.OpenYouTube -> {
                if (isPlayerActive) stopPlayback()
                navigateTo(AppRoute.YouTube)
                action.query?.takeIf { it.isNotBlank() }?.let(youTubeController::search)
                showVoiceNotice(if (action.query.isNullOrBlank()) "YouTube" else "YouTube: ${action.query}")
            }

            is VoiceAction.OpenFileManager -> {
                if (isPlayerActive) stopPlayback()
                navigateTo(AppRoute.FileManager)
                showVoiceNotice("Správce souborů")
            }

            is VoiceAction.OpenApps -> {
                if (isPlayerActive) stopPlayback()
                navigateTo(AppRoute.Apps)
                showVoiceNotice("Aplikace")
            }

            is VoiceAction.OpenFavorites -> {
                if (isPlayerActive) stopPlayback()
                loadFavoritesLibrary()
                navigateTo(AppRoute.Favorites)
                showVoiceNotice(VoiceAiRuntimeText.current.voiceFavorites)
            }

            is VoiceAction.OpenServerAdmin -> {
                if (isPlayerActive) stopPlayback()
                openServerAdmin()
            }

            is VoiceAction.OpenSystemControls -> {
                if (isPlayerActive) stopPlayback()
                if (systemControls.isSupported) navigateTo(AppRoute.SystemControls)
            }

            is VoiceAction.OpenSearch -> {
                if (isPlayerActive) stopPlayback()
                if (state.currentRoute !is AppRoute.Search) {
                    navigateTo(AppRoute.Search)
                }
                showVoiceNotice(VoiceAiRuntimeText.current.voiceSearch)
            }

            is VoiceAction.Logout -> {
                showVoiceNotice(VoiceAiRuntimeText.current.voiceLogout)
                logout()
            }

            is VoiceAction.Refresh -> {
                when (val r = state.currentRoute) {
                    is AppRoute.Library -> loadLibrary(r.libraryId, r.collectionType, forceRefresh = true)
                    is AppRoute.Favorites -> loadFavoritesLibrary()
                    is AppRoute.Seasons -> loadSeriesSeasons(r.seriesId)
                    is AppRoute.Episodes -> loadSeasonEpisodes(r.seriesId, r.seasonId)
                    else -> loadHome()
                }
                showVoiceNotice(VoiceAiRuntimeText.current.voiceRefreshing)
            }

            is VoiceAction.OpenLibraryFiltered -> {
                val rt = VoiceAiRuntimeText.current
                if (isPlayerActive) stopPlayback()
                val libs = state.libraries
                val targetLib = when {
                    !action.nameHint.isNullOrBlank() -> libs.firstOrNull {
                        it.name.equals(action.nameHint, ignoreCase = true)
                    }
                    !action.collectionTypeHint.isNullOrBlank() -> libs.firstOrNull {
                        it.collectionType.equals(action.collectionTypeHint, ignoreCase = true)
                    } ?: when (action.collectionTypeHint.lowercase()) {
                        "boxsets" -> libs.firstOrNull {
                            it.name.equals("Kolekce", ignoreCase = true) ||
                                it.name.equals("Collections", ignoreCase = true)
                        }
                        "playlists" -> libs.firstOrNull {
                            it.name.equals("Playlisty", ignoreCase = true) ||
                                it.name.equals("Playlists", ignoreCase = true)
                        }
                        "music" -> libs.firstOrNull {
                            it.name.equals("Hudba", ignoreCase = true) ||
                                it.name.equals("Music", ignoreCase = true)
                        }
                        "homevideos" -> libs.firstOrNull {
                            it.name.contains("Fotk", ignoreCase = true) ||
                                it.name.contains("Videa", ignoreCase = true) ||
                                it.name.equals("Home videos", ignoreCase = true)
                        }
                        else -> null
                    }
                    else -> null
                } ?: libs.firstOrNull()

                if (targetLib == null) {
                    if (state.currentRoute !is AppRoute.Search) navigateTo(AppRoute.Search)
                    showVoiceNotice(rt.voiceLibNotFound)
                    return
                }

                val targetSort = action.sortBy ?: "SortName"
                val targetFav = action.onlyFavorites ?: false
                val targetUnwatched = action.onlyUnwatched ?: false
                val preset = when (action.filterPreset?.uppercase()) {
                    "GENRES" -> LibraryFilterPreset.GENRES
                    "YEARS" -> LibraryFilterPreset.YEARS
                    "RATINGS" -> LibraryFilterPreset.RATINGS
                    "UNWATCHED" -> LibraryFilterPreset.UNWATCHED
                    "IN_PROGRESS" -> LibraryFilterPreset.IN_PROGRESS
                    "FAVORITES" -> LibraryFilterPreset.FAVORITES
                    else -> LibraryFilterPreset.NONE
                }

                _uiState.update {
                    it.copy(
                        librarySortBy = targetSort,
                        libraryOnlyFavorites = targetFav,
                        libraryOnlyUnwatched = targetUnwatched,
                        libraryTextFilter = ""
                    )
                }
                navigateTo(
                    AppRoute.Library(
                        libraryId = targetLib.id,
                        title = targetLib.name,
                        collectionType = targetLib.collectionType,
                        initialFilterPreset = preset
                    )
                )

                val desc = buildList {
                    if (action.sortBy == "DateCreated") add(rt.voiceNew)
                    if (action.sortBy == "CommunityRating") add(rt.voiceBest)
                    if (targetFav) add(rt.voiceFavorites)
                    if (targetUnwatched) add(rt.voiceUnwatched)
                    add(targetLib.name)
                }.joinToString(" • ")
                showVoiceNotice(rt.voicePrefix(desc))
            }

            is VoiceAction.UpdateCurrentLibraryFilter -> {
                val cur = _uiState.value
                updateLibraryFilters(
                    sortBy = if (action.resetAll) "SortName" else (action.sortBy ?: cur.librarySortBy),
                    onlyFavorites = if (action.resetAll) false else (action.onlyFavorites ?: cur.libraryOnlyFavorites),
                    onlyUnwatched = if (action.resetAll) false else (action.onlyUnwatched ?: cur.libraryOnlyUnwatched),
                    textFilter = if (action.resetAll) "" else cur.libraryTextFilter
                )
                showVoiceNotice(VoiceAiRuntimeText.current.voiceFilterUpdated)
            }

            is VoiceAction.PlayFocusedOrSearch -> {
                val rt = VoiceAiRuntimeText.current
                if (action.query.isNullOrBlank()) {
                    val target = state.detailItem
                        ?: currentFocusedItem(state)
                        ?: state.libraryItems.firstOrNull()
                        ?: state.seasonEpisodes.firstOrNull()
                        ?: state.homeSections.firstOrNull()?.items?.firstOrNull()
                    if (target != null) {
                        showVoiceNotice(rt.voicePlaying(target.name))
                        if (action.resumeFromSaved) {
                            playItem(target, resumeFromSaved = true)
                        } else {
                            playItem(target, resumeFromSaved = false)
                        }
                    } else {
                        showVoiceNotice(rt.voiceSelectItem)
                    }
                } else {
                    searchAndActOnBestMatch(
                        query = action.query,
                        openInfoOnly = false,
                        resumeFromSaved = action.resumeFromSaved,
                        mediaTypeHint = action.mediaTypeHint,
                        seasonNumber = action.seasonNumber,
                        episodeNumber = action.episodeNumber
                    )
                }
            }

            is VoiceAction.OpenItem -> {
                searchAndActOnBestMatch(
                    query = action.query,
                    openInfoOnly = false,
                    openItemOnly = true,
                    resumeFromSaved = true,
                    mediaTypeHint = action.mediaTypeHint,
                    seasonNumber = action.seasonNumber,
                    episodeNumber = action.episodeNumber
                )
            }

            is VoiceAction.OpenInfo -> {
                if (action.query.isNullOrBlank()) {
                    val target = currentFocusedItem(state)
                        ?: state.detailItem
                        ?: state.libraryItems.firstOrNull()
                    if (target != null) {
                        openDetailedInfo(target)
                        showVoiceNotice(VoiceAiRuntimeText.current.voiceInfo(target.name))
                    }
                } else {
                    searchAndActOnBestMatch(
                        query = action.query,
                        openInfoOnly = true,
                        resumeFromSaved = true
                    )
                }
            }

            is VoiceAction.MarkWatched -> {
                val rt = VoiceAiRuntimeText.current
                val target = currentFocusedItem(state) ?: state.detailItem ?: state.infoModalItem
                if (target != null) {
                    val isCurrentlyPlayed = target.userData?.played == true
                    if (isCurrentlyPlayed != action.watched) {
                        toggleWatched(target)
                    }
                    showVoiceNotice(
                        if (action.watched) rt.voiceMarkedWatched(target.name)
                        else rt.voiceMarkedUnwatched(target.name)
                    )
                }
            }

            is VoiceAction.ToggleFavorite -> {
                val target = currentFocusedItem(state) ?: state.detailItem ?: state.infoModalItem
                if (target != null) {
                    toggleFavorite(target)
                    showVoiceNotice(VoiceAiRuntimeText.current.voiceFavoriteToggled(target.name))
                }
            }

            is VoiceAction.PlayerPause -> {
                playerController.pause()
                showVoiceNotice(VoiceAiRuntimeText.current.voicePause)
            }

            is VoiceAction.PlayerResume -> {
                playerController.resume()
                showVoiceNotice(VoiceAiRuntimeText.current.voiceResume)
            }

            is VoiceAction.PlayerTogglePlayPause -> {
                playerController.togglePlayPause()
                showVoiceNotice(VoiceAiRuntimeText.current.voicePlayPause)
            }

            is VoiceAction.PlayerStop -> {
                stopPlayback()
                showVoiceNotice(VoiceAiRuntimeText.current.voiceStopped)
            }

            is VoiceAction.PlayerNext -> {
                playNextInQueue()
                showVoiceNotice(VoiceAiRuntimeText.current.voiceNext)
            }

            is VoiceAction.PlayerSeekBy -> {
                playerController.seekBy(action.deltaMs)
                val sec = action.deltaMs / 1000L
                val dirLabel = if (sec >= 0) "+${sec}s" else "${sec}s"
                showVoiceNotice(VoiceAiRuntimeText.current.voiceSeek(dirLabel))
            }

            is VoiceAction.PlayerSelectAudioLanguage -> {
                val rt = VoiceAiRuntimeText.current
                val streams = playerState.value.resolvedPlayback?.mediaSource?.mediaStreams
                    ?.filter { it.type == "Audio" }.orEmpty()
                val match = streams.firstOrNull { streamMatchesLang(it, action.langCode) }
                if (match != null) {
                    switchActiveAudioStream(match)
                    showVoiceNotice(rt.voiceAudio(match.label()))
                } else {
                    showVoiceNotice(rt.voiceAudioNotFound(action.langCode))
                }
            }

            is VoiceAction.PlayerSelectSubtitleLanguage -> {
                val rt = VoiceAiRuntimeText.current
                if (action.langCode == null) {
                    switchActiveSubtitleStream(null)
                    showVoiceNotice(rt.voiceSubtitlesOff)
                } else {
                    val streams = playerState.value.resolvedPlayback?.mediaSource?.mediaStreams
                        ?.filter { it.type == "Subtitle" }.orEmpty()
                    val match = streams.firstOrNull { streamMatchesLang(it, action.langCode) }
                    if (match != null) {
                        switchActiveSubtitleStream(match)
                        showVoiceNotice(rt.voiceSubtitles(match.label()))
                    } else {
                        showVoiceNotice(rt.voiceSubtitlesNotFound(action.langCode))
                    }
                }
            }

            is VoiceAction.SearchSimilar -> {
                if (isPlayerActive) stopPlayback()
                if (_uiState.value.currentRoute !is AppRoute.Search) {
                    navigateTo(AppRoute.Search)
                }
                searchSimilarByTitle(action.referenceTitle, action.mediaTypeHint)
            }

            is VoiceAction.SearchFiltered -> {
                if (isPlayerActive) stopPlayback()
                if (_uiState.value.currentRoute !is AppRoute.Search) {
                    navigateTo(AppRoute.Search)
                }
                searchFiltered(action)
            }

            is VoiceAction.SearchByPerson -> {
                if (isPlayerActive) stopPlayback()
                if (_uiState.value.currentRoute !is AppRoute.Search) {
                    navigateTo(AppRoute.Search)
                }
                searchByPerson(action.personQuery, action.mediaTypeHint, action.roleHint)
            }

            is VoiceAction.SearchQuery -> {
                if (!isPlayerActive && _uiState.value.currentRoute is AppRoute.YouTube) {
                    youTubeController.search(action.query)
                    showVoiceNotice("YouTube: „${action.query}“")
                } else {
                    if (isPlayerActive) stopPlayback()
                    if (_uiState.value.currentRoute !is AppRoute.Search) {
                        navigateTo(AppRoute.Search)
                    }
                    search(action.query, mediaTypeFilter = action.mediaTypeHint)
                    val label = when {
                        action.mediaTypeHint.equals("BoxSet", ignoreCase = true) -> "Hledám kolekci: ${action.query}"
                        action.mediaTypeHint.equals("Series", ignoreCase = true) -> "Hledám seriál: ${action.query}"
                        action.mediaTypeHint.equals("Movie", ignoreCase = true) -> "Hledám film: ${action.query}"
                        else -> VoiceAiRuntimeText.current.voiceSearching(action.query)
                    }
                    showVoiceNotice(label)
                }
            }
        }
    }

    private fun stopPlaybackFromVoice() {
        autoPlayStreakCount = 0
        clearStillWatchingPrompt()
        playbackQueue = emptyList()
        _uiState.update { it.copy(nextQueueItem = null) }
        playerController.stop()
    }

    private fun streamMatchesLang(stream: EmbyMediaStream, targetCode: String): Boolean {
        val codeAliases = when (targetCode.lowercase()) {
            "ces" -> setOf("ces", "cze", "cs", "czech", "cestina", "čeština", "česky", "český")
            "slk" -> setOf("slk", "slo", "sk", "slovak", "slovenčina", "slovensky")
            "eng" -> setOf("eng", "en", "english", "anglicky", "angličtina", "englisch", "anglais", "inglés", "ingles", "angielski")
            "deu" -> setOf("deu", "ger", "de", "german", "německy", "němčina", "deutsch", "allemand", "alemán", "niemiecki")
            "pol" -> setOf("pol", "pl", "polish", "polsky", "polski", "polnisch", "polonais")
            "fra" -> setOf("fra", "fre", "fr", "french", "francouzsky", "français", "francais", "französisch")
            "spa" -> setOf("spa", "es", "spanish", "španělsky", "español", "espanol", "spanisch")
            "jpn" -> setOf("jpn", "ja", "japanese", "japonsky", "japanisch")
            "rus" -> setOf("rus", "ru", "russian", "rusky", "русский", "russisch")
            "ukr" -> setOf("ukr", "uk", "ukrainian", "ukrajinsky", "ukrajinština", "українська", "ukrainisch")
            else -> setOf(targetCode.lowercase())
        }
        val lang = stream.language?.lowercase().orEmpty()
        val title = stream.displayTitle?.lowercase().orEmpty()
        val rawTitle = stream.title?.lowercase().orEmpty()
        return lang in codeAliases || codeAliases.any { title.contains(it) || rawTitle.contains(it) }
    }

    private fun playSpecificEpisodeOfSeries(
        series: EmbyItem,
        seasonNumber: Int?,
        episodeNumber: Int?,
        resumeFromSaved: Boolean
    ) {
        val session = _uiState.value.session ?: return
        scope.launch {
            val rt = VoiceAiRuntimeText.current
            val episodes = runCatching {
                apiClient.getEpisodes(session, seriesId = series.id, seasonId = null)
            }.getOrDefault(emptyList())
            val matched = when {
                seasonNumber != null && episodeNumber != null ->
                    episodes.firstOrNull { it.parentIndexNumber == seasonNumber && it.indexNumber == episodeNumber }
                episodeNumber != null ->
                    episodes.firstOrNull { it.indexNumber == episodeNumber }
                seasonNumber != null ->
                    episodes.firstOrNull { it.parentIndexNumber == seasonNumber }
                else -> null
            }
            if (matched != null) {
                showVoiceNotice(rt.voicePlaying("${series.name} • ${matched.name}"))
                playItem(matched, resumeFromSaved = resumeFromSaved)
            } else {
                openMediaItem(series)
                showVoiceNotice("Otevírám seriál: ${series.name}")
            }
        }
    }

    private suspend fun resolvePersonByVoice(session: ServerSession, rawQuery: String): EmbyItem? {
        val cleaned = rawQuery.trim()
        val searchCandidates = VoiceCommandProcessor.personSearchCandidates(cleaned)
        val collected = LinkedHashMap<String, EmbyItem>()
        for (term in searchCandidates) {
            val found = runCatching {
                apiClient.getPersons(session = session, searchTerm = term, limit = 100).items
            }.getOrDefault(emptyList())
            found.forEach { collected[it.id] = it }
            VoiceCommandProcessor.matchBestPerson(cleaned, found)?.let { return it }
        }
        // Check combined pool collected from all candidate queries
        VoiceCommandProcessor.matchBestPerson(cleaned, collected.values.toList())?.let { return it }

        // Last resort fallback for heavily misspelled STT transcriptions
        val allPersons = runCatching {
            apiClient.getPersons(session = session, limit = 10000).items
        }.getOrDefault(emptyList())
        return VoiceCommandProcessor.matchBestPerson(cleaned, allPersons)
    }

    private fun searchByPerson(personQuery: String, mediaTypeHint: String?, roleHint: String?) {
        val cleaned = personQuery.trim()
        _uiState.update { it.copy(searchQuery = cleaned, isSearching = true) }
        val session = _uiState.value.session ?: run {
            _uiState.update { it.copy(isSearching = false) }
            return
        }
        val includeTypes = when {
            mediaTypeHint.equals("BoxSet", ignoreCase = true) -> "BoxSet"
            mediaTypeHint.equals("Series", ignoreCase = true) -> "Series"
            mediaTypeHint.equals("Movie", ignoreCase = true) -> "Movie"
            else -> "Movie,Series"
        }
        val typeLabel = when {
            mediaTypeHint.equals("Series", ignoreCase = true) -> "Seriály"
            mediaTypeHint.equals("BoxSet", ignoreCase = true) -> "Kolekce"
            mediaTypeHint.equals("Movie", ignoreCase = true) -> "Filmy"
            else -> "Tituly"
        }
        val prep = if (roleHint == "director") "od" else "s"
        scope.launch {
            val matchedPerson = resolvePersonByVoice(session, cleaned)
            val primaryItems = if (matchedPerson != null) {
                runCatching {
                    apiClient.getItems(
                        session = session,
                        includeItemTypes = includeTypes,
                        personIds = matchedPerson.id,
                        limit = 100
                    ).items
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }

            val otherSessions = if (_uiState.value.playbackSettings.multiServerModeEnabled) {
                _uiState.value.savedSessions.filter { it.profileKey() != session.profileKey() }
            } else {
                emptyList()
            }
            val extraBadges = mutableMapOf<String, String>()
            var resolvedPersonName = matchedPerson?.name
            val extraItems = if (otherSessions.isNotEmpty()) {
                coroutineScope {
                    otherSessions.map { other ->
                        async {
                            withTimeoutOrNull(4_000L) {
                                runCatching {
                                    val otherPerson = resolvePersonByVoice(other, cleaned) ?: return@runCatching null
                                    val found = apiClient.getItems(
                                        session = other,
                                        includeItemTypes = includeTypes,
                                        personIds = otherPerson.id,
                                        limit = 50
                                    ).items
                                    Triple(other, otherPerson.name, found)
                                }.getOrNull()
                            }
                        }
                    }.awaitAll().filterNotNull()
                }.flatMap { (other, otherPersonName, found) ->
                    if (resolvedPersonName == null) resolvedPersonName = otherPersonName
                    val lbl = other.effectiveLabel()
                    found.forEach { item ->
                        if (primaryItems.none { it.id == item.id }) {
                            multiServerOriginByItemId[item.id] = other
                            extraBadges[item.id] = lbl
                        }
                    }
                    found
                }
            } else {
                emptyList()
            }

            val merged = (primaryItems + extraItems).distinctBy { it.id }
            val displayPerson = resolvedPersonName
            if (displayPerson != null) {
                _uiState.update {
                    it.copy(
                        searchQuery = displayPerson,
                        searchResults = merged,
                        multiServerBadgeByItemId = it.multiServerBadgeByItemId + extraBadges,
                        isSearching = false
                    )
                }
                if (merged.isNotEmpty()) {
                    showVoiceNotice("$typeLabel $prep: $displayPerson (${merged.size})")
                } else {
                    showVoiceNotice("$typeLabel $prep $displayPerson nenalezeny.")
                }
            } else {
                _uiState.update { it.copy(searchQuery = cleaned, searchResults = emptyList(), isSearching = false) }
                showVoiceNotice("Osoba „$cleaned“ nenalezena.")
            }
        }
    }

    private fun searchFiltered(action: VoiceAction.SearchFiltered) {
        val label = action.displayLabel.ifBlank { "Filtr" }
        _uiState.update { it.copy(searchQuery = label, isSearching = true) }
        val session = _uiState.value.session ?: run {
            _uiState.update { it.copy(isSearching = false) }
            return
        }
        val includeTypes = when {
            action.mediaTypeHint.equals("BoxSet", ignoreCase = true) -> "BoxSet"
            action.mediaTypeHint.equals("Series", ignoreCase = true) -> "Series"
            action.mediaTypeHint.equals("Movie", ignoreCase = true) -> "Movie"
            else -> "Movie,Series"
        }
        scope.launch {
            var matchedPerson: EmbyItem? = null
            if (!action.personQuery.isNullOrBlank()) {
                val pQuery = action.personQuery.trim()
                matchedPerson = resolvePersonByVoice(session, pQuery)
                if (matchedPerson == null) {
                    _uiState.update { it.copy(searchQuery = pQuery, searchResults = emptyList(), isSearching = false) }
                    showVoiceNotice("Osoba „$pQuery“ nenalezena.")
                    return@launch
                }
            }

            var resolvedGenres = emptyList<String>()
            if (action.genreKeys.isNotEmpty()) {
                val serverGenres = runCatching {
                    apiClient.getGenres(session = session, includeItemTypes = includeTypes).items
                }.getOrDefault(emptyList())
                resolvedGenres = VoiceCommandProcessor.resolveGenreNames(action.genreKeys, serverGenres)
            }

            var resolvedStudios = emptyList<String>()
            if (!action.studioHint.isNullOrBlank()) {
                val serverStudios = runCatching {
                    apiClient.getStudios(session = session, includeItemTypes = includeTypes).items
                }.getOrDefault(emptyList())
                resolvedStudios = VoiceCommandProcessor.resolveStudioNames(action.studioHint, serverStudios)
            }

            val genresParam = resolvedGenres.takeIf { it.isNotEmpty() }?.joinToString("|")
            val studiosParam = resolvedStudios.takeIf { it.isNotEmpty() }?.joinToString("|")
            val yearsParam = action.years.takeIf { it.isNotEmpty() }?.joinToString(",")
            val filtersParam = if (action.onlyResumable == true) "IsResumable" else null
            val sortBy = action.sortBy ?: "SortName"
            val sortOrder = if (action.sortBy != null) action.sortOrder else "Ascending"
            val needsClientPostFilter = action.minRuntimeMinutes != null ||
                action.maxRuntimeMinutes != null ||
                action.qualityHint != null ||
                action.tagHints.isNotEmpty() ||
                action.audioLangHint != null ||
                action.subtitleLangHint != null
            val fetchLimit = if (needsClientPostFilter) 400 else 100

            var items = runCatching {
                apiClient.getItems(
                    session = session,
                    includeItemTypes = includeTypes,
                    personIds = matchedPerson?.id,
                    genres = genresParam,
                    years = yearsParam,
                    studios = studiosParam,
                    filters = filtersParam,
                    minCommunityRating = action.minRating,
                    isFavorite = action.onlyFavorites,
                    isUnplayed = action.onlyUnwatched,
                    isPlayed = action.onlyWatched,
                    hasSubtitles = action.hasSubtitles,
                    sortBy = sortBy,
                    sortOrder = sortOrder,
                    limit = fetchLimit
                ).items
            }.getOrDefault(emptyList())

            // Client-side fallback when Emby/Jellyfin stores a different localized genre label
            if (items.isEmpty() && action.genreKeys.isNotEmpty() && matchedPerson == null && studiosParam == null) {
                val pool = runCatching {
                    apiClient.getItems(
                        session = session,
                        includeItemTypes = includeTypes,
                        years = yearsParam,
                        filters = filtersParam,
                        minCommunityRating = action.minRating,
                        isFavorite = action.onlyFavorites,
                        isUnplayed = action.onlyUnwatched,
                        isPlayed = action.onlyWatched,
                        hasSubtitles = action.hasSubtitles,
                        sortBy = sortBy,
                        sortOrder = sortOrder,
                        limit = 1000
                    ).items
                }.getOrDefault(emptyList())
                items = pool.filter { VoiceCommandProcessor.itemMatchesGenreKeys(it, action.genreKeys) }
            }

            // Apply runtime, quality, thematic tag, and audio/subtitle language filters locally
            if (action.minRuntimeMinutes != null) {
                val minMs = action.minRuntimeMinutes * 60_000L
                items = items.filter { it.durationMs >= minMs }
            }
            if (action.maxRuntimeMinutes != null) {
                val maxMs = action.maxRuntimeMinutes * 60_000L
                items = items.filter { it.durationMs in 1..maxMs }
            }
            if (action.qualityHint != null) {
                items = items.filter { item ->
                    val videoStreams = item.mediaSources.flatMap { it.mediaStreams }.filter { it.type == "Video" }
                    when (action.qualityHint) {
                        "4K" -> videoStreams.any { (it.width ?: 0) >= 3800 }
                        "HDR" -> videoStreams.any {
                            it.videoRange?.contains("HDR", ignoreCase = true) == true ||
                                it.videoRangeType?.contains("HDR", ignoreCase = true) == true ||
                                it.videoRangeType?.contains("DOVI", ignoreCase = true) == true
                        }
                        "HD" -> videoStreams.any { (it.width ?: 0) in 1900..3799 }
                        else -> true
                    }
                }
            }
            if (action.tagHints.isNotEmpty()) {
                items = items.filter { item ->
                    val hay = VoiceCommandProcessor.normalizeCzech(
                        (item.tags + item.genres + listOf(item.name, item.overview.orEmpty())).joinToString(" ")
                    )
                    action.tagHints.all { tag ->
                        when (tag) {
                            "true_story" -> hay.contains("skutecn") || hay.contains("pravdiv") ||
                                hay.contains("true story") || hay.contains("biograph") || hay.contains("zivotopisn")
                            "christmas" -> hay.contains("vanoc") || hay.contains("christmas") || hay.contains("xmas")
                            else -> true
                        }
                    }
                }
            }
            if (action.audioLangHint != null) {
                items = items.filter { item ->
                    item.mediaSources.flatMap { it.mediaStreams }
                        .filter { it.type == "Audio" }
                        .any { streamMatchesLang(it, action.audioLangHint) }
                }
            }
            if (action.subtitleLangHint != null) {
                items = items.filter { item ->
                    item.mediaSources.flatMap { it.mediaStreams }
                        .filter { it.type == "Subtitle" }
                        .any { streamMatchesLang(it, action.subtitleLangHint) }
                }
            }

            val otherSessions = if (_uiState.value.playbackSettings.multiServerModeEnabled && action.personQuery.isNullOrBlank()) {
                _uiState.value.savedSessions.filter { it.profileKey() != session.profileKey() }
            } else {
                emptyList()
            }
            val extraBadges = mutableMapOf<String, String>()
            val extraItems = if (otherSessions.isNotEmpty()) {
                coroutineScope {
                    otherSessions.map { other ->
                        async {
                            withTimeoutOrNull(4_000L) {
                                runCatching {
                                    val otherGenresParam = if (action.genreKeys.isNotEmpty()) {
                                        val sg = runCatching { apiClient.getGenres(other, includeTypes).items }.getOrDefault(emptyList())
                                        VoiceCommandProcessor.resolveGenreNames(action.genreKeys, sg).takeIf { it.isNotEmpty() }?.joinToString("|")
                                    } else {
                                        null
                                    }
                                    val otherStudiosParam = if (!action.studioHint.isNullOrBlank()) {
                                        val ss = runCatching { apiClient.getStudios(other, includeTypes).items }.getOrDefault(emptyList())
                                        VoiceCommandProcessor.resolveStudioNames(action.studioHint, ss).takeIf { it.isNotEmpty() }?.joinToString("|")
                                    } else {
                                        null
                                    }
                                    val found = apiClient.getItems(
                                        session = other,
                                        includeItemTypes = includeTypes,
                                        genres = otherGenresParam,
                                        years = yearsParam,
                                        studios = otherStudiosParam,
                                        filters = filtersParam,
                                        minCommunityRating = action.minRating,
                                        isFavorite = action.onlyFavorites,
                                        isUnplayed = action.onlyUnwatched,
                                        isPlayed = action.onlyWatched,
                                        hasSubtitles = action.hasSubtitles,
                                        sortBy = sortBy,
                                        sortOrder = sortOrder,
                                        limit = 40
                                    ).items
                                    other to found
                                }.getOrNull()
                            }
                        }
                    }.awaitAll().filterNotNull()
                }.flatMap { (other, found) ->
                    val lbl = other.effectiveLabel()
                    found.forEach { item ->
                        if (items.none { it.id == item.id }) {
                            multiServerOriginByItemId[item.id] = other
                            extraBadges[item.id] = lbl
                        }
                    }
                    found
                }
            } else {
                emptyList()
            }
            val mergedItems = (items + extraItems).distinctBy { it.id }

            val finalLabel = if (matchedPerson != null && !action.personQuery.isNullOrBlank()) {
                label.replace(action.personQuery, matchedPerson.name)
            } else {
                label
            }

            _uiState.update {
                it.copy(
                    searchQuery = finalLabel,
                    searchResults = mergedItems,
                    multiServerBadgeByItemId = it.multiServerBadgeByItemId + extraBadges,
                    isSearching = false
                )
            }
            if (mergedItems.isNotEmpty()) {
                showVoiceNotice("$finalLabel (${mergedItems.size})")
            } else {
                showVoiceNotice("Pro filtr „$finalLabel“ nic nenalezeno.")
            }
        }
    }

    private fun searchSimilarByTitle(referenceTitle: String, mediaTypeHint: String?) {
        val cleaned = referenceTitle.trim()
        _uiState.update { it.copy(searchQuery = "Podobné: $cleaned", isSearching = true) }
        val session = _uiState.value.session ?: run {
            _uiState.update { it.copy(isSearching = false) }
            return
        }
        val includeTypes = when {
            mediaTypeHint.equals("Series", ignoreCase = true) -> "Series"
            mediaTypeHint.equals("Movie", ignoreCase = true) -> "Movie"
            else -> "Movie,Series"
        }
        scope.launch {
            val candidates = runCatching {
                apiClient.getItems(session = session, searchTerm = cleaned, includeItemTypes = includeTypes, limit = 20).items
            }.getOrDefault(emptyList())
            var bestRef = candidates.firstOrNull {
                VoiceCommandProcessor.phoneticCzech(it.name).contains(VoiceCommandProcessor.phoneticCzech(cleaned))
            } ?: candidates.firstOrNull()

            if (bestRef == null) {
                val pool = runCatching {
                    apiClient.getItems(session = session, includeItemTypes = includeTypes, limit = 1000).items
                }.getOrDefault(emptyList())
                bestRef = VoiceCommandProcessor.matchBestPerson(cleaned, pool)
            }

            if (bestRef == null) {
                _uiState.update { it.copy(searchQuery = cleaned, searchResults = emptyList(), isSearching = false) }
                showVoiceNotice("Titul „$cleaned“ nenalezen – zobrazuji hledání.")
                search(cleaned)
                return@launch
            }

            val similar = runCatching {
                apiClient.getSimilarItems(session = session, itemId = bestRef.id, limit = 40)
            }.getOrDefault(emptyList())
            _uiState.update {
                it.copy(
                    searchQuery = "Podobné: ${bestRef.name}",
                    searchResults = similar,
                    isSearching = false
                )
            }
            if (similar.isNotEmpty()) {
                showVoiceNotice("Podobné jako ${bestRef.name} (${similar.size})")
            } else {
                showVoiceNotice("Pro „${bestRef.name}“ nenalezeny podobné tituly.")
            }
        }
    }

    private fun openSpecificSeasonOfSeries(series: EmbyItem, seasonNumber: Int) {
        val session = _uiState.value.session ?: return
        scope.launch {
            val seasons = runCatching { apiClient.getSeasons(session, series.id) }.getOrDefault(emptyList())
            val matchedSeason = seasons.firstOrNull { it.indexNumber == seasonNumber }
            if (matchedSeason != null) {
                navigateTo(AppRoute.Episodes(series.id, series.name, matchedSeason.id, matchedSeason.name))
                showVoiceNotice("Otevírám: ${series.name} • ${matchedSeason.name}")
            } else {
                openMediaItem(series)
                showVoiceNotice("Otevírám seriál: ${series.name}")
            }
        }
    }

    private fun searchAndActOnBestMatch(
        query: String,
        openInfoOnly: Boolean,
        resumeFromSaved: Boolean,
        mediaTypeHint: String? = null,
        seasonNumber: Int? = null,
        episodeNumber: Int? = null,
        openItemOnly: Boolean = false
    ) {
        val session = _uiState.value.session ?: return
        scope.launch {
            val rt = VoiceAiRuntimeText.current
            showVoiceNotice(rt.voiceSearching(query))

            val strictType: String? = when {
                mediaTypeHint.equals("BoxSet", ignoreCase = true) -> "BoxSet"
                mediaTypeHint.equals("Series", ignoreCase = true) ||
                    seasonNumber != null || episodeNumber != null -> "Series"
                mediaTypeHint.equals("Movie", ignoreCase = true) -> "Movie"
                else -> null
            }

            val preferredTypes = when {
                strictType != null -> strictType
                mediaTypeHint.equals("Episode", ignoreCase = true) -> "Episode,Series"
                else -> "Movie,Series,BoxSet,Episode,MusicAlbum,Audio"
            }

            val allowedTypesLower = preferredTypes.split(",").map { it.trim().lowercase() }.toSet()

            val results = runCatching {
                apiClient.getItems(
                    session = session,
                    searchTerm = query,
                    includeItemTypes = preferredTypes,
                    limit = 25
                ).items
            }.getOrDefault(emptyList())

            val pQuery = VoiceCommandProcessor.phoneticCzech(query)
            val queryTokens = pQuery.split(" ").filter { it.length >= 2 }.toSet()

            fun scoreItems(pool: List<EmbyItem>): Pair<EmbyItem, Int>? =
                pool.mapNotNull { item ->
                    // Never substitute a different media type when the user explicitly asked for a Series/Movie/BoxSet
                    if (strictType != null && !item.type.equals(strictType, ignoreCase = true)) {
                        return@mapNotNull null
                    }
                    if (item.type.lowercase() !in allowedTypesLower) {
                        return@mapNotNull null
                    }
                    val pName = VoiceCommandProcessor.phoneticCzech(item.name)
                    val pOrig = VoiceCommandProcessor.phoneticCzech(item.originalTitle.orEmpty())
                    val nameTokens = (pName.split(" ") + pOrig.split(" ")).filter { it.length >= 2 }.toSet()
                    var score = 0
                    when {
                        pQuery.isNotBlank() && (pName == pQuery || pOrig == pQuery) -> score += 150
                        pQuery.isNotBlank() && (pName.startsWith(pQuery) || pOrig.startsWith(pQuery)) -> score += 100
                        queryTokens.isNotEmpty() && nameTokens.containsAll(queryTokens) -> score += 85
                        pQuery.length >= 3 && (pName.contains(pQuery) || pOrig.contains(pQuery)) -> score += 55
                        queryTokens.size >= 3 -> {
                            val overlap = queryTokens.intersect(nameTokens).size
                            if (overlap * 3 >= queryTokens.size * 2) {
                                score += 55 + overlap * 5
                            }
                        }
                    }
                    if (score <= 0) return@mapNotNull null

                    if (strictType != null) {
                        score += 80
                    }
                    // Prefer Movie/Series over stray Episode matches unless user asked for an episode
                    if (item.type.equals("Episode", ignoreCase = true) &&
                        !mediaTypeHint.equals("Episode", ignoreCase = true) &&
                        episodeNumber == null
                    ) {
                        score -= 50
                    }
                    item to score
                }.maxByOrNull { it.second }

            val minAcceptScore = if (strictType != null) 135 else 55 // 55 base + 80 strict bonus
            var scoredBest = scoreItems(results)

            // Phonetic catalog fallback for Czech STT i/y mismatches (e.g. "zivy mrtvy" -> "Živí mrtví")
            if (scoredBest == null || scoredBest.second < minAcceptScore) {
                val catalogPool = buildList {
                    addAll(_uiState.value.allLibraryItems)
                    _uiState.value.homeSections.forEach { addAll(it.items) }
                    val remotePool = runCatching {
                        apiClient.getItems(
                            session = session,
                            includeItemTypes = if (preferredTypes == "Episode,Series") "Series" else preferredTypes,
                            limit = 1000
                        ).items
                    }.getOrDefault(emptyList())
                    addAll(remotePool)
                }.filter { it.type.lowercase() in allowedTypesLower }
                    .distinctBy { it.id }
                scoredBest = scoreItems(catalogPool)
            }

            val best = scoredBest?.takeIf { it.second >= minAcceptScore }?.first

            if (best != null) {
                if (openInfoOnly) {
                    openDetailedInfo(best)
                    showVoiceNotice(rt.voiceInfo(best.name))
                } else if (best.type.equals("BoxSet", ignoreCase = true) || best.type.equals("Playlist", ignoreCase = true)) {
                    if (playerState.value.isActive) stopPlaybackFromVoice()
                    openMediaItem(best)
                    showVoiceNotice("Otevírám kolekci: ${best.name}")
                } else if (best.type.equals("Series", ignoreCase = true)) {
                    if (playerState.value.isActive) stopPlaybackFromVoice()
                    if (episodeNumber != null) {
                        playSpecificEpisodeOfSeries(
                            series = best,
                            seasonNumber = seasonNumber,
                            episodeNumber = episodeNumber,
                            resumeFromSaved = resumeFromSaved
                        )
                    } else if (seasonNumber != null && openItemOnly) {
                        openSpecificSeasonOfSeries(best, seasonNumber)
                    } else if (seasonNumber != null) {
                        playSpecificEpisodeOfSeries(
                            series = best,
                            seasonNumber = seasonNumber,
                            episodeNumber = null,
                            resumeFromSaved = resumeFromSaved
                        )
                    } else {
                        // Never start a random episode when the user just asked for a series.
                        openMediaItem(best)
                        showVoiceNotice("Otevírám seriál: ${best.name}")
                    }
                } else if (openItemOnly) {
                    if (playerState.value.isActive) stopPlaybackFromVoice()
                    openDetailedInfo(best)
                    showVoiceNotice("Otevírám: ${best.name}")
                } else {
                    if (playerState.value.isActive) stopPlaybackFromVoice()
                    showVoiceNotice(rt.voicePlaying(best.name))
                    if (best.mediaSources.size > 1 && resumeFromSaved) {
                        openMediaItem(best)
                    } else {
                        playItem(best, resumeFromSaved = resumeFromSaved)
                    }
                }
            } else {
                if (playerState.value.isActive) stopPlaybackFromVoice()
                if (_uiState.value.currentRoute !is AppRoute.Search) {
                    navigateTo(AppRoute.Search)
                }
                search(query)
                val notFoundMsg = when (strictType) {
                    "Series" -> "Seriál „$query“ nenalezen – zobrazuji hledání."
                    "Movie" -> "Film „$query“ nenalezen – zobrazuji hledání."
                    "BoxSet" -> "Kolekce „$query“ nenalezena – zobrazuji hledání."
                    else -> rt.voiceNothingFound(query)
                }
                showVoiceNotice(notFoundMsg)
            }
        }
    }

    fun refreshCacheStats() {
        scope.launch {
            val stats = cacheStorage.getCacheStats()
            _uiState.update { it.copy(cacheStats = stats) }
        }
    }

    fun clearLibraryCache() {
        scope.launch {
            previewLoadedAtMs.clear()
            cacheStorage.clearAll()
            val stats = cacheStorage.getCacheStats()
            _uiState.update {
                it.copy(
                    previewSectionsByLibraryId = emptyMap(),
                    cacheStats = stats
                )
            }
        }
    }

    fun retryCurrentPlayback(forceTranscode: Boolean = false) {
        val current = playerState.value.resolvedPlayback ?: return
        val posMs = playerState.value.positionMs.coerceAtLeast(0L)
        if (current.item.id.startsWith("yt:")) {
            youTubeController.retryPlayback(
                videoId = current.item.id.removePrefix("yt:"),
                startPositionMs = posMs,
                lowerQuality = forceTranscode
            )
            return
        }
        val session = _uiState.value.session ?: return
        val state = _uiState.value
        val effectiveSettings = if (forceTranscode) {
            state.playbackSettings.copy(
                forceTranscoding = true,
                maxBitrateMbps = if (state.playbackSettings.maxBitrateMbps == 0) 12 else minOf(state.playbackSettings.maxBitrateMbps, 12)
            )
        } else {
            state.playbackSettings
        }
        scope.launch {
            runCatching {
                apiClient.resolvePlayback(
                    session = session,
                    item = current.item,
                    audioSettings = state.audioSettings,
                    playbackSettings = effectiveSettings,
                    capabilities = detectedAudioCapabilities.value,
                    platformKind = platformKind,
                    mediaSourceId = current.mediaSource.id,
                    audioStreamIndex = current.selectedAudioStreamIndex,
                    subtitleStreamIndex = current.selectedSubtitleStreamIndex,
                    explicitSubtitleSelection = true,
                    startPositionTicks = posMs * 10_000L
                )
            }.onSuccess { resolved ->
                playerController.play(
                    resolved = resolved,
                    session = session,
                    audioSettings = state.audioSettings,
                    playbackSettings = effectiveSettings
                )
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorBanner = "Obnovení přehrávání selhalo: ${err.message ?: err}")
                }
            }
        }
    }

    fun switchPlaybackQuality(maxHeight: Int) {
        val current = playerState.value.resolvedPlayback ?: return
        if (current.item.id.startsWith("yt:")) return
        val session = _uiState.value.session ?: return
        val posMs = playerState.value.positionMs.coerceAtLeast(0L)
        val state = _uiState.value
        val videoStream = current.mediaSource.mediaStreams.firstOrNull { it.type == "Video" }
        val maxWidth = when (maxHeight) {
            1080 -> 1920
            720 -> 1280
            480 -> 854
            else -> 0
        }
        val needsTranscode = maxHeight > 0 && videoStream != null && (
            (videoStream.height ?: 0) > maxHeight ||
                (maxWidth > 0 && (videoStream.width ?: 0) > maxWidth)
            )
        if (needsTranscode && !state.serverVideoTranscodingAllowed) {
            emitPlaybackNotice(AppStringsRegistry.current.player.transcodeUnavailableNotice)
            return
        }
        val effectiveSettings = qualityOverrideSettings(
            base = state.playbackSettings,
            maxHeight = maxHeight,
            needsTranscode = needsTranscode
        )
        _uiState.update { it.copy(playbackQualityOverride = maxHeight) }
        scope.launch {
            runCatching {
                apiClient.resolvePlayback(
                    session = session,
                    item = current.item,
                    audioSettings = state.audioSettings,
                    playbackSettings = effectiveSettings,
                    capabilities = detectedAudioCapabilities.value,
                    platformKind = platformKind,
                    mediaSourceId = current.mediaSource.id,
                    audioStreamIndex = current.selectedAudioStreamIndex,
                    subtitleStreamIndex = current.selectedSubtitleStreamIndex,
                    explicitSubtitleSelection = true,
                    startPositionTicks = posMs * 10_000L
                )
            }.onSuccess { resolved ->
                when {
                    maxHeight == 0 -> emitPlaybackNotice(null)
                    needsTranscode && resolved.playbackMethod != PlaybackMethod.TRANSCODE -> {
                        _uiState.update { it.copy(playbackQualityOverride = null) }
                        emitPlaybackNotice(AppStringsRegistry.current.player.transcodeUnavailableNotice)
                    }
                    else -> emitPlaybackNotice(null)
                }
                playerController.play(
                    resolved = resolved,
                    session = session,
                    audioSettings = state.audioSettings,
                    playbackSettings = effectiveSettings
                )
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorBanner = "Změna kvality selhala: ${err.message ?: err}")
                }
            }
        }
    }

    private fun tierBitrateMbps(maxHeight: Int): Int = when (maxHeight) {
        2160 -> 35
        1080 -> 15
        720 -> 8
        480 -> 3
        else -> 0
    }

    private fun qualityOverrideSettings(
        base: PlaybackSettings,
        maxHeight: Int,
        needsTranscode: Boolean
    ): PlaybackSettings {
        val tierBps = tierBitrateMbps(maxHeight)
        return base.copy(
            forceTranscoding = needsTranscode,
            maxDirectPlayHeight = maxHeight,
            maxBitrateMbps = when {
                maxHeight == 0 -> 0
                needsTranscode -> if (base.maxBitrateMbps > 0) {
                    minOf(base.maxBitrateMbps, tierBps)
                } else {
                    tierBps
                }
                else -> base.maxBitrateMbps
            }
        )
    }

    private fun emitPlaybackNotice(message: String?) {
        _uiState.update {
            if (message.isNullOrBlank()) {
                it.copy(playbackNotice = null)
            } else {
                it.copy(
                    playbackNotice = message,
                    playbackNoticeTick = it.playbackNoticeTick + 1
                )
            }
        }
    }

    private suspend fun resolveWithHwFallback(
        session: ServerSession,
        item: EmbyItem,
        state: EmbyAppUiState,
        mediaSourceId: String? = null,
        audioStreamIndex: Int? = null,
        subtitleStreamIndex: Int? = null,
        explicitSubtitleSelection: Boolean = false,
        startPositionTicks: Long = 0L
    ): Triple<cz.sferaplay.emby.ResolvedPlayback, PlaybackSettings, String?> {
        val initialResolved = apiClient.resolvePlayback(
            session = session,
            item = item,
            audioSettings = state.audioSettings,
            playbackSettings = state.playbackSettings,
            capabilities = detectedAudioCapabilities.value,
            platformKind = platformKind,
            mediaSourceId = mediaSourceId,
            audioStreamIndex = audioStreamIndex,
            subtitleStreamIndex = subtitleStreamIndex,
            explicitSubtitleSelection = explicitSubtitleSelection,
            startPositionTicks = startPositionTicks
        )
        val allowAutoFallback =
            state.playbackSettings.maxDirectPlayHeight == 0 &&
            !state.playbackSettings.forceTranscoding
        val videoStream = initialResolved.mediaSource.mediaStreams.firstOrNull { it.type == "Video" }
        if (
            allowAutoFallback &&
            videoStream != null &&
            initialResolved.playbackMethod != PlaybackMethod.TRANSCODE &&
            !playerController.canHardwareDecode(videoStream)
        ) {
            if (!state.serverVideoTranscodingAllowed) {
                _uiState.update { it.copy(playbackQualityOverride = null) }
                return Triple(
                    initialResolved,
                    state.playbackSettings,
                    AppStringsRegistry.current.player.hwTranscodeUnavailableNotice
                )
            }
            val recommended = playerController.recommendedTranscodeMaxHeight(videoStream)
            val targetHeight = if (recommended > 0) recommended else 1080
            val fallbackSettings = qualityOverrideSettings(
                base = state.playbackSettings,
                maxHeight = targetHeight,
                needsTranscode = true
            )
            val fallbackResolved = runCatching {
                apiClient.resolvePlayback(
                    session = session,
                    item = item,
                    audioSettings = state.audioSettings,
                    playbackSettings = fallbackSettings,
                    capabilities = detectedAudioCapabilities.value,
                    platformKind = platformKind,
                    mediaSourceId = initialResolved.mediaSource.id,
                    audioStreamIndex = initialResolved.selectedAudioStreamIndex,
                    subtitleStreamIndex = initialResolved.selectedSubtitleStreamIndex,
                    explicitSubtitleSelection = true,
                    startPositionTicks = startPositionTicks
                )
            }.getOrNull()
            return if (fallbackResolved != null && fallbackResolved.playbackMethod == PlaybackMethod.TRANSCODE) {
                _uiState.update { it.copy(playbackQualityOverride = targetHeight) }
                Triple(
                    fallbackResolved,
                    fallbackSettings,
                    AppStringsRegistry.current.player.hwAutoTranscodeNotice(targetHeight)
                )
            } else {
                _uiState.update { it.copy(playbackQualityOverride = null) }
                Triple(
                    initialResolved,
                    state.playbackSettings,
                    AppStringsRegistry.current.player.hwTranscodeUnavailableNotice
                )
            }
        }
        return Triple(initialResolved, state.playbackSettings, null)
    }

    private fun retryWithServerTranscode(
        failedResolved: cz.sferaplay.emby.ResolvedPlayback,
        positionMs: Long
    ) {
        val session = _uiState.value.session ?: return
        val state = _uiState.value
        scope.launch {
            runCatching {
                apiClient.resolvePlayback(
                    session = session,
                    item = failedResolved.item,
                    audioSettings = state.audioSettings,
                    playbackSettings = state.playbackSettings.copy(forceTranscoding = true),
                    capabilities = detectedAudioCapabilities.value,
                    platformKind = platformKind,
                    mediaSourceId = failedResolved.mediaSource.id,
                    audioStreamIndex = failedResolved.selectedAudioStreamIndex,
                    subtitleStreamIndex = failedResolved.selectedSubtitleStreamIndex,
                    explicitSubtitleSelection = true,
                    startPositionTicks = positionMs.coerceAtLeast(0L) * 10_000L
                )
            }.onSuccess { transcoded ->
                playerController.play(
                    resolved = transcoded,
                    session = session,
                    audioSettings = state.audioSettings,
                    playbackSettings = state.playbackSettings.copy(forceTranscoding = true)
                )
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorBanner = "Transkódování na serveru selhalo: ${err.message ?: err}")
                }
            }
        }
    }

    fun playItem(
        item: EmbyItem,
        resumeFromSaved: Boolean = true,
        explicitMediaSourceId: String? = null
    ) {
        val session = _uiState.value.session ?: return
        val origin = multiServerOriginByItemId[item.id]
        if (origin != null && origin.profileKey() != session.profileKey()) {
            switchSessionAndAct(origin) { playItem(item, resumeFromSaved, explicitMediaSourceId) }
            return
        }
        val state = _uiState.value
        lastAutoTranscodeItemId = null
        autoPlayStreakCount = 0
        clearStillWatchingPrompt()
        if (returnToInfoModalItem == null) {
            _uiState.value.infoModalItem?.let { returnToInfoModalItem = it }
        }
        scope.launch {
            activeStopReportJob?.join()
            _uiState.update {
                it.copy(
                    errorBanner = null,
                    contextMenuItem = null,
                    pendingStreamSelectionItem = null,
                    pendingResumeSelection = null,
                    infoModalItem = null,
                    playbackQualityOverride = null,
                    playbackNotice = null
                )
            }
            runCatching {
                val fullItem = if (item.type != "Series" && item.type != "MusicAlbum") {
                    runCatching { apiClient.getItemDetails(session, item.id) }.getOrDefault(item)
                } else {
                    item
                }

                val itemToPlay: EmbyItem
                val queueAfter: List<EmbyItem>

                when {
                    fullItem.type.equals("Series", ignoreCase = true) -> {
                        val allEps = sortSeriesEpisodes(apiClient.getEpisodes(session, fullItem.id))
                        val firstIdx = allEps.indexOfFirst { !(it.userData?.played ?: false) }.takeIf { it >= 0 } ?: 0
                        itemToPlay = allEps.getOrNull(firstIdx) ?: fullItem
                        queueAfter = if (firstIdx + 1 < allEps.size) allEps.drop(firstIdx + 1) else emptyList()
                    }
                    fullItem.type.equals("MusicAlbum", ignoreCase = true) -> {
                        val tracks = apiClient.getAlbumTracks(session, fullItem.id)
                        itemToPlay = tracks.firstOrNull() ?: fullItem
                        queueAfter = tracks.drop(1)
                    }
                    fullItem.type.equals("Episode", ignoreCase = true) -> {
                        itemToPlay = fullItem
                        val allSeriesEps = fullItem.seriesId
                            ?.let { runCatching { apiClient.getEpisodes(session, it) }.getOrNull() }
                            ?.takeIf { it.isNotEmpty() }
                        val eps = sortSeriesEpisodes(
                            allSeriesEps ?: state.seasonEpisodes.ifEmpty { state.detailEpisodes }
                        )
                        val idx = eps.indexOfFirst { it.id == fullItem.id }
                        queueAfter = if (idx >= 0 && idx + 1 < eps.size) eps.drop(idx + 1) else emptyList()
                    }
                    fullItem.type.equals("Audio", ignoreCase = true) -> {
                        itemToPlay = fullItem
                        val idx = state.detailTracks.indexOfFirst { it.id == fullItem.id }
                        queueAfter = if (idx >= 0 && idx + 1 < state.detailTracks.size) {
                            state.detailTracks.drop(idx + 1)
                        } else {
                            emptyList()
                        }
                    }
                    else -> {
                        itemToPlay = fullItem
                        queueAfter = emptyList()
                    }
                }

                playbackQueue = queueAfter
                _uiState.update { it.copy(nextQueueItem = queueAfter.firstOrNull()) }

                val serverTicks = itemToPlay.userData?.playbackPositionTicks ?: 0L
                val localTicks = item.userData?.playbackPositionTicks ?: 0L
                val startTicks = if (resumeFromSaved) {
                    if (serverTicks > 0L) serverTicks else localTicks
                } else {
                    0L
                }
                val isSameAsDetail = state.detailItem?.id == itemToPlay.id
                val itemWithResume = if (itemToPlay.userData?.playbackPositionTicks != startTicks) {
                    itemToPlay.copy(userData = (itemToPlay.userData ?: EmbyUserData()).copy(playbackPositionTicks = startTicks))
                } else {
                    itemToPlay
                }
                resolveWithHwFallback(
                    session = session,
                    item = itemWithResume,
                    state = state,
                    mediaSourceId = explicitMediaSourceId ?: if (isSameAsDetail) state.selectedMediaSourceId else null,
                    audioStreamIndex = if (isSameAsDetail) state.selectedAudioStreamIndex else null,
                    subtitleStreamIndex = if (isSameAsDetail) state.selectedSubtitleStreamIndex else null,
                    explicitSubtitleSelection = isSameAsDetail,
                    startPositionTicks = startTicks
                )
            }.onSuccess { (resolved, effectiveSettings, notice) ->
                emitPlaybackNotice(notice)
                playerController.play(
                    resolved = resolved,
                    session = session,
                    audioSettings = state.audioSettings,
                    playbackSettings = effectiveSettings
                )
            }.onFailure { err ->
                val returnItem = returnToInfoModalItem
                returnToInfoModalItem = null
                _uiState.update {
                    it.copy(errorBanner = "Přehrávání selhalo: ${err.message ?: err}")
                }
                if (returnItem != null) {
                    openDetailedInfo(returnItem)
                }
            }
        }
    }

    private fun sortSeriesEpisodes(episodes: List<EmbyItem>): List<EmbyItem> {
        return episodes.sortedWith(
            compareBy<EmbyItem>(
                { it.parentIndexNumber ?: Int.MAX_VALUE },
                { it.indexNumber ?: Int.MAX_VALUE },
                { it.name }
            )
        )
    }

    private fun clearStillWatchingPrompt() {
        stillWatchingCountdownJob?.cancel()
        stillWatchingCountdownJob = null
        _uiState.update {
            if (it.stillWatchingPrompt != null) it.copy(stillWatchingPrompt = null) else it
        }
    }

    private fun showStillWatchingPrompt(nextItem: EmbyItem, autoPlayedCount: Int) {
        stillWatchingCountdownJob?.cancel()
        playerController.pause()
        val initialSeconds = 60
        _uiState.update {
            it.copy(
                stillWatchingPrompt = StillWatchingPrompt(
                    nextItem = nextItem,
                    autoPlayedCount = autoPlayedCount,
                    remainingSeconds = initialSeconds
                )
            )
        }
        stillWatchingCountdownJob = scope.launch {
            for (sec in (initialSeconds - 1) downTo 0) {
                delay(1000L)
                val current = _uiState.value.stillWatchingPrompt ?: return@launch
                if (current.nextItem.id != nextItem.id) return@launch
                if (sec == 0) {
                    stopPlayback()
                    return@launch
                }
                _uiState.update {
                    val p = it.stillWatchingPrompt
                    if (p != null && p.nextItem.id == nextItem.id) {
                        it.copy(stillWatchingPrompt = p.copy(remainingSeconds = sec))
                    } else {
                        it
                    }
                }
            }
        }
    }

    fun confirmStillWatching() {
        val next = _uiState.value.stillWatchingPrompt?.nextItem ?: return
        autoPlayStreakCount = 0
        clearStillWatchingPrompt()
        playNextItemNow(next)
    }

    fun playNextInQueue(isAutomatic: Boolean = false) {
        if (isAutomatic && _uiState.value.stillWatchingPrompt != null) return
        val next = playbackQueue.firstOrNull() ?: return
        if (isAutomatic) {
            val limit = _uiState.value.playbackSettings.stillWatchingEpisodeLimit
            if (limit > 0 && autoPlayStreakCount + 1 >= limit) {
                showStillWatchingPrompt(nextItem = next, autoPlayedCount = autoPlayStreakCount)
                return
            }
            autoPlayStreakCount += 1
        } else {
            autoPlayStreakCount = 0
            clearStillWatchingPrompt()
        }
        playNextItemNow(next)
    }

    private fun playNextItemNow(next: EmbyItem) {
        val idx = playbackQueue.indexOfFirst { it.id == next.id }
        val remaining = if (idx >= 0) playbackQueue.drop(idx + 1) else playbackQueue.drop(1)
        playbackQueue = remaining
        _uiState.update {
            it.copy(
                nextQueueItem = remaining.firstOrNull(),
                playbackQualityOverride = null,
                playbackNotice = null
            )
        }
        val session = _uiState.value.session ?: return
        val state = _uiState.value
        scope.launch {
            runCatching {
                resolveWithHwFallback(
                    session = session,
                    item = next,
                    state = state,
                    startPositionTicks = 0L
                )
            }.onSuccess { (resolved, effectiveSettings, notice) ->
                emitPlaybackNotice(notice)
                playerController.play(resolved, session, state.audioSettings, effectiveSettings)
            }
        }
    }

    fun switchActiveAudioStream(stream: EmbyMediaStream) {
        val session = _uiState.value.session ?: return
        val current = playerState.value.resolvedPlayback ?: return
        val posMs = playerState.value.positionMs
        if (current.playbackMethod == PlaybackMethod.TRANSCODE) {
            scope.launch {
                val state = _uiState.value
                val overrideHeight = state.playbackQualityOverride
                val effectiveSettings = if (overrideHeight != null && overrideHeight > 0) {
                    qualityOverrideSettings(
                        base = state.playbackSettings,
                        maxHeight = overrideHeight,
                        needsTranscode = true
                    )
                } else {
                    state.playbackSettings
                }
                runCatching {
                    apiClient.resolvePlayback(
                        session = session,
                        item = current.item,
                        audioSettings = state.audioSettings,
                        playbackSettings = effectiveSettings,
                        capabilities = detectedAudioCapabilities.value,
                        platformKind = platformKind,
                        mediaSourceId = current.mediaSource.id,
                        audioStreamIndex = stream.index,
                        subtitleStreamIndex = current.selectedSubtitleStreamIndex,
                        explicitSubtitleSelection = true,
                        startPositionTicks = posMs * 10_000L
                    )
                }.onSuccess { resolved ->
                    playerController.play(resolved, session, state.audioSettings, effectiveSettings)
                }
            }
        } else {
            playerController.selectAudioStream(stream)
        }
    }

    fun switchActiveSubtitleStream(stream: EmbyMediaStream?) {
        playerController.selectSubtitleStream(stream)
    }

    fun updateAudioPassthroughEnabled(enabled: Boolean) {
        updateAudioSettings(_uiState.value.audioSettings.copy(passthroughEnabled = enabled))
    }

    fun updateAudioCodec(codec: AudioCodec, enabled: Boolean) {
        updateAudioSettings(_uiState.value.audioSettings.withCodec(codec, enabled))
    }

    fun updateMultichannelPcmFallback(enabled: Boolean) {
        updateAudioSettings(_uiState.value.audioSettings.copy(preferMultichannelPcmFallback = enabled))
    }

    private fun updateAudioSettings(newSettings: AudioPassthroughSettings) {
        _uiState.update { it.copy(audioSettings = newSettings) }
        playerController.applyAudioSettings(newSettings)
        scope.launch { storage.saveAudioSettings(newSettings) }
    }

    fun updatePlaybackSettings(newSettings: PlaybackSettings) {
        val prev = _uiState.value.playbackSettings
        _uiState.update { it.copy(playbackSettings = newSettings) }
        RemoteKeyMapper.syncSettings(
            newSettings.remoteRemappingEnabled,
            newSettings.remoteKeyMappings
        )
        scope.launch { storage.savePlaybackSettings(newSettings) }
        val needWeatherRefresh =
            (newSettings.weatherEnabled || newSettings.topBarShowWeather || newSettings.screensaverShowWeather || newSettings.playerShowWeather) &&
                (prev.weatherCity != newSettings.weatherCity ||
                    prev.weatherLatitude != newSettings.weatherLatitude ||
                    prev.weatherLongitude != newSettings.weatherLongitude ||
                    (!prev.weatherEnabled && newSettings.weatherEnabled) ||
                    (!prev.topBarShowWeather && newSettings.topBarShowWeather) ||
                    (!prev.screensaverShowWeather && newSettings.screensaverShowWeather) ||
                    (!prev.playerShowWeather && newSettings.playerShowWeather))
        if (needWeatherRefresh) {
            refreshWeather(force = true)
        }
    }

    fun refreshWeather(force: Boolean = false) {
        val settings = _uiState.value.playbackSettings
        if (!settings.weatherEnabled && !settings.topBarShowWeather && !settings.screensaverShowWeather && !settings.playerShowWeather) return
        val existing = _uiState.value.weatherData
        val nowMs = kotlin.time.Clock.System.now().toEpochMilliseconds()
        if (!force && existing != null && (nowMs - existing.updatedAtEpochMs) < WeatherClient.REFRESH_INTERVAL_MS) {
            return
        }
        weatherJob?.cancel()
        weatherJob = scope.launch {
            _uiState.update { it.copy(isWeatherLoading = true, weatherError = null) }
            val resolvedLat: Double
            val resolvedLon: Double
            val resolvedName: String
            val savedLat = settings.weatherLatitude
            val savedLon = settings.weatherLongitude
            if (savedLat != null && savedLon != null) {
                resolvedLat = savedLat
                resolvedLon = savedLon
                resolvedName = settings.weatherCity.ifBlank { "—" }
            } else {
                val langCode = AppStringsRegistry.resolvedLanguage.code
                val geo = weatherClient.detectLocationByIp(langCode)
                if (geo.isFailure) {
                    _uiState.update {
                        it.copy(
                            isWeatherLoading = false,
                            weatherError = AppStringsRegistry.current.weather.loadError
                        )
                    }
                    return@launch
                }
                val city = geo.getOrThrow()
                resolvedLat = city.latitude
                resolvedLon = city.longitude
                resolvedName = city.name
            }
            val result = weatherClient.fetchForecast(resolvedLat, resolvedLon, resolvedName)
            result.onSuccess { data ->
                _uiState.update {
                    it.copy(
                        weatherData = data,
                        isWeatherLoading = false,
                        weatherError = null
                    )
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isWeatherLoading = false,
                        weatherError = AppStringsRegistry.current.weather.loadError
                    )
                }
            }
        }
    }

    fun searchWeatherCities(query: String) {
        weatherSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _uiState.update { it.copy(weatherCityResults = emptyList(), isSearchingWeatherCity = false) }
            return
        }
        weatherSearchJob = scope.launch {
            _uiState.update { it.copy(isSearchingWeatherCity = true) }
            val langCode = AppStringsRegistry.resolvedLanguage.code
            val results = weatherClient.searchCities(trimmed, langCode).getOrDefault(emptyList())
            _uiState.update { it.copy(weatherCityResults = results, isSearchingWeatherCity = false) }
        }
    }

    fun clearWeatherCityResults() {
        weatherSearchJob?.cancel()
        _uiState.update { it.copy(weatherCityResults = emptyList(), isSearchingWeatherCity = false) }
    }

    fun selectWeatherCity(city: GeocodingCity) {
        val updated = _uiState.value.playbackSettings.copy(
            weatherCity = city.name,
            weatherLatitude = city.latitude,
            weatherLongitude = city.longitude
        )
        _uiState.update { it.copy(weatherCityResults = emptyList(), isSearchingWeatherCity = false) }
        updatePlaybackSettings(updated)
    }

    fun resetWeatherToAutoLocation() {
        val updated = _uiState.value.playbackSettings.copy(
            weatherCity = "",
            weatherLatitude = null,
            weatherLongitude = null
        )
        _uiState.update { it.copy(weatherCityResults = emptyList(), isSearchingWeatherCity = false) }
        updatePlaybackSettings(updated)
    }

    fun exportSystemBackup() {
        val jsonStr = runCatching {
            backupJson.encodeToString(PlaybackSettings.serializer(), _uiState.value.playbackSettings)
        }.getOrNull()
        systemControls.exportBackup(jsonStr)
    }

    fun importSystemBackup() {
        systemControls.importBackup { restoredJson ->
            runCatching {
                backupJson.decodeFromString(PlaybackSettings.serializer(), restoredJson)
            }.onSuccess { restored ->
                updatePlaybackSettings(restored)
            }
        }
    }

    fun updateAiSettings(newSettings: AiAssistantSettings) {
        _uiState.update { it.copy(aiSettings = newSettings, aiTestStatus = null) }
        scope.launch { storage.saveAiSettings(newSettings) }
    }

    fun testAiConnection() {
        val current = _uiState.value.aiSettings
        scope.launch {
            _uiState.update { it.copy(isTestingAi = true, aiTestStatus = null) }
            val result = runCatching { aiAssistantClient.testConnection(current) }
            _uiState.update {
                it.copy(
                    isTestingAi = false,
                    aiTestStatus = result.fold(
                        onSuccess = { ok -> ok },
                        onFailure = { err -> "Chyba: ${err.message ?: err}" }
                    )
                )
            }
        }
    }

    fun clearErrorBanner() {
        _uiState.update { it.copy(errorBanner = null) }
    }

    companion object {
        private val backupJson = Json { ignoreUnknownKeys = true }
        private const val LIBRARY_CACHE_TTL_MS = 10 * 60 * 1000L
        private const val PREVIEW_CACHE_TTL_MS = 10 * 60 * 1000L
        const val FAVORITES_PREVIEW_ID = "__favorites__"
    }
}
