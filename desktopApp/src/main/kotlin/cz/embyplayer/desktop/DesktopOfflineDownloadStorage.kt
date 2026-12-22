package cz.embyplayer.desktop

import cz.embyplayer.storage.OfflineDownloadItem
import cz.embyplayer.storage.OfflineDownloadStorage
import cz.embyplayer.storage.sanitizeDownloadFileName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.awt.Desktop
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

class DesktopOfflineDownloadStorage : OfflineDownloadStorage {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val downloadDir: File = File(
        System.getProperty("user.home").orEmpty().ifBlank { "." },
        "Downloads/EmbyPlayer"
    ).apply { mkdirs() }
    private val indexFile: File = File(downloadDir, "downloads.json")

    override val downloadDirectoryPath: String get() = downloadDir.absolutePath
    override val canOpenDirectory: Boolean = true

    override fun openDownloadDirectory() {
        runCatching {
            downloadDir.mkdirs()
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(downloadDir)
            }
        }
    }

    override suspend fun loadIndex(): List<OfflineDownloadItem> = withContext(Dispatchers.IO) {
        if (!indexFile.isFile) return@withContext emptyList()
        runCatching {
            json.decodeFromString(ListSerializer(OfflineDownloadItem.serializer()), indexFile.readText())
        }.getOrDefault(emptyList())
    }

    override suspend fun saveIndex(items: List<OfflineDownloadItem>) {
        withContext(Dispatchers.IO) {
            downloadDir.mkdirs()
            runCatching {
                indexFile.writeText(json.encodeToString(ListSerializer(OfflineDownloadItem.serializer()), items))
            }
        }
    }

    override fun targetFilePath(itemId: String, title: String, container: String): String {
        val ext = container.trim().trimStart('.').ifBlank { "mkv" }.lowercase()
        val safeTitle = sanitizeDownloadFileName(title)
        val suffix = itemId.take(8)
        return File(downloadDir, "$safeTitle [$suffix].$ext").absolutePath
    }

    override fun fileExists(path: String): Boolean = path.isNotBlank() && File(path).isFile

    override fun deleteFile(path: String): Boolean {
        val target = File(path)
        val part = File("$path.part")
        val d1 = if (part.exists()) part.delete() else false
        val d2 = if (target.exists()) target.delete() else false
        return d1 || d2
    }

    override suspend fun downloadFile(
        url: String,
        headers: Map<String, String>,
        destPath: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        downloadDir.mkdirs()
        val destFile = File(destPath)
        val partFile = File("$destPath.part")
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("Server vrátil HTTP $code")
            }
            val total = conn.contentLengthLong.coerceAtLeast(0L)
            var downloaded = 0L
            var lastReportMs = 0L
            conn.inputStream.buffered(64 * 1024).use { input ->
                FileOutputStream(partFile).buffered(64 * 1024).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReportMs >= 250L) {
                            lastReportMs = now
                            onProgress(downloaded, total)
                        }
                    }
                    output.flush()
                }
            }
            if (destFile.exists()) destFile.delete()
            if (!partFile.renameTo(destFile)) {
                partFile.copyTo(destFile, overwrite = true)
                partFile.delete()
            }
            onProgress(downloaded, if (total > 0L) total else downloaded)
            downloaded
        } catch (ce: CancellationException) {
            runCatching { partFile.delete() }
            throw ce
        } catch (t: Throwable) {
            runCatching { partFile.delete() }
            throw t
        } finally {
            conn.disconnect()
        }
    }
}
