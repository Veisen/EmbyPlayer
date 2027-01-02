package cz.sferaplay.model

import cz.sferaplay.i18n.AppLanguage
import kotlinx.serialization.Serializable

enum class PlatformKind {
    ANDROID_PHONE,
    ANDROID_TABLET,
    ANDROID_TV,
    ANDROID_AUTO,
    DESKTOP
}

enum class AudioCodec(
    val embyCodec: String,
    val displayName: String,
    val description: String
) {
    AC3(
        embyCodec = "ac3",
        displayName = "Dolby Digital (AC-3)",
        description = "Klasický 5.1 prostorový zvuk přes HDMI i optický S/PDIF"
    ),
    EAC3(
        embyCodec = "eac3",
        displayName = "Dolby Digital Plus (E-AC-3)",
        description = "Rozšířený Dolby zvuk vč. DD+ Atmos přes HDMI ARC/eARC"
    ),
    TRUEHD(
        embyCodec = "truehd",
        displayName = "Dolby TrueHD / Atmos",
        description = "Bezztrátový formát pro AVR (vyžaduje HDMI eARC nebo přímé zapojení)"
    ),
    DTS(
        embyCodec = "dts",
        displayName = "DTS",
        description = "Standardní DTS 5.1 bitstream passthrough"
    ),
    DTS_HD(
        embyCodec = "dca",
        displayName = "DTS-HD (MA / HRA)",
        description = "Bezztrátový DTS-HD Master Audio (vyžaduje HDMI eARC / AVR)"
    );

    companion object {
        fun embyAliases(codec: AudioCodec): List<String> = when (codec) {
            AC3 -> listOf("ac3")
            EAC3 -> listOf("eac3")
            TRUEHD -> listOf("truehd")
            DTS -> listOf("dts")
            DTS_HD -> listOf("dca", "dts-hd", "dtshd")
        }
    }
}

@Serializable
data class AudioPassthroughSettings(
    val passthroughEnabled: Boolean = true,
    val ac3Enabled: Boolean = true,
    val eac3Enabled: Boolean = true,
    val trueHdEnabled: Boolean = false,
    val dtsEnabled: Boolean = true,
    val dtsHdEnabled: Boolean = false,
    val preferMultichannelPcmFallback: Boolean = true
) {
    fun isCodecEnabled(codec: AudioCodec): Boolean = passthroughEnabled && when (codec) {
        AudioCodec.AC3 -> ac3Enabled
        AudioCodec.EAC3 -> eac3Enabled
        AudioCodec.TRUEHD -> trueHdEnabled
        AudioCodec.DTS -> dtsEnabled
        AudioCodec.DTS_HD -> dtsHdEnabled
    }

    fun enabledCodecs(): Set<AudioCodec> =
        if (!passthroughEnabled) emptySet()
        else AudioCodec.entries.filter { isCodecEnabled(it) }.toSet()

    fun withCodec(codec: AudioCodec, enabled: Boolean): AudioPassthroughSettings = when (codec) {
        AudioCodec.AC3 -> copy(ac3Enabled = enabled)
        AudioCodec.EAC3 -> copy(eac3Enabled = enabled)
        AudioCodec.TRUEHD -> copy(trueHdEnabled = enabled)
        AudioCodec.DTS -> copy(dtsEnabled = enabled)
        AudioCodec.DTS_HD -> copy(dtsHdEnabled = enabled)
    }
}

data class DetectedAudioCapabilities(
    val outputDeviceName: String = "Výchozí zvukový výstup",
    val isExternalOrHdmi: Boolean = false,
    val supportedPassthroughCodecs: Set<AudioCodec> = emptySet(),
    val maxChannelCount: Int = 2,
    val note: String = ""
)

enum class ScreensaverTheme(
    val id: String,
    val label: String,
    val description: String
) {
    FANART_FADE(
        id = "FANART_FADE",
        label = "Obrázky z knihovny (Fade)",
        description = "Plynule prolíná obrázky z filmů a seriálů s jemným zoomem."
    ),
    BLACK(
        id = "BLACK",
        label = "Zčernání obrazovky",
        description = "Čistě černá obrazovka (nejšetrnější k OLED a v noci)."
    ),
    DIM(
        id = "DIM",
        label = "Ztlumení (Dim)",
        description = "Ztmaví aktuální obsah aplikace na minimum."
    ),
    CLOCK_ONLY(
        id = "CLOCK_ONLY",
        label = "Hodiny",
        description = "Tmavé pozadí s jemně se posouvajícími hodinami proti vypálení."
    );

    companion object {
        fun fromId(id: String): ScreensaverTheme =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: FANART_FADE
    }
}

@Serializable
data class PlaybackSettings(
    val maxBitrateMbps: Int = 0, // 0 = Neomezeno (Direct Play)
    val maxDirectPlayHeight: Int = 0, // 0 = Neomezeno, 2160 / 1080 / 720 / 480
    val forceTranscoding: Boolean = false,
    val preferHevcInTranscode: Boolean = true,
    val autoSwitchDisplayMode: Boolean = true,
    val autoPlayNextEpisode: Boolean = true,
    val stillWatchingEpisodeLimit: Int = 3, // 0 = Vypnuto, jinak počet po sobě jdoucích auto-přehrání před potvrzením
    val autoSkipIntro: Boolean = false,
    val subtitleFontScale: Float = 1.0f,
    val subtitleBackgroundOpacity: Float = 0.55f,
    val subtitleTextColor: String = "WHITE",
    val preferredAudioLanguage: String = "ces",
    val fallbackAudioLanguage: String = "eng",
    val preferredSubtitleLanguage: String = "ces",
    val fallbackSubtitleLanguage: String = "eng",
    val parentalPin: String = "",
    val mpvExecutablePath: String = "",
    val vlcLibraryPath: String = "",
    val screensaverEnabled: Boolean = true,
    val screensaverTimeoutMinutes: Int = 5,
    val screensaverTheme: String = ScreensaverTheme.FANART_FADE.id,
    val screensaverSlideSeconds: Int = 12,
    val screensaverDimPercent: Int = 0,
    val screensaverShowClock: Boolean = true,
    val screensaverShowDate: Boolean = true,
    val screensaverClockScale: Float = 1.0f,
    val displaySleepTimeoutMinutes: Int = 0, // 0 = Vypnuto, jinak minuty nečinnosti před vypnutím obrazovky/TV
    val displaySleepStandbyTv: Boolean = true,
    val youtubeEnabled: Boolean = true,
    val alwaysUseOnScreenKeyboard: Boolean = false,
    val onScreenKeyboardMode: String = "", // "" = odvodit z alwaysUseOnScreenKeyboard (zpětná kompatibilita)
    val appLanguage: String = AppLanguage.SYSTEM.code,
    val showAppsTab: Boolean = true,
    val tvLauncherModeEnabled: Boolean = false,
    val tvLauncherShowSideloadedApps: Boolean = true,
    val tvPinnedAppPackages: List<String> = emptyList(),
    val tvHiddenAppPackages: List<String> = emptyList(),
    val smbShares: List<SmbShareConfig> = emptyList(),
    val weatherEnabled: Boolean = true,
    val weatherCity: String = "",
    val weatherLatitude: Double? = null,
    val weatherLongitude: Double? = null,
    val weatherUseFahrenheit: Boolean = false,
    val screensaverShowWeather: Boolean = true,
    val topBarShowClock: Boolean = true,
    val topBarShowDate: Boolean = true,
    val topBarShowWeather: Boolean = true,
    val playerShowClock: Boolean = false,
    val playerShowDate: Boolean = false,
    val playerShowWeather: Boolean = false,
    val remoteRemappingEnabled: Boolean = true,
    val remoteKeyMappings: List<RemoteKeyMapping> = emptyList(),
    val multiServerModeEnabled: Boolean = false
)

enum class RemoteActionKind(val id: String) {
    DEFAULT("DEFAULT"),
    GO_HOME("GO_HOME"),
    VOICE_SEARCH("VOICE_SEARCH"),
    AI_ASSISTANT("AI_ASSISTANT"),
    SEARCH("SEARCH"),
    FAVORITES("FAVORITES"),
    YOUTUBE("YOUTUBE"),
    FILE_MANAGER("FILE_MANAGER"),
    APPS_DRAWER("APPS_DRAWER"),
    SETTINGS("SETTINGS"),
    WEATHER("WEATHER"),
    LOCK_SCREEN("LOCK_SCREEN"),
    TOGGLE_PLAY_PAUSE("TOGGLE_PLAY_PAUSE"),
    LAUNCH_APP("LAUNCH_APP"),
    NONE("NONE");

    companion object {
        fun fromId(id: String?): RemoteActionKind =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: DEFAULT
    }
}

@Serializable
data class RemoteKeyMapping(
    val keyCode: Int,
    val keyLabel: String = "",
    val actionId: String = RemoteActionKind.DEFAULT.id,
    val targetPackageName: String? = null,
    val targetAppLabel: String? = null,
    val enabled: Boolean = true,
    val deviceDescriptor: String? = null,
    val deviceName: String? = null
)

enum class OnScreenKeyboardMode(
    val id: String,
    val label: String,
    val description: String
) {
    AUTO(
        id = "AUTO",
        label = "Automaticky",
        description = "Na TV a Raspberry Pi bez fyzické klávesnice se otevírá automaticky."
    ),
    ALWAYS(
        id = "ALWAYS",
        label = "Vždy zapnuto",
        description = "Vždy otevře klávesnici na obrazovce při kliknutí na textové pole."
    ),
    NEVER(
        id = "NEVER",
        label = "Vypnuto",
        description = "Nikdy neotevírat automaticky (pro fyzickou USB/Bluetooth klávesnici). Tlačítko klávesnice v poli zůstává."
    );

    companion object {
        fun fromId(id: String): OnScreenKeyboardMode? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) }

        fun fromSettings(settings: PlaybackSettings): OnScreenKeyboardMode =
            fromId(settings.onScreenKeyboardMode)
                ?: if (settings.alwaysUseOnScreenKeyboard) ALWAYS else AUTO
    }
}

enum class AiProviderPreset(
    val id: String,
    val label: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val requiresApiKey: Boolean
) {
    GEMINI(
        id = "GEMINI",
        label = "Gemini (AI Studio)",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
        defaultModel = "gemini-2.5-flash",
        requiresApiKey = true
    ),
    GROQ(
        id = "GROQ",
        label = "Groq",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "llama-3.3-70b-versatile",
        requiresApiKey = true
    ),
    OPENAI(
        id = "OPENAI",
        label = "OpenAI",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        requiresApiKey = true
    ),
    OPENROUTER(
        id = "OPENROUTER",
        label = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "meta-llama/llama-3.3-70b-instruct:free",
        requiresApiKey = true
    ),
    OLLAMA(
        id = "OLLAMA",
        label = "Ollama (lokální)",
        defaultBaseUrl = "http://localhost:11434/v1",
        defaultModel = "llama3.1",
        requiresApiKey = false
    ),
    CUSTOM(
        id = "CUSTOM",
        label = "Vlastní OpenAI API",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        requiresApiKey = true
    );

    companion object {
        fun fromId(id: String): AiProviderPreset =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GEMINI
    }
}

@Serializable
data class AiAssistantSettings(
    val enabled: Boolean = true,
    val alwaysUseAiForVoice: Boolean = false,
    val useGeminiDirectAudio: Boolean = false,
    val providerPreset: String = AiProviderPreset.GEMINI.id,
    val apiBaseUrl: String = AiProviderPreset.GEMINI.defaultBaseUrl,
    val apiKey: String = "",
    val modelName: String = AiProviderPreset.GEMINI.defaultModel
) {
    fun isLlmConfigured(): Boolean {
        if (!enabled) return false
        val preset = AiProviderPreset.fromId(providerPreset)
        if (apiBaseUrl.isBlank() || modelName.isBlank()) return false
        return !preset.requiresApiKey || apiKey.isNotBlank()
    }

    fun isGeminiAudioReady(): Boolean {
        if (!enabled || !useGeminiDirectAudio || apiKey.isBlank()) return false
        return providerPreset.equals(AiProviderPreset.GEMINI.id, ignoreCase = true) ||
            apiBaseUrl.contains("generativelanguage.googleapis.com", ignoreCase = true)
    }
}

enum class ServerKind(val displayName: String) {
    EMBY("Emby"),
    JELLYFIN("Jellyfin")
}

@Serializable
data class ServerSession(
    val serverUrl: String,
    val userId: String,
    val username: String,
    val accessToken: String,
    val serverName: String = "Emby Server",
    val serverId: String = "",
    val deviceId: String = "sferaplay-device",
    val localServerUrl: String = "",
    val remoteServerUrl: String = "",
    val remoteAuthHeaderName: String = DEFAULT_REMOTE_AUTH_HEADER,
    val remoteAuthToken: String = "",
    val isUsingRemoteUrl: Boolean = false,
    val serverKind: ServerKind = ServerKind.EMBY,
    val displayName: String = "",
    val isDefault: Boolean = false
) {
    val isJellyfin: Boolean get() = serverKind == ServerKind.JELLYFIN

    fun effectiveLabel(): String =
        displayName.trim().ifBlank { serverName.trim().ifBlank { serverUrl } }

    fun effectiveLocalUrl(): String =
        localServerUrl.trim().trimEnd('/').ifBlank {
            if (!isUsingRemoteUrl) serverUrl.trim().trimEnd('/') else ""
        }

    fun hasRemoteServer(): Boolean = remoteServerUrl.isNotBlank()

    fun hasRemoteToken(): Boolean =
        remoteAuthHeaderName.isNotBlank() && remoteAuthToken.isNotBlank()

    fun shouldAttachRemoteToken(): Boolean =
        hasRemoteToken() && (isUsingRemoteUrl || remoteServerUrl.isBlank())

    fun remoteAuthHeaders(): Map<String, String> =
        if (hasRemoteToken()) {
            mapOf(remoteAuthHeaderName.trim() to remoteAuthToken.trim())
        } else {
            emptyMap()
        }

    fun activeRemoteAuthHeaders(): Map<String, String> =
        if (shouldAttachRemoteToken()) remoteAuthHeaders() else emptyMap()

    fun profileKey(): String =
        "${serverId.ifBlank { effectiveLocalUrl().ifBlank { serverUrl.trimEnd('/') } }}|$userId"

    companion object {
        const val DEFAULT_REMOTE_AUTH_HEADER = "X-SferaPlay-Token"

        fun buildCloudflareWafExpression(headerName: String, token: String): String {
            val cleanHeader = headerName.trim().ifBlank { DEFAULT_REMOTE_AUTH_HEADER }.lowercase()
            val cleanToken = token.trim().ifBlank { "<VYGENERUJ_TOKEN>" }.replace("\"", "\\\"")
            return "not any(http.request.headers[\"$cleanHeader\"][*] eq \"$cleanToken\")"
        }
    }
}

enum class PlaybackMethod(val apiValue: String, val label: String) {
    DIRECT_PLAY("DirectPlay", "Direct Play"),
    DIRECT_STREAM("DirectStream", "Direct Stream"),
    TRANSCODE("Transcode", "Transkódování")
}

data class ServerStatus(
    val isOnline: Boolean? = null,
    val latencyMs: Long? = null,
    val isChecking: Boolean = false
)
