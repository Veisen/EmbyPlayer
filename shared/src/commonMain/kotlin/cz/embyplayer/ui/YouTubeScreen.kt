package cz.embyplayer.ui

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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import cz.embyplayer.i18n.LocalAppStrings
import cz.embyplayer.youtube.YouTubeAuthState
import cz.embyplayer.youtube.YouTubeChannelItem
import cz.embyplayer.youtube.YouTubeComment
import cz.embyplayer.youtube.YouTubeController
import cz.embyplayer.youtube.YouTubeDeviceCodeInfo
import cz.embyplayer.youtube.YouTubeDislikeInfo
import cz.embyplayer.youtube.YouTubeLanSetupHandle
import cz.embyplayer.youtube.YouTubePlaylistItem
import cz.embyplayer.youtube.YouTubeQualityOption
import cz.embyplayer.youtube.YouTubeSponsorSegment
import cz.embyplayer.youtube.YouTubeStreamInfo
import cz.embyplayer.youtube.YouTubeTab
import cz.embyplayer.youtube.YouTubeTrendingCategory
import cz.embyplayer.youtube.YouTubeUiState
import cz.embyplayer.youtube.YouTubeVideoItem
import cz.embyplayer.youtube.canPickOAuthJsonFile
import cz.embyplayer.youtube.formatYouTubeCount
import cz.embyplayer.youtube.formatYouTubeDuration
import cz.embyplayer.youtube.formatYouTubeViews
import cz.embyplayer.youtube.pickOAuthJsonFile
import cz.embyplayer.youtube.startYouTubeOAuthLanServer

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YouTubeScreen(
    state: YouTubeUiState,
    controller: YouTubeController,
    voiceSearchSupported: Boolean = false,
    isVoiceListening: Boolean = false,
    onVoiceSearch: (() -> Unit)? = null,
    onExitLeftToSidebar: () -> Unit = {},
    onRegisterRecoverFocus: ((() -> Boolean)?) -> Unit = {}
) {
    val firstFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        controller.ensureLoaded()
    }

    DisposableEffect(Unit) {
        onRegisterRecoverFocus { runCatching { firstFocusRequester.requestFocus() }.isSuccess }
        onDispose { onRegisterRecoverFocus(null) }
    }

    val filterShorts: (List<YouTubeVideoItem>) -> List<YouTubeVideoItem> = remember(state.localState.hideShorts) {
        { items -> if (state.localState.hideShorts) items.filterNot { it.isShort } else items }
    }

    val yt = LocalAppStrings.current.youtube
    val common = LocalAppStrings.current.common
    var showSettingsDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val inSubView = state.selectedChannel != null || state.selectedPlaylist != null

        // Single clean primary top bar: Brand + Tabs (or Back + Title) | Settings | Account | Refresh
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (inSubView) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    EstuaryBackButton(
                        onClick = {
                            if (state.selectedPlaylist != null) controller.closePlaylist()
                            else controller.closeChannel()
                        },
                        contentDescription = if (state.selectedPlaylist != null) yt.backFromPlaylist else yt.backFromChannel,
                        onExitLeft = onExitLeftToSidebar
                    )
                    Text(
                        text = state.selectedChannel?.name ?: state.selectedPlaylist?.title.orEmpty(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = EstuaryColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Text(
                    text = "YouTube",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = EstuaryColors.TextPrimary
                )
                val topTabsScrollState = rememberScrollState()
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .mouseHorizontalScroll(topTabsScrollState)
                        .horizontalScroll(topTabsScrollState),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    YouTubeTab.entries.forEachIndexed { idx, tab ->
                        val selected = state.activeTab == tab
                        var tabFocused by remember { mutableStateOf(false) }
                        val shape = RoundedCornerShape(8.dp)
                        Box(
                            modifier = Modifier
                                .then(if (idx == 0) Modifier.focusRequester(firstFocusRequester) else Modifier)
                                .onFocusChanged { tabFocused = it.isFocused || it.hasFocus }
                                .zIndex(if (tabFocused) 2f else 0f)
                                .onKeyEvent { ev ->
                                    if (idx == 0 && ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft) {
                                        onExitLeftToSidebar()
                                        true
                                    } else false
                                }
                                .graphicsLayer {
                                    val s = if (tabFocused) 1.05f else 1f
                                    scaleX = s
                                    scaleY = s
                                }
                                .height(34.dp)
                                .background(
                                    color = when {
                                        selected -> EstuaryColors.Accent
                                        tabFocused -> EstuaryColors.Accent.copy(alpha = 0.25f)
                                        else -> EstuaryColors.SurfaceElevated.copy(alpha = 0.7f)
                                    },
                                    shape = shape
                                )
                                .border(
                                    width = if (tabFocused) 2.5.dp else 1.dp,
                                    color = when {
                                        tabFocused -> EstuaryColors.AccentBright
                                        selected -> EstuaryColors.AccentBright.copy(alpha = 0.6f)
                                        else -> EstuaryColors.BorderSubtle
                                    },
                                    shape = shape
                                )
                                .clickable { controller.selectTab(tab) }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val tabLabel = when (tab) {
                                YouTubeTab.TRENDING -> yt.tabTrending
                                YouTubeTab.SUBSCRIPTIONS -> yt.tabSubscriptions
                                YouTubeTab.LIBRARY -> yt.tabLibrary
                                YouTubeTab.HISTORY -> yt.tabHistory
                                YouTubeTab.SEARCH -> yt.tabSearch
                            }
                            Text(
                                text = tabLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected || tabFocused) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected || tabFocused) Color.White else EstuaryColors.TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Right utility controls (all identical 34.dp height, zero IconButton overlap)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(end = 2.dp)
            ) {
                val pillShape = RoundedCornerShape(8.dp)
                var settingsFocused by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .onFocusChanged { settingsFocused = it.isFocused || it.hasFocus }
                        .zIndex(if (settingsFocused) 2f else 0f)
                        .graphicsLayer {
                            val s = if (settingsFocused) 1.05f else 1f
                            scaleX = s
                            scaleY = s
                        }
                        .background(
                            if (settingsFocused) EstuaryColors.Accent.copy(alpha = 0.25f) else EstuaryColors.SurfaceElevated.copy(alpha = 0.8f),
                            pillShape
                        )
                        .border(
                            width = if (settingsFocused) 2.5.dp else 1.dp,
                            color = if (settingsFocused) EstuaryColors.AccentBright else EstuaryColors.BorderSubtle,
                            shape = pillShape
                        )
                        .clickable { showSettingsDialog = true }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = yt.settingsDesc,
                        tint = if (settingsFocused) Color.White else EstuaryColors.AccentBright,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${state.localState.maxQualityHeight}p",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (settingsFocused) Color.White else EstuaryColors.TextPrimary,
                        maxLines = 1
                    )
                }

                val auth = state.localState.auth
                var authFocused by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .widthIn(max = 150.dp)
                        .onFocusChanged { authFocused = it.isFocused || it.hasFocus }
                        .zIndex(if (authFocused) 2f else 0f)
                        .graphicsLayer {
                            val s = if (authFocused) 1.05f else 1f
                            scaleX = s
                            scaleY = s
                        }
                        .background(
                            when {
                                authFocused -> EstuaryColors.Accent.copy(alpha = 0.3f)
                                auth.isSignedIn -> EstuaryColors.Accent.copy(alpha = 0.18f)
                                else -> EstuaryColors.SurfaceElevated.copy(alpha = 0.8f)
                            },
                            pillShape
                        )
                        .border(
                            width = if (authFocused) 2.5.dp else 1.dp,
                            color = if (authFocused) EstuaryColors.AccentBright else EstuaryColors.BorderSubtle,
                            shape = pillShape
                        )
                        .clickable { controller.openAuthDialog() }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (auth.isSignedIn && auth.accountAvatarUrl.isNotBlank()) {
                        AsyncImage(
                            model = auth.accountAvatarUrl,
                            contentDescription = auth.accountName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(18.dp).clip(CircleShape)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = null,
                            tint = if (auth.isSignedIn || authFocused) EstuaryColors.AccentBright else EstuaryColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = if (auth.isSignedIn) auth.accountName.ifBlank { "Google" } else "Google",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (authFocused) Color.White else if (auth.isSignedIn) EstuaryColors.AccentBright else EstuaryColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                var refreshFocused by remember { mutableStateOf(false) }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .onFocusChanged { refreshFocused = it.isFocused || it.hasFocus }
                        .zIndex(if (refreshFocused) 2f else 0f)
                        .graphicsLayer {
                            val s = if (refreshFocused) 1.05f else 1f
                            scaleX = s
                            scaleY = s
                        }
                        .background(
                            if (refreshFocused) EstuaryColors.Accent.copy(alpha = 0.25f) else EstuaryColors.SurfaceElevated.copy(alpha = 0.8f),
                            pillShape
                        )
                        .border(
                            width = if (refreshFocused) 2.5.dp else 1.dp,
                            color = if (refreshFocused) EstuaryColors.AccentBright else EstuaryColors.BorderSubtle,
                            shape = pillShape
                        )
                        .clickable {
                            when {
                                state.selectedPlaylist != null -> controller.openPlaylist(state.selectedPlaylist)
                                state.selectedChannel != null -> controller.openChannel(state.selectedChannel.url)
                                state.activeTab == YouTubeTab.SEARCH && state.searchQuery.isNotBlank() -> controller.search(state.searchQuery)
                                state.activeTab == YouTubeTab.SUBSCRIPTIONS || state.activeTab == YouTubeTab.LIBRARY -> {
                                    if (state.localState.auth.isSignedIn) controller.syncGoogleAccount()
                                    else controller.openAuthDialog()
                                }
                                else -> controller.loadTrending(force = true)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = common.refresh,
                        tint = if (refreshFocused) Color.White else EstuaryColors.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Contextual sub-bar (only for active tab)
        if (!inSubView && state.activeTab == YouTubeTab.TRENDING) {
            val chipsScrollState = rememberScrollState()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .mouseHorizontalScroll(chipsScrollState)
                    .horizontalScroll(chipsScrollState),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                YouTubeTrendingCategory.entries.forEach { cat ->
                    val isSelected = state.trendingCategory == cat
                    var chipFocused by remember { mutableStateOf(false) }
                    val shape = RoundedCornerShape(16.dp)
                    Box(
                        modifier = Modifier
                            .onFocusChanged { chipFocused = it.isFocused || it.hasFocus }
                            .zIndex(if (chipFocused) 2f else 0f)
                            .graphicsLayer {
                                val s = if (chipFocused) 1.06f else 1f
                                scaleX = s
                                scaleY = s
                            }
                            .background(
                                color = when {
                                    isSelected -> EstuaryColors.Accent.copy(alpha = 0.9f)
                                    chipFocused -> EstuaryColors.Accent.copy(alpha = 0.25f)
                                    else -> Color.Transparent
                                },
                                shape = shape
                            )
                            .border(
                                width = if (chipFocused) 2.5.dp else 1.dp,
                                color = when {
                                    chipFocused -> EstuaryColors.AccentBright
                                    isSelected -> EstuaryColors.AccentBright.copy(alpha = 0.7f)
                                    else -> EstuaryColors.BorderSubtle
                                },
                                shape = shape
                            )
                            .clickable { controller.selectTrendingCategory(cat) }
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        val catLabel = when (cat) {
                            YouTubeTrendingCategory.ALL -> yt.catAll
                            YouTubeTrendingCategory.GAMING -> yt.catGaming
                            YouTubeTrendingCategory.PODCASTS -> yt.catPodcasts
                            YouTubeTrendingCategory.LIVE -> yt.catLive
                            YouTubeTrendingCategory.MUSIC -> yt.catMusic
                            YouTubeTrendingCategory.MOVIES -> yt.catMovies
                        }
                        Text(
                            text = catLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected || chipFocused) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected || chipFocused) Color.White else EstuaryColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Search input row
        if (!inSubView && state.activeTab == YouTubeTab.SEARCH) {
            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = EstuaryColors.AccentBright,
                unfocusedBorderColor = EstuaryColors.BorderSubtle,
                focusedTextColor = EstuaryColors.TextPrimary,
                unfocusedTextColor = EstuaryColors.TextPrimary,
                focusedLabelColor = EstuaryColors.AccentBright,
                unfocusedLabelColor = EstuaryColors.TextSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EstuaryTextInput(
                    value = state.searchQuery,
                    onValueChange = { controller.updateSearchQuery(it) },
                    label = yt.searchLabel,
                    placeholder = yt.searchPlaceholder,
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
                EstuaryActionButton(
                    text = common.search,
                    isPrimary = true,
                    onClick = { controller.search() },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
                )
                if (voiceSearchSupported && onVoiceSearch != null) {
                    IconButton(
                        onClick = onVoiceSearch,
                        modifier = Modifier
                            .size(44.dp)
                            .background(
                                if (isVoiceListening) EstuaryColors.Accent else EstuaryColors.SurfaceElevated,
                                EstuaryShapes.Button
                            )
                            .estuaryFocusBorder(shape = EstuaryShapes.Button, scaleOnFocus = 1.06f)
                    ) {
                        if (isVoiceListening) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Icon(Icons.Default.Mic, contentDescription = yt.voiceDesc, tint = EstuaryColors.AccentBright)
                        }
                    }
                }
            }
        }

        if (state.isLoading || state.isResolvingVideo || state.isSyncingAccount) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = EstuaryColors.AccentBright,
                trackColor = EstuaryColors.SurfaceElevated
            )
        }

        if (!state.errorMessage.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(EstuaryColors.Error.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = EstuaryColors.Error,
                    modifier = Modifier.weight(1f)
                )
                EstuaryActionButton(text = "OK", isPrimary = false, onClick = { controller.dismissError() })
            }
        }

        // Channel header card
        state.selectedChannel?.let { channel ->
            val isSubscribed = state.localState.subscribedChannels.any {
                it.url.equals(channel.url, ignoreCase = true)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(EstuaryColors.Surface, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (channel.avatarUrl.isNotBlank()) {
                    AsyncImage(
                        model = channel.avatarUrl,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).clip(CircleShape)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = channel.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = EstuaryColors.TextPrimary
                    )
                    if (channel.description.isNotBlank()) {
                        Text(
                            text = channel.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = EstuaryColors.TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                EstuaryActionButton(
                    text = if (isSubscribed) yt.subscribed else yt.subscribe,
                    isPrimary = !isSubscribed,
                    onClick = { controller.toggleSubscribe(channel) },
                    leadingIcon = { Icon(Icons.Default.Subscriptions, contentDescription = null) }
                )
            }
        }

        // Playlist header card
        state.selectedPlaylist?.let { playlist ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(EstuaryColors.Surface, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .height(54.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(EstuaryColors.SurfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    if (playlist.thumbnailUrl.isNotBlank()) {
                        AsyncImage(
                            model = playlist.thumbnailUrl,
                            contentDescription = playlist.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null, tint = EstuaryColors.AccentBright, modifier = Modifier.size(32.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = playlist.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = EstuaryColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (playlist.itemCount > 0) yt.playlistCount(playlist.itemCount) else yt.playlistLoadedCount(state.playlistVideos.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                }
            }
        }

        // Subscriptions tab (Google account + local channels)
        if (!inSubView && state.activeTab == YouTubeTab.SUBSCRIPTIONS) {
            val googleUrls = remember(state.googleSubscriptions) {
                state.googleSubscriptions.map { it.url.lowercase() }.toSet()
            }
            val localOnly = remember(state.localState.subscribedChannels, googleUrls) {
                state.localState.subscribedChannels.filterNot { it.url.lowercase() in googleUrls }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (state.localState.auth.isSignedIn) {
                        yt.subsSummarySignedIn(state.googleSubscriptions.size, localOnly.size)
                    } else {
                        yt.subsSummaryLocal(state.localState.subscribedChannels.size)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = EstuaryColors.TextSecondary
                )
                if (state.localState.auth.isSignedIn) {
                    EstuaryActionButton(
                        text = if (state.isSyncingAccount) yt.syncing else yt.sync,
                        isPrimary = false,
                        onClick = { controller.syncGoogleAccount() },
                        leadingIcon = { Icon(Icons.Default.Sync, contentDescription = null) }
                    )
                } else {
                    EstuaryActionButton(
                        text = yt.signInGoogle,
                        isPrimary = true,
                        onClick = { controller.openAuthDialog() },
                        leadingIcon = { Icon(Icons.Default.AccountCircle, contentDescription = null) }
                    )
                }
            }

            if (state.googleSubscriptions.isEmpty() && localOnly.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text(
                            text = if (state.isSyncingAccount) yt.syncingSubsHint else yt.noSubsHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = EstuaryColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                        if (!state.localState.auth.isSignedIn && !state.isSyncingAccount) {
                            EstuaryActionButton(
                                text = yt.signInQrButton,
                                isPrimary = true,
                                onClick = { controller.openAuthDialog() },
                                leadingIcon = { Icon(Icons.Default.AccountCircle, contentDescription = null) }
                            )
                        }
                    }
                }
            } else {
                val subsGridState = rememberLazyGridState()
                LazyVerticalGrid(
                    state = subsGridState,
                    columns = GridCells.Adaptive(minSize = 188.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 24.dp),
                    modifier = Modifier.weight(1f).mouseVerticalScroll(subsGridState)
                ) {
                    if (state.googleSubscriptions.isNotEmpty()) {
                        item(key = "header_google_subs", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = yt.googleAccountCount(state.googleSubscriptions.size),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = EstuaryColors.AccentBright,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(state.googleSubscriptions, key = { "g_${it.url}" }) { ch ->
                            YouTubeChannelCard(channel = ch, onClick = { controller.openChannel(ch.url) })
                        }
                    }
                    if (localOnly.isNotEmpty()) {
                        item(key = "header_local_subs", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = yt.localSubsCount(localOnly.size),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = EstuaryColors.TextPrimary,
                                modifier = Modifier.padding(top = if (state.googleSubscriptions.isNotEmpty()) 8.dp else 4.dp)
                            )
                        }
                        items(localOnly, key = { "l_${it.url}" }) { ch ->
                            YouTubeChannelCard(channel = ch, onClick = { controller.openChannel(ch.url) })
                        }
                    }
                }
            }
        } else if (!inSubView && state.activeTab == YouTubeTab.LIBRARY) {
            // Library tab (Google playlists + liked videos)
            if (!state.localState.auth.isSignedIn) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        modifier = Modifier
                            .width(560.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(EstuaryColors.Surface)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = null,
                            tint = EstuaryColors.AccentBright,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = yt.connectGoogleTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = EstuaryColors.TextPrimary
                        )
                        Text(
                            text = yt.connectGoogleDesc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = EstuaryColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = yt.connectGoogleHistoryNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = EstuaryColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                        EstuaryActionButton(
                            text = yt.signInQrButton,
                            isPrimary = true,
                            onClick = { controller.openAuthDialog() },
                            leadingIcon = { Icon(Icons.Default.AccountCircle, contentDescription = null) }
                        )
                    }
                }
            } else {
                val liked = remember(state.googleLikedVideos, state.localState.hideShorts) {
                    filterShorts(state.googleLikedVideos)
                }
                val libraryGridState = rememberLazyGridState()
                LazyVerticalGrid(
                    state = libraryGridState,
                    columns = GridCells.Adaptive(minSize = 188.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 24.dp),
                    modifier = Modifier.weight(1f).mouseVerticalScroll(libraryGridState)
                ) {
                    item(key = "lib_toolbar", span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = yt.librarySummary(
                                    state.localState.auth.accountName.ifBlank { yt.accountFallback },
                                    state.googlePlaylists.size,
                                    liked.size
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = EstuaryColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            EstuaryActionButton(
                                text = if (state.isSyncingAccount) yt.syncing else yt.sync,
                                isPrimary = false,
                                onClick = { controller.syncGoogleAccount() },
                                leadingIcon = { Icon(Icons.Default.Sync, contentDescription = null) }
                            )
                        }
                    }

                    if (state.isSyncingAccount && state.googlePlaylists.isEmpty() && liked.isEmpty()) {
                        item(key = "lib_loading", span = { GridItemSpan(maxLineSpan) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp,
                                    color = EstuaryColors.AccentBright
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = yt.loadingLibrary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = EstuaryColors.TextSecondary
                                )
                            }
                        }
                    } else {
                        if (state.googlePlaylists.isNotEmpty()) {
                            item(key = "lib_playlists_header", span = { GridItemSpan(maxLineSpan) }) {
                                Text(
                                    text = yt.myPlaylistsCount(state.googlePlaylists.size),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = EstuaryColors.TextPrimary
                                )
                            }
                            item(key = "lib_playlists_row", span = { GridItemSpan(maxLineSpan) }) {
                                val playlistsRowState = rememberLazyListState()
                                LazyRow(
                                    state = playlistsRowState,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                    modifier = Modifier.fillMaxWidth().mouseHorizontalScroll(playlistsRowState)
                                ) {
                                    items(state.googlePlaylists, key = { it.id }) { pl ->
                                        YouTubePlaylistCard(
                                            playlist = pl,
                                            onClick = { controller.openPlaylist(pl) }
                                        )
                                    }
                                }
                            }
                        }
                        item(key = "lib_liked_header", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = yt.likedVideosCount(liked.size),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = EstuaryColors.TextPrimary,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        if (liked.isEmpty()) {
                            item(key = "lib_liked_empty", span = { GridItemSpan(maxLineSpan) }) {
                                Text(
                                    text = yt.noLikedVideos,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = EstuaryColors.TextSecondary,
                                    modifier = Modifier.padding(vertical = 12.dp)
                                )
                            }
                        } else {
                            items(liked, key = { "liked_${it.id}_${it.url}" }) { video ->
                                YouTubeVideoCard(
                                    video = video,
                                    onClick = { controller.quickPlay(video) },
                                    onContextMenu = { controller.openVideoDetail(video) }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Video grid for Trending / Search / History / Channel / Playlist
            val videos = remember(
                state.selectedChannel,
                state.selectedPlaylist,
                state.activeTab,
                state.trendingVideos,
                state.searchResults,
                state.channelVideos,
                state.playlistVideos,
                state.localState.watchHistory,
                state.localState.hideShorts
            ) {
                val raw = when {
                    state.selectedPlaylist != null -> state.playlistVideos
                    state.selectedChannel != null -> state.channelVideos
                    state.activeTab == YouTubeTab.TRENDING -> state.trendingVideos
                    state.activeTab == YouTubeTab.SEARCH -> state.searchResults
                    state.activeTab == YouTubeTab.HISTORY -> state.localState.watchHistory
                    else -> emptyList()
                }
                filterShorts(raw)
            }

            if (!inSubView && state.activeTab == YouTubeTab.HISTORY && state.localState.watchHistory.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    EstuaryActionButton(
                        text = yt.clearHistory,
                        isPrimary = false,
                        onClick = { controller.clearHistory() },
                        leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null) }
                    )
                }
            }

            if (videos.isEmpty() && !state.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = when {
                            state.selectedPlaylist != null -> yt.emptyPlaylist
                            state.activeTab == YouTubeTab.SEARCH && state.searchQuery.isBlank() -> yt.emptySearchHint
                            state.activeTab == YouTubeTab.HISTORY -> yt.emptyHistory
                            else -> yt.noVideosFound
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = EstuaryColors.TextSecondary
                    )
                }
            } else {
                val videosGridState = rememberLazyGridState()
                LazyVerticalGrid(
                    state = videosGridState,
                    columns = GridCells.Adaptive(minSize = 188.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 24.dp),
                    modifier = Modifier.weight(1f).mouseVerticalScroll(videosGridState)
                ) {
                    items(videos, key = { "${it.id}_${it.url}" }) { video ->
                        YouTubeVideoCard(
                            video = video,
                            onClick = { controller.quickPlay(video) },
                            onContextMenu = { controller.openVideoDetail(video) }
                        )
                    }
                }
            }
        }
    }

    // YouTube quick settings dialog (quality, SponsorBlock, Shorts)
    if (showSettingsDialog) {
        YouTubeSettingsDialog(
            maxQualityHeight = state.localState.maxQualityHeight,
            sponsorBlockEnabled = state.localState.sponsorBlockEnabled,
            hideShorts = state.localState.hideShorts,
            onSelectQuality = { controller.setMaxQualityHeight(it) },
            onToggleSponsorBlock = { controller.toggleSponsorBlock() },
            onToggleHideShorts = { controller.toggleHideShorts() },
            onDismiss = { showSettingsDialog = false }
        )
    }

    // Google OAuth 2.0 TV Device Flow Dialog
    if (state.showAuthDialog) {
        YouTubeGoogleAuthDialog(
            auth = state.localState.auth,
            deviceCodeInfo = state.deviceCodeInfo,
            isLoading = state.isAuthLoading,
            isSyncing = state.isSyncingAccount,
            statusMessage = state.authStatusMessage,
            subscriptionsCount = state.googleSubscriptions.size,
            playlistsCount = state.googlePlaylists.size,
            likedCount = state.googleLikedVideos.size,
            onStartLogin = { clientId, clientSecret -> controller.startGoogleDeviceLogin(clientId, clientSecret) },
            onSync = { controller.syncGoogleAccount() },
            onSignOut = { controller.signOutGoogle() },
            onDismiss = { controller.dismissAuthDialog() }
        )
    }

    // Video Detail Dialog
    state.selectedVideoDetail?.let { info ->
        YouTubeVideoDetailDialog(
            info = info,
            maxPreferredHeight = state.localState.maxQualityHeight,
            isSubscribed = state.localState.subscribedChannels.any {
                it.url.equals(info.video.uploaderUrl, ignoreCase = true)
            },
            dislikeInfo = state.detailDislikes,
            sponsorSegments = state.detailSponsorSegments,
            comments = state.detailComments,
            isLoadingComments = state.isLoadingComments,
            commentsLoaded = state.commentsLoadedForVideoId == info.video.id,
            commentsError = state.commentsError,
            onLoadComments = { controller.loadCommentsForDetail(info.video.id, info.video.url) },
            onPlay = { quality, startSec ->
                controller.playStreamInfo(info, quality = quality, startSeconds = startSec)
            },
            onOpenChannel = {
                if (info.video.uploaderUrl.isNotBlank()) {
                    controller.openChannel(info.video.uploaderUrl)
                }
            },
            onToggleSubscribe = {
                if (info.video.uploaderUrl.isNotBlank()) {
                    controller.toggleSubscribe(
                        YouTubeChannelItem(
                            url = info.video.uploaderUrl,
                            name = info.video.uploaderName,
                            avatarUrl = info.video.uploaderAvatarUrl
                        )
                    )
                }
            },
            onOpenRelated = { related -> controller.quickPlay(related) },
            onOpenRelatedDetail = { related -> controller.openVideoDetail(related) },
            onDismiss = { controller.closeVideoDetail() }
        )
    }
}

@Composable
private fun YouTubeChannelCard(
    channel: YouTubeChannelItem,
    onClick: () -> Unit
) {
    var hasFocus by remember { mutableStateOf(false) }
    val cardShape = EstuaryShapes.Card
    val bgBrush = if (hasFocus) {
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
            .zIndex(if (hasFocus) 10f else 0f)
            .graphicsLayer {
                val s = if (hasFocus) 1.035f else 1f
                scaleX = s
                scaleY = s
                shadowElevation = if (hasFocus) 14.dp.toPx() else 4.dp.toPx()
                shape = cardShape
                clip = true
            }
            .background(bgBrush, cardShape)
            .border(if (hasFocus) 2.dp else 1.dp, borderBrush, cardShape)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val avatarModifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .border(
                width = 1.dp,
                color = if (hasFocus) Color.White.copy(alpha = 0.7f) else EstuaryColors.SoftWhiteBorder,
                shape = CircleShape
            )
        if (channel.avatarUrl.isNotBlank()) {
            AsyncImage(
                model = channel.avatarUrl,
                contentDescription = channel.name,
                contentScale = ContentScale.Crop,
                modifier = avatarModifier
            )
        } else {
            Box(
                modifier = avatarModifier.background(
                    if (hasFocus) Color.White.copy(alpha = 0.18f) else EstuaryColors.Accent.copy(alpha = 0.25f)
                ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Subscriptions,
                    contentDescription = null,
                    tint = if (hasFocus) Color.White else EstuaryColors.AccentBright,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = channel.name,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = LocalAppStrings.current.youtube.openChannel,
                color = if (hasFocus) Color.White.copy(alpha = 0.92f) else EstuaryColors.TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun YouTubePlaylistCard(
    playlist: YouTubePlaylistItem,
    onClick: () -> Unit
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
    Column(
        modifier = Modifier
            .width(216.dp)
            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
            .zIndex(if (hasFocus) 10f else 0f)
            .graphicsLayer {
                val s = if (hasFocus) 1.035f else 1f
                scaleX = s
                scaleY = s
                shadowElevation = if (hasFocus) 14.dp.toPx() else 4.dp.toPx()
                shape = cardShape
                clip = true
            }
            .background(EstuaryColors.CardBackgroundBottom, cardShape)
            .border(if (hasFocus) 2.dp else 1.dp, borderBrush, cardShape)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(EstuaryColors.SurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            if (playlist.thumbnailUrl.isNotBlank()) {
                AsyncImage(
                    model = playlist.thumbnailUrl,
                    contentDescription = playlist.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    Icons.AutoMirrored.Filled.PlaylistPlay,
                    contentDescription = null,
                    tint = EstuaryColors.AccentBright.copy(alpha = 0.7f),
                    modifier = Modifier.size(36.dp)
                )
            }
            if (playlist.itemCount > 0) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .background(Color(0xCC04121F), RoundedCornerShape(5.dp))
                        .border(1.dp, Color(0x48FFFFFF), RoundedCornerShape(5.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.PlaylistPlay,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = playlist.itemCount.toString(),
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(footerBrush)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = playlist.title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (playlist.itemCount > 0) "${playlist.itemCount} videí" else "Playlist",
                color = if (hasFocus) Color.White else EstuaryColors.TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YouTubeSettingsDialog(
    maxQualityHeight: Int,
    sponsorBlockEnabled: Boolean,
    hideShorts: Boolean,
    onSelectQuality: (Int) -> Unit,
    onToggleSponsorBlock: () -> Unit,
    onToggleHideShorts: () -> Unit,
    onDismiss: () -> Unit
) {
    val yt = LocalAppStrings.current.youtube
    val common = LocalAppStrings.current.common
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EstuaryColors.SurfaceSolid,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Tune, contentDescription = null, tint = EstuaryColors.AccentBright)
                Text(
                    text = yt.settingsTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = EstuaryColors.TextPrimary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = yt.maxQualityTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(720, 1080, 1440, 2160).forEach { q ->
                            EstuaryFilterChip(
                                selected = maxQualityHeight == q,
                                onClick = { onSelectQuality(q) },
                                label = "${q}p"
                            )
                        }
                    }
                }
                HorizontalDivider(color = EstuaryColors.BorderSubtle)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("SponsorBlock", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = EstuaryColors.TextPrimary)
                        Text(yt.sponsorBlockDesc, style = MaterialTheme.typography.labelSmall, color = EstuaryColors.TextSecondary)
                    }
                    EstuaryFilterChip(
                        selected = sponsorBlockEnabled,
                        onClick = onToggleSponsorBlock,
                        label = if (sponsorBlockEnabled) yt.onCheck else yt.off
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(yt.hideShortsTitle, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = EstuaryColors.TextPrimary)
                        Text(yt.hideShortsDesc, style = MaterialTheme.typography.labelSmall, color = EstuaryColors.TextSecondary)
                    }
                    EstuaryFilterChip(
                        selected = hideShorts,
                        onClick = onToggleHideShorts,
                        label = if (hideShorts) yt.hiddenCheck else yt.shown
                    )
                }
            }
        },
        confirmButton = {
            EstuaryActionButton(text = common.done, isPrimary = true, onClick = onDismiss)
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YouTubeGoogleAuthDialog(
    auth: YouTubeAuthState,
    deviceCodeInfo: YouTubeDeviceCodeInfo?,
    isLoading: Boolean,
    isSyncing: Boolean,
    statusMessage: String?,
    subscriptionsCount: Int,
    playlistsCount: Int,
    likedCount: Int,
    onStartLogin: (String, String) -> Unit,
    onSync: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    var clientId by remember(auth.clientId) { mutableStateOf(auth.clientId) }
    var clientSecret by remember(auth.clientSecret) { mutableStateOf(auth.clientSecret) }
    var showSecret by remember { mutableStateOf(false) }
    var localHint by remember { mutableStateOf<String?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }
    var codeCopied by remember(deviceCodeInfo?.userCode) { mutableStateOf(false) }
    var lanHandle by remember { mutableStateOf<YouTubeLanSetupHandle?>(null) }

    val uriHandler = LocalUriHandler.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val supportsJsonPicker = remember { canPickOAuthJsonFile() }

    DisposableEffect(Unit) {
        onDispose {
            lanHandle?.stop()
            lanHandle = null
        }
    }

    LaunchedEffect(deviceCodeInfo, auth.isSignedIn) {
        if (deviceCodeInfo != null || auth.isSignedIn) {
            lanHandle?.stop()
            lanHandle = null
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = EstuaryColors.AccentBright,
        unfocusedBorderColor = EstuaryColors.BorderSubtle,
        focusedTextColor = EstuaryColors.TextPrimary,
        unfocusedTextColor = EstuaryColors.TextPrimary,
        focusedLabelColor = EstuaryColors.AccentBright,
        unfocusedLabelColor = EstuaryColors.TextSecondary
    )

    val yt = LocalAppStrings.current.youtube
    val common = LocalAppStrings.current.common
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EstuaryColors.SurfaceSolid,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.AccountCircle, contentDescription = null, tint = EstuaryColors.AccentBright)
                Text(
                    text = when {
                        deviceCodeInfo != null -> yt.authTitleConfirm
                        auth.isSignedIn -> yt.authTitleAccount
                        else -> yt.authTitleSignIn
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = EstuaryColors.TextPrimary
                )
            }
        },
        text = {
            val authScrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .mouseVerticalScroll(authScrollState)
                    .verticalScroll(authScrollState),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = if (deviceCodeInfo != null) Alignment.CenterHorizontally else Alignment.Start
            ) {
                when {
                    deviceCodeInfo != null -> {
                        Text(
                            text = yt.authScanQrHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = EstuaryColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = deviceCodeInfo.verificationUrl,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.AccentBright,
                            textAlign = TextAlign.Center
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(EstuaryColors.SurfaceElevated)
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = deviceCodeInfo.userCode,
                                fontSize = 28.sp,
                                letterSpacing = 4.sp,
                                fontWeight = FontWeight.Bold,
                                color = EstuaryColors.TextPrimary
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            EstuaryActionButton(
                                text = if (codeCopied) yt.copiedCheck else yt.copyCode,
                                isPrimary = false,
                                onClick = {
                                    clipboard.setText(AnnotatedString(deviceCodeInfo.userCode))
                                    codeCopied = true
                                },
                                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) }
                            )
                            EstuaryActionButton(
                                text = yt.openBrowser,
                                isPrimary = true,
                                onClick = {
                                    clipboard.setText(AnnotatedString(deviceCodeInfo.userCode))
                                    codeCopied = true
                                    runCatching { uriHandler.openUri(deviceCodeInfo.verificationUrl) }
                                },
                                leadingIcon = { Icon(Icons.Default.OpenInBrowser, contentDescription = null) }
                            )
                        }
                        QrCodeImage(
                            content = deviceCodeInfo.verificationUrl,
                            size = 180.dp
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = EstuaryColors.AccentBright
                            )
                            Text(
                                text = statusMessage ?: yt.waitingBrowser,
                                style = MaterialTheme.typography.labelSmall,
                                color = EstuaryColors.TextSecondary
                            )
                        }
                    }
                    auth.isSignedIn -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(EstuaryColors.SurfaceElevated)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (auth.accountAvatarUrl.isNotBlank()) {
                                AsyncImage(
                                    model = auth.accountAvatarUrl,
                                    contentDescription = auth.accountName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(44.dp).clip(CircleShape)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.AccountCircle,
                                    contentDescription = null,
                                    tint = EstuaryColors.AccentBright,
                                    modifier = Modifier.size(44.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = auth.accountName.ifBlank { yt.accountFallback },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = EstuaryColors.TextPrimary
                                )
                                Text(
                                    text = yt.signedInReadOnly,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EstuaryColors.Success
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            EstuaryBadge(
                                text = yt.badgeSubs(subscriptionsCount),
                                containerColor = EstuaryColors.SurfaceElevated,
                                contentColor = EstuaryColors.TextPrimary
                            )
                            EstuaryBadge(
                                text = yt.badgePlaylists(playlistsCount),
                                containerColor = EstuaryColors.SurfaceElevated,
                                contentColor = EstuaryColors.TextPrimary
                            )
                            EstuaryBadge(
                                text = yt.badgeLiked(likedCount),
                                containerColor = EstuaryColors.SurfaceElevated,
                                contentColor = EstuaryColors.TextPrimary
                            )
                        }
                        if (!statusMessage.isNullOrBlank()) {
                            Text(
                                text = statusMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = EstuaryColors.AccentBright
                            )
                        }
                    }
                    else -> {
                        // Quick import / mobile QR helper buttons
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EstuaryActionButton(
                                text = if (lanHandle != null) yt.hideQr else yt.sendFromPhoneQr,
                                isPrimary = lanHandle == null,
                                onClick = {
                                    localError = null
                                    localHint = null
                                    val existing = lanHandle
                                    if (existing != null) {
                                        existing.stop()
                                        lanHandle = null
                                    } else {
                                        val started = startYouTubeOAuthLanServer { rxId, rxSecret ->
                                            lanHandle = null
                                            clientId = rxId
                                            clientSecret = rxSecret
                                            localError = null
                                            localHint = yt.receivedFromPhoneHint
                                            onStartLogin(rxId, rxSecret)
                                        }
                                        if (started != null) {
                                            lanHandle = started
                                        } else {
                                            localError = yt.lanServerFailed
                                        }
                                    }
                                },
                                leadingIcon = { Icon(Icons.Default.QrCode2, contentDescription = null) }
                            )
                            if (supportsJsonPicker) {
                                EstuaryActionButton(
                                    text = yt.loadJson,
                                    isPrimary = false,
                                    onClick = {
                                        localError = null
                                        localHint = null
                                        pickOAuthJsonFile(
                                            onResult = { rxId, rxSecret ->
                                                clientId = rxId
                                                clientSecret = rxSecret
                                                localHint = yt.jsonLoadedHint
                                                onStartLogin(rxId, rxSecret)
                                            },
                                            onError = { err -> localError = err }
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Default.FileUpload, contentDescription = null) }
                                )
                            }
                            EstuaryActionButton(
                                text = "Cloud Console",
                                isPrimary = false,
                                onClick = {
                                    runCatching { uriHandler.openUri("https://console.cloud.google.com/apis/credentials") }
                                },
                                leadingIcon = { Icon(Icons.Default.OpenInBrowser, contentDescription = null) }
                            )
                        }

                        lanHandle?.let { handle ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(EstuaryColors.SurfaceElevated)
                                    .padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = yt.lanQrDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EstuaryColors.TextPrimary,
                                    textAlign = TextAlign.Center
                                )
                                QrCodeImage(
                                    content = handle.url,
                                    size = 160.dp
                                )
                                Text(
                                    text = handle.url,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EstuaryColors.AccentBright,
                                    textAlign = TextAlign.Center
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = EstuaryColors.AccentBright
                                    )
                                    Text(
                                        text = yt.waitingPhone,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EstuaryColors.TextSecondary
                                    )
                                }
                            }
                        }

                        if (lanHandle == null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(EstuaryColors.SurfaceElevated)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = yt.setupTitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = EstuaryColors.TextPrimary
                                )
                                Text(
                                    text = yt.setupStep1,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EstuaryColors.TextSecondary
                                )
                                Text(
                                    text = yt.setupStep2,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EstuaryColors.TextSecondary
                                )
                                Text(
                                    text = yt.setupStep3,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EstuaryColors.TextSecondary
                                )
                            }
                        }

                        EstuaryTextInput(
                            value = clientId,
                            onValueChange = { clientId = it },
                            label = "OAuth Client ID",
                            placeholder = "123456-xxx.apps.googleusercontent.com",
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EstuaryTextInput(
                                value = clientSecret,
                                onValueChange = { clientSecret = it },
                                label = "OAuth Client Secret",
                                placeholder = "GOCSPX-...",
                                isPassword = !showSecret,
                                colors = fieldColors,
                                modifier = Modifier.weight(1f)
                            )
                            EstuaryFilterChip(
                                selected = showSecret,
                                onClick = { showSecret = !showSecret },
                                label = if (showSecret) yt.hide else yt.show
                            )
                        }
                        Text(
                            text = yt.testUsersTip,
                            style = MaterialTheme.typography.labelSmall,
                            color = EstuaryColors.TextSecondary
                        )
                        if (!localHint.isNullOrBlank()) {
                            Text(
                                text = localHint.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = EstuaryColors.Success
                            )
                        }
                        if (!localError.isNullOrBlank()) {
                            Text(
                                text = localError.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = EstuaryColors.Error
                            )
                        }
                        if (isLoading) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = EstuaryColors.AccentBright
                                )
                                Text(
                                    text = statusMessage ?: yt.requestingCode,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EstuaryColors.TextSecondary
                                )
                            }
                        } else if (!statusMessage.isNullOrBlank()) {
                            Text(
                                text = statusMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = EstuaryColors.Error
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                deviceCodeInfo != null -> Unit
                auth.isSignedIn -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EstuaryActionButton(
                            text = yt.signOut,
                            isPrimary = false,
                            onClick = onSignOut
                        )
                        EstuaryActionButton(
                            text = if (isSyncing) yt.syncing else yt.syncNow,
                            isPrimary = true,
                            onClick = onSync,
                            leadingIcon = { Icon(Icons.Default.Sync, contentDescription = null) }
                        )
                    }
                }
                else -> {
                    EstuaryActionButton(
                        text = if (isLoading) yt.pleaseWait else yt.generateCode,
                        isPrimary = true,
                        onClick = { if (!isLoading) onStartLogin(clientId, clientSecret) }
                    )
                }
            }
        },
        dismissButton = {
            EstuaryActionButton(
                text = if (deviceCodeInfo != null) common.cancel else common.close,
                isPrimary = false,
                onClick = onDismiss
            )
        }
    )
}

@Composable
private fun YouTubeVideoCard(
    video: YouTubeVideoItem,
    onClick: () -> Unit,
    onContextMenu: () -> Unit = {}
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
            .zIndex(if (hasFocus) 10f else 0f)
            .graphicsLayer {
                val s = if (hasFocus) 1.035f else 1f
                scaleX = s
                scaleY = s
                shadowElevation = if (hasFocus) 14.dp.toPx() else 4.dp.toPx()
                shape = cardShape
                clip = true
            }
            .background(EstuaryColors.CardBackgroundBottom, cardShape)
            .border(if (hasFocus) 2.dp else 1.dp, borderBrush, cardShape)
            .kodiItemInteraction(onClick = onClick, onContextMenu = onContextMenu)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(EstuaryColors.SurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            if (video.thumbnailUrl.isNotBlank()) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = EstuaryColors.TextSecondary,
                    modifier = Modifier.size(34.dp)
                )
            }
            val durationLabel = formatYouTubeDuration(video.durationSeconds, video.isLive)
            if (durationLabel.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .background(
                            if (video.isLive) Color(0xFFD32F2F) else Color(0xCC04121F),
                            RoundedCornerShape(5.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = if (video.isLive) Color(0x66FFFFFF) else Color(0x48FFFFFF),
                            shape = RoundedCornerShape(5.dp)
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = durationLabel,
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(footerBrush)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = video.title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            val meta = listOf(
                video.uploaderName,
                formatYouTubeViews(video.viewCount)
            ).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "YouTube" }
            Text(
                text = meta,
                color = if (hasFocus) Color.White else EstuaryColors.TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun YouTubeModalButton(
    text: String,
    isPrimary: Boolean = false,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = EstuaryShapes.Button
    val bgBrush = when {
        hasFocus -> Brush.horizontalGradient(
            listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
        )
        isPrimary -> Brush.horizontalGradient(
            listOf(EstuaryColors.Accent.copy(alpha = 0.58f), EstuaryColors.AccentGradientEnd.copy(alpha = 0.48f))
        )
        else -> Brush.verticalGradient(
            listOf(Color(0xC00A243D), Color(0xCC061727))
        )
    }
    Row(
        modifier = modifier
            .height(40.dp)
            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
            .zIndex(if (hasFocus) 2f else 0f)
            .graphicsLayer {
                val s = if (hasFocus) 1.04f else 1f
                scaleX = s
                scaleY = s
                shadowElevation = if (hasFocus) 10.dp.toPx() else 2.dp.toPx()
                this.shape = shape
                clip = true
            }
            .background(bgBrush, shape)
            .border(
                width = if (hasFocus) 1.5.dp else 1.dp,
                color = when {
                    hasFocus -> EstuaryColors.AccentBright
                    isPrimary -> EstuaryColors.AccentBright.copy(alpha = 0.72f)
                    else -> EstuaryColors.SoftWhiteBorder
                },
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (hasFocus || isPrimary) Color.White else EstuaryColors.AccentBright,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = text,
            color = if (hasFocus || isPrimary) Color.White else EstuaryColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YouTubeVideoDetailDialog(
    info: YouTubeStreamInfo,
    maxPreferredHeight: Int,
    isSubscribed: Boolean,
    dislikeInfo: YouTubeDislikeInfo?,
    sponsorSegments: List<YouTubeSponsorSegment>,
    comments: List<YouTubeComment>,
    isLoadingComments: Boolean,
    commentsLoaded: Boolean,
    commentsError: String?,
    onLoadComments: () -> Unit,
    onPlay: (YouTubeQualityOption?, Int) -> Unit,
    onOpenChannel: () -> Unit,
    onToggleSubscribe: () -> Unit,
    onOpenRelated: (YouTubeVideoItem) -> Unit,
    onOpenRelatedDetail: (YouTubeVideoItem) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedQuality by remember(info.video.id, maxPreferredHeight) {
        mutableStateOf(
            info.availableQualities.firstOrNull { it.height in 1..maxPreferredHeight }
                ?: info.availableQualities.lastOrNull()
        )
    }
    val playFocusRequester = remember { FocusRequester() }
    LaunchedEffect(info.video.id) {
        delay(60.milliseconds)
        runCatching { playFocusRequester.requestFocus() }
    }

    val yt = LocalAppStrings.current.youtube
    val common = LocalAppStrings.current.common
    val dialogShape = EstuaryShapes.Dialog

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            val isWide = maxWidth >= 580.dp
            val maxDialogHeight = (maxHeight - 8.dp).coerceAtLeast(320.dp)

            Column(
                modifier = Modifier
                    .widthIn(max = 780.dp)
                    .heightIn(max = maxDialogHeight)
                    .fillMaxWidth()
                    .clip(dialogShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xEE081E34), Color(0xF604111E))
                        ),
                        dialogShape
                    )
                    .border(1.dp, EstuaryColors.SoftWhiteBorder, dialogShape)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Text(
                    text = info.video.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                HorizontalDivider(color = EstuaryColors.SoftWhiteBorder)

                // Scrollable Body
                val detailScrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .mouseVerticalScroll(detailScrollState)
                        .verticalScroll(detailScrollState),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val thumbnailBox: @Composable (Modifier) -> Unit = { mod ->
                        Box(
                            modifier = mod
                                .aspectRatio(16f / 9f)
                                .clip(EstuaryShapes.Card)
                                .background(EstuaryColors.SurfaceElevated)
                                .border(1.dp, EstuaryColors.SoftWhiteBorder, EstuaryShapes.Card)
                        ) {
                            if (info.video.thumbnailUrl.isNotBlank()) {
                                AsyncImage(
                                    model = info.video.thumbnailUrl,
                                    contentDescription = info.video.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (info.subtitles.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .background(Color(0xCC04121F), RoundedCornerShape(5.dp))
                                        .border(1.dp, Color(0x48FFFFFF), RoundedCornerShape(5.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "CC (${info.subtitles.size})",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    val metaColumn: @Composable (Modifier) -> Unit = { mod ->
                        Column(
                            modifier = mod,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val stats = listOf(
                                formatYouTubeViews(info.video.viewCount),
                                info.video.uploadDateText,
                                formatYouTubeDuration(info.video.durationSeconds, info.video.isLive)
                            ).filter { it.isNotBlank() }.joinToString(" • ")
                            if (stats.isNotBlank()) {
                                Text(
                                    text = stats,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EstuaryColors.TextSecondary
                                )
                            }

                            val likes = dislikeInfo?.likes ?: info.likeCount
                            val dislikes = dislikeInfo?.dislikes ?: -1L
                            if (likes >= 0L || dislikes >= 0L || sponsorSegments.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (likes >= 0L) {
                                        Row(
                                            modifier = Modifier
                                                .background(Color(0x990A243D), EstuaryShapes.Badge)
                                                .border(1.dp, EstuaryColors.SoftWhiteBorder, EstuaryShapes.Badge)
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Default.ThumbUp, contentDescription = null, tint = EstuaryColors.AccentBright, modifier = Modifier.size(13.dp))
                                            Text(formatYouTubeCount(likes), fontSize = 11.sp, color = EstuaryColors.TextPrimary)
                                        }
                                    }
                                    if (dislikes >= 0L) {
                                        Row(
                                            modifier = Modifier
                                                .background(Color(0x990A243D), EstuaryShapes.Badge)
                                                .border(1.dp, EstuaryColors.SoftWhiteBorder, EstuaryShapes.Badge)
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Default.ThumbDown, contentDescription = null, tint = EstuaryColors.TextSecondary, modifier = Modifier.size(13.dp))
                                            Text(formatYouTubeCount(dislikes), fontSize = 11.sp, color = EstuaryColors.TextSecondary)
                                        }
                                    }
                                    if (sponsorSegments.isNotEmpty()) {
                                        EstuaryBadge(
                                            text = yt.sponsorBlockCount(sponsorSegments.size),
                                            containerColor = EstuaryColors.Success.copy(alpha = 0.22f),
                                            contentColor = EstuaryColors.Success
                                        )
                                    }
                                }
                            }

                            if (info.video.uploaderName.isNotBlank()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    YouTubeModalButton(
                                        text = info.video.uploaderName,
                                        icon = Icons.Default.Subscriptions,
                                        onClick = onOpenChannel
                                    )
                                    YouTubeModalButton(
                                        text = if (isSubscribed) yt.subscribed else yt.subscribe,
                                        isPrimary = isSubscribed,
                                        onClick = onToggleSubscribe
                                    )
                                }
                            }

                            if (info.description.isNotBlank()) {
                                Text(
                                    text = info.description.take(360),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EstuaryColors.TextSecondary,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            thumbnailBox(Modifier.width(260.dp))
                            metaColumn(Modifier.weight(1f))
                        }
                    } else {
                        thumbnailBox(Modifier.fillMaxWidth())
                        metaColumn(Modifier.fillMaxWidth())
                    }

                    // Quality chips (uniform height via YouTubeModalButton)
                    if (!info.isHls && info.availableQualities.isNotEmpty()) {
                        Text(
                            text = yt.streamQuality,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            info.availableQualities.forEach { q ->
                                YouTubeModalButton(
                                    text = q.label,
                                    isPrimary = selectedQuality == q,
                                    onClick = { selectedQuality = q }
                                )
                            }
                        }
                    } else if (info.isHls) {
                        Text(
                            text = yt.liveHls,
                            style = MaterialTheme.typography.labelLarge,
                            color = EstuaryColors.AccentBright
                        )
                    }

                    // Chapters
                    if (info.chapters.isNotEmpty()) {
                        HorizontalDivider(color = EstuaryColors.SoftWhiteBorder)
                        Text(
                            text = yt.chaptersCount(info.chapters.size),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            info.chapters.take(12).forEach { ch ->
                                YouTubeModalButton(
                                    text = "${formatYouTubeDuration(ch.startSeconds.toLong())} ${ch.title.take(22)}",
                                    onClick = { onPlay(selectedQuality, ch.startSeconds) }
                                )
                            }
                        }
                    }

                    // Related videos
                    if (info.relatedVideos.isNotEmpty()) {
                        HorizontalDivider(color = EstuaryColors.SoftWhiteBorder)
                        Text(
                            text = yt.relatedVideos,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            items(info.relatedVideos.take(10), key = { it.id }) { rel ->
                                Box(modifier = Modifier.width(180.dp)) {
                                    YouTubeVideoCard(
                                        video = rel,
                                        onClick = { onOpenRelated(rel) },
                                        onContextMenu = { onOpenRelatedDetail(rel) }
                                    )
                                }
                            }
                        }
                    }

                    // Comments section (lazy loaded)
                    HorizontalDivider(color = EstuaryColors.SoftWhiteBorder)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (commentsLoaded && comments.isNotEmpty()) yt.commentsCount(comments.size) else yt.commentsTitle,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary
                        )
                        if (!commentsLoaded && !isLoadingComments) {
                            YouTubeModalButton(
                                text = yt.loadComments,
                                onClick = onLoadComments
                            )
                        }
                    }
                    if (isLoadingComments) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = EstuaryColors.AccentBright
                            )
                            Text(yt.loadingComments, style = MaterialTheme.typography.labelSmall, color = EstuaryColors.TextSecondary)
                        }
                    } else if (!commentsError.isNullOrBlank()) {
                        Text(commentsError, style = MaterialTheme.typography.labelSmall, color = EstuaryColors.Error)
                    } else if (commentsLoaded && comments.isEmpty()) {
                        Text(yt.commentsDisabled, style = MaterialTheme.typography.labelSmall, color = EstuaryColors.TextSecondary)
                    } else if (comments.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            comments.take(20).forEach { comment ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0x880A243D), EstuaryShapes.RowItem)
                                        .border(1.dp, EstuaryColors.SoftWhiteBorder, EstuaryShapes.RowItem)
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    if (comment.authorAvatarUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = comment.authorAvatarUrl,
                                            contentDescription = comment.authorName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(28.dp).clip(CircleShape)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = comment.authorName,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = EstuaryColors.AccentBright,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (comment.publishedText.isNotBlank()) {
                                                Text(
                                                    text = comment.publishedText,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = EstuaryColors.TextSecondary
                                                )
                                            }
                                            if (comment.isPinned) {
                                                Text("📌", style = MaterialTheme.typography.labelSmall)
                                            }
                                            if (comment.isHeartedByUploader) {
                                                Text("❤️", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                        Text(
                                            text = comment.text,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = EstuaryColors.TextPrimary,
                                            maxLines = 5,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (comment.likeCount > 0) {
                                            Text(
                                                text = "👍 ${formatYouTubeCount(comment.likeCount.toLong())}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = EstuaryColors.TextSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Footer: uniform equal-height action buttons
                HorizontalDivider(color = EstuaryColors.SoftWhiteBorder)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    YouTubeModalButton(
                        text = common.close,
                        onClick = onDismiss
                    )
                    YouTubeModalButton(
                        text = common.play,
                        isPrimary = true,
                        icon = Icons.Default.PlayArrow,
                        modifier = Modifier.focusRequester(playFocusRequester),
                        onClick = { onPlay(selectedQuality, 0) }
                    )
                }
            }
        }
    }
}
