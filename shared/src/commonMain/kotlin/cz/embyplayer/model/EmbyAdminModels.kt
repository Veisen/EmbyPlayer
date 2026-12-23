package cz.embyplayer.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

@Immutable
@Serializable
data class EmbyUserPolicy(
    @SerialName("IsAdministrator") val isAdministrator: Boolean = false,
    @SerialName("IsDisabled") val isDisabled: Boolean = false,
    @SerialName("IsHidden") val isHidden: Boolean = false,
    @SerialName("EnableRemoteAccess") val enableRemoteAccess: Boolean = true,
    @SerialName("EnableMediaPlayback") val enableMediaPlayback: Boolean = true,
    @SerialName("EnableVideoPlaybackTranscoding") val enableVideoPlaybackTranscoding: Boolean = true,
    @SerialName("EnableAudioPlaybackTranscoding") val enableAudioPlaybackTranscoding: Boolean = true,
    @SerialName("EnablePlaybackRemuxing") val enablePlaybackRemuxing: Boolean = true,
    @SerialName("EnableContentDownloading") val enableContentDownloading: Boolean = false,
    @SerialName("EnableContentDeletion") val enableContentDeletion: Boolean = false,
    @SerialName("EnableAllFolders") val enableAllFolders: Boolean = true,
    @SerialName("EnabledFolders") val enabledFolders: List<String> = emptyList(),
    @SerialName("RemoteClientBitrateLimit") val remoteClientBitrateLimit: Long = 0L,
    @SerialName("MaxParentalRating") val maxParentalRating: Int? = null,
    @SerialName("MaxActiveSessions") val maxActiveSessions: Int = 0
)

@Immutable
@Serializable
data class EmbySystemInfo(
    @SerialName("ServerName") val serverName: String = "",
    @SerialName("Version") val version: String = "",
    @SerialName("OperatingSystem") val operatingSystem: String = "",
    @SerialName("OperatingSystemDisplayName") val operatingSystemDisplayName: String = "",
    @SerialName("Id") val id: String = "",
    @SerialName("LocalAddress") val localAddress: String = "",
    @SerialName("WanAddress") val wanAddress: String = "",
    @SerialName("HttpServerPortNumber") val httpServerPortNumber: Int = 8096,
    @SerialName("HttpsPortNumber") val httpsPortNumber: Int = 8920,
    @SerialName("HasPendingRestart") val hasPendingRestart: Boolean = false,
    @SerialName("HasUpdateAvailable") val hasUpdateAvailable: Boolean = false,
    @SerialName("CanSelfRestart") val canSelfRestart: Boolean = false,
    @SerialName("CanSelfUpdate") val canSelfUpdate: Boolean = false,
    @SerialName("SupportsHttps") val supportsHttps: Boolean = false,
    @SerialName("SystemArchitecture") val systemArchitecture: String = "",
    @SerialName("CachePath") val cachePath: String = "",
    @SerialName("LogPath") val logPath: String = "",
    @SerialName("TranscodingTempPath") val transcodingTempPath: String = "",
    @SerialName("ProgramDataPath") val programDataPath: String = "",
    @SerialName("WebPath") val webPath: String = "",
    @SerialName("InternalMetadataPath") val internalMetadataPath: String = ""
)

@Immutable
@Serializable
data class EmbyPlayState(
    @SerialName("PositionTicks") val positionTicks: Long? = null,
    @SerialName("CanSeek") val canSeek: Boolean = false,
    @SerialName("IsPaused") val isPaused: Boolean = false,
    @SerialName("IsMuted") val isMuted: Boolean = false,
    @SerialName("PlayMethod") val playMethod: String? = null,
    @SerialName("MediaSourceId") val mediaSourceId: String? = null
)

@Immutable
@Serializable
data class EmbyTranscodingInfo(
    @SerialName("AudioCodec") val audioCodec: String? = null,
    @SerialName("VideoCodec") val videoCodec: String? = null,
    @SerialName("Container") val container: String? = null,
    @SerialName("Bitrate") val bitrate: Long? = null,
    @SerialName("Framerate") val framerate: Double? = null,
    @SerialName("CompletionPercentage") val completionPercentage: Double? = null,
    @SerialName("Width") val width: Int? = null,
    @SerialName("Height") val height: Int? = null,
    @SerialName("TranscodeReasons") val transcodeReasons: List<String> = emptyList()
)

@Immutable
@Serializable
data class EmbySessionInfo(
    @SerialName("Id") val id: String = "",
    @SerialName("UserId") val userId: String? = null,
    @SerialName("UserName") val userName: String? = null,
    @SerialName("Client") val client: String = "",
    @SerialName("DeviceName") val deviceName: String = "",
    @SerialName("DeviceId") val deviceId: String = "",
    @SerialName("ApplicationVersion") val applicationVersion: String = "",
    @SerialName("RemoteEndPoint") val remoteEndPoint: String? = null,
    @SerialName("IsActive") val isActive: Boolean = false,
    @SerialName("LastActivityDate") val lastActivityDate: String? = null,
    @SerialName("NowPlayingItem") val nowPlayingItem: EmbyItem? = null,
    @SerialName("PlayState") val playState: EmbyPlayState? = null,
    @SerialName("TranscodingInfo") val transcodingInfo: EmbyTranscodingInfo? = null,
    @SerialName("SupportsRemoteControl") val supportsRemoteControl: Boolean = false
)

@Immutable
@Serializable
data class EmbyTaskResult(
    @SerialName("StartTimeUtc") val startTimeUtc: String? = null,
    @SerialName("EndTimeUtc") val endTimeUtc: String? = null,
    @SerialName("Status") val status: String? = null,
    @SerialName("ErrorMessage") val errorMessage: String? = null,
    @SerialName("LongErrorMessage") val longErrorMessage: String? = null
)

@Immutable
@Serializable
data class EmbyScheduledTask(
    @SerialName("Id") val id: String = "",
    @SerialName("Name") val name: String = "",
    @SerialName("Key") val key: String? = null,
    @SerialName("Description") val description: String = "",
    @SerialName("Category") val category: String = "",
    @SerialName("State") val state: String = "Idle",
    @SerialName("CurrentProgressPercentage") val currentProgressPercentage: Double? = null,
    @SerialName("IsHidden") val isHidden: Boolean = false,
    @SerialName("LastExecutionResult") val lastExecutionResult: EmbyTaskResult? = null
)

@Immutable
@Serializable
data class EmbyVirtualFolder(
    @SerialName("Name") val name: String = "",
    @SerialName("CollectionType") val collectionType: String? = null,
    @SerialName("ItemId") val itemId: String? = null,
    @SerialName("Locations") val locations: List<String> = emptyList(),
    @SerialName("RefreshStatus") val refreshStatus: String? = null,
    @SerialName("RefreshProgress") val refreshProgress: Double? = null
)

@Immutable
@Serializable
data class EmbyActivityLogResponse(
    @SerialName("Items") val items: List<EmbyActivityLogEntry> = emptyList(),
    @SerialName("TotalRecordCount") val totalRecordCount: Int = 0
)

@Immutable
@Serializable
data class EmbyActivityLogEntry(
    @SerialName("Id") val id: Long = 0L,
    @SerialName("Name") val name: String = "",
    @SerialName("Overview") val overview: String? = null,
    @SerialName("ShortOverview") val shortOverview: String? = null,
    @SerialName("Type") val type: String = "",
    @SerialName("Date") val date: String = "",
    @SerialName("UserId") val userId: String? = null,
    @SerialName("Severity") val severity: String = "Info"
)

@Immutable
@Serializable
data class EmbyLogFile(
    @SerialName("Name") val name: String = "",
    @SerialName("DateCreated") val dateCreated: String? = null,
    @SerialName("DateModified") val dateModified: String? = null,
    @SerialName("Size") val size: Long = 0L
)

@Immutable
@Serializable
data class EmbyPluginInfo(
    @SerialName("Id") val id: String = "",
    @SerialName("Name") val name: String = "",
    @SerialName("Version") val version: String = "",
    @SerialName("Description") val description: String = ""
)

@Immutable
@Serializable
data class EmbyApiKeysResponse(
    @SerialName("Items") val items: List<EmbyApiKeyInfo> = emptyList(),
    @SerialName("TotalRecordCount") val totalRecordCount: Int = 0
)

@Immutable
@Serializable
data class EmbyApiKeyInfo(
    @SerialName("Id") val id: Long = 0L,
    @SerialName("AccessToken") val accessToken: String = "",
    @SerialName("AppName") val appName: String = "",
    @SerialName("DateCreated") val dateCreated: String? = null,
    @SerialName("DateLastActivity") val dateLastActivity: String? = null
)

@Immutable
data class EmbyAdminUserSummary(
    val id: String,
    val name: String,
    val hasPassword: Boolean,
    val lastActivityDate: String?,
    val lastLoginDate: String?,
    val policyRaw: JsonObject
) {
    val isAdministrator: Boolean get() = policyRaw.boolVal("IsAdministrator", false)
    val isDisabled: Boolean get() = policyRaw.boolVal("IsDisabled", false)
    val isHidden: Boolean get() = policyRaw.boolVal("IsHidden", false)
    val enableRemoteAccess: Boolean get() = policyRaw.boolVal("EnableRemoteAccess", true)
    val enableMediaPlayback: Boolean get() = policyRaw.boolVal("EnableMediaPlayback", true)
    val enableVideoPlaybackTranscoding: Boolean get() = policyRaw.boolVal("EnableVideoPlaybackTranscoding", true)
    val enableAudioPlaybackTranscoding: Boolean get() = policyRaw.boolVal("EnableAudioPlaybackTranscoding", true)
    val enablePlaybackRemuxing: Boolean get() = policyRaw.boolVal("EnablePlaybackRemuxing", true)
    val enableContentDownloading: Boolean get() = policyRaw.boolVal("EnableContentDownloading", false)
    val enableContentDeletion: Boolean get() = policyRaw.boolVal("EnableContentDeletion", false)
    val enableAllFolders: Boolean get() = policyRaw.boolVal("EnableAllFolders", true)
    val enabledFolders: List<String> get() = policyRaw.stringListVal("EnabledFolders")
    val remoteClientBitrateLimit: Long get() = policyRaw.longVal("RemoteClientBitrateLimit", 0L)
    val maxActiveSessions: Int get() = policyRaw.intVal("MaxActiveSessions", 0)
    val maxParentalRating: Int? get() = policyRaw["MaxParentalRating"]?.let { el ->
        runCatching { el.jsonPrimitive.intOrNull }.getOrNull()
    }
}

@Immutable
data class EmbyServerConfigBundle(
    val mainRaw: JsonObject,
    val encodingRaw: JsonObject? = null,
    val networkRaw: JsonObject? = null
)

@Serializable
data class CreateEmbyUserRequest(
    @SerialName("Name") val name: String
)

@Serializable
data class UpdateEmbyUserPasswordRequest(
    @SerialName("Id") val id: String,
    @SerialName("CurrentPw") val currentPw: String? = null,
    @SerialName("NewPw") val newPw: String? = null,
    @SerialName("ResetPassword") val resetPassword: Boolean = false
)

@Serializable
data class EmbySessionMessageRequest(
    @SerialName("Header") val header: String,
    @SerialName("Text") val text: String,
    @SerialName("TimeoutMs") val timeoutMs: Long = 6_000L
)

@Serializable
data class EmbyAddMediaPathRequest(
    @SerialName("Name") val name: String,
    @SerialName("Path") val path: String
)

// Safe JsonObject helpers that preserve all unknown server fields when editing
fun JsonObject.stringVal(key: String, default: String = ""): String =
    runCatching { this[key]?.jsonPrimitive?.content }.getOrNull() ?: default

fun JsonObject.boolVal(key: String, default: Boolean = false): Boolean =
    runCatching { this[key]?.jsonPrimitive?.booleanOrNull }.getOrNull() ?: default

fun JsonObject.intVal(key: String, default: Int = 0): Int =
    runCatching { this[key]?.jsonPrimitive?.intOrNull }.getOrNull() ?: default

fun JsonObject.longVal(key: String, default: Long = 0L): Long =
    runCatching { this[key]?.jsonPrimitive?.longOrNull }.getOrNull() ?: default

fun JsonObject.doubleVal(key: String, default: Double = 0.0): Double =
    runCatching { this[key]?.jsonPrimitive?.doubleOrNull }.getOrNull() ?: default

fun JsonObject.stringListVal(key: String): List<String> =
    runCatching {
        this[key]?.jsonArray?.mapNotNull { el ->
            runCatching { el.jsonPrimitive.content }.getOrNull()
        }
    }.getOrNull() ?: emptyList()

fun JsonObject.withUpdatedFields(vararg entries: Pair<String, JsonElement>): JsonObject {
    val map = this.toMutableMap()
    for ((k, v) in entries) {
        map[k] = v
    }
    return JsonObject(map)
}

fun jsonStringList(values: List<String>): JsonArray =
    JsonArray(values.map { JsonPrimitive(it) })
