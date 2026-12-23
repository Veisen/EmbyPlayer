package cz.embyplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Security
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cz.embyplayer.emby.generateSecureRemoteToken
import cz.embyplayer.i18n.AppLanguage
import cz.embyplayer.i18n.LocalAppLanguage
import cz.embyplayer.i18n.LocalAppStrings
import cz.embyplayer.model.AiAssistantSettings
import cz.embyplayer.model.AiProviderPreset
import cz.embyplayer.model.AudioCodec
import cz.embyplayer.model.AudioPassthroughSettings
import cz.embyplayer.model.ConfigTransfer
import cz.embyplayer.model.DetectedAudioCapabilities
import cz.embyplayer.model.OnScreenKeyboardMode
import cz.embyplayer.model.PlatformKind
import cz.embyplayer.model.PlaybackSettings
import cz.embyplayer.model.ScreensaverTheme
import cz.embyplayer.model.ServerSession
import cz.embyplayer.model.SharedConfigBundle
import cz.embyplayer.storage.CacheStats
import cz.embyplayer.storage.DownloadStatus
import cz.embyplayer.storage.OfflineDownloadItem
import cz.embyplayer.system.AppUpdateChecker
import cz.embyplayer.system.AppUpdateInfo
import cz.embyplayer.system.AppUpdateInstaller
import kotlinx.coroutines.launch

enum class SettingsCategory(
    val label: String,
    val subtitle: String,
    val icon: ImageVector
) {
    PLAYBACK("Přehrávání", "Video, bitrate, transkódování, další díl", Icons.Default.PlayArrow),
    AUDIO("Zvuk", "Passthrough, kodeky, jazyk zvuku", Icons.Default.Audiotrack),
    SUBTITLES("Titulky a jazyk", "Jazyk a vzhled titulků", Icons.Default.Subtitles),
    DISPLAY("Rozhraní a spořič", "Spořič obrazovky, vypnutí TV, klávesnice", Icons.Default.Tv),
    AI_VOICE("AI a hlas", "Chytrý asistent a doporučení", Icons.Default.AutoAwesome),
    SERVER("Server a účet", "Připojení, token, QR kód, správa", Icons.Default.Dns),
    OFFLINE("Offline a cache", "Stažené soubory a cache na disku", Icons.Default.Download),
    SECURITY("Zabezpečení", "Rodičovský zámek (PIN)", Icons.Default.Security),
    SYSTEM("Systém (RPi / Linux)", "Displej, Wi-Fi, BT, CEC, SSH, napájení", Icons.Default.Tune);

    fun localizedLabel(strings: cz.embyplayer.i18n.AppStrings): String = when (this) {
        PLAYBACK -> strings.settingsCat.playbackLabel
        AUDIO -> strings.settingsCat.audioLabel
        SUBTITLES -> strings.settingsCat.subtitlesLabel
        DISPLAY -> strings.settingsCat.displayLabel
        AI_VOICE -> strings.settingsCat.aiVoiceLabel
        SERVER -> strings.settingsCat.serverLabel
        OFFLINE -> strings.settingsCat.offlineLabel
        SECURITY -> strings.settingsCat.securityLabel
        SYSTEM -> strings.settingsCat.systemLabel
    }

    fun localizedSubtitle(strings: cz.embyplayer.i18n.AppStrings): String = when (this) {
        PLAYBACK -> strings.settingsCat.playbackSubtitle
        AUDIO -> strings.settingsCat.audioSubtitle
        SUBTITLES -> strings.settingsCat.subtitlesSubtitle
        DISPLAY -> strings.settingsCat.displaySubtitle
        AI_VOICE -> strings.settingsCat.aiVoiceSubtitle
        SERVER -> strings.settingsCat.serverSubtitle
        OFFLINE -> strings.settingsCat.offlineSubtitle
        SECURITY -> strings.settingsCat.securitySubtitle
        SYSTEM -> strings.settingsCat.systemSubtitle
    }
}

private data class BitrateOption(val mbps: Int, val label: String)

private val BITRATE_OPTIONS = listOf(
    BitrateOption(0, "Neomezeno (Direct Play)"),
    BitrateOption(80, "80 Mbps"),
    BitrateOption(40, "40 Mbps"),
    BitrateOption(20, "20 Mbps"),
    BitrateOption(10, "10 Mbps"),
    BitrateOption(4, "4 Mbps (Mobilní)")
)

private data class LanguageOption(val code: String, val label: String)

private val AUDIO_LANGUAGE_OPTIONS = listOf(
    LanguageOption("auto", "Ze souboru (Auto)"),
    LanguageOption("ces", "Čeština"),
    LanguageOption("slk", "Slovenština"),
    LanguageOption("eng", "Angličtina"),
    LanguageOption("deu", "Němčina"),
    LanguageOption("pol", "Polština"),
    LanguageOption("jpn", "Japonština")
)

private val SUBTITLE_LANGUAGE_OPTIONS = listOf(
    LanguageOption("off", "Vypnuto"),
    LanguageOption("ces", "Čeština"),
    LanguageOption("slk", "Slovenština"),
    LanguageOption("eng", "Angličtina"),
    LanguageOption("deu", "Němčina"),
    LanguageOption("pol", "Polština"),
    LanguageOption("auto", "Ze souboru (Auto)")
)

private data class ResolutionOption(val height: Int, val label: String)

private val DIRECT_PLAY_RESOLUTION_OPTIONS = listOf(
    ResolutionOption(0, "Neomezeno"),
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
    onPlayOfflineDownload: (OfflineDownloadItem) -> Unit = {},
    onCancelOrDeleteDownload: (String) -> Unit = {},
    onOpenDownloadDirectory: () -> Unit = {},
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
    onRegisterRecoverFocus: ((() -> Boolean)?) -> Unit = {}
) {
    val clipboard = LocalClipboardManager.current
    val categories = remember(isSystemControlsSupported) {
        SettingsCategory.entries.filter { it != SettingsCategory.SYSTEM || isSystemControlsSupported }
    }
    var selectedCategory by remember(initialCategory) {
        mutableStateOf(
            if (initialCategory == SettingsCategory.SYSTEM && !isSystemControlsSupported) {
                SettingsCategory.PLAYBACK
            } else {
                initialCategory
            }
        )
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
        when (selectedCategory) {
            SettingsCategory.PLAYBACK -> {
                SettingsCard(title = "Video a Transkódování (Emby)") {
                    Text(
                        text = "Maximální datový tok (Bitrate)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    Text(
                        text = "Při omezení datového toku Emby server automaticky spustí HLS transkódování.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BITRATE_OPTIONS.forEach { option ->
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
                        text = "Maximální rozlišení pro Direct Play",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    Text(
                        text = "Videa s vyšším rozlišením, než je zde nastaveno, se automaticky přetranskódují na serveru na zvolené rozlišení.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DIRECT_PLAY_RESOLUTION_OPTIONS.forEach { option ->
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
                        title = "Vynutit transkódování na serveru",
                        subtitle = "Vždy přehrávat přes HLS transkódování (užitečné pro testování nebo slabší klienty)",
                        checked = playbackSettings.forceTranscoding,
                        onCheckedChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(forceTranscoding = it))
                        }
                    )

                    SettingsToggleRow(
                        title = "Preferovat HEVC při transkódování",
                        subtitle = "Nižší datový tok při stejné kvalitě, pokud server podporuje HEVC enkodér",
                        checked = playbackSettings.preferHevcInTranscode,
                        onCheckedChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(preferHevcInTranscode = it))
                        }
                    )

                    if (platformKind != PlatformKind.DESKTOP) {
                        SettingsToggleRow(
                            title = "Automaticky přepínat rozlišení a Hz TV",
                            subtitle = "Přepne HDMI výstup podle videa (4K / 1080p / 720p a snímkové frekvence) a po skončení vrátí výchozí režim",
                            checked = playbackSettings.autoSwitchDisplayMode,
                            onCheckedChange = {
                                onUpdatePlaybackSettings(playbackSettings.copy(autoSwitchDisplayMode = it))
                            }
                        )
                    }

                    SettingsToggleRow(
                        title = "Automaticky přehrát další díl seriálu",
                        subtitle = "Před koncem epizody zobrazí odpočet a spustí následující díl (i přes konec série)",
                        checked = playbackSettings.autoPlayNextEpisode,
                        onCheckedChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(autoPlayNextEpisode = it))
                        }
                    )

                    if (playbackSettings.autoPlayNextEpisode) {
                        Text(
                            text = "Kontrola „Stále sleduješ?“ (ochrana před usnutím)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary
                        )
                        Text(
                            text = "Po zvoleném počtu automatických přechodů bez potvrzení se přehrávání pozastaví (jinak se po 60 s vypne).",
                            style = MaterialTheme.typography.bodySmall,
                            color = EstuaryColors.TextSecondary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                0 to "Vypnuto",
                                2 to "2. díl",
                                3 to "3. díl",
                                4 to "4. díl",
                                5 to "5. díl",
                                6 to "6. díl"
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
                        title = "Automaticky přeskakovat znělku (Intro)",
                        subtitle = "Pokud má epizoda značku Intro/Znělka, přeskočí ji automaticky bez nutnosti kliknutí",
                        checked = playbackSettings.autoSkipIntro,
                        onCheckedChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(autoSkipIntro = it))
                        }
                    )

                    if (platformKind == PlatformKind.DESKTOP) {
                        if (onSetDesktopFullscreen != null) {
                            SettingsToggleRow(
                                title = "Celoobrazovkový režim (Fullscreen)",
                                subtitle = "Přepne okno a celou obrazovku (také F11 nebo Alt+Enter). Poslední stav se uloží a obnoví při dalším spuštění.",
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
                            label = "Složka s libVLC (volitelné, pro vestavěný přehrávač)",
                            placeholder = "např. C:\\Program Files\\VideoLAN\\VLC nebo /Applications/VLC.app/Contents/MacOS/lib",
                            modifier = Modifier.fillMaxWidth()
                        )
                        EstuaryTextInput(
                            value = playbackSettings.mpvExecutablePath,
                            onValueChange = {
                                onUpdatePlaybackSettings(playbackSettings.copy(mpvExecutablePath = it))
                            },
                            label = "Záložní cesta k mpv (pokud není dostupné libVLC)",
                            placeholder = "např. /usr/bin/mpv nebo C:\\mpv\\mpv.exe",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            SettingsCategory.AUDIO -> {
                SettingsCard(title = "Zvuk a průchod na zesilovač (Passthrough)") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .revealTopOnFocus(contentScrollState),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Detekovaný výstup: ${detectedCapabilities.outputDeviceName}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = EstuaryColors.AccentBright
                            )
                            val hwCodecs = if (detectedCapabilities.supportedPassthroughCodecs.isEmpty()) {
                                "Pouze PCM / bez hardwarového passthrough"
                            } else {
                                detectedCapabilities.supportedPassthroughCodecs.joinToString(", ") { it.displayName }
                            }
                            Text(
                                text = "Podporováno zařízením: $hwCodecs (max ${detectedCapabilities.maxChannelCount} kanálů)",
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
                            text = "Obnovit",
                            isPrimary = false,
                            onClick = onRefreshCapabilities
                        )
                    }

                    HorizontalDivider(color = EstuaryColors.BorderSubtle)

                    SettingsToggleRow(
                        title = "Povolit průchod zvuku (Audio Passthrough)",
                        subtitle = "Pošle zakódovaný bitstream přímo do AVR/soundbaru místo dekódování na PCM",
                        checked = audioSettings.passthroughEnabled,
                        onCheckedChange = onTogglePassthrough
                    )

                    if (audioSettings.passthroughEnabled) {
                        AudioCodec.entries.forEach { codec ->
                            val hwSupported = detectedCapabilities.supportedPassthroughCodecs.contains(codec)
                            val hwHint = if (detectedCapabilities.isExternalOrHdmi && hwSupported) {
                                " • Detekováno na HDMI"
                            } else if (detectedCapabilities.isExternalOrHdmi) {
                                " • Nedetekováno na HDMI (na vlastní riziko)"
                            } else {
                                ""
                            }
                            SettingsToggleRow(
                                title = codec.displayName,
                                subtitle = codec.description + hwHint,
                                checked = audioSettings.isCodecEnabled(codec),
                                onCheckedChange = { onToggleCodec(codec, it) }
                            )
                        }
                    }

                    SettingsToggleRow(
                        title = "Povolit vícekánálový PCM fallback",
                        subtitle = "Když je passthrough vypnutý, dekódovat AC-3/E-AC-3 lokálně místo transkódování na serveru",
                        checked = audioSettings.preferMultichannelPcmFallback,
                        onCheckedChange = onTogglePcmFallback
                    )
                }

                SettingsCard(title = "Výchozí jazyk zvuku") {
                    Text(
                        text = "Výchozí jazyk zvuku (pokud je dostupný)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AUDIO_LANGUAGE_OPTIONS.forEach { lang ->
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
                        text = "Záložní jazyk zvuku (když výchozí není dostupný)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AUDIO_LANGUAGE_OPTIONS.forEach { lang ->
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
                SettingsCard(title = "Výchozí jazyk titulků") {
                    Text(
                        text = "Výchozí jazyk titulků (pokud jsou dostupné)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SUBTITLE_LANGUAGE_OPTIONS.forEach { lang ->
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
                        text = "Záložní jazyk titulků (když výchozí nejsou dostupné)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SUBTITLE_LANGUAGE_OPTIONS.forEach { lang ->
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
                    SettingsCard(title = "Vzhled titulků") {
                        Text(
                            text = "Velikost textu",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0.8f to "Menší (80 %)", 1.0f to "Normální", 1.25f to "Větší (125 %)", 1.5f to "Velké (150 %)").forEach { (scale, label) ->
                                EstuaryFilterChip(
                                    selected = kotlin.math.abs(playbackSettings.subtitleFontScale - scale) < 0.05f,
                                    onClick = { onUpdatePlaybackSettings(playbackSettings.copy(subtitleFontScale = scale)) },
                                    label = label
                                )
                            }
                        }

                        Text(
                            text = "Pozadí pod titulky",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0.0f to "Žádné", 0.55f to "Poloprůhledné", 0.85f to "Tmavé").forEach { (opacity, label) ->
                                EstuaryFilterChip(
                                    selected = kotlin.math.abs(playbackSettings.subtitleBackgroundOpacity - opacity) < 0.05f,
                                    onClick = { onUpdatePlaybackSettings(playbackSettings.copy(subtitleBackgroundOpacity = opacity)) },
                                    label = label
                                )
                            }
                        }

                        Text(
                            text = "Barva textu",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("WHITE" to "Bílá", "YELLOW" to "Žlutá", "CYAN" to "Tyrkysová").forEach { (code, label) ->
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

                SettingsCard(title = "Spořič obrazovky") {
                    val activeTheme = ScreensaverTheme.fromId(playbackSettings.screensaverTheme)
                    Text(
                        text = "Aktivuje se při nečinnosti mimo přehrávání videa. Spořič nedrží obrazovku zapnutou — systémové vypnutí TV / uspání při nečinnosti (Android TV i Raspberry Pi / Linux) funguje dál beze změny.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )

                    SettingsToggleRow(
                        title = "Povolit spořič obrazovky",
                        subtitle = "Spustí zvolený motiv po nastavené době nečinnosti",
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
                                text = "Spustit po nečinnosti: ${playbackSettings.screensaverTimeoutMinutes} min",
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
                            text = "Motiv spořiče",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ScreensaverTheme.entries.forEach { theme ->
                                EstuaryFilterChip(
                                    selected = activeTheme == theme,
                                    onClick = {
                                        onUpdatePlaybackSettings(playbackSettings.copy(screensaverTheme = theme.id))
                                    },
                                    label = theme.label
                                )
                            }
                        }
                        Text(
                            text = activeTheme.description,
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
                                    text = "Interval změny obrázku: ${playbackSettings.screensaverSlideSeconds} s",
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
                        }

                        HorizontalDivider(color = EstuaryColors.BorderSubtle)

                        SettingsToggleRow(
                            title = "Zobrazovat čas (hodiny)",
                            subtitle = "Hodiny se jemně posouvají po obrazovce proti vypálení OLED",
                            checked = playbackSettings.screensaverShowClock,
                            onCheckedChange = {
                                onUpdatePlaybackSettings(playbackSettings.copy(screensaverShowClock = it))
                            }
                        )

                        if (playbackSettings.screensaverShowClock) {
                            SettingsToggleRow(
                                title = "Zobrazovat datum pod hodinami",
                                subtitle = "Např. středa 23. 12. 2026",
                                checked = playbackSettings.screensaverShowDate,
                                onCheckedChange = {
                                    onUpdatePlaybackSettings(playbackSettings.copy(screensaverShowDate = it))
                                }
                            )

                            Text(
                                text = "Velikost hodin",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = EstuaryColors.TextPrimary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    0.75f to "Menší",
                                    1.0f to "Normální",
                                    1.3f to "Velké"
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
                        text = "Vyzkoušet spořič hned",
                        isPrimary = false,
                        onClick = onPreviewScreensaver
                    )
                }

                SettingsCard(title = "Automatické vypnutí displeje / TV při nečinnosti") {
                    Text(
                        text = if (playbackSettings.displaySleepTimeoutMinutes <= 0) {
                            "Stav: Vypnuto"
                        } else {
                            "Vypnout displej po: ${playbackSettings.displaySleepTimeoutMinutes} min nečinnosti"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    Text(
                        text = if (isSystemControlsSupported) {
                            "Na Linuxu / Raspberry Pi vypne HDMI signál (a volitelně pošle TV do standby přes HDMI-CEC). Jakékoli tlačítko na ovladači displej znovu probudí."
                        } else {
                            "Při nečinnosti (když se nic nepřehrává) zobrazí čistě černou obrazovku bez zámku podsvícení, aby TV / LCD mohlo přejít do úsporného režimu podle nastavení systému."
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
                            0 to "Vypnuto",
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
                            title = "Poslat TV do standby přes HDMI-CEC",
                            subtitle = "Při automatickém uspání vypne i připojenou TV/LCD",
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
                                text = "Skutečné uspání zařízení (Usnadnění / Accessibility)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = EstuaryColors.TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            EstuaryBadge(
                                text = if (platformSleepPermissionEnabled) "Aktivní" else "Neaktivní",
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
                            text = "Volitelně umožní aplikaci přímo uspat Android / Android TV (GLOBAL_ACTION_LOCK_SCREEN) bez nutnosti čekat na systémový časovač. Na telefonu/tabletu navíc ztlumí jas na minimum. Služba nečte obsah obrazovky ani klávesy.",
                            style = MaterialTheme.typography.bodySmall,
                            color = EstuaryColors.TextSecondary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (onOpenPlatformSleepSettings != null) {
                                EstuaryActionButton(
                                    text = if (platformSleepPermissionEnabled) "Nastavení Usnadnění" else "Povolit v Usnadnění",
                                    isPrimary = !platformSleepPermissionEnabled,
                                    onClick = onOpenPlatformSleepSettings
                                )
                            }
                            if (platformSleepPermissionEnabled && onTestPlatformSleep != null) {
                                EstuaryActionButton(
                                    text = "Vyzkoušet uspání teď",
                                    isPrimary = false,
                                    onClick = onTestPlatformSleep
                                )
                            }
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

            SettingsCategory.AI_VOICE -> {
                SettingsCard(title = "Chytrý AI hlasový asistent a doporučení") {
                    var showApiKey by remember { mutableStateOf(false) }

                    Text(
                        text = "Umožňuje přirozeně komunikovat hlasem nebo textem (např. „chci film kde někdo cestuje časem“) a vybírat z filmů a seriálů na vašem Emby serveru. Bez API klíče běží vestavěný lokální vyhledávač podle děje a žánrů.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )

                    SettingsToggleRow(
                        title = "Povolit chytrého asistenta",
                        subtitle = "Přirozené věty a popisy děje automaticky předá AI asistentovi",
                        checked = aiSettings.enabled,
                        onCheckedChange = { onUpdateAiSettings(aiSettings.copy(enabled = it)) }
                    )

                    if (aiSettings.enabled) {
                        SettingsToggleRow(
                            title = "Směřovat všechny hlasové dotazy přes AI",
                            subtitle = "Kromě přímých povelů (Domů, Zpět, Pauza…) bude AI vyhodnocovat úplně všechny věty",
                            checked = aiSettings.alwaysUseAiForVoice,
                            onCheckedChange = { onUpdateAiSettings(aiSettings.copy(alwaysUseAiForVoice = it)) }
                        )

                        Text(
                            text = "Poskytovatel AI (OpenAI-kompatibilní API)",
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
                            placeholder = "např. gemini-2.5-flash, llama-3.3-70b-versatile, gpt-4o-mini",
                            colors = textFieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        EstuaryTextInput(
                            value = aiSettings.apiKey,
                            onValueChange = { onUpdateAiSettings(aiSettings.copy(apiKey = it)) },
                            label = "API klíč (pro Ollama není potřeba; Gemini/Groq mají bezplatný tarif)",
                            placeholder = "Vlož API klíč...",
                            isPassword = !showApiKey,
                            trailingIcon = {
                                IconButton(onClick = { showApiKey = !showApiKey }) {
                                    Icon(
                                        imageVector = if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showApiKey) "Skrýt klíč" else "Zobrazit klíč",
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
                                text = if (isTestingAi) "Testuji AI..." else "Otestovat AI",
                                isPrimary = false,
                                onClick = { if (!isTestingAi) onTestAiConnection() }
                            )
                            if (!aiTestStatus.isNullOrBlank()) {
                                Text(
                                    text = aiTestStatus,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (aiTestStatus.startsWith("Chyba")) EstuaryColors.Error else EstuaryColors.Success,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            SettingsCategory.OFFLINE -> {
                SettingsCard(title = "Stažené soubory (Offline / PC)") {
                    if (downloadDirectoryPath.isNotBlank()) {
                        Text(
                            text = "Složka: $downloadDirectoryPath",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = EstuaryColors.TextSecondary
                        )
                    }
                    if (canOpenDownloadDirectory) {
                        EstuaryActionButton(
                            text = "Otevřít složku se soubory",
                            isPrimary = false,
                            onClick = onOpenDownloadDirectory,
                            leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null) }
                        )
                    }
                    if (offlineDownloads.isEmpty()) {
                        Text(
                            text = "Zatím nejsou žádné stažené filmy ani epizody. Tlačítko „Stáhnout offline“ najdeš na detailu každého filmu nebo epizody.",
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
                                    DownloadStatus.DOWNLOADING -> "Stahuje se… $sizeText (${(dl.progressFraction * 100).toInt()} %)"
                                    DownloadStatus.COMPLETED -> "Připraveno offline • $sizeText"
                                    DownloadStatus.FAILED -> "Chyba: ${dl.errorMessage ?: "neznámá"}"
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
                                            text = "Přehrát offline",
                                            isPrimary = true,
                                            onClick = { onPlayOfflineDownload(dl) }
                                        )
                                    }
                                    EstuaryActionButton(
                                        text = if (dl.status == DownloadStatus.DOWNLOADING) "Zrušit" else "Smazat",
                                        isPrimary = false,
                                        onClick = { onCancelOrDeleteDownload(dl.itemId) }
                                    )
                                }
                            }
                        }
                    }
                }

                SettingsCard(title = "Cache knihovny na disku") {
                    val mb = (cacheStats.totalBytes / (1024.0 * 1024.0))
                    val sizeLabel = if (cacheStats.totalBytes < 1024L * 1024L) {
                        "${cacheStats.totalBytes / 1024L} KB"
                    } else {
                        "${((mb * 10).toInt() / 10.0)} MB"
                    }
                    Text(
                        text = "Uloženo ${cacheStats.fileCount} cache souborů ($sizeLabel) pro okamžité načítání tisíců filmů a seriálů.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                    EstuaryActionButton(
                        text = "Vymazat cache knihovny",
                        isPrimary = false,
                        onClick = onClearCache
                    )
                }
            }

            SettingsCategory.SECURITY -> {
                SettingsCard(title = "Rodičovský zámek (PIN)") {
                    var pinInput by remember { mutableStateOf("") }
                    var pinStatus by remember { mutableStateOf<String?>(null) }
                    val hasPin = playbackSettings.parentalPin.isNotBlank()
                    Text(
                        text = if (hasPin) {
                            "PIN je aktivní. Vyžaduje se při přepnutí profilu, odhlášení a změně PINu."
                        } else {
                            "Nepovinný 4místný PIN kód pro ochranu přepínání profilů a odhlášení."
                        },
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
                        label = "Nový 4místný PIN",
                        placeholder = "např. 1234",
                        isPassword = true,
                        colors = pinColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EstuaryActionButton(
                            text = if (hasPin) "Změnit PIN" else "Nastavit PIN",
                            isPrimary = false,
                            onClick = {
                                if (pinInput.length != 4) {
                                    pinStatus = "Chyba: PIN musí mít přesně 4 číslice."
                                } else {
                                    onRequestParentalPin("Zadej aktuální PIN pro změnu") {
                                        onUpdatePlaybackSettings(playbackSettings.copy(parentalPin = pinInput))
                                        pinInput = ""
                                        pinStatus = "Rodičovský PIN byl uložen."
                                    }
                                }
                            },
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.padding(0.dp)) }
                        )
                        if (hasPin) {
                            EstuaryActionButton(
                                text = "Zrušit PIN",
                                isPrimary = false,
                                onClick = {
                                    onRequestParentalPin("Zadej aktuální PIN pro vypnutí zámku") {
                                        onUpdatePlaybackSettings(playbackSettings.copy(parentalPin = ""))
                                        pinInput = ""
                                        pinStatus = "Rodičovský PIN byl vypnut."
                                    }
                                }
                            )
                        }
                    }
                    if (!pinStatus.isNullOrBlank()) {
                        Text(
                            text = pinStatus!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (pinStatus!!.startsWith("Chyba")) EstuaryColors.Error else EstuaryColors.Success
                        )
                    }
                }
            }

            SettingsCategory.SERVER -> {
                if (isServerAdmin) {
                    SettingsCard(title = "Správa Emby serveru (Účet správce)") {
                        Text(
                            text = "Aktivní relace, skenování a správa knihoven, plánované úlohy, uživatelé a oprávnění, konfigurace serveru/transkódování/sítě, logy, pluginy a API klíče.",
                            style = MaterialTheme.typography.bodySmall,
                            color = EstuaryColors.TextSecondary
                        )
                        EstuaryActionButton(
                            text = "Otevřít správu serveru",
                            isPrimary = true,
                            onClick = onOpenServerAdmin
                        )
                    }
                }

                SettingsCard(title = "Připojený Emby server a vzdálený přístup") {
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

                    val activeBadge = if (session.isUsingRemoteUrl) "Vzdálená" else "LAN"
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
                            text = activeBadge,
                            containerColor = if (session.isUsingRemoteUrl) EstuaryColors.Gold.copy(alpha = 0.25f) else EstuaryColors.Success.copy(alpha = 0.25f),
                            contentColor = if (session.isUsingRemoteUrl) EstuaryColors.Gold else EstuaryColors.Success
                        )
                    }
                    Text(
                        text = "Uživatel: ${session.username} • Platforma: ${platformKind.name}",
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
                        label = "Lokální (LAN) adresa",
                        placeholder = "http://192.168.1.100:8096",
                        colors = connFieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    EstuaryTextInput(
                        value = remoteUrl,
                        onValueChange = { remoteUrl = it },
                        label = "Vzdálená adresa (Cloudflare)",
                        placeholder = "https://emby.domena.cz",
                        colors = connFieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    EstuaryTextInput(
                        value = headerName,
                        onValueChange = { headerName = it },
                        label = "Název HTTP hlavičky",
                        placeholder = ServerSession.DEFAULT_REMOTE_AUTH_HEADER,
                        colors = connFieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    EstuaryTextInput(
                        value = token,
                        onValueChange = { token = it },
                        label = "Vygenerovaný tajný token",
                        placeholder = "Klikni na Vygenerovat...",
                        isPassword = !showToken,
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    imageVector = if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showToken) "Skrýt token" else "Zobrazit token",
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
                            text = "Vygenerovat token",
                            isPrimary = false,
                            onClick = {
                                token = generateSecureRemoteToken()
                                showToken = true
                                copiedNotice = "Nový token vygenerován (nezapomeň uložit a vložit do Cloudflare)."
                            },
                            leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) }
                        )
                        EstuaryActionButton(
                            text = "Kopírovat token",
                            isPrimary = false,
                            onClick = {
                                if (token.isNotBlank()) {
                                    clipboard.setText(AnnotatedString(token.trim()))
                                    copiedNotice = "Token zkopírován do schránky."
                                }
                            },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) }
                        )
                        EstuaryActionButton(
                            text = "Kopírovat CF WAF pravidlo",
                            isPrimary = false,
                            onClick = {
                                clipboard.setText(AnnotatedString(wafExpr))
                                copiedNotice = "CF WAF pravidlo zkopírováno do schránky."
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
                            text = if (showQrCode) "Skrýt QR kód" else "Zobrazit QR kód",
                            isPrimary = false,
                            onClick = { showQrCode = !showQrCode },
                            leadingIcon = { Icon(Icons.Default.QrCode2, contentDescription = null) }
                        )
                        EstuaryActionButton(
                            text = "Exportovat konfig (pro TV)",
                            isPrimary = false,
                            onClick = {
                                clipboard.setText(AnnotatedString(exportCode))
                                copiedNotice = "Konfigurační kód (EMBYCFG:…) zkopírován do schránky."
                            },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) }
                        )
                        EstuaryFilterChip(
                            selected = includeAiInExport,
                            onClick = { includeAiInExport = !includeAiInExport },
                            label = if (includeAiInExport) "Včetně AI klíče ✓" else "Přibalit AI klíč"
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
                                text = "Naskenuj QR kód telefonem pro přenos adres a tokenu (EMBYCFG:…)",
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
                            label = "Importovat konfig (EMBYCFG:...)",
                            placeholder = "Vlož kód z jiného zařízení",
                            colors = connFieldColors,
                            modifier = Modifier.weight(1f)
                        )
                        EstuaryActionButton(
                            text = "Import",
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
                                    copiedNotice = "Konfigurace načtena – nezapomeň kliknout na Uložit připojení."
                                } else {
                                    copiedNotice = "Neplatný kód (musí začínat EMBYCFG:)."
                                }
                            }
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EstuaryActionButton(
                            text = "Uložit připojení",
                            isPrimary = true,
                            onClick = { onUpdateConnectionConfig(localUrl, remoteUrl, headerName, token) }
                        )
                        EstuaryActionButton(
                            text = if (isTestingConnection) "Testuji..." else "Otestovat vzdálenou",
                            isPrimary = false,
                            onClick = {
                                if (!isTestingConnection) onTestRemoteConnection(remoteUrl, headerName, token)
                            }
                        )
                        if (session.hasRemoteServer()) {
                            EstuaryActionButton(
                                text = if (session.isUsingRemoteUrl) "Přepnout na LAN" else "Přepnout na vzdálenou",
                                isPrimary = false,
                                onClick = { onSwitchConnectionEndpoint(!session.isUsingRemoteUrl) }
                            )
                        }
                    }
                    if (!connectionTestStatus.isNullOrBlank()) {
                        Text(
                            text = connectionTestStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (connectionTestStatus.startsWith("Chyba")) EstuaryColors.Error else EstuaryColors.Success
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    EstuaryActionButton(
                        text = "Odhlásit se ze serveru",
                        isPrimary = false,
                        onClick = onLogout
                    )
                }

                AppUpdateCard()
            }

            SettingsCategory.SYSTEM -> {
                SettingsCard(title = "Systém (Raspberry Pi / Linux)") {
                    Text(
                        text = "Rozlišení a obnovovací frekvence displeje, Wi-Fi, zvukový výstup, Bluetooth, nastavení HDMI-CEC (probuzení a uspání TV, OSD název, hlasitost), SSH, časové pásmo, úsporný režim, záloha nastavení, restart aplikace i zařízení a vypnutí.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                    EstuaryActionButton(
                        text = "Otevřít nastavení systému",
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
                // Levý panel kategorií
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
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .size(36.dp)
                                    .estuaryFocusBorder(shape = EstuaryShapes.Button)
                                    .background(EstuaryColors.SurfaceGlass, EstuaryShapes.Button)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Zpět",
                                    tint = EstuaryColors.TextPrimary
                                )
                            }
                        }
                        Text(
                            text = "Nastavení",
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
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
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
                        if (clockText.isNotBlank()) {
                            Text(
                                text = clockText,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Light,
                                color = EstuaryColors.TextSecondary
                            )
                        }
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
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(36.dp)
                                .estuaryFocusBorder(shape = EstuaryShapes.Button)
                                .background(EstuaryColors.SurfaceGlass, EstuaryShapes.Button)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Zpět",
                                tint = EstuaryColors.TextPrimary
                            )
                        }
                    }
                    Text(
                        text = "Nastavení",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = EstuaryColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (clockText.isNotBlank()) {
                        Text(
                            text = clockText,
                            style = MaterialTheme.typography.titleMedium,
                            color = EstuaryColors.TextSecondary
                        )
                    }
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
    val clipboard = LocalClipboardManager.current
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
                            clipboard.setText(AnnotatedString(info.releaseUrl))
                            copiedNotice = true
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

