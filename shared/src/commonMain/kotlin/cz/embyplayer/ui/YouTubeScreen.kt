package cz.embyplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import cz.embyplayer.youtube.YouTubeChannelItem
import cz.embyplayer.youtube.YouTubeComment
import cz.embyplayer.youtube.YouTubeController
import cz.embyplayer.youtube.YouTubeDislikeInfo
import cz.embyplayer.youtube.YouTubeQualityOption
import cz.embyplayer.youtube.YouTubeSponsorSegment
import cz.embyplayer.youtube.YouTubeStreamInfo
import cz.embyplayer.youtube.YouTubeTab
import cz.embyplayer.youtube.YouTubeTrendingCategory
import cz.embyplayer.youtube.YouTubeUiState
import cz.embyplayer.youtube.YouTubeVideoItem
import cz.embyplayer.youtube.formatYouTubeCount
import cz.embyplayer.youtube.formatYouTubeDuration
import cz.embyplayer.youtube.formatYouTubeViews

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YouTubeScreen(
    state: YouTubeUiState,
    controller: YouTubeController,
    voiceSearchSupported: Boolean = false,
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + tabs
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (state.selectedChannel != null) {
                    IconButton(
                        onClick = { controller.closeChannel() },
                        modifier = Modifier
                            .size(36.dp)
                            .estuaryFocusBorder(shape = EstuaryShapes.Button)
                            .background(EstuaryColors.SurfaceGlass, EstuaryShapes.Button)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Zpět z kanálu",
                            tint = EstuaryColors.TextPrimary
                        )
                    }
                    Text(
                        text = state.selectedChannel.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = EstuaryColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = "YouTube",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = EstuaryColors.TextPrimary
                    )
                    EstuaryBadge(
                        text = "Max ${state.localState.maxQualityHeight}p",
                        containerColor = EstuaryColors.Accent.copy(alpha = 0.25f),
                        contentColor = EstuaryColors.AccentBright
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EstuaryFilterChip(
                    selected = state.localState.sponsorBlockEnabled,
                    onClick = { controller.toggleSponsorBlock() },
                    label = if (state.localState.sponsorBlockEnabled) "SponsorBlock ✓" else "SponsorBlock"
                )
                EstuaryFilterChip(
                    selected = state.localState.hideShorts,
                    onClick = { controller.toggleHideShorts() },
                    label = if (state.localState.hideShorts) "Shorts skryté" else "Zobrazit Shorts"
                )
                IconButton(
                    onClick = {
                        when {
                            state.selectedChannel != null -> controller.openChannel(state.selectedChannel.url)
                            state.activeTab == YouTubeTab.SEARCH && state.searchQuery.isNotBlank() -> controller.search(state.searchQuery)
                            else -> controller.loadTrending(force = true)
                        }
                    },
                    modifier = Modifier
                        .size(36.dp)
                        .estuaryFocusBorder(shape = EstuaryShapes.Button)
                        .background(EstuaryColors.SurfaceElevated, EstuaryShapes.Button)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Obnovit",
                        tint = EstuaryColors.TextPrimary
                    )
                }
            }
        }

        // Tabs + quality picker when not inside channel
        if (state.selectedChannel == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                YouTubeTab.entries.forEachIndexed { idx, tab ->
                    val selected = state.activeTab == tab
                    val shape = RoundedCornerShape(8.dp)
                    Box(
                        modifier = Modifier
                            .then(if (idx == 0) Modifier.focusRequester(firstFocusRequester) else Modifier)
                            .onKeyEvent { ev ->
                                if (idx == 0 && ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft) {
                                    onExitLeftToSidebar()
                                    true
                                } else false
                            }
                            .clip(shape)
                            .background(if (selected) EstuaryColors.Accent else EstuaryColors.SurfaceElevated, shape)
                            .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.03f)
                            .clickable { controller.selectTab(tab) }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else EstuaryColors.TextSecondary
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                listOf(720, 1080, 1440, 2160).forEach { q ->
                    EstuaryFilterChip(
                        selected = state.localState.maxQualityHeight == q,
                        onClick = { controller.setMaxQualityHeight(q) },
                        label = "${q}p"
                    )
                }
            }
            if (state.activeTab == YouTubeTab.TRENDING) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    YouTubeTrendingCategory.entries.forEach { cat ->
                        EstuaryFilterChip(
                            selected = state.trendingCategory == cat,
                            onClick = { controller.selectTrendingCategory(cat) },
                            label = cat.label
                        )
                    }
                }
            }
        }

        // Search input row
        if (state.selectedChannel == null && state.activeTab == YouTubeTab.SEARCH) {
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
                    label = "Hledat na YouTube",
                    placeholder = "Název videa, kanálu nebo téma…",
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
                EstuaryActionButton(
                    text = "Hledat",
                    isPrimary = true,
                    onClick = { controller.search() },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
                )
                if (voiceSearchSupported && onVoiceSearch != null) {
                    IconButton(
                        onClick = onVoiceSearch,
                        modifier = Modifier
                            .size(44.dp)
                            .estuaryFocusBorder(shape = EstuaryShapes.Button)
                            .background(EstuaryColors.SurfaceElevated, EstuaryShapes.Button)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = "Hlasem", tint = EstuaryColors.AccentBright)
                    }
                }
            }
        }

        if (state.isLoading || state.isResolvingVideo) {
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
                    text = if (isSubscribed) "Odebíráno ✓" else "Odebírat",
                    isPrimary = !isSubscribed,
                    onClick = { controller.toggleSubscribe(channel) },
                    leadingIcon = { Icon(Icons.Default.Subscriptions, contentDescription = null) }
                )
            }
        }

        // Subscriptions tab (local channels)
        if (state.selectedChannel == null && state.activeTab == YouTubeTab.SUBSCRIPTIONS) {
            if (state.localState.subscribedChannels.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Zatím neodebíráš žádné kanály. Otevři jakékoli video nebo kanál a klepni na „Odebírat“ (ukládá se lokálně bez Google účtu).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = EstuaryColors.TextSecondary
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 240.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(state.localState.subscribedChannels, key = { it.url }) { ch ->
                        val shape = RoundedCornerShape(10.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(EstuaryColors.Surface, shape)
                                .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.02f)
                                .clickable { controller.openChannel(ch.url) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (ch.avatarUrl.isNotBlank()) {
                                AsyncImage(
                                    model = ch.avatarUrl,
                                    contentDescription = ch.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(48.dp).clip(CircleShape)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(EstuaryColors.Accent.copy(alpha = 0.25f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Subscriptions, contentDescription = null, tint = EstuaryColors.AccentBright)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ch.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = EstuaryColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Otevřít videa kanálu",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EstuaryColors.TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Video grid for Trending / Search / History / Channel
            val videos = remember(state.selectedChannel, state.activeTab, state.trendingVideos, state.searchResults, state.channelVideos, state.localState.watchHistory, state.localState.hideShorts) {
                val raw = when {
                    state.selectedChannel != null -> state.channelVideos
                    state.activeTab == YouTubeTab.TRENDING -> state.trendingVideos
                    state.activeTab == YouTubeTab.SEARCH -> state.searchResults
                    state.activeTab == YouTubeTab.HISTORY -> state.localState.watchHistory
                    else -> emptyList()
                }
                filterShorts(raw)
            }

            if (state.selectedChannel == null && state.activeTab == YouTubeTab.HISTORY && state.localState.watchHistory.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    EstuaryActionButton(
                        text = "Vymazat historii",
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
                            state.activeTab == YouTubeTab.SEARCH && state.searchQuery.isBlank() ->
                                "Zadej dotaz výše a klepni na „Hledat“."
                            state.activeTab == YouTubeTab.HISTORY ->
                                "Historie sledování je zatím prázdná."
                            else -> "Žádná videa nenalezena."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = EstuaryColors.TextSecondary
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(videos, key = { "${it.id}_${it.url}" }) { video ->
                        YouTubeVideoCard(
                            video = video,
                            onClick = { controller.openVideoDetail(video) }
                        )
                    }
                }
            }
        }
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
            onOpenRelated = { related -> controller.openVideoDetail(related) },
            onDismiss = { controller.closeVideoDetail() }
        )
    }
}

@Composable
private fun YouTubeVideoCard(
    video: YouTubeVideoItem,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(EstuaryColors.Surface, shape)
            .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.03f)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black)
        ) {
            if (video.thumbnailUrl.isNotBlank()) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            val durationLabel = formatYouTubeDuration(video.durationSeconds, video.isLive)
            if (durationLabel.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .background(
                            if (video.isLive) Color(0xFFD32F2F) else Color(0xCC000000),
                            RoundedCornerShape(4.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = durationLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = EstuaryColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (video.uploaderName.isNotBlank()) {
                Text(
                    text = video.uploaderName,
                    style = MaterialTheme.typography.labelMedium,
                    color = EstuaryColors.AccentBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val meta = listOf(
                formatYouTubeViews(video.viewCount),
                video.uploadDateText
            ).filter { it.isNotBlank() }.joinToString(" • ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = EstuaryColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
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
    onDismiss: () -> Unit
) {
    var selectedQuality by remember(info.video.id, maxPreferredHeight) {
        mutableStateOf(
            info.availableQualities.firstOrNull { it.height in 1..maxPreferredHeight }
                ?: info.availableQualities.lastOrNull()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EstuaryColors.SurfaceSolid,
        title = {
            Text(
                text = info.video.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = EstuaryColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black)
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
                                .padding(8.dp)
                                .background(Color(0xBB000000), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "CC (${info.subtitles.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }

                // Channel & subscribe row
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (info.video.uploaderName.isNotBlank()) {
                        EstuaryActionButton(
                            text = info.video.uploaderName,
                            isPrimary = false,
                            onClick = onOpenChannel
                        )
                        EstuaryActionButton(
                            text = if (isSubscribed) "Odebíráno ✓" else "Odebírat",
                            isPrimary = false,
                            onClick = onToggleSubscribe
                        )
                    }
                }

                val stats = listOf(
                    formatYouTubeViews(info.video.viewCount),
                    info.video.uploadDateText,
                    formatYouTubeDuration(info.video.durationSeconds, info.video.isLive)
                ).filter { it.isNotBlank() }.joinToString(" • ")
                if (stats.isNotBlank()) {
                    Text(
                        text = stats,
                        style = MaterialTheme.typography.labelSmall,
                        color = EstuaryColors.TextSecondary
                    )
                }

                // Likes / Return YouTube Dislike + SponsorBlock badges
                val likes = dislikeInfo?.likes ?: info.likeCount
                val dislikes = dislikeInfo?.dislikes ?: -1L
                if (likes >= 0L || dislikes >= 0L || sponsorSegments.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (likes >= 0L) {
                            Row(
                                modifier = Modifier
                                    .background(EstuaryColors.SurfaceElevated, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.ThumbUp, contentDescription = null, tint = EstuaryColors.AccentBright, modifier = Modifier.size(14.dp))
                                Text(formatYouTubeCount(likes), style = MaterialTheme.typography.labelSmall, color = EstuaryColors.TextPrimary)
                            }
                        }
                        if (dislikes >= 0L) {
                            Row(
                                modifier = Modifier
                                    .background(EstuaryColors.SurfaceElevated, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.ThumbDown, contentDescription = null, tint = EstuaryColors.TextSecondary, modifier = Modifier.size(14.dp))
                                Text(formatYouTubeCount(dislikes), style = MaterialTheme.typography.labelSmall, color = EstuaryColors.TextSecondary)
                            }
                        }
                        if (sponsorSegments.isNotEmpty()) {
                            EstuaryBadge(
                                text = "SponsorBlock: ${sponsorSegments.size} segmentů",
                                containerColor = EstuaryColors.Success.copy(alpha = 0.22f),
                                contentColor = EstuaryColors.Success
                            )
                        }
                    }
                }

                // Quality chips
                if (!info.isHls && info.availableQualities.isNotEmpty()) {
                    Text(
                        text = "Kvalita streamu",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        info.availableQualities.forEach { q ->
                            EstuaryFilterChip(
                                selected = selectedQuality == q,
                                onClick = { selectedQuality = q },
                                label = q.label
                            )
                        }
                    }
                } else if (info.isHls) {
                    Text(
                        text = "Živý přenos (HLS)",
                        style = MaterialTheme.typography.labelLarge,
                        color = EstuaryColors.AccentBright
                    )
                }

                // Chapters
                if (info.chapters.isNotEmpty()) {
                    HorizontalDivider(color = EstuaryColors.BorderSubtle)
                    Text(
                        text = "Kapitoly (${info.chapters.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        info.chapters.take(12).forEach { ch ->
                            EstuaryFilterChip(
                                selected = false,
                                onClick = { onPlay(selectedQuality, ch.startSeconds) },
                                label = "${formatYouTubeDuration(ch.startSeconds.toLong())} ${ch.title.take(22)}"
                            )
                        }
                    }
                }

                if (info.description.isNotBlank()) {
                    HorizontalDivider(color = EstuaryColors.BorderSubtle)
                    Text(
                        text = info.description.take(450),
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (info.relatedVideos.isNotEmpty()) {
                    HorizontalDivider(color = EstuaryColors.BorderSubtle)
                    Text(
                        text = "Související videa",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(info.relatedVideos.take(10), key = { it.id }) { rel ->
                            Box(
                                modifier = Modifier
                                    .width(156.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(EstuaryColors.SurfaceElevated)
                                    .estuaryFocusBorder(shape = RoundedCornerShape(8.dp))
                                    .clickable { onOpenRelated(rel) }
                                    .padding(6.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (rel.thumbnailUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = rel.thumbnailUrl,
                                            contentDescription = rel.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(16f / 9f)
                                                .clip(RoundedCornerShape(6.dp))
                                        )
                                    }
                                    Text(
                                        text = rel.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EstuaryColors.TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Comments section (lazy loaded)
                HorizontalDivider(color = EstuaryColors.BorderSubtle)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (commentsLoaded && comments.isNotEmpty()) "Komentáře (${comments.size})" else "Komentáře",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextPrimary
                    )
                    if (!commentsLoaded && !isLoadingComments) {
                        EstuaryActionButton(
                            text = "Načíst komentáře",
                            isPrimary = false,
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
                        Text("Načítám komentáře…", style = MaterialTheme.typography.labelSmall, color = EstuaryColors.TextSecondary)
                    }
                } else if (!commentsError.isNullOrBlank()) {
                    Text(commentsError, style = MaterialTheme.typography.labelSmall, color = EstuaryColors.Error)
                } else if (commentsLoaded && comments.isEmpty()) {
                    Text("Komentáře jsou vypnuté nebo prázdné.", style = MaterialTheme.typography.labelSmall, color = EstuaryColors.TextSecondary)
                } else if (comments.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        comments.take(20).forEach { comment ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(EstuaryColors.SurfaceElevated, RoundedCornerShape(8.dp))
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
        },
        confirmButton = {
            EstuaryActionButton(
                text = "Přehrát",
                isPrimary = true,
                onClick = { onPlay(selectedQuality, 0) },
                leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null) }
            )
        },
        dismissButton = {
            EstuaryActionButton(
                text = "Zavřít",
                isPrimary = false,
                onClick = onDismiss
            )
        }
    )
}
