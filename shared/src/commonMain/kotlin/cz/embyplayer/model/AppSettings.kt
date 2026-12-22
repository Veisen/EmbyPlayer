package cz.embyplayer.model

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

@Serializable
data class PlaybackSettings(
    val maxBitrateMbps: Int = 0, // 0 = Neomezeno (Direct Play)
    val forceTranscoding: Boolean = false,
    val preferHevcInTranscode: Boolean = true,
    val autoSwitchDisplayMode: Boolean = true,
    val autoPlayNextEpisode: Boolean = true,
    val autoSkipIntro: Boolean = false,
    val subtitleFontScale: Float = 1.0f,
    val subtitleBackgroundOpacity: Float = 0.55f,
    val subtitleTextColor: String = "WHITE",
    val preferredAudioLanguage: String = "ces",
    val fallbackAudioLanguage: String = "eng",
    val preferredSubtitleLanguage: String = "ces",
    val fallbackSubtitleLanguage: String = "eng",
    val mpvExecutablePath: String = "",
    val vlcLibraryPath: String = ""
)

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
}

@Serializable
data class ServerSession(
    val serverUrl: String,
    val userId: String,
    val username: String,
    val accessToken: String,
    val serverName: String = "Emby Server",
    val serverId: String = "",
    val deviceId: String = "embyplayer-device",
    val cfAccessClientId: String = "",
    val cfAccessClientSecret: String = ""
) {
    fun hasCloudflareAccess(): Boolean =
        cfAccessClientId.isNotBlank() && cfAccessClientSecret.isNotBlank()

    fun cloudflareAccessHeaders(): Map<String, String> =
        if (hasCloudflareAccess()) {
            mapOf(
                "CF-Access-Client-Id" to cfAccessClientId.trim(),
                "CF-Access-Client-Secret" to cfAccessClientSecret.trim()
            )
        } else {
            emptyMap()
        }
}

enum class PlaybackMethod(val apiValue: String, val label: String) {
    DIRECT_PLAY("DirectPlay", "Direct Play"),
    DIRECT_STREAM("DirectStream", "Direct Stream"),
    TRANSCODE("Transcode", "Transkódování")
}
