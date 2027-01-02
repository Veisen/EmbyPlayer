package cz.sferaplay.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sferaplay.shared.generated.resources.Res
import sferaplay.shared.generated.resources.app_icon
import org.jetbrains.compose.resources.painterResource
import coil3.compose.AsyncImage
import cz.sferaplay.emby.EmbyApiClient
import cz.sferaplay.i18n.LocalAppStrings
import cz.sferaplay.model.EmbyChapterInfo
import cz.sferaplay.model.EmbyItem
import cz.sferaplay.model.EmbyMediaStream
import cz.sferaplay.model.ServerSession
import cz.sferaplay.player.PlayerUiState
import cz.sferaplay.weather.WeatherClient
import cz.sferaplay.weather.WeatherData
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private enum class OsdInitialFocus {
    PLAY_PAUSE,
    SEEK_BAR
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EstuaryPlayerScreen(
    playerState: PlayerUiState,
    session: ServerSession? = null,
    apiClient: EmbyApiClient? = null,
    nextQueueItem: EmbyItem?,
    voiceSearchSupported: Boolean = false,
    autoPlayNextEpisode: Boolean = true,
    autoSkipIntro: Boolean = false,
    suppressUpNext: Boolean = false,
    clockText: String = "",
    dateText: String = "",
    weatherData: WeatherData? = null,
    useFahrenheit: Boolean = false,
    showPlayerClock: Boolean = false,
    showPlayerDate: Boolean = false,
    showPlayerWeather: Boolean = false,
    videoSurface: @Composable (Modifier) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSelectAudioStream: (EmbyMediaStream) -> Unit,
    onSelectSubtitleStream: (EmbyMediaStream?) -> Unit,
    onAdjustAudioDelay: (Long) -> Unit,
    onAdjustSubtitleDelay: (Long) -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit = {},
    selectedQualityHeight: Int = 0,
    onSelectQualityHeight: (Int) -> Unit = {},
    transcodingAvailable: Boolean = true,
    playbackNotice: String? = null,
    playbackNoticeTick: Int = 0,
    onPlayNext: () -> Unit,
    onPlayNextAutomatic: () -> Unit = onPlayNext,
    onVoiceSearch: () -> Unit = {},
    onRegisterBackIntercept: (((() -> Boolean)?) -> Unit) = {},
    onToggleFavorite: ((EmbyItem) -> Unit)? = null,
    onRetry: (Boolean) -> Unit = {},
    onStop: () -> Unit = {},
    onClose: () -> Unit
) {
    val strings = LocalAppStrings.current
    val p = strings.player
    val effectiveStop: () -> Unit = {
        onStop()
        onClose()
    }
    var controlsVisible by remember { mutableStateOf(true) }
    var initialOsdFocus by remember { mutableStateOf(OsdInitialFocus.PLAY_PAUSE) }
    var showAudioDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showChaptersDialog by remember { mutableStateOf(false) }
    var showToolsDialog by remember { mutableStateOf(false) }
    var showSyncDialog by remember { mutableStateOf(false) }
    var returnToToolsOnDismiss by remember { mutableStateOf(false) }
    var lastInteractionTick by remember { mutableIntStateOf(0) }
    var chapterFeedbackVisible by remember { mutableStateOf(false) }
    var chapterFeedbackText by remember { mutableStateOf("") }
    var chapterFeedbackForward by remember { mutableStateOf(true) }
    var chapterFeedbackTick by remember { mutableIntStateOf(0) }
    var lastChapterJumpIdx by remember { mutableStateOf<Int?>(null) }

    val playerRootFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }
    val seekBarFocusRequester = remember { FocusRequester() }
    val closeButtonFocusRequester = remember { FocusRequester() }
    val errorRetryFocusRequester = remember { FocusRequester() }
    val errorSecondaryFocusRequester = remember { FocusRequester() }
    val hasError = !playerState.errorMessage.isNullOrBlank()

    val item = playerState.currentItem
    val chapters = remember(item?.id, item?.chapters) {
        item?.chapters.orEmpty().sortedBy { it.startPositionTicks }
    }
    val durationMs = playerState.durationMs.coerceAtLeast(item?.durationMs ?: 0L).coerceAtLeast(1L)

    // Intro / Credits marker detection (Jellyfin MediaSegments, Emby MarkerType, or chapter name fallback)
    val mediaSegments = playerState.resolvedPlayback?.mediaSegments.orEmpty()
    val introRangeMs = remember(chapters, mediaSegments, durationMs) {
        val segIntro = mediaSegments.firstOrNull { seg ->
            seg.type.equals("Intro", ignoreCase = true) &&
                seg.endMs.coerceAtMost(durationMs) - seg.startMs >= 5_000L &&
                seg.endMs.coerceAtMost(durationMs) - seg.startMs <= 300_000L
        }
        if (segIntro != null) {
            return@remember segIntro.startMs.coerceAtLeast(0L) to segIntro.endMs.coerceAtMost(durationMs)
        }
        val startIdx = chapters.indexOfFirst { it.isIntroStart }
        if (startIdx < 0) return@remember null
        val startMs = chapters[startIdx].startPositionMs
        val explicitEnd = chapters.drop(startIdx + 1).firstOrNull { it.isIntroEnd }?.startPositionMs
        val nextChapterEnd = chapters.getOrNull(startIdx + 1)?.startPositionMs
        val endMs = (explicitEnd ?: nextChapterEnd ?: (startMs + 90_000L))
            .coerceAtMost(durationMs)
            .coerceAtLeast(startMs)
        if (endMs - startMs >= 5_000L && endMs - startMs <= 300_000L) startMs to endMs else null
    }
    val creditsStartMs = remember(chapters, mediaSegments, durationMs) {
        val segOutro = mediaSegments.lastOrNull { seg ->
            seg.type.equals("Outro", ignoreCase = true) &&
                seg.startMs > 60_000L &&
                seg.startMs < durationMs - 2_000L
        }?.startMs
        val marker = chapters.lastOrNull { it.isCreditsStart }?.startPositionMs
        when {
            segOutro != null -> segOutro
            marker != null && marker > 60_000L && marker < durationMs - 2_000L -> marker
            durationMs > 120_000L -> durationMs - 20_000L
            else -> null
        }
    }
    var autoSkippedIntroForItemId by remember(item?.id) { mutableStateOf<String?>(null) }
    var upNextDismissedForItemId by remember(item?.id) { mutableStateOf<String?>(null) }
    var upNextTriggeredForItemId by remember(item?.id) { mutableStateOf<String?>(null) }
    // Sleep timer: -1 = end of video, 0 = off, >0 = remaining seconds
    var sleepTimerRemainingSec by remember { mutableIntStateOf(0) }
    LaunchedEffect(sleepTimerRemainingSec, playerState.isActive) {
        if (!playerState.isActive) {
            sleepTimerRemainingSec = 0
            return@LaunchedEffect
        }
        if (sleepTimerRemainingSec > 0) {
            delay(1000)
            if (sleepTimerRemainingSec == 1) {
                sleepTimerRemainingSec = 0
                onStop()
            } else {
                sleepTimerRemainingSec -= 1
            }
        }
    }
    LaunchedEffect(sleepTimerRemainingSec, playerState.positionMs, durationMs, item?.id) {
        if (sleepTimerRemainingSec == -1 && durationMs > 10_000L && playerState.positionMs >= durationMs - 2_000L) {
            sleepTimerRemainingSec = 0
            upNextDismissedForItemId = item?.id
            onStop()
        }
    }
    var draggingFraction by remember { mutableStateOf<Float?>(null) }
    val progress = (playerState.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    val displayedFraction = draggingFraction ?: progress
    val displayedPosMs = (displayedFraction * durationMs).toLong().coerceIn(0L, durationMs)

    val currentChapterIdx = remember(chapters, displayedPosMs) {
        if (chapters.isEmpty()) -1
        else chapters.indexOfLast { it.startPositionMs <= displayedPosMs + 500L }
    }
    val currentChapter = chapters.getOrNull(currentChapterIdx)

    val jumpPreviousChapterOrRestart: () -> Unit = {
        lastInteractionTick++
        if (chapters.isNotEmpty()) {
            val idx = currentChapterIdx
            if (idx >= 0) {
                val curStart = chapters[idx].startPositionMs
                if (displayedPosMs - curStart > 3_500L || idx == 0) {
                    onSeekTo(curStart)
                } else {
                    onSeekTo(chapters[idx - 1].startPositionMs)
                }
            } else {
                onSeekTo(0L)
            }
        } else {
            onSeekTo(0L)
        }
    }

    val jumpNextChapterOrItem: () -> Unit = {
        lastInteractionTick++
        if (chapters.isNotEmpty() && currentChapterIdx + 1 < chapters.size) {
            onSeekTo(chapters[currentChapterIdx + 1].startPositionMs)
        } else if (nextQueueItem != null) {
            onPlayNext()
        }
    }

    var playbackNoticeVisible by remember { mutableStateOf(false) }
    LaunchedEffect(playbackNotice, playbackNoticeTick) {
        if (!playbackNotice.isNullOrBlank()) {
            playbackNoticeVisible = true
            delay(6_000L)
            playbackNoticeVisible = false
        } else {
            playbackNoticeVisible = false
        }
    }

    LaunchedEffect(chapterFeedbackTick) {
        if (chapterFeedbackTick > 0) {
            delay(2200)
            chapterFeedbackVisible = false
            lastChapterJumpIdx = null
        }
    }
    LaunchedEffect(controlsVisible) {
        if (controlsVisible) {
            chapterFeedbackVisible = false
            lastChapterJumpIdx = null
        }
    }

    val stepChapterWhileHidden: (Boolean) -> Unit = { forward ->
        chapterFeedbackForward = forward
        val baseIdx = (lastChapterJumpIdx ?: currentChapterIdx).coerceIn(0, chapters.lastIndex)
        if (forward) {
            if (baseIdx + 1 < chapters.size) {
                val targetIdx = baseIdx + 1
                val chap = chapters[targetIdx]
                onSeekTo(chap.startPositionMs)
                lastChapterJumpIdx = targetIdx
                val chapLabel = chap.name?.takeIf { it.isNotBlank() } ?: p.chapterFallback(targetIdx + 1)
                chapterFeedbackText = "${targetIdx + 1}/${chapters.size} • $chapLabel (${formatPlayerHms(chap.startPositionMs)})"
            } else {
                val lastIdx = chapters.lastIndex
                val chap = chapters[lastIdx]
                val chapLabel = chap.name?.takeIf { it.isNotBlank() } ?: p.chapterFallback(lastIdx + 1)
                chapterFeedbackText = p.lastChapter(lastIdx + 1, chapters.size, chapLabel)
            }
        } else {
            val curStart = chapters[baseIdx].startPositionMs
            val alreadyAtFirst = baseIdx == 0 && lastChapterJumpIdx == 0
            val shouldRestartCurrent = lastChapterJumpIdx == null &&
                (displayedPosMs - curStart > 3_500L || baseIdx == 0)
            val targetIdx = if (shouldRestartCurrent) baseIdx else (baseIdx - 1).coerceAtLeast(0)
            val chap = chapters[targetIdx]
            onSeekTo(chap.startPositionMs)
            lastChapterJumpIdx = targetIdx
            val chapLabel = chap.name?.takeIf { it.isNotBlank() } ?: p.chapterFallback(targetIdx + 1)
            chapterFeedbackText = if (alreadyAtFirst) {
                p.firstChapter(chapters.size, chapLabel)
            } else {
                "${targetIdx + 1}/${chapters.size} • $chapLabel (${formatPlayerHms(chap.startPositionMs)})"
            }
        }
        chapterFeedbackVisible = true
        chapterFeedbackTick++
    }

    val anySubDialogOpen = showAudioDialog || showSubtitleDialog || showChaptersDialog || showToolsDialog || showSyncDialog

    val dismissSubDialog: () -> Unit = {
        val reopenTools = returnToToolsOnDismiss
        returnToToolsOnDismiss = false
        when {
            showSyncDialog -> showSyncDialog = false
            showChaptersDialog -> showChaptersDialog = false
            showAudioDialog -> showAudioDialog = false
            showSubtitleDialog -> showSubtitleDialog = false
        }
        if (reopenTools) {
            showToolsDialog = true
        }
    }

    DisposableEffect(Unit) {
        onRegisterBackIntercept {
            when {
                showSyncDialog || showChaptersDialog || showAudioDialog || showSubtitleDialog -> {
                    dismissSubDialog()
                    true
                }
                showToolsDialog -> {
                    returnToToolsOnDismiss = false
                    showToolsDialog = false
                    true
                }
                controlsVisible && !hasError && !playerState.isExternalDesktopWindow -> {
                    controlsVisible = false
                    true
                }
                else -> false
            }
        }
        onDispose {
            onRegisterBackIntercept(null)
        }
    }

    LaunchedEffect(suppressUpNext) {
        if (suppressUpNext) {
            controlsVisible = false
        }
    }

    LaunchedEffect(hasError, anySubDialogOpen, suppressUpNext) {
        if (hasError && !anySubDialogOpen && !suppressUpNext) {
            controlsVisible = true
            delay(40)
            runCatching { errorRetryFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(controlsVisible, anySubDialogOpen, suppressUpNext, hasError) {
        if (!anySubDialogOpen && !suppressUpNext) {
            if (hasError) {
                delay(40)
                runCatching { errorRetryFocusRequester.requestFocus() }
            } else if (controlsVisible) {
                delay(20)
                val targetRequester = if (initialOsdFocus == OsdInitialFocus.SEEK_BAR) {
                    seekBarFocusRequester
                } else {
                    playPauseFocusRequester
                }
                runCatching { targetRequester.requestFocus() }
            } else {
                delay(20)
                if (runCatching { playerRootFocusRequester.requestFocus() }.isFailure) {
                    delay(50)
                    runCatching { playerRootFocusRequester.requestFocus() }
                }
            }
        }
    }

    LaunchedEffect(controlsVisible, playerState.isPlaying, anySubDialogOpen, suppressUpNext, lastInteractionTick) {
        if (controlsVisible && playerState.isPlaying && !anySubDialogOpen && !suppressUpNext) {
            delay(5.seconds)
            controlsVisible = false
        }
    }

    var endClockLabel by remember { mutableStateOf("") }
    LaunchedEffect(displayedPosMs, durationMs, controlsVisible) {
        if (controlsVisible) {
            val remaining = (durationMs - displayedPosMs).coerceAtLeast(0L)
            val endLocal = (Clock.System.now() + remaining.milliseconds).toLocalDateTime(TimeZone.currentSystemDefault())
            val hh = endLocal.hour.toString().padStart(2, '0')
            val mm = endLocal.minute.toString().padStart(2, '0')
            endClockLabel = "$hh:$mm"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(playerRootFocusRequester)
            .focusProperties { canFocus = !controlsVisible && !hasError && !anySubDialogOpen && !suppressUpNext }
            .focusable()
            .onPreviewKeyEvent { event ->
                if (suppressUpNext) return@onPreviewKeyEvent false
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                lastInteractionTick++

                if (anySubDialogOpen) {
                    val closeByToggle = when (event.key) {
                        Key.Menu, Key.Settings, Key.Button13 -> showToolsDialog
                        Key.Captions, Key.TvTeletext, Key.ProgramGreen -> showSubtitleDialog
                        Key.MediaAudioTrack, Key.ProgramRed -> showAudioDialog
                        Key.ProgramBlue -> showChaptersDialog
                        Key.ProgramYellow -> showSyncDialog
                        else -> false
                    }
                    if (event.key == Key.Back || event.key == Key.Escape || event.key == Key.Backspace || closeByToggle) {
                        if (showSyncDialog || showChaptersDialog || showAudioDialog || showSubtitleDialog) {
                            dismissSubDialog()
                        } else {
                            returnToToolsOnDismiss = false
                            showToolsDialog = false
                        }
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }

                when (event.key) {
                    Key.Backspace,
                    Key.MediaStop -> {
                        effectiveStop()
                        true
                    }
                    Key.MediaPlayPause -> {
                        if (!controlsVisible) initialOsdFocus = OsdInitialFocus.PLAY_PAUSE
                        onTogglePlayPause()
                        controlsVisible = true
                        true
                    }
                    Key.MediaPlay -> {
                        if (!controlsVisible) initialOsdFocus = OsdInitialFocus.PLAY_PAUSE
                        if (!playerState.isPlaying) onTogglePlayPause()
                        controlsVisible = true
                        true
                    }
                    Key.MediaPause -> {
                        if (!controlsVisible) initialOsdFocus = OsdInitialFocus.PLAY_PAUSE
                        if (playerState.isPlaying) onTogglePlayPause()
                        controlsVisible = true
                        true
                    }
                    Key.MediaFastForward -> {
                        if (!controlsVisible) initialOsdFocus = OsdInitialFocus.SEEK_BAR
                        onSeekBy(30_000L)
                        controlsVisible = true
                        true
                    }
                    Key.MediaRewind -> {
                        if (!controlsVisible) initialOsdFocus = OsdInitialFocus.SEEK_BAR
                        onSeekBy(-10_000L)
                        controlsVisible = true
                        true
                    }
                    Key.MediaPrevious -> {
                        jumpPreviousChapterOrRestart()
                        controlsVisible = true
                        true
                    }
                    Key.MediaNext -> {
                        jumpNextChapterOrItem()
                        controlsVisible = true
                        true
                    }
                    Key.Info -> {
                        if (!controlsVisible) {
                            initialOsdFocus = OsdInitialFocus.PLAY_PAUSE
                            controlsVisible = true
                        } else if (!hasError && !playerState.isExternalDesktopWindow) {
                            controlsVisible = false
                        }
                        true
                    }
                    Key.Menu,
                    Key.Settings,
                    Key.Button13 -> {
                        showToolsDialog = true
                        controlsVisible = true
                        true
                    }
                    Key.Captions,
                    Key.TvTeletext,
                    Key.ProgramGreen -> {
                        showSubtitleDialog = true
                        controlsVisible = true
                        true
                    }
                    Key.MediaAudioTrack,
                    Key.ProgramRed -> {
                        showAudioDialog = true
                        controlsVisible = true
                        true
                    }
                    Key.ProgramYellow -> {
                        val intro = introRangeMs
                        if (intro != null &&
                            !autoSkipIntro &&
                            playerState.positionMs in intro.first until (intro.second - 1_500L)
                        ) {
                            onSeekTo(intro.second)
                            chapterFeedbackForward = true
                            chapterFeedbackText = p.introSkipped
                            chapterFeedbackVisible = true
                            chapterFeedbackTick++
                        } else {
                            showSyncDialog = true
                            controlsVisible = true
                        }
                        true
                    }
                    Key.ProgramBlue -> {
                        if (chapters.isNotEmpty()) {
                            showChaptersDialog = true
                            controlsVisible = true
                        } else if (!hasError && !playerState.isExternalDesktopWindow) {
                            controlsVisible = !controlsVisible
                        }
                        true
                    }
                    Key.Bookmark -> {
                        val playingItem = item
                        if (playingItem != null && onToggleFavorite != null) {
                            onToggleFavorite(playingItem)
                            true
                        } else {
                            false
                        }
                    }
                    Key.ChannelUp,
                    Key.PageUp -> {
                        if (chapters.size > 1) {
                            stepChapterWhileHidden(true)
                        } else {
                            onSeekBy(60_000L)
                            if (!controlsVisible) initialOsdFocus = OsdInitialFocus.SEEK_BAR
                            controlsVisible = true
                        }
                        true
                    }
                    Key.ChannelDown,
                    Key.PageDown -> {
                        if (chapters.size > 1) {
                            stepChapterWhileHidden(false)
                        } else {
                            onSeekBy(-60_000L)
                            if (!controlsVisible) initialOsdFocus = OsdInitialFocus.SEEK_BAR
                            controlsVisible = true
                        }
                        true
                    }
                    Key.Zero, Key.NumPad0,
                    Key.One, Key.NumPad1,
                    Key.Two, Key.NumPad2,
                    Key.Three, Key.NumPad3,
                    Key.Four, Key.NumPad4,
                    Key.Five, Key.NumPad5,
                    Key.Six, Key.NumPad6,
                    Key.Seven, Key.NumPad7,
                    Key.Eight, Key.NumPad8,
                    Key.Nine, Key.NumPad9 -> {
                        if (hasError) return@onPreviewKeyEvent false
                        val digit = when (event.key) {
                            Key.Zero, Key.NumPad0 -> 0
                            Key.One, Key.NumPad1 -> 1
                            Key.Two, Key.NumPad2 -> 2
                            Key.Three, Key.NumPad3 -> 3
                            Key.Four, Key.NumPad4 -> 4
                            Key.Five, Key.NumPad5 -> 5
                            Key.Six, Key.NumPad6 -> 6
                            Key.Seven, Key.NumPad7 -> 7
                            Key.Eight, Key.NumPad8 -> 8
                            Key.Nine, Key.NumPad9 -> 9
                            else -> 0
                        }
                        onSeekTo((durationMs * digit) / 10L)
                        initialOsdFocus = OsdInitialFocus.SEEK_BAR
                        controlsVisible = true
                        true
                    }
                    else -> if (!controlsVisible && !hasError) {
                        when (event.key) {
                            Key.DirectionLeft -> {
                                initialOsdFocus = OsdInitialFocus.SEEK_BAR
                                onSeekBy(-10_000L)
                                controlsVisible = true
                                true
                            }
                            Key.DirectionRight -> {
                                initialOsdFocus = OsdInitialFocus.SEEK_BAR
                                onSeekBy(30_000L)
                                controlsVisible = true
                                true
                            }
                            Key.DirectionUp -> {
                                if (chapters.size > 1) {
                                    stepChapterWhileHidden(true)
                                } else {
                                    initialOsdFocus = OsdInitialFocus.SEEK_BAR
                                    controlsVisible = true
                                }
                                true
                            }
                            Key.DirectionDown -> {
                                if (chapters.size > 1) {
                                    stepChapterWhileHidden(false)
                                } else {
                                    initialOsdFocus = OsdInitialFocus.PLAY_PAUSE
                                    controlsVisible = true
                                }
                                true
                            }
                            Key.DirectionCenter,
                            Key.Enter,
                            Key.NumPadEnter,
                            Key.Info,
                            Key.Menu -> {
                                initialOsdFocus = OsdInitialFocus.PLAY_PAUSE
                                controlsVisible = true
                                true
                            }
                            Key.Spacebar -> {
                                initialOsdFocus = OsdInitialFocus.PLAY_PAUSE
                                onTogglePlayPause()
                                controlsVisible = true
                                true
                            }
                            else -> false
                        }
                    } else {
                        if ((event.key == Key.Back || event.key == Key.Escape) && !hasError && !playerState.isExternalDesktopWindow) {
                            controlsVisible = false
                            true
                        } else {
                            false
                        }
                    }
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                initialOsdFocus = OsdInitialFocus.PLAY_PAUSE
                lastInteractionTick++
                controlsVisible = !controlsVisible
            }
    ) {
        videoSurface(Modifier.fillMaxSize())

        if (playerState.isExternalDesktopWindow) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(EstuaryColors.Background),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(
                        text = p.mpvWindowTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = EstuaryColors.AccentBright
                    )
                    Text(
                        text = item?.name ?: "",
                        style = MaterialTheme.typography.headlineSmall,
                        color = EstuaryColors.TextPrimary
                    )
                    Text(
                        text = playerState.passthroughInfoLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = EstuaryColors.TextSecondary
                    )
                }
            }
        }

        if (playerState.isBuffering) {
            val bufferedAheadSec = ((playerState.bufferedPositionMs - playerState.positionMs).coerceAtLeast(0L)) / 1000L
            Surface(
                color = Color(0xCC030A14),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, EstuaryColors.BorderSubtle),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(
                        color = EstuaryColors.AccentBright,
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 3.dp
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = p.bufferingTitle,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        val detail = buildList {
                            if (playerState.bufferedPercentage > 0) add("${playerState.bufferedPercentage}%")
                            if (bufferedAheadSec > 0L) add(p.bufferAhead(bufferedAheadSec))
                        }.joinToString(" • ")
                        if (detail.isNotBlank()) {
                            Text(
                                text = detail,
                                color = EstuaryColors.AccentBright,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !controlsVisible && chapterFeedbackVisible && !anySubDialogOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .systemBarsPadding()
                .displayCutoutPadding()
                .padding(top = 24.dp)
        ) {
            Surface(
                color = EstuaryColors.SidebarBackground.copy(alpha = 0.92f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.5.dp, EstuaryColors.AccentBright.copy(alpha = 0.85f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (chapterFeedbackForward) Icons.Default.SkipNext else Icons.Default.SkipPrevious,
                        contentDescription = null,
                        tint = EstuaryColors.AccentBright,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = chapterFeedbackText,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Auto-skip intro or show Skip Intro pill
        val inIntroWindow = introRangeMs != null &&
            playerState.positionMs in introRangeMs.first until (introRangeMs.second - 1_500L)
        LaunchedEffect(inIntroWindow, autoSkipIntro, item?.id) {
            if (inIntroWindow && autoSkipIntro && item != null && autoSkippedIntroForItemId != item.id) {
                autoSkippedIntroForItemId = item.id
                onSeekTo(introRangeMs.second)
                chapterFeedbackForward = true
                chapterFeedbackText = p.introSkipped
                chapterFeedbackVisible = true
                chapterFeedbackTick++
            }
        }
        AnimatedVisibility(
            visible = inIntroWindow && !autoSkipIntro && !anySubDialogOpen && playerState.errorMessage == null && !playerState.isExternalDesktopWindow,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .systemBarsPadding()
                .displayCutoutPadding()
                .padding(end = 28.dp, bottom = if (controlsVisible) 186.dp else 44.dp)
        ) {
            EstuaryActionButton(
                text = p.skipIntro,
                isPrimary = true,
                onClick = {
                    introRangeMs?.let { (_, endMs) ->
                        autoSkippedIntroForItemId = item?.id
                        onSeekTo(endMs)
                    }
                },
                leadingIcon = { Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
        }

        // Up Next countdown card during credits / final 20 seconds
        val inUpNextWindow = nextQueueItem != null &&
            !suppressUpNext &&
            creditsStartMs != null &&
            playerState.positionMs >= creditsStartMs &&
            playerState.positionMs < durationMs &&
            upNextDismissedForItemId != item?.id &&
            !playerState.isExternalDesktopWindow &&
            playerState.errorMessage == null &&
            !anySubDialogOpen
        val remainingSeconds = if (inUpNextWindow) {
            ((durationMs - playerState.positionMs) / 1000L).coerceIn(0L, 60L)
        } else {
            -1L
        }
        LaunchedEffect(inUpNextWindow, remainingSeconds, autoPlayNextEpisode, playerState.isPlaying, item?.id) {
            if (inUpNextWindow && autoPlayNextEpisode && playerState.isPlaying && remainingSeconds == 0L && item != null && upNextTriggeredForItemId != item.id) {
                upNextTriggeredForItemId = item.id
                onPlayNextAutomatic()
            }
        }
        AnimatedVisibility(
            visible = inUpNextWindow && !inIntroWindow,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .systemBarsPadding()
                .displayCutoutPadding()
                .padding(end = 28.dp, bottom = if (controlsVisible) 186.dp else 44.dp)
        ) {
            nextQueueItem?.let { next ->
                Surface(
                    color = EstuaryColors.SidebarBackground.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.5.dp, EstuaryColors.AccentBright.copy(alpha = 0.9f)),
                    shadowElevation = 12.dp,
                    modifier = Modifier.widthIn(min = 260.dp, max = 380.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (autoPlayNextEpisode) p.nextInSec(remainingSeconds) else p.nextEpisode,
                            color = EstuaryColors.AccentBright,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = next.name,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EstuaryActionButton(
                                text = p.playNow,
                                isPrimary = true,
                                onClick = {
                                    upNextTriggeredForItemId = item?.id
                                    onPlayNext()
                                },
                                leadingIcon = { Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                            EstuaryActionButton(
                                text = strings.common.cancel,
                                isPrimary = false,
                                onClick = { upNextDismissedForItemId = item?.id }
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = controlsVisible || playerState.errorMessage != null || playerState.isExternalDesktopWindow,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .displayCutoutPadding()
            ) {
                val isNarrow = maxWidth < 720.dp
                val hPad = if (isNarrow) 14.dp else 24.dp

                val brandAndAudioSection: @Composable (Modifier) -> Unit = { mod ->
                    Row(
                        modifier = mod,
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isNarrow) 10.dp else 18.dp)
                    ) {
                        // Brand logo (SferaPlay)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Image(
                                painter = painterResource(Res.drawable.app_icon),
                                contentDescription = "SferaPlay",
                                modifier = Modifier.size(if (isNarrow) 24.dp else 28.dp)
                            )
                            Text(
                                text = "SferaPlay",
                                color = Color.White,
                                fontSize = if (isNarrow) 16.sp else 19.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // Speaker + compact stream mode indicator
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                tint = Color(0xFFE2E8F0),
                                modifier = Modifier.size(18.dp)
                            )
                            if (playerState.passthroughActive) {
                                Text(
                                    text = "PASSTHROUGH",
                                    color = EstuaryColors.AccentBright,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                            if (sleepTimerRemainingSec != 0) {
                                val sleepLabel = if (sleepTimerRemainingSec == -1) {
                                    p.sleepEnd
                                } else {
                                    val mins = (sleepTimerRemainingSec + 59) / 60
                                    p.sleepMins(mins)
                                }
                                Text(
                                    text = "• $sleepLabel",
                                    color = EstuaryColors.Gold,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                val seekBarSection: @Composable (Modifier) -> Unit = { mod ->
                    // Progress Bar + Elapsed/Total timestamps
                    Column(
                        modifier = mod,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = formatPlayerHms(displayedPosMs),
                                color = Color.White,
                                fontSize = if (isNarrow) 12.sp else 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (currentChapter != null) {
                                Text(
                                    text = "${currentChapterIdx + 1}/${chapters.size} • ${currentChapter.name ?: "Kapitola ${currentChapterIdx + 1}"}",
                                    color = EstuaryColors.AccentBright,
                                    fontSize = if (isNarrow) 11.sp else 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp).weight(1f, fill = false)
                                )
                            }
                            Text(
                                text = formatPlayerHms(durationMs),
                                color = Color(0xFFE2E8F0),
                                fontSize = if (isNarrow) 12.sp else 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        var isSliderFocused by remember { mutableStateOf(false) }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                                .focusRequester(seekBarFocusRequester)
                                .onFocusChanged { isSliderFocused = it.isFocused || it.hasFocus }
                                .onPreviewKeyEvent { keyEvent ->
                                    when (keyEvent.key) {
                                        Key.DirectionLeft -> {
                                            if (keyEvent.type == KeyEventType.KeyDown) {
                                                lastInteractionTick++
                                                onSeekBy(-10_000L)
                                            }
                                            true
                                        }
                                        Key.DirectionRight -> {
                                            if (keyEvent.type == KeyEventType.KeyDown) {
                                                lastInteractionTick++
                                                onSeekBy(30_000L)
                                            }
                                            true
                                        }
                                        Key.DirectionDown -> {
                                            if (keyEvent.type == KeyEventType.KeyDown) {
                                                lastInteractionTick++
                                                runCatching {
                                                    if (hasError) errorRetryFocusRequester.requestFocus()
                                                    else playPauseFocusRequester.requestFocus()
                                                }
                                            }
                                            true
                                        }
                                        Key.DirectionUp -> {
                                            if (keyEvent.type == KeyEventType.KeyDown) {
                                                lastInteractionTick++
                                                runCatching { closeButtonFocusRequester.requestFocus() }
                                            }
                                            true
                                        }
                                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                            if (keyEvent.type == KeyEventType.KeyDown) {
                                                lastInteractionTick++
                                                onTogglePlayPause()
                                            }
                                            true
                                        }
                                        else -> false
                                    }
                                }
                                .focusable()
                                .then(
                                    if (isSliderFocused) {
                                        Modifier.border(
                                            BorderStroke(1.5.dp, EstuaryColors.AccentBright),
                                            RoundedCornerShape(4.dp)
                                        )
                                    } else {
                                        Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            // Custom crisp blue progress track with buffered reserve & chapter tick markers underneath touch-only Slider
                            val bufferedFraction = (playerState.bufferedPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp)
                                    .height(8.dp)
                                    .background(Color(0x40FFFFFF))
                            ) {
                                if (bufferedFraction > 0.002f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(bufferedFraction)
                                            .fillMaxHeight()
                                            .background(Color(0x66A8E1FA))
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(displayedFraction.coerceIn(0f, 1f))
                                        .fillMaxHeight()
                                        .background(EstuaryColors.AccentBright)
                                )
                                if (chapters.size > 1 && durationMs > 0L) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        chapters.drop(1).forEach { chap ->
                                            val frac = (chap.startPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                            val x = size.width * frac
                                            drawLine(
                                                color = Color(0xEE030A14),
                                                start = Offset(x, 0f),
                                                end = Offset(x, size.height),
                                                strokeWidth = 2.dp.toPx()
                                            )
                                        }
                                    }
                                }
                            }

                            val seekSliderState = remember {
                                SliderState(value = displayedFraction.coerceIn(0f, 1f))
                            }
                            LaunchedEffect(displayedFraction, draggingFraction) {
                                if (draggingFraction == null) {
                                    seekSliderState.value = displayedFraction.coerceIn(0f, 1f)
                                }
                            }
                            Slider(
                                state = seekSliderState,
                                onValueChange = { fraction ->
                                    lastInteractionTick++
                                    draggingFraction = fraction
                                    seekSliderState.value = fraction
                                },
                                onValueChangeFinished = {
                                    val target = draggingFraction
                                    draggingFraction = null
                                    if (target != null) {
                                        lastInteractionTick++
                                        onSeekTo((target * durationMs).toLong())
                                    }
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.Transparent,
                                    activeTrackColor = Color.Transparent,
                                    inactiveTrackColor = Color.Transparent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusProperties { canFocus = false }
                            )
                        }

                        // Floating scrub preview card above seek bar while dragging
                        if (draggingFraction != null && item != null) {
                            val scrubChapIdx = currentChapterIdx
                            val scrubChap = currentChapter
                            val scrubThumbUrl = if (session != null && apiClient != null && scrubChap != null && scrubChapIdx >= 0) {
                                apiClient.chapterImageUrl(session, item.id, scrubChapIdx, scrubChap.imageTag, maxWidth = 320)
                            } else if (session != null && apiClient != null) {
                                apiClient.thumbOrPrimaryUrl(session, item, maxWidth = 320)
                            } else {
                                null
                            }
                            Surface(
                                color = EstuaryColors.SidebarBackground.copy(alpha = 0.96f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, EstuaryColors.AccentBright.copy(alpha = 0.8f)),
                                shadowElevation = 10.dp,
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .padding(top = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (scrubThumbUrl != null) {
                                        AsyncImage(
                                            model = scrubThumbUrl,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .width(112.dp)
                                                .height(63.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(EstuaryColors.SurfaceElevated)
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.padding(end = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = formatDurationMs(displayedPosMs),
                                            color = EstuaryColors.AccentBright,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        val scrubName = scrubChap?.name
                                        if (!scrubName.isNullOrBlank()) {
                                            Text(
                                                text = scrubName,
                                                color = Color.White,
                                                fontSize = 12.sp,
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

                val closeButton: @Composable () -> Unit = {
                    IconButton(
                        onClick = effectiveStop,
                        modifier = Modifier
                            .size(38.dp)
                            .focusRequester(closeButtonFocusRequester)
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                                    lastInteractionTick++
                                    runCatching { seekBarFocusRequester.requestFocus() }
                                    true
                                } else {
                                    false
                                }
                            }
                            .estuaryFocusBorder(shape = CircleShape)
                            .background(Color(0x55102C46), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = p.closePlayer,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // =========================================================================
                // TOP TRANSLUCENT OSD BAR (SferaPlay Logo | Time & SeekBar | Close X)
                // =========================================================================
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Color(0xC8030A14))
                        .padding(horizontal = hPad, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isNarrow) 8.dp else 0.dp)
                ) {
                    if (isNarrow) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            brandAndAudioSection(Modifier.weight(1f))
                            closeButton()
                        }
                        seekBarSection(Modifier.fillMaxWidth())
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            brandAndAudioSection(Modifier)
                            seekBarSection(Modifier.weight(1f))
                            closeButton()
                        }
                    }
                }

                if (!playerState.errorMessage.isNullOrBlank()) {
                    val showSecondaryRetry = playerState.playbackMethod != cz.sferaplay.model.PlaybackMethod.TRANSCODE
                    Surface(
                        color = Color(0xEB1A0B0E),
                        border = BorderStroke(1.5.dp, EstuaryColors.Error),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .widthIn(max = 560.dp)
                            .padding(20.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = playerState.errorMessage,
                                color = Color.White,
                                fontSize = 14.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                EstuaryActionButton(
                                    text = strings.common.retry,
                                    isPrimary = true,
                                    onClick = { onRetry(false) },
                                    modifier = Modifier
                                        .focusRequester(errorRetryFocusRequester)
                                        .onPreviewKeyEvent { ev ->
                                            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                            when (ev.key) {
                                                Key.DirectionRight -> {
                                                    if (showSecondaryRetry) {
                                                        runCatching { errorSecondaryFocusRequester.requestFocus() }
                                                        true
                                                    } else false
                                                }
                                                Key.DirectionUp -> {
                                                    runCatching { seekBarFocusRequester.requestFocus() }
                                                    true
                                                }
                                                Key.DirectionDown -> {
                                                    runCatching { playPauseFocusRequester.requestFocus() }
                                                    true
                                                }
                                                else -> false
                                            }
                                        }
                                )
                                if (showSecondaryRetry) {
                                    EstuaryActionButton(
                                        text = p.transcodeFallbackButton,
                                        isPrimary = false,
                                        onClick = { onRetry(true) },
                                        modifier = Modifier
                                            .focusRequester(errorSecondaryFocusRequester)
                                            .onPreviewKeyEvent { ev ->
                                                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                                when (ev.key) {
                                                    Key.DirectionLeft -> {
                                                        runCatching { errorRetryFocusRequester.requestFocus() }
                                                        true
                                                    }
                                                    Key.DirectionUp -> {
                                                        runCatching { seekBarFocusRequester.requestFocus() }
                                                        true
                                                    }
                                                    Key.DirectionDown -> {
                                                        runCatching { playPauseFocusRequester.requestFocus() }
                                                        true
                                                    }
                                                    else -> false
                                                }
                                            }
                                    )
                                }
                            }
                        }
                    }
                }

                // =========================================================================
                // BOTTOM TRANSLUCENT OSD PANEL (Thumb + Title/Season/Ep + 2x2 Flags + End Time + Controls)
                // =========================================================================
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Color(0xCC030A14))
                        .padding(horizontal = hPad, vertical = if (isNarrow) 12.dp else 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val thumbUrl = remember(session?.serverUrl, session?.userId, item?.id) {
                        if (session != null && apiClient != null && item != null) {
                            apiClient.thumbOrPrimaryUrl(session, item, maxWidth = 480)
                        } else {
                            null
                        }
                    }
                    val thumbBox: @Composable () -> Unit = {
                        Box(
                            modifier = Modifier
                                .width(if (isNarrow) 96.dp else 154.dp)
                                .aspectRatio(16f / 9f)
                                .graphicsLayer {
                                    shadowElevation = 10.dp.toPx()
                                    shape = EstuaryShapes.Card
                                    clip = true
                                }
                                .border(1.5.dp, EstuaryColors.SurfaceTopHighlight, EstuaryShapes.Card)
                                .background(EstuaryColors.SurfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            if (thumbUrl != null) {
                                AsyncImage(
                                    model = thumbUrl,
                                    contentDescription = item?.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Movie,
                                    contentDescription = null,
                                    tint = EstuaryColors.TextSecondary,
                                    modifier = Modifier.size(if (isNarrow) 26.dp else 34.dp)
                                )
                            }
                        }
                    }

                    val metadataColumn: @Composable (Modifier) -> Unit = { mod ->
                        Column(
                            modifier = mod,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            val isEpisode = item?.type.equals("Episode", ignoreCase = true)
                            val topSubtitle = when {
                                isEpisode && !item?.seriesName.isNullOrBlank() -> item.seriesName
                                else -> listOfNotNull(
                                    item?.productionYear?.toString(),
                                    playerState.playbackMethod.label,
                                    playerState.displayModeLabel.takeIf { it.isNotBlank() }?.let { "HDMI $it" }
                                ).joinToString(" • ").takeIf { it.isNotBlank() }
                            }
                            if (!topSubtitle.isNullOrBlank()) {
                                Text(
                                    text = topSubtitle,
                                    color = Color(0xFFE2E8F0),
                                    fontSize = if (isNarrow) 12.sp else 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Text(
                                text = item?.name ?: p.playerFallbackTitle,
                                color = Color.White,
                                fontSize = if (isNarrow) 17.sp else 23.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = if (isNarrow) 2 else 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (isEpisode) {
                                val seasonNum = item?.parentIndexNumber
                                val epNum = item?.indexNumber
                                val seParts = listOfNotNull(
                                    seasonNum?.let { p.seasonLabel(it) },
                                    epNum?.let { p.episodeLabel(it) },
                                    playerState.displayModeLabel.takeIf { it.isNotBlank() }?.let { "HDMI: $it" }
                                ).joinToString(if (isNarrow) " • " else "    ")
                                if (seParts.isNotBlank()) {
                                    Text(
                                        text = seParts,
                                        color = Color(0xFFCBD5E1),
                                        fontSize = if (isNarrow) 12.sp else 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                val subLine = buildList {
                                    if (currentChapter != null) {
                                        add(p.chapterOfLabel(currentChapterIdx + 1, chapters.size, currentChapter.name ?: ""))
                                    }
                                    item?.genres?.take(3)?.takeIf { it.isNotEmpty() }?.let { add(it.joinToString(", ")) }
                                    if (playerState.passthroughInfoLabel.isNotBlank()) add(playerState.passthroughInfoLabel)
                                }.joinToString(" • ")
                                if (subLine.isNotBlank()) {
                                    Text(
                                        text = subLine,
                                        color = Color(0xFFCBD5E1),
                                        fontSize = if (isNarrow) 12.sp else 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    val summary = remember(item?.id, item?.mediaSources) { item?.primaryMediaSummary() }
                    val vCodec = playerState.videoCodecLabel.ifBlank { summary?.videoCodec ?: "VIDEO" }.uppercase()
                    val vRes = when {
                        playerState.videoWidth >= 3800 -> "4K UHD"
                        playerState.videoWidth >= 1900 -> "1080 HD"
                        playerState.videoWidth >= 1260 -> "720p"
                        playerState.videoHeight > 0 -> "${playerState.videoHeight}p"
                        else -> summary?.resolutionLabel ?: "HD"
                    }
                    val hdrFlag = playerState.hdrFormatLabel
                        .ifBlank { summary?.hdrLabel.orEmpty() }
                        .ifBlank { if (playerState.isHdrVideo) "HDR" else "" }
                        .takeIf { it.isNotBlank() }
                    val rawAudio = playerState.audioCodecLabel.ifBlank { summary?.audioCodec ?: "AUDIO" }.uppercase()
                    val aCodec = when (rawAudio) {
                        "EAC3" -> "DD+"
                        "AC3" -> "DOLBY"
                        "TRUEHD" -> "TrueHD"
                        else -> rawAudio
                    }
                    val aChannels = summary?.audioChannels ?: "2.0"

                    // Upper tier: Thumbnail | Metadata | Technical Flags + End Time
                    if (isNarrow) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            thumbBox()
                            metadataColumn(Modifier.weight(1f))
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            PlayerOsdFlagBox(text = vCodec, compact = true)
                            PlayerOsdFlagBox(text = vRes, compact = true)
                            hdrFlag?.let { PlayerOsdFlagBox(text = it, compact = true, hdrLabel = it) }
                            PlayerOsdFlagBox(text = aCodec, compact = true)
                            PlayerOsdFlagBox(text = aChannels, compact = true)
                            if (endClockLabel.isNotBlank()) {
                                Text(
                                    text = p.endShort(endClockLabel),
                                    color = Color(0xFFE2E8F0),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(start = 4.dp)
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            thumbBox()
                            metadataColumn(Modifier.weight(1f))
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PlayerOsdFlagBox(text = vCodec)
                                    PlayerOsdFlagBox(text = vRes)
                                    hdrFlag?.let { PlayerOsdFlagBox(text = it, hdrLabel = it) }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PlayerOsdFlagBox(text = aCodec)
                                    PlayerOsdFlagBox(text = aChannels)
                                }
                                if (endClockLabel.isNotBlank()) {
                                    Text(
                                        text = p.endClock(endClockLabel),
                                        color = Color(0xFFE2E8F0),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = Color(0x26FFFFFF))

                    val focusAboveBottomOsd: () -> Boolean = {
                        runCatching {
                            if (hasError) errorRetryFocusRequester.requestFocus()
                            else seekBarFocusRequester.requestFocus()
                        }
                        true
                    }
                    val transportControls: @Composable (Modifier) -> Unit = { mod ->
                        Row(
                            modifier = mod,
                            horizontalArrangement = Arrangement.spacedBy(if (isNarrow) 4.dp else 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PlayerOsdIconButton(
                                icon = Icons.Default.SkipPrevious,
                                contentDescription = if (chapters.isNotEmpty()) p.prevChapter else p.toStart,
                                onClick = jumpPreviousChapterOrRestart,
                                onUp = focusAboveBottomOsd
                            )
                            PlayerOsdIconButton(
                                icon = Icons.Default.FastRewind,
                                contentDescription = p.back10s,
                                onClick = {
                                    lastInteractionTick++
                                    onSeekBy(-10_000L)
                                },
                                onUp = focusAboveBottomOsd
                            )
                            PlayerOsdIconButton(
                                icon = if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = p.playPause,
                                emphasized = true,
                                modifier = Modifier.focusRequester(playPauseFocusRequester),
                                onClick = {
                                    lastInteractionTick++
                                    onTogglePlayPause()
                                },
                                onUp = focusAboveBottomOsd
                            )
                            PlayerOsdIconButton(
                                icon = Icons.Default.Stop,
                                contentDescription = p.stopPlayback,
                                onClick = {
                                    lastInteractionTick++
                                    effectiveStop()
                                },
                                onUp = focusAboveBottomOsd
                            )
                            PlayerOsdIconButton(
                                icon = Icons.Default.FastForward,
                                contentDescription = p.forward30s,
                                onClick = {
                                    lastInteractionTick++
                                    onSeekBy(30_000L)
                                },
                                onUp = focusAboveBottomOsd
                            )
                            PlayerOsdIconButton(
                                icon = Icons.Default.SkipNext,
                                contentDescription = when {
                                    chapters.isNotEmpty() && currentChapterIdx + 1 < chapters.size -> p.nextChapter
                                    nextQueueItem != null -> p.nextItem(nextQueueItem.name)
                                    else -> p.nextChapter
                                },
                                enabled = (chapters.isNotEmpty() && currentChapterIdx + 1 < chapters.size) || nextQueueItem != null,
                                onClick = jumpNextChapterOrItem,
                                onUp = focusAboveBottomOsd
                            )
                        }
                    }

                    val quickActionsContent: @Composable () -> Unit = {
                        if (chapters.isNotEmpty()) {
                            PlayerOsdSmallAction(
                                icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                                label = p.chaptersCount(chapters.size),
                                onClick = {
                                    returnToToolsOnDismiss = false
                                    showChaptersDialog = true
                                },
                                onUp = focusAboveBottomOsd
                            )
                        }
                        PlayerOsdIconButton(
                            icon = Icons.Default.Audiotrack,
                            contentDescription = p.audioTracks,
                            onClick = {
                                returnToToolsOnDismiss = false
                                showAudioDialog = true
                            },
                            onUp = focusAboveBottomOsd
                        )
                        PlayerOsdIconButton(
                            icon = Icons.Default.Subtitles,
                            contentDescription = p.subtitles,
                            onClick = {
                                returnToToolsOnDismiss = false
                                showSubtitleDialog = true
                            },
                            onUp = focusAboveBottomOsd
                        )
                        PlayerOsdIconButton(
                            icon = Icons.Default.Settings,
                            contentDescription = p.playbackSettings,
                            onClick = {
                                returnToToolsOnDismiss = false
                                showToolsDialog = true
                            },
                            onUp = focusAboveBottomOsd
                        )
                    }

                    val showCornerClock = showPlayerClock && clockText.isNotBlank()
                    val showCornerDate = showPlayerDate && dateText.isNotBlank()
                    val showCornerWeather = showPlayerWeather && weatherData != null
                    val hasCornerInfo = showCornerClock || showCornerDate || showCornerWeather
                    val playerCornerInfo: @Composable (Modifier) -> Unit = { mod ->
                        Row(
                            modifier = mod,
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (showCornerWeather) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = WeatherClient.iconFor(weatherData.weatherCode, weatherData.isDay),
                                        contentDescription = null,
                                        tint = WeatherClient.iconTintFor(weatherData.weatherCode, weatherData.isDay),
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Text(
                                        text = WeatherClient.formatTemp(weatherData.temperatureC, useFahrenheit),
                                        color = Color.White.copy(alpha = 0.92f),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            if (showCornerWeather && (showCornerClock || showCornerDate)) {
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(22.dp)
                                        .background(Color(0x38FFFFFF))
                                )
                            }
                            if (showCornerClock || showCornerDate) {
                                Column(horizontalAlignment = Alignment.Start) {
                                    if (showCornerClock) {
                                        Text(
                                            text = clockText,
                                            color = Color.White.copy(alpha = 0.94f),
                                            fontSize = if (showCornerDate) 18.sp else 21.sp,
                                            lineHeight = if (showCornerDate) 19.sp else 22.sp,
                                            fontWeight = FontWeight.Light,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    if (showCornerDate) {
                                        Text(
                                            text = dateText,
                                            color = Color(0xFFD0DCE8).copy(alpha = 0.85f),
                                            fontSize = if (showCornerClock) 11.sp else 13.sp,
                                            fontWeight = if (showCornerClock) FontWeight.Normal else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Lower tier: Bottom-left info (under thumbnail) | Transport Controls | Quick Actions
                    if (isNarrow) {
                        transportControls(Modifier.align(Alignment.CenterHorizontally))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            quickActionsContent()
                        }
                        if (hasCornerInfo) {
                            playerCornerInfo(Modifier.align(Alignment.CenterHorizontally))
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (hasCornerInfo) {
                                playerCornerInfo(Modifier.align(Alignment.CenterStart))
                            }
                            transportControls(Modifier.align(Alignment.Center))
                            Row(
                                modifier = Modifier.align(Alignment.CenterEnd),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                quickActionsContent()
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = playbackNoticeVisible && !playbackNotice.isNullOrBlank() && !anySubDialogOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .systemBarsPadding()
                .displayCutoutPadding()
                .padding(
                    top = if (controlsVisible) 88.dp else 24.dp,
                    start = 20.dp,
                    end = 20.dp
                )
        ) {
            Surface(
                color = Color(0xF50B1628),
                shape = RoundedCornerShape(10.dp),
                shadowElevation = 16.dp,
                border = BorderStroke(1.5.dp, EstuaryColors.Gold)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = EstuaryColors.Gold,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = playbackNotice.orEmpty(),
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (showChaptersDialog) {
            ChaptersOverlay(
                itemId = item?.id.orEmpty(),
                chapters = chapters,
                currentChapterIndex = currentChapterIdx,
                session = session,
                apiClient = apiClient,
                onSelectChapter = { chap ->
                    onSeekTo(chap.startPositionMs)
                    returnToToolsOnDismiss = false
                    showChaptersDialog = false
                },
                onDismiss = dismissSubDialog
            )
        }

        if (showAudioDialog) {
            val streams = playerState.resolvedPlayback?.mediaSource?.mediaStreams
                ?.filter { it.type == "Audio" }.orEmpty()
            TrackSelectorOverlay(
                title = p.selectAudioTitle,
                streams = streams,
                selectedIndex = playerState.resolvedPlayback?.selectedAudioStreamIndex,
                allowDisable = false,
                onSelect = { stream ->
                    if (stream != null) onSelectAudioStream(stream)
                    returnToToolsOnDismiss = false
                    showAudioDialog = false
                },
                onDismiss = dismissSubDialog
            )
        }

        if (showSubtitleDialog) {
            val streams = playerState.resolvedPlayback?.mediaSource?.mediaStreams
                ?.filter { it.type == "Subtitle" }.orEmpty()
            TrackSelectorOverlay(
                title = p.selectSubtitleTitle,
                streams = streams,
                selectedIndex = playerState.resolvedPlayback?.selectedSubtitleStreamIndex,
                allowDisable = true,
                onSelect = { stream ->
                    onSelectSubtitleStream(stream)
                    returnToToolsOnDismiss = false
                    showSubtitleDialog = false
                },
                onDismiss = dismissSubDialog
            )
        }

        if (showToolsDialog) {
            PlayerToolsOverlay(
                playerState = playerState,
                nextQueueItem = nextQueueItem,
                hasChapters = chapters.isNotEmpty(),
                voiceSearchSupported = voiceSearchSupported,
                onOpenChapters = {
                    returnToToolsOnDismiss = true
                    showToolsDialog = false
                    showChaptersDialog = true
                },
                onOpenAudio = {
                    returnToToolsOnDismiss = true
                    showToolsDialog = false
                    showAudioDialog = true
                },
                onOpenSubtitles = {
                    returnToToolsOnDismiss = true
                    showToolsDialog = false
                    showSubtitleDialog = true
                },
                onOpenSync = {
                    returnToToolsOnDismiss = true
                    showToolsDialog = false
                    showSyncDialog = true
                },
                onSetPlaybackSpeed = onSetPlaybackSpeed,
                selectedQualityHeight = selectedQualityHeight,
                onSelectQualityHeight = { height ->
                    showToolsDialog = false
                    returnToToolsOnDismiss = false
                    onSelectQualityHeight(height)
                },
                transcodingAvailable = transcodingAvailable,
                playbackNotice = playbackNotice,
                sleepTimerRemainingSec = sleepTimerRemainingSec,
                onSetSleepTimerSec = { sleepTimerRemainingSec = it },
                onPlayNext = {
                    returnToToolsOnDismiss = false
                    showToolsDialog = false
                    onPlayNext()
                },
                onVoiceSearch = {
                    returnToToolsOnDismiss = false
                    showToolsDialog = false
                    onVoiceSearch()
                },
                onDismiss = {
                    returnToToolsOnDismiss = false
                    showToolsDialog = false
                }
            )
        }

        if (showSyncDialog) {
            SyncOffsetOverlay(
                audioDelayMs = playerState.audioDelayMs,
                subtitleDelayMs = playerState.subtitleDelayMs,
                onAdjustAudioDelay = onAdjustAudioDelay,
                onAdjustSubtitleDelay = onAdjustSubtitleDelay,
                onDismiss = dismissSubDialog
            )
        }
    }
}

@Composable
private fun PlayerOsdFlagBox(
    text: String,
    compact: Boolean = false,
    hdrLabel: String? = null
) {
    val style = hdrLabel?.let { hdrBadgeStyle(it, compactSurface = true) }
    val minWidth = when {
        style != null -> if (compact) 40.dp else 52.dp
        compact -> 48.dp
        else -> 72.dp
    }
    Box(
        modifier = Modifier
            .widthIn(min = minWidth)
            .clip(EstuaryShapes.Badge)
            .background(style?.containerColor ?: Color(0xB3071C30))
            .border(BorderStroke(1.dp, style?.borderColor ?: Color(0x55A8D8FF)), EstuaryShapes.Badge)
            .padding(horizontal = if (compact) 7.dp else 10.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = style?.contentColor ?: Color.White,
            fontSize = if (compact) 11.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun PlayerOsdIconButton(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    enabled: Boolean = true,
    onUp: (() -> Boolean)? = null,
    onClick: () -> Unit
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = CircleShape
    val bg = when {
        !enabled -> Color.Transparent
        hasFocus -> EstuaryColors.Accent
        emphasized -> Color(0x5512B5E5)
        else -> Color.Transparent
    }
    Box(
        modifier = modifier
            .size(if (emphasized) 48.dp else 42.dp)
            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp && onUp != null) {
                    onUp()
                } else {
                    false
                }
            }
            .clip(shape)
            .then(if (enabled) Modifier.estuaryFocusBorder(shape = shape, scaleOnFocus = 1.06f) else Modifier)
            .background(bg, shape)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) Color.White else Color(0x44FFFFFF),
            modifier = Modifier.size(if (emphasized) 30.dp else 26.dp)
        )
    }
}

@Composable
private fun PlayerOsdSmallAction(
    icon: ImageVector,
    label: String,
    onUp: (() -> Boolean)? = null,
    onClick: () -> Unit
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier = Modifier
            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp && onUp != null) {
                    onUp()
                } else {
                    false
                }
            }
            .clip(shape)
            .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.03f)
            .background(if (hasFocus) EstuaryColors.Accent else Color(0x55102C46), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun ChaptersOverlay(
    itemId: String,
    chapters: List<EmbyChapterInfo>,
    currentChapterIndex: Int,
    session: ServerSession?,
    apiClient: EmbyApiClient?,
    onSelectChapter: (EmbyChapterInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val firstFocusRequester = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    var closeFocused by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (currentChapterIndex > 0) {
            listState.scrollToItem((currentChapterIndex - 1).coerceAtLeast(0))
        }
        delay(25)
        runCatching { firstFocusRequester.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAA000000))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = EstuaryColors.SurfaceSolid,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.5.dp, EstuaryColors.BorderSubtle),
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(0.9f)
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup()
                .pointerInput(Unit) { detectTapGestures { /* consume */ } }
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = LocalAppStrings.current.player.chaptersCount(chapters.size),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = EstuaryColors.TextPrimary
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .focusRequester(closeFocus)
                            .focusProperties { down = firstFocusRequester }
                            .onFocusChanged { closeFocused = it.isFocused || it.hasFocus }
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                                    runCatching { firstFocusRequester.requestFocus() }.getOrDefault(false)
                                } else {
                                    false
                                }
                            }
                            .background(if (closeFocused) EstuaryColors.Accent else Color.Transparent, CircleShape)
                            .estuaryFocusBorder(shape = CircleShape)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = LocalAppStrings.current.common.close,
                            tint = if (closeFocused) Color.White else EstuaryColors.TextSecondary
                        )
                    }
                }

                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .heightIn(max = 340.dp)
                        .mouseVerticalScroll(listState)
                ) {
                    itemsIndexed(chapters) { idx, chap ->
                        val isCurrent = idx == currentChapterIndex
                        val shape = RoundedCornerShape(8.dp)
                        val focusMod = Modifier
                            .let { m ->
                                if (idx == currentChapterIndex.coerceAtLeast(0)) m.focusRequester(firstFocusRequester) else m
                            }
                            .let { m ->
                                if (idx == 0) {
                                    m.focusProperties { up = closeFocus }
                                        .onPreviewKeyEvent { ev ->
                                            if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp) {
                                                runCatching { closeFocus.requestFocus() }.getOrDefault(false)
                                            } else {
                                                false
                                            }
                                        }
                                } else {
                                    m
                                }
                            }
                        val imgUrl = if (session != null && apiClient != null && itemId.isNotBlank()) {
                            apiClient.chapterImageUrl(session, itemId, idx, chap.imageTag, maxWidth = 320)
                        } else {
                            null
                        }
                        Row(
                            modifier = focusMod
                                .fillMaxWidth()
                                .clip(shape)
                                .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.01f)
                                .background(
                                    if (isCurrent) EstuaryColors.Accent.copy(alpha = 0.35f)
                                    else EstuaryColors.SurfaceElevated
                                )
                                .clickable { onSelectChapter(chap) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (imgUrl != null) {
                                AsyncImage(
                                    model = imgUrl,
                                    contentDescription = chap.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(88.dp)
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(EstuaryColors.Background)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = chap.name?.takeIf { it.isNotBlank() } ?: LocalAppStrings.current.player.chapterFallback(idx + 1),
                                    color = Color.White,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatPlayerHms(chap.startPositionMs),
                                    color = if (isCurrent) EstuaryColors.AccentBright else EstuaryColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            if (isCurrent) {
                                EstuaryBadge(LocalAppStrings.current.player.currentBadge, containerColor = EstuaryColors.Accent)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerToolsOverlay(
    playerState: PlayerUiState,
    nextQueueItem: EmbyItem?,
    hasChapters: Boolean,
    voiceSearchSupported: Boolean,
    onOpenChapters: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onOpenSync: () -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    selectedQualityHeight: Int,
    onSelectQualityHeight: (Int) -> Unit,
    transcodingAvailable: Boolean,
    playbackNotice: String?,
    sleepTimerRemainingSec: Int,
    onSetSleepTimerSec: (Int) -> Unit,
    onPlayNext: () -> Unit,
    onVoiceSearch: () -> Unit,
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }
    val toolsScrollState = rememberScrollState()
    val toolsScope = rememberCoroutineScope()
    var closeFocused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        toolsScrollState.scrollTo(0)
        runCatching { firstFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAA000000))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = EstuaryColors.SurfaceSolid,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.5.dp, EstuaryColors.BorderSubtle),
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth(0.9f)
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup()
                .pointerInput(Unit) { detectTapGestures { /* consume */ } }
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val p = LocalAppStrings.current.player
                    Text(
                        text = p.optionsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = EstuaryColors.TextPrimary
                    )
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
                        Icon(
                            Icons.Default.Close,
                            contentDescription = LocalAppStrings.current.common.close,
                            tint = if (closeFocused) Color.White else EstuaryColors.TextSecondary
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .mouseVerticalScroll(toolsScrollState)
                        .verticalScroll(toolsScrollState),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {

                // Technical diagnostics summary
                val infoParts = listOfNotNull(
                    playerState.playbackMethod.label,
                    if (playerState.videoWidth > 0 && playerState.videoHeight > 0) {
                        "${playerState.videoWidth}×${playerState.videoHeight}" +
                            if (playerState.videoFrameRate > 0f) "@${((playerState.videoFrameRate * 100).toInt() / 100.0)}fps" else ""
                    } else null,
                    playerState.displayModeLabel.takeIf { it.isNotBlank() }?.let { "HDMI: $it" },
                    playerState.passthroughInfoLabel.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                if (infoParts.isNotBlank()) {
                    Text(
                        text = infoParts,
                        color = EstuaryColors.AccentBright,
                        fontSize = 12.sp
                    )
                }
                if (!playbackNotice.isNullOrBlank()) {
                    Text(
                        text = playbackNotice,
                        color = EstuaryColors.Gold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                HorizontalDivider(color = EstuaryColors.BorderSubtle)

                val p = LocalAppStrings.current.player
                Text(
                    text = p.playbackSpeed,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = EstuaryColors.TextSecondary
                )
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEachIndexed { idx, speed ->
                        val label = if (speed == 1.0f) "1×" else "${speed}×"
                        EstuaryFilterChip(
                            selected = kotlin.math.abs(playerState.playbackSpeed - speed) < 0.01f,
                            onClick = { onSetPlaybackSpeed(speed) },
                            label = label,
                            modifier = Modifier
                                .let { m -> if (idx == 0) m.focusRequester(firstFocus) else m }
                                .focusProperties { up = closeFocus }
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp) {
                                        toolsScope.launch { toolsScrollState.scrollTo(0) }
                                        runCatching { closeFocus.requestFocus() }.getOrDefault(false)
                                    } else {
                                        false
                                    }
                                }
                        )
                    }
                }

                if (playerState.currentItem?.id?.startsWith("yt:") != true) {
                    Text(
                        text = p.qualityLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = EstuaryColors.TextSecondary
                    )
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val qualityOptions = if (transcodingAvailable) {
                            listOf(
                                0 to p.qualityOriginal,
                                1080 to "1080p",
                                720 to "720p",
                                480 to "480p"
                            )
                        } else {
                            listOf(0 to p.qualityOriginal)
                        }
                        qualityOptions.forEach { (height, label) ->
                            EstuaryFilterChip(
                                selected = if (transcodingAvailable) selectedQualityHeight == height else height == 0,
                                onClick = { if (transcodingAvailable) onSelectQualityHeight(height) },
                                label = label
                            )
                        }
                    }
                    if (!transcodingAvailable) {
                        Text(
                            text = p.transcodeDisabledOnServer,
                            style = MaterialTheme.typography.labelSmall,
                            color = EstuaryColors.TextSecondary.copy(alpha = 0.75f)
                        )
                    }
                }

                Text(
                    text = p.sleepTimer,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = EstuaryColors.TextSecondary
                )
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        0 to p.off,
                        15 * 60 to "15 min",
                        30 * 60 to "30 min",
                        45 * 60 to "45 min",
                        60 * 60 to "60 min",
                        -1 to p.endOfVideo
                    ).forEach { (sec, label) ->
                        val isSelected = when {
                            sec == 0 -> sleepTimerRemainingSec == 0
                            sec == -1 -> sleepTimerRemainingSec == -1
                            else -> sleepTimerRemainingSec in (sec - 60)..sec
                        }
                        EstuaryFilterChip(
                            selected = isSelected,
                            onClick = { onSetSleepTimerSec(sec) },
                            label = label
                        )
                    }
                }

                EstuaryActionButton(
                    text = p.avSyncButton,
                    isPrimary = false,
                    onClick = onOpenSync,
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                if (hasChapters) {
                    EstuaryActionButton(
                        text = p.chaptersTitle,
                        isPrimary = false,
                        onClick = onOpenChapters,
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                }
                EstuaryActionButton(
                    text = p.audioTracks,
                    isPrimary = false,
                    onClick = onOpenAudio,
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Default.Audiotrack, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                EstuaryActionButton(
                    text = p.subtitles,
                    isPrimary = false,
                    onClick = onOpenSubtitles,
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Default.Subtitles, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                if (nextQueueItem != null) {
                    EstuaryActionButton(
                        text = p.nextItem(nextQueueItem.name),
                        isPrimary = false,
                        onClick = onPlayNext,
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = { Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                }
                if (voiceSearchSupported) {
                    EstuaryActionButton(
                        text = p.voiceCommand,
                        isPrimary = false,
                        onClick = onVoiceSearch,
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = { Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                }
                }
            }
        }
    }
}

@Composable
private fun SyncOffsetOverlay(
    audioDelayMs: Long,
    subtitleDelayMs: Long,
    onAdjustAudioDelay: (Long) -> Unit,
    onAdjustSubtitleDelay: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val firstFocusRequester = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }
    val syncScrollState = rememberScrollState()
    var closeFocused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        syncScrollState.scrollTo(0)
        runCatching { firstFocusRequester.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAA000000))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = EstuaryColors.SurfaceSolid,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth(0.9f)
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup()
                .pointerInput(Unit) { detectTapGestures { /* consume */ } }
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(LocalAppStrings.current.player.avSyncTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = EstuaryColors.TextPrimary)
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .focusRequester(closeFocus)
                            .focusProperties { down = firstFocusRequester }
                            .onFocusChanged { closeFocused = it.isFocused || it.hasFocus }
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                                    runCatching { firstFocusRequester.requestFocus() }.getOrDefault(false)
                                } else {
                                    false
                                }
                            }
                            .background(if (closeFocused) EstuaryColors.Accent else Color.Transparent, CircleShape)
                            .estuaryFocusBorder(shape = CircleShape)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = LocalAppStrings.current.common.close,
                            tint = if (closeFocused) Color.White else EstuaryColors.TextSecondary
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .mouseVerticalScroll(syncScrollState)
                        .verticalScroll(syncScrollState),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(LocalAppStrings.current.player.audioDelayMs(audioDelayMs), color = EstuaryColors.TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val upToClose = Modifier
                            .focusProperties { up = closeFocus }
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp) {
                                    runCatching { closeFocus.requestFocus() }.getOrDefault(false)
                                } else {
                                    false
                                }
                            }
                        EstuaryActionButton("-100 ms", isPrimary = false, onClick = { onAdjustAudioDelay(-100L) }, modifier = Modifier.weight(1f).focusRequester(firstFocusRequester).then(upToClose))
                        EstuaryActionButton("+100 ms", isPrimary = false, onClick = { onAdjustAudioDelay(100L) }, modifier = Modifier.weight(1f).then(upToClose))
                    }
                    Text(LocalAppStrings.current.player.subtitleDelayMs(subtitleDelayMs), color = EstuaryColors.TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EstuaryActionButton("-100 ms", isPrimary = false, onClick = { onAdjustSubtitleDelay(-100L) }, modifier = Modifier.weight(1f))
                        EstuaryActionButton("+100 ms", isPrimary = false, onClick = { onAdjustSubtitleDelay(100L) }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackSelectorOverlay(
    title: String,
    streams: List<EmbyMediaStream>,
    selectedIndex: Int?,
    allowDisable: Boolean,
    onSelect: (EmbyMediaStream?) -> Unit,
    onDismiss: () -> Unit
) {
    val firstFocusRequester = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }
    var closeFocused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        runCatching { firstFocusRequester.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAA000000))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = EstuaryColors.SurfaceSolid,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth(0.9f)
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup()
                .pointerInput(Unit) { detectTapGestures { /* consume */ } }
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = EstuaryColors.TextPrimary
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .focusRequester(closeFocus)
                            .focusProperties { down = firstFocusRequester }
                            .onFocusChanged { closeFocused = it.isFocused || it.hasFocus }
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                                    runCatching { firstFocusRequester.requestFocus() }.getOrDefault(false)
                                } else {
                                    false
                                }
                            }
                            .background(if (closeFocused) EstuaryColors.Accent else Color.Transparent, CircleShape)
                            .estuaryFocusBorder(shape = CircleShape)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = LocalAppStrings.current.common.close,
                            tint = if (closeFocused) Color.White else EstuaryColors.TextSecondary
                        )
                    }
                }

                val trackListState = rememberLazyListState()
                val upToCloseMod = Modifier
                    .focusProperties { up = closeFocus }
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp) {
                            runCatching { closeFocus.requestFocus() }.getOrDefault(false)
                        } else {
                            false
                        }
                    }
                LazyColumn(
                    state = trackListState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .heightIn(max = 260.dp)
                        .mouseVerticalScroll(trackListState)
                ) {
                    if (allowDisable) {
                        item {
                            TrackOptionRow(
                                label = LocalAppStrings.current.player.off,
                                isSelected = selectedIndex == null,
                                onClick = { onSelect(null) },
                                modifier = Modifier.focusRequester(firstFocusRequester).then(upToCloseMod)
                            )
                        }
                    }
                    itemsIndexed(streams, key = { _, stream -> stream.index }) { idx, stream ->
                        val rowMod = if (!allowDisable && idx == 0) {
                            Modifier.focusRequester(firstFocusRequester).then(upToCloseMod)
                        } else {
                            Modifier
                        }
                        TrackOptionRow(
                            label = stream.label(),
                            isSelected = stream.index == selectedIndex,
                            onClick = { onSelect(stream) },
                            modifier = rowMod
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackOptionRow(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.01f)
            .background(
                if (isSelected) EstuaryColors.Accent.copy(alpha = 0.35f) else EstuaryColors.SurfaceElevated,
                shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = EstuaryColors.TextPrimary,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
        )
        if (isSelected) {
            Spacer(modifier = Modifier.size(8.dp))
            EstuaryBadge(LocalAppStrings.current.common.active, containerColor = EstuaryColors.Accent)
        }
    }
}

private fun formatPlayerHms(ms: Long): String {
    if (ms <= 0L) return "00:00:00"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    val hStr = hours.toString().padStart(2, '0')
    val mStr = minutes.toString().padStart(2, '0')
    val sStr = seconds.toString().padStart(2, '0')
    return "$hStr:$mStr:$sStr"
}
