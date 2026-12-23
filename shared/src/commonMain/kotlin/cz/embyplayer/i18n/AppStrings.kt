package cz.embyplayer.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.concurrent.Volatile

data class CommonStrings(
    val back: String,
    val close: String,
    val cancel: String,
    val ok: String,
    val done: String,
    val next: String,
    val refresh: String,
    val search: String,
    val retry: String,
    val loading: String,
    val active: String,
    val inactive: String,
    val options: String,
    val play: String,
    val unknownError: String,
    val qrError: String,
    val seriesLabel: String,
    val episodesCount: (count: Int) -> String,
    val weekdayNames: List<String> // Monday .. Sunday
)

data class NavStrings(
    val home: String,
    val movies: String,
    val series: String,
    val music: String,
    val collections: String,
    val favorites: String,
    val search: String,
    val voiceControl: String,
    val voiceShort: String,
    val listening: String,
    val listeningShort: String,
    val aiAssistant: String,
    val youtube: String,
    val switchUser: String,
    val userShort: String,
    val settings: String,
    val serverAdmin: String,
    val systemControls: String,
    val power: String,
    val logout: String
)

data class ShellStrings(
    val tapToDismiss: (message: String) -> String,
    val tapToCancel: (message: String) -> String,
    val undervoltageBadge: String,
    val tempBadge: (temp: String) -> String,
    val powerBadge: String,
    val chipAll: String,
    val chipGenres: String,
    val chipYears: String,
    val chipRatings: String,
    val chipUnwatched: String,
    val chipInProgress: String,
    val chipFavorites: String,
    val emptyLibraryNamed: (title: String) -> String,
    val emptyFavorites: String,
    val pinLabel: String,
    val confirm: String,
    val powerTitle: String,
    val powerRestartAppTitle: String,
    val powerRebootTitle: String,
    val powerShutdownTitle: String,
    val powerRestartAppBody: String,
    val powerRebootBody: String,
    val powerShutdownBodyCec: String,
    val powerShutdownBody: String,
    val powerSleepDisplay: String,
    val powerSleepDisplayAndTv: String,
    val powerWakeTv: String,
    val powerSuspendOs: String,
    val powerRestartApp: String,
    val powerRebootDevice: String,
    val powerShutdownDevice: String
)

data class SettingsCategoryStrings(
    val playbackLabel: String,
    val playbackSubtitle: String,
    val audioLabel: String,
    val audioSubtitle: String,
    val subtitlesLabel: String,
    val subtitlesSubtitle: String,
    val displayLabel: String,
    val displaySubtitle: String,
    val aiVoiceLabel: String,
    val aiVoiceSubtitle: String,
    val serverLabel: String,
    val serverSubtitle: String,
    val offlineLabel: String,
    val offlineSubtitle: String,
    val securityLabel: String,
    val securitySubtitle: String,
    val systemLabel: String,
    val systemSubtitle: String
)

data class VoiceStrings(
    val listeningMic: String,
    val noSpeechCaptured: String,
    val micError: (detail: String) -> String,
    val preparingModel: (langLabel: String) -> String,
    val downloadingModel: (langLabel: String) -> String,
    val extractingModel: String,
    val loadingModel: String,
    val modelIncomplete: (name: String) -> String,
    val modelFailed: (detail: String) -> String,
    val noMicrophone: String,
    val recognizedPrefix: (text: String) -> String,
    val hearingPrefix: (text: String) -> String,
    val langCzech: String,
    val langEnglish: String
)

data class LibraryStrings(
    val sortName: String,
    val sortDateAdded: String,
    val sortReleaseYear: String,
    val sortRating: String,
    val sortEpisode: String,
    val sortByLine: (sortLabel: String, pos: Int, total: Int) -> String,
    val chooseFilterLine: (count: Int) -> String,
    val filterTitle: String,
    val filterLibraryTitle: String,
    val filterAction: String,
    val filterHintRight: String,
    val filterGenres: String,
    val filterYears: String,
    val filterRatings: String,
    val filterStatus: String,
    val filterAll: String,
    val filterAllGenres: String,
    val filterAllYears: String,
    val filterAnyRating: String,
    val filterAllItems: String,
    val genreCountLabel: (count: Int) -> String,
    val groupCountLabel: (count: Int) -> String,
    val olderYearsBucket: String,
    val statusUnwatched: String,
    val statusInProgress: String,
    val statusFavorites: String,
    val resetAllFilters: String,
    val resetFilters: String,
    val loadingItems: String,
    val emptyFiltered: String,
    val optionsAndFilters: String,
    val optionsTitle: String,
    val optionsArrowLabel: String,
    val backLabel: String,
    val backOneLevelDesc: String,
    val noInfoAvailable: String,
    val filterPaneDescription: String,
    val activeFiltersLabel: (summary: String) -> String,
    val shownCountLabel: (shown: Int, total: Int) -> String,
    val itemsCountLabel: (shown: Int, total: Int) -> String,
    val sortByTitle: String,
    val filtersTitle: String,
    val quickFilterLabel: String,
    val quickFilterPlaceholder: String,
    val detailAndTracks: (name: String) -> String,
    val addToFavorites: String,
    val removeFromFavorites: String,
    val voiceSearch: String,
    val searchOnServer: String,
    val refreshCache: String,
    val backToHome: String,
    val watched: String,
    val inProgress: String,
    val favorite: String,
    val jumpFilterLabel: String
)

data class LoginStrings(
    val subtitle: String,
    val wifiSystemButton: String,
    val offlineTitle: String,
    val offlineSubtitle: String,
    val setupWifiButton: String,
    val savedProfiles: String,
    val lanPlusRemote: String,
    val localServers: String,
    val localUrlLabel: String,
    val remoteSectionTitle: String,
    val remoteUrlLabel: String,
    val headerNameLabel: String,
    val secretTokenLabel: String,
    val showToken: String,
    val hideToken: String,
    val generateToken: String,
    val tokenGeneratedNotice: String,
    val copyToken: String,
    val tokenCopiedNotice: String,
    val copyCfWafRule: String,
    val cfWafCopiedNotice: String,
    val importConfigPlaceholder: String,
    val configImportedNotice: String,
    val invalidConfigNotice: String,
    val lanFailoverHint: String,
    val serverUsers: String,
    val loadUsers: String,
    val loadingUsers: String,
    val noPublicUsersHint: String,
    val usernameLabel: String,
    val passwordLabel: String,
    val signInConfirm: String,
    val verifyServer: String,
    val signIn: String,
    val connecting: String,
    val languageLabel: String
)

data class HomeStrings(
    val emptyLibrary: String,
    val continueWatching: String,
    val nextUp: String,
    val latestMovies: String,
    val latestSeries: String,
    val recentlyAdded: String
)

data class DetailStrings(
    val resume: (position: String) -> String,
    val playFromStart: String,
    val playNextEpisode: String,
    val playAlbum: String,
    val play: String,
    val watched: String,
    val markWatched: String,
    val inFavorites: String,
    val favorite: String,
    val trailer: String,
    val hidePlaylists: String,
    val addPlaylist: String,
    val downloadingCancelPct: (pct: Int) -> String,
    val downloadingCancel: String,
    val playOffline: String,
    val deleteDownloaded: String,
    val downloadOffline: String,
    val addToPlaylistTitle: String,
    val loadingPlaylists: String,
    val noPlaylistsYet: String,
    val newPlaylistLabel: String,
    val newPlaylistPlaceholder: String,
    val createButton: String,
    val errorPrefix: String,
    val mediaVersionsTitle: String,
    val versionFallback: String,
    val audioTracksTitle: String,
    val subtitlesTitle: String,
    val hideSearch: String,
    val downloadSubtitles: String,
    val off: String,
    val langCzechCz: String,
    val langSlovakSk: String,
    val langEnglishEn: String,
    val searchingSubtitles: String,
    val downloadsCount: (count: Int) -> String,
    val hashMatch: String,
    val downloadingShort: String,
    val downloadShort: String,
    val seasonsTitle: String,
    val episodesTitle: (count: Int) -> String,
    val castTitle: String
)

data class ModalStrings(
    val resumeTitle: String,
    val resumeFrom: (time: String) -> String,
    val playFromStart: String,
    val inProgressAt: (time: String) -> String,
    val openSeriesFolder: String,
    val markUnwatched: String,
    val markWatched: String,
    val removeFromFavorites: String,
    val addToFavorites: String,
    val detailedInfo: String,
    val selectStreamVersion: (count: Int) -> String,
    val noMoreInfo: String,
    val availableStreamsTitle: (count: Int) -> String,
    val versionNumber: (num: Int) -> String,
    val playThisVersion: String,
    val castAndCrewTitle: String,
    val stillWatchingTitle: String,
    val nextEpisodeLabel: (name: String) -> String,
    val stillWatchingCountdown: (seconds: Int) -> String,
    val yesContinue: String,
    val stop: String
)

data class AiStrings(
    val title: String,
    val localSearchSubtitle: String,
    val setupAiApi: String,
    val clearChat: String,
    val introPrompt: String,
    val quickPrompts: List<String>,
    val thinkingFallback: String,
    val recommendationsTitle: (count: Int) -> String,
    val detailsButton: String,
    val inputPlaceholder: String,
    val sendButton: String,
    val voiceButton: String,
    val listening: String
)

data class PlayerStrings(
    val chapterFallback: (num: Int) -> String,
    val lastChapter: (idx: Int, total: Int, label: String) -> String,
    val firstChapter: (total: Int, label: String) -> String,
    val mpvWindowTitle: String,
    val bufferingTitle: String,
    val bufferAhead: (sec: Long) -> String,
    val introSkipped: String,
    val skipIntro: String,
    val nextInSec: (sec: Long) -> String,
    val nextEpisode: String,
    val playNow: String,
    val sleepEnd: String,
    val sleepMins: (mins: Int) -> String,
    val closePlayer: String,
    val transcodeFallbackButton: String,
    val playerFallbackTitle: String,
    val seasonLabel: (num: Int) -> String,
    val episodeLabel: (num: Int) -> String,
    val chapterOfLabel: (idx: Int, total: Int, name: String) -> String,
    val endShort: (clock: String) -> String,
    val endClock: (clock: String) -> String,
    val prevChapter: String,
    val toStart: String,
    val back10s: String,
    val playPause: String,
    val stopPlayback: String,
    val forward30s: String,
    val nextChapter: String,
    val nextItem: (name: String) -> String,
    val chaptersCount: (count: Int) -> String,
    val chaptersTitle: String,
    val audioTracks: String,
    val subtitles: String,
    val playbackSettings: String,
    val selectAudioTitle: String,
    val selectSubtitleTitle: String,
    val currentBadge: String,
    val optionsTitle: String,
    val playbackSpeed: String,
    val sleepTimer: String,
    val off: String,
    val endOfVideo: String,
    val avSyncButton: String,
    val avSyncTitle: String,
    val audioDelayMs: (ms: Long) -> String,
    val subtitleDelayMs: (ms: Long) -> String,
    val voiceCommand: String
)

data class SearchStrings(
    val inputLabel: String,
    val inputPlaceholder: String,
    val voiceButton: String,
    val listening: String,
    val voiceContentDesc: String,
    val hintWithVoice: String,
    val hintWithoutVoice: String,
    val noResults: (query: String) -> String
)

data class KeyboardStrings(
    val openKeyboard: String,
    val showTouchKeyboard: String,
    val textInputDefaultLabel: String,
    val cursorHint: String,
    val upperCase: String,
    val lowerCase: String,
    val space: String,
    val clearAll: String,
    val backspace: String,
    val specialLettersLabel: String
)

data class UpdateStrings(
    val cardTitle: String,
    val currentVersionLine: (version: String) -> String,
    val checkButton: String,
    val checkingButton: String,
    val installButtonWindows: String,
    val installButtonLinuxDeb: String,
    val installButtonLinuxKiosk: String,
    val installingButton: String,
    val copyLinkButton: String,
    val linkCopiedNotice: String,
    val updateAvailableTitle: (version: String, name: String) -> String,
    val upToDateTitle: (version: String) -> String,
    val preparingUpdate: String,
    val downloadingProgress: (name: String, downMb: String, totalMb: String, pct: Int) -> String,
    val downloadingSimple: (name: String, downMb: String) -> String,
    val verifyingSha256: String,
    val sha256Mismatch: String,
    val startingWindowsInstaller: String,
    val windowsInstallerStarted: String,
    val installingKioskUpdate: String,
    val kioskUpdateDone: String,
    val waitingForPkexec: String,
    val debInstalledRestart: String,
    val debDownloadedManual: (path: String) -> String,
    val missingInstallerAsset: (type: String) -> String,
    val androidNote: String,
    val macosNote: String,
    val unsupportedNote: String,
    val olderKioskNote: (scriptPath: String) -> String,
    val downloadFailedHttp: (code: Int) -> String,
    val scriptFailed: (code: Int) -> String,
    val debInstallFailed: (code: Int) -> String,
    val invalidHttpsUrl: String,
    val missingPlatformAsset: String,
    val releaseMissingVersion: String,
    val errHttp404: String,
    val errHttp403: String,
    val errHttp401: String,
    val errHttp5xx: (code: Int) -> String,
    val errHttpOther: (code: Int) -> String,
    val errNoNetwork: String,
    val errTimeout: String,
    val errSsl: String,
    val errGeneric: (detail: String) -> String
)

data class SettingsLanguageStrings(
    val cardTitle: String,
    val cardSubtitle: String,
    val systemDefaultLabel: String,
    val systemDefaultDescription: (resolvedName: String) -> String,
    val displayCardTitle: String,
    val showYouTubeTitle: String,
    val showYouTubeSubtitle: String,
    val oskTitle: String,
    val oskModeAutoLabel: String,
    val oskModeAutoDesc: String,
    val oskModeAlwaysLabel: String,
    val oskModeAlwaysDesc: String,
    val oskModeNeverLabel: String,
    val oskModeNeverDesc: String
)

data class AppStrings(
    val language: AppLanguage,
    val common: CommonStrings,
    val nav: NavStrings,
    val shell: ShellStrings,
    val settingsCat: SettingsCategoryStrings,
    val voice: VoiceStrings,
    val library: LibraryStrings,
    val login: LoginStrings,
    val home: HomeStrings,
    val detail: DetailStrings,
    val modals: ModalStrings,
    val ai: AiStrings,
    val player: PlayerStrings,
    val search: SearchStrings,
    val keyboard: KeyboardStrings,
    val update: UpdateStrings,
    val settingsLang: SettingsLanguageStrings
)

fun stringsFor(language: AppLanguage): AppStrings = when (language.resolve()) {
    AppLanguage.CS -> CsAppStrings
    AppLanguage.EN, AppLanguage.SYSTEM -> EnAppStrings
}

val LocalAppStrings = staticCompositionLocalOf<AppStrings> { EnAppStrings }
val LocalAppLanguage = staticCompositionLocalOf<AppLanguage> { AppLanguage.SYSTEM }

object AppStringsRegistry {
    @Volatile
    private var _preference: AppLanguage = AppLanguage.SYSTEM

    @Volatile
    private var _resolved: AppLanguage = AppLanguage.SYSTEM.resolve()

    @Volatile
    private var _current: AppStrings = stringsFor(_resolved)

    val preference: AppLanguage get() = _preference
    val resolvedLanguage: AppLanguage get() = _resolved
    val current: AppStrings get() = _current

    fun update(preference: AppLanguage) {
        val resolved = preference.resolve()
        _preference = preference
        if (resolved != _resolved) {
            _resolved = resolved
            _current = stringsFor(resolved)
        }
    }
}
