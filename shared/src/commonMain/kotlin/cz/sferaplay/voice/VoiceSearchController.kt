package cz.sferaplay.voice

import kotlinx.coroutines.flow.StateFlow

class RecordedVoiceClip(
    val bytes: ByteArray,
    val mimeType: String = "audio/wav"
)

interface VoiceSearchController {
    val isSupported: Boolean
    val supportsDirectAudioRecording: Boolean
        get() = false
    val statusMessage: StateFlow<String?>?
        get() = null

    fun startVoiceSearch(
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    )

    fun startAudioRecording(
        onAudioReady: (RecordedVoiceClip) -> Unit,
        onError: (String) -> Unit
    ) {
        onError("Přímé nahrávání zvuku pro AI není na tomto zařízení dostupné.")
    }

    fun finishAudioRecordingIfActive() {}

    fun cancelVoiceSearch() {}
}

object UnsupportedVoiceSearchController : VoiceSearchController {
    override val isSupported: Boolean = false
    override fun startVoiceSearch(onResult: (String) -> Unit, onError: (String) -> Unit) {
        onError("Hlasové vyhledávání není na tomto zařízení dostupné.")
    }
}
