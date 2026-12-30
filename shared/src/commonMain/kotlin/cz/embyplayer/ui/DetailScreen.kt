package cz.embyplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import cz.embyplayer.emby.EmbyApiClient
import cz.embyplayer.emby.RemoteSubtitleInfo
import cz.embyplayer.i18n.LocalAppStrings
import cz.embyplayer.model.EmbyItem
import cz.embyplayer.model.ServerSession
import cz.embyplayer.storage.DownloadStatus
import cz.embyplayer.storage.OfflineDownloadItem

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    session: ServerSession,
    apiClient: EmbyApiClient,
    item: EmbyItem?,
    seasons: List<EmbyItem>,
    episodes: List<EmbyItem>,
    tracks: List<EmbyItem>,
    selectedSeasonId: String?,
    selectedMediaSourceId: String?,
    selectedAudioStreamIndex: Int?,
    selectedSubtitleStreamIndex: Int?,
    isLoading: Boolean,
    isCompactWidth: Boolean,
    remoteSubtitles: List<RemoteSubtitleInfo> = emptyList(),
    isSearchingSubtitles: Boolean = false,
    isDownloadingSubtitleId: String? = null,
    subtitleSearchStatus: String? = null,
    subtitleSearchLanguage: String = "ces",
    playlists: List<EmbyItem> = emptyList(),
    isLoadingPlaylists: Boolean = false,
    playlistActionStatus: String? = null,
    offlineDownload: OfflineDownloadItem? = null,
    onSearchRemoteSubtitles: (itemId: String, language: String) -> Unit = { _, _ -> },
    onDownloadRemoteSubtitle: (itemId: String, subtitleId: String) -> Unit = { _, _ -> },
    onLoadPlaylists: () -> Unit = {},
    onAddToPlaylist: (playlist: EmbyItem, itemId: String) -> Unit = { _, _ -> },
    onCreatePlaylistAndAdd: (name: String, itemId: String) -> Unit = { _, _ -> },
    onPlayLocalTrailer: (itemId: String) -> Unit = {},
    onStartOfflineDownload: (EmbyItem) -> Unit = {},
    onPlayOfflineDownload: (OfflineDownloadItem) -> Unit = {},
    onCancelOrDeleteDownload: (String) -> Unit = {},
    onSelectSeason: (String, String) -> Unit,
    onSelectMediaSource: (String) -> Unit,
    onSelectAudioStream: (Int) -> Unit,
    onSelectSubtitleStream: (Int?) -> Unit,
    onToggleWatched: (EmbyItem) -> Unit,
    onToggleFavorite: (EmbyItem) -> Unit,
    onPlay: (EmbyItem, Boolean) -> Unit,
    initialEpisodeId: String? = null,
    onEpisodeSelected: (String) -> Unit = {},
    onRegisterRecoverFocus: ((() -> Boolean)?) -> Unit = {}
) {
    val d = LocalAppStrings.current.detail
    var showSubtitleSearch by remember(item?.id) { mutableStateOf(false) }
    var showPlaylistPanel by remember(item?.id) { mutableStateOf(false) }
    var newPlaylistName by remember(item?.id) { mutableStateOf("") }
    val uriHandler = LocalUriHandler.current
    if (isLoading || item == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = EstuaryColors.AccentBright)
        }
        return
    }

    val mediaSource = item.mediaSources.firstOrNull { it.id == selectedMediaSourceId }
        ?: item.mediaSources.firstOrNull()
    val audioStreams = mediaSource?.mediaStreams?.filter { it.type == "Audio" }.orEmpty()
    val subtitleStreams = mediaSource?.mediaStreams?.filter { it.type == "Subtitle" }.orEmpty()
    val summary = item.primaryMediaSummary()
    val isPlayed = item.userData?.played == true
    val isFavorite = item.userData?.isFavorite == true
    val primaryActionFocus = remember { FocusRequester() }
    val episodeRequesters = remember(item.id) { mutableMapOf<String, FocusRequester>() }
    var lastEpisodeId by remember(item.id) { mutableStateOf(initialEpisodeId) }

    DisposableEffect(item.id) {
        onRegisterRecoverFocus {
            val epReq = lastEpisodeId?.let { episodeRequesters[it] }
            (epReq != null && runCatching { epReq.requestFocus() }.isSuccess) ||
                runCatching { primaryActionFocus.requestFocus() }.isSuccess
        }
        onDispose { onRegisterRecoverFocus(null) }
    }

    LaunchedEffect(item.id) {
        val epReq = initialEpisodeId?.let { episodeRequesters[it] }
        if (epReq == null || !runCatching { epReq.requestFocus() }.isSuccess) {
            runCatching { primaryActionFocus.requestFocus() }
        }
    }

    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().mouseVerticalScroll(listState),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "header") {
            val headerContent: @Composable (Modifier) -> Unit = { infoModifier ->
                val posterUrl = apiClient.primaryImageUrl(session, item, maxWidth = 520)
                if (posterUrl != null) {
                    AsyncImage(
                        model = posterUrl,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(if (isCompactWidth) 130.dp else 210.dp)
                            .aspectRatio(if (item.type == "MusicAlbum") 1f else 2f / 3f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(EstuaryColors.SurfaceElevated)
                    )
                }

                Column(
                    modifier = infoModifier,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = EstuaryColors.TextPrimary
                    )

                    if (!item.originalTitle.isNullOrBlank() && item.originalTitle != item.name) {
                        Text(
                            text = item.originalTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = EstuaryColors.TextSecondary
                        )
                    } else if (!item.albumArtist.isNullOrBlank()) {
                        Text(
                            text = item.albumArtist,
                            style = MaterialTheme.typography.titleMedium,
                            color = EstuaryColors.AccentBright
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item.productionYear?.let { EstuaryBadge(it.toString()) }
                        item.officialRating?.takeIf { it.isNotBlank() }?.let { EstuaryBadge(it) }
                        item.communityRating?.let {
                            EstuaryBadge("★ ${(it * 10).toInt() / 10.0}", contentColor = EstuaryColors.Gold)
                        }
                        if (item.durationMs > 0) {
                            EstuaryBadge(formatDurationMs(item.durationMs))
                        }
                        summary?.resolutionLabel?.let {
                            EstuaryBadge(it, containerColor = EstuaryColors.Accent.copy(alpha = 0.25f), contentColor = EstuaryColors.AccentBright)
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
                        val audioTag = listOfNotNull(summary?.audioCodec, summary?.audioChannels).joinToString(" ")
                        if (audioTag.isNotBlank()) EstuaryBadge(audioTag)
                    }

                    if (item.genres.isNotEmpty()) {
                        Text(
                            text = item.genres.joinToString(" • "),
                            style = MaterialTheme.typography.labelMedium,
                            color = EstuaryColors.AccentBright
                        )
                    }

                    if (!item.overview.isNullOrBlank()) {
                        AutoScrollingOverviewText(
                            text = item.overview,
                            resetKey = item.id,
                            color = EstuaryColors.TextSecondary,
                            maxHeight = 145.dp
                        )
                    }

                    FlowRow(
                        modifier = Modifier.revealTopOnFocus(listState),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (item.resumePositionMs > 5_000L) {
                            EstuaryActionButton(
                                text = d.resume(formatDurationMs(item.resumePositionMs)),
                                isPrimary = true,
                                onClick = { onPlay(item, true) },
                                modifier = Modifier.focusRequester(primaryActionFocus),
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
                                text = when (item.type) {
                                    "Series" -> d.playNextEpisode
                                    "MusicAlbum" -> d.playAlbum
                                    else -> d.play
                                },
                                isPrimary = true,
                                onClick = { onPlay(item, true) },
                                modifier = Modifier.focusRequester(primaryActionFocus),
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

                        val hasLocalTrailer = (item.localTrailerCount ?: 0) > 0
                        val remoteTrailerUrl = item.remoteTrailers.firstOrNull { it.url.isNotBlank() }?.url
                        if (hasLocalTrailer || !remoteTrailerUrl.isNullOrBlank()) {
                            EstuaryActionButton(
                                text = d.trailer,
                                isPrimary = false,
                                onClick = {
                                    if (hasLocalTrailer) {
                                        onPlayLocalTrailer(item.id)
                                    } else if (!remoteTrailerUrl.isNullOrBlank()) {
                                        runCatching { uriHandler.openUri(remoteTrailerUrl) }
                                    }
                                },
                                leadingIcon = { Icon(Icons.Default.Theaters, contentDescription = null) }
                            )
                        }

                        if (item.type != "Playlist") {
                            EstuaryActionButton(
                                text = if (showPlaylistPanel) d.hidePlaylists else d.addPlaylist,
                                isPrimary = false,
                                onClick = {
                                    val next = !showPlaylistPanel
                                    showPlaylistPanel = next
                                    if (next && playlists.isEmpty() && !isLoadingPlaylists) {
                                        onLoadPlaylists()
                                    }
                                },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null) }
                            )
                        }

                        if (item.type.equals("Movie", ignoreCase = true) || item.type.equals("Episode", ignoreCase = true)) {
                            when (offlineDownload?.status) {
                                DownloadStatus.DOWNLOADING -> {
                                    val pct = (offlineDownload.progressFraction * 100).toInt()
                                    EstuaryActionButton(
                                        text = if (offlineDownload.totalBytes > 0L) d.downloadingCancelPct(pct) else d.downloadingCancel,
                                        isPrimary = false,
                                        onClick = { onCancelOrDeleteDownload(item.id) },
                                        leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) }
                                    )
                                }
                                DownloadStatus.COMPLETED -> {
                                    EstuaryActionButton(
                                        text = d.playOffline,
                                        isPrimary = false,
                                        onClick = { onPlayOfflineDownload(offlineDownload) },
                                        leadingIcon = { Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EstuaryColors.Success) }
                                    )
                                    EstuaryActionButton(
                                        text = d.deleteDownloaded,
                                        isPrimary = false,
                                        onClick = { onCancelOrDeleteDownload(item.id) }
                                    )
                                }
                                else -> {
                                    EstuaryActionButton(
                                        text = d.downloadOffline,
                                        isPrimary = false,
                                        onClick = { onStartOfflineDownload(item) },
                                        leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) }
                                    )
                                }
                            }
                        }
                    }

                    if (showPlaylistPanel) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(EstuaryColors.SurfaceElevated.copy(alpha = 0.7f))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = d.addToPlaylistTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = EstuaryColors.TextPrimary
                            )
                            if (isLoadingPlaylists) {
                                Text(d.loadingPlaylists, style = MaterialTheme.typography.bodySmall, color = EstuaryColors.TextSecondary)
                            } else if (playlists.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    playlists.forEach { pl ->
                                        EstuaryFilterChip(
                                            selected = false,
                                            onClick = { onAddToPlaylist(pl, item.id) },
                                            label = pl.name
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = d.noPlaylistsYet,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EstuaryColors.TextSecondary
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                EstuaryTextInput(
                                    value = newPlaylistName,
                                    onValueChange = { newPlaylistName = it },
                                    label = d.newPlaylistLabel,
                                    placeholder = d.newPlaylistPlaceholder,
                                    modifier = Modifier.weight(1f)
                                )
                                EstuaryActionButton(
                                    text = d.createButton,
                                    isPrimary = true,
                                    onClick = {
                                        onCreatePlaylistAndAdd(newPlaylistName, item.id)
                                        newPlaylistName = ""
                                    }
                                )
                            }
                            if (!playlistActionStatus.isNullOrBlank()) {
                                Text(
                                    text = playlistActionStatus,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (playlistActionStatus.startsWith("Chyba") || playlistActionStatus.startsWith(d.errorPrefix)) EstuaryColors.Error else EstuaryColors.Success
                                )
                            }
                        }
                    }
                }
            }

            if (isCompactWidth) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(EstuaryColors.Surface, RoundedCornerShape(12.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    headerContent(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(EstuaryColors.Surface, RoundedCornerShape(12.dp))
                        .padding(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    headerContent(Modifier.weight(1f))
                }
            }
        }

        val canDownloadSubtitles = item.type.equals("Movie", ignoreCase = true) ||
            item.type.equals("Episode", ignoreCase = true)
        if (item.mediaSources.size > 1 || audioStreams.isNotEmpty() || subtitleStreams.isNotEmpty() || canDownloadSubtitles) {
            item(key = "tracks") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(EstuaryColors.Surface, RoundedCornerShape(12.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (item.mediaSources.size > 1) {
                        Text(
                            text = d.mediaVersionsTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = EstuaryColors.TextPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item.mediaSources.forEach { src ->
                                val selected = src.id == mediaSource?.id
                                EstuaryFilterChip(
                                    selected = selected,
                                    onClick = { onSelectMediaSource(src.id) },
                                    label = src.name.ifBlank { src.container?.uppercase() ?: d.versionFallback }
                                )
                            }
                        }
                    }

                    if (audioStreams.isNotEmpty()) {
                        Text(
                            text = d.audioTracksTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = EstuaryColors.TextPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            audioStreams.forEach { stream ->
                                val selected = stream.index == selectedAudioStreamIndex
                                EstuaryFilterChip(
                                    selected = selected,
                                    onClick = { onSelectAudioStream(stream.index) },
                                    label = stream.label()
                                )
                            }
                        }
                    }

                    if (subtitleStreams.isNotEmpty() || canDownloadSubtitles) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = d.subtitlesTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = EstuaryColors.TextPrimary
                            )
                            if (canDownloadSubtitles) {
                                EstuaryActionButton(
                                    text = if (showSubtitleSearch) d.hideSearch else d.downloadSubtitles,
                                    isPrimary = false,
                                    onClick = {
                                        val next = !showSubtitleSearch
                                        showSubtitleSearch = next
                                        if (next && remoteSubtitles.isEmpty() && !isSearchingSubtitles) {
                                            onSearchRemoteSubtitles(item.id, subtitleSearchLanguage)
                                        }
                                    },
                                    leadingIcon = { Icon(Icons.Default.Subtitles, contentDescription = null) }
                                )
                            }
                        }
                        if (subtitleStreams.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                EstuaryFilterChip(
                                    selected = selectedSubtitleStreamIndex == null,
                                    onClick = { onSelectSubtitleStream(null) },
                                    label = d.off
                                )
                                subtitleStreams.forEach { stream ->
                                    val selected = stream.index == selectedSubtitleStreamIndex
                                    EstuaryFilterChip(
                                        selected = selected,
                                        onClick = { onSelectSubtitleStream(stream.index) },
                                        label = stream.label()
                                    )
                                }
                            }
                        }
                        if (canDownloadSubtitles && showSubtitleSearch) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(EstuaryColors.SurfaceElevated.copy(alpha = 0.7f))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf("ces" to d.langCzechCz, "slk" to d.langSlovakSk, "eng" to d.langEnglishEn).forEach { (lang, label) ->
                                        EstuaryFilterChip(
                                            selected = subtitleSearchLanguage.equals(lang, ignoreCase = true),
                                            onClick = { onSearchRemoteSubtitles(item.id, lang) },
                                            label = label
                                        )
                                    }
                                }
                                if (isSearchingSubtitles) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.width(18.dp).height(18.dp),
                                            strokeWidth = 2.dp,
                                            color = EstuaryColors.AccentBright
                                        )
                                        Text(d.searchingSubtitles, style = MaterialTheme.typography.bodySmall, color = EstuaryColors.TextSecondary)
                                    }
                                }
                                if (!subtitleSearchStatus.isNullOrBlank()) {
                                    Text(
                                        text = subtitleSearchStatus,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (subtitleSearchStatus.startsWith("Chyba") || subtitleSearchStatus.startsWith(d.errorPrefix)) EstuaryColors.Error else EstuaryColors.AccentBright
                                    )
                                }
                                remoteSubtitles.take(12).forEach { sub ->
                                    val subShape = RoundedCornerShape(8.dp)
                                    val isDownloading = isDownloadingSubtitleId == sub.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(subShape)
                                            .background(EstuaryColors.Surface)
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = sub.name.ifBlank { d.subtitlesTitle },
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = EstuaryColors.TextPrimary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val meta = buildList {
                                                sub.providerName?.takeIf { it.isNotBlank() }?.let(this::add)
                                                sub.format?.takeIf { it.isNotBlank() }?.let { add(it.uppercase()) }
                                                sub.downloadCount?.let { add(d.downloadsCount(it)) }
                                                if (sub.isHashMatch == true) add(d.hashMatch)
                                            }.joinToString(" • ")
                                            if (meta.isNotBlank()) {
                                                Text(
                                                    text = meta,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (sub.isHashMatch == true) EstuaryColors.Success else EstuaryColors.TextSecondary
                                                )
                                            }
                                        }
                                        EstuaryActionButton(
                                            text = if (isDownloading) d.downloadingShort else d.downloadShort,
                                            isPrimary = sub.isHashMatch == true,
                                            onClick = {
                                                if (!isDownloading && sub.id.isNotBlank()) {
                                                    onDownloadRemoteSubtitle(item.id, sub.id)
                                                }
                                            },
                                            leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (tracks.isNotEmpty()) {
            item(key = "tracks-header") {
                Text(
                    text = "Skladby (${tracks.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = EstuaryColors.TextPrimary
                )
            }
            items(tracks, key = { it.id }) { track ->
                val shape = RoundedCornerShape(8.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.01f)
                        .background(EstuaryColors.Surface)
                        .clickable { onPlay(track, false) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = EstuaryColors.AccentBright)
                    val trackNum = track.indexNumber?.let { "$it. " } ?: ""
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$trackNum${track.name}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary
                        )
                        val artist = track.artists.joinToString(", ").ifBlank { track.albumArtist.orEmpty() }
                        if (artist.isNotBlank()) {
                            Text(
                                text = artist,
                                style = MaterialTheme.typography.labelSmall,
                                color = EstuaryColors.TextSecondary
                            )
                        }
                    }
                    if (track.durationMs > 0) {
                        Text(
                            text = formatDurationMs(track.durationMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = EstuaryColors.TextSecondary
                        )
                    }
                }
            }
        }

        if (seasons.isNotEmpty()) {
            item(key = "seasons") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = d.seasonsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = EstuaryColors.TextPrimary
                    )
                    val seasonsRowState = rememberLazyListState()
                    HorizontalScrollRowContainer(
                        state = seasonsRowState,
                        arrowSize = 28.dp,
                        horizontalInset = 2.dp,
                        showArrowsWhenIdleOnDesktop = false,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        LazyRow(
                            state = seasonsRowState,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(seasons, key = { it.id }) { season ->
                                val selected = season.id == selectedSeasonId
                                EstuaryFilterChip(
                                    selected = selected,
                                    onClick = { onSelectSeason(item.id, season.id) },
                                    label = season.name,
                                    containerColor = EstuaryColors.SurfaceSolid
                                )
                            }
                        }
                    }
                }
            }
        }

        if (episodes.isNotEmpty()) {
            item(key = "episodes-header") {
                Text(
                    text = d.episodesTitle(episodes.size),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = EstuaryColors.TextPrimary
                )
            }
            items(episodes, key = { it.id }) { episode ->
                val shape = RoundedCornerShape(8.dp)
                val epReq = remember(episode.id) { FocusRequester() }
                DisposableEffect(episode.id, epReq) {
                    episodeRequesters[episode.id] = epReq
                    onDispose { if (episodeRequesters[episode.id] === epReq) episodeRequesters.remove(episode.id) }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(epReq)
                        .clip(shape)
                        .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.01f)
                        .background(EstuaryColors.Surface)
                        .clickable {
                            lastEpisodeId = episode.id
                            onEpisodeSelected(episode.id)
                            onPlay(episode, true)
                        }
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val thumb = apiClient.thumbOrPrimaryUrl(session, episode, maxWidth = 360)
                    Box(
                        modifier = Modifier
                            .width(140.dp)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(EstuaryColors.SurfaceElevated)
                    ) {
                        if (thumb != null) {
                            AsyncImage(
                                model = thumb,
                                contentDescription = episode.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        if (episode.playedPercentage > 0.01f) {
                            LinearProgressIndicator(
                                progress = { episode.playedPercentage },
                                color = EstuaryColors.AccentBright,
                                trackColor = Color(0x66000000),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .align(Alignment.BottomCenter)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val epNum = episode.indexNumber?.let { "$it. " } ?: ""
                        Text(
                            text = "$epNum${episode.name}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary
                        )
                        if (!episode.overview.isNullOrBlank()) {
                            Text(
                                text = episode.overview,
                                style = MaterialTheme.typography.bodySmall,
                                color = EstuaryColors.TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (episode.durationMs > 0) {
                            Text(
                                text = formatDurationMs(episode.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = EstuaryColors.AccentBright
                            )
                        }
                    }
                    EstuaryActionButton(
                        text = d.play,
                        isPrimary = true,
                        onClick = { onPlay(episode, true) },
                        modifier = Modifier.focusProperties { canFocus = false }
                    )
                }
            }
        }

        if (item.people.isNotEmpty()) {
            item(key = "cast") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = d.castTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = EstuaryColors.TextPrimary
                    )
                    val castRowState = rememberLazyListState()
                    HorizontalScrollRowContainer(
                        state = castRowState,
                        arrowSize = 32.dp,
                        horizontalInset = 4.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        LazyRow(
                            state = castRowState,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(item.people.take(15)) { person ->
                                Column(
                                    modifier = Modifier
                                        .width(130.dp)
                                        .background(EstuaryColors.Surface, RoundedCornerShape(8.dp))
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = person.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = EstuaryColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!person.role.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = person.role,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EstuaryColors.TextSecondary,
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
    }
}
