package cz.embyplayer.desktop

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.sun.jna.NativeLibrary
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormat
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormatCallbackAdapter
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.RenderCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.format.RV32BufferFormat
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.roundToInt

class DesktopEmbeddedPlayerController : PlayerController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(PlayerUiState())
    override val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _detectedCapabilities = MutableStateFlow(buildDesktopCapabilities())
    override val detectedCapabilities: StateFlow<DetectedAudioCapabilities> = _detectedCapabilities.asStateFlow()

    private val _videoFrameFlow = MutableStateFlow<ImageBitmap?>(null)
    val videoFrameFlow: StateFlow<ImageBitmap?> = _videoFrameFlow.asStateFlow()

    private val fallbackMpv = DesktopMpvPlayerController()

    private var factory: MediaPlayerFactory? = null
    private var mediaPlayer: EmbeddedMediaPlayer? = null
    private var tickerJob: Job? = null
    private var currentPassthroughKey: String? = null
    private var usingFallbackMpv: Boolean = false
    private var appliedInitialTracks: Boolean = false
    private var pendingResolved: ResolvedPlayback? = null
    private var cachedFrameInfo: ImageInfo? = null
    private var cachedPixelBuffer: ByteArray = ByteArray(0)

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
            note = "Vestavěný přehrávač (libVLC) s podporou HDMI/S/PDIF passthrough pro Windows, macOS i Linux."
        )
    }

    private fun discoverVlcDirectory(customPath: String): File? {
        val candidates = buildList {
            if (customPath.isNotBlank()) add(customPath.trim())
            if (isWindows) {
                System.getenv("ProgramFiles")?.let { add("$it\\VideoLAN\\VLC") }
                System.getenv("ProgramFiles(x86)")?.let { add("$it\\VideoLAN\\VLC") }
                add("C:\\Program Files\\VideoLAN\\VLC")
                add("C:\\Program Files (x86)\\VideoLAN\\VLC")
            } else if (isMac) {
                add("/Applications/VLC.app/Contents/MacOS/lib")
                add("/opt/homebrew/lib")
                add("/usr/local/lib")
            } else {
                add("/usr/lib/x86_64-linux-gnu")
                add("/usr/lib/aarch64-linux-gnu")
                add("/usr/lib64")
                add("/usr/lib")
                add("/usr/local/lib")
                add("/snap/vlc/current/usr/lib")
            }
        }
        return candidates
            .map { File(it) }
            .firstOrNull { dir ->
                dir.isDirectory && when {
                    isWindows -> File(dir, "libvlc.dll").exists()
                    isMac -> File(dir, "libvlc.dylib").exists()
                    else -> File(dir, "libvlc.so").exists() || File(dir, "libvlc.so.5").exists()
                }
            }
    }

    private fun ensureLibVlcLoaded(customPath: String): File? {
        val dir = discoverVlcDirectory(customPath)
        if (dir != null) {
            val libName = if (isWindows) "libvlc" else "vlc"
            NativeLibrary.addSearchPath(libName, dir.absolutePath)
            NativeLibrary.addSearchPath("vlc", dir.absolutePath)
            NativeLibrary.addSearchPath("libvlc", dir.absolutePath)
            if (isWindows) {
                val core = File(dir, "libvlccore.dll")
                if (core.exists()) {
                    runCatching { System.load(core.absolutePath) }
                }
            }
            return dir
        }
        return if (runCatching { NativeDiscovery().discover() }.getOrDefault(false)) {
            null
        } else {
            null
        }
    }

    private fun buildFactoryArgs(
        vlcDir: File?,
        audioSettings: AudioPassthroughSettings,
        resolved: ResolvedPlayback
    ): List<String> {
        val allowPassthrough = audioSettings.passthroughEnabled &&
            resolved.playbackMethod != PlaybackMethod.TRANSCODE &&
            resolved.isPassthroughEligible

        return buildList {
            add("--quiet")
            add("--no-video-title-show")
            add("--avcodec-hw=any")
            add("--network-caching=4000")
            if (isMac && vlcDir != null) {
                val plugins = File(vlcDir.parentFile, "plugins")
                if (plugins.isDirectory) {
                    add("--plugin-path=${plugins.absolutePath}")
                }
            }
            if (allowPassthrough) {
                add("--spdif")
                if (isWindows) {
                    val mode = if (audioSettings.eac3Enabled || audioSettings.trueHdEnabled || audioSettings.dtsHdEnabled) "2" else "1"
                    add("--mmdevice-passthrough=$mode")
                }
            } else {
                add("--no-spdif")
                if (isWindows) {
                    add("--mmdevice-passthrough=0")
                }
            }
        }
    }

    private fun ensurePlayer(
        audioSettings: AudioPassthroughSettings,
        playbackSettings: PlaybackSettings,
        resolved: ResolvedPlayback
    ): EmbeddedMediaPlayer? {
        val vlcDir = ensureLibVlcLoaded(playbackSettings.vlcLibraryPath)
        val newKey = "${vlcDir?.absolutePath}|${audioSettings.passthroughEnabled}|${audioSettings.eac3Enabled}|${audioSettings.trueHdEnabled}|${resolved.isPassthroughEligible}"

        if (mediaPlayer != null && currentPassthroughKey == newKey) {
            return mediaPlayer
        }

        releaseVlc()

        val createdFactory = runCatching {
            val args = buildFactoryArgs(vlcDir, audioSettings, resolved)
            MediaPlayerFactory(args)
        }.getOrNull() ?: return null

        val player = runCatching {
            createdFactory.mediaPlayers().newEmbeddedMediaPlayer()
        }.getOrNull() ?: run {
            runCatching { createdFactory.release() }
            return null
        }

        val bufferCallback = object : BufferFormatCallbackAdapter() {
            override fun getBufferFormat(sourceWidth: Int, sourceHeight: Int): BufferFormat {
                val w = sourceWidth.coerceAtLeast(2)
                val h = sourceHeight.coerceAtLeast(2)
                val scale = if (w > 1920) 1920.0 / w else 1.0
                val targetW = ((w * scale).roundToInt() and 1.inv()).coerceAtLeast(2)
                val targetH = ((h * scale).roundToInt() and 1.inv()).coerceAtLeast(2)
                return RV32BufferFormat(targetW, targetH)
            }
        }

        val renderCallback = object : RenderCallback {
            override fun lock(mediaPlayer: MediaPlayer) {}

            override fun display(
                mediaPlayer: MediaPlayer,
                nativeBuffers: Array<ByteBuffer>,
                bufferFormat: BufferFormat,
                displayWidth: Int,
                displayHeight: Int
            ) {
                val buf = nativeBuffers.firstOrNull() ?: return
                val w = bufferFormat.width
                val h = bufferFormat.height
                val rowBytes = w * 4
                val byteCount = rowBytes * h
                if (byteCount <= 0) return

                val dup = buf.duplicate()
                dup.rewind()
                if (dup.remaining() < byteCount) return

                if (cachedPixelBuffer.size != byteCount) {
                    cachedPixelBuffer = ByteArray(byteCount)
                }
                dup.get(cachedPixelBuffer, 0, byteCount)

                val info = cachedFrameInfo?.takeIf { it.width == w && it.height == h }
                    ?: ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.OPAQUE).also { cachedFrameInfo = it }

                val skiaImage = Image.makeRaster(info, cachedPixelBuffer, rowBytes)
                _videoFrameFlow.value = skiaImage.toComposeImageBitmap()
            }

            override fun unlock(mediaPlayer: MediaPlayer) {}
        }

        val surface = createdFactory.videoSurfaces().newVideoSurface(bufferCallback, renderCallback, true)
        player.videoSurface().set(surface)

        player.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun buffering(mediaPlayer: MediaPlayer, newCache: Float) {
                val pct = newCache.roundToInt().coerceIn(0, 100)
                _state.update {
                    it.copy(
                        isBuffering = newCache < 99.5f && !mediaPlayer.status().isPlaying,
                        bufferedPercentage = pct
                    )
                }
            }

            override fun playing(mediaPlayer: MediaPlayer) {
                _state.update {
                    it.copy(
                        isPlaying = true,
                        isBuffering = false,
                        durationMs = mediaPlayer.status().length().coerceAtLeast(it.durationMs)
                    )
                }
                val resolvedNow = pendingResolved
                if (resolvedNow != null && !appliedInitialTracks) {
                    appliedInitialTracks = true
                    scope.launch {
                        delay(250L)
                        applyInitialTracks(mediaPlayer, resolvedNow)
                    }
                }
            }

            override fun paused(mediaPlayer: MediaPlayer) {
                val cur = runCatching { mediaPlayer.status().time() }.getOrDefault(_state.value.positionMs)
                _state.update { it.copy(isPlaying = false, positionMs = cur.coerceAtLeast(0L)) }
            }

            override fun stopped(mediaPlayer: MediaPlayer) {
                _state.update { it.copy(isPlaying = false) }
            }

            override fun finished(mediaPlayer: MediaPlayer) {
                val dur = _state.value.durationMs
                _state.update {
                    it.copy(
                        isActive = false,
                        isPlaying = false,
                        isBuffering = false,
                        positionMs = if (dur > 0) dur else it.positionMs,
                        completedNaturally = true
                    )
                }
            }

            override fun error(mediaPlayer: MediaPlayer) {
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = "Chyba vestavěného přehrávače při dekódování streamu."
                    )
                }
            }
        })

        factory = createdFactory
        mediaPlayer = player
        currentPassthroughKey = newKey
        return player
    }

    private fun applyInitialTracks(mp: MediaPlayer, resolved: ResolvedPlayback) {
        val audioStreams = resolved.mediaSource.mediaStreams.filter { it.type == "Audio" }
        val audioPos = audioStreams.indexOfFirst { it.index == resolved.selectedAudioStreamIndex }
        if (audioPos >= 0) {
            val vlcTracks = mp.audio().trackDescriptions().filter { it.id() >= 0 }
            vlcTracks.getOrNull(audioPos)?.let { td ->
                mp.audio().setTrack(td.id())
            }
        }

        val targetSubIdx = resolved.selectedSubtitleStreamIndex
        if (targetSubIdx == null) {
            mp.subpictures().setTrack(-1)
        } else {
            val subStreams = resolved.mediaSource.mediaStreams.filter { it.type == "Subtitle" }
            val subPos = subStreams.indexOfFirst { it.index == targetSubIdx }
            if (subPos >= 0) {
                val vlcSubs = mp.subpictures().trackDescriptions().filter { it.id() >= 0 }
                vlcSubs.getOrNull(subPos)?.let { td ->
                    mp.subpictures().setTrack(td.id())
                }
            }
        }
    }

    override fun play(
        resolved: ResolvedPlayback,
        session: ServerSession,
        audioSettings: AudioPassthroughSettings,
        playbackSettings: PlaybackSettings
    ) {
        stopInternal(resetUi = false)
        _videoFrameFlow.value = null

        val requiresRemoteHeaders = session.shouldAttachRemoteToken()
        val vlc = if (requiresRemoteHeaders) null else ensurePlayer(audioSettings, playbackSettings, resolved)
        if (vlc == null) {
            // Fallback to external MPV if libVLC isn't installed or CF Access headers are required
            val mpvAvailable = playbackSettings.mpvExecutablePath.isNotBlank() || isMpvInstalled()
            if (mpvAvailable) {
                usingFallbackMpv = true
                scope.launch {
                    fallbackMpv.state.collect { mpvState ->
                        if (usingFallbackMpv) {
                            _state.value = mpvState
                        }
                    }
                }
                fallbackMpv.play(resolved, session, audioSettings, playbackSettings)
                return
            }

            _state.value = PlayerUiState(
                isActive = true,
                isPlaying = false,
                isBuffering = false,
                currentItem = resolved.item,
                resolvedPlayback = resolved,
                playbackMethod = resolved.playbackMethod,
                videoCodecLabel = resolved.videoCodec ?: "",
                audioCodecLabel = resolved.audioCodec ?: "",
                passthroughActive = false,
                passthroughInfoLabel = if (requiresRemoteHeaders) "Vyžaduje MPV (Vzdálený token)" else "libVLC nenalezeno",
                isExternalDesktopWindow = false,
                errorMessage = if (requiresRemoteHeaders) {
                    "Pro vzdálené streamování s vlastním tokenem (Cloudflare) na desktopu je potřeba přehrávač mpv (winget install mpv / brew install mpv / apt install mpv) nebo nastavit cestu v Nastavení. Na lokální LAN běží vestavěné libVLC."
                } else {
                    "Pro vestavěné přehrávání nainstaluj VLC Media Player (Windows/macOS: videolan.org, Linux: libvlc) nebo zadej cestu ke knihovně VLC v Nastavení."
                }
            )
            return
        }

        usingFallbackMpv = false
        pendingResolved = resolved
        appliedInitialTracks = false

        val startMs = resolved.startPositionMs.coerceAtLeast(0L)
        val startSec = startMs / 1000.0
        val passthroughText = when {
            resolved.isPassthroughEligible -> "VLC Passthrough (${resolved.audioCodec ?: "Bitstream"})"
            audioSettings.passthroughEnabled && resolved.playbackMethod == PlaybackMethod.TRANSCODE ->
                "Transkódování na serveru (PCM)"
            else -> "VLC PCM dekódování"
        }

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
            passthroughActive = resolved.isPassthroughEligible,
            passthroughInfoLabel = passthroughText,
            isExternalDesktopWindow = false,
            completedNaturally = false
        )

        val options = buildList {
            if (startSec > 1.0) {
                add(":start-time=${startSec.toLong()}")
            }
            resolved.externalSubtitles.forEach { sub ->
                add(":sub-file=${sub.url}")
            }
        }.toTypedArray()

        scope.launch {
            runCatching {
                vlc.media().play(resolved.streamUrl, *options)
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = "Nelze spustit přehrávání: ${err.message}"
                    )
                }
            }
        }
        startTicker()
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val mp = mediaPlayer
                if (mp != null && _state.value.isActive && !usingFallbackMpv) {
                    val time = runCatching { mp.status().time() }.getOrDefault(-1L)
                    val len = runCatching { mp.status().length() }.getOrDefault(-1L)
                    val playing = runCatching { mp.status().isPlaying }.getOrDefault(_state.value.isPlaying)
                    _state.update { cur ->
                        cur.copy(
                            positionMs = if (time >= 0L) time else cur.positionMs,
                            durationMs = if (len > 0L) len else cur.durationMs,
                            isPlaying = playing
                        )
                    }
                }
                delay(300L)
            }
        }
    }

    override fun togglePlayPause() {
        if (usingFallbackMpv) {
            fallbackMpv.togglePlayPause()
            return
        }
        val mp = mediaPlayer ?: return
        val currentlyPlaying = runCatching { mp.status().isPlaying }.getOrDefault(_state.value.isPlaying)
        val curTime = runCatching { mp.status().time() }.getOrDefault(_state.value.positionMs).coerceAtLeast(0L)
        if (currentlyPlaying) {
            mp.controls().pause()
            _state.update { it.copy(isPlaying = false, positionMs = curTime) }
        } else {
            mp.controls().play()
            _state.update { it.copy(isPlaying = true, positionMs = curTime) }
        }
    }

    override fun pause() {
        if (usingFallbackMpv) {
            fallbackMpv.pause()
            return
        }
        val mp = mediaPlayer ?: return
        val curTime = runCatching { mp.status().time() }.getOrDefault(_state.value.positionMs).coerceAtLeast(0L)
        mp.controls().setPause(true)
        _state.update { it.copy(isPlaying = false, positionMs = curTime) }
    }

    override fun resume() {
        if (usingFallbackMpv) {
            fallbackMpv.resume()
            return
        }
        mediaPlayer?.controls()?.setPause(false)
        _state.update { it.copy(isPlaying = true) }
    }

    override fun seekTo(positionMs: Long) {
        if (usingFallbackMpv) {
            fallbackMpv.seekTo(positionMs)
            return
        }
        val clamped = positionMs.coerceAtLeast(0L)
        mediaPlayer?.controls()?.setTime(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    override fun seekBy(deltaMs: Long) {
        if (usingFallbackMpv) {
            fallbackMpv.seekBy(deltaMs)
            return
        }
        val current = runCatching { mediaPlayer?.status()?.time() }.getOrNull()?.takeIf { it >= 0L }
            ?: _state.value.positionMs
        seekTo((current + deltaMs).coerceAtLeast(0L))
    }

    override fun stop() {
        stopInternal(resetUi = true)
    }

    private fun stopInternal(resetUi: Boolean) {
        if (usingFallbackMpv) {
            fallbackMpv.stop()
            usingFallbackMpv = false
            if (resetUi) {
                _state.update { it.copy(isActive = false, isPlaying = false) }
            }
            return
        }
        tickerJob?.cancel()
        tickerJob = null
        val lastPos = runCatching { mediaPlayer?.status()?.time() }.getOrNull()?.takeIf { it >= 0L }
            ?: _state.value.positionMs
        runCatching { mediaPlayer?.controls()?.stop() }
        pendingResolved = null
        _videoFrameFlow.value = null
        if (resetUi) {
            _state.update {
                it.copy(
                    isActive = false,
                    isPlaying = false,
                    isBuffering = false,
                    positionMs = lastPos
                )
            }
        }
    }

    fun releaseResources() {
        stopInternal(resetUi = true)
        releaseVlc()
    }

    private fun releaseVlc() {
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        runCatching { factory?.release() }
        factory = null
        currentPassthroughKey = null
    }

    override fun selectAudioStream(stream: EmbyMediaStream) {
        if (usingFallbackMpv) {
            fallbackMpv.selectAudioStream(stream)
            return
        }
        val mp = mediaPlayer ?: return
        val audioStreams = _state.value.resolvedPlayback?.mediaSource?.mediaStreams
            ?.filter { it.type == "Audio" }.orEmpty()
        val audioPos = audioStreams.indexOfFirst { it.index == stream.index }
        if (audioPos >= 0) {
            val vlcTracks = mp.audio().trackDescriptions().filter { it.id() >= 0 }
            vlcTracks.getOrNull(audioPos)?.let { td ->
                mp.audio().setTrack(td.id())
            }
        }
        _state.update {
            it.copy(
                resolvedPlayback = it.resolvedPlayback?.copy(selectedAudioStreamIndex = stream.index),
                audioCodecLabel = stream.codec?.uppercase() ?: it.audioCodecLabel
            )
        }
    }

    override fun selectSubtitleStream(stream: EmbyMediaStream?) {
        if (usingFallbackMpv) {
            fallbackMpv.selectSubtitleStream(stream)
            return
        }
        val mp = mediaPlayer ?: return
        if (stream == null) {
            mp.subpictures().setTrack(-1)
        } else {
            val subStreams = _state.value.resolvedPlayback?.mediaSource?.mediaStreams
                ?.filter { it.type == "Subtitle" }.orEmpty()
            val subPos = subStreams.indexOfFirst { it.index == stream.index }
            if (subPos >= 0) {
                val vlcSubs = mp.subpictures().trackDescriptions().filter { it.id() >= 0 }
                vlcSubs.getOrNull(subPos)?.let { td ->
                    mp.subpictures().setTrack(td.id())
                }
            }
        }
        _state.update {
            it.copy(resolvedPlayback = it.resolvedPlayback?.copy(selectedSubtitleStreamIndex = stream?.index))
        }
    }

    override fun adjustAudioDelay(deltaMs: Long) {
        if (usingFallbackMpv) {
            fallbackMpv.adjustAudioDelay(deltaMs)
            return
        }
        val nextDelay = _state.value.audioDelayMs + deltaMs
        _state.update { it.copy(audioDelayMs = nextDelay) }
        runCatching { mediaPlayer?.audio()?.setDelay(nextDelay * 1000L) }
    }

    override fun adjustSubtitleDelay(deltaMs: Long) {
        if (usingFallbackMpv) {
            fallbackMpv.adjustSubtitleDelay(deltaMs)
            return
        }
        val nextDelay = _state.value.subtitleDelayMs + deltaMs
        _state.update { it.copy(subtitleDelayMs = nextDelay) }
        runCatching { mediaPlayer?.subpictures()?.setDelay(nextDelay * 1000L) }
    }

    override fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.5f)
        if (usingFallbackMpv) {
            fallbackMpv.setPlaybackSpeed(clamped)
            return
        }
        _state.update { it.copy(playbackSpeed = clamped) }
        runCatching { mediaPlayer?.controls()?.setRate(clamped) }
    }

    override fun applyAudioSettings(settings: AudioPassthroughSettings) {
        // Applied automatically on next play() via factory args
    }

    override fun refreshAudioCapabilities() {
        _detectedCapabilities.value = buildDesktopCapabilities()
    }

    private fun isMpvInstalled(): Boolean {
        val candidates = if (isWindows) listOf("mpv.exe", "mpv") else listOf("/opt/homebrew/bin/mpv", "/usr/bin/mpv", "mpv")
        return candidates.any { cmd ->
            runCatching {
                val proc = ProcessBuilder(if (isWindows) listOf("where", cmd) else listOf("which", cmd))
                    .redirectErrorStream(true)
                    .start()
                proc.waitFor() == 0
            }.getOrDefault(false)
        }
    }
}
