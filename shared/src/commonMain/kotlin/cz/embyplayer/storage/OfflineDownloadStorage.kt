package cz.embyplayer.storage

import kotlinx.serialization.Serializable

@Serializable
enum class DownloadStatus {
    DOWNLOADING,
    COMPLETED,
    FAILED
}

@Serializable
data class OfflineDownloadItem(
    val itemId: String,
    val title: String,
    val seriesName: String? = null,
    val type: String = "Movie",
    val container: String = "mkv",
    val filePath: String,
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val status: DownloadStatus = DownloadStatus.DOWNLOADING,
    val errorMessage: String? = null,
    val addedAtEpochMs: Long = 0L
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

interface OfflineDownloadStorage {
    val downloadDirectoryPath: String
    val canOpenDirectory: Boolean
    val canChangeDirectory: Boolean get() = false
    val hasCustomDirectory: Boolean get() = false
    fun openDownloadDirectory() {}
    fun pickDownloadDirectory(onChanged: (Result<String>) -> Unit) {}
    fun resetDownloadDirectory(onChanged: (String) -> Unit) {}
    suspend fun loadIndex(): List<OfflineDownloadItem>
    suspend fun saveIndex(items: List<OfflineDownloadItem>)
    fun targetFilePath(itemId: String, title: String, container: String): String
    fun fileExists(path: String): Boolean
    fun deleteFile(path: String): Boolean
    suspend fun downloadFile(
        url: String,
        headers: Map<String, String>,
        destPath: String,
        onDestinationResolved: (String) -> Unit = {},
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Long
    fun onDownloadStarted(itemId: String, title: String) {}
    fun onDownloadProgress(itemId: String, title: String, downloadedBytes: Long, totalBytes: Long) {}
    fun onDownloadCompleted(itemId: String, title: String, totalBytes: Long) {}
    fun onDownloadFailed(itemId: String, title: String, errorMessage: String) {}
    fun onDownloadCancelled(itemId: String) {}
    fun release() {}
}

object NoOpOfflineDownloadStorage : OfflineDownloadStorage {
    override val downloadDirectoryPath: String = ""
    override val canOpenDirectory: Boolean = false
    override suspend fun loadIndex(): List<OfflineDownloadItem> = emptyList()
    override suspend fun saveIndex(items: List<OfflineDownloadItem>) {}
    override fun targetFilePath(itemId: String, title: String, container: String): String = ""
    override fun fileExists(path: String): Boolean = false
    override fun deleteFile(path: String): Boolean = false
    override suspend fun downloadFile(
        url: String,
        headers: Map<String, String>,
        destPath: String,
        onDestinationResolved: (String) -> Unit,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Long = 0L
}

fun sanitizeDownloadFileName(raw: String): String {
    val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().trim('.')
    return cleaned.ifBlank { "emby_media" }.take(96)
}
