package cz.klipper.embyplayer.voice

import kotlinx.coroutines.flow.StateFlow

interface VoiceSearchController {
    val isSupported: Boolean
    val statusMessage: StateFlow<String?>?
        get() = null

    fun startVoiceSearch(
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    )

    fun cancelVoiceSearch() {}
}

object UnsupportedVoiceSearchController : VoiceSearchController {
    override val isSupported: Boolean = false
    override fun startVoiceSearch(onResult: (String) -> Unit, onError: (String) -> Unit) {
        onError("Hlasové vyhledávání není na tomto zařízení dostupné.")
    }
}
