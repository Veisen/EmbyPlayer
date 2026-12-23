package cz.embyplayer.desktop

import cz.embyplayer.model.AiAssistantSettings
import cz.embyplayer.model.AudioPassthroughSettings
import cz.embyplayer.model.PlaybackSettings
import cz.embyplayer.model.ServerSession
import cz.embyplayer.storage.PreferencesStorage
import cz.embyplayer.youtube.YouTubeLocalState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
private data class DesktopConfigFile(
    val session: ServerSession? = null,
    val savedSessions: List<ServerSession> = emptyList(),
    val audioSettings: AudioPassthroughSettings = AudioPassthroughSettings(),
    val playbackSettings: PlaybackSettings = PlaybackSettings(),
    val aiSettings: AiAssistantSettings = AiAssistantSettings(),
    val youTubeState: YouTubeLocalState = YouTubeLocalState(),
    val startFullscreen: Boolean = true
)

class DesktopPreferencesStorage : PreferencesStorage {

    private val fileLock = Any()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val configFile: File by lazy {
        val dir = File(System.getProperty("user.home"), ".embyplayer")
        if (!dir.exists()) dir.mkdirs()
        File(dir, "config.json")
    }

    private fun readConfigSync(): DesktopConfigFile = synchronized(fileLock) {
        if (!configFile.exists()) return@synchronized DesktopConfigFile()
        runCatching {
            json.decodeFromString<DesktopConfigFile>(configFile.readText())
        }.getOrDefault(DesktopConfigFile())
    }

    private fun writeConfigSync(transform: (DesktopConfigFile) -> DesktopConfigFile) = synchronized(fileLock) {
        val current = readConfigSync()
        val updated = transform(current)
        runCatching {
            configFile.parentFile?.mkdirs()
            configFile.writeText(json.encodeToString(updated))
        }
    }

    fun loadStartFullscreenBlocking(): Boolean = readConfigSync().startFullscreen

    fun saveStartFullscreenBlocking(fullscreen: Boolean) {
        writeConfigSync { it.copy(startFullscreen = fullscreen) }
    }

    private suspend fun readConfig(): DesktopConfigFile = withContext(Dispatchers.IO) {
        readConfigSync()
    }

    private suspend fun writeConfig(transform: (DesktopConfigFile) -> DesktopConfigFile) {
        withContext(Dispatchers.IO) {
            writeConfigSync(transform)
        }
    }

    override suspend fun loadSession(): ServerSession? = readConfig().session

    override suspend fun saveSession(session: ServerSession?) {
        writeConfig { it.copy(session = session) }
    }

    override suspend fun loadSavedSessions(): List<ServerSession> = readConfig().savedSessions

    override suspend fun saveSavedSessions(sessions: List<ServerSession>) {
        writeConfig { it.copy(savedSessions = sessions) }
    }

    override suspend fun loadAudioSettings(): AudioPassthroughSettings = readConfig().audioSettings

    override suspend fun saveAudioSettings(settings: AudioPassthroughSettings) {
        writeConfig { it.copy(audioSettings = settings) }
    }

    override suspend fun loadPlaybackSettings(): PlaybackSettings = readConfig().playbackSettings

    override suspend fun savePlaybackSettings(settings: PlaybackSettings) {
        writeConfig { it.copy(playbackSettings = settings) }
    }

    override suspend fun loadAiSettings(): AiAssistantSettings = readConfig().aiSettings

    override suspend fun saveAiSettings(settings: AiAssistantSettings) {
        writeConfig { it.copy(aiSettings = settings) }
    }

    override suspend fun loadYouTubeState(): YouTubeLocalState = readConfig().youTubeState

    override suspend fun saveYouTubeState(state: YouTubeLocalState) {
        writeConfig { it.copy(youTubeState = state) }
    }
}
