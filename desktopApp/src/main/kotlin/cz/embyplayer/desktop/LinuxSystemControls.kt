package cz.embyplayer.desktop

import cz.embyplayer.i18n.AppStringsRegistry
import cz.embyplayer.system.AudioOutputInfo
import cz.embyplayer.system.BluetoothDeviceInfo
import cz.embyplayer.system.CecSettings
import cz.embyplayer.system.DisplayModeInfo
import cz.embyplayer.system.PendingDisplayRevert
import cz.embyplayer.system.SystemControls
import cz.embyplayer.system.SystemControlsUiState
import cz.embyplayer.system.SystemHealthInfo
import cz.embyplayer.system.WifiNetworkInfo
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Linux / Raspberry Pi kiosk system controls backed by standard CLI utilities:
 * - Display: `wlr-randr` (Wayland/cage) with fallback to `xrandr` (X11)
 * - Wi-Fi: `nmcli` (NetworkManager)
 * - Audio: `wpctl` (PipeWire/WirePlumber) with fallback to `pactl`
 * - Bluetooth: `bluetoothctl` (BlueZ)
 * - System/Services: `/proc`, `/sys`, `vcgencmd`, `systemctl`, `timedatectl`
 */
class LinuxSystemControls : SystemControls {

    override val isSupported: Boolean =
        System.getProperty("os.name").orEmpty().lowercase().contains("linux")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(SystemControlsUiState(isSupported = isSupported))
    override val state: StateFlow<SystemControlsUiState> = _state.asStateFlow()

    private var revertTimerJob: Job? = null

    override fun dismissStatus() {
        _state.update { it.copy(statusMessage = null, isStatusError = false) }
    }

    override fun refreshHealth() {
        if (!isSupported) return
        scope.launch {
            val cecSettings = loadCecSettingsInternal()
            val health = loadHealthInternal(_state.value.health.audioVolumePercent)
            _state.update {
                it.copy(
                    cecSettings = cecSettings,
                    health = health.copy(displayBackend = it.health.displayBackend)
                )
            }
        }
    }

    override fun refreshAll() {
        if (!isSupported) return
        scope.launch {
            _state.update { it.copy(isLoading = true) }
            val modes = loadDisplayModesInternal()
            val (wifiOn, nets) = loadWifiInternal(rescan = false)
            val (audioList, volume) = loadAudioOutputsInternal()
            val (btOn, btDevices) = loadBluetoothInternal()
            val cecSettings = loadCecSettingsInternal()
            val health = loadHealthInternal(volume)
            _state.update {
                it.copy(
                    isLoading = false,
                    displayModes = modes.modes,
                    wifiEnabled = wifiOn,
                    wifiNetworks = nets,
                    audioOutputs = audioList,
                    bluetoothEnabled = btOn,
                    bluetoothDevices = btDevices,
                    cecSettings = cecSettings,
                    health = health.copy(displayBackend = modes.backend)
                )
            }
        }
    }

    // --- Display ---
    override fun refreshDisplayModes() {
        if (!isSupported) return
        scope.launch {
            _state.update { it.copy(isLoading = true) }
            val result = loadDisplayModesInternal()
            _state.update {
                it.copy(
                    isLoading = false,
                    displayModes = result.modes,
                    health = it.health.copy(displayBackend = result.backend)
                )
            }
        }
    }

    override fun applyDisplayMode(mode: DisplayModeInfo) {
        if (!isSupported) return
        val previous = _state.value.displayModes.firstOrNull { it.isCurrent }
        scope.launch {
            val ok = applyModeCommand(mode)
            if (!ok) {
                setStatus(AppStringsRegistry.current.systemControls.linuxResFailed(mode.label), isError = true)
                return@launch
            }
            val updated = loadDisplayModesInternal()
            _state.update {
                it.copy(
                    displayModes = updated.modes,
                    statusMessage = AppStringsRegistry.current.systemControls.linuxResChanged(mode.label),
                    isStatusError = false
                )
            }
            if (previous != null && previous.modeId != mode.modeId) {
                startDisplayRevertCountdown(previous = previous, newMode = mode)
            }
        }
    }

    override fun confirmDisplayMode() {
        revertTimerJob?.cancel()
        revertTimerJob = null
        _state.update {
            it.copy(
                pendingDisplayRevert = null,
                statusMessage = AppStringsRegistry.current.systemControls.linuxResConfirmed,
                isStatusError = false
            )
        }
    }

    override fun revertDisplayMode() {
        val pending = _state.value.pendingDisplayRevert ?: return
        revertTimerJob?.cancel()
        revertTimerJob = null
        scope.launch {
            applyModeCommand(pending.previousMode)
            val updated = loadDisplayModesInternal()
            _state.update {
                it.copy(
                    pendingDisplayRevert = null,
                    displayModes = updated.modes,
                    statusMessage = AppStringsRegistry.current.systemControls.linuxResReverted(pending.previousMode.label),
                    isStatusError = false
                )
            }
        }
    }

    private fun startDisplayRevertCountdown(previous: DisplayModeInfo, newMode: DisplayModeInfo) {
        revertTimerJob?.cancel()
        revertTimerJob = scope.launch {
            for (sec in 15 downTo 1) {
                _state.update {
                    it.copy(pendingDisplayRevert = PendingDisplayRevert(previous, newMode, sec))
                }
                delay(1_000L)
            }
            revertDisplayMode()
        }
    }

    private data class DisplayLoadResult(val backend: String, val modes: List<DisplayModeInfo>)

    private suspend fun loadDisplayModesInternal(): DisplayLoadResult {
        if (hasCommand("wlr-randr")) {
            val res = runCmd("wlr-randr")
            if (res.exitCode == 0 && res.output.isNotBlank()) {
                val parsed = parseWlrRandr(res.output)
                if (parsed.isNotEmpty()) {
                    return DisplayLoadResult("Wayland (wlr-randr)", parsed)
                }
            }
        }
        if (hasCommand("xrandr")) {
            val res = runCmd("xrandr", "--query")
            if (res.exitCode == 0 && res.output.isNotBlank()) {
                val parsed = parseXrandr(res.output)
                if (parsed.isNotEmpty()) {
                    return DisplayLoadResult("X11 (xrandr)", parsed)
                }
            }
        }
        return DisplayLoadResult(AppStringsRegistry.current.systemControls.linuxUnavailable, emptyList())
    }

    private suspend fun applyModeCommand(mode: DisplayModeInfo): Boolean {
        val backend = _state.value.health.displayBackend
        return if (backend.startsWith("Wayland") || (hasCommand("wlr-randr") && !backend.startsWith("X11"))) {
            val modeSpec = "${mode.width}x${mode.height}@${mode.refreshRate}Hz"
            runCmd("wlr-randr", "--output", mode.outputName, "--mode", modeSpec).exitCode == 0 ||
                runCmd("wlr-randr", "--output", mode.outputName, "--mode", "${mode.width}x${mode.height}").exitCode == 0
        } else if (hasCommand("xrandr")) {
            runCmd("xrandr", "--output", mode.outputName, "--mode", "${mode.width}x${mode.height}", "--rate", mode.refreshRate).exitCode == 0 ||
                runCmd("xrandr", "--output", mode.outputName, "--mode", "${mode.width}x${mode.height}").exitCode == 0
        } else {
            false
        }
    }

    private fun parseWlrRandr(text: String): List<DisplayModeInfo> {
        val modes = mutableListOf<DisplayModeInfo>()
        var currentOutput = ""
        var inModes = false
        val modeRegex = Regex("""(\d+)x(\d+)\s+px,\s+([0-9.]+)\s+Hz(.*)""")
        text.lineSequence().forEach { raw ->
            val line = raw.trimEnd()
            if (line.isNotEmpty() && !line.startsWith(" ") && !line.startsWith("\t")) {
                currentOutput = line.substringBefore(" ").trim()
                inModes = false
            } else if (line.trim() == "Modes:") {
                inModes = true
            } else if (inModes && currentOutput.isNotEmpty()) {
                val m = modeRegex.find(line)
                if (m != null) {
                    val w = m.groupValues[1].toIntOrNull() ?: return@forEach
                    val h = m.groupValues[2].toIntOrNull() ?: return@forEach
                    val hzRaw = m.groupValues[3].toFloatOrNull() ?: return@forEach
                    val hz = formatHz(hzRaw)
                    val isCurrent = m.groupValues[4].contains("current", ignoreCase = true)
                    modes += DisplayModeInfo(currentOutput, w, h, hz, isCurrent)
                }
            }
        }
        return modes
            .distinctBy { "${it.outputName}|${it.width}x${it.height}|${it.refreshRate}" }
            .sortedWith(compareByDescending<DisplayModeInfo> { it.width * it.height }.thenByDescending { it.refreshRate.toFloatOrNull() ?: 0f })
    }

    private fun parseXrandr(text: String): List<DisplayModeInfo> {
        val modes = mutableListOf<DisplayModeInfo>()
        var currentOutput = ""
        val modeRegex = Regex("""^\s+(\d+)x(\d+)\s+(.+)$""")
        val rateRegex = Regex("""([0-9.]+)(\*?)(\+?)""")
        text.lineSequence().forEach { line ->
            if (line.contains(" connected")) {
                currentOutput = line.substringBefore(" ").trim()
            } else if (line.contains(" disconnected")) {
                currentOutput = ""
            } else if (currentOutput.isNotEmpty()) {
                val m = modeRegex.find(line) ?: return@forEach
                val w = m.groupValues[1].toIntOrNull() ?: return@forEach
                val h = m.groupValues[2].toIntOrNull() ?: return@forEach
                rateRegex.findAll(m.groupValues[3]).forEach { rm ->
                    val hzRaw = rm.groupValues[1].toFloatOrNull() ?: return@forEach
                    modes += DisplayModeInfo(
                        outputName = currentOutput,
                        width = w,
                        height = h,
                        refreshRate = formatHz(hzRaw),
                        isCurrent = rm.groupValues[2] == "*"
                    )
                }
            }
        }
        return modes
            .distinctBy { "${it.outputName}|${it.width}x${it.height}|${it.refreshRate}" }
            .sortedWith(compareByDescending<DisplayModeInfo> { it.width * it.height }.thenByDescending { it.refreshRate.toFloatOrNull() ?: 0f })
    }

    private fun formatHz(hz: Float): String {
        val rounded = kotlin.math.round(hz * 100f) / 100f
        return if (rounded % 1f == 0f) rounded.toInt().toString() else rounded.toString()
    }

    // --- Wi-Fi (nmcli) ---
    override fun refreshWifi(rescan: Boolean) {
        if (!isSupported) return
        scope.launch {
            _state.update { it.copy(isLoading = true) }
            val (enabled, nets) = loadWifiInternal(rescan = rescan)
            _state.update { it.copy(isLoading = false, wifiEnabled = enabled, wifiNetworks = nets) }
        }
    }

    override fun setWifiEnabled(enabled: Boolean) {
        if (!isSupported) return
        scope.launch {
            val res = runCmd("nmcli", "radio", "wifi", if (enabled) "on" else "off")
            if (res.exitCode != 0) {
                setStatus(AppStringsRegistry.current.systemControls.linuxWifiToggleFailed(res.output), isError = true)
            } else {
                delay(800L)
                val (on, nets) = loadWifiInternal(rescan = enabled)
                _state.update {
                    it.copy(
                        wifiEnabled = on,
                        wifiNetworks = nets,
                        statusMessage = if (enabled) AppStringsRegistry.current.systemControls.linuxWifiEnabled else AppStringsRegistry.current.systemControls.linuxWifiDisabled,
                        isStatusError = false
                    )
                }
            }
        }
    }

    override fun connectWifi(ssid: String, password: String?) {
        if (!isSupported) return
        scope.launch {
            _state.update { it.copy(isLoading = true, statusMessage = AppStringsRegistry.current.systemControls.linuxWifiConnecting(ssid), isStatusError = false) }
            val res = if (!password.isNullOrBlank()) {
                runCmd("nmcli", "device", "wifi", "connect", ssid, "password", password, timeoutSec = 25)
            } else {
                val saved = runCmd("nmcli", "connection", "up", ssid, timeoutSec = 20)
                if (saved.exitCode == 0) saved else runCmd("nmcli", "device", "wifi", "connect", ssid, timeoutSec = 25)
            }
            val (on, nets) = loadWifiInternal(rescan = false)
            val health = loadHealthInternal(_state.value.health.audioVolumePercent)
            _state.update {
                it.copy(
                    isLoading = false,
                    wifiEnabled = on,
                    wifiNetworks = nets,
                    health = health.copy(displayBackend = it.health.displayBackend),
                    statusMessage = if (res.exitCode == 0) AppStringsRegistry.current.systemControls.linuxWifiConnected(ssid) else AppStringsRegistry.current.systemControls.linuxWifiConnectFailed(res.output.take(180)),
                    isStatusError = res.exitCode != 0
                )
            }
        }
    }

    override fun disconnectWifi() {
        if (!isSupported) return
        scope.launch {
            val activeDev = runCmd("nmcli", "-t", "-f", "DEVICE,TYPE,STATE", "device")
                .output.lineSequence()
                .firstOrNull { it.contains(":wifi:connected") }
                ?.substringBefore(":")
            if (activeDev != null) {
                runCmd("nmcli", "device", "disconnect", activeDev)
            }
            val (on, nets) = loadWifiInternal(rescan = false)
            _state.update { it.copy(wifiEnabled = on, wifiNetworks = nets, statusMessage = AppStringsRegistry.current.systemControls.linuxWifiDisconnected, isStatusError = false) }
        }
    }

    override fun forgetWifi(ssid: String) {
        if (!isSupported) return
        scope.launch {
            runCmd("nmcli", "connection", "delete", ssid)
            val (on, nets) = loadWifiInternal(rescan = false)
            _state.update { it.copy(wifiEnabled = on, wifiNetworks = nets, statusMessage = AppStringsRegistry.current.systemControls.linuxWifiForgotten(ssid), isStatusError = false) }
        }
    }

    private suspend fun loadWifiInternal(rescan: Boolean): Pair<Boolean, List<WifiNetworkInfo>> {
        if (!hasCommand("nmcli")) return false to emptyList()
        val radio = runCmd("nmcli", "radio", "wifi").output.trim().lowercase()
        val enabled = radio == "enabled"
        if (!enabled) return false to emptyList()

        val savedNames = runCmd("nmcli", "-t", "-f", "NAME,TYPE", "connection", "show")
            .output.lineSequence()
            .filter { it.endsWith(":802-11-wireless") || it.endsWith(":wifi") }
            .map { it.substringBefore(":") }
            .toSet()

        val res = runCmd(
            "nmcli", "-t", "-f", "IN-USE,SSID,SIGNAL,SECURITY", "device", "wifi", "list",
            "--rescan", if (rescan) "yes" else "no",
            timeoutSec = 15
        )
        if (res.exitCode != 0) return true to emptyList()

        val bestBySsid = linkedMapOf<String, WifiNetworkInfo>()
        res.output.lineSequence().forEach { line ->
            val parts = splitNmcliLine(line)
            if (parts.size < 4) return@forEach
            val ssid = parts[1].trim()
            if (ssid.isBlank()) return@forEach
            val active = parts[0].trim() == "*"
            val signal = parts[2].trim().toIntOrNull() ?: 0
            val security = parts[3].trim().ifBlank { AppStringsRegistry.current.systemControls.openSecurity }
            val info = WifiNetworkInfo(
                ssid = ssid,
                signal = signal,
                security = security,
                isActive = active,
                isSaved = ssid in savedNames
            )
            val existing = bestBySsid[ssid]
            if (existing == null || (info.isActive && !existing.isActive) || info.signal > existing.signal) {
                bestBySsid[ssid] = info
            }
        }
        val sorted = bestBySsid.values.sortedWith(
            compareByDescending<WifiNetworkInfo> { it.isActive }
                .thenByDescending { it.isSaved }
                .thenByDescending { it.signal }
        )
        return true to sorted
    }

    private fun splitNmcliLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var escape = false
        for (ch in line) {
            when {
                escape -> {
                    cur.append(ch)
                    escape = false
                }
                ch == '\\' -> escape = true
                ch == ':' -> {
                    out += cur.toString()
                    cur.clear()
                }
                else -> cur.append(ch)
            }
        }
        out += cur.toString()
        return out
    }

    // --- Audio (wpctl / pactl) ---
    override fun refreshAudioOutputs() {
        if (!isSupported) return
        scope.launch {
            val (outputs, vol) = loadAudioOutputsInternal()
            _state.update {
                it.copy(
                    audioOutputs = outputs,
                    health = it.health.copy(audioVolumePercent = vol)
                )
            }
        }
    }

    override fun setDefaultAudioOutput(output: AudioOutputInfo) {
        if (!isSupported) return
        scope.launch {
            val ok = if (hasCommand("wpctl") && output.id.all(Char::isDigit)) {
                runCmd("wpctl", "set-default", output.id).exitCode == 0
            } else if (hasCommand("pactl")) {
                runCmd("pactl", "set-default-sink", output.id).exitCode == 0
            } else {
                false
            }
            val (outputs, vol) = loadAudioOutputsInternal()
            _state.update {
                it.copy(
                    audioOutputs = outputs,
                    health = it.health.copy(audioVolumePercent = vol),
                    statusMessage = if (ok) AppStringsRegistry.current.systemControls.linuxAudioChanged(output.name) else AppStringsRegistry.current.systemControls.linuxAudioFailed,
                    isStatusError = !ok
                )
            }
        }
    }

    override fun setSystemVolume(percent: Int) {
        if (!isSupported) return
        val clamped = percent.coerceIn(0, 100)
        scope.launch {
            val ok = when {
                hasCommand("wpctl") -> runCmd("wpctl", "set-volume", "@DEFAULT_AUDIO_SINK@", "${clamped}%").exitCode == 0
                hasCommand("pactl") -> runCmd("pactl", "set-sink-volume", "@DEFAULT_SINK@", "${clamped}%").exitCode == 0
                else -> false
            }
            if (ok) {
                _state.update { it.copy(health = it.health.copy(audioVolumePercent = clamped)) }
            }
        }
    }

    private suspend fun loadAudioOutputsInternal(): Pair<List<AudioOutputInfo>, Int?> {
        if (hasCommand("wpctl")) {
            val status = runCmd("wpctl", "status")
            if (status.exitCode == 0) {
                val sinks = mutableListOf<AudioOutputInfo>()
                var inSinks = false
                val sinkRegex = Regex("""^\s*│?\s*(\*?)\s*(\d+)\.\s+(.+?)(\s+\[vol:.*\])?$""")
                status.output.lineSequence().forEach { line ->
                    if (line.contains("Sinks:")) {
                        inSinks = true
                        return@forEach
                    }
                    if (inSinks && (line.contains("Sources:") || line.contains("Filters:") || line.contains("Streams:") || line.contains("Video"))) {
                        inSinks = false
                    }
                    if (inSinks) {
                        val m = sinkRegex.find(line)
                        if (m != null) {
                            sinks += AudioOutputInfo(
                                id = m.groupValues[2],
                                name = m.groupValues[3].trim(),
                                isDefault = m.groupValues[1] == "*"
                            )
                        }
                    }
                }
                val volText = runCmd("wpctl", "get-volume", "@DEFAULT_AUDIO_SINK@").output
                val vol = Regex("""([0-9.]+)""").find(volText)?.groupValues?.get(1)?.toFloatOrNull()
                    ?.let { (it * 100f).toInt().coerceIn(0, 150) }
                if (sinks.isNotEmpty()) return sinks to vol
            }
        }
        if (hasCommand("pactl")) {
            val defaultSink = runCmd("pactl", "get-default-sink").output.trim()
            val raw = runCmd("pactl", "list", "short", "sinks").output
            val sinks = raw.lineSequence()
                .mapNotNull { line ->
                    val cols = line.split('\t')
                    if (cols.size >= 2) {
                        AudioOutputInfo(
                            id = cols[1],
                            name = cols[1],
                            isDefault = cols[1] == defaultSink
                        )
                    } else null
                }
                .toList()
            val volRaw = runCmd("pactl", "get-sink-volume", "@DEFAULT_SINK@").output
            val vol = Regex("""(\d+)%""").find(volRaw)?.groupValues?.get(1)?.toIntOrNull()
            return sinks to vol
        }
        return emptyList<AudioOutputInfo>() to null
    }

    // --- Bluetooth (bluetoothctl) ---
    override fun refreshBluetooth() {
        if (!isSupported) return
        scope.launch {
            val (on, devices) = loadBluetoothInternal()
            _state.update { it.copy(bluetoothEnabled = on, bluetoothDevices = devices) }
        }
    }

    override fun setBluetoothEnabled(enabled: Boolean) {
        if (!isSupported) return
        scope.launch {
            runCmd("bluetoothctl", "power", if (enabled) "on" else "off")
            delay(500L)
            val (on, devices) = loadBluetoothInternal()
            _state.update {
                it.copy(
                    bluetoothEnabled = on,
                    bluetoothDevices = devices,
                    statusMessage = if (enabled) AppStringsRegistry.current.systemControls.linuxBtEnabled else AppStringsRegistry.current.systemControls.linuxBtDisabled,
                    isStatusError = false
                )
            }
        }
    }

    override fun scanBluetooth() {
        if (!isSupported) return
        scope.launch {
            _state.update { it.copy(bluetoothScanning = true, statusMessage = AppStringsRegistry.current.systemControls.linuxBtScanning, isStatusError = false) }
            runCmd("bluetoothctl", "--timeout", "6", "scan", "on", timeoutSec = 10)
            val (on, devices) = loadBluetoothInternal()
            _state.update { it.copy(bluetoothScanning = false, bluetoothEnabled = on, bluetoothDevices = devices, statusMessage = null) }
        }
    }

    override fun pairAndConnectBluetooth(mac: String) {
        if (!isSupported) return
        scope.launch {
            _state.update { it.copy(isLoading = true, statusMessage = AppStringsRegistry.current.systemControls.linuxBtPairing(mac), isStatusError = false) }
            runCmd("bluetoothctl", "pair", mac, timeoutSec = 15)
            runCmd("bluetoothctl", "trust", mac, timeoutSec = 8)
            val conn = runCmd("bluetoothctl", "connect", mac, timeoutSec = 15)
            val (on, devices) = loadBluetoothInternal()
            _state.update {
                it.copy(
                    isLoading = false,
                    bluetoothEnabled = on,
                    bluetoothDevices = devices,
                    statusMessage = if (conn.exitCode == 0) AppStringsRegistry.current.systemControls.linuxBtConnected else AppStringsRegistry.current.systemControls.linuxBtConnectFailed(conn.output.take(120)),
                    isStatusError = conn.exitCode != 0
                )
            }
        }
    }

    override fun disconnectBluetooth(mac: String) {
        if (!isSupported) return
        scope.launch {
            runCmd("bluetoothctl", "disconnect", mac)
            val (on, devices) = loadBluetoothInternal()
            _state.update { it.copy(bluetoothEnabled = on, bluetoothDevices = devices, statusMessage = AppStringsRegistry.current.systemControls.linuxBtDisconnected, isStatusError = false) }
        }
    }

    override fun removeBluetooth(mac: String) {
        if (!isSupported) return
        scope.launch {
            runCmd("bluetoothctl", "remove", mac)
            val (on, devices) = loadBluetoothInternal()
            _state.update { it.copy(bluetoothEnabled = on, bluetoothDevices = devices, statusMessage = AppStringsRegistry.current.systemControls.linuxBtRemoved, isStatusError = false) }
        }
    }

    private suspend fun loadBluetoothInternal(): Pair<Boolean, List<BluetoothDeviceInfo>> {
        if (!hasCommand("bluetoothctl")) return false to emptyList()
        val show = runCmd("bluetoothctl", "show").output
        val powered = show.contains("Powered: yes", ignoreCase = true)
        if (!powered) return false to emptyList()

        val pairedMacs = runCmd("bluetoothctl", "devices", "Paired").output
            .lineSequence()
            .mapNotNull { Regex("""Device\s+([0-9A-Fa-f:]{17})\s+""").find(it)?.groupValues?.get(1) }
            .toSet()
        val connectedMacs = runCmd("bluetoothctl", "devices", "Connected").output
            .lineSequence()
            .mapNotNull { Regex("""Device\s+([0-9A-Fa-f:]{17})\s+""").find(it)?.groupValues?.get(1) }
            .toSet()

        val devices = runCmd("bluetoothctl", "devices").output
            .lineSequence()
            .mapNotNull { line ->
                val m = Regex("""Device\s+([0-9A-Fa-f:]{17})\s+(.+)""").find(line) ?: return@mapNotNull null
                val mac = m.groupValues[1]
                BluetoothDeviceInfo(
                    mac = mac,
                    name = m.groupValues[2].trim(),
                    isPaired = mac in pairedMacs,
                    isConnected = mac in connectedMacs
                )
            }
            .distinctBy { it.mac }
            .sortedWith(compareByDescending<BluetoothDeviceInfo> { it.isConnected }.thenByDescending { it.isPaired }.thenBy { it.name })
            .toList()
        return true to devices
    }

    // --- System services & health ---
    override fun setSshEnabled(enabled: Boolean) {
        if (!isSupported) return
        scope.launch {
            val action = if (enabled) "enable" else "disable"
            val svc = if (runCmd("systemctl", "list-unit-files", "ssh.service").output.contains("ssh.service")) "ssh" else "sshd"
            val res = runCmd("sudo", "-n", "systemctl", action, "--now", svc)
            val health = loadHealthInternal(_state.value.health.audioVolumePercent)
            _state.update {
                it.copy(
                    health = health.copy(displayBackend = it.health.displayBackend),
                    statusMessage = if (res.exitCode == 0) {
                        if (enabled) AppStringsRegistry.current.systemControls.linuxSshEnabled else AppStringsRegistry.current.systemControls.linuxSshDisabled
                    } else {
                        AppStringsRegistry.current.systemControls.linuxSshFailed(res.output.take(120))
                    },
                    isStatusError = res.exitCode != 0
                )
            }
        }
    }

    override fun setCecEnabled(enabled: Boolean) {
        if (!isSupported) return
        scope.launch {
            val action = if (enabled) "enable" else "disable"
            val res = runCmd("sudo", "-n", "systemctl", action, "--now", "embyplayer-cec.service")
            val health = loadHealthInternal(_state.value.health.audioVolumePercent)
            _state.update {
                it.copy(
                    health = health.copy(displayBackend = it.health.displayBackend),
                    statusMessage = if (res.exitCode == 0) {
                        if (enabled) AppStringsRegistry.current.systemControls.linuxCecEnabled else AppStringsRegistry.current.systemControls.linuxCecDisabled
                    } else {
                        AppStringsRegistry.current.systemControls.linuxCecUnavailable
                    },
                    isStatusError = res.exitCode != 0
                )
            }
        }
    }

    override fun setTimezone(timezone: String) {
        if (!isSupported || timezone.isBlank()) return
        scope.launch {
            val res = runCmd("sudo", "-n", "timedatectl", "set-timezone", timezone.trim())
            val health = loadHealthInternal(_state.value.health.audioVolumePercent)
            _state.update {
                it.copy(
                    health = health.copy(displayBackend = it.health.displayBackend),
                    statusMessage = if (res.exitCode == 0) AppStringsRegistry.current.systemControls.linuxTzSet(timezone) else AppStringsRegistry.current.systemControls.linuxTzFailed(res.output.take(120)),
                    isStatusError = res.exitCode != 0
                )
            }
        }
    }

    private val cecConfigFile: File
        get() = File(System.getProperty("user.home"), ".config/embyplayer/cec.conf")

    private val asleepMarkerFile = File("/tmp/embyplayer-display-asleep")

    private fun loadCecSettingsInternal(): CecSettings {
        val file = cecConfigFile.takeIf { it.exists() }
            ?: File("/etc/embyplayer/cec.conf").takeIf { it.exists() }
            ?: return CecSettings()
        val map = mutableMapOf<String, String>()
        runCatching {
            file.forEachLine { raw ->
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#") || !line.contains("=")) return@forEachLine
                val (k, v) = line.split("=", limit = 2)
                map[k.trim().lowercase()] = v.trim().trim('"', '\'')
            }
        }
        fun boolOf(key: String, default: Boolean): Boolean {
            val v = map[key]?.lowercase() ?: return default
            return v == "1" || v == "true" || v == "yes" || v == "on"
        }
        val action = map["on_tv_standby_action"]?.uppercase()?.takeIf {
            it == "NONE" || it == "SCREEN_OFF" || it == "SUSPEND"
        } ?: "SCREEN_OFF"
        return CecSettings(
            osdName = map["osd_name"]?.take(13)?.ifBlank { "EmbyPlayer" } ?: "EmbyPlayer",
            wakeTvOnStart = boolOf("wake_tv_on_start", true),
            turnOffTvOnShutdown = boolOf("turn_off_tv_on_shutdown", true),
            wakeDisplayOnRemoteKey = boolOf("wake_display_on_remote_key", true),
            forwardVolumeKeys = boolOf("forward_volume_keys", false),
            onTvStandbyAction = action
        )
    }

    override fun updateCecSettings(settings: CecSettings) {
        if (!isSupported) return
        scope.launch {
            val cleanName = settings.osdName.trim().take(13).ifBlank { "EmbyPlayer" }
            val normalized = settings.copy(osdName = cleanName)
            val saved = runCatching {
                cecConfigFile.parentFile?.mkdirs()
                cecConfigFile.writeText(
                    buildString {
                        appendLine("osd_name=$cleanName")
                        appendLine("wake_tv_on_start=${if (normalized.wakeTvOnStart) 1 else 0}")
                        appendLine("turn_off_tv_on_shutdown=${if (normalized.turnOffTvOnShutdown) 1 else 0}")
                        appendLine("wake_display_on_remote_key=${if (normalized.wakeDisplayOnRemoteKey) 1 else 0}")
                        appendLine("forward_volume_keys=${if (normalized.forwardVolumeKeys) 1 else 0}")
                        appendLine("on_tv_standby_action=${normalized.onTvStandbyAction}")
                    }
                )
            }
            if (saved.isFailure) {
                setStatus(AppStringsRegistry.current.systemControls.linuxCecSaveFailed(saved.exceptionOrNull()?.message.orEmpty()), isError = true)
                return@launch
            }
            _state.update { it.copy(cecSettings = normalized) }
            val cecActive = _state.value.health.cecEnabled
            if (cecActive) {
                val res = runCmd("sudo", "-n", "systemctl", "restart", "embyplayer-cec.service")
                setStatus(
                    if (res.exitCode == 0) AppStringsRegistry.current.systemControls.linuxCecSavedRestarted
                    else AppStringsRegistry.current.systemControls.linuxCecSavedNoSudo,
                    isError = false
                )
            } else {
                setStatus(AppStringsRegistry.current.systemControls.linuxCecSaved, isError = false)
            }
        }
    }

    private suspend fun sendCecClientCommand(command: String): CmdResult = withContext(Dispatchers.IO) {
        if (!hasCommand("cec-client")) {
            return@withContext CmdResult(-1, AppStringsRegistry.current.systemControls.linuxCecNoClient)
        }
        try {
            val proc = ProcessBuilder("cec-client", "-s", "-d", "1")
                .redirectErrorStream(true)
                .start()
            proc.outputStream.bufferedWriter().use { w ->
                w.write(command)
                w.newLine()
                w.flush()
            }
            val out = proc.inputStream.bufferedReader().readText()
            val finished = proc.waitFor(6, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                CmdResult(-1, "Timeout")
            } else {
                CmdResult(proc.exitValue(), out)
            }
        } catch (err: Throwable) {
            CmdResult(-1, err.message ?: err.toString())
        }
    }

    override fun sendCecWakeTv() {
        if (!isSupported) return
        scope.launch {
            val r1 = sendCecClientCommand("on 0")
            sendCecClientCommand("as")
            setStatus(
                if (r1.exitCode == 0) AppStringsRegistry.current.systemControls.linuxCecWakeSent
                else AppStringsRegistry.current.systemControls.linuxCecWakeFailed(r1.output.take(100)),
                isError = r1.exitCode != 0
            )
        }
    }

    override fun sendCecStandbyTv() {
        if (!isSupported) return
        scope.launch {
            val res = sendCecClientCommand("standby 0")
            setStatus(
                if (res.exitCode == 0) AppStringsRegistry.current.systemControls.linuxCecStandbySent
                else AppStringsRegistry.current.systemControls.linuxCecStandbyFailed(res.output.take(100)),
                isError = res.exitCode != 0
            )
        }
    }

    override fun sendCecActiveSource() {
        if (!isSupported) return
        scope.launch {
            val res = sendCecClientCommand("as")
            setStatus(
                if (res.exitCode == 0) AppStringsRegistry.current.systemControls.linuxCecSourceSent
                else AppStringsRegistry.current.systemControls.linuxCecSourceFailed(res.output.take(100)),
                isError = res.exitCode != 0
            )
        }
    }

    private suspend fun setDisplayPowerInternal(on: Boolean): Boolean {
        var applied = false
        if (hasCommand("wlr-randr")) {
            val flag = if (on) "--on" else "--off"
            val outputs = _state.value.displayModes.map { it.outputName }.distinct().ifEmpty {
                val raw = runCmd("wlr-randr").output
                raw.lines()
                    .filter { it.isNotBlank() && !it.first().isWhitespace() }
                    .map { it.trim().substringBefore(' ') }
                    .distinct()
            }
            for (output in outputs) {
                val res = runCmd("wlr-randr", "--output", output, flag)
                if (res.exitCode == 0) applied = true
            }
        }
        if (!applied && hasCommand("xset")) {
            val res = runCmd("xset", "dpms", "force", if (on) "on" else "off")
            if (res.exitCode == 0) applied = true
        }
        if (!applied && hasCommand("vcgencmd")) {
            val res = runCmd("vcgencmd", "display_power", if (on) "1" else "0")
            if (res.exitCode == 0) applied = true
        }
        return applied
    }

    override fun enterSleepMode(standbyTv: Boolean) {
        if (!isSupported) return
        scope.launch {
            runCatching { asleepMarkerFile.writeText("1\n") }
            if (standbyTv) {
                sendCecClientCommand("standby 0")
            }
            val off = setDisplayPowerInternal(false)
            setStatus(
                if (off) AppStringsRegistry.current.systemControls.linuxSleepActive
                else AppStringsRegistry.current.systemControls.linuxSleepFailed,
                isError = !off
            )
        }
    }

    override fun wakeDisplay() {
        if (!isSupported) return
        scope.launch {
            runCatching { if (asleepMarkerFile.exists()) asleepMarkerFile.delete() }
            val on = setDisplayPowerInternal(true)
            setStatus(
                if (on) AppStringsRegistry.current.systemControls.linuxDisplayWoken else AppStringsRegistry.current.systemControls.linuxDisplayWakeFailed,
                isError = !on
            )
        }
    }

    override fun suspendDevice() {
        if (!isSupported) return
        scope.launch {
            if (_state.value.cecSettings.turnOffTvOnShutdown) {
                sendCecClientCommand("standby 0")
            }
            val res = runCmd("sudo", "-n", "systemctl", "suspend")
            if (res.exitCode != 0) {
                setStatus(AppStringsRegistry.current.systemControls.linuxSuspendFailed(res.output.take(120)), isError = true)
            }
        }
    }

    override fun restartApp() {
        if (!isSupported) return
        // In kiosk mode (embyplayer-kiosk.sh), the wrapper loop relaunches the app after 2 s.
        kotlin.system.exitProcess(0)
    }

    override fun rebootDevice() {
        if (!isSupported) return
        scope.launch {
            val res = runCmd("sudo", "-n", "systemctl", "reboot")
            if (res.exitCode != 0) {
                setStatus(AppStringsRegistry.current.systemControls.linuxRebootFailed(res.output.take(120)), isError = true)
            }
        }
    }

    override fun shutdownDevice(standbyTv: Boolean) {
        if (!isSupported) return
        scope.launch {
            if (standbyTv) {
                sendCecClientCommand("standby 0")
            }
            val res = runCmd("sudo", "-n", "systemctl", "poweroff")
            if (res.exitCode != 0) {
                setStatus(AppStringsRegistry.current.systemControls.linuxShutdownFailed(res.output.take(120)), isError = true)
            }
        }
    }

    private val backupJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    private fun findWritableUsbDirs(): List<File> {
        val candidates = mutableListOf<File>()
        listOf("/media", "/run/media", "/mnt").forEach { rootPath ->
            val root = File(rootPath)
            if (!root.isDirectory) return@forEach
            root.listFiles()?.forEach { child ->
                if (!child.isDirectory) return@forEach
                if (child.canWrite()) {
                    candidates.add(child)
                } else {
                    child.listFiles()?.forEach { sub ->
                        if (sub.isDirectory && sub.canWrite()) candidates.add(sub)
                    }
                }
            }
        }
        return candidates.distinctBy { it.absolutePath }
    }

    private fun defaultBackupFile(): File =
        File(System.getProperty("user.home"), "embyplayer-backup.json")

    override fun exportBackup(playbackSettingsJson: String?) {
        if (!isSupported) return
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val cecText = cecConfigFile.takeIf { it.exists() }?.readText().orEmpty()
                    val payload = buildJsonObject {
                        put("format", "embyplayer-backup-v1")
                        put("cecConf", cecText)
                        if (!playbackSettingsJson.isNullOrBlank()) {
                            put("playbackSettings", backupJson.parseToJsonElement(playbackSettingsJson))
                        }
                    }.toString()
                    val homeFile = defaultBackupFile()
                    homeFile.writeText(payload)
                    val savedPaths = mutableListOf(homeFile.absolutePath)
                    findWritableUsbDirs().forEach { dir ->
                        runCatching {
                            val usbFile = File(dir, "embyplayer-backup.json")
                            usbFile.writeText(payload)
                            savedPaths.add(usbFile.absolutePath)
                        }
                    }
                    savedPaths
                }
            }
            res.fold(
                onSuccess = { paths ->
                    setStatus(
                        AppStringsRegistry.current.systemControls.linuxBackupSaved(paths.joinToString(", ")),
                        isError = false
                    )
                },
                onFailure = { err ->
                    setStatus(AppStringsRegistry.current.systemControls.linuxBackupFailed((err.message ?: err).toString()), isError = true)
                }
            )
        }
    }

    override fun importBackup(onRestoredPlaybackJson: (String) -> Unit) {
        if (!isSupported) return
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val candidateFiles = buildList {
                        findWritableUsbDirs().forEach { dir ->
                            val f = File(dir, "embyplayer-backup.json")
                            if (f.isFile) add(f)
                        }
                        val homeFile = defaultBackupFile()
                        if (homeFile.isFile) add(homeFile)
                    }
                    val source = candidateFiles.maxByOrNull { it.lastModified() }
                        ?: error(AppStringsRegistry.current.systemControls.linuxBackupNotFound)
                    val obj = backupJson.parseToJsonElement(source.readText()).jsonObject
                    val cecText = obj["cecConf"]?.jsonPrimitive?.contentOrNull
                    if (!cecText.isNullOrBlank()) {
                        cecConfigFile.parentFile?.mkdirs()
                        cecConfigFile.writeText(cecText)
                    }
                    val playbackElement = obj["playbackSettings"]?.toString()
                    Pair(source.absolutePath, playbackElement)
                }
            }
            res.fold(
                onSuccess = { (path, playbackJson) ->
                    val cecSettings = loadCecSettingsInternal()
                    _state.update { it.copy(cecSettings = cecSettings) }
                    if (_state.value.health.cecEnabled) {
                        runCmd("sudo", "-n", "systemctl", "restart", "embyplayer-cec.service")
                    }
                    if (!playbackJson.isNullOrBlank()) {
                        withContext(Dispatchers.Main) {
                            onRestoredPlaybackJson(playbackJson)
                        }
                    }
                    setStatus(AppStringsRegistry.current.systemControls.linuxBackupRestored(path), isError = false)
                },
                onFailure = { err ->
                    setStatus(AppStringsRegistry.current.systemControls.linuxBackupRestoreFailed((err.message ?: err).toString()), isError = true)
                }
            )
        }
    }

    private suspend fun loadHealthInternal(volumePercent: Int?): SystemHealthInfo {
        val model = runCatching {
            File("/proc/device-tree/model").takeIf { it.exists() }?.readText()?.trim('\u0000', ' ', '\n').orEmpty()
        }.getOrDefault("")
        val hostname = runCmd("hostname").output.trim()
        val ips = runCmd("hostname", "-I").output.trim()
        val tempC = runCatching {
            File("/sys/class/thermal/thermal_zone0/temp").takeIf { it.exists() }
                ?.readText()?.trim()?.toLongOrNull()?.div(1000f)
        }.getOrNull()
        val throttling = if (hasCommand("vcgencmd")) {
            val raw = runCmd("vcgencmd", "get_throttled").output.trim()
            val hex = raw.substringAfter("0x", "").toLongOrNull(16) ?: 0L
            when {
                hex == 0L -> null
                (hex and 0x1L) != 0L -> AppStringsRegistry.current.systemControls.linuxWarnUndervoltage
                (hex and 0x4L) != 0L -> AppStringsRegistry.current.systemControls.linuxWarnOverheat
                else -> AppStringsRegistry.current.systemControls.linuxWarnFlag(raw)
            }
        } else null

        var memTotalKb = 0L
        var memAvailKb = 0L
        runCatching {
            File("/proc/meminfo").takeIf { it.exists() }?.forEachLine { line ->
                if (line.startsWith("MemTotal:")) memTotalKb = Regex("""(\d+)""").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                if (line.startsWith("MemAvailable:")) memAvailKb = Regex("""(\d+)""").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            }
        }
        val root = File("/")
        val totalGb = root.totalSpace / (1024f * 1024f * 1024f)
        val freeGb = root.usableSpace / (1024f * 1024f * 1024f)
        val tz = runCmd("timedatectl", "show", "-p", "Timezone", "--value").output.trim()
        val sshActive = runCmd("systemctl", "is-active", "ssh").output.trim() == "active" ||
            runCmd("systemctl", "is-active", "sshd").output.trim() == "active"
        val cecUnitExists = runCmd("systemctl", "list-unit-files", "embyplayer-cec.service").output.contains("embyplayer-cec.service")
        val cecActive = cecUnitExists && runCmd("systemctl", "is-active", "embyplayer-cec.service").output.trim() == "active"
        val suspendSupported = runCatching {
            File("/sys/power/state").takeIf { it.exists() }?.readText()?.contains("mem") == true
        }.getOrDefault(false)

        return SystemHealthInfo(
            model = model,
            hostname = hostname,
            ipAddresses = ips,
            cpuTempCelsius = tempC,
            throttlingWarning = throttling,
            memoryUsedMb = (memTotalKb - memAvailKb).coerceAtLeast(0L) / 1024L,
            memoryTotalMb = memTotalKb / 1024L,
            diskFreeGb = freeGb,
            diskTotalGb = totalGb,
            timezone = tz,
            sshEnabled = sshActive,
            cecEnabled = cecActive,
            cecAvailable = cecUnitExists || hasCommand("cec-client"),
            suspendSupported = suspendSupported,
            audioVolumePercent = volumePercent
        )
    }

    private fun setStatus(msg: String, isError: Boolean) {
        _state.update { it.copy(statusMessage = msg, isStatusError = isError) }
    }

    private data class CmdResult(val exitCode: Int, val output: String)

    private fun hasCommand(name: String): Boolean {
        val paths = System.getenv("PATH")?.split(File.pathSeparator).orEmpty()
        return paths.any { dir -> File(dir, name).let { it.exists() && it.canExecute() } }
    }

    private suspend fun runCmd(vararg args: String, timeoutSec: Long = 8): CmdResult = withContext(Dispatchers.IO) {
        try {
            val proc = ProcessBuilder(*args)
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().readText()
            val finished = proc.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                CmdResult(-1, "Timeout")
            } else {
                CmdResult(proc.exitValue(), out)
            }
        } catch (err: Throwable) {
            CmdResult(-1, err.message ?: err.toString())
        }
    }
}
