package cz.sferaplay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.sferaplay.emby.EmbyApiClient
import cz.sferaplay.i18n.LocalAppStrings
import cz.sferaplay.model.AiAssistantSettings
import cz.sferaplay.model.AiProviderPreset
import cz.sferaplay.model.AudioPassthroughSettings
import cz.sferaplay.model.DetectedAudioCapabilities
import cz.sferaplay.model.EmbyItem
import cz.sferaplay.model.PlaybackSettings
import cz.sferaplay.model.ScreensaverTheme
import cz.sferaplay.model.ServerSession
import cz.sferaplay.storage.CacheStats

sealed interface SidebarPreviewTarget {
    data object Home : SidebarPreviewTarget
    data object Favorites : SidebarPreviewTarget
    data class Library(val libraryId: String, val title: String, val collectionType: String?) : SidebarPreviewTarget
    data object Search : SidebarPreviewTarget
    data object Voice : SidebarPreviewTarget
    data object AiAssistant : SidebarPreviewTarget
    data object SwitchUser : SidebarPreviewTarget
    data object Settings : SidebarPreviewTarget
    data object Apps : SidebarPreviewTarget
    data object FileManager : SidebarPreviewTarget
    data object Weather : SidebarPreviewTarget
}

data class HomePreviewCardData(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String? = null,
    val icon: ImageVector,
    val accent: Color = EstuaryColors.AccentBright,
    val onClick: () -> Unit
)

@Composable
fun SidebarCategoryPreviewPane(
    target: SidebarPreviewTarget,
    session: ServerSession,
    apiClient: EmbyApiClient,
    savedSessions: List<ServerSession>,
    suggestedItems: List<EmbyItem>,
    audioSettings: AudioPassthroughSettings,
    playbackSettings: PlaybackSettings,
    aiSettings: AiAssistantSettings,
    detectedCapabilities: DetectedAudioCapabilities,
    cacheStats: CacheStats,
    offlineDownloadsCount: Int = 0,
    isSystemControlsSupported: Boolean = false,
    voiceSearchSupported: Boolean,
    isCompactWidth: Boolean,
    onOpenSearch: () -> Unit,
    onStartVoiceSearch: () -> Unit,
    onOpenAiAssistant: () -> Unit,
    onSubmitAiPreset: (String) -> Unit,
    onSwitchSession: (ServerSession) -> Unit,
    onLogout: () -> Unit,
    onOpenSettings: (SettingsCategory) -> Unit,
    onOpenFileManager: () -> Unit = {},
    onOpenWeather: () -> Unit = {},
    onItemClick: (EmbyItem) -> Unit,
    onItemContextMenu: (EmbyItem) -> Unit,
    onItemFocus: (EmbyItem) -> Unit,
    onExitLeftToSidebar: () -> Unit,
    onRegisterRecoverFocus: ((() -> Boolean)?) -> Unit
) {
    val firstFocusRequester = remember(target) { FocusRequester() }
    DisposableEffect(target) {
        onRegisterRecoverFocus { runCatching { firstFocusRequester.requestFocus() }.isSuccess }
        onDispose { onRegisterRecoverFocus(null) }
    }

    val strings = LocalAppStrings.current
    val sp = strings.sidebarPreview
    val (rowTitle, cards) = remember(
        target,
        session,
        savedSessions,
        audioSettings,
        playbackSettings,
        aiSettings,
        detectedCapabilities,
        cacheStats,
        offlineDownloadsCount,
        isSystemControlsSupported,
        voiceSearchSupported,
        strings
    ) {
        when (target) {
            SidebarPreviewTarget.Search -> sp.searchHeader to buildList {
                add(
                    HomePreviewCardData(
                        id = "search-open",
                        title = sp.searchOpenTitle,
                        subtitle = sp.searchOpenSubtitle,
                        badge = sp.searchBadge,
                        icon = Icons.Default.Search,
                        onClick = onOpenSearch
                    )
                )
                if (voiceSearchSupported) {
                    add(
                        HomePreviewCardData(
                            id = "search-voice",
                            title = sp.voiceSearchTitle,
                            subtitle = sp.voiceSearchSubtitle,
                            badge = sp.voiceBadge,
                            icon = Icons.Default.Mic,
                            onClick = onStartVoiceSearch
                        )
                    )
                }
                add(
                    HomePreviewCardData(
                        id = "search-ai",
                        title = sp.aiPlotTitle,
                        subtitle = sp.aiPlotSubtitle,
                        badge = "AI",
                        icon = Icons.Default.AutoAwesome,
                        onClick = onOpenAiAssistant
                    )
                )
            }

            SidebarPreviewTarget.Voice -> sp.voiceHeader to listOf(
                HomePreviewCardData(
                    id = "voice-start",
                    title = sp.voiceStartTitle,
                    subtitle = sp.voiceStartSubtitle,
                    badge = sp.micBadge,
                    icon = Icons.Default.Mic,
                    onClick = onStartVoiceSearch
                ),
                HomePreviewCardData(
                    id = "voice-ex1",
                    title = sp.voiceEx1Title,
                    subtitle = sp.voiceEx1Subtitle,
                    badge = sp.exampleBadge,
                    icon = Icons.Default.SmartDisplay,
                    onClick = onStartVoiceSearch
                ),
                HomePreviewCardData(
                    id = "voice-ex2",
                    title = sp.voiceEx2Title,
                    subtitle = sp.voiceEx2Subtitle,
                    badge = sp.filterBadge,
                    icon = Icons.Default.Search,
                    onClick = onStartVoiceSearch
                )
            )

            SidebarPreviewTarget.AiAssistant -> sp.aiHeader to listOf(
                HomePreviewCardData(
                    id = "ai-open",
                    title = sp.aiOpenTitle,
                    subtitle = sp.aiOpenSubtitle,
                    badge = if (aiSettings.isLlmConfigured()) aiSettings.modelName else sp.localBadge,
                    icon = Icons.Default.AutoAwesome,
                    onClick = onOpenAiAssistant
                ),
                HomePreviewCardData(
                    id = "ai-p1",
                    title = sp.aiSciFiTitle,
                    subtitle = sp.aiSciFiSubtitle,
                    badge = sp.tipBadge,
                    icon = Icons.Default.SmartDisplay,
                    onClick = { onSubmitAiPreset(sp.aiSciFiPrompt) }
                ),
                HomePreviewCardData(
                    id = "ai-p2",
                    title = sp.aiComedyTitle,
                    subtitle = sp.aiComedySubtitle,
                    badge = sp.tipBadge,
                    icon = Icons.Default.Search,
                    onClick = { onSubmitAiPreset(sp.aiComedyPrompt) }
                ),
                HomePreviewCardData(
                    id = "ai-cfg",
                    title = sp.aiCfgTitle,
                    subtitle = AiProviderPreset.fromId(aiSettings.providerPreset).label,
                    badge = sp.settingsBadge,
                    icon = Icons.Default.Settings,
                    onClick = { onOpenSettings(SettingsCategory.AI_VOICE) }
                )
            )

            SidebarPreviewTarget.SwitchUser -> sp.usersHeader to buildList {
                add(
                    HomePreviewCardData(
                        id = "user-active",
                        title = session.username,
                        subtitle = sp.activeProfilePrefix(session.serverName),
                        badge = sp.signedInBadge,
                        icon = Icons.Default.Person,
                        accent = EstuaryColors.Success,
                        onClick = onLogout
                    )
                )
                savedSessions
                    .filterNot { it.userId == session.userId && it.serverUrl == session.serverUrl }
                    .forEach { saved ->
                        add(
                            HomePreviewCardData(
                                id = "user-${saved.userId}-${saved.serverUrl}",
                                title = saved.username,
                                subtitle = saved.serverName,
                                badge = sp.switchBadge,
                                icon = Icons.Default.Person,
                                onClick = { onSwitchSession(saved) }
                            )
                        )
                    }
                add(
                    HomePreviewCardData(
                        id = "user-logout",
                        title = sp.otherAccountTitle,
                        subtitle = sp.otherAccountSubtitle,
                        badge = sp.logoutBadge,
                        icon = Icons.AutoMirrored.Filled.Logout,
                        accent = EstuaryColors.Warning,
                        onClick = onLogout
                    )
                )
            }

            SidebarPreviewTarget.Settings -> sp.settingsHeader to buildList {
                add(
                    HomePreviewCardData(
                        id = "cfg-playback",
                        title = SettingsCategory.PLAYBACK.localizedLabel(strings),
                        subtitle = buildString {
                            append(if (playbackSettings.maxBitrateMbps == 0) "Direct Play" else "Max ${playbackSettings.maxBitrateMbps} Mbps")
                            if (playbackSettings.forceTranscoding) append(" • Transcode")
                            if (playbackSettings.autoPlayNextEpisode) append(" • ${sp.nextEpisodeShort}")
                        },
                        badge = if (playbackSettings.maxBitrateMbps == 0) "DIRECT" else "${playbackSettings.maxBitrateMbps} MBPS",
                        icon = SettingsCategory.PLAYBACK.icon,
                        onClick = { onOpenSettings(SettingsCategory.PLAYBACK) }
                    )
                )
                add(
                    HomePreviewCardData(
                        id = "cfg-audio",
                        title = SettingsCategory.AUDIO.localizedLabel(strings),
                        subtitle = if (audioSettings.passthroughEnabled) {
                            "Passthrough • ${detectedCapabilities.outputDeviceName}"
                        } else {
                            sp.pcmDecodingDevice(detectedCapabilities.outputDeviceName)
                        },
                        badge = if (audioSettings.passthroughEnabled) "PASSTHROUGH" else "PCM",
                        icon = SettingsCategory.AUDIO.icon,
                        accent = if (audioSettings.passthroughEnabled) EstuaryColors.AccentBright else EstuaryColors.TextSecondary,
                        onClick = { onOpenSettings(SettingsCategory.AUDIO) }
                    )
                )
                add(
                    HomePreviewCardData(
                        id = "cfg-subtitles",
                        title = SettingsCategory.SUBTITLES.localizedLabel(strings),
                        subtitle = sp.audioSubSummary(playbackSettings.preferredAudioLanguage.uppercase(), playbackSettings.preferredSubtitleLanguage.uppercase()),
                        badge = "${(playbackSettings.subtitleFontScale * 100).toInt()} %",
                        icon = SettingsCategory.SUBTITLES.icon,
                        onClick = { onOpenSettings(SettingsCategory.SUBTITLES) }
                    )
                )
                add(
                    HomePreviewCardData(
                        id = "cfg-display",
                        title = SettingsCategory.DISPLAY.localizedLabel(strings),
                        subtitle = SettingsCategory.DISPLAY.localizedSubtitle(strings),
                        icon = SettingsCategory.DISPLAY.icon,
                        onClick = { onOpenSettings(SettingsCategory.DISPLAY) }
                    )
                )
                add(
                    HomePreviewCardData(
                        id = "cfg-screensaver",
                        title = SettingsCategory.SCREENSAVER.localizedLabel(strings),
                        subtitle = if (playbackSettings.screensaverEnabled) {
                            val theme = ScreensaverTheme.fromId(playbackSettings.screensaverTheme)
                            val themeLabel = when (theme) {
                                ScreensaverTheme.FANART_FADE -> strings.model.saverFanartLabel
                                ScreensaverTheme.BLACK -> strings.model.saverBlackLabel
                                ScreensaverTheme.DIM -> strings.model.saverDimLabel
                                ScreensaverTheme.CLOCK_ONLY -> strings.model.saverClockLabel
                            }
                            "$themeLabel • ${playbackSettings.screensaverTimeoutMinutes} min"
                        } else {
                            sp.screensaverOff
                        },
                        badge = if (playbackSettings.screensaverEnabled) sp.saverOnBadge else sp.offBadge,
                        icon = SettingsCategory.SCREENSAVER.icon,
                        accent = if (playbackSettings.screensaverEnabled) EstuaryColors.AccentBright else EstuaryColors.TextSecondary,
                        onClick = { onOpenSettings(SettingsCategory.SCREENSAVER) }
                    )
                )
                add(
                    HomePreviewCardData(
                        id = "cfg-weather",
                        title = SettingsCategory.WEATHER.localizedLabel(strings),
                        subtitle = playbackSettings.weatherCity.ifBlank { SettingsCategory.WEATHER.localizedSubtitle(strings) },
                        badge = if (playbackSettings.weatherEnabled) sp.onBadge else sp.offBadge,
                        icon = SettingsCategory.WEATHER.icon,
                        onClick = { onOpenSettings(SettingsCategory.WEATHER) }
                    )
                )
                if (cz.sferaplay.system.TvAppsLauncher.state.value.isSupported) {
                    add(
                        HomePreviewCardData(
                            id = "cfg-launcher",
                            title = SettingsCategory.LAUNCHER.localizedLabel(strings),
                            subtitle = SettingsCategory.LAUNCHER.localizedSubtitle(strings),
                            icon = SettingsCategory.LAUNCHER.icon,
                            onClick = { onOpenSettings(SettingsCategory.LAUNCHER) }
                        )
                    )
                }
                if (cz.sferaplay.system.RemoteKeyMapper.state.value.isSupported) {
                    add(
                        HomePreviewCardData(
                            id = "cfg-remote",
                            title = SettingsCategory.REMOTE.localizedLabel(strings),
                            subtitle = SettingsCategory.REMOTE.localizedSubtitle(strings),
                            badge = if (playbackSettings.remoteRemappingEnabled) sp.onBadge else sp.offBadge,
                            icon = SettingsCategory.REMOTE.icon,
                            onClick = { onOpenSettings(SettingsCategory.REMOTE) }
                        )
                    )
                }
                add(
                    HomePreviewCardData(
                        id = "cfg-ai",
                        title = SettingsCategory.AI_VOICE.localizedLabel(strings),
                        subtitle = if (aiSettings.isLlmConfigured()) {
                            "${AiProviderPreset.fromId(aiSettings.providerPreset).label} • ${aiSettings.modelName}"
                        } else {
                            sp.localPlotSearch
                        },
                        badge = if (aiSettings.enabled) sp.onBadge else sp.offBadge,
                        icon = SettingsCategory.AI_VOICE.icon,
                        onClick = { onOpenSettings(SettingsCategory.AI_VOICE) }
                    )
                )
                add(
                    HomePreviewCardData(
                        id = "cfg-server",
                        title = SettingsCategory.SERVER.localizedLabel(strings),
                        subtitle = "${session.serverName} • ${session.username}",
                        badge = if (session.isUsingRemoteUrl) sp.remoteBadge else "LAN",
                        icon = SettingsCategory.SERVER.icon,
                        onClick = { onOpenSettings(SettingsCategory.SERVER) }
                    )
                )
                add(
                    HomePreviewCardData(
                        id = "cfg-offline",
                        title = SettingsCategory.OFFLINE.localizedLabel(strings),
                        subtitle = sp.offlineCacheSummary(offlineDownloadsCount, cacheStats.fileCount, "${((cacheStats.totalBytes / (1024.0 * 1024.0)) * 10).toInt() / 10.0}"),
                        badge = "CACHE",
                        icon = SettingsCategory.OFFLINE.icon,
                        onClick = { onOpenSettings(SettingsCategory.OFFLINE) }
                    )
                )
                add(
                    HomePreviewCardData(
                        id = "cfg-security",
                        title = SettingsCategory.SECURITY.localizedLabel(strings),
                        subtitle = if (playbackSettings.parentalPin.isNotBlank()) {
                            sp.pinActive
                        } else {
                            sp.pinNotSet
                        },
                        badge = if (playbackSettings.parentalPin.isNotBlank()) "PIN ON" else sp.pinOpenBadge,
                        icon = SettingsCategory.SECURITY.icon,
                        accent = if (playbackSettings.parentalPin.isNotBlank()) EstuaryColors.Success else EstuaryColors.TextSecondary,
                        onClick = { onOpenSettings(SettingsCategory.SECURITY) }
                    )
                )
                if (isSystemControlsSupported) {
                    add(
                        HomePreviewCardData(
                            id = "cfg-system",
                            title = SettingsCategory.SYSTEM.localizedLabel(strings),
                            subtitle = SettingsCategory.SYSTEM.localizedSubtitle(strings),
                            badge = sp.systemBadge,
                            icon = SettingsCategory.SYSTEM.icon,
                            onClick = { onOpenSettings(SettingsCategory.SYSTEM) }
                        )
                    )
                }
            }

            SidebarPreviewTarget.Weather -> strings.weather.title to listOf(
                HomePreviewCardData(
                    id = "weather-open",
                    title = strings.weather.settingsOpenForecast,
                    subtitle = playbackSettings.weatherCity.ifBlank { strings.weather.autoLocation },
                    badge = "14D",
                    icon = Icons.Rounded.WbSunny,
                    accent = Color(0xFFFFD54F),
                    onClick = onOpenWeather
                )
            )

            SidebarPreviewTarget.FileManager -> "Správce souborů" to listOf(
                HomePreviewCardData(
                    id = "fm-open",
                    title = "Otevřít Správce souborů",
                    subtitle = "Dvoupanelový průzkumník • Local, USB, SD, Offline Emby",
                    badge = "DUAL-PANE",
                    icon = Icons.Default.FolderOpen,
                    accent = EstuaryColors.AccentBright,
                    onClick = onOpenFileManager
                ),
                HomePreviewCardData(
                    id = "fm-qr",
                    title = "QR přenos z mobilu",
                    subtitle = "Odeslat nebo stáhnout soubory přes lokální Wi-Fi",
                    badge = "WI-FI",
                    icon = Icons.Default.QrCode2,
                    accent = Color(0xFF81C784),
                    onClick = onOpenFileManager
                ),
                HomePreviewCardData(
                    id = "fm-smb",
                    title = "SMB / NAS sdílení",
                    subtitle = if (playbackSettings.smbShares.isEmpty()) {
                        "Žádné sdílení nepřidáno"
                    } else {
                        "Uloženo sdílení: ${playbackSettings.smbShares.size}"
                    },
                    badge = "SMB",
                    icon = Icons.Default.Lan,
                    accent = Color(0xFFFFB74D),
                    onClick = onOpenFileManager
                )
            )

            else -> "" to emptyList()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompactHeight = maxHeight < 500.dp
        val tileWidth: Dp = when {
            isCompactWidth -> 188.dp
            isCompactHeight -> 196.dp
            else -> 244.dp
        }
        val mediaTileWidth: Dp = when {
            isCompactWidth -> 176.dp
            isCompactHeight -> 182.dp
            else -> 228.dp
        }

        val previewListState = rememberLazyListState()
        LazyColumn(
            state = previewListState,
            contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(if (isCompactWidth || isCompactHeight) 14.dp else 22.dp),
            modifier = Modifier.fillMaxSize().mouseVerticalScroll(previewListState)
        ) {
            item(key = "preview-actions-${target}") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = rowTitle,
                        color = Color.White,
                        fontSize = if (isCompactWidth || isCompactHeight) 15.sp else 19.sp,
                        fontWeight = FontWeight.Normal,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )

                    val actionsRowState = rememberLazyListState()
                    HorizontalScrollRowContainer(
                        state = actionsRowState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .revealTopOnFocus(previewListState, consumeUpWhileScrolled = false)
                    ) {
                        LazyRow(
                            state = actionsRowState,
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            itemsIndexed(cards, key = { _, c -> c.id }) { idx, card ->
                                HomePreviewActionTile(
                                    card = card,
                                    tileWidth = tileWidth,
                                    modifier = Modifier
                                        .then(if (idx == 0) Modifier.focusRequester(firstFocusRequester) else Modifier)
                                        .onPreviewKeyEvent { ev ->
                                            if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft && idx == 0) {
                                                onExitLeftToSidebar()
                                                true
                                            } else {
                                                false
                                            }
                                        }
                                )
                            }
                        }
                    }
                }
            }

            if (suggestedItems.isNotEmpty() && (target == SidebarPreviewTarget.Search || target == SidebarPreviewTarget.AiAssistant)) {
                item(key = "preview-media-${target}") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (target == SidebarPreviewTarget.AiAssistant) sp.recommendedRecent else sp.recentlyAddedServer,
                            color = Color.White,
                            fontSize = if (isCompactWidth || isCompactHeight) 15.sp else 19.sp,
                            fontWeight = FontWeight.Normal,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                        val suggestedRowState = rememberLazyListState()
                        HorizontalScrollRowContainer(
                            state = suggestedRowState,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            LazyRow(
                                state = suggestedRowState,
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                itemsIndexed(suggestedItems.take(12), key = { _, item -> "preview-${target}-${item.id}" }) { idx, item ->
                                    val imageUrl = remember(session.serverUrl, session.userId, item.id) {
                                        apiClient.thumbOrPrimaryUrl(session, item, maxWidth = 420)
                                    }
                                    KodiHomeTile(
                                        item = item,
                                        imageUrl = imageUrl,
                                        tileWidth = mediaTileWidth,
                                        onClick = { onItemClick(item) },
                                        onContextMenu = { onItemContextMenu(item) },
                                        onFocus = { onItemFocus(item) },
                                        modifier = Modifier.onPreviewKeyEvent { ev ->
                                            if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft && idx == 0) {
                                                onExitLeftToSidebar()
                                                true
                                            } else {
                                                false
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomePreviewActionTile(
    card: HomePreviewCardData,
    tileWidth: Dp,
    modifier: Modifier = Modifier
) {
    var hasFocus by remember { mutableStateOf(false) }
    val cardShape = EstuaryShapes.Card
    val footerBrush = if (hasFocus) {
        Brush.horizontalGradient(
            listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
        )
    } else {
        Brush.verticalGradient(
            listOf(Color(0xE0071C30), Color(0xEE041322))
        )
    }
    val borderBrush = if (hasFocus) {
        Brush.verticalGradient(
            listOf(Color(0xCC6CE4FF), EstuaryColors.AccentBright)
        )
    } else {
        Brush.verticalGradient(
            listOf(EstuaryColors.SurfaceTopHighlight, Color(0x14FFFFFF))
        )
    }
    val borderWidth = if (hasFocus) 2.dp else 1.dp

    Column(
        modifier = modifier
            .width(tileWidth)
            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
            .graphicsLayer {
                val scale = if (hasFocus) 1.035f else 1f
                scaleX = scale
                scaleY = scale
                shadowElevation = if (hasFocus) 14.dp.toPx() else 4.dp.toPx()
                shape = cardShape
                clip = true
            }
            .background(EstuaryColors.CardBackgroundBottom, cardShape)
            .border(borderWidth, borderBrush, cardShape)
            .clickable(onClick = card.onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(
                    Brush.verticalGradient(
                        listOf(EstuaryColors.CardBackgroundTop, EstuaryColors.SurfaceSolid)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = card.icon,
                contentDescription = null,
                tint = if (hasFocus) Color.White else card.accent,
                modifier = Modifier.size(46.dp)
            )
            if (!card.badge.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .background(Color(0xCC04121F), EstuaryShapes.Badge)
                        .border(1.dp, Color(0x48FFFFFF), EstuaryShapes.Badge)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = card.badge,
                        color = if (hasFocus) Color.White else card.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(footerBrush)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = card.title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = card.subtitle,
                color = if (hasFocus) Color.White else EstuaryColors.TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
