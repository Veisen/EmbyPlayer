package cz.sferaplay.system

import androidx.compose.runtime.Immutable
import cz.sferaplay.model.RemoteKeyMapping
import kotlinx.coroutines.flow.StateFlow

enum class InputDeviceType {
    REMOTE,
    GAMEPAD,
    KEYBOARD,
    MOUSE,
    OTHER
}

@Immutable
data class ConnectedInputDevice(
    val id: Int,
    val name: String,
    val descriptor: String,
    val vendorId: Int = 0,
    val productId: Int = 0,
    val isExternal: Boolean = true,
    val deviceType: InputDeviceType = InputDeviceType.OTHER
)

@Immutable
data class RemoteButtonPreset(
    val keyCode: Int,
    val label: String
)

@Immutable
data class CapturedRemoteKey(
    val keyCode: Int,
    val label: String,
    val capturedAtMs: Long,
    val deviceDescriptor: String? = null,
    val deviceName: String? = null
)

@Immutable
data class RemoteKeyMapperState(
    val isSupported: Boolean = false,
    val remappingEnabled: Boolean = true,
    val isAccessibilityEnabled: Boolean = false,
    val isAssistantRoleSupported: Boolean = false,
    val isDefaultAssistant: Boolean = false,
    val currentAssistantPackage: String = "",
    val currentAssistantLabel: String = "",
    val fallbackAssistantPackage: String = "",
    val fallbackAssistantLabel: String = "",
    val isCapturingKey: Boolean = false,
    val lastCapturedKey: CapturedRemoteKey? = null,
    val connectedDevices: List<ConnectedInputDevice> = emptyList()
)

expect object RemoteKeyMapper {
    val state: StateFlow<RemoteKeyMapperState>

    fun refreshStatus()
    fun refreshConnectedDevices()
    fun syncSettings(enabled: Boolean, mappings: List<RemoteKeyMapping>)
    fun findMapping(keyCode: Int, deviceDescriptor: String? = null): RemoteKeyMapping?
    fun startKeyCapture()
    fun stopKeyCapture()
    fun clearCapturedKey()
    fun requestAssistantRole(): Boolean
    fun openAssistantSettings(): Boolean
    fun presetButtons(): List<RemoteButtonPreset>
}
