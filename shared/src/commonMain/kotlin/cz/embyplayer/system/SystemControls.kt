package cz.embyplayer.system

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class DisplayModeInfo(
    val outputName: String,
    val width: Int,
    val height: Int,
    val refreshRate: String,
    val isCurrent: Boolean = false
) {
    val label: String get() = "${width}×${height} @ ${refreshRate} Hz"
    val modeId: String get() = "$outputName|$width|$height|$refreshRate"
}

@Immutable
data class WifiNetworkInfo(
    val ssid: String,
    val signal: Int,
    val security: String,
    val isActive: Boolean = false,
    val isSaved: Boolean = false
)

@Immutable
data class AudioOutputInfo(
    val id: String,
    val name: String,
    val isDefault: Boolean = false
)

@Immutable
data class BluetoothDeviceInfo(
    val mac: String,
    val name: String,
    val isPaired: Boolean = false,
    val isConnected: Boolean = false
)

@Immutable
data class CecSettings(
    val osdName: String = "EmbyPlayer",
    val wakeTvOnStart: Boolean = true,
    val turnOffTvOnShutdown: Boolean = true,
    val wakeDisplayOnRemoteKey: Boolean = true,
    val forwardVolumeKeys: Boolean = false,
    val onTvStandbyAction: String = "SCREEN_OFF" // "NONE", "SCREEN_OFF", "SUSPEND"
)

@Immutable
data class SystemHealthInfo(
    val model: String = "",
    val hostname: String = "",
    val ipAddresses: String = "",
    val cpuTempCelsius: Float? = null,
    val throttlingWarning: String? = null,
    val memoryUsedMb: Long = 0L,
    val memoryTotalMb: Long = 0L,
    val diskFreeGb: Float = 0f,
    val diskTotalGb: Float = 0f,
    val timezone: String = "",
    val sshEnabled: Boolean = false,
    val cecEnabled: Boolean = false,
    val cecAvailable: Boolean = false,
    val suspendSupported: Boolean = false,
    val displayBackend: String = "",
    val audioVolumePercent: Int? = null
)

@Immutable
data class PendingDisplayRevert(
    val previousMode: DisplayModeInfo,
    val newMode: DisplayModeInfo,
    val remainingSeconds: Int
)

@Immutable
data class SystemControlsUiState(
    val isSupported: Boolean = false,
    val isLoading: Boolean = false,
    val statusMessage: String? = null,
    val isStatusError: Boolean = false,
    val displayModes: List<DisplayModeInfo> = emptyList(),
    val pendingDisplayRevert: PendingDisplayRevert? = null,
    val wifiNetworks: List<WifiNetworkInfo> = emptyList(),
    val wifiEnabled: Boolean = true,
    val audioOutputs: List<AudioOutputInfo> = emptyList(),
    val bluetoothEnabled: Boolean = false,
    val bluetoothScanning: Boolean = false,
    val bluetoothDevices: List<BluetoothDeviceInfo> = emptyList(),
    val cecSettings: CecSettings = CecSettings(),
    val health: SystemHealthInfo = SystemHealthInfo()
)

interface SystemControls {
    val isSupported: Boolean
    val state: StateFlow<SystemControlsUiState>

    fun refreshAll() {}
    fun refreshHealth() {}
    fun dismissStatus() {}

    // Display
    fun refreshDisplayModes() {}
    fun applyDisplayMode(mode: DisplayModeInfo) {}
    fun confirmDisplayMode() {}
    fun revertDisplayMode() {}

    // Wi-Fi
    fun refreshWifi(rescan: Boolean = true) {}
    fun setWifiEnabled(enabled: Boolean) {}
    fun connectWifi(ssid: String, password: String?) {}
    fun disconnectWifi() {}
    fun forgetWifi(ssid: String) {}

    // Audio
    fun refreshAudioOutputs() {}
    fun setDefaultAudioOutput(output: AudioOutputInfo) {}
    fun setSystemVolume(percent: Int) {}

    // Bluetooth
    fun refreshBluetooth() {}
    fun setBluetoothEnabled(enabled: Boolean) {}
    fun scanBluetooth() {}
    fun pairAndConnectBluetooth(mac: String) {}
    fun disconnectBluetooth(mac: String) {}
    fun removeBluetooth(mac: String) {}

    // HDMI-CEC & Services
    fun setSshEnabled(enabled: Boolean) {}
    fun setCecEnabled(enabled: Boolean) {}
    fun updateCecSettings(settings: CecSettings) {}
    fun sendCecWakeTv() {}
    fun sendCecStandbyTv() {}
    fun sendCecActiveSource() {}

    // System, Sleep & Power
    fun setTimezone(timezone: String) {}
    fun enterSleepMode(standbyTv: Boolean = false) {}
    fun wakeDisplay() {}
    fun suspendDevice() {}
    fun restartApp() {}
    fun rebootDevice() {}
    fun shutdownDevice(standbyTv: Boolean = true) {}

    // Backup / Restore (non-secret configuration)
    fun exportBackup(playbackSettingsJson: String? = null) {}
    fun importBackup(onRestoredPlaybackJson: (String) -> Unit = {}) {}
}

object UnsupportedSystemControls : SystemControls {
    override val isSupported: Boolean = false
    private val _state = MutableStateFlow(SystemControlsUiState(isSupported = false))
    override val state: StateFlow<SystemControlsUiState> = _state.asStateFlow()
}
