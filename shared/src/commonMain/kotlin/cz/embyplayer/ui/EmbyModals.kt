package cz.embyplayer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.focus.FocusDirection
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
import androidx.compose.ui.platform.LocalFocusManager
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
import cz.embyplayer.state.AiAssistantUiState
import cz.embyplayer.storage.DownloadStatus
import cz.embyplayer.storage.OfflineDownloadItem
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

@Composable
fun KodiStreamSelectionDialog(
    item: EmbyItem,
    onSelectSource: (EmbyMediaSource) -> Unit,
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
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
                .focusGroup()
                .focusProperties { onExit = { cancelFocusChange() } }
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
                        modifier = Modifier.estuaryFocusBorder()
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
                                listOfNotNull(res, v.codec?.uppercase(), v.videoRangeType).joinToString(" ")
                            }?.takeIf { it.isNotBlank() },
                            bitrateMbps,
                            if (audioList.isNotEmpty()) "${audioList.size}x Audio" else null,
                            if (subCount > 0) "${subCount}x Titulky" else null
                        ).joinToString(" • ")

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier)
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
                .focusGroup()
                .focusProperties { onExit = { cancelFocusChange() } }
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
                .focusGroup()
                .focusProperties { onExit = { cancelFocusChange() } }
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
private fun KodiContextMenuRow(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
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
            tint = if (focused) Color.White else EstuaryColors.AccentBright,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            color = Color.White,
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
    LaunchedEffect(item.id) {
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

        Surface(
            color = EstuaryColors.SidebarBackground,
            shape = EstuaryShapes.Dialog,
            shadowElevation = 20.dp,
            border = BorderStroke(1.5.dp, Color(0x55A8DEFF)),
            modifier = Modifier
                .widthIn(max = 1040.dp)
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.88f)
                .pointerInput(Unit) { detectTapGestures { /* consume */ } }
                .focusGroup()
                .focusProperties { onExit = { cancelFocusChange() } }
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
                        .padding(horizontal = 20.dp, vertical = 12.dp),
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
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(40.dp)
                                .focusRequester(closeFocus)
                                .estuaryFocusBorder(shape = CircleShape)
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
                        verticalArrangement = Arrangement.spacedBy(14.dp)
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
                            summary?.hdrLabel?.let {
                                EstuaryBadge(it, containerColor = EstuaryColors.Gold.copy(alpha = 0.25f), contentColor = EstuaryColors.Gold)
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
                        AutoScrollingOverviewText(
                            text = item.overview?.takeIf { it.isNotBlank() } ?: m.noMoreInfo,
                            resetKey = item.id,
                            color = EstuaryColors.TextPrimary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            maxHeight = 165.dp
                        )

                        FlowRow(
                            modifier = Modifier.revealTopOnFocus(infoScrollState),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (item.resumePositionMs > 5_000L) {
                                EstuaryActionButton(
                                    text = d.resume(formatDurationMs(item.resumePositionMs)),
                                    isPrimary = true,
                                    onClick = { onPlay(item, true) },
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
                        modifier = Modifier.weight(1f).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        infoContent(Modifier.weight(1f).fillMaxWidth())
                        KodiMediaFlagsBar(item = item)
                    }
                } else {
                    Row(
                        modifier = Modifier.weight(1f).padding(20.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        Column(
                            modifier = Modifier.width(220.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                            KodiMediaFlagsBar(item = item)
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
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val inputFocusRequester = remember { FocusRequester() }
    var inputText by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        runCatching { inputFocusRequester.requestFocus() }
    }

    val strings = LocalAppStrings.current
    val ai = strings.ai
    val quickPrompts = ai.quickPrompts

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xC8020912))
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
        val isKeyboardOpen = LocalCustomKeyboardHost.current?.isOpen == true
        Surface(
            color = EstuaryColors.SidebarBackground,
            shape = EstuaryShapes.Dialog,
            shadowElevation = 20.dp,
            border = BorderStroke(1.5.dp, Color(0x55A8DEFF)),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 980.dp)
                .fillMaxHeight(0.90f)
                .pointerInput(Unit) { detectTapGestures { /* consume */ } }
                .focusGroup()
                .focusProperties { onExit = { if (!isKeyboardOpen) cancelFocusChange() } }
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
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = ai.title,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            )
                            Text(
                                text = state.providerLabel.ifBlank { ai.localSearchSubtitle },
                                color = Color(0xFFE0F2FE),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!state.usingLlm) {
                            EstuaryFilterChip(
                                selected = false,
                                onClick = onOpenSettings,
                                label = ai.setupAiApi
                            )
                        }
                        IconButton(
                            onClick = onClear,
                            modifier = Modifier.estuaryFocusBorder()
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = ai.clearChat, tint = Color.White)
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.estuaryFocusBorder()
                        ) {
                            Icon(Icons.Default.Close, contentDescription = strings.common.close, tint = Color.White)
                        }
                    }
                }

                // Scrollable messages + recommendations
                val chatScrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .mouseVerticalScroll(chatScrollState)
                        .verticalScroll(chatScrollState)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (state.messages.isEmpty() && !state.isThinking) {
                        Text(
                            text = ai.introPrompt,
                            color = EstuaryColors.TextSecondary,
                            fontSize = 14.sp
                        )
                        FlowRow(
                            modifier = Modifier.revealTopOnFocus(chatScrollState),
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
                    }

                    if (state.messages.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(EstuaryShapes.Card)
                                .revealTopOnFocus(chatScrollState)
                                .estuaryFocusBorder(shape = EstuaryShapes.Card, scaleOnFocus = 1.0f)
                                .focusable()
                                .padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            state.messages.forEach { msg ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                                ) {
                                    Surface(
                                        color = if (msg.isUser) EstuaryColors.Accent.copy(alpha = 0.35f) else EstuaryColors.Surface,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (msg.isUser) EstuaryColors.AccentBright else EstuaryColors.BorderSubtle
                                        ),
                                        modifier = Modifier.widthIn(max = 720.dp)
                                    ) {
                                        Text(
                                            text = msg.text,
                                            color = EstuaryColors.TextPrimary,
                                            fontSize = 14.sp,
                                            lineHeight = 20.sp,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (state.isThinking) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = EstuaryColors.AccentBright
                            )
                            Text(
                                text = state.thinkingStatus ?: ai.thinkingFallback,
                                color = EstuaryColors.AccentBright,
                                fontSize = 13.sp
                            )
                        }
                    }

                    if (!state.errorMessage.isNullOrBlank()) {
                        Surface(
                            color = EstuaryColors.Error.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, EstuaryColors.Error),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = state.errorMessage,
                                color = Color.White,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (state.recommendations.isNotEmpty()) {
                        HorizontalDivider(color = EstuaryColors.BorderSubtle)
                        Text(
                            text = ai.recommendationsTitle(state.recommendations.size),
                            color = EstuaryColors.AccentBright,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )

                        state.recommendations.forEach { rec ->
                            val item = rec.item
                            val thumbUrl = apiClient.thumbOrPrimaryUrl(session, item, maxWidth = 360)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(EstuaryColors.Surface, RoundedCornerShape(6.dp))
                                    .border(1.dp, EstuaryColors.BorderSubtle, RoundedCornerShape(6.dp))
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(86.dp)
                                        .aspectRatio(2f / 3f)
                                        .background(EstuaryColors.SurfaceElevated, RoundedCornerShape(4.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (thumbUrl != null) {
                                        AsyncImage(
                                            model = thumbUrl,
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Movie,
                                            contentDescription = null,
                                            tint = EstuaryColors.TextSecondary
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val meta = listOfNotNull(
                                        item.productionYear?.toString(),
                                        item.genres.take(3).joinToString(", ").takeIf { it.isNotBlank() },
                                        item.communityRating?.let { "★ ${((it * 10).toInt() / 10.0)}" }
                                    ).joinToString(" • ")

                                    Text(
                                        text = item.name,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            color = EstuaryColors.TextSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Text(
                                        text = rec.reason,
                                        color = EstuaryColors.AccentBright,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (!item.overview.isNullOrBlank()) {
                                        Text(
                                            text = item.overview,
                                            color = EstuaryColors.TextPrimary,
                                            fontSize = 12.sp,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        EstuaryActionButton(
                                            text = strings.common.play,
                                            isPrimary = true,
                                            onClick = { onPlayItem(item) },
                                            leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                        )
                                        EstuaryActionButton(
                                            text = ai.detailsButton,
                                            isPrimary = false,
                                            onClick = { onOpenDetail(item) },
                                            leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom input + mic bar
                HorizontalDivider(color = EstuaryColors.BorderSubtle)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(EstuaryColors.Surface)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EstuaryTextInput(
                        value = inputText,
                        onValueChange = { inputText = it },
                        label = "",
                        placeholder = ai.inputPlaceholder,
                        confirmLabel = ai.sendButton,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (inputText.isNotBlank()) {
                                    val q = inputText
                                    inputText = ""
                                    onSubmitQuery(q)
                                }
                            }
                        ),
                        focusRequester = inputFocusRequester,
                        onSubmitFromKeyboard = { q ->
                            if (q.isNotBlank()) {
                                inputText = ""
                                onSubmitQuery(q)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )

                    EstuaryActionButton(
                        text = ai.sendButton,
                        isPrimary = true,
                        onClick = {
                            if (inputText.isNotBlank()) {
                                val q = inputText
                                inputText = ""
                                onSubmitQuery(q)
                            }
                        },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )

                    if (voiceSearchSupported) {
                        EstuaryActionButton(
                            text = if (isVoiceListening) ai.listening else ai.voiceButton,
                            isPrimary = false,
                            onClick = onStartVoice,
                            leadingIcon = {
                                if (isVoiceListening) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                                } else {
                                    Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        )
                    }
                }
            }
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
                .focusGroup()
                .focusProperties { onExit = { cancelFocusChange() } }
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

