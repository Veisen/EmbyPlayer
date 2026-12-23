package cz.embyplayer.ui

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
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartDisplay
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
import cz.embyplayer.emby.EmbyApiClient
import cz.embyplayer.model.AiAssistantSettings
import cz.embyplayer.model.AiProviderPreset
import cz.embyplayer.model.AudioPassthroughSettings
import cz.embyplayer.model.DetectedAudioCapabilities
import cz.embyplayer.model.EmbyItem
import cz.embyplayer.model.PlaybackSettings
import cz.embyplayer.model.ScreensaverTheme
import cz.embyplayer.model.ServerSession
import cz.embyplayer.storage.CacheStats

sealed interface SidebarPreviewTarget {
    data object Home : SidebarPreviewTarget
    data object Favorites : SidebarPreviewTarget
    data class Library(val libraryId: String, val title: String, val collectionType: String?) : SidebarPreviewTarget
    data object Search : SidebarPreviewTarget
    data object Voice : SidebarPreviewTarget
    data object AiAssistant : SidebarPreviewTarget
    data object SwitchUser : SidebarPreviewTarget
    data object Settings : SidebarPreviewTarget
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
        voiceSearchSupported
    ) {
        when (target) {
            SidebarPreviewTarget.Search -> "Vyhledávání v knihovně" to buildList {
                add(
                    HomePreviewCardData(
                        id = "search-open",
                        title = "Otevřít vyhledávání",
                        subtitle = "Najdi filmy, seriály, epizody a hudbu podle názvu",
                        badge = "HLEDAT",
                        icon = Icons.Default.Search,
                        onClick = onOpenSearch
                    )
                )
                if (voiceSearchSupported) {
                    add(
                        HomePreviewCardData(
                            id = "search-voice",
                            title = "Hlasové vyhledávání",
                            subtitle = "Řekni název filmu nebo příkaz česky",
                            badge = "HLAS",
                            icon = Icons.Default.Mic,
                            onClick = onStartVoiceSearch
                        )
                    )
                }
                add(
                    HomePreviewCardData(
                        id = "search-ai",
                        title = "Hledat podle děje (AI)",
                        subtitle = "Popiš děj, téma nebo náladu vlastními slovy",
                        badge = "AI",
                        icon = Icons.Default.AutoAwesome,
                        onClick = onOpenAiAssistant
                    )
                )
            }

            SidebarPreviewTarget.Voice -> "Hlasové ovládání" to listOf(
                HomePreviewCardData(
                    id = "voice-start",
                    title = "Spustit hlasový příkaz",
                    subtitle = "Klepni nebo stiskni OK a řekni příkaz",
                    badge = "MIKROFON",
                    icon = Icons.Default.Mic,
                    onClick = onStartVoiceSearch
                ),
                HomePreviewCardData(
                    id = "voice-ex1",
                    title = "„Pusť Matrix“",
                    subtitle = "Okamžitě najde a spustí film nebo seriál",
                    badge = "PŘÍKLAD",
                    icon = Icons.Default.SmartDisplay,
                    onClick = onStartVoiceSearch
                ),
                HomePreviewCardData(
                    id = "voice-ex2",
                    title = "„Najdi neshlédnuté filmy“",
                    subtitle = "Otevře knihovnu a použije požadovaný filtr",
                    badge = "FILTR",
                    icon = Icons.Default.Search,
                    onClick = onStartVoiceSearch
                )
            )

            SidebarPreviewTarget.AiAssistant -> "AI Asistent & Doporučení" to listOf(
                HomePreviewCardData(
                    id = "ai-open",
                    title = "Otevřít AI Asistenta",
                    subtitle = "Interaktivní vyhledávání podle děje i nálady",
                    badge = if (aiSettings.isLlmConfigured()) aiSettings.modelName else "LOKÁLNÍ",
                    icon = Icons.Default.AutoAwesome,
                    onClick = onOpenAiAssistant
                ),
                HomePreviewCardData(
                    id = "ai-p1",
                    title = "Večerní sci-fi nebo thriller",
                    subtitle = "Doporučí nejlepší tituly z tvého serveru",
                    badge = "TIP",
                    icon = Icons.Default.SmartDisplay,
                    onClick = { onSubmitAiPreset("Doporuč dobrý večerní sci-fi nebo thriller z mé knihovny") }
                ),
                HomePreviewCardData(
                    id = "ai-p2",
                    title = "Neshlédnuté komedie",
                    subtitle = "Rychlý výběr filmů, které jsi ještě neviděl",
                    badge = "TIP",
                    icon = Icons.Default.Search,
                    onClick = { onSubmitAiPreset("Jaké mám v knihovně dobré neshlédnuté komedie?") }
                ),
                HomePreviewCardData(
                    id = "ai-cfg",
                    title = "Nastavení AI modelu",
                    subtitle = AiProviderPreset.fromId(aiSettings.providerPreset).label,
                    badge = "NASTAVENÍ",
                    icon = Icons.Default.Settings,
                    onClick = { onOpenSettings(SettingsCategory.AI_VOICE) }
                )
            )

            SidebarPreviewTarget.SwitchUser -> "Uživatelé a server" to buildList {
                add(
                    HomePreviewCardData(
                        id = "user-active",
                        title = session.username,
                        subtitle = "Aktivní profil • ${session.serverName}",
                        badge = "PŘIHLÁŠEN",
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
                                badge = "PŘEPNOUT",
                                icon = Icons.Default.Person,
                                onClick = { onSwitchSession(saved) }
                            )
                        )
                    }
                add(
                    HomePreviewCardData(
                        id = "user-logout",
                        title = "Přihlásit jiný účet",
                        subtitle = "Odhlásí aktuální relaci a otevře výběr serveru",
                        badge = "ODHLÁSIT",
                        icon = Icons.AutoMirrored.Filled.Logout,
                        accent = EstuaryColors.Warning,
                        onClick = onLogout
                    )
                )
            }

            SidebarPreviewTarget.Settings -> "Nastavení systému a přehrávání" to buildList {
                add(
                    HomePreviewCardData(
                        id = "cfg-playback",
                        title = SettingsCategory.PLAYBACK.label,
                        subtitle = buildString {
                            append(if (playbackSettings.maxBitrateMbps == 0) "Direct Play" else "Max ${playbackSettings.maxBitrateMbps} Mbps")
                            if (playbackSettings.forceTranscoding) append(" • Transcode")
                            if (playbackSettings.autoPlayNextEpisode) append(" • Další díl")
                        },
                        badge = if (playbackSettings.maxBitrateMbps == 0) "DIRECT" else "${playbackSettings.maxBitrateMbps} MBPS",
                        icon = SettingsCategory.PLAYBACK.icon,
                        onClick = { onOpenSettings(SettingsCategory.PLAYBACK) }
                    )
                )
                add(
                    HomePreviewCardData(
                        id = "cfg-audio",
                        title = SettingsCategory.AUDIO.label,
                        subtitle = if (audioSettings.passthroughEnabled) {
                            "Passthrough • ${detectedCapabilities.outputDeviceName}"
                        } else {
                            "PCM dekódování • ${detectedCapabilities.outputDeviceName}"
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
                        title = SettingsCategory.SUBTITLES.label,
                        subtitle = "Zvuk: ${playbackSettings.preferredAudioLanguage.uppercase()} • Titulky: ${playbackSettings.preferredSubtitleLanguage.uppercase()}",
                        badge = "${(playbackSettings.subtitleFontScale * 100).toInt()} %",
                        icon = SettingsCategory.SUBTITLES.icon,
                        onClick = { onOpenSettings(SettingsCategory.SUBTITLES) }
                    )
                )
                add(
                    HomePreviewCardData(
                        id = "cfg-display",
                        title = SettingsCategory.DISPLAY.label,
                        subtitle = if (playbackSettings.screensaverEnabled) {
                            val theme = ScreensaverTheme.fromId(playbackSettings.screensaverTheme)
                            "${theme.label} • ${playbackSettings.screensaverTimeoutMinutes} min"
                        } else {
                            "Spořič obrazovky vypnut"
                        },
                        badge = if (playbackSettings.screensaverEnabled) "SPOŘIČ ON" else "VYPNUTO",
                        icon = SettingsCategory.DISPLAY.icon,
                        accent = if (playbackSettings.screensaverEnabled) EstuaryColors.AccentBright else EstuaryColors.TextSecondary,
                        onClick = { onOpenSettings(SettingsCategory.DISPLAY) }
                    )
                )
                add(
                    HomePreviewCardData(
                        id = "cfg-ai",
                        title = SettingsCategory.AI_VOICE.label,
                        subtitle = if (aiSettings.isLlmConfigured()) {
                            "${AiProviderPreset.fromId(aiSettings.providerPreset).label} • ${aiSettings.modelName}"
                        } else {
                            "Lokální vyhledávání v dějích"
                        },
                        badge = if (aiSettings.enabled) "ZAPNUTO" else "VYPNUTO",
                        icon = SettingsCategory.AI_VOICE.icon,
                        onClick = { onOpenSettings(SettingsCategory.AI_VOICE) }
                    )
                )
                add(
                    HomePreviewCardData(
                        id = "cfg-server",
                        title = SettingsCategory.SERVER.label,
                        subtitle = "${session.serverName} • ${session.username}",
                        badge = if (session.isUsingRemoteUrl) "VZDÁLENĚ" else "LAN",
                        icon = SettingsCategory.SERVER.icon,
                        onClick = { onOpenSettings(SettingsCategory.SERVER) }
                    )
                )
                add(
                    HomePreviewCardData(
                        id = "cfg-offline",
                        title = SettingsCategory.OFFLINE.label,
                        subtitle = "$offlineDownloadsCount staženo • ${cacheStats.fileCount} v cache (${((cacheStats.totalBytes / (1024.0 * 1024.0)) * 10).toInt() / 10.0} MB)",
                        badge = "CACHE",
                        icon = SettingsCategory.OFFLINE.icon,
                        onClick = { onOpenSettings(SettingsCategory.OFFLINE) }
                    )
                )
                add(
                    HomePreviewCardData(
                        id = "cfg-security",
                        title = SettingsCategory.SECURITY.label,
                        subtitle = if (playbackSettings.parentalPin.isNotBlank()) {
                            "Rodičovský zámek (PIN) je aktivní"
                        } else {
                            "PIN není nastaven"
                        },
                        badge = if (playbackSettings.parentalPin.isNotBlank()) "PIN ON" else "VOLNÉ",
                        icon = SettingsCategory.SECURITY.icon,
                        accent = if (playbackSettings.parentalPin.isNotBlank()) EstuaryColors.Success else EstuaryColors.TextSecondary,
                        onClick = { onOpenSettings(SettingsCategory.SECURITY) }
                    )
                )
                if (isSystemControlsSupported) {
                    add(
                        HomePreviewCardData(
                            id = "cfg-system",
                            title = SettingsCategory.SYSTEM.label,
                            subtitle = SettingsCategory.SYSTEM.subtitle,
                            badge = "SYSTÉM",
                            icon = SettingsCategory.SYSTEM.icon,
                            onClick = { onOpenSettings(SettingsCategory.SYSTEM) }
                        )
                    )
                }
            }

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
                            text = if (target == SidebarPreviewTarget.AiAssistant) "Doporučené / Nedávné položky" else "Nedávno přidané na serveru",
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
