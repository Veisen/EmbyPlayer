package cz.embyplayer.system

import androidx.compose.runtime.Immutable
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Immutable
data class AppUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val releaseName: String,
    val releaseUrl: String,
    val notesSnippet: String,
    val hasUpdate: Boolean
)

object AppUpdateChecker {
    const val CURRENT_APP_VERSION: String = "1.0.0"
    const val LATEST_RELEASE_API_URL: String = "https://api.github.com/repos/Veisen/EmbyPlayer/releases/latest"
    const val RELEASES_PAGE_URL: String = "https://github.com/Veisen/EmbyPlayer/releases/latest"

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkLatestRelease(): Result<AppUpdateInfo> = withContext(Dispatchers.Default) {
        runCatching {
            val client = HttpClient()
            try {
                val response = client.get(LATEST_RELEASE_API_URL) {
                    header(HttpHeaders.Accept, "application/vnd.github+json")
                    header(HttpHeaders.UserAgent, "EmbyPlayer/$CURRENT_APP_VERSION")
                }
                if (!response.status.isSuccess()) {
                    error("HTTP ${response.status.value}")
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

                if (normalizedLatest.isEmpty()) {
                    error("Release neobsahuje číslo verze")
                }
                AppUpdateInfo(
                    currentVersion = CURRENT_APP_VERSION,
                    latestVersion = normalizedLatest,
                    releaseName = name,
                    releaseUrl = htmlUrl,
                    notesSnippet = body,
                    hasUpdate = isNewerVersion(CURRENT_APP_VERSION, normalizedLatest)
                )
            } finally {
                client.close()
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
