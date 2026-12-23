package cz.embyplayer.desktop

import androidx.compose.ui.graphics.ImageBitmap
import cz.embyplayer.emby.ResolvedPlayback
import cz.embyplayer.model.AudioCodec
import cz.embyplayer.model.AudioPassthroughSettings
import cz.embyplayer.model.DetectedAudioCapabilities
import cz.embyplayer.model.EmbyMediaStream
import cz.embyplayer.model.PlaybackMethod
import cz.embyplayer.model.PlaybackSettings
import cz.embyplayer.model.ServerSession
import cz.embyplayer.player.PlayerController
import cz.embyplayer.player.PlayerUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.PlaybackEvent
import org.openani.mediamp.mpv.MPVHandle
import org.openani.mediamp.mpv.MPVLog
import org.openani.mediamp.mpv.MpvMediampPlayer
import org.openani.mediamp.source.UriMediaData
import org.openani.mediamp.togglePlayWhenReady
import kotlin.time.Duration.Companion.milliseconds

class DesktopMediampPlayerController : PlayerController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlayerUiState())
    override val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _detectedCapabilities = MutableStateFlow(buildDesktopCapabilities())
    override val detectedCapabilities: StateFlow<DetectedAudioCapabilities> = _detectedCapabilities.asStateFlow()

    private val _activeMpvPlayer = MutableStateFlow<MpvMediampPlayer?>(null)
    val activeMpvPlayer: StateFlow<MpvMediampPlayer?> = _activeMpvPlayer.asStateFlow()

    private val fallbackController = DesktopEmbeddedPlayerController()
    val fallbackVideoFrameFlow: StateFlow<ImageBitmap?> = fallbackController.videoFrameFlow

    private var mpvPlayer: MpvMediampPlayer? = null
    private var usingFallback: Boolean = false
    private var stateCollectorJob: Job? = null
    private var eventsCollectorJob: Job? = null
    private var positionCollectorJob: Job? = null
    private var fallbackCollectorJob: Job? = null
    private var tickerJob: Job? = null
    private var loadJob: Job? = null

    private var currentResolved: ResolvedPlayback? = null
    private var currentAudioSettings: AudioPassthroughSettings = AudioPassthroughSettings()
    private var currentSpeed: Float = 1.0f
    private var currentAudioDelayMs: Long = 0L
    private var currentSubtitleDelayMs: Long = 0L

    private val osLower = (System.getProperty("os.name") ?: "").lowercase()
    private val isWindows = osLower.contains("win")
    private val isMac = osLower.contains("mac")

    private fun buildDesktopCapabilities(): DetectedAudioCapabilities {
        val osName = System.getProperty("os.name") ?: "Desktop"
        val backend = when {
            isWindows -> "WASAPI / HDMI"
            isMac -> "CoreAudio / HDMI"
            else -> "ALSA / PipeWire / PulseAudio"
        }
        return DetectedAudioCapabilities(
            outputDeviceName = "$osName ($backend)",
            isExternalOrHdmi = true,
            supportedPassthroughCodecs = AudioCodec.entries.toSet(),
            maxChannelCount = 8,
            note = "Vestavěný přehrávač libmpv (FFmpeg + dav1d + libass) — Direct Play všech kodeků i Cloudflare HTTP hlaviček bez nutnosti instalovat VLC/mpv."
        )
    }

    private fun handleOf(player: MpvMediampPlayer): MPVHandle? = player.impl as? MPVHandle

    private fun ensureMpvPlayer(): MpvMediampPlayer? {
        mpvPlayer?.let { return it }
        return runCatching {
            MPVHandle.setLogHandler { msg ->
                val p = msg.prefix.lowercase()
                if (p == "ffmpeg/video" && msg.line.contains("Multiple Dolby Vision RPUs")) return@setLogHandler
                if (msg.level <= MPVLog.WARN || (msg.level <= MPVLog.INFO && (p.startsWith("ao") || p.startsWith("ad") || p.startsWith("vo") || p.startsWith("vd") || p.startsWith("cplayer") || p.startsWith("mediamp")))) {
                    System.err.println("[mpv:${msg.prefix}/${msg.level}] ${msg.line}")
                }
            }
            val created = MpvMediampPlayer(
                context = Any(),
                parentCoroutineContext = scope.coroutineContext,
                mainDispatcher = Dispatchers.Main,
                configureOptions = { handle ->
                    handle.option("demuxer-max-bytes", "${256 * 1024 * 1024}")
                    handle.option("cache-secs", "120")
                    handle.option("sub-ass-override", "no")
                    handle.option("audio-fallback-to-null", "yes")
                    if (isWindows) {
                        handle.option("ao", "wasapi,null")
                        handle.option("audio-exclusive", "no")
                    }
                    // Disable forced bitstream passthrough by default on desktop so normal
                    // stereo/headphone WASAPI outputs never stall on AC-3/E-AC-3/DTS.
                    handle.option("audio-spdif", "")
                    handle.option("tone-mapping", "auto")
                    handle.option("alang", "ces,cze,cs,slk,slo,sk,eng,en")
                    handle.option("slang", "ces,cze,cs,slk,slo,sk,eng,en")
                }
            )
            mpvPlayer = created
            _activeMpvPlayer.value = created
            attachObservers(created)
            created
        }.onFailure { err ->
            System.err.println("Failed to initialize bundled libmpv (MediaMP): ${err.message}")
        }.getOrNull()
    }

    private fun attachObservers(player: MpvMediampPlayer) {
        stateCollectorJob?.cancel()
        eventsCollectorJob?.cancel()
        positionCollectorJob?.cancel()

        stateCollectorJob = scope.launch {
            player.state.collect { pState ->
                if (usingFallback) return@collect
                val err = (pState.mediaStatus as? MediaStatus.Error)?.error
                _state.update { prev ->
                    if (!prev.isActive) return@update prev
                    prev.copy(
                        isPlaying = pState.isPlaying,
                        isBuffering = pState.mediaStatus == MediaStatus.Opening || pState.isBuffering,
                        errorMessage = err?.message ?: prev.errorMessage
                    )
                }
            }
        }

        eventsCollectorJob = scope.launch {
            player.events.collect { event ->
                if (usingFallback) return@collect
                when (event) {
                    is PlaybackEvent.MediaEnded -> {
                        stopTicker()
                        val prev = _state.value
                        if (!prev.isActive || currentResolved == null) return@collect
                        val handle = handleOf(player)
                        val livePosMs = handle?.getPropertyDoubleOrNull("time-pos")
                            ?.takeIf { it.isFinite() && it >= 0.0 }
                            ?.let { (it * 1000.0).toLong() }
                        val liveDurMs = handle?.getPropertyDoubleOrNull("duration")
                            ?.takeIf { it.isFinite() && it > 0.0 }
                            ?.let { (it * 1000.0).toLong() }
                        val posMs = maxOf(livePosMs ?: 0L, prev.positionMs)
                        val durMs = liveDurMs ?: prev.durationMs
                        val nearEnd = durMs > 0L && posMs >= (durMs * 0.90).toLong()
                        System.err.println(
                            "[mpv:event] MediaEnded pos=${posMs}ms dur=${durMs}ms nearEnd=$nearEnd eof=${handle?.getPropertyBoolean("eof-reached")}"
                        )
                        currentResolved = null
                        _state.update {
                            it.copy(
                                isActive = false,
                                isPlaying = false,
                                isBuffering = false,
                                positionMs = if (nearEnd) durMs else posMs,
                                durationMs = durMs,
                                completedNaturally = nearEnd
                            )
                        }
                    }
                    is PlaybackEvent.ErrorOccurred -> {
                        val resolved = currentResolved
                        val msg = event.error.message.orEmpty()
                        val isDecoderLike = msg.contains("decode", ignoreCase = true) ||
                            msg.contains("codec", ignoreCase = true) ||
                            msg.contains("format", ignoreCase = true) ||
                            msg.contains("demux", ignoreCase = true)
                        if (isDecoderLike && resolved != null && resolved.playbackMethod != PlaybackMethod.TRANSCODE) {
                            _state.update {
                                it.copy(
                                    isBuffering = true,
                                    decodeFallbackRequested = true,
                                    errorMessage = null
                                )
                            }
                        } else {
                            _state.update {
                                it.copy(
                                    isPlaying = false,
                                    isBuffering = false,
                                    errorMessage = "Chyba libmpv: ${msg.ifBlank { event.error.javaClass.simpleName }}"
                                )
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }

        positionCollectorJob = scope.launch {
            player.currentPositionMillis.collect { posMs ->
                if (usingFallback) return@collect
                _state.update { prev ->
                    if (!prev.isActive) return@update prev
                    prev.copy(positionMs = posMs.coerceAtLeast(0L))
                }
            }
        }
    }

    private fun startTicker(player: MpvMediampPlayer) {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            var tickCount = 0
            while (isActive && !usingFallback) {
                val handle = handleOf(player)
                if (handle != null) {
                    val durMs = ((handle.getPropertyDoubleOrNull("duration") ?: 0.0) * 1000.0).toLong()
                    val posMs = ((handle.getPropertyDoubleOrNull("time-pos") ?: 0.0) * 1000.0).toLong()
                    val cacheSec = handle.getPropertyDoubleOrNull("demuxer-cache-time") ?: 0.0
                    val bufferedMs = (posMs + (cacheSec * 1000.0).toLong()).coerceAtLeast(posMs)
                    val w = handle.getPropertyInt("video-params/w").takeIf { it > 0 } ?: 0
                    val h = handle.getPropertyInt("video-params/h").takeIf { it > 0 } ?: 0
                    val fps = (handle.getPropertyDoubleOrNull("container-fps") ?: 0.0).toFloat()
                    val gamma = handle.getPropertyString("video-params/gamma").orEmpty().lowercase()
                    val primaries = handle.getPropertyString("video-params/primaries").orEmpty().lowercase()
                    val isHdr = gamma in setOf("pq", "hlg") || primaries == "bt.2020"
                    val bufPct = if (durMs > 0L) ((bufferedMs * 100L) / durMs).toInt().coerceIn(0, 100) else 0

                    if (tickCount == 0 || tickCount % 4 == 0) {
                        val pauseFlag = handle.getPropertyBooleanOrNull("pause")
                        val coreIdle = handle.getPropertyBooleanOrNull("core-idle")
                        val pfc = handle.getPropertyBooleanOrNull("paused-for-cache")
                        val aoName = handle.getPropertyString("current-ao")
                        val hwdec = handle.getPropertyString("hwdec-current")
                        val acodec = handle.getPropertyString("audio-codec-name")
                        val vcodec = handle.getPropertyString("video-codec")
                        val dropped = handle.getPropertyLongOrNull("frame-drop-count") ?: 0L
                        System.err.println(
                            "[mpv:tick] pos=${posMs / 1000.0}s cache=${cacheSec}s pause=$pauseFlag coreIdle=$coreIdle pfc=$pfc ao=$aoName hwdec=$hwdec ac=$acodec vc=$vcodec drop=$dropped ${w}x${h}"
                        )
                    }
                    tickCount++

                    _state.update { prev ->
                        if (!prev.isActive) return@update prev
                        prev.copy(
                            durationMs = if (durMs > 0L) durMs else prev.durationMs,
                            positionMs = if (posMs > 0L) posMs else prev.positionMs,
                            bufferedPositionMs = bufferedMs,
                            bufferedPercentage = bufPct,
                            videoWidth = if (w > 0) w else prev.videoWidth,
                            videoHeight = if (h > 0) h else prev.videoHeight,
                            videoFrameRate = if (fps > 0f) fps else prev.videoFrameRate,
                            isHdrVideo = prev.isHdrVideo || isHdr
                        )
                    }
                }
                delay(500.milliseconds)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun activateFallback(
        resolved: ResolvedPlayback,
        session: ServerSession,
        audioSettings: AudioPassthroughSettings,
        playbackSettings: PlaybackSettings
    ) {
        usingFallback = true
        _activeMpvPlayer.value = null
        stopTicker()
        fallbackCollectorJob?.cancel()
        fallbackCollectorJob = scope.launch {
            fallbackController.state.collect { fbState ->
                if (usingFallback) {
                    _state.value = fbState
                }
            }
        }
        fallbackController.play(resolved, session, audioSettings, playbackSettings)
    }

    override fun play(
        resolved: ResolvedPlayback,
        session: ServerSession,
        audioSettings: AudioPassthroughSettings,
        playbackSettings: PlaybackSettings
    ) {
        scope.launch {
            currentResolved = resolved
            currentAudioSettings = audioSettings
            currentSpeed = 1.0f
            currentAudioDelayMs = 0L
            currentSubtitleDelayMs = 0L
            loadJob?.cancel()

            val player = ensureMpvPlayer()
            if (player == null) {
                activateFallback(resolved, session, audioSettings, playbackSettings)
                return@launch
            }

            if (usingFallback) {
                usingFallback = false
                fallbackController.stop()
            }

            val handle = handleOf(player)
            handle?.setPropertyString("audio-spdif", "")
            handle?.setPropertyDouble("speed", 1.0)
            handle?.setPropertyDouble("audio-delay", 0.0)
            handle?.setPropertyDouble("sub-delay", 0.0)

            val passthroughLabel = "libmpv Direct Play (FFmpeg)"

            _state.value = PlayerUiState(
                isActive = true,
                isPlaying = false,
                isBuffering = true,
                positionMs = resolved.startPositionMs.coerceAtLeast(0L),
                durationMs = resolved.item.durationMs,
                currentItem = resolved.item,
                resolvedPlayback = resolved,
                playbackMethod = resolved.playbackMethod,
                videoCodecLabel = resolved.videoCodec.orEmpty(),
                audioCodecLabel = resolved.audioCodec.orEmpty(),
                passthroughActive = false,
                passthroughInfoLabel = passthroughLabel,
                isExternalDesktopWindow = false,
                completedNaturally = false
            )

            loadJob = scope.launch {
                try {
                    val mediaData = UriMediaData(
                        uri = resolved.streamUrl,
                        headers = session.activeRemoteAuthHeaders()
                    )
                    player.setMediaData(
                        data = mediaData,
                        playWhenReady = true,
                        startPositionMillis = resolved.startPositionMs.coerceAtLeast(0L)
                    )
                    if (!isActive) return@launch

                    val loadedHandle = handleOf(player)
                    val requestedStartMs = resolved.startPositionMs.coerceAtLeast(0L)
                    if (loadedHandle != null) {
                        resolved.externalSubtitles.forEach { sub ->
                            val title = sub.label.ifBlank { sub.language ?: "Subtitle" }
                            loadedHandle.command("sub-add", sub.url, "auto", title, sub.language ?: "")
                        }
                        applyInitialTracks(loadedHandle, resolved)
                        val rawPosSec = loadedHandle.getPropertyDoubleOrNull("time-pos")
                        if (requestedStartMs > 5_000L && (rawPosSec == null || rawPosSec * 1000.0 < requestedStartMs - 5_000.0)) {
                            val secStr = ((requestedStartMs / 1000.0) * 1000.0).toLong() / 1000.0
                            System.err.println(
                                "[mpv:diag] start fallback seek: requested=${requestedStartMs}ms actual=${rawPosSec}s -> seeking to ${secStr}s"
                            )
                            loadedHandle.command("seek", secStr.toBigDecimal().toPlainString(), "absolute")
                            _state.update { it.copy(positionMs = requestedStartMs) }
                        }
                        val pauseFlag = loadedHandle.getPropertyBooleanOrNull("pause")
                        val coreIdle = loadedHandle.getPropertyBooleanOrNull("core-idle")
                        val aoName = loadedHandle.getPropertyString("current-ao")
                        val voName = loadedHandle.getPropertyString("current-vo")
                        val hwdec = loadedHandle.getPropertyString("hwdec-current")
                        val posSec = loadedHandle.getPropertyDoubleOrNull("time-pos")
                        System.err.println(
                            "[mpv:diag] loaded pause=$pauseFlag coreIdle=$coreIdle ao=$aoName vo=$voName hwdec=$hwdec pos=$posSec reqStart=${requestedStartMs}ms src=${resolved.mediaSource.id} spdif=disabled"
                        )
                    }

                    startTicker(player)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    val msg = e.message.orEmpty()
                    val isDecoderLike = msg.contains("decode", ignoreCase = true) ||
                        msg.contains("codec", ignoreCase = true) ||
                        msg.contains("format", ignoreCase = true)
                    if (isDecoderLike && resolved.playbackMethod != PlaybackMethod.TRANSCODE) {
                        _state.update {
                            it.copy(
                                isBuffering = true,
                                decodeFallbackRequested = true,
                                errorMessage = null
                            )
                        }
                    } else {
                        _state.update {
                            it.copy(
                                isPlaying = false,
                                isBuffering = false,
                                errorMessage = "Nepodařilo se otevřít stream (libmpv): ${msg.ifBlank { e.javaClass.simpleName }}"
                            )
                        }
                    }
                }
            }
        }
    }

    private fun applyInitialTracks(handle: MPVHandle, resolved: ResolvedPlayback) {
        val audioStreams = resolved.mediaSource.mediaStreams.filter { it.type == "Audio" }
        val audioOrder = audioStreams.indexOfFirst { it.index == resolved.selectedAudioStreamIndex } + 1
        if (audioOrder > 0) handle.setPropertyString("aid", audioOrder.toString())

        val selectedSubIdx = resolved.selectedSubtitleStreamIndex
        if (selectedSubIdx == null) {
            handle.setPropertyString("sid", "no")
        } else {
            val embeddedSubs = resolved.mediaSource.mediaStreams.filter { it.type == "Subtitle" && !it.isExternal }
            val embeddedIdx = embeddedSubs.indexOfFirst { it.index == selectedSubIdx }
            if (embeddedIdx >= 0) {
                handle.setPropertyString("sid", (embeddedIdx + 1).toString())
            } else {
                val extIdx = resolved.externalSubtitles.indexOfFirst { it.streamIndex == selectedSubIdx }
                if (extIdx >= 0) {
                    val trackNum = embeddedSubs.size + extIdx + 1
                    handle.setPropertyString("sid", trackNum.toString())
                }
            }
        }
    }

    override fun togglePlayPause() {
        scope.launch {
            if (usingFallback) fallbackController.togglePlayPause()
            else mpvPlayer?.togglePlayWhenReady()
        }
    }

    override fun pause() {
        scope.launch {
            if (usingFallback) fallbackController.pause()
            else mpvPlayer?.pause()
        }
    }

    override fun resume() {
        scope.launch {
            if (usingFallback) fallbackController.resume()
            else mpvPlayer?.play()
        }
    }

    override fun seekTo(positionMs: Long) {
        scope.launch {
            if (usingFallback) {
                fallbackController.seekTo(positionMs)
            } else {
                val clamped = positionMs.coerceAtLeast(0L)
                mpvPlayer?.seekTo(clamped)
                _state.update { it.copy(positionMs = clamped) }
            }
        }
    }

    override fun seekBy(deltaMs: Long) {
        scope.launch {
            if (usingFallback) {
                fallbackController.seekBy(deltaMs)
            } else {
                val target = (_state.value.positionMs + deltaMs).coerceAtLeast(0L)
                mpvPlayer?.seekTo(target)
                _state.update { it.copy(positionMs = target) }
            }
        }
    }

    override fun stop() {
        scope.launch {
            val prev = _state.value
            if (!prev.isActive && currentResolved == null && loadJob == null) {
                return@launch
            }
            loadJob?.cancel()
            loadJob = null
            stopTicker()
            if (usingFallback) {
                fallbackController.stop()
                usingFallback = false
                currentResolved = null
                return@launch
            }
            val player = mpvPlayer
            val handle = player?.let { handleOf(it) }
            val livePosMs = handle?.getPropertyDoubleOrNull("time-pos")
                ?.takeIf { it.isFinite() && it >= 0.0 }
                ?.let { (it * 1000.0).toLong() }
            val liveDurMs = handle?.getPropertyDoubleOrNull("duration")
                ?.takeIf { it.isFinite() && it > 0.0 }
                ?.let { (it * 1000.0).toLong() }
            val lastPos = when {
                livePosMs != null && livePosMs > 0L -> livePosMs
                prev.positionMs > 0L -> prev.positionMs
                else -> livePosMs ?: 0L
            }
            val lastDur = liveDurMs ?: prev.durationMs
            System.err.println(
                "[mpv:stop] livePos=${livePosMs}ms prevPos=${prev.positionMs}ms savedPos=${lastPos}ms dur=${lastDur}ms"
            )
            currentResolved = null
            // Commit inactive state WITH preserved positionMs/durationMs BEFORE stopPlayback()
            // resets mediamp's currentPositionMillis flow to 0L.
            _state.update {
                it.copy(
                    isActive = false,
                    isPlaying = false,
                    isBuffering = false,
                    positionMs = lastPos,
                    durationMs = lastDur,
                    completedNaturally = false
                )
            }
            player?.stopPlayback()
        }
    }

    override fun selectAudioStream(stream: EmbyMediaStream) {
        scope.launch {
            if (usingFallback) {
                fallbackController.selectAudioStream(stream)
                return@launch
            }
            val player = mpvPlayer ?: return@launch
            val resolved = currentResolved ?: return@launch
            val audioStreams = resolved.mediaSource.mediaStreams.filter { it.type == "Audio" }
            val order = audioStreams.indexOfFirst { it.index == stream.index } + 1
            if (order > 0) {
                withContext(Dispatchers.Main) {
                    handleOf(player)?.setPropertyString("aid", order.toString())
                }
                _state.update {
                    it.copy(
                        resolvedPlayback = it.resolvedPlayback?.copy(selectedAudioStreamIndex = stream.index),
                        audioCodecLabel = stream.codec?.uppercase() ?: it.audioCodecLabel
                    )
                }
            }
        }
    }

    override fun selectSubtitleStream(stream: EmbyMediaStream?) {
        scope.launch {
            if (usingFallback) {
                fallbackController.selectSubtitleStream(stream)
                return@launch
            }
            val player = mpvPlayer ?: return@launch
            val resolved = currentResolved ?: return@launch
            val handle = handleOf(player) ?: return@launch
            if (stream == null) {
                handle.setPropertyString("sid", "no")
            } else {
                val embeddedSubs = resolved.mediaSource.mediaStreams.filter { it.type == "Subtitle" && !it.isExternal }
                val embeddedIdx = embeddedSubs.indexOfFirst { it.index == stream.index }
                if (embeddedIdx >= 0) {
                    handle.setPropertyString("sid", (embeddedIdx + 1).toString())
                } else {
                    val extIdx = resolved.externalSubtitles.indexOfFirst { it.streamIndex == stream.index }
                    if (extIdx >= 0) {
                        val trackNum = embeddedSubs.size + extIdx + 1
                        handle.setPropertyString("sid", trackNum.toString())
                    }
                }
            }
            _state.update {
                it.copy(resolvedPlayback = it.resolvedPlayback?.copy(selectedSubtitleStreamIndex = stream?.index))
            }
        }
    }

    override fun adjustAudioDelay(deltaMs: Long) {
        scope.launch {
            if (usingFallback) {
                fallbackController.adjustAudioDelay(deltaMs)
                return@launch
            }
            currentAudioDelayMs += deltaMs
            mpvPlayer?.let { handleOf(it)?.setPropertyDouble("audio-delay", currentAudioDelayMs / 1000.0) }
            _state.update { it.copy(audioDelayMs = currentAudioDelayMs) }
        }
    }

    override fun adjustSubtitleDelay(deltaMs: Long) {
        scope.launch {
            if (usingFallback) {
                fallbackController.adjustSubtitleDelay(deltaMs)
                return@launch
            }
            currentSubtitleDelayMs += deltaMs
            mpvPlayer?.let { handleOf(it)?.setPropertyDouble("sub-delay", currentSubtitleDelayMs / 1000.0) }
            _state.update { it.copy(subtitleDelayMs = currentSubtitleDelayMs) }
        }
    }

    override fun setPlaybackSpeed(speed: Float) {
        scope.launch {
            if (usingFallback) {
                fallbackController.setPlaybackSpeed(speed)
                return@launch
            }
            val clamped = speed.coerceIn(0.25f, 4.0f)
            currentSpeed = clamped
            mpvPlayer?.let { handleOf(it)?.setPropertyDouble("speed", clamped.toDouble()) }
            _state.update { it.copy(playbackSpeed = clamped) }
        }
    }

    override fun applyAudioSettings(settings: AudioPassthroughSettings) {
        currentAudioSettings = settings
        if (usingFallback) {
            fallbackController.applyAudioSettings(settings)
            return
        }
        // Keep bitstream passthrough disabled on desktop by default so WASAPI stereo outputs don't stall.
        mpvPlayer?.let { handleOf(it)?.setPropertyString("audio-spdif", "") }
    }

    override fun refreshAudioCapabilities() {
        _detectedCapabilities.value = buildDesktopCapabilities()
    }

    fun releaseResources() {
        loadJob?.cancel()
        stopTicker()
        stateCollectorJob?.cancel()
        eventsCollectorJob?.cancel()
        positionCollectorJob?.cancel()
        fallbackCollectorJob?.cancel()
        runCatching { mpvPlayer?.close() }
        mpvPlayer = null
        _activeMpvPlayer.value = null
        fallbackController.releaseResources()
        scope.cancel()
    }
}
