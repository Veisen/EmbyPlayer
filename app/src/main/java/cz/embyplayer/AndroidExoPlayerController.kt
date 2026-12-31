package cz.embyplayer

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaCodecInfo
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.VideoSize
import androidx.media3.common.util.CodecSpecificDataUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.session.MediaSession
import cz.embyplayer.emby.ResolvedPlayback
import cz.embyplayer.i18n.AppStringsRegistry
import cz.embyplayer.model.AudioPassthroughSettings
import cz.embyplayer.model.DetectedAudioCapabilities
import cz.embyplayer.model.EmbyMediaStream
import cz.embyplayer.model.PlaybackMethod
import cz.embyplayer.model.PlaybackSettings
import cz.embyplayer.model.ServerSession
import cz.embyplayer.model.formatHdrLabel
import cz.embyplayer.player.PlayerController
import cz.embyplayer.player.PlayerUiState
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegVideoRenderer
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class AndroidExoPlayerController(
    private val context: Context
) : PlayerController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val capabilityDetector = AndroidAudioCapabilityDetector(context)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _state = MutableStateFlow(PlayerUiState())
    override val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _detectedCapabilities = MutableStateFlow(capabilityDetector.detect())
    override val detectedCapabilities: StateFlow<DetectedAudioCapabilities> = _detectedCapabilities.asStateFlow()

    private var currentAudioSettings = AudioPassthroughSettings()
    private var rawExoPlayer: ExoPlayer? = null
    private var exposedPlayer: Player? = null
    private var mediaSession: MediaSession? = null
    private var trackSelector: DefaultTrackSelector? = null
    private var positionTickerJob: Job? = null
    private var pendingSeekTargetMs: Long? = null
    private var pendingSeekJob: Job? = null
    private var pendingInitialResolved: ResolvedPlayback? = null
    private var appliedInitialTracks: Boolean = false
    @Volatile private var isHostStopped: Boolean = false
    @Volatile private var pausedForHostStop: Boolean = false
    @Volatile private var savedPosOnHostStopMs: Long = 0L

    private val _activePlayerFlow = MutableStateFlow<Player?>(null)
    val activePlayerFlow: StateFlow<Player?> = _activePlayerFlow.asStateFlow()

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshAudioCapabilities()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshAudioCapabilities()
        }
    }

    init {
        audioManager.registerAudioDeviceCallback(audioDeviceCallback, Handler(Looper.getMainLooper()))
    }

    private fun isAutomotiveDevice(): Boolean {
        return context.packageManager.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE)
    }

    private fun ensurePlayer(
        audioSettings: AudioPassthroughSettings,
        httpHeaders: Map<String, String> = emptyMap()
    ): ExoPlayer {
        val existing = rawExoPlayer
        if (existing != null) return existing

        val selector = DefaultTrackSelector(context)
        trackSelector = selector

        val renderersFactory = object : NextRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                val customCapabilities = capabilityDetector.buildMedia3AudioCapabilities(audioSettings)
                @Suppress("DEPRECATION")
                return DefaultAudioSink.Builder(context)
                    .setAudioCapabilities(customCapabilities)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }

            override fun buildVideoRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: MediaCodecSelector,
                enableDecoderFallback: Boolean,
                eventHandler: Handler,
                eventListener: VideoRendererEventListener,
                allowedVideoJoiningTimeMs: Long,
                out: ArrayList<Renderer>
            ) {
                super.buildVideoRenderers(
                    context,
                    extensionRendererMode,
                    mediaCodecSelector,
                    enableDecoderFallback,
                    eventHandler,
                    eventListener,
                    allowedVideoJoiningTimeMs,
                    out
                )
                for (i in out.indices) {
                    val renderer = out[i]
                    if (renderer is FfmpegVideoRenderer) {
                        out[i] = deferFfmpegToHardwareDecoder(renderer)
                    }
                }
            }
        }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

        val httpFactory = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(25_000)
            .setAllowCrossProtocolRedirects(true)
            .apply {
                if (httpHeaders.isNotEmpty()) {
                    setDefaultRequestProperties(httpHeaders)
                }
            }

        val resilientLoadErrorPolicy = object : DefaultLoadErrorHandlingPolicy(8) {
            override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
                val base = super.getRetryDelayMsFor(loadErrorInfo)
                if (base == C.TIME_UNSET) return C.TIME_UNSET
                return base.coerceAtMost(6_000L)
            }
        }

        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)

        val mediaSourceFactory = DefaultMediaSourceFactory(context)
            .setDataSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(resilientLoadErrorPolicy)

        val loadControl = DefaultLoadControl.Builder()
            .setAllocator(DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE))
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 45_000,
                /* bufferForPlaybackMs = */ 1_000,
                /* bufferForPlaybackAfterRebufferMs = */ 2_000
            )
            .setBackBuffer(/* backBufferDurationMs = */ 5_000, /* retainBackBufferFromKeyframe = */ false)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()

        val exo = ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(selector)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        exo.setSeekParameters(SeekParameters.CLOSEST_SYNC)

        val exposed: Player = if (isAutomotiveDevice()) CarAwarePlayer(context, exo) else exo
        rawExoPlayer = exo
        exposedPlayer = exposed
        _activePlayerFlow.value = exposed

        mediaSession = MediaSession.Builder(context, exposed)
            .setId("EmbyPlayerSession-${System.currentTimeMillis()}")
            .build()

        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val videoFmt = exo.videoFormat
                _state.update { state ->
                    val w = videoFmt?.width?.takeIf { it > 0 } ?: state.videoWidth
                    val h = videoFmt?.height?.takeIf { it > 0 } ?: state.videoHeight
                    val fps = videoFmt?.frameRate?.takeIf { it > 0f } ?: state.videoFrameRate
                    val hdrLabel = mergeRuntimeHdrLabel(state.hdrFormatLabel, videoFmt)
                    val hdr = state.isHdrVideo || hdrLabel.isNotBlank()
                    state.copy(
                        isBuffering = playbackState == Player.STATE_BUFFERING,
                        bufferedPositionMs = exo.bufferedPosition.coerceAtLeast(0L),
                        bufferedPercentage = exo.bufferedPercentage.coerceIn(0, 100),
                        durationMs = exo.duration.takeIf { it > 0L } ?: state.durationMs,
                        videoWidth = w,
                        videoHeight = h,
                        videoFrameRate = fps,
                        isHdrVideo = hdr,
                        hdrFormatLabel = hdrLabel
                    )
                }
                if (playbackState == Player.STATE_ENDED) {
                    if (isHostStopped || pausedForHostStop) {
                        val safePos = savedPosOnHostStopMs.takeIf { it > 0L }
                            ?: _state.value.positionMs.coerceAtLeast(0L)
                        exo.pause()
                        _state.update { it.copy(isPlaying = false, isBuffering = false, positionMs = safePos) }
                        return
                    }
                    val prev = _state.value
                    val livePos = exo.currentPosition.takeIf { it >= 0L } ?: prev.positionMs
                    val durMs = exo.duration.takeIf { it > 0L } ?: prev.durationMs
                    val nearEnd = durMs > 0L && livePos >= (durMs * 0.90).toLong()
                    stopInternal(completedNaturally = nearEnd)
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width <= 0 || videoSize.height <= 0) return
                val videoFmt = exo.videoFormat
                _state.update { state ->
                    val fps = videoFmt?.frameRate?.takeIf { it > 0f } ?: state.videoFrameRate
                    val hdrLabel = mergeRuntimeHdrLabel(state.hdrFormatLabel, videoFmt)
                    val hdr = state.isHdrVideo || hdrLabel.isNotBlank()
                    state.copy(
                        videoWidth = videoSize.width,
                        videoHeight = videoSize.height,
                        videoFrameRate = fps,
                        isHdrVideo = hdr,
                        hdrFormatLabel = hdrLabel
                    )
                }
            }

            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                val pending = pendingInitialResolved
                if (pending != null && !appliedInitialTracks && tracks.groups.isNotEmpty()) {
                    appliedInitialTracks = true
                    applyInitialTrackSelectionFromTracks(pending)
                }
                val videoFmt = exo.videoFormat
                if (videoFmt != null) {
                    _state.update { state ->
                        val hdrLabel = mergeRuntimeHdrLabel(state.hdrFormatLabel, videoFmt)
                        state.copy(
                            videoWidth = videoFmt.width.takeIf { it > 0 } ?: state.videoWidth,
                            videoHeight = videoFmt.height.takeIf { it > 0 } ?: state.videoHeight,
                            videoFrameRate = videoFmt.frameRate.takeIf { it > 0f } ?: state.videoFrameRate,
                            isHdrVideo = state.isHdrVideo || hdrLabel.isNotBlank(),
                            hdrFormatLabel = hdrLabel
                        )
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val resolved = _state.value.resolvedPlayback
                val isDecoderOrContainerFailure = error.errorCode in setOf(
                    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                    PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
                    PlaybackException.ERROR_CODE_DECODING_FAILED,
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
                )
                val isNetworkFailure = error.errorCode in setOf(
                    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                    PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
                    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                    PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE
                )
                if (isDecoderOrContainerFailure && resolved != null && resolved.playbackMethod != PlaybackMethod.TRANSCODE) {
                    val lastPos = rawExoPlayer?.currentPosition?.coerceAtLeast(0L) ?: _state.value.positionMs
                    _state.update {
                        it.copy(
                            positionMs = lastPos,
                            isBuffering = true,
                            decodeFallbackRequested = true,
                            isNetworkError = false,
                            errorMessage = null
                        )
                    }
                } else {
                    val lastPos = rawExoPlayer?.currentPosition?.coerceAtLeast(0L) ?: _state.value.positionMs
                    _state.update {
                        it.copy(
                            positionMs = lastPos,
                            isBuffering = false,
                            isNetworkError = isNetworkFailure,
                            errorMessage = if (isNetworkFailure) {
                                AppStringsRegistry.current.platform.exoNetworkError(error.errorCodeName)
                            } else {
                                AppStringsRegistry.current.platform.exoPlayerError(error.errorCodeName, error.message ?: "")
                            }
                        )
                    }
                }
            }
        })

        return exo
    }

    private fun releasePlayer() {
        pendingSeekJob?.cancel()
        pendingSeekJob = null
        pendingSeekTargetMs = null
        positionTickerJob?.cancel()
        positionTickerJob = null
        mediaSession?.release()
        mediaSession = null
        exposedPlayer?.release()
        exposedPlayer = null
        rawExoPlayer = null
        trackSelector = null
        _activePlayerFlow.value = null
    }

    override fun play(
        resolved: ResolvedPlayback,
        session: ServerSession,
        audioSettings: AudioPassthroughSettings,
        playbackSettings: PlaybackSettings
    ) {
        currentAudioSettings = audioSettings
        pausedForHostStop = false
        savedPosOnHostStopMs = 0L
        // Recreate sink if passthrough configuration changed
        releasePlayer()
        val combinedHeaders = buildMap {
            if (resolved.extraHttpHeaders.isEmpty()) {
                putAll(session.activeRemoteAuthHeaders())
            } else {
                putAll(resolved.extraHttpHeaders)
            }
        }
        val exo = ensurePlayer(audioSettings, combinedHeaders)

        val startMs = resolved.startPositionMs.coerceAtLeast(0L)
        val subtitleConfigs = resolved.externalSubtitles.map { sub ->
            val mimeType = when (sub.codec?.lowercase()) {
                "vtt", "webvtt" -> androidx.media3.common.MimeTypes.TEXT_VTT
                "ass", "ssa" -> androidx.media3.common.MimeTypes.TEXT_SSA
                else -> androidx.media3.common.MimeTypes.APPLICATION_SUBRIP
            }
            val isSelectedSub = sub.streamIndex == resolved.selectedSubtitleStreamIndex
            val flags = buildList {
                if (isSelectedSub) {
                    add(C.SELECTION_FLAG_DEFAULT)
                    if (sub.isForced) {
                        add(C.SELECTION_FLAG_FORCED)
                    }
                }
            }.fold(0) { acc, flag -> acc or flag }

            MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(sub.url))
                .setMimeType(mimeType)
                .setLanguage(sub.language)
                .setLabel(sub.label)
                .setSelectionFlags(flags)
                .build()
        }

        val mediaItem = MediaItem.Builder()
            .setUri(resolved.streamUrl)
            .setMediaId(resolved.item.id)
            .setSubtitleConfigurations(subtitleConfigs)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(resolved.item.name)
                    .setSubtitle(resolved.item.seriesName)
                    .build()
            )
            .build()

        val p = AppStringsRegistry.current.platform
        val passthroughText = when {
            resolved.isPassthroughEligible -> p.passthroughActive(resolved.audioCodec ?: "Bitstream")
            audioSettings.passthroughEnabled && resolved.playbackMethod == PlaybackMethod.TRANSCODE ->
                p.transcodeNoPassthrough
            else -> p.pcmDecoding
        }

        val videoStream = resolved.mediaSource.mediaStreams.firstOrNull { it.type == "Video" }
        val initialWidth = videoStream?.width ?: 0
        val initialHeight = videoStream?.height ?: 0
        val initialFps = videoStream?.realFrameRate?.takeIf { it > 0f }
            ?: videoStream?.averageFrameRate?.takeIf { it > 0f }
            ?: 0f
        val initialHdrLabel = videoStream?.let(::formatHdrLabel).orEmpty()
        val initialHdr = initialHdrLabel.isNotBlank()

        _state.value = PlayerUiState(
            isActive = true,
            isPlaying = false,
            isBuffering = true,
            positionMs = startMs,
            durationMs = resolved.item.durationMs,
            currentItem = resolved.item,
            resolvedPlayback = resolved,
            playbackMethod = resolved.playbackMethod,
            videoCodecLabel = resolved.videoCodec ?: "",
            audioCodecLabel = resolved.audioCodec ?: "",
            videoWidth = initialWidth,
            videoHeight = initialHeight,
            videoFrameRate = initialFps,
            isHdrVideo = initialHdr,
            hdrFormatLabel = initialHdrLabel,
            displayModeLabel = _state.value.displayModeLabel,
            passthroughActive = resolved.isPassthroughEligible,
            passthroughInfoLabel = passthroughText,
            errorMessage = null,
            completedNaturally = false
        )

        pendingInitialResolved = resolved
        appliedInitialTracks = false
        val separateAudio = resolved.separateAudioUrl
        if (!separateAudio.isNullOrBlank()) {
            val httpFactory = DefaultHttpDataSource.Factory()
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(25_000)
                .setAllowCrossProtocolRedirects(true)
                .apply {
                    if (combinedHeaders.isNotEmpty()) {
                        setDefaultRequestProperties(combinedHeaders)
                    }
                }
            val msFactory = DefaultMediaSourceFactory(context)
                .setDataSourceFactory(DefaultDataSource.Factory(context, httpFactory))
            val videoSource = msFactory.createMediaSource(mediaItem)
            val audioSource = msFactory.createMediaSource(MediaItem.fromUri(separateAudio))
            exo.setMediaSource(MergingMediaSource(videoSource, audioSource), startMs)
        } else {
            exo.setMediaItem(mediaItem, startMs)
        }
        exo.prepare()
        exo.playWhenReady = true
        applyInitialTrackPreferences(resolved)
        startTicker()
    }

    private fun applyInitialTrackPreferences(resolved: ResolvedPlayback) {
        val selector = trackSelector ?: return
        val builder = selector.buildUponParameters()
        val selectedSub = resolved.selectedSubtitleStreamIndex
        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, selectedSub == null)
        selector.parameters = builder.build()
    }

    private fun applyInitialTrackSelectionFromTracks(resolved: ResolvedPlayback) {
        val targetAudio = resolved.mediaSource.mediaStreams.firstOrNull {
            it.type == "Audio" && it.index == resolved.selectedAudioStreamIndex
        }
        if (targetAudio != null) {
            selectAudioStream(targetAudio)
        }
        val targetSub = resolved.selectedSubtitleStreamIndex?.let { subIdx ->
            resolved.mediaSource.mediaStreams.firstOrNull { it.type == "Subtitle" && it.index == subIdx }
        }
        selectSubtitleStream(targetSub)
    }

    private fun startTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            while (isActive) {
                val exo = rawExoPlayer
                if (exo != null && _state.value.isActive) {
                    val effectivePos = pendingSeekTargetMs ?: exo.currentPosition.coerceAtLeast(0L)
                    _state.update {
                        val keepExistingPos = pendingSeekTargetMs == null &&
                            effectivePos == 0L &&
                            exo.playbackState != Player.STATE_READY &&
                            it.positionMs > 0L
                        it.copy(
                            positionMs = if (keepExistingPos) it.positionMs else effectivePos,
                            bufferedPositionMs = exo.bufferedPosition.coerceAtLeast(0L),
                            bufferedPercentage = exo.bufferedPercentage.coerceIn(0, 100),
                            durationMs = exo.duration.takeIf { d -> d > 0L } ?: it.durationMs
                        )
                    }
                }
                delay(500L)
            }
        }
    }

    override fun togglePlayPause() {
        val player = exposedPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
    }

    private fun isCurrentItemAudioOnly(): Boolean {
        val item = _state.value.currentItem ?: return false
        return item.mediaType.equals("Audio", ignoreCase = true) ||
            item.type.equals("Audio", ignoreCase = true)
    }

    fun onHostStopped(isInPictureInPictureMode: Boolean) {
        if (isInPictureInPictureMode) return
        isHostStopped = true
        val prev = _state.value
        if (!prev.isActive || isCurrentItemAudioOnly()) return
        val exo = rawExoPlayer
        val livePos = exo?.currentPosition?.takeIf { it > 0L } ?: prev.positionMs.coerceAtLeast(0L)
        savedPosOnHostStopMs = livePos
        pausedForHostStop = true
        exo?.pause()
        _state.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                positionMs = livePos
            )
        }
    }

    fun onHostResumed() {
        isHostStopped = false
        if (!pausedForHostStop) return
        pausedForHostStop = false
        val exo = rawExoPlayer ?: return
        if (!_state.value.isActive) return
        val targetPos = savedPosOnHostStopMs.takeIf { it > 0L }
            ?: exo.currentPosition.coerceAtLeast(0L)
        if (exo.playerError != null || exo.playbackState == Player.STATE_IDLE || exo.playbackState == Player.STATE_ENDED) {
            exo.seekTo(targetPos)
            exo.prepare()
            exo.playWhenReady = false
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    isNetworkError = false,
                    errorMessage = null,
                    positionMs = targetPos
                )
            }
        } else {
            // Force a fresh decoded frame on the recreated SurfaceView surface after TV/box sleep
            exo.seekTo(targetPos)
            _state.update {
                it.copy(
                    isPlaying = false,
                    positionMs = targetPos
                )
            }
        }
    }

    override fun pause() {
        val exo = rawExoPlayer
        val livePos = exo?.currentPosition?.takeIf { it > 0L } ?: _state.value.positionMs
        exposedPlayer?.pause()
        if (_state.value.isActive) {
            _state.update { it.copy(isPlaying = false, positionMs = livePos) }
        }
    }

    override fun resume() {
        pausedForHostStop = false
        exposedPlayer?.play()
    }

    override fun seekTo(positionMs: Long) {
        pendingSeekJob?.cancel()
        pendingSeekJob = null
        pendingSeekTargetMs = null
        val player = rawExoPlayer ?: exposedPlayer ?: return
        val dur = player.duration.takeIf { it > 0L } ?: _state.value.durationMs
        val clamped = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        player.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    override fun seekBy(deltaMs: Long) {
        val player = rawExoPlayer ?: exposedPlayer ?: return
        val dur = player.duration.takeIf { it > 0L } ?: _state.value.durationMs
        val base = pendingSeekTargetMs ?: player.currentPosition.coerceAtLeast(0L)
        val rawTarget = base + deltaMs
        val clamped = if (dur > 0L) rawTarget.coerceIn(0L, dur) else rawTarget.coerceAtLeast(0L)
        pendingSeekTargetMs = clamped
        _state.update { it.copy(positionMs = clamped) }

        pendingSeekJob?.cancel()
        pendingSeekJob = scope.launch {
            delay(160L)
            val target = pendingSeekTargetMs ?: return@launch
            pendingSeekTargetMs = null
            val activePlayer = rawExoPlayer ?: exposedPlayer ?: return@launch
            activePlayer.seekTo(target)
        }
    }

    override fun stop() {
        stopInternal(completedNaturally = false)
    }

    private fun stopInternal(completedNaturally: Boolean) {
        val prev = _state.value
        if (!prev.isActive && rawExoPlayer == null) return
        val livePos = rawExoPlayer?.currentPosition?.takeIf { it > 0L }
        val liveDur = rawExoPlayer?.duration?.takeIf { it > 0L }
        val lastPos = livePos ?: prev.positionMs.coerceAtLeast(0L)
        val lastDur = liveDur ?: prev.durationMs
        pendingInitialResolved = null
        pausedForHostStop = false
        savedPosOnHostStopMs = 0L
        _state.update {
            it.copy(
                isActive = false,
                isPlaying = false,
                isBuffering = false,
                positionMs = if (completedNaturally && lastDur > 0L) lastDur else lastPos,
                durationMs = lastDur,
                completedNaturally = completedNaturally
            )
        }
        releasePlayer()
    }

    override fun selectAudioStream(stream: EmbyMediaStream) {
        val exo = rawExoPlayer ?: return
        val selector = trackSelector ?: return
        val audioGroups = exo.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        val targetGroup = audioGroups.firstOrNull { group ->
            val fmt = group.getTrackFormat(0)
            val streamLang = stream.language
            val streamTitle = stream.title
            (streamLang != null && fmt.language?.equals(streamLang, ignoreCase = true) == true) ||
                (streamTitle != null && fmt.label?.contains(streamTitle, ignoreCase = true) == true)
        } ?: audioGroups.getOrNull(
            _state.value.resolvedPlayback?.mediaSource?.mediaStreams
                ?.filter { it.type == "Audio" }
                ?.indexOfFirst { it.index == stream.index }
                ?.coerceAtLeast(0) ?: 0
        )

        if (targetGroup != null) {
            selector.parameters = selector.buildUponParameters()
                .setOverrideForType(TrackSelectionOverride(targetGroup.mediaTrackGroup, 0))
                .build()
        }

        _state.update { state ->
            val updatedResolved = state.resolvedPlayback?.copy(selectedAudioStreamIndex = stream.index)
            state.copy(
                resolvedPlayback = updatedResolved,
                audioCodecLabel = stream.codec?.uppercase() ?: state.audioCodecLabel
            )
        }
    }

    override fun selectSubtitleStream(stream: EmbyMediaStream?) {
        val exo = rawExoPlayer ?: return
        val selector = trackSelector ?: return
        if (stream == null) {
            selector.parameters = selector.buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .build()
        } else {
            val textGroups = exo.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
            val subIndex = _state.value.resolvedPlayback?.mediaSource?.mediaStreams
                ?.filter { it.type == "Subtitle" }
                ?.indexOfFirst { it.index == stream.index } ?: 0
            val targetGroup = textGroups.firstOrNull { group ->
                val fmt = group.getTrackFormat(0)
                stream.language != null && fmt.language?.equals(stream.language, ignoreCase = true) == true
            } ?: textGroups.getOrNull(subIndex.coerceAtLeast(0))

            val builder = selector.buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            if (targetGroup != null) {
                builder.setOverrideForType(TrackSelectionOverride(targetGroup.mediaTrackGroup, 0))
            }
            selector.parameters = builder.build()
        }
        _state.update { state ->
            state.copy(
                resolvedPlayback = state.resolvedPlayback?.copy(selectedSubtitleStreamIndex = stream?.index)
            )
        }
    }

    override fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.5f)
        _state.update { it.copy(playbackSpeed = clamped) }
        rawExoPlayer?.setPlaybackSpeed(clamped)
    }

    override fun applyAudioSettings(settings: AudioPassthroughSettings) {
        currentAudioSettings = settings
    }

    override fun refreshAudioCapabilities() {
        _detectedCapabilities.value = capabilityDetector.detect()
    }

    fun updateDisplayModeLabel(label: String) {
        _state.update { if (it.displayModeLabel == label) it else it.copy(displayModeLabel = label) }
    }

    fun releaseResources() {
        audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
        releasePlayer()
    }

    /**
     * Prevents FFmpeg software video decoding from beating a hardware MediaCodec decoder
     * when a 4K HEVC/AVC/VP9/AV1 stream declares a higher codec level than the hardware
     * advertises (e.g. `hvc1.2.4.L183.90` / Level 6.1 on Amlogic 4K@60fps decoders).
     * Software decoding is still kept for codecs/profiles without hardware support (e.g.
     * MPEG-2, VC-1, H.264 Hi10P).
     */
    private fun deferFfmpegToHardwareDecoder(delegate: Renderer): Renderer {
        val delegateCaps = delegate.capabilities
        val wrappedCaps = object : RendererCapabilities {
            override fun getName(): String = delegateCaps.name
            override fun getTrackType(): Int = delegateCaps.trackType
            override fun supportsMixedMimeTypeAdaptation(): Int = delegateCaps.supportsMixedMimeTypeAdaptation()
            override fun setListener(listener: RendererCapabilities.Listener) {
                delegateCaps.setListener(listener)
            }
            override fun clearListener() {
                delegateCaps.clearListener()
            }
            override fun supportsFormat(format: Format): Int {
                val mime = format.sampleMimeType
                if (mime != null && MimeTypes.isVideo(mime) && hasHardwareVideoDecoderForProfile(format)) {
                    Log.i(
                        "EmbyPlayer",
                        "Preferring hardware decoder over FfmpegVideoRenderer for ${format.codecs ?: mime} (${format.width}x${format.height}@${format.frameRate})"
                    )
                    return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE)
                }
                return delegateCaps.supportsFormat(format)
            }
        }
        return object : ForwardingRenderer(delegate) {
            override fun getCapabilities(): RendererCapabilities = wrappedCaps
        }
    }

    private fun hasHardwareVideoDecoderForProfile(format: Format): Boolean {
        val mimeType = format.sampleMimeType ?: return false
        val hwDecoders = runCatching {
            MediaCodecUtil.getDecoderInfos(mimeType, /* secure = */ false, /* tunneling = */ false)
        }.getOrDefault(emptyList()).filter { it.hardwareAccelerated }
        if (hwDecoders.isEmpty()) return false
        val profileAndLevel = CodecSpecificDataUtil.getCodecProfileAndLevel(format)
        val requiredProfile = profileAndLevel?.first
        return hwDecoders.any { info ->
            val caps = info.capabilities ?: return@any (requiredProfile == null)
            val sizeSupported = if (format.width > 0 && format.height > 0) {
                caps.videoCapabilities?.isSizeSupported(format.width, format.height) != false
            } else {
                true
            }
            if (!sizeSupported) return@any false
            if (requiredProfile == null) return@any true
            info.profileLevels.any { it.profile == requiredProfile }
        }
    }

    private fun mergeRuntimeHdrLabel(existing: String, videoFmt: Format?): String {
        if (videoFmt == null) return existing
        val codec = videoFmt.codecs?.lowercase().orEmpty()
        val detected = when {
            videoFmt.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION ||
                codec.startsWith("dvhe") || codec.startsWith("dvh1") || codec.startsWith("dovi") -> "DV"
            videoFmt.colorInfo?.colorTransfer == C.COLOR_TRANSFER_HLG -> "HLG"
            videoFmt.colorInfo?.colorTransfer == C.COLOR_TRANSFER_ST2084 -> "HDR10"
            ColorInfo.isTransferHdr(videoFmt.colorInfo) -> "HDR"
            else -> ""
        }
        if (detected.isBlank()) return existing
        return when {
            existing == "DV" || existing == "HDR10+" -> existing
            detected == "DV" -> "DV"
            existing.isBlank() || existing == "HDR" -> detected
            else -> existing
        }
    }

    override fun canHardwareDecode(videoStream: EmbyMediaStream): Boolean {
        val mime = embyVideoCodecToMime(videoStream.codec) ?: return true
        val hwDecoders = runCatching {
            MediaCodecUtil.getDecoderInfos(mime, /* secure = */ false, /* tunneling = */ false)
        }.getOrDefault(emptyList()).filter { it.hardwareAccelerated }
        if (hwDecoders.isEmpty()) {
            Log.i("EmbyPlayer", "No HW decoder for $mime (${videoStream.width}x${videoStream.height})")
            return false
        }
        val w = videoStream.width ?: 0
        val h = videoStream.height ?: 0
        val requiresHevc10Bit = mime == MimeTypes.VIDEO_H265 && (
            (videoStream.bitDepth ?: 8) >= 10 || formatHdrLabel(videoStream) != null
            )
        val supported = hwDecoders.any { info ->
            val caps = info.capabilities ?: return@any !requiresHevc10Bit
            val sizeOk = if (w > 0 && h > 0) {
                caps.videoCapabilities?.isSizeSupported(w, h) != false
            } else {
                true
            }
            if (!sizeOk) return@any false
            if (!requiresHevc10Bit) return@any true
            info.profileLevels.any { pl ->
                pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10 ||
                    pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10 ||
                    pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus
            }
        }
        if (!supported) {
            Log.i(
                "EmbyPlayer",
                "HW limit reached for $mime ${w}x${h} bitDepth=${videoStream.bitDepth} hdr=${formatHdrLabel(videoStream)}"
            )
        }
        return supported
    }

    override fun recommendedTranscodeMaxHeight(videoStream: EmbyMediaStream): Int {
        val avcHwDecoders = runCatching {
            MediaCodecUtil.getDecoderInfos(MimeTypes.VIDEO_H264, /* secure = */ false, /* tunneling = */ false)
        }.getOrDefault(emptyList()).filter { it.hardwareAccelerated }
        val maxSupportedHeight = avcHwDecoders
            .mapNotNull { it.capabilities?.videoCapabilities?.supportedHeights?.upper }
            .maxOrNull() ?: 1080
        val tierHeight = when {
            maxSupportedHeight >= 2160 -> 2160
            maxSupportedHeight >= 1080 -> 1080
            maxSupportedHeight >= 720 -> 720
            else -> 480
        }
        val streamHeight = videoStream.height?.takeIf { it > 0 } ?: return tierHeight
        return minOf(tierHeight, streamHeight)
    }

    private fun embyVideoCodecToMime(codec: String?): String? = when (codec?.trim()?.lowercase()) {
        "hevc", "h265" -> MimeTypes.VIDEO_H265
        "h264", "avc" -> MimeTypes.VIDEO_H264
        "vp9" -> MimeTypes.VIDEO_VP9
        "av1" -> MimeTypes.VIDEO_AV1
        else -> null
    }
}
