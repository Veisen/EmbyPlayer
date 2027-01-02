package cz.sferaplay.system

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.StateFlow

enum class LocalAdbStatus {
    IDLE,
    CONNECTING,
    AWAITING_AUTHORIZATION,
    CONNECTED,
    ERROR
}

@Immutable
data class LocalAdbState(
    val isSupported: Boolean = false,
    val status: LocalAdbStatus = LocalAdbStatus.IDLE,
    val isBusy: Boolean = false,
    val host: String = "127.0.0.1",
    val port: Int = 5555,
    val lastMessage: String = ""
)

expect object LocalAdbControl {
    val state: StateFlow<LocalAdbState>

    fun testConnection(onDone: (Boolean, String) -> Unit = { _, _ -> })
    fun setStockLauncherEnabled(
        stockPackageName: String,
        enabled: Boolean,
        onDone: (Boolean, String) -> Unit = { _, _ -> }
    )
    fun setAssistantRole(
        targetPackageName: String,
        grantRecordAudio: Boolean = false,
        onDone: (Boolean, String) -> Unit = { _, _ -> }
    )
}
