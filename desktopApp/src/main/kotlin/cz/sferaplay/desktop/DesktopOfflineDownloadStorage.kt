package cz.sferaplay.desktop

import cz.sferaplay.i18n.AppStringsRegistry
import cz.sferaplay.storage.OfflineDownloadItem
import cz.sferaplay.storage.OfflineDownloadStorage
import cz.sferaplay.storage.sanitizeDownloadFileName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.awt.Color
import java.awt.Desktop
import java.awt.GraphicsEnvironment
import java.awt.RenderingHints
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.image.BufferedImage
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import kotlin.coroutines.coroutineContext

class DesktopOfflineDownloadStorage : OfflineDownloadStorage {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val appConfigDir: File = File(System.getProperty("user.home").orEmpty().ifBlank { "." }, ".sferaplay").apply { mkdirs() }
    private val customDirPrefFile: File = File(appConfigDir, "download_dir.txt")
    private val defaultDownloadDir: File = File(
        System.getProperty("user.home").orEmpty().ifBlank { "." },
        "Downloads/SferaPlay"
    ).apply { mkdirs() }
    private val legacyIndexFile: File = File(defaultDownloadDir, "downloads.json")
    private val indexFile: File = File(appConfigDir, "downloads.json")
    private var trayIcon: TrayIcon? = null

    private fun readCustomDir(): File? {
        if (!customDirPrefFile.isFile) return null
        val path = runCatching { customDirPrefFile.readText().trim() }.getOrNull().orEmpty()
        if (path.isBlank()) return null
        val dir = File(path)
        return if (dir.isDirectory || dir.mkdirs()) dir else null
    }

    private fun activeDownloadDir(): File = readCustomDir() ?: defaultDownloadDir

    override val downloadDirectoryPath: String get() = activeDownloadDir().absolutePath
    override val canOpenDirectory: Boolean = true
    override val canChangeDirectory: Boolean = true
    override val hasCustomDirectory: Boolean get() = readCustomDir() != null

    private fun formatBytes(bytes: Long): String {
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(Locale.US, "%.2f GB", mb / 1024.0)
        } else {
            String.format(Locale.US, "%.1f MB", mb)
        }
    }

    private fun ensureTrayIcon(): TrayIcon? {
        trayIcon?.let { return it }
        if (GraphicsEnvironment.isHeadless() || !SystemTray.isSupported()) return null
        return runCatching {
            val img = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB).apply {
                val g = createGraphics()
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g.color = Color(0x12, 0xB5, 0xE5)
                g.fillOval(0, 0, 16, 16)
                g.color = Color.WHITE
                g.fillPolygon(intArrayOf(6, 12, 6), intArrayOf(4, 8, 12), 3)
                g.dispose()
            }
            TrayIcon(img, "SferaPlay").apply {
                isImageAutoSize = true
                addActionListener { openDownloadDirectory() }
                SystemTray.getSystemTray().add(this)
            }.also { trayIcon = it }
        }.getOrNull()
    }

    private fun showSystemToast(title: String, message: String, type: TrayIcon.MessageType) {
        SwingUtilities.invokeLater {
            runCatching {
                ensureTrayIcon()?.displayMessage(title, message, type)
            }
        }
    }

    override fun onDownloadStarted(itemId: String, title: String) {
        showSystemToast(AppStringsRegistry.current.platform.dlToastStarted, title, TrayIcon.MessageType.INFO)
    }

    override fun onDownloadCompleted(itemId: String, title: String, totalBytes: Long) {
        val suffix = if (totalBytes > 0L) " (${formatBytes(totalBytes)})" else ""
        showSystemToast(AppStringsRegistry.current.platform.dlToastCompleted, "$title$suffix", TrayIcon.MessageType.INFO)
    }

    override fun onDownloadFailed(itemId: String, title: String, errorMessage: String) {
        showSystemToast(AppStringsRegistry.current.platform.dlToastError, "$title — ${errorMessage.take(100)}", TrayIcon.MessageType.ERROR)
    }

    override fun release() {
        val existing = trayIcon ?: return
        trayIcon = null
        SwingUtilities.invokeLater {
            runCatching {
                if (SystemTray.isSupported()) {
                    SystemTray.getSystemTray().remove(existing)
                }
            }
        }
    }

    override fun openDownloadDirectory() {
        runCatching {
            val dir = activeDownloadDir().apply { mkdirs() }
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(dir)
            }
        }
    }

    override fun pickDownloadDirectory(onChanged: (Result<String>) -> Unit) {
        if (GraphicsEnvironment.isHeadless()) {
            onChanged(Result.failure(IllegalStateException("Výběr složky není v bezhlavém režimu dostupný.")))
            return
        }
        SwingUtilities.invokeLater {
            runCatching {
                val chooser = JFileChooser(activeDownloadDir()).apply {
                    fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                    isAcceptAllFileFilterUsed = false
                    dialogTitle = "Vyberte složku pro offline stahování"
                }
                val res = chooser.showOpenDialog(null)
                if (res == JFileChooser.APPROVE_OPTION) {
                    val chosen = chooser.selectedFile
                    if (chosen != null) {
                        chosen.mkdirs()
                        appConfigDir.mkdirs()
                        customDirPrefFile.writeText(chosen.absolutePath)
                        onChanged(Result.success(chosen.absolutePath))
                    }
                }
            }.onFailure { err ->
                onChanged(Result.failure(err))
            }
        }
    }

    override fun resetDownloadDirectory(onChanged: (String) -> Unit) {
        runCatching { customDirPrefFile.delete() }
        onChanged(downloadDirectoryPath)
    }

    override suspend fun loadIndex(): List<OfflineDownloadItem> = withContext(Dispatchers.IO) {
        if (!indexFile.isFile && legacyIndexFile.isFile) {
            runCatching { legacyIndexFile.copyTo(indexFile, overwrite = false) }
        }
        if (!indexFile.isFile) return@withContext emptyList()
        runCatching {
            json.decodeFromString(ListSerializer(OfflineDownloadItem.serializer()), indexFile.readText())
        }.getOrDefault(emptyList())
    }

    override suspend fun saveIndex(items: List<OfflineDownloadItem>) {
        withContext(Dispatchers.IO) {
            appConfigDir.mkdirs()
            runCatching {
                indexFile.writeText(json.encodeToString(ListSerializer(OfflineDownloadItem.serializer()), items))
            }
        }
    }

    override fun targetFilePath(itemId: String, title: String, container: String): String {
        val ext = container.trim().trimStart('.').ifBlank { "mkv" }.lowercase()
        val safeTitle = sanitizeDownloadFileName(title)
        val suffix = itemId.take(8)
        return File(activeDownloadDir(), "$safeTitle [$suffix].$ext").absolutePath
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
        onDestinationResolved: (String) -> Unit,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        val destFile = File(destPath)
        destFile.parentFile?.mkdirs()
        val partFile = File("$destPath.part")
        val conn = (java.net.URI(url).toURL().openConnection() as HttpURLConnection).apply {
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
}
