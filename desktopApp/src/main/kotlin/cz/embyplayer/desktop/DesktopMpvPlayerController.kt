package cz.embyplayer.desktop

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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.RandomAccessFile
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.SocketChannel
import java.nio.charset.StandardCharsets

class DesktopMpvPlayerController : PlayerController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(PlayerUiState())
    override val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _detectedCapabilities = MutableStateFlow(buildDesktopCapabilities())
    override val detectedCapabilities: StateFlow<DetectedAudioCapabilities> = _detectedCapabilities.asStateFlow()

    private var mpvProcess: Process? = null
    private var monitorJob: Job? = null
    private var ipcEndpoint: String? = null
    private val isWindows = System.getProperty("os.name").lowercase().contains("win")

    private fun buildDesktopCapabilities(): DetectedAudioCapabilities {
        val osName = System.getProperty("os.name") ?: "Desktop"
        val backend = when {
            osName.lowercase().contains("win") -> "WASAPI / HDMI"
            osName.lowercase().contains("mac") -> "CoreAudio / HDMI"
            else -> "ALSA / PipeWire / PulseAudio"
        }
        return DetectedAudioCapabilities(
            outputDeviceName = "$osName ($backend)",
            isExternalOrHdmi = true,
            supportedPassthroughCodecs = AudioCodec.entries.toSet(),
            maxChannelCount = 8,
            note = "Na počítači zajišťuje bitstream passthrough přehrávač MPV (--audio-spdif)."
        )
    }

    private fun findMpvExecutable(customPath: String): String? {
        if (customPath.isNotBlank() && File(customPath).canExecute()) return customPath
        val candidates = if (isWindows) {
            listOf("mpv.exe", "mpv", "C:\\Program Files\\mpv\\mpv.exe", "C:\\mpv\\mpv.exe")
        } else {
            listOf("/opt/homebrew/bin/mpv", "/usr/local/bin/mpv", "/usr/bin/mpv", "mpv")
        }
        return candidates.firstOrNull { candidate ->
            if (candidate.contains(File.separatorChar)) {
                File(candidate).canExecute()
            } else {
                runCatching {
                    val probe = ProcessBuilder(if (isWindows) listOf("where", candidate) else listOf("which", candidate))
                        .redirectErrorStream(true)
                        .start()
                    probe.waitFor() == 0
                }.getOrDefault(false)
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

        val mpvBin = findMpvExecutable(playbackSettings.mpvExecutablePath)
        val startSec = resolved.startPositionMs.coerceAtLeast(0L) / 1000.0
        val passthroughList = buildList {
            if (audioSettings.passthroughEnabled) {
                if (audioSettings.ac3Enabled) add("ac3")
                if (audioSettings.eac3Enabled) add("eac3")
                if (audioSettings.dtsEnabled) add("dts")
                if (audioSettings.dtsHdEnabled) add("dts-hd")
                if (audioSettings.trueHdEnabled) add("truehd")
            }
        }

        val passthroughText = if (passthroughList.isNotEmpty() && resolved.playbackMethod != PlaybackMethod.TRANSCODE) {
            "MPV Passthrough (${passthroughList.joinToString(", ")})"
        } else {
            "MPV PCM dekódování"
        }

        if (mpvBin == null) {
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
                passthroughInfoLabel = passthroughText,
                isExternalDesktopWindow = true,
                errorMessage = "MPV nebyl nalezen v PATH. Nainstaluj mpv (např. winget install mpv / brew install mpv / apt install mpv) nebo zadej cestu v Nastavení."
            )
            return
        }

        val ipcPath = if (isWindows) {
            "\\\\.\\pipe\\embyplayer-mpv-${System.currentTimeMillis()}"
        } else {
            File(System.getProperty("java.io.tmpdir"), "embyplayer-mpv-${System.currentTimeMillis()}.sock").absolutePath
        }
        ipcEndpoint = ipcPath

        val args = buildList {
            add(mpvBin)
            add("--force-window=yes")
            add("--hwdec=auto")
            add("--title=${resolved.item.name}")
            add("--input-ipc-server=$ipcPath")
            add("--term-status-msg=EMBYPOS:${'$'}{=time-pos:0}|${'$'}{=duration:0}|${'$'}{pause}")
            if (startSec > 1.0) {
                add("--start=${startSec.toLong()}")
            }
            if (passthroughList.isNotEmpty()) {
                add("--audio-spdif=${passthroughList.joinToString(",")}")
            }
            val headers = if (resolved.extraHttpHeaders.isEmpty()) {
                session.activeRemoteAuthHeaders()
            } else {
                resolved.extraHttpHeaders
            }
            headers.forEach { (key, value) ->
                add("--http-header-fields-append=$key: $value")
            }
            val separateAudio = resolved.separateAudioUrl
            if (!separateAudio.isNullOrBlank()) {
                add("--audio-file=$separateAudio")
            }
            resolved.externalSubtitles.forEach { sub ->
                add("--sub-file=${sub.url}")
            }
            add(resolved.streamUrl)
        }

        _state.value = PlayerUiState(
            isActive = true,
            isPlaying = true,
            isBuffering = false,
            positionMs = (startSec * 1000).toLong(),
            durationMs = resolved.item.durationMs,
            currentItem = resolved.item,
            resolvedPlayback = resolved,
            playbackMethod = resolved.playbackMethod,
            videoCodecLabel = resolved.videoCodec ?: "",
            audioCodecLabel = resolved.audioCodec ?: "",
            passthroughActive = resolved.isPassthroughEligible && passthroughList.isNotEmpty(),
            passthroughInfoLabel = passthroughText,
            isExternalDesktopWindow = true,
            completedNaturally = false
        )

        monitorJob = scope.launch {
            var exitCode = -1
            runCatching {
                val proc = ProcessBuilder(args)
                    .redirectErrorStream(true)
                    .start()
                mpvProcess = proc

                BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                    while (isActive) {
                        val text = reader.readLine() ?: break
                        if (text.contains("EMBYPOS:")) {
                            val payload = text.substringAfter("EMBYPOS:").split("|")
                            if (payload.size >= 3) {
                                val posMs = ((payload[0].toDoubleOrNull() ?: 0.0) * 1000).toLong()
                                val durMs = ((payload[1].toDoubleOrNull() ?: 0.0) * 1000).toLong()
                                val paused = payload[2].trim().equals("yes", ignoreCase = true)
                                _state.update {
                                    it.copy(
                                        positionMs = posMs,
                                        durationMs = if (durMs > 0) durMs else it.durationMs,
                                        isPlaying = !paused
                                    )
                                }
                            }
                        }
                    }
                }
                exitCode = proc.waitFor()
            }.onFailure { err ->
                _state.update {
                    it.copy(isPlaying = false, errorMessage = "Chyba spuštění MPV: ${err.message}")
                }
            }

            _state.update {
                it.copy(
                    isActive = false,
                    isPlaying = false,
                    completedNaturally = exitCode == 0
                )
            }
        }
    }

    private fun sendMpvCommand(jsonCommand: String) {
        val endpoint = ipcEndpoint ?: return
        scope.launch {
            runCatching {
                val payload = "$jsonCommand\n".toByteArray(StandardCharsets.UTF_8)
                if (isWindows) {
                    RandomAccessFile(endpoint, "rw").use { pipe ->
                        pipe.write(payload)
                    }
                } else {
                    val addr = UnixDomainSocketAddress.of(endpoint)
                    SocketChannel.open(StandardProtocolFamily.UNIX).use { channel ->
                        channel.connect(addr)
                        channel.write(ByteBuffer.wrap(payload))
                    }
                }
            }
        }
    }

    override fun togglePlayPause() {
        sendMpvCommand("""{"command": ["cycle", "pause"]}""")
    }

    override fun pause() {
        sendMpvCommand("""{"command": ["set_property", "pause", true]}""")
    }

    override fun resume() {
        sendMpvCommand("""{"command": ["set_property", "pause", false]}""")
    }

    override fun seekTo(positionMs: Long) {
        val sec = positionMs.coerceAtLeast(0L) / 1000.0
        sendMpvCommand("""{"command": ["seek", $sec, "absolute"]}""")
    }

    override fun seekBy(deltaMs: Long) {
        val sec = deltaMs / 1000.0
        sendMpvCommand("""{"command": ["seek", $sec, "relative"]}""")
    }

    override fun stop() {
        stopInternal(resetUi = true)
    }

    private fun stopInternal(resetUi: Boolean) {
        sendMpvCommand("""{"command": ["quit"]}""")
        monitorJob?.cancel()
        monitorJob = null
        runCatching { mpvProcess?.destroyForcibly() }
        mpvProcess = null
        ipcEndpoint = null
        if (resetUi) {
            _state.update { it.copy(isActive = false, isPlaying = false) }
        }
    }

    override fun selectAudioStream(stream: EmbyMediaStream) {
        val audioOrder = (_state.value.resolvedPlayback?.mediaSource?.mediaStreams
            ?.filter { it.type == "Audio" }
            ?.indexOfFirst { it.index == stream.index } ?: 0) + 1
        sendMpvCommand("""{"command": ["set_property", "aid", $audioOrder]}""")
        _state.update {
            it.copy(
                resolvedPlayback = it.resolvedPlayback?.copy(selectedAudioStreamIndex = stream.index),
                audioCodecLabel = stream.codec?.uppercase() ?: it.audioCodecLabel
            )
        }
    }

    override fun selectSubtitleStream(stream: EmbyMediaStream?) {
        if (stream == null) {
            sendMpvCommand("""{"command": ["set_property", "sid", "no"]}""")
        } else {
            val subOrder = (_state.value.resolvedPlayback?.mediaSource?.mediaStreams
                ?.filter { it.type == "Subtitle" }
                ?.indexOfFirst { it.index == stream.index } ?: 0) + 1
            sendMpvCommand("""{"command": ["set_property", "sid", $subOrder]}""")
        }
        _state.update {
            it.copy(resolvedPlayback = it.resolvedPlayback?.copy(selectedSubtitleStreamIndex = stream?.index))
        }
    }

    override fun adjustAudioDelay(deltaMs: Long) {
        val nextDelay = _state.value.audioDelayMs + deltaMs
        _state.update { it.copy(audioDelayMs = nextDelay) }
        sendMpvCommand("""{"command": ["set_property", "audio-delay", ${nextDelay / 1000.0}]}""")
    }

    override fun adjustSubtitleDelay(deltaMs: Long) {
        val nextDelay = _state.value.subtitleDelayMs + deltaMs
        _state.update { it.copy(subtitleDelayMs = nextDelay) }
        sendMpvCommand("""{"command": ["set_property", "sub-delay", ${nextDelay / 1000.0}]}""")
    }

    override fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.5f)
        _state.update { it.copy(playbackSpeed = clamped) }
        sendMpvCommand("""{"command": ["set_property", "speed", $clamped]}""")
    }

    override fun applyAudioSettings(settings: AudioPassthroughSettings) {
        // Applied on next MPV launch via --audio-spdif
    }

    override fun refreshAudioCapabilities() {
        _detectedCapabilities.value = buildDesktopCapabilities()
    }
}
