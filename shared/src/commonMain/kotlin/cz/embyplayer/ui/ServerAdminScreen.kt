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
import cz.embyplayer.i18n.LocalAppStrings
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
    val sa = LocalAppStrings.current.serverAdmin
    val common = LocalAppStrings.current.common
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
                    text = sa.title,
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
                    text = common.refresh,
                    isPrimary = false,
                    onClick = { controller.refreshCurrentTab() }
                )
                EstuaryActionButton(
                    text = common.back,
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
                    val tabLabel = when (tab) {
                        ServerAdminTab.OVERVIEW -> sa.tabOverview
                        ServerAdminTab.SESSIONS -> sa.tabSessions
                        ServerAdminTab.LIBRARIES -> sa.tabLibraries
                        ServerAdminTab.TASKS -> sa.tabTasks
                        ServerAdminTab.USERS -> sa.tabUsers
                        ServerAdminTab.CONFIG -> sa.tabConfig
                        ServerAdminTab.LOGS -> sa.tabLogs
                        ServerAdminTab.PLUGINS_KEYS -> sa.tabPluginsKeys
                    }
                    Text(
                        text = tabLabel,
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
                        title = sa.restartServerTitle,
                        message = sa.restartServerMsg,
                        confirmLabel = sa.restart,
                        onConfirm = { controller.triggerRestartServer() }
                    )
                },
                onRequestShutdown = {
                    confirmSpec = ConfirmDialogSpec(
                        title = sa.shutdownServerTitle,
                        message = sa.shutdownServerMsg,
                        confirmLabel = sa.shutdown,
                        onConfirm = { controller.triggerShutdownServer() }
                    )
                }
            )
            ServerAdminTab.SESSIONS -> SessionsTabContent(
                sessions = state.activeSessions,
                onPause = { s -> controller.controlSession(s.id, "Pause", sa.pause) },
                onUnpause = { s -> controller.controlSession(s.id, "Unpause", sa.resume) },
                onStop = { s -> controller.controlSession(s.id, "Stop", sa.stop) },
                onSendMessage = { s, header, text -> controller.sendMessageToSession(s.id, header, text) }
            )
            ServerAdminTab.LIBRARIES -> LibrariesTabContent(
                folders = state.virtualFolders,
                onScanAll = { controller.triggerLibraryScanAll() },
                onScanFolder = { f -> f.itemId?.let { controller.scanLibraryItem(it, f.name) } },
                onAddLibrary = { name, type, path -> controller.addLibrary(name, type, path) },
                onRequestRemoveLibrary = { name ->
                    confirmSpec = ConfirmDialogSpec(
                        title = sa.removeLibTitle(name),
                        message = sa.removeLibMsg,
                        confirmLabel = sa.remove,
                        onConfirm = { controller.removeLibrary(name) }
                    )
                },
                onAddPath = { libName, path -> controller.addPathToLibrary(libName, path) },
                onRequestRemovePath = { libName, path ->
                    confirmSpec = ConfirmDialogSpec(
                        title = sa.removePathTitle(libName),
                        message = sa.pathLabel(path),
                        confirmLabel = sa.remove,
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
                        title = sa.deleteUserTitle(u.name),
                        message = sa.deleteUserMsg,
                        confirmLabel = sa.delete,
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
                        title = sa.revokeKeyTitle(key.appName),
                        message = sa.revokeKeyMsg,
                        confirmLabel = sa.revoke,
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
                    text = common.cancel,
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
    val sa = LocalAppStrings.current.serverAdmin
    val playingCount = activeSessions.count { it.nowPlayingItem != null }
    val runningTasks = scheduledTasks.count { it.state.equals("Running", ignoreCase = true) }

    SettingsCard(title = sa.quickActionsTitle) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EstuaryActionButton(text = sa.scanAllLibraries, isPrimary = true, onClick = onScanAll)
            EstuaryActionButton(text = sa.restartServer, isPrimary = false, onClick = onRequestRestart)
            EstuaryActionButton(text = sa.shutdownServer, isPrimary = false, onClick = onRequestShutdown)
        }
        if (systemInfo?.hasPendingRestart == true) {
            Text(
                text = sa.pendingRestart,
                style = MaterialTheme.typography.bodySmall,
                color = EstuaryColors.Gold
            )
        }
        if (systemInfo?.hasUpdateAvailable == true) {
            Text(
                text = sa.updateAvailable,
                style = MaterialTheme.typography.bodySmall,
                color = EstuaryColors.AccentBright
            )
        }
    }

    SettingsCard(title = sa.summaryTitle) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AdminStatChip(sa.activeSessionsStat, sa.activeSessionsValue(activeSessions.size, playingCount))
            AdminStatChip(sa.librariesStat, virtualFolders.size.toString())
            AdminStatChip(sa.runningTasksStat, "$runningTasks / ${scheduledTasks.size}")
        }
    }

    if (systemInfo != null) {
        SettingsCard(title = sa.sysInfoTitle) {
            AdminInfoRow(sa.serverName, systemInfo.serverName)
            AdminInfoRow(sa.version, systemInfo.version)
            AdminInfoRow(sa.os, "${systemInfo.operatingSystemDisplayName.ifBlank { systemInfo.operatingSystem }} (${systemInfo.systemArchitecture})")
            AdminInfoRow(sa.lanAddress, "${systemInfo.localAddress} (HTTP ${systemInfo.httpServerPortNumber})")
            if (systemInfo.wanAddress.isNotBlank()) {
                AdminInfoRow(sa.wanAddress, systemInfo.wanAddress)
            }
            if (systemInfo.supportsHttps) {
                AdminInfoRow(sa.httpsPort, systemInfo.httpsPortNumber.toString())
            }
            HorizontalDivider(color = EstuaryColors.BorderSubtle)
            AdminInfoRow(sa.programData, systemInfo.programDataPath)
            AdminInfoRow(sa.cache, systemInfo.cachePath)
            AdminInfoRow(sa.transcodingTemp, systemInfo.transcodingTempPath)
            AdminInfoRow(sa.logs, systemInfo.logPath)
            AdminInfoRow(sa.metadata, systemInfo.internalMetadataPath)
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
    val sa = LocalAppStrings.current.serverAdmin
    val common = LocalAppStrings.current.common
    var messageTarget by remember { mutableStateOf<EmbySessionInfo?>(null) }

    if (sessions.isEmpty()) {
        SettingsCard(title = sa.activeSessionsTitle) {
            Text(sa.noActiveSessions, style = MaterialTheme.typography.bodyMedium, color = EstuaryColors.TextSecondary)
        }
        return
    }

    sessions.forEach { s ->
        val item = s.nowPlayingItem
        val isPaused = s.playState?.isPaused == true
        val transcode = s.transcodingInfo
        val methodLabel = when {
            transcode != null -> sa.transcoding
            item != null -> s.playState?.playMethod ?: "Direct Play"
            else -> sa.idle
        }

        SettingsCard(title = "${s.userName ?: sa.userFallback} • ${s.deviceName.ifBlank { s.client }}") {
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
                    text = (if (isPaused) sa.pausedPrefix else sa.playingPrefix) + subtitle,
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
                        EstuaryActionButton(sa.resume, isPrimary = true, onClick = { onUnpause(s) })
                    } else {
                        EstuaryActionButton(sa.pause, isPrimary = false, onClick = { onPause(s) })
                    }
                    EstuaryActionButton(sa.stop, isPrimary = false, onClick = { onStop(s) })
                }
                if (s.supportsRemoteControl) {
                    EstuaryActionButton(sa.sendMessage, isPrimary = false, onClick = { messageTarget = s })
                }
            }
        }
    }

    messageTarget?.let { target ->
        var header by remember { mutableStateOf(sa.defaultMsgHeader) }
        var body by remember { mutableStateOf("") }
        val colors = adminFieldColors()
        AlertDialog(
            onDismissRequest = { messageTarget = null },
            containerColor = EstuaryColors.Surface,
            titleContentColor = EstuaryColors.TextPrimary,
            title = { Text(sa.msgForDevice(target.deviceName.ifBlank { target.client })) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EstuaryTextInput(
                        value = header,
                        onValueChange = { header = it },
                        label = sa.msgHeaderLabel,
                        colors = colors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    EstuaryTextInput(
                        value = body,
                        onValueChange = { body = it },
                        label = sa.msgBodyLabel,
                        placeholder = sa.msgBodyPlaceholder,
                        colors = colors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                EstuaryActionButton(
                    text = sa.send,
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
                EstuaryActionButton(common.cancel, isPrimary = false, onClick = { messageTarget = null })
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
    val sa = LocalAppStrings.current.serverAdmin
    val common = LocalAppStrings.current.common
    var showAddLibDialog by remember { mutableStateOf(false) }
    var addPathTargetLib by remember { mutableStateOf<String?>(null) }

    SettingsCard(title = sa.libMgmtTitle) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EstuaryActionButton(sa.scanAll, isPrimary = true, onClick = onScanAll)
            EstuaryActionButton(sa.addLibrary, isPrimary = false, onClick = { showAddLibDialog = true })
        }
    }

    folders.forEach { lib ->
        SettingsCard(title = "${lib.name} (${lib.collectionType ?: "mixed"})") {
            if (!lib.refreshStatus.isNullOrBlank() && lib.refreshStatus != "Idle") {
                Text(
                    text = sa.scanningStatus(lib.refreshStatus, lib.refreshProgress?.let { "(${it.roundToInt()} %)" }.orEmpty()),
                    style = MaterialTheme.typography.bodySmall,
                    color = EstuaryColors.AccentBright
                )
            }
            if (lib.locations.isEmpty()) {
                Text(sa.noFolders, style = MaterialTheme.typography.bodySmall, color = EstuaryColors.TextSecondary)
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
                        EstuaryActionButton(sa.remove, isPrimary = false, onClick = {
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
                    EstuaryActionButton(sa.scan, isPrimary = true, onClick = { onScanFolder(lib) })
                }
                EstuaryActionButton(sa.addFolder, isPrimary = false, onClick = { addPathTargetLib = lib.name })
                EstuaryActionButton(sa.deleteLibrary, isPrimary = false, onClick = { onRequestRemoveLibrary(lib.name) })
            }
        }
    }

    if (showAddLibDialog) {
        var name by remember { mutableStateOf("") }
        var type by remember { mutableStateOf("movies") }
        var path by remember { mutableStateOf("") }
        val colors = adminFieldColors()
        val types = listOf("movies" to sa.typeMovies, "tvshows" to sa.typeSeries, "music" to sa.typeMusic, "homevideos" to sa.typeHomeVideos, "books" to sa.typeBooks)
        AlertDialog(
            onDismissRequest = { showAddLibDialog = false },
            containerColor = EstuaryColors.Surface,
            titleContentColor = EstuaryColors.TextPrimary,
            title = { Text(sa.addLibrary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EstuaryTextInput(
                        value = name,
                        onValueChange = { name = it },
                        label = sa.libNameLabel,
                        placeholder = sa.libNamePlaceholder,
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
                        label = sa.serverPathOptional,
                        placeholder = sa.serverPathPlaceholder,
                        colors = colors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                EstuaryActionButton(sa.add, isPrimary = true, onClick = {
                    if (name.isNotBlank()) {
                        onAddLibrary(name, type, path)
                        showAddLibDialog = false
                    }
                })
            },
            dismissButton = {
                EstuaryActionButton(common.cancel, isPrimary = false, onClick = { showAddLibDialog = false })
            }
        )
    }

    addPathTargetLib?.let { libName ->
        var path by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addPathTargetLib = null },
            containerColor = EstuaryColors.Surface,
            titleContentColor = EstuaryColors.TextPrimary,
            title = { Text(sa.addFolderToTitle(libName)) },
            text = {
                EstuaryTextInput(
                    value = path,
                    onValueChange = { path = it },
                    label = sa.serverDiskPath,
                    placeholder = "/mnt/data/filmy",
                    colors = adminFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                EstuaryActionButton(sa.add, isPrimary = true, onClick = {
                    if (path.isNotBlank()) {
                        onAddPath(libName, path)
                        addPathTargetLib = null
                    }
                })
            },
            dismissButton = {
                EstuaryActionButton(common.cancel, isPrimary = false, onClick = { addPathTargetLib = null })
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
    val sa = LocalAppStrings.current.serverAdmin
    val grouped = remember(tasks, sa.otherCategory) { tasks.groupBy { it.category.ifBlank { sa.otherCategory } } }
    if (grouped.isEmpty()) {
        SettingsCard(title = sa.scheduledTasksTitle) {
            Text(sa.noTasks, style = MaterialTheme.typography.bodyMedium, color = EstuaryColors.TextSecondary)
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
                                    text = sa.lastRunPrefix(
                                        last.status ?: "?",
                                        last.endTimeUtc?.take(16)?.replace('T', ' ')?.let { " • $it" }.orEmpty()
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor
                                )
                            }
                        }
                        if (isRunning) {
                            EstuaryActionButton(sa.stop, isPrimary = false, onClick = { onStop(task) })
                        } else {
                            EstuaryActionButton(sa.start, isPrimary = true, onClick = { onStart(task) })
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

