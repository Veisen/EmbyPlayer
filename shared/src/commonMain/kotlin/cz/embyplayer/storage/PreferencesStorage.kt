package cz.embyplayer.storage

import cz.embyplayer.model.AiAssistantSettings
import cz.embyplayer.model.AudioPassthroughSettings
import cz.embyplayer.model.PlaybackSettings
import cz.embyplayer.model.ServerSession
import cz.embyplayer.youtube.YouTubeLocalState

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

    suspend fun loadYouTubeState(): YouTubeLocalState = YouTubeLocalState()
    suspend fun saveYouTubeState(state: YouTubeLocalState) {}
}
