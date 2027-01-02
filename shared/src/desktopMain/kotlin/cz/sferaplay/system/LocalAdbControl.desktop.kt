package cz.sferaplay.system

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

actual object LocalAdbControl {
    private val _state = MutableStateFlow(LocalAdbState(isSupported = false))
    actual val state: StateFlow<LocalAdbState> = _state.asStateFlow()

    actual fun testConnection(onDone: (Boolean, String) -> Unit) {
        onDone(false, "Unsupported on desktop")
    }

    actual fun setStockLauncherEnabled(
        stockPackageName: String,
        enabled: Boolean,
        onDone: (Boolean, String) -> Unit
    ) {
        onDone(false, "Unsupported on desktop")
    }

    actual fun setAssistantRole(
        targetPackageName: String,
        grantRecordAudio: Boolean,
        onDone: (Boolean, String) -> Unit
    ) {
        onDone(false, "Unsupported on desktop")
    }
}
