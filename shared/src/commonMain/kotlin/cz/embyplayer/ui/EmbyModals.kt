package cz.embyplayer.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import cz.embyplayer.emby.EmbyApiClient
import cz.embyplayer.i18n.LocalAppStrings
import cz.embyplayer.model.EmbyItem
import cz.embyplayer.model.EmbyMediaSource
import cz.embyplayer.model.ServerSession
import cz.embyplayer.model.formatHdrLabel
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import cz.embyplayer.state.AiAssistantUiState
import cz.embyplayer.state.AiChatMessage
import cz.embyplayer.state.AiRecommendationItem
import cz.embyplayer.storage.DownloadStatus
import cz.embyplayer.storage.OfflineDownloadItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

@Composable
fun KodiStreamSelectionDialog(
    item: EmbyItem,
    onSelectSource: (EmbyMediaSource) -> Unit,
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }
    var closeFocused by remember { mutableStateOf(false) }
    LaunchedEffect(item.id) {
        runCatching { firstFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xBA020912))
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.Back)) {
                    onDismiss()
                    true
                } else {
                    false
                }
            }
            .pointerInput(Unit) { detectTapGestures { onDismiss() } },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = EstuaryColors.SidebarBackground,
            shape = EstuaryShapes.Dialog,
            shadowElevation = 20.dp,
            border = BorderStroke(1.5.dp, Color(0x55A8DEFF)),
            modifier = Modifier
                .widthIn(min = 340.dp, max = 660.dp)
                .fillMaxWidth(0.88f)
                .heightIn(max = 560.dp)
                .pointerInput(Unit) { detectTapGestures { /* consume */ } }
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(EstuaryColors.BannerGradientStart, EstuaryColors.BannerGradientEnd)
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Vybrat verzi / stream",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                        Text(
                            text = item.name,
                            color = Color(0xFFE0F2FE),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .focusRequester(closeFocus)
                            .focusProperties { down = firstFocus }
                            .onFocusChanged { closeFocused = it.isFocused || it.hasFocus }
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                                    runCatching { firstFocus.requestFocus() }.getOrDefault(false)
                                } else {
                                    false
                                }
                            }
                            .background(if (closeFocused) EstuaryColors.Accent else Color.Transparent, CircleShape)
                            .estuaryFocusBorder(shape = CircleShape)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = LocalAppStrings.current.common.close, tint = Color.White)
                    }
                }

                val streamListState = rememberLazyListState()
                LazyColumn(
                    state = streamListState,
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false).mouseVerticalScroll(streamListState),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(item.mediaSources, key = { idx, src -> "${src.id}-$idx" }) { idx, src ->
                        var focused by remember { mutableStateOf(false) }
                        val video = src.mediaStreams.firstOrNull { it.type == "Video" }
                        val audioList = src.mediaStreams.filter { it.type == "Audio" }
                        val subCount = src.mediaStreams.count { it.type == "Subtitle" }
                        val bitrateMbps = src.bitrate?.let { "${((it / 1_000_000.0) * 10).toInt() / 10.0} Mbps" }
                        val details = listOfNotNull(
                            src.container?.uppercase(),
                            video?.let { v ->
                                val res = when {
                                    (v.width ?: 0) >= 3800 -> "4K UHD"
                                    (v.width ?: 0) >= 1900 -> "1080p"
                                    (v.width ?: 0) >= 1260 -> "720p"
                                    else -> v.height?.let { "${it}p" }
                                }
                                listOfNotNull(res, v.codec?.uppercase(), formatHdrLabel(v)).joinToString(" ")
                            }?.takeIf { it.isNotBlank() },
                            bitrateMbps,
                            if (audioList.isNotEmpty()) "${audioList.size}x Audio" else null,
                            if (subCount > 0) "${subCount}x Titulky" else null
                        ).joinToString(" • ")

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (idx == 0) {
                                        Modifier
                                            .focusRequester(firstFocus)
                                            .focusProperties { up = closeFocus }
                                            .onPreviewKeyEvent { ev ->
                                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp) {
                                                    runCatching { closeFocus.requestFocus() }.getOrDefault(false)
                                                } else {
                                                    false
                                                }
                                            }
                                    } else {
                                        Modifier
                                    }
                                )
                                .onFocusChanged { focused = it.isFocused || it.hasFocus }
                                .background(if (focused) EstuaryColors.Accent else Color.Transparent)
                                .clickable { onSelectSource(src) }
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = if (focused) Color.White else EstuaryColors.AccentBright
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = src.name.ifBlank { "Stream #${idx + 1}" },
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (details.isNotBlank()) {
                                    Text(
                                        text = details,
                                        color = if (focused) Color(0xFFE0F7FF) else EstuaryColors.TextSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = EstuaryColors.BorderSubtle)
                    }
                }
            }
        }
    }
}

@Composable
fun KodiResumeChoiceDialog(
    item: EmbyItem,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(item.id) {
        runCatching { firstFocus.requestFocus() }
    }

    val timeLabel = formatDurationMs(item.resumePositionMs)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xBA020912))
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.Back)) {
                    onDismiss()
                    true
                } else {
                    false
                }
            }
            .pointerInput(Unit) { detectTapGestures { onDismiss() } },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = EstuaryColors.SidebarBackground,
            shape = EstuaryShapes.Dialog,
            shadowElevation = 20.dp,
            border = BorderStroke(1.5.dp, Color(0x55A8DEFF)),
            modifier = Modifier
                .widthIn(min = 300.dp, max = 460.dp)
                .fillMaxWidth(0.84f)
                .pointerInput(Unit) { detectTapGestures { /* consume */ } }
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup()
        ) {
            Column {
                val m = LocalAppStrings.current.modals
                val c = LocalAppStrings.current.common
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(EstuaryColors.BannerGradientStart, EstuaryColors.BannerGradientEnd)
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = m.resumeTitle,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                    Text(
                        text = item.name,
                        color = Color(0xFFE0F2FE),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    KodiContextMenuRow(
                        label = m.resumeFrom(timeLabel),
                        icon = Icons.Default.PlayArrow,
                        modifier = Modifier.focusRequester(firstFocus),
                        onClick = onResume
                    )
                    KodiContextMenuRow(
                        label = m.playFromStart,
                        icon = Icons.Default.Replay,
                        onClick = onRestart
                    )
                    HorizontalDivider(color = EstuaryColors.BorderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                    KodiContextMenuRow(
                        label = c.cancel,
                        icon = Icons.Default.Close,
                        onClick = onDismiss
                    )
                }
            }
        }
    }
}

@Composable
fun KodiContextMenuDialog(
    item: EmbyItem,
    onPlay: (resumeFromSaved: Boolean) -> Unit,
    onSelectStream: (() -> Unit)?,
    onOpenSeriesFolder: (() -> Unit)? = null,
    onToggleWatched: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShowDetailedInfo: () -> Unit,
    offlineDownload: OfflineDownloadItem? = null,
    onStartDownload: (() -> Unit)? = null,
    onCancelOrDeleteDownload: (() -> Unit)? = null,
    onPlayOfflineDownload: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    var ignoreHeldConfirm by remember(item.id) { mutableStateOf(ContextMenuGuard.consumeOpenedByLongPress()) }
    var lastHeldDownMark by remember(item.id) { mutableStateOf(TimeSource.Monotonic.markNow()) }

    LaunchedEffect(item.id) {
        runCatching { firstFocus.requestFocus() }
    }

    DisposableEffect(Unit) {
        onDispose { ContextMenuGuard.clear() }
    }

    val isPlayed = item.userData?.played == true
    val isFavorite = item.userData?.isFavorite == true
    val isPlayable = !item.type.equals("Series", true) &&
        !item.type.equals("Season", true) &&
        !item.type.equals("BoxSet", true) &&
        !item.type.equals("Folder", true)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAD020912))
            .onPreviewKeyEvent { ev ->
                val isConfirmKey = ev.key == Key.Enter ||
                    ev.key == Key.NumPadEnter ||
                    ev.key == Key.DirectionCenter
                if (isConfirmKey) {
                    when (ev.type) {
                        KeyEventType.KeyDown -> {
                            if (isRepeatKeyEvent(ev)) {
                                // Always swallow auto-repeat KeyDown from a held confirm key,
                                // even if cold first-time dialog composition took > 400 ms.
                                lastHeldDownMark = TimeSource.Monotonic.markNow()
                                true
                            } else if (ignoreHeldConfirm &&
                                ContextMenuGuard.isConfirmStillHeld &&
                                lastHeldDownMark.elapsedNow() <= 1500.milliseconds
                            ) {
                                lastHeldDownMark = TimeSource.Monotonic.markNow()
                                true
                            } else {
                                ignoreHeldConfirm = false
                                ContextMenuGuard.clear()
                                false
                            }
                        }
                        KeyEventType.KeyUp -> {
                            if (ignoreHeldConfirm) {
                                ignoreHeldConfirm = false
                                ContextMenuGuard.clear()
                                true
                            } else {
                                false
                            }
                        }
                        else -> false
                    }
                } else if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.Back)) {
                    onDismiss()
                    true
                } else {
                    false
                }
            }
            .pointerInput(Unit) { detectTapGestures { onDismiss() } },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = EstuaryColors.SidebarBackground,
            shape = EstuaryShapes.Dialog,
            shadowElevation = 20.dp,
            border = BorderStroke(1.5.dp, Color(0x55A8DEFF)),
            modifier = Modifier
                .widthIn(min = 300.dp, max = 440.dp)
                .fillMaxWidth(0.82f)
                .pointerInput(Unit) { detectTapGestures { /* consume */ } }
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup()
        ) {
            Column {
                val strings = LocalAppStrings.current
                val m = strings.modals
                val d = strings.detail
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(EstuaryColors.BannerGradientStart, EstuaryColors.BannerGradientEnd)
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = item.name,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = listOfNotNull(
                        item.seriesName,
                        item.productionYear?.toString(),
                        if (item.resumePositionMs > 5_000L) m.inProgressAt(formatDurationMs(item.resumePositionMs)) else null
                    ).joinToString(" • ")
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            color = Color(0xFFE0F2FE),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    if (item.resumePositionMs > 5_000L && isPlayable) {
                        KodiContextMenuRow(
                            label = d.resume(formatDurationMs(item.resumePositionMs)),
                            icon = Icons.Default.PlayArrow,
                            modifier = Modifier.focusRequester(firstFocus),
                            onClick = { onPlay(true) }
                        )
                        KodiContextMenuRow(
                            label = m.playFromStart,
                            icon = Icons.Default.Replay,
                            onClick = { onPlay(false) }
                        )
                    } else {
                        KodiContextMenuRow(
                            label = if (item.type.equals("Series", true)) d.playNextEpisode else d.play,
                            icon = Icons.Default.PlayArrow,
                            modifier = Modifier.focusRequester(firstFocus),
                            onClick = { onPlay(true) }
                        )
                    }

                    if (onSelectStream != null) {
                        KodiContextMenuRow(
                            label = m.selectStreamVersion(item.mediaSources.size),
                            icon = Icons.Default.Layers,
                            onClick = onSelectStream
                        )
                    }

                    if (onOpenSeriesFolder != null) {
                        KodiContextMenuRow(
                            label = m.openSeriesFolder,
                            icon = Icons.Default.Folder,
                            onClick = onOpenSeriesFolder
                        )
                    }

                    KodiContextMenuRow(
                        label = if (isPlayed) m.markUnwatched else m.markWatched,
                        icon = if (isPlayed) Icons.Default.RadioButtonUnchecked else Icons.Default.CheckCircle,
                        onClick = {
                            onToggleWatched()
                            onDismiss()
                        }
                    )

                    KodiContextMenuRow(
                        label = if (isFavorite) m.removeFromFavorites else m.addToFavorites,
                        icon = if (isFavorite) Icons.Default.FavoriteBorder else Icons.Default.Favorite,
                        onClick = {
                            onToggleFavorite()
                            onDismiss()
                        }
                    )

                    KodiContextMenuRow(
                        label = m.detailedInfo,
                        icon = Icons.Default.Info,
                        onClick = onShowDetailedInfo
                    )

                    if (item.type.equals("Movie", ignoreCase = true) || item.type.equals("Episode", ignoreCase = true)) {
                        when (offlineDownload?.status) {
                            DownloadStatus.DOWNLOADING -> if (onCancelOrDeleteDownload != null) {
                                val pct = (offlineDownload.progressFraction * 100).toInt()
                                KodiContextMenuRow(
                                    label = if (offlineDownload.totalBytes > 0L) d.downloadingCancelPct(pct) else d.downloadingCancel,
                                    icon = Icons.Default.Download,
                                    onClick = {
                                        onCancelOrDeleteDownload()
                                        onDismiss()
                                    }
                                )
                            }
                            DownloadStatus.COMPLETED -> {
                                if (onPlayOfflineDownload != null) {
                                    KodiContextMenuRow(
                                        label = d.playOffline,
                                        icon = Icons.Default.CheckCircle,
                                        onClick = {
                                            onPlayOfflineDownload()
                                            onDismiss()
                                        }
                                    )
                                }
                                if (onCancelOrDeleteDownload != null) {
                                    KodiContextMenuRow(
                                        label = d.deleteDownloaded,
                                        icon = Icons.Default.DeleteOutline,
                                        onClick = {
                                            onCancelOrDeleteDownload()
                                            onDismiss()
                                        }
                                    )
                                }
                            }
                            else -> if (onStartDownload != null) {
                                KodiContextMenuRow(
                                    label = d.downloadOffline,
                                    icon = Icons.Default.Download,
                                    onClick = {
                                        onStartDownload()
                                        onDismiss()
                                    }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = EstuaryColors.BorderSubtle, modifier = Modifier.padding(vertical = 4.dp))

                    KodiContextMenuRow(
                        label = strings.common.close,
                        icon = Icons.Default.Close,
                        onClick = onDismiss
                    )
                }
            }
        }
    }
}

@Composable
internal fun KodiContextMenuRow(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    iconTint: Color = EstuaryColors.AccentBright,
    textColor: Color = Color.White,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .background(if (focused) EstuaryColors.Accent else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (focused) Color.White else iconTint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            color = if (focused) Color.White else textColor,
            fontSize = 15.sp,
            fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KodiDetailedInfoDialog(
    item: EmbyItem,
    isLoading: Boolean,
    session: ServerSession,
    apiClient: EmbyApiClient,
    onPlay: (EmbyItem, Boolean) -> Unit,
    onSelectMediaSourceAndPlay: (EmbyItem, String) -> Unit,
    onToggleWatched: (EmbyItem) -> Unit,
    onToggleFavorite: (EmbyItem) -> Unit,
    onDismiss: () -> Unit
) {
    val closeFocus = remember { FocusRequester() }
    val overviewFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val tryFocus: (FocusRequester) -> Boolean = { req ->
        runCatching { req.requestFocus() }.getOrDefault(false)
    }
    val hasOverviewText = !item.overview.isNullOrBlank()
    val detailScope = rememberCoroutineScope()
    val overviewScrollState = rememberScrollState()
    var isOverviewFocused by remember { mutableStateOf(false) }

    LaunchedEffect(item.id) {
        overviewScrollState.scrollTo(0)
        runCatching { closeFocus.requestFocus() }
    }

    val isPlayed = item.userData?.played == true
    val isFavorite = item.userData?.isFavorite == true
    val summary = item.primaryMediaSummary()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC020912))
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.Back)) {
                    onDismiss()
                    true
                } else {
                    false
                }
            }
            .pointerInput(Unit) { detectTapGestures { onDismiss() } },
        contentAlignment = Alignment.Center
    ) {
        val compact = maxWidth < 740.dp
        val shortHeight = maxHeight < 520.dp
        val compactTvHeight = !shortHeight && maxHeight < 620.dp

        Surface(
            color = EstuaryColors.SidebarBackground,
            shape = EstuaryShapes.Dialog,
            shadowElevation = 20.dp,
            border = BorderStroke(1.5.dp, Color(0x55A8DEFF)),
            modifier = Modifier
                .widthIn(max = 1040.dp)
                .fillMaxWidth(0.92f)
                .fillMaxHeight(if (shortHeight) 0.94f else 0.88f)
                .pointerInput(Unit) { detectTapGestures { /* consume */ } }
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(EstuaryColors.BannerGradientStart, EstuaryColors.BannerGradientEnd)
                            )
                        )
                        .padding(
                            horizontal = if (shortHeight) 16.dp else 20.dp,
                            vertical = if (shortHeight) 8.dp else 12.dp
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.name,
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!item.originalTitle.isNullOrBlank() && item.originalTitle != item.name) {
                            Text(
                                text = item.originalTitle,
                                color = Color(0xFFE0F2FE),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        }
                        var closeFocused by remember { mutableStateOf(false) }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .focusRequester(closeFocus)
                                .onFocusChanged { closeFocused = it.isFocused || it.hasFocus }
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                                        if (hasOverviewText && tryFocus(overviewFocus)) {
                                            true
                                        } else {
                                            tryFocus(playFocus)
                                        }
                                    } else {
                                        false
                                    }
                                }
                                .clip(CircleShape)
                                .background(if (closeFocused) EstuaryColors.Accent.copy(alpha = 0.85f) else Color.Transparent)
                                .estuaryFocusBorder(shape = CircleShape, scaleOnFocus = 1.06f)
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Close, contentDescription = LocalAppStrings.current.common.close, tint = Color.White)
                        }
                    }
                }

                // Body
                val posterUrl = apiClient.primaryImageUrl(session, item, maxWidth = 520)
                val infoScrollState = rememberScrollState()
                val infoContent: @Composable (Modifier) -> Unit = { bodyMod ->
                    Column(
                        modifier = bodyMod
                            .mouseVerticalScroll(infoScrollState)
                            .verticalScroll(infoScrollState)
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(if (shortHeight) 10.dp else 14.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item.productionYear?.let { EstuaryBadge(it.toString()) }
                            item.officialRating?.takeIf { it.isNotBlank() }?.let { EstuaryBadge(it) }
                            item.communityRating?.let {
                                EstuaryBadge("★ ${(it * 10).toInt() / 10.0}", contentColor = EstuaryColors.Gold)
                            }
                            if (item.durationMs > 0L) {
                                EstuaryBadge(formatDurationMs(item.durationMs))
                            }
                            summary?.resolutionLabel?.let {
                                EstuaryBadge(it, containerColor = EstuaryColors.Accent.copy(alpha = 0.28f), contentColor = EstuaryColors.AccentBright)
                            }
                            summary?.videoCodec?.let { EstuaryBadge(it) }
                            summary?.hdrLabel?.let { hdr ->
                                val style = hdrBadgeStyle(hdr)
                                EstuaryBadge(
                                    text = hdr,
                                    containerColor = style.containerColor,
                                    contentColor = style.contentColor,
                                    borderColor = style.borderColor
                                )
                            }
                            val audioBadge = listOfNotNull(summary?.audioCodec, summary?.audioChannels).joinToString(" ")
                            if (audioBadge.isNotBlank()) EstuaryBadge(audioBadge)
                        }

                        if (item.genres.isNotEmpty()) {
                            Text(
                                text = item.genres.joinToString(" • "),
                                color = EstuaryColors.AccentBright,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        val strings = LocalAppStrings.current
                        val m = strings.modals
                        val d = strings.detail
                        val overviewText = item.overview?.takeIf { it.isNotBlank() } ?: m.noMoreInfo
                        LaunchedEffect(item.id, overviewScrollState.maxValue, isOverviewFocused) {
                            if (isOverviewFocused || overviewScrollState.maxValue <= 8) return@LaunchedEffect
                            delay(3200L)
                            while (!isOverviewFocused && overviewScrollState.maxValue > 8) {
                                while (overviewScrollState.isScrollInProgress) {
                                    delay(400L)
                                }
                                val maxVal = overviewScrollState.maxValue
                                if (maxVal <= 8 || isOverviewFocused) break
                                val remaining = (maxVal - overviewScrollState.value).coerceAtLeast(0)
                                if (remaining > 0) {
                                    val durationMs = ((remaining / 26f) * 1000f).toInt().coerceIn(2200, 60000)
                                    overviewScrollState.animateScrollTo(
                                        maxVal,
                                        animationSpec = tween(durationMillis = durationMs, easing = androidx.compose.animation.core.LinearEasing)
                                    )
                                }
                                delay(2400L)
                                if (isOverviewFocused) break
                                overviewScrollState.animateScrollTo(0, animationSpec = tween(durationMillis = 650))
                                delay(3200L)
                            }
                        }
                        val overviewModifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = if (shortHeight) 84.dp else 185.dp)
                            .clip(EstuaryShapes.Card)
                            .then(
                                if (hasOverviewText) {
                                    Modifier
                                        .focusRequester(overviewFocus)
                                        .focusProperties {
                                            up = closeFocus
                                            previous = closeFocus
                                        }
                                        .revealTopOnFocus(infoScrollState)
                                        .onFocusChanged { isOverviewFocused = it.isFocused }
                                        .onPreviewKeyEvent { ev ->
                                            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                            when (ev.key) {
                                                Key.DirectionUp -> {
                                                    if (overviewScrollState.value > 2) {
                                                        detailScope.launch {
                                                            overviewScrollState.scrollTo(
                                                                (overviewScrollState.value - 120).coerceAtLeast(0)
                                                            )
                                                        }
                                                        true
                                                    } else {
                                                        tryFocus(closeFocus)
                                                    }
                                                }
                                                Key.DirectionDown -> {
                                                    if (overviewScrollState.value < overviewScrollState.maxValue - 2) {
                                                        detailScope.launch {
                                                            overviewScrollState.scrollTo(
                                                                (overviewScrollState.value + 120).coerceAtMost(overviewScrollState.maxValue)
                                                            )
                                                        }
                                                        true
                                                    } else {
                                                        tryFocus(playFocus)
                                                    }
                                                }
                                                else -> false
                                            }
                                        }
                                        .estuaryFocusBorder(shape = EstuaryShapes.Card, scaleOnFocus = 1.0f)
                                        .focusable()
                                        .background(
                                            if (isOverviewFocused) EstuaryColors.Surface.copy(alpha = 0.72f) else Color.Transparent,
                                            EstuaryShapes.Card
                                        )
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                } else {
                                    Modifier
                                }
                            )
                        Column(
                            modifier = overviewModifier
                                .mouseVerticalScroll(overviewScrollState)
                                .verticalScroll(overviewScrollState)
                        ) {
                            Text(
                                text = overviewText,
                                color = EstuaryColors.TextPrimary,
                                fontSize = 14.sp,
                                lineHeight = 20.sp
                            )
                        }

                        FlowRow(
                            modifier = Modifier
                                .revealTopOnFocus(infoScrollState)
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp) {
                                        detailScope.launch {
                                            if (infoScrollState.value > 0) {
                                                infoScrollState.animateScrollTo(0)
                                            }
                                        }
                                        if (hasOverviewText && tryFocus(overviewFocus)) {
                                            true
                                        } else {
                                            tryFocus(closeFocus)
                                        }
                                    } else {
                                        false
                                    }
                                },
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (item.resumePositionMs > 5_000L) {
                                EstuaryActionButton(
                                    text = d.resume(formatDurationMs(item.resumePositionMs)),
                                    isPrimary = true,
                                    onClick = { onPlay(item, true) },
                                    modifier = Modifier.focusRequester(playFocus),
                                    leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null) }
                                )
                                EstuaryActionButton(
                                    text = d.playFromStart,
                                    isPrimary = false,
                                    onClick = { onPlay(item, false) },
                                    leadingIcon = { Icon(Icons.Default.Replay, contentDescription = null) }
                                )
                            } else {
                                EstuaryActionButton(
                                    text = d.play,
                                    isPrimary = true,
                                    onClick = { onPlay(item, true) },
                                    modifier = Modifier.focusRequester(playFocus),
                                    leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null) }
                                )
                            }

                            EstuaryActionButton(
                                text = if (isPlayed) d.watched else d.markWatched,
                                isPrimary = false,
                                onClick = { onToggleWatched(item) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isPlayed) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (isPlayed) EstuaryColors.Success else Color.White
                                    )
                                }
                            )

                            EstuaryActionButton(
                                text = if (isFavorite) d.inFavorites else d.favorite,
                                isPrimary = false,
                                onClick = { onToggleFavorite(item) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = null,
                                        tint = if (isFavorite) EstuaryColors.Gold else Color.White
                                    )
                                }
                            )
                        }

                        if (item.mediaSources.isNotEmpty()) {
                            HorizontalDivider(color = EstuaryColors.BorderSubtle)
                            Text(
                                text = m.availableStreamsTitle(item.mediaSources.size),
                                color = EstuaryColors.AccentBright,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )

                            item.mediaSources.forEachIndexed { idx, src ->
                                val cardModifier = Modifier
                                    .fillMaxWidth()
                                    .clip(EstuaryShapes.Card)
                                    .then(
                                        if (item.mediaSources.size == 1) {
                                            Modifier
                                                .estuaryFocusBorder(shape = EstuaryShapes.Card, scaleOnFocus = 1.0f)
                                                .focusable()
                                        } else {
                                            Modifier.border(1.dp, EstuaryColors.BorderSubtle, EstuaryShapes.Card)
                                        }
                                    )
                                    .background(EstuaryColors.Surface, EstuaryShapes.Card)
                                    .padding(12.dp)
                                Column(
                                    modifier = cardModifier,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = src.name.ifBlank { LocalAppStrings.current.modals.versionNumber(idx + 1) },
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.mediaSources.size > 1) {
                                            EstuaryActionButton(
                                                text = LocalAppStrings.current.modals.playThisVersion,
                                                isPrimary = false,
                                                onClick = { onSelectMediaSourceAndPlay(item, src.id) }
                                            )
                                        }
                                    }

                                    if (!src.path.isNullOrBlank()) {
                                        Text(
                                            text = src.path,
                                            color = EstuaryColors.TextSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    val audioStreams = src.mediaStreams.filter { it.type == "Audio" }
                                    val subStreams = src.mediaStreams.filter { it.type == "Subtitle" }
                                    if (audioStreams.isNotEmpty()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Default.Audiotrack, contentDescription = null, tint = EstuaryColors.AccentBright, modifier = Modifier.size(15.dp))
                                            Text(
                                                text = audioStreams.joinToString(" | ") { it.label() },
                                                color = EstuaryColors.TextSecondary,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                    if (subStreams.isNotEmpty()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Default.Subtitles, contentDescription = null, tint = EstuaryColors.AccentBright, modifier = Modifier.size(15.dp))
                                            Text(
                                                text = subStreams.joinToString(" | ") { it.label() },
                                                color = EstuaryColors.TextSecondary,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (item.people.isNotEmpty()) {
                            HorizontalDivider(color = EstuaryColors.BorderSubtle)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(EstuaryShapes.Card)
                                    .estuaryFocusBorder(shape = EstuaryShapes.Card, scaleOnFocus = 1.0f)
                                    .focusable()
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = LocalAppStrings.current.modals.castAndCrewTitle,
                                    color = EstuaryColors.AccentBright,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    item.people.take(14).forEach { person ->
                                        Column(
                                            modifier = Modifier
                                                .width(145.dp)
                                                .clip(EstuaryShapes.RowItem)
                                                .background(EstuaryColors.Surface, EstuaryShapes.RowItem)
                                                .padding(8.dp)
                                        ) {
                                            Text(
                                                text = person.name,
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (!person.role.isNullOrBlank()) {
                                                Text(
                                                    text = person.role,
                                                    color = EstuaryColors.TextSecondary,
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (compact) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clipToBounds()
                            .padding(if (shortHeight) 12.dp else 16.dp),
                        verticalArrangement = Arrangement.spacedBy(if (shortHeight) 8.dp else 12.dp)
                    ) {
                        infoContent(Modifier.weight(1f).fillMaxWidth())
                        KodiMediaFlagsBar(item = item)
                    }
                } else {
                    val posterScrollState = rememberScrollState()
                    val posterWidth = when {
                        shortHeight -> 128.dp
                        compactTvHeight -> 180.dp
                        else -> 220.dp
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clipToBounds()
                            .padding(if (shortHeight) 12.dp else if (compactTvHeight) 16.dp else 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (shortHeight) 14.dp else 20.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .width(posterWidth)
                                .fillMaxHeight()
                                .mouseVerticalScroll(posterScrollState)
                                .verticalScroll(posterScrollState),
                            verticalArrangement = Arrangement.spacedBy(if (shortHeight) 8.dp else 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(if (item.type == "MusicAlbum") 1f else 2f / 3f)
                                    .clip(EstuaryShapes.Poster)
                                    .border(1.5.dp, Color(0x55A8DEFF), EstuaryShapes.Poster)
                                    .background(EstuaryColors.SurfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                if (posterUrl != null) {
                                    AsyncImage(
                                        model = posterUrl,
                                        contentDescription = item.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Default.Movie, contentDescription = null, tint = EstuaryColors.TextSecondary, modifier = Modifier.size(48.dp))
                                }
                            }
                            KodiMediaFlagsBar(
                                item = item,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }

                        infoContent(Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KodiAiAssistantDialog(
    state: AiAssistantUiState,
    session: ServerSession,
    apiClient: EmbyApiClient,
    voiceSearchSupported: Boolean,
    isVoiceListening: Boolean,
    onSubmitQuery: (String) -> Unit,
    onStartVoice: () -> Unit,
    onPlayItem: (EmbyItem) -> Unit,
    onOpenDetail: (EmbyItem) -> Unit,
    onOpenSettings: () -> Unit = {},
    isCovered: Boolean = false,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val inputFocusRequester = remember { FocusRequester() }
    val sendFocusRequester = remember { FocusRequester() }
    val voiceFocusRequester = remember { FocusRequester() }
    val firstPromptFocusRequester = remember { FocusRequester() }
    val playSpotlightFocusRequester = remember { FocusRequester() }
    val detailSpotlightFocusRequester = remember { FocusRequester() }
    val chatListFocusRequester = remember { FocusRequester() }
    val setupHeaderFocusRequester = remember { FocusRequester() }
    val clearHeaderFocusRequester = remember { FocusRequester() }
    val closeHeaderFocusRequester = remember { FocusRequester() }
    val rowFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val movieListState = rememberLazyListState()
    var inputText by remember { mutableStateOf("") }
    var selectedItemId by remember { mutableStateOf<String?>(null) }

    val recommendations = state.recommendations
    val selectedIndex = remember(recommendations, selectedItemId) {
        val idx = recommendations.indexOfFirst { it.item.id == selectedItemId }
        if (idx >= 0) idx else 0
    }
    val selectedRec = recommendations.getOrNull(selectedIndex)
    val backdropUrl = remember(selectedRec?.item?.id, session) {
        selectedRec?.item?.let { apiClient.backdropImageUrl(session, it, maxWidth = 1280) }
    }

    val recsSignature = remember(recommendations) {
        recommendations.joinToString(",") { it.item.id }
    }

    var returnFocusTarget by remember { mutableStateOf<String?>(null) }

    // Keep selected item valid when new recommendations arrive and move TV focus straight to movie list
    LaunchedEffect(recsSignature, state.isThinking) {
        if (recommendations.isNotEmpty()) {
            if (recommendations.none { it.item.id == selectedItemId }) {
                selectedItemId = recommendations.first().item.id
            }
            if (!isCovered && !state.isThinking) {
                withFrameNanos { }
                val firstId = recommendations.first().item.id
                val req = rowFocusRequesters.getOrPut(firstId) { FocusRequester() }
                runCatching { req.requestFocus() }
            }
        } else if (!isCovered && !state.isThinking && state.messages.isEmpty()) {
            withFrameNanos { }
            runCatching { inputFocusRequester.requestFocus() }
        }
    }

    val strings = LocalAppStrings.current
    val ai = strings.ai
    val quickPrompts = ai.quickPrompts
    val isKeyboardOpen = LocalCustomKeyboardHost.current?.isOpen == true

    val tryFocus: (FocusRequester) -> Boolean = { req ->
        runCatching { req.requestFocus() }.getOrDefault(false)
    }

    val focusRightPanel: () -> Boolean = {
        if (recommendations.isNotEmpty()) {
            val targetId = selectedItemId?.takeIf { id ->
                movieListState.layoutInfo.visibleItemsInfo.any { it.key == id }
            } ?: movieListState.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? String
            val targetReq = targetId?.let { rowFocusRequesters[it] } ?: playSpotlightFocusRequester
            tryFocus(targetReq)
        } else if (quickPrompts.isNotEmpty()) {
            tryFocus(firstPromptFocusRequester)
        } else {
            tryFocus(clearHeaderFocusRequester)
        }
    }

    val focusHeaderFromLeft: () -> Boolean = {
        val target = if (!state.usingLlm) setupHeaderFocusRequester else clearHeaderFocusRequester
        tryFocus(target)
    }

    var wasCovered by remember { mutableStateOf(false) }
    LaunchedEffect(isCovered) {
        if (wasCovered && !isCovered) {
            withFrameNanos { }
            val target = returnFocusTarget
            returnFocusTarget = null
            val restored = when {
                target == "detail" -> tryFocus(detailSpotlightFocusRequester)
                target == "play" -> tryFocus(playSpotlightFocusRequester)
                target != null && target.startsWith("row:") -> {
                    val rowId = target.removePrefix("row:")
                    rowFocusRequesters[rowId]?.let { tryFocus(it) } ?: false
                }
                else -> false
            }
            if (!restored && !tryFocus(detailSpotlightFocusRequester)) {
                focusRightPanel()
            }
        }
        wasCovered = isCovered
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(EstuaryColors.Background)
            .pointerInput(Unit) { detectTapGestures { /* consume */ } }
            .onPreviewKeyEvent { ev ->
                if (!isCovered && !isKeyboardOpen && ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.Back)) {
                    onDismiss()
                    true
                } else {
                    false
                }
            }
            .focusGroup()
    ) {
        val isWide = maxWidth >= 720.dp

        // Dynamic ambient movie backdrop
        Crossfade(
            targetState = backdropUrl,
            animationSpec = tween(durationMillis = 420),
            modifier = Modifier.fillMaxSize()
        ) { url ->
            if (url != null) {
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(Color(0xFF0A2A48), EstuaryColors.Background)
                            )
                        )
                )
            }
        }

        // Layered scrims for readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xE0030C16),
                            Color(0xB3030D18),
                            Color(0xF2030A13)
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xF0030F1C),
                            Color(0xA603101E),
                            Color(0x5503101E)
                        )
                    )
                )
        )

        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header Bar (compact & unified look for TV)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xB804111E))
                    .padding(horizontal = if (isWide) 18.dp else 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(
                                Brush.linearGradient(
                                    listOf(EstuaryColors.AccentGradientStart, EstuaryColors.BannerGradientStart)
                                ),
                                RoundedCornerShape(10.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = ai.title,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (isWide) 17.sp else 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = state.providerLabel.ifBlank { ai.localSearchSubtitle },
                            color = EstuaryColors.AccentBright,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!state.usingLlm && isWide) {
                        AiHeaderButton(
                            label = ai.setupAiApi,
                            icon = Icons.Default.AutoAwesome,
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .focusRequester(setupHeaderFocusRequester)
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when (ev.key) {
                                        Key.DirectionRight -> tryFocus(clearHeaderFocusRequester)
                                        Key.DirectionLeft, Key.DirectionUp -> true
                                        Key.DirectionDown -> {
                                            if (state.messages.isNotEmpty()) {
                                                tryFocus(chatListFocusRequester)
                                            } else {
                                                tryFocus(inputFocusRequester)
                                            }
                                        }
                                        else -> false
                                    }
                                }
                        )
                    }
                    AiHeaderButton(
                        label = null,
                        contentDescription = ai.clearChat,
                        icon = Icons.Default.DeleteOutline,
                        onClick = onClear,
                        modifier = Modifier
                            .focusRequester(clearHeaderFocusRequester)
                            .onPreviewKeyEvent { ev ->
                                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (ev.key) {
                                    Key.DirectionLeft -> if (!state.usingLlm && isWide) {
                                        tryFocus(setupHeaderFocusRequester)
                                    } else true
                                    Key.DirectionRight -> tryFocus(closeHeaderFocusRequester)
                                    Key.DirectionUp -> true
                                    Key.DirectionDown -> {
                                        if (recommendations.isNotEmpty()) {
                                            tryFocus(playSpotlightFocusRequester)
                                        } else if (quickPrompts.isNotEmpty()) {
                                            tryFocus(firstPromptFocusRequester)
                                        } else {
                                            tryFocus(inputFocusRequester)
                                        }
                                    }
                                    else -> false
                                }
                            }
                    )
                    AiHeaderButton(
                        label = null,
                        contentDescription = strings.common.close,
                        icon = Icons.Default.Close,
                        onClick = onDismiss,
                        modifier = Modifier
                            .focusRequester(closeHeaderFocusRequester)
                            .onPreviewKeyEvent { ev ->
                                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (ev.key) {
                                    Key.DirectionLeft -> tryFocus(clearHeaderFocusRequester)
                                    Key.DirectionRight, Key.DirectionUp -> true
                                    Key.DirectionDown -> {
                                        if (recommendations.isNotEmpty()) {
                                            tryFocus(detailSpotlightFocusRequester)
                                        } else if (quickPrompts.isNotEmpty()) {
                                            tryFocus(firstPromptFocusRequester)
                                        } else {
                                            tryFocus(inputFocusRequester)
                                        }
                                    }
                                    else -> false
                                }
                            }
                    )
                }
            }

            HorizontalDivider(color = Color(0x336CE4FF))

            val submitCurrentInput: () -> Unit = {
                if (inputText.isNotBlank()) {
                    val q = inputText
                    inputText = ""
                    onSubmitQuery(q)
                }
            }

            if (isWide) {
                // === WIDE TV / DESKTOP CINEMATIC SPLIT LAYOUT (optimized for 960x540dp TV) ===
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // LEFT: Compact Glass AI Chat + Always-Visible Prompt Panel
                    Surface(
                        color = Color(0xD9051525),
                        shape = EstuaryShapes.Panel,
                        border = BorderStroke(1.dp, EstuaryColors.BorderSubtle),
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(0.32f)
                            .widthIn(min = 270.dp, max = 380.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Scrollable chat transcript (TV remote Up/Down scrolls smoothly!)
                            val chatListState = rememberLazyListState()
                            LaunchedEffect(state.messages.size, state.isThinking) {
                                val lastIdx = (state.messages.size + if (state.isThinking) 1 else 0) - 1
                                if (lastIdx >= 0) {
                                    runCatching { chatListState.animateScrollToItem(lastIdx) }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .clip(EstuaryShapes.Card)
                                    .background(Color(0x66030D17))
                                    .focusRequester(chatListFocusRequester)
                                    .estuaryFocusBorder(shape = EstuaryShapes.Card, scaleOnFocus = 1.0f)
                                    .onPreviewKeyEvent { ev ->
                                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                        when (ev.key) {
                                            Key.DirectionUp -> {
                                                if (chatListState.canScrollBackward) {
                                                    scope.launch { chatListState.animateScrollBy(-140f) }
                                                    true
                                                } else {
                                                    focusHeaderFromLeft()
                                                }
                                            }
                                            Key.DirectionDown -> {
                                                if (chatListState.canScrollForward) {
                                                    scope.launch { chatListState.animateScrollBy(140f) }
                                                    true
                                                } else {
                                                    tryFocus(inputFocusRequester)
                                                }
                                            }
                                            Key.DirectionRight -> focusRightPanel()
                                            Key.DirectionLeft -> true
                                            else -> false
                                        }
                                    }
                                    .focusable(enabled = state.messages.isNotEmpty())
                            ) {
                                if (state.messages.isEmpty() && !state.isThinking) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .background(
                                                    EstuaryColors.Accent.copy(alpha = 0.14f),
                                                    CircleShape
                                                )
                                                .border(1.dp, EstuaryColors.AccentBright.copy(alpha = 0.35f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AutoAwesome,
                                                contentDescription = null,
                                                tint = EstuaryColors.AccentBright,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    }
                                } else {
                                    LazyColumn(
                                        state = chatListState,
                                        contentPadding = PaddingValues(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .mouseVerticalScroll(chatListState)
                                    ) {
                                        itemsIndexed(state.messages) { _, msg ->
                                            AiChatBubble(msg = msg)
                                        }
                                        if (state.isThinking) {
                                            item {
                                                AiThinkingRow(text = state.thinkingStatus ?: ai.thinkingFallback)
                                            }
                                        }
                                    }
                                }
                            }

                            if (!state.errorMessage.isNullOrBlank()) {
                                Surface(
                                    color = EstuaryColors.Error.copy(alpha = 0.24f),
                                    border = BorderStroke(1.dp, EstuaryColors.Error),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = state.errorMessage,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            // Prompt input
                            EstuaryTextInput(
                                value = inputText,
                                onValueChange = { inputText = it },
                                label = "",
                                placeholder = ai.inputPlaceholder,
                                confirmLabel = ai.sendButton,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { submitCurrentInput() }),
                                focusRequester = inputFocusRequester,
                                onSubmitFromKeyboard = { q ->
                                    if (q.isNotBlank()) {
                                        inputText = ""
                                        onSubmitQuery(q)
                                    }
                                },
                                onDirectionUp = {
                                    if (state.messages.isNotEmpty()) {
                                        tryFocus(chatListFocusRequester)
                                    } else {
                                        focusHeaderFromLeft()
                                    }
                                },
                                onDirectionDown = {
                                    tryFocus(sendFocusRequester)
                                },
                                onDirectionRight = { focusRightPanel() },
                                onDirectionLeft = { true },
                                modifier = Modifier.fillMaxWidth()
                            )

                            // Action buttons row (Send + Voice)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                EstuaryActionButton(
                                    text = ai.sendButton,
                                    isPrimary = true,
                                    onClick = submitCurrentInput,
                                    leadingIcon = {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Send,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(sendFocusRequester)
                                        .onPreviewKeyEvent { ev ->
                                            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                            when (ev.key) {
                                                Key.DirectionUp -> tryFocus(inputFocusRequester)
                                                Key.DirectionRight -> if (voiceSearchSupported) {
                                                    tryFocus(voiceFocusRequester)
                                                } else {
                                                    focusRightPanel()
                                                }
                                                Key.DirectionLeft, Key.DirectionDown -> true
                                                else -> false
                                            }
                                        }
                                )
                                if (voiceSearchSupported) {
                                    EstuaryActionButton(
                                        text = if (isVoiceListening) ai.listening else ai.voiceButton,
                                        isPrimary = false,
                                        onClick = onStartVoice,
                                        leadingIcon = {
                                            if (isVoiceListening) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(15.dp),
                                                    strokeWidth = 2.dp,
                                                    color = Color.White
                                                )
                                            } else {
                                                Icon(
                                                    Icons.Default.Mic,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .focusRequester(voiceFocusRequester)
                                            .onPreviewKeyEvent { ev ->
                                                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                                when (ev.key) {
                                                    Key.DirectionUp -> tryFocus(inputFocusRequester)
                                                    Key.DirectionLeft -> tryFocus(sendFocusRequester)
                                                    Key.DirectionRight -> focusRightPanel()
                                                    Key.DirectionDown -> true
                                                    else -> false
                                                }
                                            }
                                    )
                                }
                            }
                        }
                    }

                    // RIGHT: Compact Live Spotlight + Full-Visibility TV Movie List
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (recommendations.isNotEmpty() && selectedRec != null) {
                            // Compact Spotlight Preview (title + Play/Detail on row 1, AI reason + plot below)
                            AiSpotlightCard(
                                rec = selectedRec,
                                session = session,
                                apiClient = apiClient,
                                playLabel = strings.common.play,
                                detailsLabel = ai.detailsButton,
                                playFocusRequester = playSpotlightFocusRequester,
                                detailFocusRequester = detailSpotlightFocusRequester,
                                onPlay = {
                                    returnFocusTarget = "play"
                                    onPlayItem(selectedRec.item)
                                },
                                onOpenDetail = {
                                    returnFocusTarget = "detail"
                                    onOpenDetail(selectedRec.item)
                                },
                                onNavigateUp = { tryFocus(clearHeaderFocusRequester) },
                                onNavigateUpFromDetail = { tryFocus(closeHeaderFocusRequester) },
                                onNavigateLeft = {
                                    if (state.messages.isNotEmpty()) {
                                        tryFocus(chatListFocusRequester)
                                    } else {
                                        tryFocus(inputFocusRequester)
                                    }
                                },
                                onNavigateDown = { focusRightPanel() },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = ai.recommendationsTitle(recommendations.size),
                                    color = EstuaryColors.AccentBright,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Surface(
                                    color = Color(0x9904121F),
                                    shape = EstuaryShapes.Chip,
                                    border = BorderStroke(1.dp, EstuaryColors.BorderSubtle)
                                ) {
                                    Text(
                                        text = "${selectedIndex + 1} / ${recommendations.size}",
                                        color = EstuaryColors.TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            LaunchedEffect(recsSignature) {
                                movieListState.scrollToItem(0)
                            }

                            // Scrollable Movie List (4+ FULL movies visible simultaneously on TV!)
                            LazyColumn(
                                state = movieListState,
                                contentPadding = PaddingValues(vertical = 2.dp, horizontal = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .mouseVerticalScroll(movieListState)
                            ) {
                                itemsIndexed(
                                    items = recommendations,
                                    key = { _, rec -> rec.item.id }
                                ) { idx, rec ->
                                    val posterUrl = remember(rec.item.id, session) {
                                        apiClient.primaryImageUrl(session, rec.item, maxWidth = 240)
                                            ?: apiClient.thumbOrPrimaryUrl(session, rec.item, maxWidth = 240)
                                    }
                                    val rowReq = remember(rec.item.id) {
                                        rowFocusRequesters.getOrPut(rec.item.id) { FocusRequester() }
                                    }
                                    AiMovieListRow(
                                        item = rec.item,
                                        imageUrl = posterUrl,
                                        reason = rec.reason,
                                        isSelected = rec.item.id == selectedRec.item.id,
                                        onClick = {
                                            returnFocusTarget = "row:${rec.item.id}"
                                            onPlayItem(rec.item)
                                        },
                                        onContextMenu = {
                                            returnFocusTarget = "row:${rec.item.id}"
                                            onOpenDetail(rec.item)
                                        },
                                        onFocus = { selectedItemId = rec.item.id },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(rowReq)
                                            .onPreviewKeyEvent { ev ->
                                                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                                when (ev.key) {
                                                    Key.DirectionLeft -> {
                                                        tryFocus(inputFocusRequester)
                                                    }
                                                    Key.DirectionRight -> {
                                                        tryFocus(playSpotlightFocusRequester)
                                                    }
                                                    Key.DirectionUp -> {
                                                        if (idx == 0) {
                                                            tryFocus(playSpotlightFocusRequester)
                                                        } else {
                                                            false
                                                        }
                                                    }
                                                    Key.DirectionDown -> {
                                                        idx == recommendations.lastIndex
                                                    }
                                                    else -> false
                                                }
                                            }
                                    )
                                }
                            }
                        } else if (state.isThinking) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    color = Color(0xCC061626),
                                    shape = EstuaryShapes.Panel,
                                    border = BorderStroke(1.dp, EstuaryColors.BorderSubtle)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(24.dp),
                                            strokeWidth = 2.5.dp,
                                            color = EstuaryColors.AccentBright
                                        )
                                        Text(
                                            text = state.thinkingStatus ?: ai.thinkingFallback,
                                            color = Color.White,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        } else {
                            // Empty / Quick Prompt Showcase (deterministic 2-column TV-remote cards!)
                            val promptRequesters = remember(quickPrompts.size) {
                                List(quickPrompts.size) { i ->
                                    if (i == 0) firstPromptFocusRequester else FocusRequester()
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.Start
                            ) {
                                Text(
                                    text = ai.introPrompt,
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = 25.sp,
                                    modifier = Modifier.padding(bottom = 14.dp)
                                )
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    quickPrompts.chunked(2).forEachIndexed { rowIdx, rowPrompts ->
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            rowPrompts.forEachIndexed { colIdx, prompt ->
                                                val flatIdx = rowIdx * 2 + colIdx
                                                AiQuickPromptCard(
                                                    label = prompt,
                                                    onClick = { onSubmitQuery(prompt) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .focusRequester(promptRequesters[flatIdx])
                                                        .onPreviewKeyEvent { ev ->
                                                            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                                            when (ev.key) {
                                                                Key.DirectionLeft -> {
                                                                    if (colIdx == 0) {
                                                                        tryFocus(inputFocusRequester)
                                                                    } else {
                                                                        tryFocus(promptRequesters[flatIdx - 1])
                                                                    }
                                                                }
                                                                Key.DirectionRight -> {
                                                                    if (colIdx == 0 && flatIdx + 1 < quickPrompts.size) {
                                                                        tryFocus(promptRequesters[flatIdx + 1])
                                                                    } else {
                                                                        true
                                                                    }
                                                                }
                                                                Key.DirectionUp -> {
                                                                    if (rowIdx == 0) {
                                                                        val target = if (colIdx == 0) clearHeaderFocusRequester else closeHeaderFocusRequester
                                                                        tryFocus(target)
                                                                    } else {
                                                                        tryFocus(promptRequesters[flatIdx - 2])
                                                                    }
                                                                }
                                                                Key.DirectionDown -> {
                                                                    if (flatIdx + 2 < quickPrompts.size) {
                                                                        tryFocus(promptRequesters[flatIdx + 2])
                                                                    } else {
                                                                        true
                                                                    }
                                                                }
                                                                else -> false
                                                            }
                                                        }
                                                )
                                            }
                                            if (rowPrompts.size == 1) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // === COMPACT / PHONE PORTRAIT LAYOUT ===
                val chatScrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .mouseVerticalScroll(chatScrollState)
                        .verticalScroll(chatScrollState)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (state.messages.isEmpty() && !state.isThinking) {
                        Text(
                            text = ai.introPrompt,
                            color = EstuaryColors.TextSecondary,
                            fontSize = 14.sp
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            quickPrompts.forEach { sample ->
                                EstuaryFilterChip(
                                    selected = false,
                                    onClick = { onSubmitQuery(sample) },
                                    label = sample
                                )
                            }
                        }
                    } else {
                        state.messages.forEach { msg ->
                            AiChatBubble(msg = msg)
                        }
                    }

                    if (state.isThinking) {
                        AiThinkingRow(text = state.thinkingStatus ?: ai.thinkingFallback)
                    }

                    if (!state.errorMessage.isNullOrBlank()) {
                        Surface(
                            color = EstuaryColors.Error.copy(alpha = 0.24f),
                            border = BorderStroke(1.dp, EstuaryColors.Error),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = state.errorMessage,
                                color = Color.White,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (recommendations.isNotEmpty()) {
                        HorizontalDivider(color = EstuaryColors.BorderSubtle)
                        Text(
                            text = ai.recommendationsTitle(recommendations.size),
                            color = EstuaryColors.AccentBright,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        val rowState = rememberLazyListState()
                        LazyRow(
                            state = rowState,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .mouseHorizontalScroll(rowState)
                        ) {
                            itemsIndexed(recommendations, key = { _, rec -> rec.item.id }) { _, rec ->
                                val posterUrl = remember(rec.item.id, session) {
                                    apiClient.primaryImageUrl(session, rec.item, maxWidth = 360)
                                        ?: apiClient.thumbOrPrimaryUrl(session, rec.item, maxWidth = 360)
                                }
                                AiPosterCard(
                                    item = rec.item,
                                    imageUrl = posterUrl,
                                    isSelected = rec.item.id == selectedRec?.item?.id,
                                    onClick = { onPlayItem(rec.item) },
                                    onContextMenu = { onOpenDetail(rec.item) },
                                    onFocus = { selectedItemId = rec.item.id },
                                    modifier = Modifier
                                        .width(136.dp)
                                        .focusRequester(
                                            remember(rec.item.id) {
                                                rowFocusRequesters.getOrPut(rec.item.id) { FocusRequester() }
                                            }
                                        )
                                )
                            }
                        }

                        if (selectedRec != null) {
                            AiSpotlightCard(
                                rec = selectedRec,
                                session = session,
                                apiClient = apiClient,
                                playLabel = strings.common.play,
                                detailsLabel = ai.detailsButton,
                                playFocusRequester = playSpotlightFocusRequester,
                                onPlay = { onPlayItem(selectedRec.item) },
                                onOpenDetail = { onOpenDetail(selectedRec.item) },
                                compact = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Bottom pinned input bar for compact/phone
                HorizontalDivider(color = EstuaryColors.BorderSubtle)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(EstuaryColors.Surface)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EstuaryTextInput(
                        value = inputText,
                        onValueChange = { inputText = it },
                        label = "",
                        placeholder = ai.inputPlaceholder,
                        confirmLabel = ai.sendButton,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submitCurrentInput() }),
                        focusRequester = inputFocusRequester,
                        onSubmitFromKeyboard = { q ->
                            if (q.isNotBlank()) {
                                inputText = ""
                                onSubmitQuery(q)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = submitCurrentInput,
                        modifier = Modifier
                            .size(44.dp)
                            .background(EstuaryColors.Accent, CircleShape)
                            .estuaryFocusBorder(shape = CircleShape)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = ai.sendButton,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (voiceSearchSupported) {
                        IconButton(
                            onClick = onStartVoice,
                            modifier = Modifier
                                .size(44.dp)
                                .background(EstuaryColors.SurfaceElevated, CircleShape)
                                .estuaryFocusBorder(shape = CircleShape)
                        ) {
                            if (isVoiceListening) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                            } else {
                                Icon(
                                    Icons.Default.Mic,
                                    contentDescription = ai.voiceButton,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiChatBubble(msg: AiChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!msg.isUser) {
            Box(
                modifier = Modifier
                    .padding(top = 4.dp, end = 6.dp)
                    .size(22.dp)
                    .background(EstuaryColors.Accent.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = EstuaryColors.AccentBright,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
        Surface(
            color = if (msg.isUser) EstuaryColors.Accent.copy(alpha = 0.34f) else Color(0xCC0E253A),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(
                1.dp,
                if (msg.isUser) EstuaryColors.AccentBright.copy(alpha = 0.7f) else EstuaryColors.BorderSubtle
            ),
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Text(
                text = msg.text,
                color = EstuaryColors.TextPrimary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun AiThinkingRow(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = EstuaryColors.AccentBright
        )
        Text(
            text = text,
            color = EstuaryColors.AccentBright,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun AiHeaderButton(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    contentDescription: String? = label
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = EstuaryShapes.Button
    val bgBrush = if (hasFocus) {
        Brush.horizontalGradient(
            listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
        )
    } else {
        Brush.verticalGradient(
            listOf(Color(0x990D2740), Color(0x99071A2C))
        )
    }
    val borderColor = if (hasFocus) Color(0xEE84EAFF) else EstuaryColors.SoftWhiteBorder

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier = modifier
            .height(38.dp)
            .then(if (label == null) Modifier.width(42.dp) else Modifier)
            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
            .graphicsLayer {
                val scale = if (hasFocus) 1.06f else 1f
                scaleX = scale
                scaleY = scale
                this.shape = shape
                clip = true
            }
            .background(bgBrush, shape)
            .border(if (hasFocus) 2.dp else 1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = if (label != null) 12.dp else 0.dp)
    ) {
        Box(
            modifier = if (label == null) Modifier.fillMaxSize() else Modifier,
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
        if (label != null) {
            Text(
                text = label,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = if (hasFocus) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AiSpotlightCard(
    rec: AiRecommendationItem,
    session: ServerSession,
    apiClient: EmbyApiClient,
    playLabel: String,
    detailsLabel: String,
    playFocusRequester: FocusRequester,
    detailFocusRequester: FocusRequester? = null,
    onPlay: () -> Unit,
    onOpenDetail: () -> Unit,
    onNavigateUp: () -> Boolean = { false },
    onNavigateUpFromDetail: () -> Boolean = onNavigateUp,
    onNavigateLeft: () -> Boolean = { false },
    onNavigateDown: () -> Boolean = { false },
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val item = rec.item
    val posterUrl = remember(item.id, session) {
        apiClient.primaryImageUrl(session, item, maxWidth = 280)
            ?: apiClient.thumbOrPrimaryUrl(session, item, maxWidth = 280)
    }
    val runtimeMin = remember(item.runTimeTicks) {
        item.runTimeTicks?.let { (it / 600_000_000L).toInt() }?.takeIf { it > 0 }
    }
    val meta = remember(item) {
        listOfNotNull(
            item.productionYear?.toString(),
            runtimeMin?.let { "$it min" },
            item.genres.take(3).joinToString(", ").takeIf { it.isNotBlank() },
            item.communityRating?.let { "★ ${((it * 10).toInt() / 10.0)}" }
        ).joinToString(" • ")
    }

    Surface(
        color = Color(0xCC061626),
        shape = EstuaryShapes.Panel,
        border = BorderStroke(1.dp, Color(0x5546B6E6)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!compact) {
                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .aspectRatio(2f / 3f)
                        .clip(EstuaryShapes.Card)
                        .background(EstuaryColors.SurfaceElevated)
                        .border(1.dp, Color(0x66A8DEFF), EstuaryShapes.Card),
                    contentAlignment = Alignment.Center
                ) {
                    if (posterUrl != null) {
                        AsyncImage(
                            model = posterUrl,
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Movie,
                            contentDescription = null,
                            tint = EstuaryColors.TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Row 1: Title/Meta + Action buttons side-by-side (saves ~52dp vertically on TV!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.name,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (compact) 15.sp else 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (meta.isNotBlank()) {
                            Text(
                                text = meta,
                                color = EstuaryColors.TextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (!compact) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AiCompactActionButton(
                                label = playLabel,
                                icon = Icons.Default.PlayArrow,
                                isPrimary = true,
                                onClick = onPlay,
                                modifier = Modifier
                                    .focusRequester(playFocusRequester)
                                    .onPreviewKeyEvent { ev ->
                                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                        when (ev.key) {
                                            Key.DirectionUp -> onNavigateUp()
                                            Key.DirectionLeft -> onNavigateLeft()
                                            Key.DirectionDown -> onNavigateDown()
                                            Key.DirectionRight -> detailFocusRequester?.let {
                                                runCatching { it.requestFocus() }.getOrDefault(false)
                                            } ?: false
                                            else -> false
                                        }
                                    }
                            )
                            AiCompactActionButton(
                                label = detailsLabel,
                                icon = Icons.Default.Info,
                                isPrimary = false,
                                onClick = onOpenDetail,
                                modifier = Modifier
                                    .then(
                                        if (detailFocusRequester != null) {
                                            Modifier.focusRequester(detailFocusRequester)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .onPreviewKeyEvent { ev ->
                                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                        when (ev.key) {
                                            Key.DirectionUp -> onNavigateUpFromDetail()
                                            Key.DirectionLeft -> runCatching { playFocusRequester.requestFocus() }.getOrDefault(false)
                                            Key.DirectionDown -> onNavigateDown()
                                            Key.DirectionRight -> true
                                            else -> false
                                        }
                                    }
                            )
                        }
                    }
                }

                if (rec.reason.isNotBlank()) {
                    Surface(
                        color = EstuaryColors.Accent.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(7.dp),
                        border = BorderStroke(1.dp, EstuaryColors.AccentBright.copy(alpha = 0.4f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = EstuaryColors.AccentBright,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = rec.reason,
                                color = Color(0xFFE0F7FF),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (!item.overview.isNullOrBlank()) {
                    Text(
                        text = item.overview,
                        color = EstuaryColors.TextPrimary.copy(alpha = 0.88f),
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        maxLines = if (compact) 3 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (compact) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AiCompactActionButton(
                            label = playLabel,
                            icon = Icons.Default.PlayArrow,
                            isPrimary = true,
                            onClick = onPlay,
                            modifier = Modifier.focusRequester(playFocusRequester)
                        )
                        AiCompactActionButton(
                            label = detailsLabel,
                            icon = Icons.Default.Info,
                            isPrimary = false,
                            onClick = onOpenDetail
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiCompactActionButton(
    label: String,
    icon: ImageVector,
    isPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = EstuaryShapes.Button
    val bgBrush = when {
        hasFocus || isPrimary -> Brush.horizontalGradient(
            if (hasFocus) listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentBright)
            else listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
        )
        else -> Brush.verticalGradient(
            listOf(Color(0xBB0D2740), Color(0xBB071A2C))
        )
    }
    val borderColor = if (hasFocus) Color(0xEE84EAFF) else if (isPrimary) Color(0x66FFFFFF) else EstuaryColors.SoftWhiteBorder

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .height(36.dp)
            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
            .graphicsLayer {
                val scale = if (hasFocus) 1.05f else 1f
                scaleX = scale
                scaleY = scale
                this.shape = shape
                clip = true
            }
            .background(bgBrush, shape)
            .border(if (hasFocus) 2.dp else 1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = if (hasFocus || isPrimary) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun AiMovieListRow(
    item: EmbyItem,
    imageUrl: String?,
    reason: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    onContextMenu: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = EstuaryShapes.RowItem
    val bgBrush = when {
        hasFocus -> Brush.horizontalGradient(
            listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
        )
        isSelected -> Brush.horizontalGradient(
            listOf(Color(0xD90E3252), Color(0xCC081D33))
        )
        else -> Brush.horizontalGradient(
            listOf(Color(0xCC071A2C), Color(0xB804121F))
        )
    }
    val borderColor = when {
        hasFocus -> Color(0xEE84EAFF)
        isSelected -> EstuaryColors.AccentBright.copy(alpha = 0.65f)
        else -> EstuaryColors.BorderSubtle
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .height(66.dp)
            .onFocusChanged { state ->
                val now = state.isFocused || state.hasFocus
                if (hasFocus != now) {
                    hasFocus = now
                    if (now) onFocus()
                }
            }
            .graphicsLayer {
                val scale = if (hasFocus) 1.015f else 1f
                scaleX = scale
                scaleY = scale
                this.shape = shape
                clip = true
            }
            .background(bgBrush, shape)
            .border(if (hasFocus) 2.dp else 1.dp, borderColor, shape)
            .kodiItemInteraction(onClick = onClick, onContextMenu = onContextMenu)
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        // Mini 2:3 movie poster
        Box(
            modifier = Modifier
                .width(38.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(5.dp))
                .background(EstuaryColors.SurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            if (imageUrl != null) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Movie,
                    contentDescription = null,
                    tint = EstuaryColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (item.playedPercentage > 0.01f) {
                LinearProgressIndicator(
                    progress = { item.playedPercentage },
                    color = EstuaryColors.AccentBright,
                    trackColor = Color(0x66000000),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomCenter)
                )
            }
        }

        // Title + meta + short reason
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = item.name,
                color = Color.White,
                fontWeight = if (hasFocus) FontWeight.Bold else FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = listOfNotNull(
                item.productionYear?.toString(),
                item.genres.take(2).joinToString(", ").takeIf { it.isNotBlank() },
                reason.substringBefore(" • ").takeIf { it.isNotBlank() }
            ).joinToString(" • ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    color = if (hasFocus) Color(0xFFEAF8FF) else EstuaryColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Rating + watched check on the right
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item.communityRating?.let { rating ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .background(Color(0x8804121F), RoundedCornerShape(5.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = EstuaryColors.Gold,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = "${((rating * 10).toInt() / 10.0)}",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (item.userData?.played == true) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .background(if (hasFocus) Color(0x66000000) else EstuaryColors.Accent, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AiPosterCard(
    item: EmbyItem,
    imageUrl: String?,
    isSelected: Boolean,
    onClick: () -> Unit,
    onContextMenu: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = EstuaryShapes.Card
    val footerBrush = if (hasFocus) {
        Brush.horizontalGradient(
            listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
        )
    } else {
        Brush.verticalGradient(
            listOf(Color(0xE8071C30), Color(0xF2041322))
        )
    }
    val borderBrush = when {
        hasFocus -> Brush.verticalGradient(listOf(Color(0xEE84EAFF), EstuaryColors.AccentBright))
        isSelected -> Brush.verticalGradient(listOf(Color(0x7728C9F7), Color(0x3328C9F7)))
        else -> Brush.verticalGradient(listOf(EstuaryColors.SurfaceTopHighlight, Color(0x18FFFFFF)))
    }

    Column(
        modifier = modifier
            .onFocusChanged { state ->
                val now = state.isFocused || state.hasFocus
                if (hasFocus != now) {
                    hasFocus = now
                    if (now) onFocus()
                }
            }
            .graphicsLayer {
                val scale = if (hasFocus) 1.045f else 1f
                scaleX = scale
                scaleY = scale
                shadowElevation = if (hasFocus) 16.dp.toPx() else 4.dp.toPx()
                this.shape = shape
                clip = true
            }
            .background(EstuaryColors.CardBackgroundBottom, shape)
            .border(if (hasFocus) 2.5.dp else 1.dp, borderBrush, shape)
            .kodiItemInteraction(onClick = onClick, onContextMenu = onContextMenu)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .background(EstuaryColors.SurfaceElevated)
        ) {
            if (imageUrl != null) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Movie,
                    contentDescription = null,
                    tint = EstuaryColors.TextSecondary,
                    modifier = Modifier
                        .size(38.dp)
                        .align(Alignment.Center)
                )
            }

            item.communityRating?.let { rating ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .background(Color(0xCC04121F), RoundedCornerShape(5.dp))
                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(5.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = EstuaryColors.Gold,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = "${((rating * 10).toInt() / 10.0)}",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (item.userData?.played == true) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .background(EstuaryColors.Accent, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            if (item.playedPercentage > 0.01f) {
                LinearProgressIndicator(
                    progress = { item.playedPercentage },
                    color = EstuaryColors.AccentBright,
                    trackColor = Color(0x66000000),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .align(Alignment.BottomCenter)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(footerBrush)
                .padding(horizontal = 9.dp, vertical = 7.dp)
        ) {
            Text(
                text = item.name,
                color = Color.White,
                fontWeight = if (hasFocus) FontWeight.Bold else FontWeight.SemiBold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val sub = listOfNotNull(
                item.productionYear?.toString(),
                item.genres.firstOrNull()
            ).joinToString(" • ")
            if (sub.isNotBlank()) {
                Text(
                    text = sub,
                    color = if (hasFocus) Color(0xFFEAF8FF) else EstuaryColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AiQuickPromptCard(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = EstuaryShapes.Card
    Surface(
        color = if (hasFocus) EstuaryColors.Accent.copy(alpha = 0.35f) else Color(0xCC061829),
        shape = shape,
        border = BorderStroke(
            if (hasFocus) 2.dp else 1.dp,
            if (hasFocus) EstuaryColors.AccentBright else EstuaryColors.BorderSubtle
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
            .graphicsLayer {
                val scale = if (hasFocus) 1.03f else 1f
                scaleX = scale
                scaleY = scale
            }
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = if (hasFocus) Color.White else EstuaryColors.AccentBright,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = if (hasFocus) FontWeight.Bold else FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StillWatchingDialog(
    nextItemName: String,
    remainingSeconds: Int,
    onContinue: () -> Unit,
    onStop: () -> Unit
) {
    val continueFocus = remember { FocusRequester() }
    val stopFocus = remember { FocusRequester() }
    var focusedIndex by remember { mutableStateOf(0) }

    LaunchedEffect(nextItemName) {
        withFrameNanos { }
        if (runCatching { continueFocus.requestFocus() }.isFailure) {
            delay(50.milliseconds)
            runCatching { continueFocus.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xC8020912))
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.Escape, Key.Back, Key.Backspace -> {
                        onStop()
                        true
                    }
                    Key.DirectionLeft -> {
                        focusedIndex = 0
                        runCatching { continueFocus.requestFocus() }
                        true
                    }
                    Key.DirectionRight -> {
                        focusedIndex = 1
                        runCatching { stopFocus.requestFocus() }
                        true
                    }
                    Key.DirectionUp, Key.DirectionDown -> true
                    Key.Enter, Key.DirectionCenter, Key.NumPadEnter -> {
                        if (focusedIndex == 1) onStop() else onContinue()
                        true
                    }
                    else -> false
                }
            }
            .pointerInput(Unit) { detectTapGestures { /* keep explicit choice */ } },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = EstuaryColors.SidebarBackground,
            shape = EstuaryShapes.Dialog,
            shadowElevation = 20.dp,
            border = BorderStroke(1.5.dp, EstuaryColors.AccentBright),
            modifier = Modifier
                .widthIn(min = 300.dp, max = 460.dp)
                .fillMaxWidth(0.84f)
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val m = LocalAppStrings.current.modals
                Text(
                    text = m.stillWatchingTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = m.nextEpisodeLabel(nextItemName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = EstuaryColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = m.stillWatchingCountdown(remainingSeconds),
                    style = MaterialTheme.typography.bodySmall,
                    color = EstuaryColors.TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EstuaryActionButton(
                        text = m.yesContinue,
                        isPrimary = true,
                        onClick = onContinue,
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(continueFocus)
                            .onFocusChanged { if (it.isFocused || it.hasFocus) focusedIndex = 0 }
                            .focusProperties {
                                right = stopFocus
                                left = FocusRequester.Cancel
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                            },
                        leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                    EstuaryActionButton(
                        text = m.stop,
                        isPrimary = false,
                        onClick = onStop,
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(stopFocus)
                            .onFocusChanged { if (it.isFocused || it.hasFocus) focusedIndex = 1 }
                            .focusProperties {
                                left = continueFocus
                                right = FocusRequester.Cancel
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                            }
                    )
                }
            }
        }
    }
}

@Composable
fun ServerMessageDialog(
    header: String,
    text: String,
    onAcknowledge: () -> Unit
) {
    val okFocus = remember { FocusRequester() }
    val p = LocalAppStrings.current.player
    val common = LocalAppStrings.current.common
    val effectiveHeader = localizeEmbyMessageHeader(header, p.serverMessageTitle)
    val messageScrollState = rememberScrollState()

    LaunchedEffect(effectiveHeader, text) {
        withFrameNanos { }
        if (runCatching { okFocus.requestFocus() }.isFailure) {
            delay(50.milliseconds)
            runCatching { okFocus.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xC8020912))
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.Enter, Key.DirectionCenter, Key.NumPadEnter,
                    Key.Escape, Key.Back, Key.Backspace -> {
                        onAcknowledge()
                        true
                    }
                    Key.DirectionLeft, Key.DirectionRight,
                    Key.DirectionUp, Key.DirectionDown -> true
                    else -> false
                }
            }
            .pointerInput(Unit) { detectTapGestures { /* require explicit acknowledgment */ } },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = EstuaryColors.SidebarBackground,
            shape = EstuaryShapes.Dialog,
            shadowElevation = 24.dp,
            border = BorderStroke(2.dp, EstuaryColors.Gold),
            modifier = Modifier
                .widthIn(min = 320.dp, max = 560.dp)
                .fillMaxWidth(0.86f)
                .heightIn(max = 520.dp)
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = EstuaryColors.Gold,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = effectiveHeader,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (text.isNotBlank()) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = EstuaryColors.TextPrimary,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(messageScrollState)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    EstuaryActionButton(
                        text = common.ok,
                        isPrimary = true,
                        onClick = onAcknowledge,
                        modifier = Modifier
                            .widthIn(min = 140.dp)
                            .focusRequester(okFocus)
                            .focusProperties {
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                            }
                    )
                }
            }
        }
    }
}

private fun localizeEmbyMessageHeader(rawHeader: String, fallbackTitle: String): String {
    val trimmed = rawHeader.trim()
    if (trimmed.isEmpty()) return fallbackTitle
    val lower = trimmed.lowercase()
    if (lower in DEFAULT_EMBY_MESSAGE_HEADERS) return fallbackTitle
    if (lower.startsWith("message from ")) {
        val sender = trimmed.substring("message from ".length).trim()
        return if (sender.isEmpty() || sender.lowercase() in DEFAULT_EMBY_MESSAGE_SENDERS) {
            fallbackTitle
        } else {
            "$fallbackTitle ($sender)"
        }
    }
    return trimmed
}

private val DEFAULT_EMBY_MESSAGE_HEADERS = setOf(
    "message from server",
    "message from emby",
    "message from emby server",
    "server message",
    "display message",
    "message"
)

private val DEFAULT_EMBY_MESSAGE_SENDERS = setOf(
    "server",
    "emby",
    "emby server"
)



