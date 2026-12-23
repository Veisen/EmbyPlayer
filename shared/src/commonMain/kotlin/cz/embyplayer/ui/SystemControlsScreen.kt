package cz.embyplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cz.embyplayer.system.AudioOutputInfo
import cz.embyplayer.system.BluetoothDeviceInfo
import cz.embyplayer.system.CecSettings
import cz.embyplayer.system.DisplayModeInfo
import cz.embyplayer.system.SystemControls
import cz.embyplayer.system.SystemControlsUiState
import cz.embyplayer.system.SystemHealthInfo
import cz.embyplayer.system.WifiNetworkInfo
import kotlin.math.roundToInt

private enum class SystemControlsTab(val label: String) {
    DISPLAY("Displej"),
    WIFI("Síť a Wi-Fi"),
    AUDIO("Zvuk"),
    BLUETOOTH("Bluetooth"),
    SERVICES("CEC a SSH"),
    SYSTEM("Systém a napájení")
}

private data class SystemConfirmDialogSpec(
    val title: String,
    val message: String,
    val confirmLabel: String,
    val onConfirm: () -> Unit
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SystemControlsScreen(
    state: SystemControlsUiState,
    controller: SystemControls,
    onBack: () -> Unit,
    onExportBackup: (() -> Unit)? = null,
    onImportBackup: (() -> Unit)? = null,
    startOnWifi: Boolean = false,
    onRegisterRecoverFocus: ((() -> Boolean)?) -> Unit = {}
) {
    val firstFocusRequester = remember { FocusRequester() }
    val initialTab = remember(startOnWifi) {
        if (startOnWifi) SystemControlsTab.WIFI else SystemControlsTab.DISPLAY
    }
    var selectedTab by remember(startOnWifi) { mutableStateOf(initialTab) }
    var confirmSpec by remember { mutableStateOf<SystemConfirmDialogSpec?>(null) }
    var wifiPasswordTarget by remember { mutableStateOf<WifiNetworkInfo?>(null) }
    var wifiPasswordInput by remember { mutableStateOf("") }
    var showTimezoneDialog by remember { mutableStateOf(false) }
    var timezoneInput by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onRegisterRecoverFocus { runCatching { firstFocusRequester.requestFocus() }.isSuccess }
        onDispose { onRegisterRecoverFocus(null) }
    }

    val scrollState = rememberScrollState()
    val tabScrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .mouseVerticalScroll(scrollState)
            .verticalScroll(scrollState)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Nastavení systému (Raspberry Pi / Linux)",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = EstuaryColors.TextPrimary
                )
                val subtitleParts = buildList {
                    if (state.health.model.isNotBlank()) add(state.health.model)
                    if (state.health.ipAddresses.isNotBlank()) add("IP: ${state.health.ipAddresses}")
                    if (state.health.displayBackend.isNotBlank()) add("Displej: ${state.health.displayBackend}")
                }
                if (subtitleParts.isNotEmpty()) {
                    Text(
                        text = subtitleParts.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EstuaryActionButton(
                    text = "Obnovit",
                    isPrimary = false,
                    onClick = { controller.refreshAll() }
                )
                EstuaryActionButton(
                    text = "Zpět",
                    isPrimary = false,
                    onClick = onBack
                )
            }
        }

        // Tab strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .mouseHorizontalScroll(tabScrollState)
                .horizontalScroll(tabScrollState),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SystemControlsTab.entries.forEach { tab ->
                val selected = selectedTab == tab
                val shape = RoundedCornerShape(8.dp)
                Box(
                    modifier = Modifier
                        .then(if (tab == initialTab) Modifier.focusRequester(firstFocusRequester) else Modifier)
                        .background(if (selected) EstuaryColors.Accent else EstuaryColors.SurfaceElevated, shape)
                        .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.03f)
                        .clickable {
                            selectedTab = tab
                            when (tab) {
                                SystemControlsTab.DISPLAY -> controller.refreshDisplayModes()
                                SystemControlsTab.WIFI -> controller.refreshWifi(rescan = false)
                                SystemControlsTab.AUDIO -> controller.refreshAudioOutputs()
                                SystemControlsTab.BLUETOOTH -> controller.refreshBluetooth()
                                SystemControlsTab.SERVICES,
                                SystemControlsTab.SYSTEM -> controller.refreshAll()
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color.White else EstuaryColors.TextSecondary
                    )
                }
            }
        }

        if (state.isLoading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = EstuaryColors.AccentBright,
                trackColor = EstuaryColors.SurfaceElevated
            )
        }

        if (!state.statusMessage.isNullOrBlank()) {
            val bg = if (state.isStatusError) {
                EstuaryColors.Error.copy(alpha = 0.2f)
            } else {
                EstuaryColors.Success.copy(alpha = 0.2f)
            }
            val fg = if (state.isStatusError) EstuaryColors.Error else EstuaryColors.Success
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bg, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = state.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = fg,
                    modifier = Modifier.weight(1f)
                )
                EstuaryActionButton(
                    text = "OK",
                    isPrimary = false,
                    onClick = { controller.dismissStatus() }
                )
            }
        }

        // Pending display revert banner (in addition to dialog for extra visibility)
        state.pendingDisplayRevert?.let { pending ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(EstuaryColors.Warning.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Ponechat nové rozlišení ${pending.newMode.label}?",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = EstuaryColors.TextPrimary
                    )
                    Text(
                        text = "Automatický návrat na ${pending.previousMode.label} za ${pending.remainingSeconds} s.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EstuaryActionButton(
                        text = "Vrátit",
                        isPrimary = false,
                        onClick = { controller.revertDisplayMode() }
                    )
                    EstuaryActionButton(
                        text = "Ponechat",
                        isPrimary = true,
                        onClick = { controller.confirmDisplayMode() }
                    )
                }
            }
        }

        when (selectedTab) {
            SystemControlsTab.DISPLAY -> DisplayTabContent(
                modes = state.displayModes,
                backend = state.health.displayBackend,
                onRefresh = { controller.refreshDisplayModes() },
                onApplyMode = { controller.applyDisplayMode(it) }
            )
            SystemControlsTab.WIFI -> WifiTabContent(
                wifiEnabled = state.wifiEnabled,
                networks = state.wifiNetworks,
                onToggleWifi = { controller.setWifiEnabled(it) },
                onRescan = { controller.refreshWifi(rescan = true) },
                onConnect = { net ->
                    val needsPassword = net.security.isNotBlank() &&
                        !net.security.equals("--", ignoreCase = true) &&
                        !net.isSaved
                    if (needsPassword) {
                        wifiPasswordInput = ""
                        wifiPasswordTarget = net
                    } else {
                        controller.connectWifi(net.ssid, null)
                    }
                },
                onDisconnect = { controller.disconnectWifi() },
                onForget = { net ->
                    confirmSpec = SystemConfirmDialogSpec(
                        title = "Zapomenout síť „${net.ssid}“?",
                        message = "Uložené heslo k této Wi-Fi síti bude odstraněno.",
                        confirmLabel = "Zapomenout",
                        onConfirm = { controller.forgetWifi(net.ssid) }
                    )
                }
            )
            SystemControlsTab.AUDIO -> AudioTabContent(
                outputs = state.audioOutputs,
                volumePercent = state.health.audioVolumePercent,
                onRefresh = { controller.refreshAudioOutputs() },
                onSelectOutput = { controller.setDefaultAudioOutput(it) },
                onSetVolume = { controller.setSystemVolume(it) }
            )
            SystemControlsTab.BLUETOOTH -> BluetoothTabContent(
                enabled = state.bluetoothEnabled,
                scanning = state.bluetoothScanning,
                devices = state.bluetoothDevices,
                onToggleEnabled = { controller.setBluetoothEnabled(it) },
                onScan = { controller.scanBluetooth() },
                onPairConnect = { controller.pairAndConnectBluetooth(it.mac) },
                onDisconnect = { controller.disconnectBluetooth(it.mac) },
                onRemove = { dev ->
                    confirmSpec = SystemConfirmDialogSpec(
                        title = "Odebrat „${dev.name.ifBlank { dev.mac }}“?",
                        message = "Zařízení bude odpárováno ze systému.",
                        confirmLabel = "Odebrat",
                        onConfirm = { controller.removeBluetooth(dev.mac) }
                    )
                }
            )
            SystemControlsTab.SERVICES -> ServicesTabContent(
                health = state.health,
                cecSettings = state.cecSettings,
                onToggleCec = { controller.setCecEnabled(it) },
                onUpdateCecSettings = { controller.updateCecSettings(it) },
                onCecWakeTv = { controller.sendCecWakeTv() },
                onCecStandbyTv = { controller.sendCecStandbyTv() },
                onCecActiveSource = { controller.sendCecActiveSource() },
                onToggleSsh = { controller.setSshEnabled(it) }
            )
            SystemControlsTab.SYSTEM -> SystemHealthTabContent(
                health = state.health,
                turnOffTvOnShutdown = state.cecSettings.turnOffTvOnShutdown,
                onEditTimezone = {
                    timezoneInput = state.health.timezone.ifBlank { "Europe/Prague" }
                    showTimezoneDialog = true
                },
                onEnterSleepMode = { standbyTv -> controller.enterSleepMode(standbyTv) },
                onWakeDisplay = { controller.wakeDisplay() },
                onSuspendDevice = {
                    confirmSpec = SystemConfirmDialogSpec(
                        title = "Uspat systém (Suspend)?",
                        message = "Systém přejde do hlubokého spánku (Suspend-to-RAM).",
                        confirmLabel = "Uspat",
                        onConfirm = { controller.suspendDevice() }
                    )
                },
                onRestartApp = {
                    confirmSpec = SystemConfirmDialogSpec(
                        title = "Restartovat aplikaci?",
                        message = "EmbyPlayer se ukončí a v kiosku se automaticky za 2 s znovu spustí.",
                        confirmLabel = "Restartovat",
                        onConfirm = { controller.restartApp() }
                    )
                },
                onRequestReboot = {
                    confirmSpec = SystemConfirmDialogSpec(
                        title = "Restartovat zařízení?",
                        message = "Zařízení se restartuje a EmbyPlayer se po startu znovu spustí.",
                        confirmLabel = "Restartovat",
                        onConfirm = { controller.rebootDevice() }
                    )
                },
                onRequestShutdown = {
                    confirmSpec = SystemConfirmDialogSpec(
                        title = "Vypnout zařízení?",
                        message = if (state.cecSettings.turnOffTvOnShutdown && state.health.cecAvailable) {
                            "Zařízení se bezpečně vypne a pošle signál k uspání TV přes HDMI-CEC."
                        } else {
                            "Zařízení se bezpečně vypne. Pro zapnutí bude nutné odpojit a připojit napájení nebo stisknout tlačítko."
                        },
                        confirmLabel = "Vypnout",
                        onConfirm = { controller.shutdownDevice(standbyTv = state.cecSettings.turnOffTvOnShutdown) }
                    )
                },
                onExportBackup = onExportBackup,
                onImportBackup = onImportBackup
            )
        }
    }

    // Confirm 15s display mode change dialog
    state.pendingDisplayRevert?.let { pending ->
        AlertDialog(
            onDismissRequest = { controller.revertDisplayMode() },
            containerColor = EstuaryColors.SurfaceSolid,
            title = { Text("Ponechat rozlišení?", color = EstuaryColors.TextPrimary) },
            text = {
                Text(
                    "Nový režim: ${pending.newMode.label}\n" +
                        "Předchozí režim: ${pending.previousMode.label}\n\n" +
                        "Pokud nic nepotvrdíte, obnoví se předchozí rozlišení za ${pending.remainingSeconds} s.",
                    color = EstuaryColors.TextSecondary
                )
            },
            confirmButton = {
                EstuaryActionButton(
                    text = "Ponechat",
                    isPrimary = true,
                    onClick = { controller.confirmDisplayMode() }
                )
            },
            dismissButton = {
                EstuaryActionButton(
                    text = "Vrátit zpět",
                    isPrimary = false,
                    onClick = { controller.revertDisplayMode() }
                )
            }
        )
    }

    // Wi-Fi password dialog
    wifiPasswordTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { wifiPasswordTarget = null },
            containerColor = EstuaryColors.SurfaceSolid,
            title = { Text("Připojit k „${target.ssid}“", color = EstuaryColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Zabezpečení: ${target.security} • Signál: ${target.signal} %",
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                    EstuaryTextInput(
                        value = wifiPasswordInput,
                        onValueChange = { wifiPasswordInput = it },
                        label = "Heslo Wi-Fi",
                        isPassword = true,
                        colors = adminFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                EstuaryActionButton(
                    text = "Připojit",
                    isPrimary = true,
                    onClick = {
                        controller.connectWifi(target.ssid, wifiPasswordInput)
                        wifiPasswordTarget = null
                        wifiPasswordInput = ""
                    }
                )
            },
            dismissButton = {
                EstuaryActionButton(
                    text = "Zrušit",
                    isPrimary = false,
                    onClick = { wifiPasswordTarget = null }
                )
            }
        )
    }

    // Timezone dialog
    if (showTimezoneDialog) {
        AlertDialog(
            onDismissRequest = { showTimezoneDialog = false },
            containerColor = EstuaryColors.SurfaceSolid,
            title = { Text("Časové pásmo", color = EstuaryColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Vyberte časové pásmo nebo zadejte vlastní IANA název.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Europe/Prague",
                            "Europe/Bratislava",
                            "Europe/Vienna",
                            "Europe/Berlin",
                            "Europe/London",
                            "UTC"
                        ).forEach { tz ->
                            EstuaryFilterChip(
                                label = tz,
                                selected = timezoneInput.trim().equals(tz, ignoreCase = true),
                                onClick = { timezoneInput = tz }
                            )
                        }
                    }
                    EstuaryTextInput(
                        value = timezoneInput,
                        onValueChange = { timezoneInput = it },
                        label = "Časové pásmo",
                        colors = adminFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                EstuaryActionButton(
                    text = "Uložit",
                    isPrimary = true,
                    onClick = {
                        val trimmed = timezoneInput.trim()
                        if (trimmed.isNotEmpty()) {
                            controller.setTimezone(trimmed)
                        }
                        showTimezoneDialog = false
                    }
                )
            },
            dismissButton = {
                EstuaryActionButton(
                    text = "Zrušit",
                    isPrimary = false,
                    onClick = { showTimezoneDialog = false }
                )
            }
        )
    }

    // Generic confirmation dialog
    confirmSpec?.let { spec ->
        AlertDialog(
            onDismissRequest = { confirmSpec = null },
            containerColor = EstuaryColors.SurfaceSolid,
            title = { Text(spec.title, color = EstuaryColors.TextPrimary) },
            text = { Text(spec.message, color = EstuaryColors.TextSecondary) },
            confirmButton = {
                EstuaryActionButton(
                    text = spec.confirmLabel,
                    isPrimary = true,
                    onClick = {
                        val action = spec.onConfirm
                        confirmSpec = null
                        action()
                    }
                )
            },
            dismissButton = {
                EstuaryActionButton(
                    text = "Zrušit",
                    isPrimary = false,
                    onClick = { confirmSpec = null }
                )
            }
        )
    }
}

@Composable
private fun DisplayTabContent(
    modes: List<DisplayModeInfo>,
    backend: String,
    onRefresh: () -> Unit,
    onApplyMode: (DisplayModeInfo) -> Unit
) {
    SettingsCard(title = "Rozlišení a obnovovací frekvence") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (backend.isNotBlank()) "Aktivní backend: $backend" else "Ovládání přes wlr-randr (Wayland/cage) nebo xrandr (X11).",
                style = MaterialTheme.typography.bodySmall,
                color = EstuaryColors.TextSecondary,
                modifier = Modifier.weight(1f)
            )
            EstuaryActionButton(
                text = "Načíst režimy",
                isPrimary = false,
                onClick = onRefresh
            )
        }
        HorizontalDivider(color = EstuaryColors.BorderSubtle)
        if (modes.isEmpty()) {
            Text(
                text = "Nebyly nalezeny žádné režimy zobrazení. Ujistěte se, že běží cage/Wayland (wlr-randr) nebo X11 (xrandr).",
                style = MaterialTheme.typography.bodySmall,
                color = EstuaryColors.TextSecondary
            )
        } else {
            modes.forEach { mode ->
                val shape = RoundedCornerShape(8.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(
                            if (mode.isCurrent) EstuaryColors.Accent.copy(alpha = 0.16f) else EstuaryColors.SurfaceElevated.copy(alpha = 0.55f),
                            shape
                        )
                        .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.01f)
                        .clickable { if (!mode.isCurrent) onApplyMode(mode) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (mode.isCurrent) FontWeight.Bold else FontWeight.Medium,
                            color = EstuaryColors.TextPrimary
                        )
                        Text(
                            text = "Výstup: ${mode.outputName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EstuaryColors.TextSecondary
                        )
                    }
                    if (mode.isCurrent) {
                        EstuaryBadge(
                            text = "Aktivní",
                            containerColor = EstuaryColors.Success.copy(alpha = 0.25f),
                            contentColor = EstuaryColors.Success
                        )
                    } else {
                        EstuaryActionButton(
                            text = "Použít",
                            isPrimary = false,
                            onClick = { onApplyMode(mode) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WifiTabContent(
    wifiEnabled: Boolean,
    networks: List<WifiNetworkInfo>,
    onToggleWifi: (Boolean) -> Unit,
    onRescan: () -> Unit,
    onConnect: (WifiNetworkInfo) -> Unit,
    onDisconnect: () -> Unit,
    onForget: (WifiNetworkInfo) -> Unit
) {
    SettingsCard(title = "Bezdrátová síť (Wi-Fi / NetworkManager)") {
        SettingsToggleRow(
            title = "Wi-Fi adaptér",
            subtitle = if (wifiEnabled) "Zapnuto" else "Vypnuto",
            checked = wifiEnabled,
            onCheckedChange = onToggleWifi
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EstuaryActionButton(
                text = "Vyhledat sítě",
                isPrimary = true,
                onClick = onRescan
            )
            if (networks.any { it.isActive }) {
                EstuaryActionButton(
                    text = "Odpojit",
                    isPrimary = false,
                    onClick = onDisconnect
                )
            }
        }
        Text(
            text = "Tip: Pro první start bez sítě a klávesnice lze Wi-Fi přednastavit v /boot/firmware/embyplayer.conf na SD kartě.",
            style = MaterialTheme.typography.labelSmall,
            color = EstuaryColors.TextSecondary
        )
        HorizontalDivider(color = EstuaryColors.BorderSubtle)
        if (!wifiEnabled) {
            Text(
                text = "Wi-Fi je vypnuté.",
                style = MaterialTheme.typography.bodySmall,
                color = EstuaryColors.TextSecondary
            )
        } else if (networks.isEmpty()) {
            Text(
                text = "Žádné Wi-Fi sítě nenalezeny. Zkuste kliknout na „Vyhledat sítě“.",
                style = MaterialTheme.typography.bodySmall,
                color = EstuaryColors.TextSecondary
            )
        } else {
            networks.forEach { net ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (net.isActive) EstuaryColors.Accent.copy(alpha = 0.16f) else EstuaryColors.SurfaceElevated.copy(alpha = 0.55f),
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = net.ssid,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (net.isActive) FontWeight.Bold else FontWeight.Medium,
                                color = EstuaryColors.TextPrimary
                            )
                            if (net.isActive) {
                                EstuaryBadge(
                                    text = "Připojeno",
                                    containerColor = EstuaryColors.Success.copy(alpha = 0.25f),
                                    contentColor = EstuaryColors.Success
                                )
                            } else if (net.isSaved) {
                                EstuaryBadge(
                                    text = "Uloženo",
                                    containerColor = EstuaryColors.Accent.copy(alpha = 0.25f),
                                    contentColor = EstuaryColors.AccentBright
                                )
                            }
                        }
                        val sec = if (net.security.isBlank() || net.security == "--") "Otevřená" else net.security
                        Text(
                            text = "Signál: ${net.signal} % • $sec",
                            style = MaterialTheme.typography.labelSmall,
                            color = EstuaryColors.TextSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!net.isActive) {
                            EstuaryActionButton(
                                text = "Připojit",
                                isPrimary = true,
                                onClick = { onConnect(net) }
                            )
                        }
                        if (net.isSaved) {
                            EstuaryActionButton(
                                text = "Zapomenout",
                                isPrimary = false,
                                onClick = { onForget(net) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AudioTabContent(
    outputs: List<AudioOutputInfo>,
    volumePercent: Int?,
    onRefresh: () -> Unit,
    onSelectOutput: (AudioOutputInfo) -> Unit,
    onSetVolume: (Int) -> Unit
) {
    SettingsCard(title = "Systémový zvuk (PipeWire / PulseAudio)") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Hlasitost: ${volumePercent?.let { "$it %" } ?: "neznámá"}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = EstuaryColors.TextPrimary
            )
            EstuaryActionButton(
                text = "Obnovit výstupy",
                isPrimary = false,
                onClick = onRefresh
            )
        }
        val currentVol = volumePercent ?: 80
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EstuaryActionButton(text = "-10 %", isPrimary = false, onClick = { onSetVolume((currentVol - 10).coerceIn(0, 150)) })
            EstuaryActionButton(text = "-5 %", isPrimary = false, onClick = { onSetVolume((currentVol - 5).coerceIn(0, 150)) })
            EstuaryActionButton(text = "+5 %", isPrimary = false, onClick = { onSetVolume((currentVol + 5).coerceIn(0, 150)) })
            EstuaryActionButton(text = "+10 %", isPrimary = false, onClick = { onSetVolume((currentVol + 10).coerceIn(0, 150)) })
            EstuaryActionButton(text = "50 %", isPrimary = false, onClick = { onSetVolume(50) })
            EstuaryActionButton(text = "100 %", isPrimary = true, onClick = { onSetVolume(100) })
        }
        HorizontalDivider(color = EstuaryColors.BorderSubtle)
        Text(
            text = "Výstupní zařízení",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = EstuaryColors.TextPrimary
        )
        if (outputs.isEmpty()) {
            Text(
                text = "Žádné zvukové výstupy nebyly nalezeny (vyžaduje wpctl nebo pactl).",
                style = MaterialTheme.typography.bodySmall,
                color = EstuaryColors.TextSecondary
            )
        } else {
            outputs.forEach { out ->
                val shape = RoundedCornerShape(8.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(
                            if (out.isDefault) EstuaryColors.Accent.copy(alpha = 0.16f) else EstuaryColors.SurfaceElevated.copy(alpha = 0.55f),
                            shape
                        )
                        .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.01f)
                        .clickable { if (!out.isDefault) onSelectOutput(out) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = out.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (out.isDefault) FontWeight.Bold else FontWeight.Medium,
                        color = EstuaryColors.TextPrimary,
                        modifier = Modifier.weight(1f).padding(end = 10.dp)
                    )
                    if (out.isDefault) {
                        EstuaryBadge(
                            text = "Výchozí",
                            containerColor = EstuaryColors.Success.copy(alpha = 0.25f),
                            contentColor = EstuaryColors.Success
                        )
                    } else {
                        EstuaryActionButton(
                            text = "Vybrat",
                            isPrimary = false,
                            onClick = { onSelectOutput(out) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BluetoothTabContent(
    enabled: Boolean,
    scanning: Boolean,
    devices: List<BluetoothDeviceInfo>,
    onToggleEnabled: (Boolean) -> Unit,
    onScan: () -> Unit,
    onPairConnect: (BluetoothDeviceInfo) -> Unit,
    onDisconnect: (BluetoothDeviceInfo) -> Unit,
    onRemove: (BluetoothDeviceInfo) -> Unit
) {
    SettingsCard(title = "Bluetooth (ovladače, sluchátka, repro)") {
        SettingsToggleRow(
            title = "Bluetooth adaptér",
            subtitle = if (enabled) "Zapnuto" else "Vypnuto",
            checked = enabled,
            onCheckedChange = onToggleEnabled
        )
        if (enabled) {
            EstuaryActionButton(
                text = if (scanning) "Vyhledávám…" else "Vyhledat zařízení",
                isPrimary = true,
                onClick = { if (!scanning) onScan() }
            )
        }
        HorizontalDivider(color = EstuaryColors.BorderSubtle)
        if (!enabled) {
            Text(
                text = "Bluetooth je vypnutý.",
                style = MaterialTheme.typography.bodySmall,
                color = EstuaryColors.TextSecondary
            )
        } else if (devices.isEmpty()) {
            Text(
                text = "Žádná Bluetooth zařízení nenalezena.",
                style = MaterialTheme.typography.bodySmall,
                color = EstuaryColors.TextSecondary
            )
        } else {
            devices.forEach { dev ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (dev.isConnected) EstuaryColors.Accent.copy(alpha = 0.16f) else EstuaryColors.SurfaceElevated.copy(alpha = 0.55f),
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = dev.name.ifBlank { dev.mac },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (dev.isConnected) FontWeight.Bold else FontWeight.Medium,
                                color = EstuaryColors.TextPrimary
                            )
                            if (dev.isConnected) {
                                EstuaryBadge(
                                    text = "Připojeno",
                                    containerColor = EstuaryColors.Success.copy(alpha = 0.25f),
                                    contentColor = EstuaryColors.Success
                                )
                            } else if (dev.isPaired) {
                                EstuaryBadge(
                                    text = "Spárováno",
                                    containerColor = EstuaryColors.Accent.copy(alpha = 0.25f),
                                    contentColor = EstuaryColors.AccentBright
                                )
                            }
                        }
                        Text(
                            text = dev.mac,
                            style = MaterialTheme.typography.labelSmall,
                            color = EstuaryColors.TextSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (dev.isConnected) {
                            EstuaryActionButton(
                                text = "Odpojit",
                                isPrimary = false,
                                onClick = { onDisconnect(dev) }
                            )
                        } else {
                            EstuaryActionButton(
                                text = if (dev.isPaired) "Připojit" else "Párovat",
                                isPrimary = true,
                                onClick = { onPairConnect(dev) }
                            )
                        }
                        if (dev.isPaired) {
                            EstuaryActionButton(
                                text = "Odebrat",
                                isPrimary = false,
                                onClick = { onRemove(dev) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServicesTabContent(
    health: SystemHealthInfo,
    cecSettings: CecSettings,
    onToggleCec: (Boolean) -> Unit,
    onUpdateCecSettings: (CecSettings) -> Unit,
    onCecWakeTv: () -> Unit,
    onCecStandbyTv: () -> Unit,
    onCecActiveSource: () -> Unit,
    onToggleSsh: (Boolean) -> Unit
) {
    var osdNameDraft by remember(cecSettings.osdName) { mutableStateOf(cecSettings.osdName) }

    SettingsCard(title = "HDMI-CEC (ovládání a napájení TV)") {
        SettingsToggleRow(
            title = "Ovládání TV ovladačem (HDMI-CEC)",
            subtitle = if (health.cecAvailable) {
                "Služba embyplayer-cec.service převádí šipky, OK, Zpět, média a probuzení z TV ovladače"
            } else {
                "Služba embyplayer-cec.service nebo cec-client není na tomto systému nainstalován"
            },
            checked = health.cecEnabled,
            onCheckedChange = onToggleCec
        )
        HorizontalDivider(color = EstuaryColors.BorderSubtle)
        Text(
            text = "Název zařízení v menu TV (max. 13 znaků)",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = EstuaryColors.TextPrimary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("EmbyPlayer", "Kino", "RPi Media", "MediaBox").forEach { preset ->
                EstuaryFilterChip(
                    label = preset,
                    selected = osdNameDraft.equals(preset, ignoreCase = true),
                    onClick = {
                        osdNameDraft = preset
                        onUpdateCecSettings(cecSettings.copy(osdName = preset))
                    }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EstuaryTextInput(
                value = osdNameDraft,
                onValueChange = { osdNameDraft = it.take(13) },
                label = "OSD název",
                colors = adminFieldColors(),
                modifier = Modifier.weight(1f)
            )
            EstuaryActionButton(
                text = "Uložit",
                isPrimary = false,
                onClick = { onUpdateCecSettings(cecSettings.copy(osdName = osdNameDraft)) }
            )
        }
        HorizontalDivider(color = EstuaryColors.BorderSubtle)
        SettingsToggleRow(
            title = "Probudit TV při startu",
            subtitle = "Po spuštění služby pošle signál k zapnutí TV a přepnutí HDMI vstupu",
            checked = cecSettings.wakeTvOnStart,
            onCheckedChange = { onUpdateCecSettings(cecSettings.copy(wakeTvOnStart = it)) }
        )
        SettingsToggleRow(
            title = "Uspat TV při vypnutí RPi",
            subtitle = "Při vypnutí nebo uspání systému pošle do TV příkaz standby",
            checked = cecSettings.turnOffTvOnShutdown,
            onCheckedChange = { onUpdateCecSettings(cecSettings.copy(turnOffTvOnShutdown = it)) }
        )
        SettingsToggleRow(
            title = "Probouzet displej ovladačem",
            subtitle = "Jakékoli tlačítko na TV ovladači (nebo zapnutí TV) probudí vypnutý HDMI výstup",
            checked = cecSettings.wakeDisplayOnRemoteKey,
            onCheckedChange = { onUpdateCecSettings(cecSettings.copy(wakeDisplayOnRemoteKey = it)) }
        )
        SettingsToggleRow(
            title = "Posílat hlasitost (Volume / Mute) do aplikace",
            subtitle = "Vypnuto = hlasitost ovládá přímo TV nebo AV receiver",
            checked = cecSettings.forwardVolumeKeys,
            onCheckedChange = { onUpdateCecSettings(cecSettings.copy(forwardVolumeKeys = it)) }
        )
        HorizontalDivider(color = EstuaryColors.BorderSubtle)
        Text(
            text = "Chování při vypnutí TV",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = EstuaryColors.TextPrimary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "SCREEN_OFF" to "Vypnout obrazovku (úsporný režim)",
                "SUSPEND" to "Uspat systém (Suspend)",
                "NONE" to "Nedělat nic"
            ).forEach { entry ->
                EstuaryFilterChip(
                    label = entry.second,
                    selected = cecSettings.onTvStandbyAction == entry.first,
                    onClick = { onUpdateCecSettings(cecSettings.copy(onTvStandbyAction = entry.first)) }
                )
            }
        }
        HorizontalDivider(color = EstuaryColors.BorderSubtle)
        Text(
            text = "Rychlý test HDMI-CEC",
            style = MaterialTheme.typography.bodySmall,
            color = EstuaryColors.TextSecondary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EstuaryActionButton(text = "Probudit TV", isPrimary = true, onClick = onCecWakeTv)
            EstuaryActionButton(text = "Přepnout HDMI na RPi", isPrimary = false, onClick = onCecActiveSource)
            EstuaryActionButton(text = "Uspat TV", isPrimary = false, onClick = onCecStandbyTv)
        }
    }

    SettingsCard(title = "Servisní služby") {
        SettingsToggleRow(
            title = "SSH vzdálený přístup",
            subtitle = "Povolí přihlášení přes SSH pro servis a ladění (služba ssh / sshd)",
            checked = health.sshEnabled,
            onCheckedChange = onToggleSsh
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Poznámka: Přepínání služeb, suspend a napájení vyžaduje sudoers profil (rpi/sudoers-embyplayer).",
            style = MaterialTheme.typography.labelSmall,
            color = EstuaryColors.TextSecondary
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SystemHealthTabContent(
    health: SystemHealthInfo,
    turnOffTvOnShutdown: Boolean,
    onEditTimezone: () -> Unit,
    onEnterSleepMode: (standbyTv: Boolean) -> Unit,
    onWakeDisplay: () -> Unit,
    onSuspendDevice: () -> Unit,
    onRestartApp: () -> Unit,
    onRequestReboot: () -> Unit,
    onRequestShutdown: () -> Unit,
    onExportBackup: (() -> Unit)? = null,
    onImportBackup: (() -> Unit)? = null
) {
    SettingsCard(title = "Napájení a úsporný režim") {
        Text(
            text = "Na Raspberry Pi se doporučuje úsporný režim s vypnutím HDMI výstupu — zařízení zůstane poslouchat na HDMI-CEC a probudí se okamžitě tlačítkem TV ovladače.",
            style = MaterialTheme.typography.bodySmall,
            color = EstuaryColors.TextSecondary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EstuaryActionButton(
                text = "Úsporný režim",
                isPrimary = true,
                onClick = { onEnterSleepMode(false) }
            )
            if (health.cecAvailable) {
                EstuaryActionButton(
                    text = "Úsporný režim + uspat TV",
                    isPrimary = false,
                    onClick = { onEnterSleepMode(true) }
                )
            }
            EstuaryActionButton(
                text = "Probudit obrazovku",
                isPrimary = false,
                onClick = onWakeDisplay
            )
            if (health.suspendSupported) {
                EstuaryActionButton(
                    text = "Uspat OS (Suspend)",
                    isPrimary = false,
                    onClick = onSuspendDevice
                )
            }
        }
        HorizontalDivider(color = EstuaryColors.BorderSubtle)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EstuaryActionButton(
                text = "Restartovat aplikaci",
                isPrimary = false,
                onClick = onRestartApp
            )
            EstuaryActionButton(
                text = "Restartovat zařízení",
                isPrimary = false,
                onClick = onRequestReboot
            )
            EstuaryActionButton(
                text = if (turnOffTvOnShutdown && health.cecAvailable) "Vypnout zařízení (+ TV)" else "Vypnout zařízení",
                isPrimary = true,
                onClick = onRequestShutdown
            )
        }
    }

    SettingsCard(title = "Stav hardwaru a systému") {
        if (!health.throttlingWarning.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(EstuaryColors.Warning.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = "Upozornění napájení/teploty: ${health.throttlingWarning}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = EstuaryColors.Warning
                )
            }
        }
        InfoRow("Zařízení", health.model.ifBlank { "Linux" })
        InfoRow("Název hostitele", health.hostname.ifBlank { "—" })
        InfoRow("IP adresy", health.ipAddresses.ifBlank { "—" })
        InfoRow("Teplota CPU", health.cpuTempCelsius?.let { "${(it * 10).roundToInt() / 10.0} °C" } ?: "—")
        val memText = if (health.memoryTotalMb > 0L) "${health.memoryUsedMb} / ${health.memoryTotalMb} MB" else "—"
        InfoRow("Paměť RAM", memText)
        val diskText = if (health.diskTotalGb > 0f) {
            "${(health.diskFreeGb * 10).roundToInt() / 10.0} GB volných z ${(health.diskTotalGb * 10).roundToInt() / 10.0} GB"
        } else "—"
        InfoRow("Úložiště", diskText)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Časové pásmo", style = MaterialTheme.typography.labelSmall, color = EstuaryColors.TextSecondary)
                Text(health.timezone.ifBlank { "—" }, style = MaterialTheme.typography.bodyMedium, color = EstuaryColors.TextPrimary)
            }
            EstuaryActionButton(
                text = "Změnit",
                isPrimary = false,
                onClick = onEditTimezone
            )
        }
    }

    if (onExportBackup != null || onImportBackup != null) {
        SettingsCard(title = "Záloha a obnova nastavení") {
            Text(
                text = "Uloží a obnoví konfiguraci HDMI-CEC a nastavení přehrávání/spořiče do souboru ~/embyplayer-backup.json (a na připojené USB, pokud je zapisovatelné). Hesla a tokeny se nezálohují.",
                style = MaterialTheme.typography.bodySmall,
                color = EstuaryColors.TextSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onExportBackup != null) {
                    EstuaryActionButton(
                        text = "Zálohovat nastavení",
                        isPrimary = false,
                        onClick = onExportBackup
                    )
                }
                if (onImportBackup != null) {
                    EstuaryActionButton(
                        text = "Obnovit ze zálohy",
                        isPrimary = false,
                        onClick = onImportBackup
                    )
                }
            }
        }
    }

    AppUpdateCard()
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = EstuaryColors.TextSecondary)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = EstuaryColors.TextPrimary)
    }
}
