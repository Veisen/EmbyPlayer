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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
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
import cz.embyplayer.model.EmbyScheduledTask
import cz.embyplayer.model.EmbySessionInfo
import cz.embyplayer.model.EmbySystemInfo
import cz.embyplayer.model.EmbyVirtualFolder
import cz.embyplayer.state.ServerAdminController
import cz.embyplayer.state.ServerAdminTab
import cz.embyplayer.state.ServerAdminUiState
import kotlin.math.roundToInt

private data class ConfirmDialogSpec(
    val title: String,
    val message: String,
    val confirmLabel: String,
    val onConfirm: () -> Unit
)

@Composable
internal fun adminFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = EstuaryColors.AccentBright,
    unfocusedBorderColor = EstuaryColors.BorderSubtle,
    focusedTextColor = EstuaryColors.TextPrimary,
    unfocusedTextColor = EstuaryColors.TextPrimary,
    focusedLabelColor = EstuaryColors.AccentBright,
    unfocusedLabelColor = EstuaryColors.TextSecondary
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServerAdminScreen(
    state: ServerAdminUiState,
    controller: ServerAdminController,
    onBack: () -> Unit,
    onRegisterRecoverFocus: ((() -> Boolean)?) -> Unit = {}
) {
    val firstFocusRequester = remember { FocusRequester() }
    var confirmSpec by remember { mutableStateOf<ConfirmDialogSpec?>(null) }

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
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Správa Emby serveru",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = EstuaryColors.TextPrimary
                )
                state.systemInfo?.let { info ->
                    Text(
                        text = "${info.serverName} • Emby ${info.version} • ${info.operatingSystemDisplayName.ifBlank { info.operatingSystem }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EstuaryActionButton(
                    text = "Obnovit",
                    isPrimary = false,
                    onClick = { controller.refreshCurrentTab() }
                )
                EstuaryActionButton(
                    text = "Zpět",
                    isPrimary = false,
                    onClick = onBack
                )
            }
        }

        // Scrollable tab strip (TV D-pad & mobile friendly)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .mouseHorizontalScroll(tabScrollState)
                .horizontalScroll(tabScrollState),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ServerAdminTab.entries.forEachIndexed { index, tab ->
                val selected = state.selectedTab == tab
                val shape = RoundedCornerShape(8.dp)
                Box(
                    modifier = Modifier
                        .then(if (index == 0) Modifier.focusRequester(firstFocusRequester) else Modifier)
                        .clip(shape)
                        .background(if (selected) EstuaryColors.Accent else EstuaryColors.SurfaceElevated, shape)
                        .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.03f)
                        .clickable { controller.selectTab(tab) }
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

        when (state.selectedTab) {
            ServerAdminTab.OVERVIEW -> OverviewTabContent(
                systemInfo = state.systemInfo,
                activeSessions = state.activeSessions,
                virtualFolders = state.virtualFolders,
                scheduledTasks = state.scheduledTasks,
                onScanAll = { controller.triggerLibraryScanAll() },
                onRequestRestart = {
                    confirmSpec = ConfirmDialogSpec(
                        title = "Restartovat Emby server?",
                        message = "Probíhající přehrávání se krátce přeruší a server se znovu spustí.",
                        confirmLabel = "Restartovat",
                        onConfirm = { controller.triggerRestartServer() }
                    )
                },
                onRequestShutdown = {
                    confirmSpec = ConfirmDialogSpec(
                        title = "Vypnout Emby server?",
                        message = "Server se úplně vypne a bude nutné jej spustit ručně na hostiteli.",
                        confirmLabel = "Vypnout",
                        onConfirm = { controller.triggerShutdownServer() }
                    )
                }
            )
            ServerAdminTab.SESSIONS -> SessionsTabContent(
                sessions = state.activeSessions,
                onPause = { s -> controller.controlSession(s.id, "Pause", "Pauza") },
                onUnpause = { s -> controller.controlSession(s.id, "Unpause", "Pokračovat") },
                onStop = { s -> controller.controlSession(s.id, "Stop", "Zastavit") },
                onSendMessage = { s, header, text -> controller.sendMessageToSession(s.id, header, text) }
            )
            ServerAdminTab.LIBRARIES -> LibrariesTabContent(
                folders = state.virtualFolders,
                onScanAll = { controller.triggerLibraryScanAll() },
                onScanFolder = { f -> f.itemId?.let { controller.scanLibraryItem(it, f.name) } },
                onAddLibrary = { name, type, path -> controller.addLibrary(name, type, path) },
                onRequestRemoveLibrary = { name ->
                    confirmSpec = ConfirmDialogSpec(
                        title = "Odebrat knihovnu „$name“?",
                        message = "Soubory na disku zůstanou, odebere se jen záznam knihovny z Emby.",
                        confirmLabel = "Odebrat",
                        onConfirm = { controller.removeLibrary(name) }
                    )
                },
                onAddPath = { libName, path -> controller.addPathToLibrary(libName, path) },
                onRequestRemovePath = { libName, path ->
                    confirmSpec = ConfirmDialogSpec(
                        title = "Odebrat složku z „$libName“?",
                        message = "Cesta: $path",
                        confirmLabel = "Odebrat",
                        onConfirm = { controller.removePathFromLibrary(libName, path) }
                    )
                }
            )
            ServerAdminTab.TASKS -> TasksTabContent(
                tasks = state.scheduledTasks,
                onStart = { t -> controller.startTask(t.id, t.name) },
                onStop = { t -> controller.stopTask(t.id, t.name) }
            )
            ServerAdminTab.USERS -> UsersTabContent(
                users = state.users,
                libraries = state.virtualFolders,
                onCreateUser = { name -> controller.createUser(name) },
                onUpdatePolicy = { u, policy -> controller.updateUserPolicy(u.id, u.name, policy) },
                onUpdatePassword = { u, pw, reset -> controller.updateUserPassword(u.id, u.name, pw, reset) },
                onRequestDeleteUser = { u ->
                    confirmSpec = ConfirmDialogSpec(
                        title = "Smazat uživatele „${u.name}“?",
                        message = "Tato akce odstraní účet i jeho historii sledování.",
                        confirmLabel = "Smazat",
                        onConfirm = { controller.deleteUser(u.id, u.name) }
                    )
                }
            )
            ServerAdminTab.CONFIG -> ConfigTabContent(
                bundle = state.configBundle,
                onSaveMain = { controller.saveMainConfig(it) },
                onSaveEncoding = { controller.saveEncodingConfig(it) },
                onSaveNetwork = { controller.saveNetworkConfig(it) }
            )
            ServerAdminTab.LOGS -> LogsTabContent(
                activityLog = state.activityLog,
                logFiles = state.logFiles,
                selectedLogName = state.selectedLogName,
                selectedLogContent = state.selectedLogContent,
                isLoadingLogContent = state.isLoadingLogContent,
                onOpenLog = { controller.loadLogFile(it) },
                onCloseLog = { controller.closeLogViewer() }
            )
            ServerAdminTab.PLUGINS_KEYS -> PluginsAndKeysTabContent(
                plugins = state.plugins,
                apiKeys = state.apiKeys,
                onCreateApiKey = { appName -> controller.createApiKey(appName) },
                onRequestRevokeApiKey = { key ->
                    confirmSpec = ConfirmDialogSpec(
                        title = "Zrušit API klíč „${key.appName}“?",
                        message = "Aplikace používající tento klíč se přestanou připojovat.",
                        confirmLabel = "Zrušit",
                        onConfirm = { controller.revokeApiKey(key.accessToken, key.appName) }
                    )
                }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    confirmSpec?.let { spec ->
        AlertDialog(
            onDismissRequest = { confirmSpec = null },
            containerColor = EstuaryColors.Surface,
            titleContentColor = EstuaryColors.TextPrimary,
            textContentColor = EstuaryColors.TextSecondary,
            title = { Text(spec.title, fontWeight = FontWeight.Bold) },
            text = { Text(spec.message) },
            confirmButton = {
                EstuaryActionButton(
                    text = spec.confirmLabel,
                    isPrimary = true,
                    onClick = {
                        confirmSpec = null
                        spec.onConfirm()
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverviewTabContent(
    systemInfo: EmbySystemInfo?,
    activeSessions: List<EmbySessionInfo>,
    virtualFolders: List<EmbyVirtualFolder>,
    scheduledTasks: List<EmbyScheduledTask>,
    onScanAll: () -> Unit,
    onRequestRestart: () -> Unit,
    onRequestShutdown: () -> Unit
) {
    val playingCount = activeSessions.count { it.nowPlayingItem != null }
    val runningTasks = scheduledTasks.count { it.state.equals("Running", ignoreCase = true) }

    SettingsCard(title = "Rychlé akce serveru") {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EstuaryActionButton(text = "Skenovat všechny knihovny", isPrimary = true, onClick = onScanAll)
            EstuaryActionButton(text = "Restartovat server", isPrimary = false, onClick = onRequestRestart)
            EstuaryActionButton(text = "Vypnout server", isPrimary = false, onClick = onRequestShutdown)
        }
        if (systemInfo?.hasPendingRestart == true) {
            Text(
                text = "Server má čekající restart pro dokončení změn.",
                style = MaterialTheme.typography.bodySmall,
                color = EstuaryColors.Gold
            )
        }
        if (systemInfo?.hasUpdateAvailable == true) {
            Text(
                text = "Je dostupná nová aktualizace Emby Serveru.",
                style = MaterialTheme.typography.bodySmall,
                color = EstuaryColors.AccentBright
            )
        }
    }

    SettingsCard(title = "Souhrn") {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AdminStatChip("Aktivní relace", "${activeSessions.size} (přehrává: $playingCount)")
            AdminStatChip("Knihovny", virtualFolders.size.toString())
            AdminStatChip("Běžící úlohy", "$runningTasks / ${scheduledTasks.size}")
        }
    }

    if (systemInfo != null) {
        SettingsCard(title = "Informace o systému a cestách") {
            AdminInfoRow("Název serveru", systemInfo.serverName)
            AdminInfoRow("Verze", systemInfo.version)
            AdminInfoRow("Operační systém", "${systemInfo.operatingSystemDisplayName.ifBlank { systemInfo.operatingSystem }} (${systemInfo.systemArchitecture})")
            AdminInfoRow("LAN adresa", "${systemInfo.localAddress} (HTTP ${systemInfo.httpServerPortNumber})")
            if (systemInfo.wanAddress.isNotBlank()) {
                AdminInfoRow("WAN adresa", systemInfo.wanAddress)
            }
            if (systemInfo.supportsHttps) {
                AdminInfoRow("HTTPS port", systemInfo.httpsPortNumber.toString())
            }
            HorizontalDivider(color = EstuaryColors.BorderSubtle)
            AdminInfoRow("Program Data", systemInfo.programDataPath)
            AdminInfoRow("Cache", systemInfo.cachePath)
            AdminInfoRow("Transkódování (temp)", systemInfo.transcodingTempPath)
            AdminInfoRow("Logy", systemInfo.logPath)
            AdminInfoRow("Metadata", systemInfo.internalMetadataPath)
        }
    }
}

@Composable
internal fun AdminInfoRow(label: String, value: String) {
    if (value.isBlank()) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = EstuaryColors.TextSecondary,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = EstuaryColors.TextPrimary
        )
    }
}

@Composable
private fun AdminStatChip(label: String, value: String) {
    Column(
        modifier = Modifier
            .background(EstuaryColors.SurfaceElevated, RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = EstuaryColors.TextSecondary)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = EstuaryColors.TextPrimary)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionsTabContent(
    sessions: List<EmbySessionInfo>,
    onPause: (EmbySessionInfo) -> Unit,
    onUnpause: (EmbySessionInfo) -> Unit,
    onStop: (EmbySessionInfo) -> Unit,
    onSendMessage: (EmbySessionInfo, String, String) -> Unit
) {
    var messageTarget by remember { mutableStateOf<EmbySessionInfo?>(null) }

    if (sessions.isEmpty()) {
        SettingsCard(title = "Aktivní relace") {
            Text("Žádné aktivní relace.", style = MaterialTheme.typography.bodyMedium, color = EstuaryColors.TextSecondary)
        }
        return
    }

    sessions.forEach { s ->
        val item = s.nowPlayingItem
        val isPaused = s.playState?.isPaused == true
        val transcode = s.transcodingInfo
        val methodLabel = when {
            transcode != null -> "Transkódování"
            item != null -> s.playState?.playMethod ?: "Direct Play"
            else -> "Nečinný"
        }

        SettingsCard(title = "${s.userName ?: "Uživatel"} • ${s.deviceName.ifBlank { s.client }}") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EstuaryBadge(
                    text = methodLabel,
                    containerColor = if (transcode != null) EstuaryColors.Gold.copy(alpha = 0.25f) else EstuaryColors.Success.copy(alpha = 0.22f),
                    contentColor = if (transcode != null) EstuaryColors.Gold else EstuaryColors.Success
                )
                Text(
                    text = "${s.client} ${s.applicationVersion} • ${s.remoteEndPoint.orEmpty()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = EstuaryColors.TextSecondary
                )
            }

            if (item != null) {
                val subtitle = if (item.type.equals("Episode", ignoreCase = true) && !item.seriesName.isNullOrBlank()) {
                    "${item.seriesName} — ${item.name}"
                } else {
                    item.name
                }
                Text(
                    text = (if (isPaused) "Pozastaveno: " else "Přehrává: ") + subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = EstuaryColors.TextPrimary
                )
                val durMs = item.durationMs
                val posMs = (s.playState?.positionTicks ?: 0L) / 10_000L
                if (durMs > 0L) {
                    val progress = (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = EstuaryColors.AccentBright,
                        trackColor = EstuaryColors.SurfaceElevated
                    )
                    Text(
                        text = "${formatDurationMs(posMs)} / ${formatDurationMs(durMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EstuaryColors.TextSecondary
                    )
                }
                if (transcode != null) {
                    val mbps = transcode.bitrate?.let { ((it / 100_000.0).roundToInt() / 10.0) }
                    Text(
                        text = buildString {
                            append("Transcode: ${transcode.videoCodec ?: "?"}/${transcode.audioCodec ?: "?"} (${transcode.container ?: "?"})")
                            if (mbps != null) append(" • $mbps Mbps")
                            if (transcode.transcodeReasons.isNotEmpty()) append(" • ${transcode.transcodeReasons.joinToString()}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.Gold
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (item != null && s.supportsRemoteControl) {
                    if (isPaused) {
                        EstuaryActionButton("Pokračovat", isPrimary = true, onClick = { onUnpause(s) })
                    } else {
                        EstuaryActionButton("Pauza", isPrimary = false, onClick = { onPause(s) })
                    }
                    EstuaryActionButton("Zastavit", isPrimary = false, onClick = { onStop(s) })
                }
                if (s.supportsRemoteControl) {
                    EstuaryActionButton("Poslat zprávu", isPrimary = false, onClick = { messageTarget = s })
                }
            }
        }
    }

    messageTarget?.let { target ->
        var header by remember { mutableStateOf("Zpráva od správce") }
        var body by remember { mutableStateOf("") }
        val colors = adminFieldColors()
        AlertDialog(
            onDismissRequest = { messageTarget = null },
            containerColor = EstuaryColors.Surface,
            titleContentColor = EstuaryColors.TextPrimary,
            title = { Text("Zpráva pro ${target.deviceName.ifBlank { target.client }}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EstuaryTextInput(
                        value = header,
                        onValueChange = { header = it },
                        label = "Nadpis",
                        colors = colors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    EstuaryTextInput(
                        value = body,
                        onValueChange = { body = it },
                        label = "Text zprávy",
                        placeholder = "Např. Za 5 min restart serveru",
                        colors = colors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                EstuaryActionButton(
                    text = "Odeslat",
                    isPrimary = true,
                    onClick = {
                        if (body.isNotBlank()) {
                            onSendMessage(target, header, body)
                            messageTarget = null
                        }
                    }
                )
            },
            dismissButton = {
                EstuaryActionButton("Zrušit", isPrimary = false, onClick = { messageTarget = null })
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibrariesTabContent(
    folders: List<EmbyVirtualFolder>,
    onScanAll: () -> Unit,
    onScanFolder: (EmbyVirtualFolder) -> Unit,
    onAddLibrary: (name: String, collectionType: String, path: String) -> Unit,
    onRequestRemoveLibrary: (name: String) -> Unit,
    onAddPath: (libName: String, path: String) -> Unit,
    onRequestRemovePath: (libName: String, path: String) -> Unit
) {
    var showAddLibDialog by remember { mutableStateOf(false) }
    var addPathTargetLib by remember { mutableStateOf<String?>(null) }

    SettingsCard(title = "Správa knihoven") {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EstuaryActionButton("Skenovat vše", isPrimary = true, onClick = onScanAll)
            EstuaryActionButton("Přidat knihovnu", isPrimary = false, onClick = { showAddLibDialog = true })
        }
    }

    folders.forEach { lib ->
        SettingsCard(title = "${lib.name} (${lib.collectionType ?: "mixed"})") {
            if (!lib.refreshStatus.isNullOrBlank() && lib.refreshStatus != "Idle") {
                Text(
                    text = "Skenování: ${lib.refreshStatus} ${lib.refreshProgress?.let { "(${it.roundToInt()} %)" }.orEmpty()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = EstuaryColors.AccentBright
                )
            }
            if (lib.locations.isEmpty()) {
                Text("Žádné složky", style = MaterialTheme.typography.bodySmall, color = EstuaryColors.TextSecondary)
            } else {
                lib.locations.forEach { loc ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = loc,
                            style = MaterialTheme.typography.bodySmall,
                            color = EstuaryColors.TextPrimary,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        EstuaryActionButton("Odebrat", isPrimary = false, onClick = {
                            onRequestRemovePath(lib.name, loc)
                        })
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!lib.itemId.isNullOrBlank()) {
                    EstuaryActionButton("Skenovat", isPrimary = true, onClick = { onScanFolder(lib) })
                }
                EstuaryActionButton("Přidat složku", isPrimary = false, onClick = { addPathTargetLib = lib.name })
                EstuaryActionButton("Smazat knihovnu", isPrimary = false, onClick = { onRequestRemoveLibrary(lib.name) })
            }
        }
    }

    if (showAddLibDialog) {
        var name by remember { mutableStateOf("") }
        var type by remember { mutableStateOf("movies") }
        var path by remember { mutableStateOf("") }
        val colors = adminFieldColors()
        val types = listOf("movies" to "Filmy", "tvshows" to "Seriály", "music" to "Hudba", "homevideos" to "Domácí videa", "books" to "Knihy")
        AlertDialog(
            onDismissRequest = { showAddLibDialog = false },
            containerColor = EstuaryColors.Surface,
            titleContentColor = EstuaryColors.TextPrimary,
            title = { Text("Přidat knihovnu") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EstuaryTextInput(
                        value = name,
                        onValueChange = { name = it },
                        label = "Název knihovny",
                        placeholder = "Např. Filmy 4K",
                        colors = colors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        types.forEach { (code, label) ->
                            EstuaryActionButton(
                                text = label,
                                isPrimary = type == code,
                                onClick = { type = code }
                            )
                        }
                    }
                    EstuaryTextInput(
                        value = path,
                        onValueChange = { path = it },
                        label = "Cesta na serveru (volitelné)",
                        placeholder = "/media/movies nebo D:\\Filmy",
                        colors = colors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                EstuaryActionButton("Přidat", isPrimary = true, onClick = {
                    if (name.isNotBlank()) {
                        onAddLibrary(name, type, path)
                        showAddLibDialog = false
                    }
                })
            },
            dismissButton = {
                EstuaryActionButton("Zrušit", isPrimary = false, onClick = { showAddLibDialog = false })
            }
        )
    }

    addPathTargetLib?.let { libName ->
        var path by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addPathTargetLib = null },
            containerColor = EstuaryColors.Surface,
            titleContentColor = EstuaryColors.TextPrimary,
            title = { Text("Přidat složku do „$libName“") },
            text = {
                EstuaryTextInput(
                    value = path,
                    onValueChange = { path = it },
                    label = "Cesta na disku serveru",
                    placeholder = "/mnt/data/filmy",
                    colors = adminFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                EstuaryActionButton("Přidat", isPrimary = true, onClick = {
                    if (path.isNotBlank()) {
                        onAddPath(libName, path)
                        addPathTargetLib = null
                    }
                })
            },
            dismissButton = {
                EstuaryActionButton("Zrušit", isPrimary = false, onClick = { addPathTargetLib = null })
            }
        )
    }
}

@Composable
private fun TasksTabContent(
    tasks: List<EmbyScheduledTask>,
    onStart: (EmbyScheduledTask) -> Unit,
    onStop: (EmbyScheduledTask) -> Unit
) {
    val grouped = remember(tasks) { tasks.groupBy { it.category.ifBlank { "Ostatní" } } }
    if (grouped.isEmpty()) {
        SettingsCard(title = "Plánované úlohy") {
            Text("Žádné úlohy.", style = MaterialTheme.typography.bodyMedium, color = EstuaryColors.TextSecondary)
        }
        return
    }
    grouped.forEach { (category, list) ->
        SettingsCard(title = category) {
            list.forEachIndexed { idx, task ->
                val isRunning = task.state.equals("Running", ignoreCase = true)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = task.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = EstuaryColors.TextPrimary
                            )
                            if (task.description.isNotBlank()) {
                                Text(
                                    text = task.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EstuaryColors.TextSecondary
                                )
                            }
                            task.lastExecutionResult?.let { last ->
                                val statusColor = if (last.status.equals("Completed", ignoreCase = true)) {
                                    EstuaryColors.Success
                                } else {
                                    EstuaryColors.Gold
                                }
                                Text(
                                    text = "Poslední: ${last.status ?: "?"}${last.endTimeUtc?.take(16)?.replace('T', ' ')?.let { " • $it" }.orEmpty()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor
                                )
                            }
                        }
                        if (isRunning) {
                            EstuaryActionButton("Zastavit", isPrimary = false, onClick = { onStop(task) })
                        } else {
                            EstuaryActionButton("Spustit", isPrimary = true, onClick = { onStart(task) })
                        }
                    }
                    if (isRunning) {
                        val pct = ((task.currentProgressPercentage ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { pct },
                            modifier = Modifier.fillMaxWidth(),
                            color = EstuaryColors.AccentBright,
                            trackColor = EstuaryColors.SurfaceElevated
                        )
                    }
                }
                if (idx < list.lastIndex) {
                    HorizontalDivider(color = EstuaryColors.BorderSubtle)
                }
            }
        }
    }
}

