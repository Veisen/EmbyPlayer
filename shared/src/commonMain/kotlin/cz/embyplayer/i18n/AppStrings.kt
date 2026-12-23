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
    val unknownError: String,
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
    val youtube: String,
    val settings: String,
    val serverAdmin: String,
    val systemControls: String,
    val power: String,
    val logout: String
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
    val addPlaylist: String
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
    val login: LoginStrings,
    val home: HomeStrings,
    val detail: DetailStrings,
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
