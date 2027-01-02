package cz.sferaplay.system

import cz.sferaplay.model.RemoteActionKind
import cz.sferaplay.model.RemoteKeyMapping
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

actual object RemoteKeyMapper {
    private val _state = MutableStateFlow(RemoteKeyMapperState(isSupported = false))
    actual val state: StateFlow<RemoteKeyMapperState> = _state.asStateFlow()

    @Volatile
    private var remappingEnabledFlag: Boolean = true

    @Volatile
    private var activeMappings: List<RemoteKeyMapping> = emptyList()

    actual fun refreshStatus() = Unit

    actual fun refreshConnectedDevices() = Unit

    actual fun syncSettings(enabled: Boolean, mappings: List<RemoteKeyMapping>) {
        remappingEnabledFlag = enabled
        activeMappings = mappings.filter { it.enabled && it.actionId != RemoteActionKind.DEFAULT.id }
        _state.update { it.copy(remappingEnabled = enabled) }
    }

    actual fun findMapping(keyCode: Int, deviceDescriptor: String?): RemoteKeyMapping? {
        if (!remappingEnabledFlag) return null
        val list = activeMappings
        if (!deviceDescriptor.isNullOrBlank()) {
            list.firstOrNull {
                it.keyCode == keyCode && it.deviceDescriptor == deviceDescriptor
            }?.let { return it }
        }
        return list.firstOrNull {
            it.keyCode == keyCode && it.deviceDescriptor.isNullOrBlank()
        }
    }

    actual fun startKeyCapture() {
        _state.update { it.copy(isCapturingKey = true, lastCapturedKey = null) }
    }

    actual fun stopKeyCapture() {
        _state.update { it.copy(isCapturingKey = false) }
    }

    actual fun clearCapturedKey() {
        _state.update { it.copy(lastCapturedKey = null) }
    }

    actual fun requestAssistantRole(): Boolean = false

    actual fun openAssistantSettings(): Boolean = false

    actual fun presetButtons(): List<RemoteButtonPreset> = emptyList()
}
