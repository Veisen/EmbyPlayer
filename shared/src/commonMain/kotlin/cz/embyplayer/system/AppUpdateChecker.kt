package cz.embyplayer.system

import androidx.compose.runtime.Immutable
import cz.embyplayer.i18n.AppStringsRegistry
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.time.Duration.Companion.seconds

@Immutable
data class ReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long = 0L
)

@Immutable
data class AppUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val releaseName: String,
    val releaseUrl: String,
    val notesSnippet: String,
    val hasUpdate: Boolean,
    val assets: List<ReleaseAsset> = emptyList()
) {
    fun findChecksumAssetFor(asset: ReleaseAsset): ReleaseAsset? =
        assets.firstOrNull { it.name.equals("${asset.name}.sha256", ignoreCase = true) }
}

private class HttpStatusException(val statusCode: Int) : RuntimeException("HTTP $statusCode")

object AppUpdateChecker {
    const val CURRENT_APP_VERSION: String = "1.1.6"
    const val LATEST_RELEASE_API_URL: String = "https://api.github.com/repos/Veisen/EmbyPlayer/releases/latest"
    const val RELEASES_PAGE_URL: String = "https://github.com/Veisen/EmbyPlayer/releases/latest"

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkLatestRelease(): Result<AppUpdateInfo> = withContext(Dispatchers.Default) {
        runCatching {
            val client = HttpClient()
            try {
                val response = withTimeout(15.seconds) {
                    client.get(LATEST_RELEASE_API_URL) {
                        header(HttpHeaders.Accept, "application/vnd.github+json")
                        header(HttpHeaders.UserAgent, "EmbyPlayer/$CURRENT_APP_VERSION")
                    }
                }
                if (!response.status.isSuccess()) {
                    throw HttpStatusException(response.status.value)
                }
                val root = json.parseToJsonElement(response.bodyAsText()).jsonObject
                val tag = root["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val normalizedLatest = normalizeVersion(tag)
                val htmlUrl = root["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    .ifBlank { RELEASES_PAGE_URL }
                val name = root["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    .ifBlank { tag.ifBlank { "Nová verze" } }
                val body = root["body"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    .lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .take(5)
                    .joinToString("\n")
                    .take(360)
                val assets = root["assets"]?.jsonArray?.mapNotNull { elem ->
                    val obj = elem.jsonObject
                    val assetName = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                    val downloadUrl = obj["browser_download_url"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                    val size = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L
                    if (assetName.isNotEmpty() && downloadUrl.startsWith("https://")) {
                        ReleaseAsset(
                            name = assetName,
                            downloadUrl = downloadUrl,
                            sizeBytes = size
                        )
                    } else {
                        null
                    }
                }.orEmpty()

                if (normalizedLatest.isEmpty()) {
                    error(AppStringsRegistry.current.update.releaseMissingVersion)
                }
                AppUpdateInfo(
                    currentVersion = CURRENT_APP_VERSION,
                    latestVersion = normalizedLatest,
                    releaseName = name,
                    releaseUrl = htmlUrl,
                    notesSnippet = body,
                    hasUpdate = isNewerVersion(CURRENT_APP_VERSION, normalizedLatest),
                    assets = assets
                )
            } finally {
                client.close()
            }
        }
    }

    fun formatUpdateError(error: Throwable): String {
        val u = AppStringsRegistry.current.update
        if (error is HttpStatusException) {
            return when (error.statusCode) {
                404 -> u.errHttp404
                403 -> u.errHttp403
                401 -> u.errHttp401
                in 500..599 -> u.errHttp5xx(error.statusCode)
                else -> u.errHttpOther(error.statusCode)
            }
        }
        val className = error::class.simpleName.orEmpty().lowercase()
        val msg = error.message.orEmpty().lowercase()
        return when {
            className.contains("unresolvedaddress") ||
                className.contains("unknownhost") ||
                className.contains("noroutetohost") ||
                msg.contains("unresolved") ||
                msg.contains("unknown host") ||
                msg.contains("network is unreachable") ||
                msg.contains("no route to host") ||
                msg.contains("failed to connect") ||
                msg.contains("connection refused") -> u.errNoNetwork
            className.contains("timeout") || msg.contains("timed out") || msg.contains("timeout") -> u.errTimeout
            className.contains("ssl") || msg.contains("certificate") || msg.contains("pkix") -> u.errSsl
            else -> {
                val detail = error.message?.takeIf { it.isNotBlank() }
                    ?: error::class.simpleName
                    ?: AppStringsRegistry.current.common.unknownError
                u.errGeneric(detail)
            }
        }
    }

    internal fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").substringBefore("-").substringBefore("+").trim()

    internal fun isNewerVersion(current: String, latest: String): Boolean {
        val c = normalizeVersion(current).split('.').mapNotNull { it.toIntOrNull() }
        val l = normalizeVersion(latest).split('.').mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(c.size, l.size)
        for (i in 0 until maxLen) {
            val cv = c.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (lv != cv) return lv > cv
        }
        return false
    }
}
