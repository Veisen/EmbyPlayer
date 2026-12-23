package cz.embyplayer.state

import androidx.compose.runtime.Immutable
import cz.embyplayer.emby.EmbyApiClient
import cz.embyplayer.emby.addMediaPath
import cz.embyplayer.emby.addVirtualFolder
import cz.embyplayer.emby.createApiKey
import cz.embyplayer.emby.createEmbyUser
import cz.embyplayer.emby.deleteEmbyUser
import cz.embyplayer.emby.getActiveSessions
import cz.embyplayer.emby.getActivityLog
import cz.embyplayer.emby.getAllUsersForAdmin
import cz.embyplayer.emby.getApiKeys
import cz.embyplayer.emby.getLogFileTail
import cz.embyplayer.emby.getLogFiles
import cz.embyplayer.emby.getPlugins
import cz.embyplayer.emby.getScheduledTasks
import cz.embyplayer.emby.getServerConfigRaw
import cz.embyplayer.emby.getSystemInfo
import cz.embyplayer.emby.getVirtualFolders
import cz.embyplayer.emby.refreshAllLibraries
import cz.embyplayer.emby.refreshLibraryItem
import cz.embyplayer.emby.removeMediaPath
import cz.embyplayer.emby.removeVirtualFolder
import cz.embyplayer.emby.restartServer
import cz.embyplayer.emby.revokeApiKey
import cz.embyplayer.emby.sendSessionMessage
import cz.embyplayer.emby.sendSessionPlaystateCommand
import cz.embyplayer.emby.shutdownServer
import cz.embyplayer.emby.startScheduledTask
import cz.embyplayer.emby.stopScheduledTask
import cz.embyplayer.emby.updateEmbyUserPassword
import cz.embyplayer.emby.updateEmbyUserPolicyRaw
import cz.embyplayer.emby.updateServerConfigRaw
import cz.embyplayer.model.EmbyActivityLogEntry
import cz.embyplayer.model.EmbyAdminUserSummary
import cz.embyplayer.model.EmbyApiKeyInfo
import cz.embyplayer.model.EmbyLogFile
import cz.embyplayer.model.EmbyPluginInfo
import cz.embyplayer.model.EmbyScheduledTask
import cz.embyplayer.model.EmbyServerConfigBundle
import cz.embyplayer.model.EmbySessionInfo
import cz.embyplayer.model.EmbySystemInfo
import cz.embyplayer.model.EmbyVirtualFolder
import cz.embyplayer.model.ServerSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

enum class ServerAdminTab(val label: String) {
    OVERVIEW("Přehled"),
    SESSIONS("Relace"),
    LIBRARIES("Knihovny"),
    TASKS("Úlohy"),
    USERS("Uživatelé"),
    CONFIG("Konfigurace"),
    LOGS("Aktivita & logy"),
    PLUGINS_KEYS("Pluginy & klíče")
}

@Immutable
data class ServerAdminUiState(
    val selectedTab: ServerAdminTab = ServerAdminTab.OVERVIEW,
    val isLoading: Boolean = false,
    val statusMessage: String? = null,
    val isStatusError: Boolean = false,
    val systemInfo: EmbySystemInfo? = null,
    val activeSessions: List<EmbySessionInfo> = emptyList(),
    val virtualFolders: List<EmbyVirtualFolder> = emptyList(),
    val scheduledTasks: List<EmbyScheduledTask> = emptyList(),
    val users: List<EmbyAdminUserSummary> = emptyList(),
    val configBundle: EmbyServerConfigBundle? = null,
    val activityLog: List<EmbyActivityLogEntry> = emptyList(),
    val logFiles: List<EmbyLogFile> = emptyList(),
    val selectedLogName: String? = null,
    val selectedLogContent: String? = null,
    val isLoadingLogContent: Boolean = false,
    val plugins: List<EmbyPluginInfo> = emptyList(),
    val apiKeys: List<EmbyApiKeyInfo> = emptyList()
)

class ServerAdminController(
    private val apiClient: EmbyApiClient,
    private val scope: CoroutineScope,
    private val sessionProvider: () -> ServerSession?,
    private val onLibrariesChanged: () -> Unit = {}
) {
    private val _state = MutableStateFlow(ServerAdminUiState())
    val state: StateFlow<ServerAdminUiState> = _state.asStateFlow()

    fun reset() {
        _state.value = ServerAdminUiState()
    }

    fun selectTab(tab: ServerAdminTab) {
        _state.update { it.copy(selectedTab = tab, statusMessage = null, isStatusError = false) }
        refreshTab(tab)
    }

    fun dismissStatus() {
        _state.update { it.copy(statusMessage = null, isStatusError = false) }
    }

    fun refreshCurrentTab() {
        refreshTab(_state.value.selectedTab)
    }

    fun refreshTab(tab: ServerAdminTab = _state.value.selectedTab) {
        val session = sessionProvider() ?: return
        scope.launch {
            _state.update { it.copy(isLoading = true) }
            runCatching {
                when (tab) {
                    ServerAdminTab.OVERVIEW -> coroutineScope {
                        val info = async { apiClient.getSystemInfo(session) }
                        val sessions = async { runCatching { apiClient.getActiveSessions(session) }.getOrDefault(emptyList()) }
                        val tasks = async { runCatching { apiClient.getScheduledTasks(session) }.getOrDefault(emptyList()) }
                        val folders = async { runCatching { apiClient.getVirtualFolders(session) }.getOrDefault(emptyList()) }
                        _state.update {
                            it.copy(
                                systemInfo = info.await(),
                                activeSessions = sessions.await(),
                                scheduledTasks = tasks.await(),
                                virtualFolders = folders.await()
                            )
                        }
                    }
                    ServerAdminTab.SESSIONS -> {
                        val list = apiClient.getActiveSessions(session)
                        _state.update { it.copy(activeSessions = list) }
                    }
                    ServerAdminTab.LIBRARIES -> {
                        val folders = apiClient.getVirtualFolders(session)
                        _state.update { it.copy(virtualFolders = folders) }
                    }
                    ServerAdminTab.TASKS -> {
                        val tasks = apiClient.getScheduledTasks(session)
                        _state.update { it.copy(scheduledTasks = tasks) }
                    }
                    ServerAdminTab.USERS -> coroutineScope {
                        val usersDeferred = async { apiClient.getAllUsersForAdmin(session) }
                        val foldersDeferred = async { runCatching { apiClient.getVirtualFolders(session) }.getOrDefault(_state.value.virtualFolders) }
                        _state.update {
                            it.copy(
                                users = usersDeferred.await(),
                                virtualFolders = foldersDeferred.await()
                            )
                        }
                    }
                    ServerAdminTab.CONFIG -> coroutineScope {
                        val main = async { apiClient.getServerConfigRaw(session) }
                        val enc = async { runCatching { apiClient.getServerConfigRaw(session, "encoding") }.getOrNull() }
                        val net = async { runCatching { apiClient.getServerConfigRaw(session, "network") }.getOrNull() }
                        _state.update {
                            it.copy(
                                configBundle = EmbyServerConfigBundle(
                                    mainRaw = main.await(),
                                    encodingRaw = enc.await(),
                                    networkRaw = net.await()
                                )
                            )
                        }
                    }
                    ServerAdminTab.LOGS -> coroutineScope {
                        val activity = async { runCatching { apiClient.getActivityLog(session, limit = 50) }.getOrDefault(emptyList()) }
                        val files = async { runCatching { apiClient.getLogFiles(session) }.getOrDefault(emptyList()) }
                        _state.update {
                            it.copy(
                                activityLog = activity.await(),
                                logFiles = files.await()
                            )
                        }
                    }
                    ServerAdminTab.PLUGINS_KEYS -> coroutineScope {
                        val plugins = async { runCatching { apiClient.getPlugins(session) }.getOrDefault(emptyList()) }
                        val keys = async { runCatching { apiClient.getApiKeys(session) }.getOrDefault(emptyList()) }
                        _state.update {
                            it.copy(
                                plugins = plugins.await(),
                                apiKeys = keys.await()
                            )
                        }
                    }
                }
            }.onSuccess {
                _state.update { it.copy(isLoading = false) }
            }.onFailure { err ->
                setError("Chyba načítání: ${err.message ?: err}")
            }
        }
    }

    // --- System actions ---
    fun triggerLibraryScanAll() = runAction("Skenování všech knihoven bylo spuštěno.") { session ->
        apiClient.refreshAllLibraries(session)
        onLibrariesChanged()
    }

    fun triggerRestartServer() = runAction("Příkaz k restartu serveru byl odeslán.") { session ->
        apiClient.restartServer(session)
    }

    fun triggerShutdownServer() = runAction("Příkaz k vypnutí serveru byl odeslán.") { session ->
        apiClient.shutdownServer(session)
    }

    // --- Sessions actions ---
    fun controlSession(sessionId: String, command: String, label: String) =
        runAction("Příkaz „$label“ odeslán.") { session ->
            apiClient.sendSessionPlaystateCommand(session, sessionId, command)
            val list = apiClient.getActiveSessions(session)
            _state.update { it.copy(activeSessions = list) }
        }

    fun sendMessageToSession(sessionId: String, header: String, text: String) =
        runAction("Zpráva byla odeslána na zařízení.") { session ->
            apiClient.sendSessionMessage(session, sessionId, header.ifBlank { "Emby správce" }, text)
        }

    // --- Libraries actions ---
    fun scanLibraryItem(itemId: String, name: String) =
        runAction("Skenování knihovny „$name“ bylo spuštěno.") { session ->
            apiClient.refreshLibraryItem(session, itemId)
        }

    fun addLibrary(name: String, collectionType: String, path: String) =
        runAction("Knihovna „$name“ byla přidána.") { session ->
            apiClient.addVirtualFolder(session, name.trim(), collectionType, path.trim().takeIf { it.isNotEmpty() })
            _state.update { it.copy(virtualFolders = apiClient.getVirtualFolders(session)) }
            onLibrariesChanged()
        }

    fun removeLibrary(name: String) =
        runAction("Knihovna „$name“ byla odebrána.") { session ->
            apiClient.removeVirtualFolder(session, name)
            _state.update { it.copy(virtualFolders = apiClient.getVirtualFolders(session)) }
            onLibrariesChanged()
        }

    fun addPathToLibrary(libraryName: String, path: String) =
        runAction("Složka přidána do „$libraryName“.") { session ->
            apiClient.addMediaPath(session, libraryName, path.trim())
            _state.update { it.copy(virtualFolders = apiClient.getVirtualFolders(session)) }
        }

    fun removePathFromLibrary(libraryName: String, path: String) =
        runAction("Složka odebrána z „$libraryName“.") { session ->
            apiClient.removeMediaPath(session, libraryName, path)
            _state.update { it.copy(virtualFolders = apiClient.getVirtualFolders(session)) }
        }

    // --- Scheduled Tasks ---
    fun startTask(taskId: String, name: String) =
        runAction("Úloha „$name“ spuštěna.") { session ->
            apiClient.startScheduledTask(session, taskId)
            _state.update { it.copy(scheduledTasks = apiClient.getScheduledTasks(session)) }
        }

    fun stopTask(taskId: String, name: String) =
        runAction("Úloha „$name“ zastavena.") { session ->
            apiClient.stopScheduledTask(session, taskId)
            _state.update { it.copy(scheduledTasks = apiClient.getScheduledTasks(session)) }
        }

    // --- Users ---
    fun createUser(name: String) =
        runAction("Uživatel „${name.trim()}“ vytvořen.") { session ->
            apiClient.createEmbyUser(session, name.trim())
            _state.update { it.copy(users = apiClient.getAllUsersForAdmin(session)) }
        }

    fun deleteUser(userId: String, name: String) =
        runAction("Uživatel „$name“ byl smazán.") { session ->
            apiClient.deleteEmbyUser(session, userId)
            _state.update { it.copy(users = apiClient.getAllUsersForAdmin(session)) }
        }

    fun updateUserPolicy(userId: String, name: String, updatedPolicy: JsonObject) =
        runAction("Oprávnění pro „$name“ uložena.") { session ->
            apiClient.updateEmbyUserPolicyRaw(session, userId, updatedPolicy)
            _state.update { it.copy(users = apiClient.getAllUsersForAdmin(session)) }
        }

    fun updateUserPassword(userId: String, name: String, newPassword: String, reset: Boolean = false) =
        runAction(if (reset) "Heslo pro „$name“ bylo vymazáno." else "Heslo pro „$name“ bylo změněno.") { session ->
            if (reset) {
                apiClient.updateEmbyUserPassword(session, userId, resetPassword = true)
            } else {
                apiClient.updateEmbyUserPassword(session, userId, newPw = newPassword)
            }
            _state.update { it.copy(users = apiClient.getAllUsersForAdmin(session)) }
        }

    // --- Server config ---
    fun saveMainConfig(updated: JsonObject) =
        runAction("Základní nastavení serveru uloženo.") { session ->
            apiClient.updateServerConfigRaw(session, updated)
            val bundle = _state.value.configBundle
            _state.update { it.copy(configBundle = bundle?.copy(mainRaw = updated) ?: EmbyServerConfigBundle(updated)) }
        }

    fun saveEncodingConfig(updated: JsonObject) =
        runAction("Nastavení transkódování uloženo.") { session ->
            apiClient.updateServerConfigRaw(session, updated, key = "encoding")
            val bundle = _state.value.configBundle
            _state.update { it.copy(configBundle = bundle?.copy(encodingRaw = updated)) }
        }

    fun saveNetworkConfig(updated: JsonObject) =
        runAction("Síťové nastavení uloženo (některé změny vyžadují restart).") { session ->
            apiClient.updateServerConfigRaw(session, updated, key = "network")
            val bundle = _state.value.configBundle
            _state.update { it.copy(configBundle = bundle?.copy(networkRaw = updated)) }
        }

    // --- Logs ---
    fun loadLogFile(name: String) {
        val session = sessionProvider() ?: return
        scope.launch {
            _state.update { it.copy(selectedLogName = name, isLoadingLogContent = true, selectedLogContent = null) }
            runCatching { apiClient.getLogFileTail(session, name) }
                .onSuccess { text ->
                    _state.update { it.copy(selectedLogContent = text, isLoadingLogContent = false) }
                }
                .onFailure { err ->
                    _state.update { it.copy(isLoadingLogContent = false) }
                    setError("Nepodařilo se načíst log: ${err.message ?: err}")
                }
        }
    }

    fun closeLogViewer() {
        _state.update { it.copy(selectedLogName = null, selectedLogContent = null, isLoadingLogContent = false) }
    }

    // --- API keys ---
    fun createApiKey(appName: String) =
        runAction("API klíč pro „${appName.trim()}“ vytvořen.") { session ->
            apiClient.createApiKey(session, appName.trim())
            _state.update { it.copy(apiKeys = apiClient.getApiKeys(session)) }
        }

    fun revokeApiKey(token: String, appName: String) =
        runAction("API klíč „$appName“ byl zrušen.") { session ->
            apiClient.revokeApiKey(session, token)
            _state.update { it.copy(apiKeys = apiClient.getApiKeys(session)) }
        }

    private fun runAction(successMessage: String, block: suspend (ServerSession) -> Unit) {
        val session = sessionProvider() ?: return
        scope.launch {
            _state.update { it.copy(isLoading = true, statusMessage = null, isStatusError = false) }
            runCatching { block(session) }
                .onSuccess {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            statusMessage = successMessage,
                            isStatusError = false
                        )
                    }
                }
                .onFailure { err ->
                    setError("Operace selhala: ${err.message ?: err}")
                }
        }
    }

    private fun setError(message: String) {
        _state.update {
            it.copy(
                isLoading = false,
                statusMessage = message,
                isStatusError = true
            )
        }
    }
}
