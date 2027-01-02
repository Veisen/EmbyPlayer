package cz.sferaplay.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@Serializable
data class SharedConfigBundle(
    val localServerUrl: String = "",
    val remoteServerUrl: String = "",
    val remoteAuthHeaderName: String = ServerSession.DEFAULT_REMOTE_AUTH_HEADER,
    val remoteAuthToken: String = "",
    val aiEnabled: Boolean? = null,
    val aiProviderPreset: String? = null,
    val aiApiBaseUrl: String? = null,
    val aiModelName: String? = null,
    val aiApiKey: String? = null
)

object ConfigTransfer {
    private const val PREFIX = "SFERACFG:"
    private const val LEGACY_PREFIX = "EMBYCFG:"
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    @OptIn(ExperimentalEncodingApi::class)
    fun encode(
        localServerUrl: String,
        remoteServerUrl: String,
        remoteAuthHeaderName: String,
        remoteAuthToken: String,
        aiSettings: AiAssistantSettings? = null
    ): String {
        val bundle = SharedConfigBundle(
            localServerUrl = localServerUrl.trim(),
            remoteServerUrl = remoteServerUrl.trim(),
            remoteAuthHeaderName = remoteAuthHeaderName.trim().ifBlank { ServerSession.DEFAULT_REMOTE_AUTH_HEADER },
            remoteAuthToken = remoteAuthToken.trim(),
            aiEnabled = aiSettings?.enabled,
            aiProviderPreset = aiSettings?.providerPreset?.takeIf { aiSettings.apiKey.isNotBlank() || it == AiProviderPreset.OLLAMA.id },
            aiApiBaseUrl = aiSettings?.apiBaseUrl?.takeIf { aiSettings.apiKey.isNotBlank() || aiSettings.providerPreset == AiProviderPreset.OLLAMA.id },
            aiModelName = aiSettings?.modelName?.takeIf { aiSettings.apiKey.isNotBlank() || aiSettings.providerPreset == AiProviderPreset.OLLAMA.id },
            aiApiKey = aiSettings?.apiKey?.takeIf { it.isNotBlank() }
        )
        val raw = json.encodeToString(bundle)
        val b64 = Base64.UrlSafe.encode(raw.encodeToByteArray()).trimEnd('=')
        return PREFIX + b64
    }

    @OptIn(ExperimentalEncodingApi::class)
    fun decode(input: String): SharedConfigBundle? {
        val trimmed = input.trim()
        val payload = when {
            trimmed.startsWith(PREFIX, ignoreCase = true) -> trimmed.substring(PREFIX.length).trim()
            trimmed.startsWith(LEGACY_PREFIX, ignoreCase = true) -> trimmed.substring(LEGACY_PREFIX.length).trim()
            else -> return null
        }
        if (payload.isEmpty()) return null
        val padded = when (payload.length % 4) {
            2 -> "$payload=="
            3 -> "$payload="
            else -> payload
        }
        return runCatching {
            val bytes = Base64.UrlSafe.decode(padded)
            json.decodeFromString<SharedConfigBundle>(bytes.decodeToString())
        }.getOrNull()
    }
}
