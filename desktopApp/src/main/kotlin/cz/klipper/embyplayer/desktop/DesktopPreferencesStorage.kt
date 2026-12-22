package cz.klipper.embyplayer.desktop

import cz.klipper.embyplayer.model.AiAssistantSettings
import cz.klipper.embyplayer.model.AudioPassthroughSettings
import cz.klipper.embyplayer.model.PlaybackSettings
import cz.klipper.embyplayer.model.ServerSession
import cz.klipper.embyplayer.storage.PreferencesStorage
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
    val aiSettings: AiAssistantSettings = AiAssistantSettings()
)

class DesktopPreferencesStorage : PreferencesStorage {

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

    private suspend fun readConfig(): DesktopConfigFile = withContext(Dispatchers.IO) {
        if (!configFile.exists()) return@withContext DesktopConfigFile()
        runCatching {
            json.decodeFromString<DesktopConfigFile>(configFile.readText())
        }.getOrDefault(DesktopConfigFile())
    }

    private suspend fun writeConfig(transform: (DesktopConfigFile) -> DesktopConfigFile) {
        withContext(Dispatchers.IO) {
            val current = readConfig()
            val updated = transform(current)
            configFile.writeText(json.encodeToString(updated))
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
}
