package cz.embyplayer

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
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
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

class AndroidOfflineDownloadStorage(
    context: Context,
    private val onEnsureNotificationPermission: () -> Unit = {}
) : OfflineDownloadStorage {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val downloadDir: File = File(
        appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir,
        "EmbyPlayer"
    ).apply { mkdirs() }
    private val indexFile: File = File(downloadDir, "downloads.json")
    private val notificationManager = NotificationManagerCompat.from(appContext)
    private val lastProgressNotifyMs = ConcurrentHashMap<String, Long>()
    private val lastProgressPercent = ConcurrentHashMap<String, Int>()
    private var permissionRequestedOnce = false

    override val downloadDirectoryPath: String get() = downloadDir.absolutePath
    override val canOpenDirectory: Boolean = false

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

    companion object {
        private const val CHANNEL_ID = "emby_downloads"
    }
}
