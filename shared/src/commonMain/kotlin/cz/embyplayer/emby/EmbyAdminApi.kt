package cz.embyplayer.emby

import cz.embyplayer.model.CreateEmbyUserRequest
import cz.embyplayer.model.EmbyActivityLogEntry
import cz.embyplayer.model.EmbyActivityLogResponse
import cz.embyplayer.model.EmbyAddMediaPathRequest
import cz.embyplayer.model.EmbyAdminUserSummary
import cz.embyplayer.model.EmbyApiKeyInfo
import cz.embyplayer.model.EmbyApiKeysResponse
import cz.embyplayer.model.EmbyLogFile
import cz.embyplayer.model.EmbyPluginInfo
import cz.embyplayer.model.EmbyScheduledTask
import cz.embyplayer.model.EmbySessionInfo
import cz.embyplayer.model.EmbySessionMessageRequest
import cz.embyplayer.model.EmbySystemInfo
import cz.embyplayer.model.EmbyUser
import cz.embyplayer.model.EmbyVirtualFolder
import cz.embyplayer.model.ServerSession
import cz.embyplayer.model.UpdateEmbyUserPasswordRequest
import cz.embyplayer.model.stringVal
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

suspend fun EmbyApiClient.getUserById(session: ServerSession, userId: String): EmbyUser {
    return client.get("${session.serverUrl}/Users/$userId") {
        applySessionHeaders(session)
    }.body()
}

suspend fun EmbyApiClient.getSystemInfo(session: ServerSession): EmbySystemInfo {
    return client.get("${session.serverUrl}/System/Info") {
        applySessionHeaders(session)
    }.body()
}

suspend fun EmbyApiClient.restartServer(session: ServerSession) {
    client.post("${session.serverUrl}/System/Restart") {
        applySessionHeaders(session)
    }
}

suspend fun EmbyApiClient.shutdownServer(session: ServerSession) {
    client.post("${session.serverUrl}/System/Shutdown") {
        applySessionHeaders(session)
    }
}

suspend fun EmbyApiClient.getActiveSessions(session: ServerSession): List<EmbySessionInfo> {
    return client.get("${session.serverUrl}/Sessions") {
        applySessionHeaders(session)
    }.body()
}

suspend fun EmbyApiClient.sendSessionPlaystateCommand(
    session: ServerSession,
    sessionId: String,
    command: String
) {
    client.post("${session.serverUrl}/Sessions/$sessionId/Playing/$command") {
        applySessionHeaders(session)
    }
}

suspend fun EmbyApiClient.sendSessionMessage(
    session: ServerSession,
    sessionId: String,
    header: String,
    text: String,
    timeoutMs: Long = 6_000L
) {
    client.post("${session.serverUrl}/Sessions/$sessionId/Message") {
        applySessionHeaders(session)
        contentType(ContentType.Application.Json)
        setBody(EmbySessionMessageRequest(header = header, text = text, timeoutMs = timeoutMs))
    }
}

suspend fun EmbyApiClient.refreshAllLibraries(session: ServerSession) {
    client.post("${session.serverUrl}/Library/Refresh") {
        applySessionHeaders(session)
    }
}

suspend fun EmbyApiClient.refreshLibraryItem(session: ServerSession, itemId: String) {
    client.post("${session.serverUrl}/Items/$itemId/Refresh") {
        applySessionHeaders(session)
        parameter("Recursive", true)
        parameter("MetadataRefreshMode", "Default")
        parameter("ImageRefreshMode", "Default")
    }
}

suspend fun EmbyApiClient.getVirtualFolders(session: ServerSession): List<EmbyVirtualFolder> {
    return client.get("${session.serverUrl}/Library/VirtualFolders") {
        applySessionHeaders(session)
    }.body()
}

suspend fun EmbyApiClient.addVirtualFolder(
    session: ServerSession,
    name: String,
    collectionType: String,
    path: String? = null,
    refreshLibrary: Boolean = true
) {
    client.post("${session.serverUrl}/Library/VirtualFolders") {
        applySessionHeaders(session)
        parameter("name", name)
        if (collectionType.isNotBlank()) {
            parameter("collectionType", collectionType)
        }
        if (!path.isNullOrBlank()) {
            parameter("paths", path)
        }
        parameter("refreshLibrary", refreshLibrary)
    }
}

suspend fun EmbyApiClient.removeVirtualFolder(
    session: ServerSession,
    name: String,
    refreshLibrary: Boolean = true
) {
    client.delete("${session.serverUrl}/Library/VirtualFolders") {
        applySessionHeaders(session)
        parameter("name", name)
        parameter("refreshLibrary", refreshLibrary)
    }
}

suspend fun EmbyApiClient.addMediaPath(
    session: ServerSession,
    libraryName: String,
    path: String,
    refreshLibrary: Boolean = true
) {
    client.post("${session.serverUrl}/Library/VirtualFolders/Paths") {
        applySessionHeaders(session)
        parameter("refreshLibrary", refreshLibrary)
        contentType(ContentType.Application.Json)
        setBody(EmbyAddMediaPathRequest(name = libraryName, path = path))
    }
}

suspend fun EmbyApiClient.removeMediaPath(
    session: ServerSession,
    libraryName: String,
    path: String,
    refreshLibrary: Boolean = true
) {
    client.delete("${session.serverUrl}/Library/VirtualFolders/Paths") {
        applySessionHeaders(session)
        parameter("name", libraryName)
        parameter("path", path)
        parameter("refreshLibrary", refreshLibrary)
    }
}

suspend fun EmbyApiClient.getScheduledTasks(session: ServerSession): List<EmbyScheduledTask> {
    return client.get("${session.serverUrl}/ScheduledTasks") {
        applySessionHeaders(session)
        parameter("IsHidden", false)
    }.body()
}

suspend fun EmbyApiClient.startScheduledTask(session: ServerSession, taskId: String) {
    client.post("${session.serverUrl}/ScheduledTasks/Running/$taskId") {
        applySessionHeaders(session)
    }
}

suspend fun EmbyApiClient.stopScheduledTask(session: ServerSession, taskId: String) {
    client.delete("${session.serverUrl}/ScheduledTasks/Running/$taskId") {
        applySessionHeaders(session)
    }
}

suspend fun EmbyApiClient.getAllUsersForAdmin(session: ServerSession): List<EmbyAdminUserSummary> {
    val rawText = client.get("${session.serverUrl}/Users") {
        applySessionHeaders(session)
    }.bodyAsText()
    val array = json.parseToJsonElement(rawText) as? JsonArray ?: return emptyList()
    return array.mapNotNull { element ->
        val obj = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
        val id = obj.stringVal("Id")
        if (id.isBlank()) return@mapNotNull null
        val policy = runCatching { obj["Policy"]?.jsonObject }.getOrNull() ?: JsonObject(emptyMap())
        EmbyAdminUserSummary(
            id = id,
            name = obj.stringVal("Name"),
            hasPassword = runCatching { obj["HasPassword"]?.jsonPrimitive?.booleanOrNull }.getOrNull() ?: true,
            lastActivityDate = obj.stringVal("LastActivityDate").takeIf { it.isNotBlank() },
            lastLoginDate = obj.stringVal("LastLoginDate").takeIf { it.isNotBlank() },
            policyRaw = policy
        )
    }
}

suspend fun EmbyApiClient.createEmbyUser(session: ServerSession, name: String): EmbyUser {
    return client.post("${session.serverUrl}/Users/New") {
        applySessionHeaders(session)
        contentType(ContentType.Application.Json)
        setBody(CreateEmbyUserRequest(name = name))
    }.body()
}

suspend fun EmbyApiClient.deleteEmbyUser(session: ServerSession, userId: String) {
    client.delete("${session.serverUrl}/Users/$userId") {
        applySessionHeaders(session)
    }
}

suspend fun EmbyApiClient.updateEmbyUserPolicyRaw(
    session: ServerSession,
    userId: String,
    policy: JsonObject
) {
    client.post("${session.serverUrl}/Users/$userId/Policy") {
        applySessionHeaders(session)
        contentType(ContentType.Application.Json)
        setBody(json.encodeToString(JsonObject.serializer(), policy))
    }
}

suspend fun EmbyApiClient.updateEmbyUserPassword(
    session: ServerSession,
    userId: String,
    currentPw: String? = null,
    newPw: String? = null,
    resetPassword: Boolean = false
) {
    client.post("${session.serverUrl}/Users/$userId/Password") {
        applySessionHeaders(session)
        contentType(ContentType.Application.Json)
        setBody(
            UpdateEmbyUserPasswordRequest(
                id = userId,
                currentPw = currentPw,
                newPw = newPw,
                resetPassword = resetPassword
            )
        )
    }
}

suspend fun EmbyApiClient.getActivityLog(
    session: ServerSession,
    limit: Int = 40
): List<EmbyActivityLogEntry> {
    val resp: EmbyActivityLogResponse = client.get("${session.serverUrl}/System/ActivityLog/Entries") {
        applySessionHeaders(session)
        parameter("StartIndex", 0)
        parameter("Limit", limit)
    }.body()
    return resp.items
}

suspend fun EmbyApiClient.getLogFiles(session: ServerSession): List<EmbyLogFile> {
    return client.get("${session.serverUrl}/System/Logs") {
        applySessionHeaders(session)
    }.body()
}

suspend fun EmbyApiClient.getLogFileTail(
    session: ServerSession,
    logName: String,
    maxChars: Int = 16_000
): String {
    val text = client.get("${session.serverUrl}/System/Logs/Log") {
        applySessionHeaders(session)
        parameter("name", logName)
    }.bodyAsText()
    return if (text.length > maxChars) "…\n" + text.takeLast(maxChars) else text
}

suspend fun EmbyApiClient.getPlugins(session: ServerSession): List<EmbyPluginInfo> {
    return client.get("${session.serverUrl}/Plugins") {
        applySessionHeaders(session)
    }.body()
}

suspend fun EmbyApiClient.getApiKeys(session: ServerSession): List<EmbyApiKeyInfo> {
    val resp: EmbyApiKeysResponse = client.get("${session.serverUrl}/Auth/Keys") {
        applySessionHeaders(session)
    }.body()
    return resp.items
}

suspend fun EmbyApiClient.createApiKey(session: ServerSession, appName: String) {
    client.post("${session.serverUrl}/Auth/Keys") {
        applySessionHeaders(session)
        parameter("App", appName)
    }
}

suspend fun EmbyApiClient.revokeApiKey(session: ServerSession, accessToken: String) {
    client.delete("${session.serverUrl}/Auth/Keys/$accessToken") {
        applySessionHeaders(session)
    }
}

suspend fun EmbyApiClient.getServerConfigRaw(
    session: ServerSession,
    key: String? = null
): JsonObject {
    val path = if (key.isNullOrBlank()) "/System/Configuration" else "/System/Configuration/$key"
    val rawText = client.get("${session.serverUrl}$path") {
        applySessionHeaders(session)
    }.bodyAsText()
    return json.parseToJsonElement(rawText).jsonObject
}

suspend fun EmbyApiClient.updateServerConfigRaw(
    session: ServerSession,
    body: JsonObject,
    key: String? = null
) {
    val path = if (key.isNullOrBlank()) "/System/Configuration" else "/System/Configuration/$key"
    client.post("${session.serverUrl}$path") {
        applySessionHeaders(session)
        contentType(ContentType.Application.Json)
        setBody(json.encodeToString(JsonObject.serializer(), body))
    }
}
