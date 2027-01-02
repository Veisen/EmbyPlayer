package cz.sferaplay.storage

import cz.sferaplay.model.AiAssistantSettings
import cz.sferaplay.model.AudioPassthroughSettings
import cz.sferaplay.model.PlaybackSettings
import cz.sferaplay.model.ServerSession
import cz.sferaplay.youtube.YouTubeLocalState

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
