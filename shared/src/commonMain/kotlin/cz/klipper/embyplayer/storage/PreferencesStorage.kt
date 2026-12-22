package cz.klipper.embyplayer.storage

import cz.klipper.embyplayer.model.AiAssistantSettings
import cz.klipper.embyplayer.model.AudioPassthroughSettings
import cz.klipper.embyplayer.model.PlaybackSettings
import cz.klipper.embyplayer.model.ServerSession

interface PreferencesStorage {
    suspend fun loadSession(): ServerSession?
    suspend fun saveSession(session: ServerSession?)

    suspend fun loadSavedSessions(): List<ServerSession> = emptyList()
    suspend fun saveSavedSessions(sessions: List<ServerSession>) {}

    suspend fun loadAudioSettings(): AudioPassthroughSettings
    suspend fun saveAudioSettings(settings: AudioPassthroughSettings)

    suspend fun loadPlaybackSettings(): PlaybackSettings
    suspend fun savePlaybackSettings(settings: PlaybackSettings)

    suspend fun loadAiSettings(): AiAssistantSettings = AiAssistantSettings()
    suspend fun saveAiSettings(settings: AiAssistantSettings) {}
}
