package cz.embyplayer

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import cz.embyplayer.model.AiAssistantSettings
import cz.embyplayer.model.AudioPassthroughSettings
import cz.embyplayer.model.PlaybackSettings
import cz.embyplayer.model.ServerSession
import cz.embyplayer.storage.PreferencesStorage
import cz.embyplayer.youtube.YouTubeLocalState
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

private val Context.embyDataStore by preferencesDataStore(name = "emby_player_prefs")

class AndroidPreferencesStorage(private val context: Context) : PreferencesStorage {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val keySession = stringPreferencesKey("session_json")
    private val keySavedSessions = stringPreferencesKey("saved_sessions_json")
    private val keyAudio = stringPreferencesKey("audio_settings_json")
    private val keyPlayback = stringPreferencesKey("playback_settings_json")
    private val keyAi = stringPreferencesKey("ai_settings_json")
    private val keyYouTube = stringPreferencesKey("youtube_local_state_json")

    override suspend fun loadSession(): ServerSession? {
        val raw = context.embyDataStore.data.first()[keySession] ?: return null
        return runCatching { json.decodeFromString<ServerSession>(raw) }.getOrNull()
    }

    override suspend fun saveSession(session: ServerSession?) {
        context.embyDataStore.edit { prefs ->
            if (session == null) {
                prefs.remove(keySession)
            } else {
                prefs[keySession] = json.encodeToString(session)
            }
        }
    }

    override suspend fun loadSavedSessions(): List<ServerSession> {
        val raw = context.embyDataStore.data.first()[keySavedSessions] ?: return emptyList()
        return runCatching { json.decodeFromString<List<ServerSession>>(raw) }.getOrDefault(emptyList())
    }

    override suspend fun saveSavedSessions(sessions: List<ServerSession>) {
        context.embyDataStore.edit { prefs ->
            prefs[keySavedSessions] = json.encodeToString(sessions)
        }
    }

    override suspend fun loadAudioSettings(): AudioPassthroughSettings {
        val raw = context.embyDataStore.data.first()[keyAudio] ?: return AudioPassthroughSettings()
        return runCatching { json.decodeFromString<AudioPassthroughSettings>(raw) }
            .getOrDefault(AudioPassthroughSettings())
    }

    override suspend fun saveAudioSettings(settings: AudioPassthroughSettings) {
        context.embyDataStore.edit { prefs ->
            prefs[keyAudio] = json.encodeToString(settings)
        }
    }

    override suspend fun loadPlaybackSettings(): PlaybackSettings {
        val raw = context.embyDataStore.data.first()[keyPlayback] ?: return PlaybackSettings()
        return runCatching { json.decodeFromString<PlaybackSettings>(raw) }
            .getOrDefault(PlaybackSettings())
    }

    override suspend fun savePlaybackSettings(settings: PlaybackSettings) {
        context.embyDataStore.edit { prefs ->
            prefs[keyPlayback] = json.encodeToString(settings)
        }
    }

    override suspend fun loadAiSettings(): AiAssistantSettings {
        val raw = context.embyDataStore.data.first()[keyAi] ?: return AiAssistantSettings()
        return runCatching { json.decodeFromString<AiAssistantSettings>(raw) }
            .getOrDefault(AiAssistantSettings())
    }

    override suspend fun saveAiSettings(settings: AiAssistantSettings) {
        context.embyDataStore.edit { prefs ->
            prefs[keyAi] = json.encodeToString(settings)
        }
    }

    override suspend fun loadYouTubeState(): YouTubeLocalState {
        val raw = context.embyDataStore.data.first()[keyYouTube] ?: return YouTubeLocalState()
        return runCatching { json.decodeFromString<YouTubeLocalState>(raw) }
            .getOrDefault(YouTubeLocalState())
    }

    override suspend fun saveYouTubeState(state: YouTubeLocalState) {
        context.embyDataStore.edit { prefs ->
            prefs[keyYouTube] = json.encodeToString(state)
        }
    }
}
