package cz.embyplayer

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import cz.embyplayer.i18n.AppStringsRegistry
import cz.embyplayer.storage.OfflineDownloadItem
import cz.embyplayer.storage.OfflineDownloadStorage
import cz.embyplayer.storage.sanitizeDownloadFileName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

class AndroidOfflineDownloadStorage(
    context: Context,
    private val onEnsureNotificationPermission: () -> Unit = {},
    private val onLaunchDirectoryPicker: () -> Unit = {}
) : OfflineDownloadStorage {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val defaultDownloadDir: File = File(
        appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir,
        "EmbyPlayer"
    ).apply { mkdirs() }
    private val legacyIndexFile: File = File(defaultDownloadDir, "downloads.json")
    private val indexFile: File = File(appContext.filesDir, "downloads.json")
    private val notificationManager = NotificationManagerCompat.from(appContext)
    private val lastProgressNotifyMs = ConcurrentHashMap<String, Long>()
    private val lastProgressPercent = ConcurrentHashMap<String, Int>()
    private var permissionRequestedOnce = false
    private var pendingPickerCallback: ((Result<String>) -> Unit)? = null

    private fun activeCustomTreeUri(): Uri? {
        val raw = prefs.getString(KEY_CUSTOM_TREE_URI, null)?.takeIf { it.isNotBlank() } ?: return null
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
        val hasWrite = appContext.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isWritePermission
        }
        return if (hasWrite) uri else null
    }

    private fun formatTreeDisplayPath(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
        if (docId.isBlank()) return treeUri.toString()
        val parts = docId.split(":", limit = 2)
        return if (parts.size == 2) {
            val volume = if (parts[0].equals("primary", ignoreCase = true)) {
                "Interní úložiště"
            } else {
                parts[0]
            }
            val rel = parts[1].trimStart('/')
            if (rel.isBlank()) volume else "$volume/$rel"
        } else {
            docId
        }
    }

    override val downloadDirectoryPath: String
        get() = activeCustomTreeUri()?.let { formatTreeDisplayPath(it) } ?: defaultDownloadDir.absolutePath

    override val hasCustomDirectory: Boolean
        get() = activeCustomTreeUri() != null

    override val canOpenDirectory: Boolean
        get() = activeCustomTreeUri() != null

    override val canChangeDirectory: Boolean = true

    override fun openDownloadDirectory() {
        val treeUri = activeCustomTreeUri() ?: return
        runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(docUri, DocumentsContract.Document.MIME_TYPE_DIR)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            appContext.startActivity(intent)
        }
    }

    override fun pickDownloadDirectory(onChanged: (Result<String>) -> Unit) {
        pendingPickerCallback = onChanged
        runCatching {
            onLaunchDirectoryPicker()
        }.onFailure { err ->
            val cb = pendingPickerCallback
            pendingPickerCallback = null
            cb?.invoke(Result.failure(err))
        }
    }

    fun handlePickedTreeUri(uri: Uri?) {
        val cb = pendingPickerCallback
        pendingPickerCallback = null
        if (uri == null) return
        val result = runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            appContext.contentResolver.takePersistableUriPermission(uri, flags)
            prefs.edit().putString(KEY_CUSTOM_TREE_URI, uri.toString()).apply()
            formatTreeDisplayPath(uri)
        }
        cb?.invoke(result)
    }

    fun handlePickerUnavailable(error: Throwable? = null) {
        val cb = pendingPickerCallback
        pendingPickerCallback = null
        cb?.invoke(
            Result.failure(
                error ?: IllegalStateException("Správce složek (SAF) není na tomto zařízení dostupný.")
            )
        )
    }

    override fun resetDownloadDirectory(onChanged: (String) -> Unit) {
        prefs.edit().remove(KEY_CUSTOM_TREE_URI).apply()
        onChanged(downloadDirectoryPath)
    }

    init {
        ensureNotificationChannel()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val p = AppStringsRegistry.current.platform
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    p.dlChannelName,
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = p.dlChannelDesc
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return notificationManager.areNotificationsEnabled()
    }

    private fun notificationId(itemId: String): Int = 40_000 + (itemId.hashCode() and 0x0FFF)

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            appContext,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun formatBytes(bytes: Long): String {
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
        } else {
            String.format(java.util.Locale.US, "%.1f MB", mb)
        }
    }

    override fun onDownloadStarted(itemId: String, title: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !canPostNotifications() && !permissionRequestedOnce) {
            permissionRequestedOnce = true
            runCatching { onEnsureNotificationPermission() }
        }
        lastProgressNotifyMs.remove(itemId)
        lastProgressPercent.remove(itemId)
        if (!canPostNotifications()) return
        runCatching {
            val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(AppStringsRegistry.current.platform.dlStarted)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(0, 0, true)
                .setContentIntent(openAppIntent())
                .build()
            notificationManager.notify(notificationId(itemId), notification)
        }
    }

    override fun onDownloadProgress(itemId: String, title: String, downloadedBytes: Long, totalBytes: Long) {
        if (!canPostNotifications()) return
        val now = System.currentTimeMillis()
        val lastMs = lastProgressNotifyMs[itemId] ?: 0L
        val pct = if (totalBytes > 0L) ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else -1
        val lastPct = lastProgressPercent[itemId] ?: -2
        if (now - lastMs < 500L && (pct < 0 || kotlin.math.abs(pct - lastPct) < 2)) return
        lastProgressNotifyMs[itemId] = now
        lastProgressPercent[itemId] = pct
        val text = if (totalBytes > 0L) {
            "$pct % • ${formatBytes(downloadedBytes)} / ${formatBytes(totalBytes)}"
        } else {
            formatBytes(downloadedBytes)
        }
        runCatching {
            val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openAppIntent())
            if (totalBytes > 0L) {
                builder.setProgress(100, pct, false)
            } else {
                builder.setProgress(0, 0, true)
            }
            notificationManager.notify(notificationId(itemId), builder.build())
        }
    }

    override fun onDownloadCompleted(itemId: String, title: String, totalBytes: Long) {
        lastProgressNotifyMs.remove(itemId)
        lastProgressPercent.remove(itemId)
        if (!canPostNotifications()) return
        runCatching {
            val p = AppStringsRegistry.current.platform
            val text = if (totalBytes > 0L) p.dlCompletedSize(formatBytes(totalBytes)) else p.dlCompletedOffline
            val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(openAppIntent())
                .build()
            notificationManager.notify(notificationId(itemId), notification)
        }
    }

    override fun onDownloadFailed(itemId: String, title: String, errorMessage: String) {
        lastProgressNotifyMs.remove(itemId)
        lastProgressPercent.remove(itemId)
        if (!canPostNotifications()) return
        runCatching {
            val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle(AppStringsRegistry.current.platform.dlErrorTitle(title))
                .setContentText(errorMessage.take(120))
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(openAppIntent())
                .build()
            notificationManager.notify(notificationId(itemId), notification)
        }
    }

    override fun onDownloadCancelled(itemId: String) {
        lastProgressNotifyMs.remove(itemId)
        lastProgressPercent.remove(itemId)
        runCatching {
            notificationManager.cancel(notificationId(itemId))
        }
    }

    override suspend fun loadIndex(): List<OfflineDownloadItem> = withContext(Dispatchers.IO) {
        if (!indexFile.isFile && legacyIndexFile.isFile) {
            runCatching {
                legacyIndexFile.copyTo(indexFile, overwrite = false)
            }
        }
        if (!indexFile.isFile) return@withContext emptyList()
        runCatching {
            json.decodeFromString(ListSerializer(OfflineDownloadItem.serializer()), indexFile.readText())
        }.getOrDefault(emptyList())
    }

    override suspend fun saveIndex(items: List<OfflineDownloadItem>) {
        withContext(Dispatchers.IO) {
            indexFile.parentFile?.mkdirs()
            runCatching {
                indexFile.writeText(json.encodeToString(ListSerializer(OfflineDownloadItem.serializer()), items))
            }
        }
    }

    private fun mimeTypeForExt(ext: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: when (ext) {
                "mkv" -> "video/x-matroska"
                "mp4", "m4v" -> "video/mp4"
                "webm" -> "video/webm"
                "avi" -> "video/x-msvideo"
                "mp3" -> "audio/mpeg"
                "flac" -> "audio/flac"
                else -> "application/octet-stream"
            }

    private fun encodeSafTarget(treeUri: Uri, fileName: String, mimeType: String): String {
        val encTree = URLEncoder.encode(treeUri.toString(), "UTF-8")
        val encName = URLEncoder.encode(fileName, "UTF-8")
        val encMime = URLEncoder.encode(mimeType, "UTF-8")
        return "$SAF_PENDING_PREFIX?tree=$encTree&name=$encName&mime=$encMime"
    }

    private data class SafTarget(val treeUri: Uri, val fileName: String, val mimeType: String)

    private fun decodeSafTarget(path: String): SafTarget? {
        if (!path.startsWith(SAF_PENDING_PREFIX)) return null
        val query = path.substringAfter("?", "")
        val params = query.split("&").mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) null
            else part.substring(0, idx) to URLDecoder.decode(part.substring(idx + 1), "UTF-8")
        }.toMap()
        val tree = params["tree"]?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return null
        val name = params["name"]?.takeIf { it.isNotBlank() } ?: return null
        val mime = params["mime"]?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        return SafTarget(tree, name, mime)
    }

    private fun findChildDocumentUri(treeUri: Uri, displayName: String): Uri? {
        val resolver = appContext.contentResolver
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME
        )
        return runCatching {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    if (idIdx >= 0 && nameIdx >= 0 && cursor.getString(nameIdx) == displayName) {
                        val docId = cursor.getString(idIdx)
                        return@use DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    }
                }
                null
            }
        }.getOrNull()
    }

    override fun targetFilePath(itemId: String, title: String, container: String): String {
        val ext = container.trim().trimStart('.').ifBlank { "mkv" }.lowercase()
        val safeTitle = sanitizeDownloadFileName(title)
        val suffix = itemId.take(8)
        val fileName = "$safeTitle [$suffix].$ext"
        val customTree = activeCustomTreeUri()
        return if (customTree != null) {
            encodeSafTarget(customTree, fileName, mimeTypeForExt(ext))
        } else {
            File(defaultDownloadDir, fileName).absolutePath
        }
    }

    override fun fileExists(path: String): Boolean {
        if (path.isBlank() || path.startsWith(SAF_PENDING_PREFIX)) return false
        if (path.startsWith("content://")) {
            val uri = runCatching { Uri.parse(path) }.getOrNull() ?: return false
            return runCatching {
                appContext.contentResolver.query(
                    uri,
                    arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                    null,
                    null,
                    null
                )?.use { it.moveToFirst() } == true
            }.getOrDefault(false)
        }
        return File(path).isFile
    }

    override fun deleteFile(path: String): Boolean {
        if (path.isBlank() || path.startsWith(SAF_PENDING_PREFIX)) return false
        if (path.startsWith("content://")) {
            val uri = runCatching { Uri.parse(path) }.getOrNull() ?: return false
            return runCatching { DocumentsContract.deleteDocument(appContext.contentResolver, uri) }.getOrDefault(false)
        }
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
        onDestinationResolved: (String) -> Unit,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        val safTarget = decodeSafTarget(destPath)
        if (safTarget != null || destPath.startsWith("content://")) {
            downloadToSaf(url, headers, safTarget, destPath, onDestinationResolved, onProgress)
        } else {
            downloadToFile(url, headers, destPath, onProgress)
        }
    }

    private suspend fun downloadToSaf(
        url: String,
        headers: Map<String, String>,
        safTarget: SafTarget?,
        existingContentPath: String,
        onDestinationResolved: (String) -> Unit,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Long {
        val resolver = appContext.contentResolver
        val createdUri: Uri = if (safTarget != null) {
            findChildDocumentUri(safTarget.treeUri, safTarget.fileName)?.let { old ->
                runCatching { DocumentsContract.deleteDocument(resolver, old) }
            }
            val parentDocId = DocumentsContract.getTreeDocumentId(safTarget.treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(safTarget.treeUri, parentDocId)
            DocumentsContract.createDocument(resolver, parentDocUri, safTarget.mimeType, safTarget.fileName)
                ?: error("Nelze vytvořit soubor ve zvolené složce.")
        } else {
            Uri.parse(existingContentPath)
        }
        onDestinationResolved(createdUri.toString())

        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error(AppStringsRegistry.current.platform.dlServerHttpError(code))
            }
            val total = conn.contentLengthLong.coerceAtLeast(0L)
            var downloaded = 0L
            var lastReportMs = 0L
            val outStream = resolver.openOutputStream(createdUri, "w")
                ?: error("Nelze otevřít zvolený soubor pro zápis.")
            conn.inputStream.buffered(64 * 1024).use { input ->
                outStream.buffered(64 * 1024).use { output ->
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
            onProgress(downloaded, if (total > 0L) total else downloaded)
            return downloaded
        } catch (ce: CancellationException) {
            runCatching { DocumentsContract.deleteDocument(resolver, createdUri) }
            throw ce
        } catch (t: Throwable) {
            runCatching { DocumentsContract.deleteDocument(resolver, createdUri) }
            throw t
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun downloadToFile(
        url: String,
        headers: Map<String, String>,
        destPath: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Long {
        val destFile = File(destPath)
        destFile.parentFile?.mkdirs()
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
                error(AppStringsRegistry.current.platform.dlServerHttpError(code))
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
            return downloaded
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

    companion object {
        private const val CHANNEL_ID = "emby_downloads"
        private const val PREFS_NAME = "emby_offline_prefs"
        private const val KEY_CUSTOM_TREE_URI = "custom_tree_uri"
        private const val SAF_PENDING_PREFIX = "saf-pending://"
    }
}
