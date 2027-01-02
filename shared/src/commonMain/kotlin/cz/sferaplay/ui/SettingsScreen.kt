package cz.sferaplay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cz.sferaplay.emby.generateSecureRemoteToken
import cz.sferaplay.i18n.AppLanguage
import cz.sferaplay.i18n.LocalAppLanguage
import cz.sferaplay.i18n.LocalAppStrings
import cz.sferaplay.model.AiAssistantSettings
import cz.sferaplay.model.AiProviderPreset
import cz.sferaplay.model.AudioCodec
import cz.sferaplay.model.AudioPassthroughSettings
import cz.sferaplay.model.ConfigTransfer
import cz.sferaplay.model.DetectedAudioCapabilities
import cz.sferaplay.model.OnScreenKeyboardMode
import cz.sferaplay.model.PlatformKind
import cz.sferaplay.model.PlaybackSettings
import cz.sferaplay.model.RemoteActionKind
import cz.sferaplay.model.RemoteKeyMapping
import cz.sferaplay.model.ScreensaverTheme
import cz.sferaplay.model.ServerSession
import cz.sferaplay.model.SharedConfigBundle
import cz.sferaplay.storage.CacheStats
import cz.sferaplay.storage.DownloadStatus
import cz.sferaplay.storage.OfflineDownloadItem
import cz.sferaplay.system.AppUpdateChecker
import cz.sferaplay.system.AppUpdateInfo
import cz.sferaplay.system.AppUpdateInstaller
import cz.sferaplay.system.InputDeviceType
import cz.sferaplay.system.LocalAdbControl
import cz.sferaplay.system.LocalAdbStatus
import cz.sferaplay.system.RemoteKeyMapper
import kotlinx.coroutines.launch

enum class SettingsCategory(
    val label: String,
    val subtitle: String,
    val icon: ImageVector
) {
    PLAYBACK("Přehrávání", "Video, bitrate, transkódování, další díl", Icons.Default.PlayArrow),
    AUDIO("Zvuk", "Passthrough, kodeky, jazyk zvuku", Icons.Default.Audiotrack),
    SUBTITLES("Titulky", "Jazyk a vzhled titulků", Icons.Default.Subtitles),
    DISPLAY("Rozhraní a jazyk", "Jazyk aplikace, horní lišta, klávesnice", Icons.Default.Tv),
    SCREENSAVER("Spořič a uspání", "Spořič obrazovky a vypnutí TV", Icons.Default.Bedtime),
    WEATHER("Počasí", "Město, jednotky °C/°F a předpověď", Icons.Default.Cloud),
    LAUNCHER("Launcher a asistent", "Výchozí TV launcher, aplikace a mikrofon", Icons.Default.Apps),
    REMOTE("Ovladač a tlačítka", "Připojená zařízení a mapování tlačítek", Icons.Default.SettingsRemote),
    AI_VOICE("AI a hlas", "Chytrý asistent a doporučení", Icons.Default.AutoAwesome),
    SERVER("Server a účet", "Připojení, token, QR kód, správa", Icons.Default.Dns),
    OFFLINE("Offline a cache", "Stažené soubory a cache na disku", Icons.Default.Download),
    SECURITY("Zabezpečení", "Rodičovský zámek (PIN)", Icons.Default.Security),
    SYSTEM("Systém (RPi / Linux)", "Displej, Wi-Fi, BT, CEC, SSH, napájení", Icons.Default.Tune);

    fun localizedLabel(strings: cz.sferaplay.i18n.AppStrings): String = when (this) {
        PLAYBACK -> strings.settingsCat.playbackLabel
        AUDIO -> strings.settingsCat.audioLabel
        SUBTITLES -> strings.settingsCat.subtitlesLabel
        DISPLAY -> strings.settingsCat.displayLabel
        SCREENSAVER -> strings.settingsCat.screensaverLabel
        WEATHER -> strings.settingsCat.weatherLabel
        LAUNCHER -> strings.settingsCat.launcherLabel
        REMOTE -> strings.settingsCat.remoteLabel
        AI_VOICE -> strings.settingsCat.aiVoiceLabel
        SERVER -> strings.settingsCat.serverLabel
        OFFLINE -> strings.settingsCat.offlineLabel
        SECURITY -> strings.settingsCat.securityLabel
        SYSTEM -> strings.settingsCat.systemLabel
    }

    fun localizedSubtitle(strings: cz.sferaplay.i18n.AppStrings): String = when (this) {
        PLAYBACK -> strings.settingsCat.playbackSubtitle
        AUDIO -> strings.settingsCat.audioSubtitle
        SUBTITLES -> strings.settingsCat.subtitlesSubtitle
        DISPLAY -> strings.settingsCat.displaySubtitle
        SCREENSAVER -> strings.settingsCat.screensaverSubtitle
        WEATHER -> strings.settingsCat.weatherSubtitle
        LAUNCHER -> strings.settingsCat.launcherSubtitle
        REMOTE -> strings.settingsCat.remoteSubtitle
        AI_VOICE -> strings.settingsCat.aiVoiceSubtitle
        SERVER -> strings.settingsCat.serverSubtitle
        OFFLINE -> strings.settingsCat.offlineSubtitle
        SECURITY -> strings.settingsCat.securitySubtitle
        SYSTEM -> strings.settingsCat.systemSubtitle
    }
}

private data class BitrateOption(val mbps: Int, val label: String)

private fun bitrateOptions(s: cz.sferaplay.i18n.SettingsStrings) = listOf(
    BitrateOption(0, s.bitrateUnlimited),
    BitrateOption(80, "80 Mbps"),
    BitrateOption(40, "40 Mbps"),
    BitrateOption(20, "20 Mbps"),
    BitrateOption(10, "10 Mbps"),
    BitrateOption(4, s.bitrateMobile)
)

private data class LanguageOption(val code: String, val label: String)

private fun audioLanguageOptions(s: cz.sferaplay.i18n.SettingsStrings) = listOf(
    LanguageOption("auto", s.langAutoFile),
    LanguageOption("ces", s.langCzech),
    LanguageOption("slk", s.langSlovak),
    LanguageOption("eng", s.langEnglish),
    LanguageOption("deu", s.langGerman),
    LanguageOption("pol", s.langPolish),
    LanguageOption("jpn", s.langJapanese)
)

private fun subtitleLanguageOptions(s: cz.sferaplay.i18n.SettingsStrings) = listOf(
    LanguageOption("off", s.langOff),
    LanguageOption("ces", s.langCzech),
    LanguageOption("slk", s.langSlovak),
    LanguageOption("eng", s.langEnglish),
    LanguageOption("deu", s.langGerman),
    LanguageOption("pol", s.langPolish),
    LanguageOption("auto", s.langAutoFile)
)

private data class ResolutionOption(val height: Int, val label: String)

private fun directPlayResolutionOptions(s: cz.sferaplay.i18n.SettingsStrings) = listOf(
    ResolutionOption(0, s.resUnlimited),
    ResolutionOption(2160, "4K (2160p)"),
    ResolutionOption(1080, "Full HD (1080p)"),
    ResolutionOption(720, "HD (720p)"),
    ResolutionOption(480, "SD (480p)")
)

@Suppress("DEPRECATION")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    session: ServerSession,
    platformKind: PlatformKind,
    audioSettings: AudioPassthroughSettings,
    playbackSettings: PlaybackSettings,
    aiSettings: AiAssistantSettings = AiAssistantSettings(),
    aiTestStatus: String? = null,
    isTestingAi: Boolean = false,
    connectionTestStatus: String? = null,
    isTestingConnection: Boolean = false,
    detectedCapabilities: DetectedAudioCapabilities,
    cacheStats: CacheStats,
    offlineDownloads: List<OfflineDownloadItem> = emptyList(),
    downloadDirectoryPath: String = "",
    canOpenDownloadDirectory: Boolean = false,
    canChangeDownloadDirectory: Boolean = false,
    hasCustomDownloadDirectory: Boolean = false,
    onPlayOfflineDownload: (OfflineDownloadItem) -> Unit = {},
    onCancelOrDeleteDownload: (String) -> Unit = {},
    onOpenDownloadDirectory: () -> Unit = {},
    onPickDownloadDirectory: () -> Unit = {},
    onResetDownloadDirectory: () -> Unit = {},
    onTogglePassthrough: (Boolean) -> Unit,
    onToggleCodec: (AudioCodec, Boolean) -> Unit,
    onTogglePcmFallback: (Boolean) -> Unit,
    onUpdatePlaybackSettings: (PlaybackSettings) -> Unit,
    isDesktopFullscreen: Boolean = false,
    onSetDesktopFullscreen: ((Boolean) -> Unit)? = null,
    onUpdateAiSettings: (AiAssistantSettings) -> Unit = {},
    onTestAiConnection: () -> Unit = {},
    onUpdateConnectionConfig: (localUrl: String, remoteUrl: String, headerName: String, token: String) -> Unit = { _, _, _, _ -> },
    onSwitchConnectionEndpoint: (useRemote: Boolean) -> Unit = {},
    onTestRemoteConnection: (remoteUrl: String, headerName: String, token: String) -> Unit = { _, _, _ -> },
    onApplyImportedAiConfig: (SharedConfigBundle) -> Unit = {},
    onRequestParentalPin: (title: String, onUnlocked: () -> Unit) -> Unit = { _, action -> action() },
    isServerAdmin: Boolean = false,
    onOpenServerAdmin: () -> Unit = {},
    isSystemControlsSupported: Boolean = false,
    onOpenSystemControls: () -> Unit = {},
    platformSleepPermissionEnabled: Boolean? = null,
    onOpenPlatformSleepSettings: (() -> Unit)? = null,
    onTestPlatformSleep: (() -> Unit)? = null,
    onPreviewScreensaver: () -> Unit = {},
    onRefreshCapabilities: () -> Unit,
    onClearCache: () -> Unit,
    onLogout: () -> Unit,
    onBack: (() -> Unit)? = null,
    initialCategory: SettingsCategory = SettingsCategory.PLAYBACK,
    clockText: String = "",
    dateText: String = "",
    weatherData: cz.sferaplay.weather.WeatherData? = null,
    weatherCityResults: List<cz.sferaplay.weather.GeocodingCity> = emptyList(),
    isSearchingWeatherCity: Boolean = false,
    onSearchWeatherCity: (String) -> Unit = {},
    onClearWeatherCitySearch: () -> Unit = {},
    onSelectWeatherCity: (cz.sferaplay.weather.GeocodingCity) -> Unit = {},
    onResetWeatherToAutoLocation: () -> Unit = {},
    onOpenWeather: () -> Unit = {},
    savedSessions: List<ServerSession> = emptyList(),
    serverStatuses: Map<String, cz.sferaplay.model.ServerStatus> = emptyMap(),
    onSetMultiServerMode: (Boolean) -> Unit = {},
    onOpenAddServer: () -> Unit = {},
    onSwitchSession: (ServerSession) -> Unit = {},
    onRenameSavedSession: (ServerSession, String) -> Unit = { _, _ -> },
    onSetDefaultSavedSession: (ServerSession) -> Unit = {},
    onRemoveSavedSession: (ServerSession) -> Unit = {},
    onRefreshServerStatuses: () -> Unit = {},
    onRegisterRecoverFocus: ((() -> Boolean)?) -> Unit = {}
) {
    val clipboard = LocalClipboardManager.current
    val tvLauncherState by cz.sferaplay.system.TvAppsLauncher.state.collectAsState()
    val remoteMapperState by RemoteKeyMapper.state.collectAsState()
    val ws = LocalAppStrings.current.weather
    val categories = remember(isSystemControlsSupported, tvLauncherState.isSupported, remoteMapperState.isSupported) {
        SettingsCategory.entries.filter { cat ->
            when (cat) {
                SettingsCategory.SYSTEM -> isSystemControlsSupported
                SettingsCategory.LAUNCHER -> tvLauncherState.isSupported
                SettingsCategory.REMOTE -> remoteMapperState.isSupported
                else -> true
            }
        }
    }
    var selectedCategory by remember(initialCategory, categories) {
        mutableStateOf(
            if (initialCategory in categories) initialCategory else SettingsCategory.PLAYBACK
        )
    }
    LaunchedEffect(Unit) {
        if (tvLauncherState.isSupported) {
            cz.sferaplay.system.TvAppsLauncher.refreshStatus()
            cz.sferaplay.system.TvAppsLauncher.refreshApps()
        }
        if (remoteMapperState.isSupported) {
            RemoteKeyMapper.refreshStatus()
            RemoteKeyMapper.refreshConnectedDevices()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            RemoteKeyMapper.stopKeyCapture()
            RemoteKeyMapper.clearCapturedKey()
        }
    }
    val firstFocusRequester = remember { FocusRequester() }
    val contentScrollState = rememberScrollState()

    LaunchedEffect(selectedCategory) {
        contentScrollState.scrollTo(0)
    }

    DisposableEffect(Unit) {
        onRegisterRecoverFocus { runCatching { firstFocusRequester.requestFocus() }.isSuccess }
        onDispose { onRegisterRecoverFocus(null) }
    }

    val renderActiveCategory: @Composable () -> Unit = {
        val strings = LocalAppStrings.current
        val st = strings.settings
        val common = strings.common
        val detail = strings.detail
        when (selectedCategory) {
            SettingsCategory.PLAYBACK -> {
                SettingsCard(title = st.playbackCardTitle) {
                    Text(
                        text = st.maxBitrateLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    Text(
                        text = st.maxBitrateHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        bitrateOptions(st).forEach { option ->
                            val selected = playbackSettings.maxBitrateMbps == option.mbps
                            EstuaryFilterChip(
                                selected = selected,
                                onClick = {
                                    onUpdatePlaybackSettings(playbackSettings.copy(maxBitrateMbps = option.mbps))
                                },
                                label = option.label
                            )
                        }
                    }

                    HorizontalDivider(color = EstuaryColors.BorderSubtle)

                    Text(
                        text = st.maxDirectPlayResLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    Text(
                        text = st.maxDirectPlayResHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        directPlayResolutionOptions(st).forEach { option ->
                            EstuaryFilterChip(
                                selected = playbackSettings.maxDirectPlayHeight == option.height,
                                onClick = {
                                    onUpdatePlaybackSettings(playbackSettings.copy(maxDirectPlayHeight = option.height))
                                },
                                label = option.label
                            )
                        }
                    }

                    HorizontalDivider(color = EstuaryColors.BorderSubtle)

                    SettingsToggleRow(
                        title = st.forceTranscodeTitle,
                        subtitle = st.forceTranscodeSubtitle,
                        checked = playbackSettings.forceTranscoding,
                        onCheckedChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(forceTranscoding = it))
                        }
                    )

                    SettingsToggleRow(
                        title = st.preferHevcTitle,
                        subtitle = st.preferHevcSubtitle,
                        checked = playbackSettings.preferHevcInTranscode,
                        onCheckedChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(preferHevcInTranscode = it))
                        }
                    )

                    if (platformKind != PlatformKind.DESKTOP) {
                        SettingsToggleRow(
                            title = st.autoSwitchDisplayTitle,
                            subtitle = st.autoSwitchDisplaySubtitle,
                            checked = playbackSettings.autoSwitchDisplayMode,
                            onCheckedChange = {
                                onUpdatePlaybackSettings(playbackSettings.copy(autoSwitchDisplayMode = it))
                            }
                        )
                    }

                    SettingsToggleRow(
                        title = st.autoPlayNextTitle,
                        subtitle = st.autoPlayNextSubtitle,
                        checked = playbackSettings.autoPlayNextEpisode,
                        onCheckedChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(autoPlayNextEpisode = it))
                        }
                    )

                    if (playbackSettings.autoPlayNextEpisode) {
                        Text(
                            text = st.stillWatchingTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary
                        )
                        Text(
                            text = st.stillWatchingHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = EstuaryColors.TextSecondary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                0 to st.langOff,
                                2 to st.episodeNth(2),
                                3 to st.episodeNth(3),
                                4 to st.episodeNth(4),
                                5 to st.episodeNth(5),
                                6 to st.episodeNth(6)
                            ).forEach { (limit, label) ->
                                EstuaryFilterChip(
                                    selected = playbackSettings.stillWatchingEpisodeLimit == limit,
                                    onClick = {
                                        onUpdatePlaybackSettings(playbackSettings.copy(stillWatchingEpisodeLimit = limit))
                                    },
                                    label = label
                                )
                            }
                        }
                    }

                    SettingsToggleRow(
                        title = st.autoSkipIntroTitle,
                        subtitle = st.autoSkipIntroSubtitle,
                        checked = playbackSettings.autoSkipIntro,
                        onCheckedChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(autoSkipIntro = it))
                        }
                    )

                    if (platformKind == PlatformKind.DESKTOP) {
                        if (onSetDesktopFullscreen != null) {
                            SettingsToggleRow(
                                title = st.fullscreenTitle,
                                subtitle = st.fullscreenSubtitle,
                                checked = isDesktopFullscreen,
                                onCheckedChange = onSetDesktopFullscreen
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        EstuaryTextInput(
                            value = playbackSettings.vlcLibraryPath,
                            onValueChange = {
                                onUpdatePlaybackSettings(playbackSettings.copy(vlcLibraryPath = it))
                            },
                            label = st.vlcPathLabel,
                            placeholder = "C:\\Program Files\\VideoLAN\\VLC / /Applications/VLC.app/Contents/MacOS/lib",
                            modifier = Modifier.fillMaxWidth()
                        )
                        EstuaryTextInput(
                            value = playbackSettings.mpvExecutablePath,
                            onValueChange = {
                                onUpdatePlaybackSettings(playbackSettings.copy(mpvExecutablePath = it))
                            },
                            label = st.mpvPathLabel,
                            placeholder = "/usr/bin/mpv / C:\\mpv\\mpv.exe",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            SettingsCategory.AUDIO -> {
                SettingsCard(title = st.audioCardTitle) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .revealTopOnFocus(contentScrollState),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = st.detectedOutput(detectedCapabilities.outputDeviceName),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = EstuaryColors.AccentBright
                            )
                            val hwCodecs = if (detectedCapabilities.supportedPassthroughCodecs.isEmpty()) {
                                st.pcmOnlyNoHw
                            } else {
                                detectedCapabilities.supportedPassthroughCodecs.joinToString(", ") { it.displayName }
                            }
                            Text(
                                text = st.supportedByDevice(hwCodecs, detectedCapabilities.maxChannelCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = EstuaryColors.TextSecondary
                            )
                            if (detectedCapabilities.note.isNotBlank()) {
                                Text(
                                    text = detectedCapabilities.note,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EstuaryColors.TextSecondary
                                )
                            }
                        }
                        EstuaryActionButton(
                            text = common.refresh,
                            isPrimary = false,
                            onClick = onRefreshCapabilities
                        )
                    }

                    HorizontalDivider(color = EstuaryColors.BorderSubtle)

                    SettingsToggleRow(
                        title = st.enablePassthroughTitle,
                        subtitle = st.enablePassthroughSubtitle,
                        checked = audioSettings.passthroughEnabled,
                        onCheckedChange = onTogglePassthrough
                    )

                    if (audioSettings.passthroughEnabled) {
                        AudioCodec.entries.forEach { codec ->
                            val hwSupported = detectedCapabilities.supportedPassthroughCodecs.contains(codec)
                            val hwHint = if (detectedCapabilities.isExternalOrHdmi && hwSupported) {
                                st.detectedOnHdmi
                            } else if (detectedCapabilities.isExternalOrHdmi) {
                                st.notDetectedOnHdmi
                            } else {
                                ""
                            }
                            val codecDesc = when (codec) {
                                cz.sferaplay.model.AudioCodec.AC3 -> strings.model.codecAc3Desc
                                cz.sferaplay.model.AudioCodec.EAC3 -> strings.model.codecEac3Desc
                                cz.sferaplay.model.AudioCodec.TRUEHD -> strings.model.codecTrueHdDesc
                                cz.sferaplay.model.AudioCodec.DTS -> strings.model.codecDtsDesc
                                cz.sferaplay.model.AudioCodec.DTS_HD -> strings.model.codecDtsHdDesc
                            }
                            SettingsToggleRow(
                                title = codec.displayName,
                                subtitle = codecDesc + hwHint,
                                checked = audioSettings.isCodecEnabled(codec),
                                onCheckedChange = { onToggleCodec(codec, it) }
                            )
                        }
                    }

                    SettingsToggleRow(
                        title = st.pcmFallbackTitle,
                        subtitle = st.pcmFallbackSubtitle,
                        checked = audioSettings.preferMultichannelPcmFallback,
                        onCheckedChange = onTogglePcmFallback
                    )
                }

                SettingsCard(title = st.audioLangCardTitle) {
                    Text(
                        text = st.defaultAudioLang,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        audioLanguageOptions(st).forEach { lang ->
                            EstuaryFilterChip(
                                selected = playbackSettings.preferredAudioLanguage.equals(lang.code, ignoreCase = true),
                                onClick = {
                                    onUpdatePlaybackSettings(playbackSettings.copy(preferredAudioLanguage = lang.code))
                                },
                                label = lang.label
                            )
                        }
                    }

                    Text(
                        text = st.fallbackAudioLang,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        audioLanguageOptions(st).forEach { lang ->
                            EstuaryFilterChip(
                                selected = playbackSettings.fallbackAudioLanguage.equals(lang.code, ignoreCase = true),
                                onClick = {
                                    onUpdatePlaybackSettings(playbackSettings.copy(fallbackAudioLanguage = lang.code))
                                },
                                label = lang.label
                            )
                        }
                    }
                }
            }

            SettingsCategory.SUBTITLES -> {
                SettingsCard(title = st.subLangCardTitle) {
                    Text(
                        text = st.defaultSubLang,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        subtitleLanguageOptions(st).forEach { lang ->
                            EstuaryFilterChip(
                                selected = playbackSettings.preferredSubtitleLanguage.equals(lang.code, ignoreCase = true),
                                onClick = {
                                    onUpdatePlaybackSettings(playbackSettings.copy(preferredSubtitleLanguage = lang.code))
                                },
                                label = lang.label
                            )
                        }
                    }

                    Text(
                        text = st.fallbackSubLang,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        subtitleLanguageOptions(st).forEach { lang ->
                            EstuaryFilterChip(
                                selected = playbackSettings.fallbackSubtitleLanguage.equals(lang.code, ignoreCase = true),
                                onClick = {
                                    onUpdatePlaybackSettings(playbackSettings.copy(fallbackSubtitleLanguage = lang.code))
                                },
                                label = lang.label
                            )
                        }
                    }
                }

                if (platformKind != PlatformKind.DESKTOP) {
                    SettingsCard(title = st.subAppearanceCardTitle) {
                        Text(
                            text = st.textSizeLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0.8f to st.sizeSmaller80, 1.0f to st.sizeNormal, 1.25f to st.sizeLarger125, 1.5f to st.sizeLarge150).forEach { (scale, label) ->
                                EstuaryFilterChip(
                                    selected = kotlin.math.abs(playbackSettings.subtitleFontScale - scale) < 0.05f,
                                    onClick = { onUpdatePlaybackSettings(playbackSettings.copy(subtitleFontScale = scale)) },
                                    label = label
                                )
                            }
                        }

                        Text(
                            text = st.subBackgroundLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0.0f to st.bgNone, 0.55f to st.bgSemiTransparent, 0.85f to st.bgDark).forEach { (opacity, label) ->
                                EstuaryFilterChip(
                                    selected = kotlin.math.abs(playbackSettings.subtitleBackgroundOpacity - opacity) < 0.05f,
                                    onClick = { onUpdatePlaybackSettings(playbackSettings.copy(subtitleBackgroundOpacity = opacity)) },
                                    label = label
                                )
                            }
                        }

                        Text(
                            text = st.textColorLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("WHITE" to st.colorWhite, "YELLOW" to st.colorYellow, "CYAN" to st.colorCyan).forEach { (code, label) ->
                                EstuaryFilterChip(
                                    selected = playbackSettings.subtitleTextColor.equals(code, ignoreCase = true),
                                    onClick = { onUpdatePlaybackSettings(playbackSettings.copy(subtitleTextColor = code)) },
                                    label = label
                                )
                            }
                        }
                    }
                }
            }

            SettingsCategory.DISPLAY -> {
                val strings = LocalAppStrings.current
                val selectedLanguage = LocalAppLanguage.current
                val resolvedLanguage = selectedLanguage.resolve()
                SettingsCard(title = strings.settingsLang.cardTitle) {
                    Text(
                        text = strings.settingsLang.cardSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppLanguage.entries.forEach { lang ->
                            val label = if (lang == AppLanguage.SYSTEM) {
                                strings.settingsLang.systemDefaultLabel
                            } else {
                                lang.nativeName
                            }
                            EstuaryFilterChip(
                                selected = selectedLanguage == lang,
                                onClick = {
                                    onUpdatePlaybackSettings(playbackSettings.copy(appLanguage = lang.code))
                                },
                                label = label
                            )
                        }
                    }
                    if (selectedLanguage == AppLanguage.SYSTEM) {
                        Text(
                            text = strings.settingsLang.systemDefaultDescription(resolvedLanguage.nativeName),
                            style = MaterialTheme.typography.labelSmall,
                            color = EstuaryColors.TextSecondary
                        )
                    }
                }

                // Horní lišta: nezávislá volba hodin / datumu / počasí
                SettingsCard(title = ws.topBarCardTitle) {
                    SettingsToggleRow(
                        title = ws.topBarShowClockTitle,
                        subtitle = ws.topBarShowClockSubtitle,
                        checked = playbackSettings.topBarShowClock,
                        onCheckedChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(topBarShowClock = it))
                        }
                    )
                    SettingsToggleRow(
                        title = ws.topBarShowDateTitle,
                        subtitle = ws.topBarShowDateSubtitle,
                        checked = playbackSettings.topBarShowDate,
                        onCheckedChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(topBarShowDate = it))
                        }
                    )
                    SettingsToggleRow(
                        title = ws.topBarShowWeatherTitle,
                        subtitle = ws.topBarShowWeatherSubtitle,
                        checked = playbackSettings.topBarShowWeather,
                        onCheckedChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(topBarShowWeather = it))
                        }
                    )
                    if (playbackSettings.topBarShowClock || playbackSettings.topBarShowDate || playbackSettings.topBarShowWeather) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x5504121F))
                                .border(1.dp, EstuaryColors.BorderSubtle, RoundedCornerShape(10.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            KodiClockText(
                                clockText = clockText.ifBlank { "12:34" },
                                dateText = dateText,
                                weather = weatherData,
                                useFahrenheit = playbackSettings.weatherUseFahrenheit,
                                showClock = playbackSettings.topBarShowClock,
                                showDate = playbackSettings.topBarShowDate,
                                showWeather = playbackSettings.topBarShowWeather
                            )
                        }
                    }
                }

                // Přehrávač: nezávislá volba hodin / datumu / počasí v levém dolním rohu
                SettingsCard(title = ws.playerCornerCardTitle) {
                    SettingsToggleRow(
                        title = ws.playerShowClockTitle,
                        subtitle = ws.playerShowClockSubtitle,
                        checked = playbackSettings.playerShowClock,
                        onCheckedChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(playerShowClock = it))
                        }
                    )
                    SettingsToggleRow(
                        title = ws.playerShowDateTitle,
                        subtitle = ws.playerShowDateSubtitle,
                        checked = playbackSettings.playerShowDate,
                        onCheckedChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(playerShowDate = it))
                        }
                    )
                    SettingsToggleRow(
                        title = ws.playerShowWeatherTitle,
                        subtitle = ws.playerShowWeatherSubtitle,
                        checked = playbackSettings.playerShowWeather,
                        onCheckedChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(playerShowWeather = it))
                        }
                    )
                    if (playbackSettings.playerShowClock || playbackSettings.playerShowDate || playbackSettings.playerShowWeather) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x99000000))
                                .border(1.dp, EstuaryColors.BorderSubtle, RoundedCornerShape(10.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            KodiClockText(
                                clockText = clockText.ifBlank { "12:34" },
                                dateText = dateText,
                                weather = weatherData,
                                useFahrenheit = playbackSettings.weatherUseFahrenheit,
                                showClock = playbackSettings.playerShowClock,
                                showDate = playbackSettings.playerShowDate,
                                showWeather = playbackSettings.playerShowWeather
                            )
                        }
                    }
                }

                val langUi = LocalAppStrings.current.settingsLang
                SettingsCard(title = langUi.displayCardTitle) {
                    SettingsToggleRow(
                        title = langUi.showYouTubeTitle,
                        subtitle = langUi.showYouTubeSubtitle,
                        checked = playbackSettings.youtubeEnabled,
                        onCheckedChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(youtubeEnabled = it))
                        }
                    )
                    HorizontalDivider(color = EstuaryColors.BorderSubtle)
                    val currentKeyboardMode = OnScreenKeyboardMode.fromSettings(playbackSettings)
                    val currentKeyboardDesc = when (currentKeyboardMode) {
                        OnScreenKeyboardMode.AUTO -> langUi.oskModeAutoDesc
                        OnScreenKeyboardMode.ALWAYS -> langUi.oskModeAlwaysDesc
                        OnScreenKeyboardMode.NEVER -> langUi.oskModeNeverDesc
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = langUi.oskTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary
                        )
                        Text(
                            text = currentKeyboardDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = EstuaryColors.TextSecondary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OnScreenKeyboardMode.entries.forEach { mode ->
                                val modeLabel = when (mode) {
                                    OnScreenKeyboardMode.AUTO -> langUi.oskModeAutoLabel
                                    OnScreenKeyboardMode.ALWAYS -> langUi.oskModeAlwaysLabel
                                    OnScreenKeyboardMode.NEVER -> langUi.oskModeNeverLabel
                                }
                                EstuaryFilterChip(
                                    selected = currentKeyboardMode == mode,
                                    onClick = {
                                        onUpdatePlaybackSettings(
                                            playbackSettings.copy(
                                                onScreenKeyboardMode = mode.id,
                                                alwaysUseOnScreenKeyboard = (mode == OnScreenKeyboardMode.ALWAYS)
                                            )
                                        )
                                    },
                                    label = modeLabel
                                )
                            }
                        }
                    }
                }
            }

            SettingsCategory.SCREENSAVER -> {
                SettingsCard(title = st.saverCardTitle) {
                    val activeTheme = ScreensaverTheme.fromId(playbackSettings.screensaverTheme)
                    Text(
                        text = st.saverDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )

                    SettingsToggleRow(
                        title = st.saverEnableTitle,
                        subtitle = st.saverEnableSubtitle,
                        checked = playbackSettings.screensaverEnabled,
                        onCheckedChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(screensaverEnabled = it))
                        }
                    )

                    if (playbackSettings.screensaverEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = st.saverStartAfter(playbackSettings.screensaverTimeoutMinutes),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = EstuaryColors.TextPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                EstuaryActionButton(
                                    text = "-1 min",
                                    isPrimary = false,
                                    onClick = {
                                        val next = (playbackSettings.screensaverTimeoutMinutes - 1).coerceAtLeast(1)
                                        onUpdatePlaybackSettings(playbackSettings.copy(screensaverTimeoutMinutes = next))
                                    }
                                )
                                EstuaryActionButton(
                                    text = "+1 min",
                                    isPrimary = false,
                                    onClick = {
                                        val next = (playbackSettings.screensaverTimeoutMinutes + 1).coerceAtMost(120)
                                        onUpdatePlaybackSettings(playbackSettings.copy(screensaverTimeoutMinutes = next))
                                    }
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                1 to "1 min",
                                2 to "2 min",
                                3 to "3 min",
                                5 to "5 min",
                                10 to "10 min",
                                15 to "15 min",
                                30 to "30 min",
                                60 to "60 min"
                            ).forEach { (minutes, label) ->
                                EstuaryFilterChip(
                                    selected = playbackSettings.screensaverTimeoutMinutes == minutes,
                                    onClick = {
                                        onUpdatePlaybackSettings(playbackSettings.copy(screensaverTimeoutMinutes = minutes))
                                    },
                                    label = label
                                )
                            }
                        }

                        Text(
                            text = st.saverThemeLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ScreensaverTheme.entries.forEach { theme ->
                                val themeLabel = when (theme) {
                                    ScreensaverTheme.FANART_FADE -> strings.model.saverFanartLabel
                                    ScreensaverTheme.BLACK -> strings.model.saverBlackLabel
                                    ScreensaverTheme.DIM -> strings.model.saverDimLabel
                                    ScreensaverTheme.CLOCK_ONLY -> strings.model.saverClockLabel
                                }
                                EstuaryFilterChip(
                                    selected = activeTheme == theme,
                                    onClick = {
                                        onUpdatePlaybackSettings(playbackSettings.copy(screensaverTheme = theme.id))
                                    },
                                    label = themeLabel
                                )
                            }
                        }
                        val activeThemeDesc = when (activeTheme) {
                            ScreensaverTheme.FANART_FADE -> strings.model.saverFanartDesc
                            ScreensaverTheme.BLACK -> strings.model.saverBlackDesc
                            ScreensaverTheme.DIM -> strings.model.saverDimDesc
                            ScreensaverTheme.CLOCK_ONLY -> strings.model.saverClockDesc
                        }
                        Text(
                            text = activeThemeDesc,
                            style = MaterialTheme.typography.labelSmall,
                            color = EstuaryColors.TextSecondary
                        )

                        if (activeTheme == ScreensaverTheme.FANART_FADE) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = st.saverSlideInterval(playbackSettings.screensaverSlideSeconds),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = EstuaryColors.TextPrimary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EstuaryActionButton(
                                        text = "-2 s",
                                        isPrimary = false,
                                        onClick = {
                                            val next = (playbackSettings.screensaverSlideSeconds - 2).coerceAtLeast(4)
                                            onUpdatePlaybackSettings(playbackSettings.copy(screensaverSlideSeconds = next))
                                        }
                                    )
                                    EstuaryActionButton(
                                        text = "+2 s",
                                        isPrimary = false,
                                        onClick = {
                                            val next = (playbackSettings.screensaverSlideSeconds + 2).coerceAtMost(120)
                                            onUpdatePlaybackSettings(playbackSettings.copy(screensaverSlideSeconds = next))
                                        }
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    5 to "5 s",
                                    8 to "8 s",
                                    12 to "12 s",
                                    20 to "20 s",
                                    30 to "30 s",
                                    60 to "60 s"
                                ).forEach { (sec, label) ->
                                    EstuaryFilterChip(
                                        selected = playbackSettings.screensaverSlideSeconds == sec,
                                        onClick = {
                                            onUpdatePlaybackSettings(playbackSettings.copy(screensaverSlideSeconds = sec))
                                        },
                                        label = label
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = st.saverDimLevel(playbackSettings.screensaverDimPercent),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = EstuaryColors.TextPrimary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EstuaryActionButton(
                                        text = "-10 %",
                                        isPrimary = false,
                                        onClick = {
                                            val next = (playbackSettings.screensaverDimPercent - 10).coerceAtLeast(0)
                                            onUpdatePlaybackSettings(playbackSettings.copy(screensaverDimPercent = next))
                                        }
                                    )
                                    EstuaryActionButton(
                                        text = "+10 %",
                                        isPrimary = false,
                                        onClick = {
                                            val next = (playbackSettings.screensaverDimPercent + 10).coerceAtMost(90)
                                            onUpdatePlaybackSettings(playbackSettings.copy(screensaverDimPercent = next))
                                        }
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    0 to "0 %",
                                    20 to "20 %",
                                    40 to "40 %",
                                    60 to "60 %",
                                    80 to "80 %"
                                ).forEach { (pct, label) ->
                                    EstuaryFilterChip(
                                        selected = playbackSettings.screensaverDimPercent == pct,
                                        onClick = {
                                            onUpdatePlaybackSettings(playbackSettings.copy(screensaverDimPercent = pct))
                                        },
                                        label = label
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = EstuaryColors.BorderSubtle)

                        SettingsToggleRow(
                            title = st.saverShowClockTitle,
                            subtitle = st.saverShowClockSubtitle,
                            checked = playbackSettings.screensaverShowClock,
                            onCheckedChange = {
                                onUpdatePlaybackSettings(playbackSettings.copy(screensaverShowClock = it))
                            }
                        )

                        SettingsToggleRow(
                            title = st.saverShowDateTitle,
                            subtitle = st.saverShowDateSubtitle,
                            checked = playbackSettings.screensaverShowDate,
                            onCheckedChange = {
                                onUpdatePlaybackSettings(playbackSettings.copy(screensaverShowDate = it))
                            }
                        )

                        SettingsToggleRow(
                            title = st.saverShowWeatherTitle,
                            subtitle = st.saverShowWeatherSubtitle,
                            checked = playbackSettings.screensaverShowWeather,
                            onCheckedChange = {
                                onUpdatePlaybackSettings(playbackSettings.copy(screensaverShowWeather = it))
                            }
                        )

                        if (playbackSettings.screensaverShowClock || playbackSettings.screensaverShowDate || playbackSettings.screensaverShowWeather) {
                            Text(
                                text = st.saverClockSizeLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = EstuaryColors.TextPrimary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    0.75f to st.sizeSmaller,
                                    1.0f to st.sizeNormal,
                                    1.3f to st.sizeLarge
                                ).forEach { (scale, label) ->
                                    EstuaryFilterChip(
                                        selected = kotlin.math.abs(playbackSettings.screensaverClockScale - scale) < 0.05f,
                                        onClick = {
                                            onUpdatePlaybackSettings(playbackSettings.copy(screensaverClockScale = scale))
                                        },
                                        label = label
                                    )
                                }
                            }
                        }
                    }

                    EstuaryActionButton(
                        text = st.saverPreviewButton,
                        isPrimary = false,
                        onClick = onPreviewScreensaver
                    )
                }

                SettingsCard(title = st.displaySleepCardTitle) {
                    Text(
                        text = if (playbackSettings.displaySleepTimeoutMinutes <= 0) {
                            st.displaySleepOffStatus
                        } else {
                            st.displaySleepAfterStatus(playbackSettings.displaySleepTimeoutMinutes)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    Text(
                        text = if (isSystemControlsSupported) {
                            st.displaySleepHintLinux
                        } else {
                            st.displaySleepHintOther
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EstuaryActionButton(
                            text = "-5 min",
                            isPrimary = false,
                            onClick = {
                                val next = (playbackSettings.displaySleepTimeoutMinutes - 5).coerceAtLeast(0)
                                onUpdatePlaybackSettings(playbackSettings.copy(displaySleepTimeoutMinutes = next))
                            }
                        )
                        EstuaryActionButton(
                            text = "+5 min",
                            isPrimary = false,
                            onClick = {
                                val next = (playbackSettings.displaySleepTimeoutMinutes + 5).coerceAtMost(360)
                                onUpdatePlaybackSettings(playbackSettings.copy(displaySleepTimeoutMinutes = next))
                            }
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            0 to st.langOff,
                            15 to "15 min",
                            30 to "30 min",
                            60 to "60 min",
                            90 to "90 min",
                            120 to "120 min",
                            180 to "180 min"
                        ).forEach { entry ->
                            EstuaryFilterChip(
                                selected = playbackSettings.displaySleepTimeoutMinutes == entry.first,
                                onClick = {
                                    onUpdatePlaybackSettings(playbackSettings.copy(displaySleepTimeoutMinutes = entry.first))
                                },
                                label = entry.second
                            )
                        }
                    }
                    if (isSystemControlsSupported && playbackSettings.displaySleepTimeoutMinutes > 0) {
                        SettingsToggleRow(
                            title = st.displaySleepCecTitle,
                            subtitle = st.displaySleepCecSubtitle,
                            checked = playbackSettings.displaySleepStandbyTv,
                            onCheckedChange = {
                                onUpdatePlaybackSettings(playbackSettings.copy(displaySleepStandbyTv = it))
                            }
                        )
                    }
                    if (platformSleepPermissionEnabled != null) {
                        HorizontalDivider(color = EstuaryColors.BorderSubtle)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = st.realSleepTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = EstuaryColors.TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            EstuaryBadge(
                                text = if (platformSleepPermissionEnabled) common.active else common.inactive,
                                containerColor = if (platformSleepPermissionEnabled) {
                                    EstuaryColors.Success.copy(alpha = 0.25f)
                                } else {
                                    EstuaryColors.SurfaceElevated
                                },
                                contentColor = if (platformSleepPermissionEnabled) {
                                    EstuaryColors.Success
                                } else {
                                    EstuaryColors.TextSecondary
                                }
                            )
                        }
                        Text(
                            text = st.realSleepDescription,
                            style = MaterialTheme.typography.bodySmall,
                            color = EstuaryColors.TextSecondary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (onOpenPlatformSleepSettings != null) {
                                EstuaryActionButton(
                                    text = if (platformSleepPermissionEnabled) st.accessibilitySettingsButton else st.enableAccessibilityButton,
                                    isPrimary = !platformSleepPermissionEnabled,
                                    onClick = onOpenPlatformSleepSettings
                                )
                            }
                            if (platformSleepPermissionEnabled && onTestPlatformSleep != null) {
                                EstuaryActionButton(
                                    text = st.testSleepNowButton,
                                    isPrimary = false,
                                    onClick = onTestPlatformSleep
                                )
                            }
                        }
                    }
                }
            }

            SettingsCategory.WEATHER -> {
                var weatherCityDialogOpen by remember { mutableStateOf(false) }
                SettingsCard(title = ws.settingsCardTitle) {
                    SettingsToggleRow(
                        title = ws.settingsEnableTitle,
                        subtitle = ws.settingsEnableSubtitle,
                        checked = playbackSettings.weatherEnabled,
                        onCheckedChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(weatherEnabled = it))
                        }
                    )
                    Text(
                        text = ws.settingsUnitLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EstuaryFilterChip(
                            selected = !playbackSettings.weatherUseFahrenheit,
                            onClick = { onUpdatePlaybackSettings(playbackSettings.copy(weatherUseFahrenheit = false)) },
                            label = "°C (km/h)"
                        )
                        EstuaryFilterChip(
                            selected = playbackSettings.weatherUseFahrenheit,
                            onClick = { onUpdatePlaybackSettings(playbackSettings.copy(weatherUseFahrenheit = true)) },
                            label = "°F (mph)"
                        )
                    }
                    Text(
                        text = "${ws.settingsCityLabel}: ${playbackSettings.weatherCity.ifBlank { weatherData?.locationName?.let { "$it (${ws.autoLocation})" } ?: ws.autoLocation }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EstuaryActionButton(
                            text = ws.changeCity,
                            isPrimary = false,
                            onClick = { weatherCityDialogOpen = true }
                        )
                        if (playbackSettings.weatherEnabled) {
                            EstuaryActionButton(
                                text = ws.settingsOpenForecast,
                                isPrimary = true,
                                onClick = onOpenWeather
                            )
                        }
                    }
                }

                if (weatherCityDialogOpen) {
                    WeatherCityPickerDialog(
                        currentCity = playbackSettings.weatherCity,
                        results = weatherCityResults,
                        isSearching = isSearchingWeatherCity,
                        onSearch = onSearchWeatherCity,
                        onSelectCity = { city ->
                            onSelectWeatherCity(city)
                            weatherCityDialogOpen = false
                        },
                        onUseAutoLocation = {
                            onResetWeatherToAutoLocation()
                            weatherCityDialogOpen = false
                        },
                        onDismiss = {
                            onClearWeatherCitySearch()
                            weatherCityDialogOpen = false
                        }
                    )
                }
            }

            SettingsCategory.LAUNCHER -> {
                if (tvLauncherState.isSupported) {
                    val tl = LocalAppStrings.current.tvLauncher
                    val rb = LocalAppStrings.current.remoteButtons
                    LaunchedEffect(Unit) {
                        cz.sferaplay.system.TvAppsLauncher.refreshStatus()
                        cz.sferaplay.system.TvAppsLauncher.refreshApps()
                        RemoteKeyMapper.refreshStatus()
                    }
                    SettingsCard(title = tl.settingsCardTitle) {
                        SettingsToggleRow(
                            title = tl.settingsShowTabTitle,
                            subtitle = tl.settingsShowTabSubtitle,
                            checked = playbackSettings.showAppsTab,
                            onCheckedChange = {
                                onUpdatePlaybackSettings(playbackSettings.copy(showAppsTab = it))
                            }
                        )
                        HorizontalDivider(color = EstuaryColors.BorderSubtle)
                        SettingsToggleRow(
                            title = tl.settingsLauncherModeTitle,
                            subtitle = tl.settingsLauncherModeSubtitle,
                            checked = tvLauncherState.isLauncherAliasEnabled,
                            onCheckedChange = { enabled ->
                                cz.sferaplay.system.TvAppsLauncher.setLauncherModeEnabled(enabled)
                                onUpdatePlaybackSettings(playbackSettings.copy(tvLauncherModeEnabled = enabled))
                            }
                        )
                        HorizontalDivider(color = EstuaryColors.BorderSubtle)
                        SettingsToggleRow(
                            title = tl.settingsSideloadedTitle,
                            subtitle = tl.settingsSideloadedSubtitle,
                            checked = playbackSettings.tvLauncherShowSideloadedApps,
                            onCheckedChange = {
                                onUpdatePlaybackSettings(playbackSettings.copy(tvLauncherShowSideloadedApps = it))
                            }
                        )
                        HorizontalDivider(color = EstuaryColors.BorderSubtle)
                        Text(
                            text = when {
                                tvLauncherState.isDefaultLauncher -> tl.settingsDefaultStatusOn
                                tvLauncherState.isOverrideActive -> tl.settingsOverrideActive
                                tvLauncherState.isLauncherAliasEnabled && tvLauncherState.hasHomeRole && !tvLauncherState.isAccessibilityEnabled ->
                                    tl.settingsOverrideNeeded
                                else -> tl.settingsDefaultStatusOff
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (tvLauncherState.isOverrideActive) {
                                EstuaryColors.AccentBright
                            } else if (tvLauncherState.isLauncherAliasEnabled && tvLauncherState.hasHomeRole) {
                                EstuaryColors.Warning
                            } else {
                                EstuaryColors.TextSecondary
                            }
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (tvLauncherState.isLauncherAliasEnabled && !tvLauncherState.hasHomeRole && !tvLauncherState.isDefaultLauncher) {
                                EstuaryActionButton(
                                    text = tl.btnSetDefault,
                                    isPrimary = true,
                                    onClick = { cz.sferaplay.system.TvAppsLauncher.openHomeSettings() }
                                )
                            }
                            if (tvLauncherState.isLauncherAliasEnabled && !tvLauncherState.isDefaultLauncher && !tvLauncherState.isAccessibilityEnabled) {
                                EstuaryActionButton(
                                    text = tl.btnEnableAccessibility,
                                    isPrimary = true,
                                    onClick = { cz.sferaplay.system.TvAppsLauncher.openAccessibilitySettings() }
                                )
                            }
                            EstuaryActionButton(
                                text = tl.btnStockLauncher,
                                isPrimary = false,
                                onClick = { cz.sferaplay.system.TvAppsLauncher.openOtherLauncher() }
                            )
                            EstuaryActionButton(
                                text = tl.btnSystemSettings,
                                isPrimary = false,
                                onClick = { cz.sferaplay.system.TvAppsLauncher.openSystemSettings() }
                            )
                        }
                        Text(
                            text = tl.settingsGoogleTvNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = EstuaryColors.TextSecondary.copy(alpha = 0.72f)
                        )
                    }
                    if (remoteMapperState.isSupported) {
                        val fallbackAssistPkg = remoteMapperState.fallbackAssistantPackage
                        val fallbackAssistName = remoteMapperState.fallbackAssistantLabel
                            .ifBlank { fallbackAssistPkg.ifBlank { "Google" } }
                        var adbCopiedText by remember { mutableStateOf<String?>(null) }

                        SettingsCard(title = rb.assistantTitle) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (remoteMapperState.isDefaultAssistant) rb.assistantActive else rb.assistantInactive,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EstuaryColors.TextSecondary
                                    )
                                    if (remoteMapperState.currentAssistantLabel.isNotBlank()) {
                                        Text(
                                            text = rb.assistantCurrentLabel(remoteMapperState.currentAssistantLabel),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EstuaryColors.AccentBright
                                        )
                                    }
                                }
                                EstuaryBadge(
                                    text = if (remoteMapperState.isDefaultAssistant) common.active else common.inactive,
                                    containerColor = if (remoteMapperState.isDefaultAssistant) {
                                        EstuaryColors.Success.copy(alpha = 0.25f)
                                    } else {
                                        EstuaryColors.SurfaceElevated
                                    },
                                    contentColor = if (remoteMapperState.isDefaultAssistant) {
                                        EstuaryColors.Success
                                    } else {
                                        EstuaryColors.TextSecondary
                                    }
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!remoteMapperState.isDefaultAssistant) {
                                    EstuaryActionButton(
                                        text = rb.assistantBtnSet,
                                        isPrimary = true,
                                        onClick = { RemoteKeyMapper.requestAssistantRole() }
                                    )
                                } else if (fallbackAssistPkg.isNotBlank()) {
                                    EstuaryActionButton(
                                        text = rb.assistantBtnRestore(fallbackAssistName),
                                        isPrimary = false,
                                        onClick = { RemoteKeyMapper.openAssistantSettings() }
                                    )
                                }
                                EstuaryActionButton(
                                    text = rb.assistantBtnSettings,
                                    isPrimary = false,
                                    onClick = { RemoteKeyMapper.openAssistantSettings() }
                                )
                            }
                            Text(
                                text = rb.assistantHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = EstuaryColors.TextSecondary.copy(alpha = 0.72f)
                            )
                        }

                        if (tvLauncherState.stockLauncherInstalled || fallbackAssistPkg.isNotBlank()) {
                            val adbState by LocalAdbControl.state.collectAsState()
                            SettingsCard(title = rb.stockLauncherAdbTitle) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = if (tvLauncherState.stockLauncherInstalled) {
                                            if (tvLauncherState.stockLauncherEnabled) {
                                                rb.stockLauncherStatusEnabled
                                            } else {
                                                rb.stockLauncherStatusDisabled
                                            }
                                        } else {
                                            "ADB ${adbState.host}:${adbState.port}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (tvLauncherState.stockLauncherInstalled && tvLauncherState.stockLauncherEnabled) {
                                            EstuaryColors.Warning
                                        } else {
                                            EstuaryColors.Success
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    val adbBadgeText = when (adbState.status) {
                                        LocalAdbStatus.IDLE -> rb.adbStatusIdle
                                        LocalAdbStatus.CONNECTING -> rb.adbStatusConnecting
                                        LocalAdbStatus.AWAITING_AUTHORIZATION -> rb.adbStatusAuth
                                        LocalAdbStatus.CONNECTED -> rb.adbStatusConnected
                                        LocalAdbStatus.ERROR -> rb.adbStatusError
                                    }
                                    EstuaryBadge(
                                        text = adbBadgeText,
                                        containerColor = when (adbState.status) {
                                            LocalAdbStatus.CONNECTED -> EstuaryColors.Success.copy(alpha = 0.25f)
                                            LocalAdbStatus.AWAITING_AUTHORIZATION, LocalAdbStatus.CONNECTING -> EstuaryColors.AccentBright.copy(alpha = 0.22f)
                                            LocalAdbStatus.ERROR -> EstuaryColors.Warning.copy(alpha = 0.22f)
                                            LocalAdbStatus.IDLE -> EstuaryColors.SurfaceElevated
                                        },
                                        contentColor = when (adbState.status) {
                                            LocalAdbStatus.CONNECTED -> EstuaryColors.Success
                                            LocalAdbStatus.AWAITING_AUTHORIZATION, LocalAdbStatus.CONNECTING -> EstuaryColors.AccentBright
                                            LocalAdbStatus.ERROR -> EstuaryColors.Warning
                                            LocalAdbStatus.IDLE -> EstuaryColors.TextSecondary
                                        }
                                    )
                                }
                                Text(
                                    text = rb.stockLauncherAdbNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EstuaryColors.TextSecondary
                                )
                                if (adbState.isSupported) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        EstuaryActionButton(
                                            text = rb.adbBtnConnectTest,
                                            isPrimary = false,
                                            onClick = { LocalAdbControl.testConnection() }
                                        )
                                        if (tvLauncherState.stockLauncherInstalled) {
                                            val stockPkg = tvLauncherState.stockLauncherPackage
                                            if (tvLauncherState.stockLauncherEnabled) {
                                                EstuaryActionButton(
                                                    text = rb.adbBtnDisableStock,
                                                    isPrimary = true,
                                                    onClick = { LocalAdbControl.setStockLauncherEnabled(stockPkg, enabled = false) }
                                                )
                                            } else {
                                                EstuaryActionButton(
                                                    text = rb.adbBtnEnableStock,
                                                    isPrimary = true,
                                                    onClick = { LocalAdbControl.setStockLauncherEnabled(stockPkg, enabled = true) }
                                                )
                                            }
                                        }
                                        if (!remoteMapperState.isDefaultAssistant) {
                                            EstuaryActionButton(
                                                text = rb.adbBtnSetAssistant,
                                                isPrimary = false,
                                                onClick = {
                                                    LocalAdbControl.setAssistantRole(
                                                        targetPackageName = "cz.sferaplay",
                                                        grantRecordAudio = true
                                                    )
                                                }
                                            )
                                        } else if (fallbackAssistPkg.isNotBlank()) {
                                            EstuaryActionButton(
                                                text = rb.adbBtnRestoreAssistant(fallbackAssistName),
                                                isPrimary = false,
                                                onClick = {
                                                    LocalAdbControl.setAssistantRole(
                                                        targetPackageName = fallbackAssistPkg,
                                                        grantRecordAudio = false
                                                    )
                                                }
                                            )
                                        }
                                    }
                                    if (adbState.lastMessage.isNotBlank()) {
                                        Text(
                                            text = adbState.lastMessage,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = if (adbState.status == LocalAdbStatus.ERROR) {
                                                EstuaryColors.Warning
                                            } else {
                                                EstuaryColors.AccentBright
                                            }
                                        )
                                    }
                                }
                                HorizontalDivider(color = EstuaryColors.BorderSubtle)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (tvLauncherState.stockLauncherInstalled) {
                                        val stockPkg = tvLauncherState.stockLauncherPackage
                                        val disableCmd = "adb shell pm disable-user --user 0 $stockPkg"
                                        val enableCmd = "adb shell pm enable $stockPkg"
                                        EstuaryActionButton(
                                            text = rb.btnCopyDisableStock,
                                            isPrimary = false,
                                            onClick = {
                                                clipboard.setText(AnnotatedString(disableCmd))
                                                adbCopiedText = disableCmd
                                            }
                                        )
                                        EstuaryActionButton(
                                            text = rb.btnCopyEnableStock,
                                            isPrimary = false,
                                            onClick = {
                                                clipboard.setText(AnnotatedString(enableCmd))
                                                adbCopiedText = enableCmd
                                            }
                                        )
                                    }
                                    if (fallbackAssistPkg.isNotBlank()) {
                                        val restoreCmd = "adb shell cmd role add-role-holder android.app.role.ASSISTANT $fallbackAssistPkg"
                                        EstuaryActionButton(
                                            text = rb.btnCopyRestoreAssistant,
                                            isPrimary = false,
                                            onClick = {
                                                clipboard.setText(AnnotatedString(restoreCmd))
                                                adbCopiedText = restoreCmd
                                            }
                                        )
                                    }
                                }
                                adbCopiedText?.let { copied ->
                                    Text(
                                        text = "${rb.copiedToast}: $copied",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = EstuaryColors.AccentBright
                                    )
                                }
                            }
                        }
                    }
                }
            }

            SettingsCategory.REMOTE -> {
                if (remoteMapperState.isSupported) {
                    LaunchedEffect(Unit) {
                        RemoteKeyMapper.refreshStatus()
                        RemoteKeyMapper.refreshConnectedDevices()
                    }
                    val rb = LocalAppStrings.current.remoteButtons
                    var selectedDeviceDescriptor by remember { mutableStateOf<String?>(null) }
                    var editingKey by remember { mutableStateOf<Triple<Int, String, Pair<String?, String?>?>?>(null) }
                    var editorScopeDescriptor by remember { mutableStateOf<String?>(null) }
                    var editorScopeName by remember { mutableStateOf<String?>(null) }

                    LaunchedEffect(remoteMapperState.lastCapturedKey?.capturedAtMs) {
                        val captured = remoteMapperState.lastCapturedKey ?: return@LaunchedEffect
                        editingKey = Triple(
                            captured.keyCode,
                            captured.label,
                            captured.deviceDescriptor to captured.deviceName
                        )
                        editorScopeDescriptor = captured.deviceDescriptor
                        editorScopeName = captured.deviceName
                        RemoteKeyMapper.clearCapturedKey()
                    }

                    fun deviceTypeLabel(type: InputDeviceType): String = when (type) {
                        InputDeviceType.REMOTE -> rb.deviceTypeRemote
                        InputDeviceType.GAMEPAD -> rb.deviceTypeGamepad
                        InputDeviceType.KEYBOARD -> rb.deviceTypeKeyboard
                        InputDeviceType.MOUSE -> rb.deviceTypeMouse
                        InputDeviceType.OTHER -> rb.deviceTypeOther
                    }

                    fun matchesMappingKey(m: RemoteKeyMapping, keyCode: Int, scopeDesc: String?): Boolean =
                        m.keyCode == keyCode && (m.deviceDescriptor.orEmpty() == scopeDesc.orEmpty())

                    fun actionDisplayLabel(mapping: RemoteKeyMapping): String {
                        val kind = RemoteActionKind.fromId(mapping.actionId)
                        return when (kind) {
                            RemoteActionKind.GO_HOME -> rb.actionGoHome
                            RemoteActionKind.VOICE_SEARCH -> rb.actionVoiceSearch
                            RemoteActionKind.AI_ASSISTANT -> rb.actionAiAssistant
                            RemoteActionKind.SEARCH -> rb.actionSearch
                            RemoteActionKind.FAVORITES -> rb.actionFavorites
                            RemoteActionKind.YOUTUBE -> rb.actionYouTube
                            RemoteActionKind.FILE_MANAGER -> rb.actionFileManager
                            RemoteActionKind.APPS_DRAWER -> rb.actionAppsDrawer
                            RemoteActionKind.SETTINGS -> rb.actionSettings
                            RemoteActionKind.WEATHER -> rb.actionWeather
                            RemoteActionKind.LOCK_SCREEN -> rb.actionLockScreen
                            RemoteActionKind.TOGGLE_PLAY_PAUSE -> rb.actionTogglePlayPause
                            RemoteActionKind.LAUNCH_APP -> rb.actionLaunchApp(
                                mapping.targetAppLabel?.takeIf { it.isNotBlank() }
                                    ?: mapping.targetPackageName.orEmpty()
                            )
                            RemoteActionKind.NONE -> rb.actionNone
                            RemoteActionKind.DEFAULT -> ""
                        }
                    }

                    fun saveKeyMapping(
                        keyCode: Int,
                        keyLabel: String,
                        actionId: String,
                        scopeDescriptor: String?,
                        scopeName: String?,
                        targetPackageName: String? = null,
                        targetAppLabel: String? = null,
                        enabled: Boolean = true
                    ) {
                        val normalizedDesc = scopeDescriptor?.takeIf { it.isNotBlank() }
                        val normalizedName = if (normalizedDesc != null) scopeName?.takeIf { it.isNotBlank() } else null
                        val updated = playbackSettings.remoteKeyMappings
                            .filterNot { matchesMappingKey(it, keyCode, normalizedDesc) } +
                            RemoteKeyMapping(
                                keyCode = keyCode,
                                keyLabel = keyLabel,
                                actionId = actionId,
                                targetPackageName = targetPackageName,
                                targetAppLabel = targetAppLabel,
                                enabled = enabled,
                                deviceDescriptor = normalizedDesc,
                                deviceName = normalizedName
                            )
                        onUpdatePlaybackSettings(playbackSettings.copy(remoteKeyMappings = updated))
                        editingKey = null
                    }

                    fun toggleKeyMappingEnabled(mapping: RemoteKeyMapping) {
                        val updated = playbackSettings.remoteKeyMappings.map { item ->
                            if (matchesMappingKey(item, mapping.keyCode, mapping.deviceDescriptor)) {
                                item.copy(enabled = !item.enabled)
                            } else {
                                item
                            }
                        }
                        onUpdatePlaybackSettings(playbackSettings.copy(remoteKeyMappings = updated))
                    }

                    fun removeKeyMapping(mapping: RemoteKeyMapping) {
                        val updated = playbackSettings.remoteKeyMappings.filterNot {
                            matchesMappingKey(it, mapping.keyCode, mapping.deviceDescriptor)
                        }
                        onUpdatePlaybackSettings(playbackSettings.copy(remoteKeyMappings = updated))
                        if (editingKey?.first == mapping.keyCode && editorScopeDescriptor.orEmpty() == mapping.deviceDescriptor.orEmpty()) {
                            editingKey = null
                        }
                    }

                    fun openEditorForKey(keyCode: Int, keyLabel: String, scopeDesc: String? = selectedDeviceDescriptor) {
                        val matchedDevice = remoteMapperState.connectedDevices.firstOrNull { it.descriptor == scopeDesc }
                        val cleanDesc = scopeDesc?.takeIf { it.isNotBlank() }
                        val cleanName = matchedDevice?.name
                            ?: playbackSettings.remoteKeyMappings
                                .firstOrNull { it.deviceDescriptor == cleanDesc && !it.deviceName.isNullOrBlank() }
                                ?.deviceName
                        editorScopeDescriptor = cleanDesc
                        editorScopeName = cleanName
                        editingKey = Triple(keyCode, keyLabel, cleanDesc to cleanName)
                    }

                    val selectedDevice = remoteMapperState.connectedDevices.firstOrNull {
                        it.descriptor == selectedDeviceDescriptor
                    }
                    val visibleMappings = if (selectedDeviceDescriptor == null) {
                        playbackSettings.remoteKeyMappings
                    } else {
                        playbackSettings.remoteKeyMappings.filter {
                            it.deviceDescriptor == selectedDeviceDescriptor
                        }
                    }

                    SettingsCard(title = rb.cardTitle) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = rb.cardDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = EstuaryColors.TextSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            EstuaryBadge(
                                text = when {
                                    !playbackSettings.remoteRemappingEnabled -> rb.remappingOffBadge
                                    remoteMapperState.isAccessibilityEnabled -> rb.globalActiveBadge
                                    else -> rb.globalInactiveBadge
                                },
                                containerColor = when {
                                    !playbackSettings.remoteRemappingEnabled -> EstuaryColors.Warning.copy(alpha = 0.22f)
                                    remoteMapperState.isAccessibilityEnabled -> EstuaryColors.Success.copy(alpha = 0.25f)
                                    else -> EstuaryColors.SurfaceElevated
                                },
                                contentColor = when {
                                    !playbackSettings.remoteRemappingEnabled -> EstuaryColors.Warning
                                    remoteMapperState.isAccessibilityEnabled -> EstuaryColors.Success
                                    else -> EstuaryColors.TextSecondary
                                }
                            )
                        }

                        SettingsToggleRow(
                            title = rb.enableGlobalTitle,
                            subtitle = rb.enableGlobalSubtitle,
                            checked = playbackSettings.remoteRemappingEnabled,
                            onCheckedChange = { enabled ->
                                onUpdatePlaybackSettings(playbackSettings.copy(remoteRemappingEnabled = enabled))
                            }
                        )

                        HorizontalDivider(color = EstuaryColors.BorderSubtle)

                        // Správce připojených zařízení
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rb.devicesTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = EstuaryColors.TextPrimary
                                )
                                Text(
                                    text = rb.devicesDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EstuaryColors.TextSecondary
                                )
                            }
                            EstuaryActionButton(
                                text = rb.btnRefreshDevices,
                                isPrimary = false,
                                onClick = { RemoteKeyMapper.refreshConnectedDevices() }
                            )
                        }

                        if (remoteMapperState.connectedDevices.isEmpty()) {
                            Text(
                                text = rb.devicesEmpty,
                                style = MaterialTheme.typography.bodySmall,
                                color = EstuaryColors.TextSecondary
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                EstuaryFilterChip(
                                    selected = selectedDeviceDescriptor == null,
                                    onClick = { selectedDeviceDescriptor = null },
                                    label = "${rb.scopeAllDevices} (${playbackSettings.remoteKeyMappings.size})"
                                )
                                remoteMapperState.connectedDevices.forEach { dev ->
                                    val rulesCount = playbackSettings.remoteKeyMappings.count {
                                        it.deviceDescriptor == dev.descriptor
                                    }
                                    val typeText = deviceTypeLabel(dev.deviceType)
                                    val suffix = if (rulesCount > 0) " · ${rb.deviceRulesCount(rulesCount)}" else ""
                                    EstuaryFilterChip(
                                        selected = selectedDeviceDescriptor == dev.descriptor,
                                        onClick = {
                                            selectedDeviceDescriptor = if (selectedDeviceDescriptor == dev.descriptor) {
                                                null
                                            } else {
                                                dev.descriptor
                                            }
                                        },
                                        label = "$typeText: ${dev.name}$suffix"
                                    )
                                }
                            }

                            selectedDevice?.let { dev ->
                                val vidHex = dev.vendorId.toString(16).uppercase().padStart(4, '0')
                                val pidHex = dev.productId.toString(16).uppercase().padStart(4, '0')
                                val vidPid = "VID:$vidHex · PID:$pidHex"
                                val rulesCount = playbackSettings.remoteKeyMappings.count {
                                    it.deviceDescriptor == dev.descriptor
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(EstuaryColors.SurfaceElevated.copy(alpha = 0.5f))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = dev.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = EstuaryColors.TextPrimary
                                        )
                                        Text(
                                            text = "${deviceTypeLabel(dev.deviceType)} · $vidPid · ${rb.deviceRulesCount(rulesCount)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = EstuaryColors.TextSecondary
                                        )
                                    }
                                    EstuaryBadge(
                                        text = if (dev.isExternal) rb.deviceExternalBadge else rb.deviceInternalBadge,
                                        containerColor = EstuaryColors.SurfaceElevated,
                                        contentColor = EstuaryColors.AccentBright
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = EstuaryColors.BorderSubtle)

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EstuaryActionButton(
                                text = if (remoteMapperState.isCapturingKey) rb.btnCancelCapture else rb.btnCaptureKey,
                                isPrimary = !remoteMapperState.isCapturingKey,
                                onClick = {
                                    if (remoteMapperState.isCapturingKey) {
                                        RemoteKeyMapper.stopKeyCapture()
                                    } else {
                                        editingKey = null
                                        RemoteKeyMapper.startKeyCapture()
                                    }
                                }
                            )
                            if (!remoteMapperState.isAccessibilityEnabled) {
                                EstuaryActionButton(
                                    text = rb.btnEnableAccessibility,
                                    isPrimary = false,
                                    onClick = { cz.sferaplay.system.TvAppsLauncher.openAccessibilitySettings() }
                                )
                            }
                        }

                        if (remoteMapperState.isCapturingKey) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(EstuaryColors.AccentBright.copy(alpha = 0.16f))
                                    .border(1.dp, EstuaryColors.AccentBright, RoundedCornerShape(8.dp))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = rb.capturingBanner,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = EstuaryColors.AccentBright
                                )
                            }
                        }

                        Text(
                            text = rb.presetsLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = EstuaryColors.TextSecondary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            RemoteKeyMapper.presetButtons().forEach { preset ->
                                val isMapped = playbackSettings.remoteKeyMappings.any {
                                    it.keyCode == preset.keyCode &&
                                        (selectedDeviceDescriptor == null || it.deviceDescriptor == selectedDeviceDescriptor)
                                }
                                val isEditing = editingKey?.first == preset.keyCode
                                EstuaryFilterChip(
                                    selected = isEditing || isMapped,
                                    onClick = {
                                        RemoteKeyMapper.stopKeyCapture()
                                        openEditorForKey(preset.keyCode, preset.label)
                                    },
                                    label = preset.label
                                )
                            }
                        }

                        editingKey?.let { (targetCode, targetLabel, capturedDevice) ->
                            val currentMapping = playbackSettings.remoteKeyMappings.firstOrNull {
                                matchesMappingKey(it, targetCode, editorScopeDescriptor)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(EstuaryColors.SurfaceElevated.copy(alpha = 0.72f))
                                    .border(1.dp, EstuaryColors.AccentBright.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = rb.editorTitle(targetLabel),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = EstuaryColors.AccentBright,
                                        modifier = Modifier.weight(1f)
                                    )
                                    EstuaryActionButton(
                                        text = rb.btnCloseEditor,
                                        isPrimary = false,
                                        onClick = { editingKey = null }
                                    )
                                }

                                // Rozsah platnosti (všechna zařízení vs. konkrétní zařízení)
                                val candidateDesc = capturedDevice?.first ?: editorScopeDescriptor ?: selectedDeviceDescriptor
                                val candidateName = capturedDevice?.second
                                    ?: editorScopeName
                                    ?: remoteMapperState.connectedDevices.firstOrNull { it.descriptor == candidateDesc }?.name
                                    ?: candidateDesc
                                if (!candidateDesc.isNullOrBlank()) {
                                    Text(
                                        text = rb.editorScopeLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EstuaryColors.TextSecondary
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        EstuaryFilterChip(
                                            selected = editorScopeDescriptor.isNullOrBlank(),
                                            onClick = {
                                                editorScopeDescriptor = null
                                                editorScopeName = null
                                            },
                                            label = rb.scopeAllDevices
                                        )
                                        EstuaryFilterChip(
                                            selected = editorScopeDescriptor == candidateDesc,
                                            onClick = {
                                                editorScopeDescriptor = candidateDesc
                                                editorScopeName = candidateName
                                            },
                                            label = rb.scopeOnlyDevice(candidateName ?: candidateDesc)
                                        )
                                    }
                                }

                                Text(
                                    text = rb.editorActionsLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EstuaryColors.TextSecondary
                                )
                                val actionChoices = listOf(
                                    RemoteActionKind.GO_HOME to rb.actionGoHome,
                                    RemoteActionKind.VOICE_SEARCH to rb.actionVoiceSearch,
                                    RemoteActionKind.AI_ASSISTANT to rb.actionAiAssistant,
                                    RemoteActionKind.SEARCH to rb.actionSearch,
                                    RemoteActionKind.FAVORITES to rb.actionFavorites,
                                    RemoteActionKind.YOUTUBE to rb.actionYouTube,
                                    RemoteActionKind.FILE_MANAGER to rb.actionFileManager,
                                    RemoteActionKind.APPS_DRAWER to rb.actionAppsDrawer,
                                    RemoteActionKind.SETTINGS to rb.actionSettings,
                                    RemoteActionKind.WEATHER to rb.actionWeather,
                                    RemoteActionKind.LOCK_SCREEN to rb.actionLockScreen,
                                    RemoteActionKind.TOGGLE_PLAY_PAUSE to rb.actionTogglePlayPause,
                                    RemoteActionKind.NONE to rb.actionNone
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    actionChoices.forEach { (kind, label) ->
                                        EstuaryFilterChip(
                                            selected = currentMapping?.actionId == kind.id,
                                            onClick = {
                                                saveKeyMapping(
                                                    keyCode = targetCode,
                                                    keyLabel = targetLabel,
                                                    actionId = kind.id,
                                                    scopeDescriptor = editorScopeDescriptor,
                                                    scopeName = editorScopeName,
                                                    enabled = currentMapping?.enabled ?: true
                                                )
                                            },
                                            label = label
                                        )
                                    }
                                }

                                Text(
                                    text = rb.editorAppsLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EstuaryColors.TextSecondary
                                )
                                if (tvLauncherState.apps.isEmpty()) {
                                    Text(
                                        text = rb.editorAppsEmpty,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EstuaryColors.TextSecondary
                                    )
                                } else {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        tvLauncherState.apps.forEach { app ->
                                            val isSelected = currentMapping?.actionId == RemoteActionKind.LAUNCH_APP.id &&
                                                currentMapping.targetPackageName == app.packageName
                                            EstuaryFilterChip(
                                                selected = isSelected,
                                                onClick = {
                                                    saveKeyMapping(
                                                        keyCode = targetCode,
                                                        keyLabel = targetLabel,
                                                        actionId = RemoteActionKind.LAUNCH_APP.id,
                                                        scopeDescriptor = editorScopeDescriptor,
                                                        scopeName = editorScopeName,
                                                        targetPackageName = app.packageName,
                                                        targetAppLabel = app.label,
                                                        enabled = currentMapping?.enabled ?: true
                                                    )
                                                },
                                                label = app.label
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = EstuaryColors.BorderSubtle)
                        Text(
                            text = rb.mappingsLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = EstuaryColors.TextSecondary
                        )
                        if (visibleMappings.isEmpty()) {
                            Text(
                                text = if (selectedDeviceDescriptor != null) rb.noMappingsForFilter else rb.noMappingsYet,
                                style = MaterialTheme.typography.bodySmall,
                                color = EstuaryColors.TextSecondary
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                visibleMappings.forEach { mapping ->
                                    val labelText = mapping.keyLabel.ifBlank { "Key #${mapping.keyCode}" }
                                    val scopeText = if (mapping.deviceDescriptor.isNullOrBlank()) {
                                        rb.scopeAllDevices
                                    } else {
                                        rb.scopeOnlyDevice(
                                            mapping.deviceName?.takeIf { it.isNotBlank() }
                                                ?: mapping.deviceDescriptor.orEmpty()
                                        )
                                    }
                                    val isRuleEffectivelyActive = playbackSettings.remoteRemappingEnabled && mapping.enabled
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                EstuaryColors.SurfaceElevated.copy(
                                                    alpha = if (mapping.enabled) 0.45f else 0.25f
                                                )
                                            )
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = labelText,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (mapping.enabled) EstuaryColors.TextPrimary else EstuaryColors.TextSecondary
                                                )
                                                EstuaryBadge(
                                                    text = if (mapping.enabled) rb.mappingEnabledBadge else rb.mappingDisabledBadge,
                                                    containerColor = if (isRuleEffectivelyActive) {
                                                        EstuaryColors.Success.copy(alpha = 0.22f)
                                                    } else {
                                                        EstuaryColors.SurfaceElevated
                                                    },
                                                    contentColor = if (isRuleEffectivelyActive) {
                                                        EstuaryColors.Success
                                                    } else {
                                                        EstuaryColors.TextSecondary
                                                    }
                                                )
                                            }
                                            Text(
                                                text = "${actionDisplayLabel(mapping)} · $scopeText",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (mapping.enabled) EstuaryColors.AccentBright else EstuaryColors.TextSecondary
                                            )
                                        }
                                        EstuaryActionButton(
                                            text = if (mapping.enabled) rb.btnDisable else rb.btnEnable,
                                            isPrimary = false,
                                            onClick = { toggleKeyMappingEnabled(mapping) }
                                        )
                                        EstuaryActionButton(
                                            text = rb.btnEdit,
                                            isPrimary = false,
                                            onClick = {
                                                openEditorForKey(
                                                    mapping.keyCode,
                                                    labelText,
                                                    mapping.deviceDescriptor
                                                )
                                            }
                                        )
                                        EstuaryActionButton(
                                            text = rb.btnRemove,
                                            isPrimary = false,
                                            onClick = { removeKeyMapping(mapping) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            SettingsCategory.AI_VOICE -> {
                SettingsCard(title = st.aiCardTitle) {
                    var showApiKey by remember { mutableStateOf(false) }

                    Text(
                        text = st.aiCardDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )

                    SettingsToggleRow(
                        title = st.aiEnableTitle,
                        subtitle = st.aiEnableSubtitle,
                        checked = aiSettings.enabled,
                        onCheckedChange = { onUpdateAiSettings(aiSettings.copy(enabled = it)) }
                    )

                    if (aiSettings.enabled) {
                        SettingsToggleRow(
                            title = st.aiAlwaysVoiceTitle,
                            subtitle = st.aiAlwaysVoiceSubtitle,
                            checked = aiSettings.alwaysUseAiForVoice,
                            onCheckedChange = { onUpdateAiSettings(aiSettings.copy(alwaysUseAiForVoice = it)) }
                        )

                        SettingsToggleRow(
                            title = "Posílat hlas přímo do Gemini (audio)",
                            subtitle = "Přeskočí systémový přepis řeči (STT) a pošle audio přímo do Gemini Flash — lépe chápe české názvy, i/y, filmy vs. seriály i přirozenou řeč. Vyžaduje Gemini (AI Studio) a API klíč.",
                            checked = aiSettings.useGeminiDirectAudio,
                            onCheckedChange = { onUpdateAiSettings(aiSettings.copy(useGeminiDirectAudio = it)) }
                        )

                        Text(
                            text = st.aiProviderLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AiProviderPreset.entries.forEach { preset ->
                                val selected = aiSettings.providerPreset.equals(preset.id, ignoreCase = true)
                                EstuaryFilterChip(
                                    selected = selected,
                                    onClick = {
                                        onUpdateAiSettings(
                                            aiSettings.copy(
                                                providerPreset = preset.id,
                                                apiBaseUrl = preset.defaultBaseUrl,
                                                modelName = preset.defaultModel
                                            )
                                        )
                                    },
                                    label = preset.label
                                )
                            }
                        }

                        val textFieldColors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EstuaryColors.AccentBright,
                            unfocusedBorderColor = EstuaryColors.BorderSubtle,
                            focusedTextColor = EstuaryColors.TextPrimary,
                            unfocusedTextColor = EstuaryColors.TextPrimary,
                            focusedLabelColor = EstuaryColors.AccentBright,
                            unfocusedLabelColor = EstuaryColors.TextSecondary
                        )

                        EstuaryTextInput(
                            value = aiSettings.apiBaseUrl,
                            onValueChange = { onUpdateAiSettings(aiSettings.copy(apiBaseUrl = it)) },
                            label = "API Base URL",
                            placeholder = "https://generativelanguage.googleapis.com/v1beta/openai",
                            colors = textFieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        EstuaryTextInput(
                            value = aiSettings.modelName,
                            onValueChange = { onUpdateAiSettings(aiSettings.copy(modelName = it)) },
                            label = "Model",
                            placeholder = st.aiModelPlaceholder,
                            colors = textFieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        EstuaryTextInput(
                            value = aiSettings.apiKey,
                            onValueChange = { onUpdateAiSettings(aiSettings.copy(apiKey = it)) },
                            label = st.aiApiKeyLabel,
                            placeholder = st.aiApiKeyPlaceholder,
                            isPassword = !showApiKey,
                            trailingIcon = {
                                IconButton(onClick = { showApiKey = !showApiKey }) {
                                    Icon(
                                        imageVector = if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showApiKey) st.hideKey else st.showKey,
                                        tint = EstuaryColors.TextSecondary
                                    )
                                }
                            },
                            colors = textFieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            EstuaryActionButton(
                                text = if (isTestingAi) st.testingAi else st.testAi,
                                isPrimary = false,
                                onClick = { if (!isTestingAi) onTestAiConnection() }
                            )
                            if (!aiTestStatus.isNullOrBlank()) {
                                Text(
                                    text = aiTestStatus,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (aiTestStatus.startsWith("Chyba") || aiTestStatus.startsWith(detail.errorPrefix)) EstuaryColors.Error else EstuaryColors.Success,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            SettingsCategory.OFFLINE -> {
                SettingsCard(title = st.offlineCardTitle) {
                    if (downloadDirectoryPath.isNotBlank()) {
                        Text(
                            text = st.folderPrefix(downloadDirectoryPath),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = EstuaryColors.TextSecondary
                        )
                    }
                    if (canOpenDownloadDirectory || canChangeDownloadDirectory || hasCustomDownloadDirectory) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (canChangeDownloadDirectory) {
                                EstuaryActionButton(
                                    text = st.changeFolderButton,
                                    isPrimary = false,
                                    onClick = onPickDownloadDirectory,
                                    leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null) }
                                )
                            }
                            if (canOpenDownloadDirectory) {
                                EstuaryActionButton(
                                    text = st.openFolderButton,
                                    isPrimary = false,
                                    onClick = onOpenDownloadDirectory,
                                    leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null) }
                                )
                            }
                            if (hasCustomDownloadDirectory) {
                                EstuaryActionButton(
                                    text = st.resetFolderButton,
                                    isPrimary = false,
                                    onClick = onResetDownloadDirectory
                                )
                            }
                        }
                    }
                    if (offlineDownloads.isEmpty()) {
                        Text(
                            text = st.noOfflineDownloads,
                            style = MaterialTheme.typography.bodySmall,
                            color = EstuaryColors.TextSecondary
                        )
                    } else {
                        offlineDownloads.forEach { dl ->
                            val mbDone = (dl.downloadedBytes / (1024.0 * 1024.0))
                            val mbTotal = (dl.totalBytes / (1024.0 * 1024.0))
                            val sizeText = if (dl.totalBytes > 0L) {
                                "${((mbDone * 10).toInt() / 10.0)} / ${((mbTotal * 10).toInt() / 10.0)} MB"
                            } else {
                                "${((mbDone * 10).toInt() / 10.0)} MB"
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(EstuaryColors.SurfaceElevated.copy(alpha = 0.7f))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = dl.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = EstuaryColors.TextPrimary
                                )
                                val statusText = when (dl.status) {
                                    DownloadStatus.DOWNLOADING -> st.dlStatusDownloading(sizeText, (dl.progressFraction * 100).toInt())
                                    DownloadStatus.COMPLETED -> st.dlStatusCompleted(sizeText)
                                    DownloadStatus.FAILED -> st.dlStatusFailed(dl.errorMessage ?: common.unknownError)
                                }
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when (dl.status) {
                                        DownloadStatus.COMPLETED -> EstuaryColors.Success
                                        DownloadStatus.FAILED -> EstuaryColors.Error
                                        DownloadStatus.DOWNLOADING -> EstuaryColors.AccentBright
                                    }
                                )
                                if (dl.status == DownloadStatus.DOWNLOADING) {
                                    LinearProgressIndicator(
                                        progress = { dl.progressFraction },
                                        color = EstuaryColors.AccentBright,
                                        trackColor = Color(0x44FFFFFF),
                                        modifier = Modifier.fillMaxWidth().height(4.dp)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (dl.status == DownloadStatus.COMPLETED) {
                                        EstuaryActionButton(
                                            text = detail.playOffline,
                                            isPrimary = true,
                                            onClick = { onPlayOfflineDownload(dl) }
                                        )
                                    }
                                    EstuaryActionButton(
                                        text = if (dl.status == DownloadStatus.DOWNLOADING) common.cancel else st.deleteButton,
                                        isPrimary = false,
                                        onClick = { onCancelOrDeleteDownload(dl.itemId) }
                                    )
                                }
                            }
                        }
                    }
                }

                SettingsCard(title = st.cacheCardTitle) {
                    val mb = (cacheStats.totalBytes / (1024.0 * 1024.0))
                    val sizeLabel = if (cacheStats.totalBytes < 1024L * 1024L) {
                        "${cacheStats.totalBytes / 1024L} KB"
                    } else {
                        "${((mb * 10).toInt() / 10.0)} MB"
                    }
                    Text(
                        text = st.cacheSummary(cacheStats.fileCount, sizeLabel),
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                    EstuaryActionButton(
                        text = st.clearCacheButton,
                        isPrimary = false,
                        onClick = onClearCache
                    )
                }
            }

            SettingsCategory.SECURITY -> {
                SettingsCard(title = st.securityCardTitle) {
                    var pinInput by remember { mutableStateOf("") }
                    var pinStatus by remember { mutableStateOf<String?>(null) }
                    val hasPin = playbackSettings.parentalPin.isNotBlank()
                    Text(
                        text = if (hasPin) st.pinActiveDesc else st.pinInactiveDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasPin) EstuaryColors.Success else EstuaryColors.TextSecondary
                    )
                    val pinColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EstuaryColors.AccentBright,
                        unfocusedBorderColor = EstuaryColors.BorderSubtle,
                        focusedTextColor = EstuaryColors.TextPrimary,
                        unfocusedTextColor = EstuaryColors.TextPrimary,
                        focusedLabelColor = EstuaryColors.AccentBright,
                        unfocusedLabelColor = EstuaryColors.TextSecondary
                    )
                    EstuaryTextInput(
                        value = pinInput,
                        onValueChange = { next ->
                            pinInput = next.filter { it.isDigit() }.take(4)
                            pinStatus = null
                        },
                        label = st.newPinLabel,
                        placeholder = "1234",
                        isPassword = true,
                        colors = pinColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EstuaryActionButton(
                            text = if (hasPin) st.changePinButton else st.setPinButton,
                            isPrimary = false,
                            onClick = {
                                if (pinInput.length != 4) {
                                    pinStatus = st.pinLengthError
                                } else {
                                    onRequestParentalPin(st.pinPromptChange) {
                                        onUpdatePlaybackSettings(playbackSettings.copy(parentalPin = pinInput))
                                        pinInput = ""
                                        pinStatus = st.pinSavedNotice
                                    }
                                }
                            },
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.padding(0.dp)) }
                        )
                        if (hasPin) {
                            EstuaryActionButton(
                                text = st.removePinButton,
                                isPrimary = false,
                                onClick = {
                                    onRequestParentalPin(st.pinPromptDisable) {
                                        onUpdatePlaybackSettings(playbackSettings.copy(parentalPin = ""))
                                        pinInput = ""
                                        pinStatus = st.pinDisabledNotice
                                    }
                                }
                            )
                        }
                    }
                    if (!pinStatus.isNullOrBlank()) {
                        Text(
                            text = pinStatus!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (pinStatus!!.startsWith("Chyba") || pinStatus!!.startsWith(detail.errorPrefix)) EstuaryColors.Error else EstuaryColors.Success
                        )
                    }
                }
            }

            SettingsCategory.SERVER -> {
                val loginStr = strings.login
                val allManagedServers = remember(session, savedSessions) {
                    (listOf(session) + savedSessions).distinctBy { it.profileKey() }
                }
                SettingsCard(title = "Správa serverů a multi-server režim") {
                    Text(
                        text = "Spravuj uložené Emby i Jellyfin servery bez odhlášení. Multi-server režim navíc sloučí sekce na Home a výsledky hledání ze všech dostupných serverů najednou.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                    SettingsToggleRow(
                        title = "Multi-serverový režim (Home + hledání)",
                        subtitle = "Když je zapnuto, načítají se sekce Rozkoukané / Nedávno přidané a výsledky hledání i z ostatních uložených serverů (se štítkem serveru).",
                        checked = playbackSettings.multiServerModeEnabled,
                        onCheckedChange = onSetMultiServerMode
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EstuaryActionButton(
                            text = "Přidat další server",
                            isPrimary = true,
                            onClick = onOpenAddServer
                        )
                        EstuaryActionButton(
                            text = "Ověřit dostupnost",
                            isPrimary = false,
                            onClick = onRefreshServerStatuses
                        )
                    }

                    HorizontalDivider(color = EstuaryColors.BorderSubtle)

                    var editingServerKey by remember { mutableStateOf<String?>(null) }
                    var editingServerName by remember { mutableStateOf("") }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        allManagedServers.forEach { srv ->
                            val key = srv.profileKey()
                            val isActive = key == session.profileKey()
                            val status = serverStatuses[key]
                            val rowShape = RoundedCornerShape(8.dp)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(rowShape)
                                    .background(if (isActive) EstuaryColors.Accent.copy(alpha = 0.14f) else EstuaryColors.SurfaceElevated)
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "${srv.effectiveLabel()} (${srv.username})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = EstuaryColors.TextPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    EstuaryBadge(
                                        text = srv.serverKind.displayName,
                                        containerColor = if (srv.isJellyfin) Color(0xFF7E57C2).copy(alpha = 0.28f) else EstuaryColors.Accent.copy(alpha = 0.24f),
                                        contentColor = if (srv.isJellyfin) Color(0xFFD1C4E9) else EstuaryColors.AccentBright
                                    )
                                    EstuaryBadge(
                                        text = if (srv.isUsingRemoteUrl) st.badgeRemote else "LAN",
                                        containerColor = if (srv.isUsingRemoteUrl) EstuaryColors.Gold.copy(alpha = 0.22f) else EstuaryColors.Success.copy(alpha = 0.22f),
                                        contentColor = if (srv.isUsingRemoteUrl) EstuaryColors.Gold else EstuaryColors.Success
                                    )
                                    if (isActive) {
                                        EstuaryBadge(
                                            text = "Aktivní",
                                            containerColor = EstuaryColors.Success.copy(alpha = 0.28f),
                                            contentColor = EstuaryColors.Success
                                        )
                                    }
                                    if (srv.isDefault) {
                                        EstuaryBadge(
                                            text = "Výchozí",
                                            containerColor = EstuaryColors.Gold.copy(alpha = 0.28f),
                                            contentColor = EstuaryColors.Gold
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = srv.serverUrl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EstuaryColors.TextSecondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    val statusText = when {
                                        status?.isChecking == true -> "Ověřuji…"
                                        status?.isOnline == true -> "Online (${status.latencyMs ?: 0} ms)"
                                        status?.isOnline == false -> "Offline"
                                        else -> ""
                                    }
                                    if (statusText.isNotBlank()) {
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when (status?.isOnline) {
                                                true -> EstuaryColors.Success
                                                false -> EstuaryColors.Error
                                                null -> EstuaryColors.TextSecondary
                                            }
                                        )
                                    }
                                }
                                if (editingServerKey == key) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        EstuaryTextInput(
                                            value = editingServerName,
                                            onValueChange = { editingServerName = it },
                                            label = "Vlastní název serveru",
                                            placeholder = srv.serverName,
                                            modifier = Modifier.weight(1f)
                                        )
                                        EstuaryActionButton(
                                            text = "Uložit",
                                            isPrimary = true,
                                            onClick = {
                                                onRenameSavedSession(srv, editingServerName)
                                                editingServerKey = null
                                            }
                                        )
                                        EstuaryActionButton(
                                            text = strings.common.cancel,
                                            isPrimary = false,
                                            onClick = { editingServerKey = null }
                                        )
                                    }
                                } else {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (!isActive) {
                                            EstuaryActionButton(
                                                text = "Přepnout",
                                                isPrimary = true,
                                                onClick = { onSwitchSession(srv) }
                                            )
                                        }
                                        EstuaryActionButton(
                                            text = "Přejmenovat",
                                            isPrimary = false,
                                            onClick = {
                                                editingServerKey = key
                                                editingServerName = srv.displayName.ifBlank { srv.serverName }
                                            }
                                        )
                                        if (!srv.isDefault) {
                                            EstuaryActionButton(
                                                text = "Nastavit výchozí",
                                                isPrimary = false,
                                                onClick = { onSetDefaultSavedSession(srv) }
                                            )
                                        }
                                        if (!isActive) {
                                            EstuaryActionButton(
                                                text = "Odebrat",
                                                isPrimary = false,
                                                onClick = { onRemoveSavedSession(srv) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (isServerAdmin) {
                    SettingsCard(title = st.serverAdminCardTitle) {
                        Text(
                            text = st.serverAdminCardDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = EstuaryColors.TextSecondary
                        )
                        EstuaryActionButton(
                            text = st.openServerAdminButton,
                            isPrimary = true,
                            onClick = onOpenServerAdmin
                        )
                    }
                }

                SettingsCard(title = st.serverConnCardTitle) {
                    var localUrl by remember(session.profileKey(), session.localServerUrl) {
                        mutableStateOf(session.effectiveLocalUrl())
                    }
                    var remoteUrl by remember(session.profileKey(), session.remoteServerUrl) {
                        mutableStateOf(session.remoteServerUrl)
                    }
                    var headerName by remember(session.profileKey(), session.remoteAuthHeaderName) {
                        mutableStateOf(session.remoteAuthHeaderName.ifBlank { ServerSession.DEFAULT_REMOTE_AUTH_HEADER })
                    }
                    var token by remember(session.profileKey(), session.remoteAuthToken) {
                        mutableStateOf(session.remoteAuthToken)
                    }
                    var showToken by remember { mutableStateOf(false) }
                    var copiedNotice by remember { mutableStateOf<String?>(null) }

                    val activeBadge = if (session.isUsingRemoteUrl) st.badgeRemote else "LAN"
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${session.serverName} (${session.serverUrl})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        EstuaryBadge(
                            text = session.serverKind.displayName,
                            containerColor = if (session.isJellyfin) Color(0xFF7E57C2).copy(alpha = 0.28f) else EstuaryColors.Accent.copy(alpha = 0.24f),
                            contentColor = if (session.isJellyfin) Color(0xFFD1C4E9) else EstuaryColors.AccentBright
                        )
                        EstuaryBadge(
                            text = activeBadge,
                            containerColor = if (session.isUsingRemoteUrl) EstuaryColors.Gold.copy(alpha = 0.25f) else EstuaryColors.Success.copy(alpha = 0.25f),
                            contentColor = if (session.isUsingRemoteUrl) EstuaryColors.Gold else EstuaryColors.Success
                        )
                    }
                    Text(
                        text = st.userPlatformLine(session.username, platformKind.name),
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )

                    HorizontalDivider(color = EstuaryColors.BorderSubtle)

                    val connFieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EstuaryColors.AccentBright,
                        unfocusedBorderColor = EstuaryColors.BorderSubtle,
                        focusedTextColor = EstuaryColors.TextPrimary,
                        unfocusedTextColor = EstuaryColors.TextPrimary,
                        focusedLabelColor = EstuaryColors.AccentBright,
                        unfocusedLabelColor = EstuaryColors.TextSecondary
                    )

                    EstuaryTextInput(
                        value = localUrl,
                        onValueChange = { localUrl = it },
                        label = st.localUrlLabel,
                        placeholder = "http://192.168.1.100:8096",
                        colors = connFieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    EstuaryTextInput(
                        value = remoteUrl,
                        onValueChange = { remoteUrl = it },
                        label = st.remoteUrlLabel,
                        placeholder = "https://emby.domena.cz",
                        colors = connFieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    EstuaryTextInput(
                        value = headerName,
                        onValueChange = { headerName = it },
                        label = st.headerNameLabel,
                        placeholder = ServerSession.DEFAULT_REMOTE_AUTH_HEADER,
                        colors = connFieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    EstuaryTextInput(
                        value = token,
                        onValueChange = { token = it },
                        label = st.secretTokenLabel,
                        placeholder = st.tokenPlaceholder,
                        isPassword = !showToken,
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    imageVector = if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showToken) loginStr.hideToken else loginStr.showToken,
                                    tint = EstuaryColors.TextSecondary
                                )
                            }
                        },
                        colors = connFieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    val wafExpr = ServerSession.buildCloudflareWafExpression(headerName, token)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EstuaryActionButton(
                            text = loginStr.generateToken,
                            isPrimary = false,
                            onClick = {
                                token = generateSecureRemoteToken()
                                showToken = true
                                copiedNotice = st.tokenGeneratedSaveHint
                            },
                            leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) }
                        )
                        EstuaryActionButton(
                            text = loginStr.copyToken,
                            isPrimary = false,
                            onClick = {
                                if (token.isNotBlank()) {
                                    clipboard.setText(AnnotatedString(token.trim()))
                                    copiedNotice = loginStr.tokenCopiedNotice
                                }
                            },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) }
                        )
                        EstuaryActionButton(
                            text = loginStr.copyCfWafRule,
                            isPrimary = false,
                            onClick = {
                                clipboard.setText(AnnotatedString(wafExpr))
                                copiedNotice = loginStr.cfWafCopiedNotice
                            },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) }
                        )
                    }
                    if (token.isNotBlank()) {
                        Text(
                            text = wafExpr,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = EstuaryColors.AccentBright
                        )
                    }
                    if (!copiedNotice.isNullOrBlank()) {
                        Text(
                            text = copiedNotice!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = EstuaryColors.Success
                        )
                    }

                    var importBundleInput by remember { mutableStateOf("") }
                    var includeAiInExport by remember { mutableStateOf(false) }
                    var showQrCode by remember { mutableStateOf(false) }
                    val exportCode = remember(localUrl, remoteUrl, headerName, token, includeAiInExport, aiSettings) {
                        ConfigTransfer.encode(
                            localServerUrl = localUrl,
                            remoteServerUrl = remoteUrl,
                            remoteAuthHeaderName = headerName,
                            remoteAuthToken = token,
                            aiSettings = if (includeAiInExport) aiSettings else null
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EstuaryActionButton(
                            text = if (showQrCode) st.hideQrButton else st.showQrButton,
                            isPrimary = false,
                            onClick = { showQrCode = !showQrCode },
                            leadingIcon = { Icon(Icons.Default.QrCode2, contentDescription = null) }
                        )
                        EstuaryActionButton(
                            text = st.exportConfigButton,
                            isPrimary = false,
                            onClick = {
                                clipboard.setText(AnnotatedString(exportCode))
                                copiedNotice = st.exportConfigCopied
                            },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) }
                        )
                        EstuaryFilterChip(
                            selected = includeAiInExport,
                            onClick = { includeAiInExport = !includeAiInExport },
                            label = if (includeAiInExport) st.includeAiKeyOn else st.includeAiKeyOff
                        )
                    }
                    if (showQrCode) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QrCodeImage(content = exportCode, size = 220.dp)
                            Text(
                                text = st.qrHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = EstuaryColors.TextSecondary
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EstuaryTextInput(
                            value = importBundleInput,
                            onValueChange = { importBundleInput = it },
                            label = st.importConfigLabel,
                            placeholder = st.importConfigPlaceholder,
                            colors = connFieldColors,
                            modifier = Modifier.weight(1f)
                        )
                        EstuaryActionButton(
                            text = st.importButton,
                            isPrimary = false,
                            onClick = {
                                val parsed = ConfigTransfer.decode(importBundleInput)
                                if (parsed != null) {
                                    if (parsed.localServerUrl.isNotBlank()) localUrl = parsed.localServerUrl
                                    if (parsed.remoteServerUrl.isNotBlank()) remoteUrl = parsed.remoteServerUrl
                                    if (parsed.remoteAuthHeaderName.isNotBlank()) headerName = parsed.remoteAuthHeaderName
                                    if (parsed.remoteAuthToken.isNotBlank()) token = parsed.remoteAuthToken
                                    onApplyImportedAiConfig(parsed)
                                    importBundleInput = ""
                                    copiedNotice = st.configLoadedHint
                                } else {
                                    copiedNotice = loginStr.invalidConfigNotice
                                }
                            }
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EstuaryActionButton(
                            text = st.saveConnectionButton,
                            isPrimary = true,
                            onClick = { onUpdateConnectionConfig(localUrl, remoteUrl, headerName, token) }
                        )
                        EstuaryActionButton(
                            text = if (isTestingConnection) st.testingConnection else st.testRemoteButton,
                            isPrimary = false,
                            onClick = {
                                if (!isTestingConnection) onTestRemoteConnection(remoteUrl, headerName, token)
                            }
                        )
                        if (session.hasRemoteServer()) {
                            EstuaryActionButton(
                                text = if (session.isUsingRemoteUrl) st.switchToLanButton else st.switchToRemoteButton,
                                isPrimary = false,
                                onClick = { onSwitchConnectionEndpoint(!session.isUsingRemoteUrl) }
                            )
                        }
                    }
                    if (!connectionTestStatus.isNullOrBlank()) {
                        Text(
                            text = connectionTestStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (connectionTestStatus.startsWith("Chyba") || connectionTestStatus.startsWith(detail.errorPrefix)) EstuaryColors.Error else EstuaryColors.Success
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    EstuaryActionButton(
                        text = st.logoutServerButton,
                        isPrimary = false,
                        onClick = onLogout
                    )
                }

                AppUpdateCard()
            }

            SettingsCategory.SYSTEM -> {
                SettingsCard(title = st.systemCardTitle) {
                    Text(
                        text = st.systemCardDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                    EstuaryActionButton(
                        text = st.openSystemControlsButton,
                        isPrimary = true,
                        onClick = onOpenSystemControls
                    )
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useTwoPane = maxWidth >= 720.dp
        if (useTwoPane) {
            val sidebarWidth = if (maxWidth < 960.dp) 220.dp else 264.dp
            Row(modifier = Modifier.fillMaxSize()) {
                // Category sidebar
                Column(
                    modifier = Modifier
                        .width(sidebarWidth)
                        .fillMaxHeight()
                        .background(EstuaryColors.SidebarBackground)
                        .padding(horizontal = 12.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (onBack != null) {
                            EstuaryBackButton(
                                onClick = onBack,
                                contentDescription = LocalAppStrings.current.common.back,
                                size = 36.dp
                            )
                        }
                        Text(
                            text = LocalAppStrings.current.settings.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = EstuaryColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    HorizontalDivider(
                        color = EstuaryColors.BorderSubtle,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )

                    val navScrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .mouseVerticalScroll(navScrollState)
                            .verticalScroll(navScrollState),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        categories.forEachIndexed { index, category ->
                            val selected = selectedCategory == category
                            val shape = RoundedCornerShape(10.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (index == 0) Modifier.focusRequester(firstFocusRequester) else Modifier)
                                    .clip(shape)
                                    .background(
                                        if (selected) EstuaryColors.Accent.copy(alpha = 0.28f) else Color.Transparent,
                                        shape
                                    )
                                    .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.02f)
                                    .clickable { selectedCategory = category }
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = category.icon,
                                    contentDescription = null,
                                    tint = if (selected) EstuaryColors.AccentBright else EstuaryColors.TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = category.localizedLabel(LocalAppStrings.current),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else EstuaryColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Pravý obsah aktivní kategorie
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedCategory.localizedLabel(LocalAppStrings.current),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = EstuaryColors.TextPrimary
                            )
                            Text(
                                text = selectedCategory.localizedSubtitle(LocalAppStrings.current),
                                style = MaterialTheme.typography.bodySmall,
                                color = EstuaryColors.TextSecondary
                            )
                        }
                        KodiClockText(
                            clockText = clockText,
                            dateText = dateText,
                            weather = weatherData,
                            useFahrenheit = playbackSettings.weatherUseFahrenheit,
                            showClock = playbackSettings.topBarShowClock,
                            showDate = playbackSettings.topBarShowDate,
                            showWeather = playbackSettings.topBarShowWeather,
                            onWeatherClick = onOpenWeather
                        )
                    }
                    HorizontalDivider(color = EstuaryColors.BorderSubtle)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .mouseVerticalScroll(contentScrollState)
                            .verticalScroll(contentScrollState)
                            .padding(horizontal = 24.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        renderActiveCategory()
                    }
                }
            }
        } else {
            // Kompaktní rozložení pro úzké displeje (telefon na výšku)
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (onBack != null) {
                        EstuaryBackButton(
                            onClick = onBack,
                            contentDescription = LocalAppStrings.current.common.back,
                            size = 36.dp
                        )
                    }
                    Text(
                        text = LocalAppStrings.current.settings.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = EstuaryColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    KodiClockText(
                        clockText = clockText,
                        compact = true,
                        dateText = dateText,
                        weather = weatherData,
                        useFahrenheit = playbackSettings.weatherUseFahrenheit,
                        showClock = playbackSettings.topBarShowClock,
                        showDate = playbackSettings.topBarShowDate,
                        showWeather = playbackSettings.topBarShowWeather,
                        onWeatherClick = onOpenWeather
                    )
                }

                val compactTabScrollState = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .mouseHorizontalScroll(compactTabScrollState)
                        .horizontalScroll(compactTabScrollState)
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEachIndexed { index, category ->
                        val selected = selectedCategory == category
                        val shape = RoundedCornerShape(8.dp)
                        Row(
                            modifier = Modifier
                                .then(if (index == 0) Modifier.focusRequester(firstFocusRequester) else Modifier)
                                .clip(shape)
                                .background(if (selected) EstuaryColors.Accent else EstuaryColors.SurfaceElevated, shape)
                                .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.03f)
                                .clickable { selectedCategory = category }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = category.icon,
                                contentDescription = null,
                                tint = if (selected) Color.White else EstuaryColors.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = category.localizedLabel(LocalAppStrings.current),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else EstuaryColors.TextSecondary
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .mouseVerticalScroll(contentScrollState)
                        .verticalScroll(contentScrollState)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    renderActiveCategory()
                }
            }
        }
    }
}

@Composable
internal fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(EstuaryColors.Surface, RoundedCornerShape(12.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = EstuaryColors.TextPrimary
        )
        content()
    }
}

@Composable
internal fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.01f)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = EstuaryColors.TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = EstuaryColors.TextSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = EstuaryColors.Accent
            ),
            modifier = Modifier.focusProperties { canFocus = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppUpdateCard() {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    var isChecking by remember { mutableStateOf(false) }
    var isInstalling by remember { mutableStateOf(false) }
    var installProgress by remember { mutableStateOf<Float?>(null) }
    var installStatus by remember { mutableStateOf<String?>(null) }
    var installSuccess by remember { mutableStateOf<String?>(null) }
    var updateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var copiedNotice by remember { mutableStateOf(false) }

    val strings = LocalAppStrings.current
    val u = strings.update

    val installSupport = remember(updateInfo, strings) {
        updateInfo?.let { AppUpdateInstaller.getSupport(it) }
    }

    SettingsCard(title = u.cardTitle) {
        Text(
            text = u.currentVersionLine(AppUpdateChecker.CURRENT_APP_VERSION),
            style = MaterialTheme.typography.bodySmall,
            color = EstuaryColors.TextSecondary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EstuaryActionButton(
                text = if (isChecking) u.checkingButton else u.checkButton,
                isPrimary = false,
                onClick = {
                    if (isChecking || isInstalling) return@EstuaryActionButton
                    isChecking = true
                    errorMessage = null
                    installSuccess = null
                    installStatus = null
                    copiedNotice = false
                    scope.launch {
                        val res = AppUpdateChecker.checkLatestRelease()
                        isChecking = false
                        res.fold(
                            onSuccess = { info -> updateInfo = info },
                            onFailure = { err ->
                                updateInfo = null
                                errorMessage = AppUpdateChecker.formatUpdateError(err)
                            }
                        )
                    }
                }
            )
            updateInfo?.let { info ->
                if (info.hasUpdate) {
                    if (installSupport?.supported == true) {
                        EstuaryActionButton(
                            text = if (isInstalling) u.installingButton else installSupport.buttonLabel,
                            isPrimary = true,
                            onClick = {
                                if (isInstalling) return@EstuaryActionButton
                                isInstalling = true
                                errorMessage = null
                                installSuccess = null
                                installProgress = 0f
                                installStatus = u.preparingUpdate
                                scope.launch {
                                    val res = AppUpdateInstaller.downloadAndInstall(info) { frac, status ->
                                        installProgress = frac
                                        installStatus = status
                                    }
                                    isInstalling = false
                                    res.fold(
                                        onSuccess = { msg ->
                                            installSuccess = msg
                                            installStatus = null
                                            installProgress = null
                                        },
                                        onFailure = { err ->
                                            installStatus = null
                                            installProgress = null
                                            errorMessage = AppUpdateChecker.formatUpdateError(err)
                                        }
                                    )
                                }
                            }
                        )
                    }
                    EstuaryActionButton(
                        text = u.copyLinkButton,
                        isPrimary = installSupport?.supported != true,
                        onClick = {
                            scope.launch {
                                clipboard.setClipEntry(createPlainTextClipEntry(info.releaseUrl))
                                copiedNotice = true
                            }
                        }
                    )
                }
            }
        }
        if (isInstalling || !installStatus.isNullOrBlank()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val p = installProgress
                if (p != null) {
                    LinearProgressIndicator(
                        progress = { p.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = EstuaryColors.AccentBright,
                        trackColor = EstuaryColors.SurfaceElevated
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = EstuaryColors.AccentBright,
                        trackColor = EstuaryColors.SurfaceElevated
                    )
                }
                if (!installStatus.isNullOrBlank()) {
                    Text(
                        text = installStatus!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                }
            }
        }
        if (!installSuccess.isNullOrBlank()) {
            Text(
                text = installSuccess!!,
                style = MaterialTheme.typography.bodySmall,
                color = EstuaryColors.Success
            )
        }
        if (copiedNotice) {
            Text(
                text = u.linkCopiedNotice,
                style = MaterialTheme.typography.labelSmall,
                color = EstuaryColors.Success
            )
        }
        if (!errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage!!,
                style = MaterialTheme.typography.bodySmall,
                color = EstuaryColors.Error
            )
        }
        updateInfo?.let { info ->
            val color = if (info.hasUpdate) EstuaryColors.Gold else EstuaryColors.Success
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(color.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (info.hasUpdate) {
                        u.updateAvailableTitle(info.latestVersion, info.releaseName)
                    } else {
                        u.upToDateTitle(info.latestVersion)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = color
                )
                if (info.hasUpdate && info.notesSnippet.isNotBlank()) {
                    Text(
                        text = info.notesSnippet,
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                }
                if (info.hasUpdate && installSupport?.supported == false && !installSupport.note.isNullOrBlank()) {
                    Text(
                        text = installSupport.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                }
                if (info.hasUpdate) {
                    Text(
                        text = info.releaseUrl,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = EstuaryColors.AccentBright
                    )
                }
            }
        }
    }
}

