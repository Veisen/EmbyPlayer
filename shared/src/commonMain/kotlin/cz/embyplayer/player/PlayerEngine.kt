package cz.embyplayer.player

import cz.embyplayer.emby.ResolvedPlayback
import cz.embyplayer.model.AudioPassthroughSettings
import cz.embyplayer.model.DetectedAudioCapabilities
import cz.embyplayer.model.EmbyItem
import cz.embyplayer.model.EmbyMediaStream
import cz.embyplayer.model.PlaybackMethod
import cz.embyplayer.model.PlaybackSettings
import cz.embyplayer.model.ServerSession
import kotlinx.coroutines.flow.StateFlow

data class PlayerUiState(
    val isActive: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val bufferedPercentage: Int = 0,
    val durationMs: Long = 0L,
    val currentItem: EmbyItem? = null,
    val resolvedPlayback: ResolvedPlayback? = null,
    val playbackMethod: PlaybackMethod = PlaybackMethod.DIRECT_PLAY,
    val videoCodecLabel: String = "",
    val audioCodecLabel: String = "",
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val videoFrameRate: Float = 0f,
    val isHdrVideo: Boolean = false,
    val hdrFormatLabel: String = "",
    val displayModeLabel: String = "",
    val passthroughActive: Boolean = false,
    val passthroughInfoLabel: String = "",
    val audioDelayMs: Long = 0L,
    val subtitleDelayMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val errorMessage: String? = null,
    val isNetworkError: Boolean = false,
    val isExternalDesktopWindow: Boolean = false,
    val completedNaturally: Boolean = false,
    val decodeFallbackRequested: Boolean = false
)

interface PlayerController {
    val state: StateFlow<PlayerUiState>
    val detectedCapabilities: StateFlow<DetectedAudioCapabilities>

    fun play(
        resolved: ResolvedPlayback,
        session: ServerSession,
        audioSettings: AudioPassthroughSettings,
        playbackSettings: PlaybackSettings
    )

    fun togglePlayPause()
    fun pause()
    fun resume()
    fun seekTo(positionMs: Long)
    fun seekBy(deltaMs: Long)
    fun stop()

    fun selectAudioStream(stream: EmbyMediaStream)
    fun selectSubtitleStream(stream: EmbyMediaStream?)

    fun adjustAudioDelay(deltaMs: Long) {}
    fun adjustSubtitleDelay(deltaMs: Long) {}
    fun setPlaybackSpeed(speed: Float) {}

    fun applyAudioSettings(settings: AudioPassthroughSettings)
    fun refreshAudioCapabilities()

    fun canHardwareDecode(videoStream: EmbyMediaStream): Boolean = true
    fun recommendedTranscodeMaxHeight(videoStream: EmbyMediaStream): Int = 0
}
