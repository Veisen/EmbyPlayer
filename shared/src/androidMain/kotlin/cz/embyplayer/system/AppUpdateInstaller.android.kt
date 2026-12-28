package cz.embyplayer.system

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import cz.embyplayer.i18n.AppStringsRegistry
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.Locale

actual object AppUpdateInstaller {
    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    private const val UPDATES_DIR_NAME = "updates"
    private val SHA256_REGEX = Regex("""\b([0-9a-fA-F]{64})\b""")

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var contentUriResolver: ((File) -> Uri)? = null

    fun configure(context: Context, resolveContentUri: (File) -> Uri) {
        appContext = context.applicationContext
        contentUriResolver = resolveContentUri
    }

    private fun selectApkAsset(info: AppUpdateInfo): ReleaseAsset? {
        val apks = info.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        return apks.firstOrNull { it.name.equals("app-release.apk", ignoreCase = true) }
            ?: apks.firstOrNull { it.name.contains("release", ignoreCase = true) }
            ?: apks.firstOrNull { !it.name.contains("debug", ignoreCase = true) }
            ?: apks.firstOrNull()
    }

    actual fun getSupport(info: AppUpdateInfo): UpdateInstallSupport {
        val u = AppStringsRegistry.current.update
        if (appContext == null || contentUriResolver == null) {
            return UpdateInstallSupport(supported = false, note = u.androidNote)
        }
        val asset = selectApkAsset(info)
        return if (asset != null) {
            UpdateInstallSupport(supported = true, buttonLabel = u.installButtonAndroid)
        } else {
            UpdateInstallSupport(supported = false, note = u.missingInstallerAsset(".apk"))
        }
    }

    actual suspend fun downloadAndInstall(
        info: AppUpdateInfo,
        onProgress: (progress: Float?, status: String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val u = AppStringsRegistry.current.update
        val context = appContext
            ?: return@withContext Result.failure(IllegalStateException(u.androidNote))
        val resolveUri = contentUriResolver
            ?: return@withContext Result.failure(IllegalStateException(u.androidNote))
        val asset = selectApkAsset(info)
            ?: return@withContext Result.failure(IllegalStateException(u.missingInstallerAsset(".apk")))
        if (!asset.downloadUrl.startsWith("https://")) {
            return@withContext Result.failure(IllegalStateException(u.invalidHttpsUrl))
        }

        val updatesDir = File(context.cacheDir, UPDATES_DIR_NAME)
        if (!updatesDir.exists() && !updatesDir.mkdirs()) {
            return@withContext Result.failure(IllegalStateException("Cannot create updates directory"))
        }
        val safeVersion = info.latestVersion.replace(Regex("[^0-9A-Za-z._-]"), "_").ifBlank { "latest" }
        val targetFile = File(updatesDir, "embyplayer-update-$safeVersion.apk")

        runCatching {
            val client = HttpClient()
            try {
                val expectedSha256 = info.findChecksumAssetFor(asset)?.let { sumAsset ->
                    runCatching {
                        val sumResp = client.get(sumAsset.downloadUrl) {
                            header(HttpHeaders.UserAgent, "EmbyPlayer/${AppUpdateChecker.CURRENT_APP_VERSION}")
                        }
                        if (sumResp.status.isSuccess()) {
                            SHA256_REGEX.find(sumResp.bodyAsText())?.groupValues?.get(1)?.lowercase()
                        } else {
                            null
                        }
                    }.getOrNull()
                }

                // Clean older update APKs / partial files
                updatesDir.listFiles()?.forEach { file ->
                    if (file.absolutePath != targetFile.absolutePath) {
                        runCatching { file.delete() }
                    }
                }

                val alreadyVerified = targetFile.isFile &&
                    targetFile.length() > 0L &&
                    expectedSha256 != null &&
                    computeSha256(targetFile).equals(expectedSha256, ignoreCase = true)

                if (!alreadyVerified) {
                    onProgress(0f, u.downloadingSimple(asset.name, "0.0"))
                    downloadToFile(client, asset, targetFile) { downloaded, total ->
                        val frac = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
                        val mbDown = formatMb(downloaded)
                        val label = if (total > 0L) {
                            u.downloadingProgress(asset.name, mbDown, formatMb(total), ((frac ?: 0f) * 100).toInt())
                        } else {
                            u.downloadingSimple(asset.name, mbDown)
                        }
                        onProgress(frac, label)
                    }

                    if (expectedSha256 != null) {
                        onProgress(null, u.verifyingSha256)
                        val actualSha256 = computeSha256(targetFile)
                        if (!actualSha256.equals(expectedSha256, ignoreCase = true)) {
                            targetFile.delete()
                            error(u.sha256Mismatch)
                        }
                    }
                }

                withContext(Dispatchers.Main) {
                    if (!context.packageManager.canRequestPackageInstalls()) {
                        val settingsIntent = Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${context.packageName}")
                        ).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(settingsIntent)
                        u.androidUnknownSourcesRequired
                    } else {
                        val apkUri = resolveUri(targetFile)
                        val installIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(apkUri, APK_MIME_TYPE)
                            clipData = ClipData.newRawUri("apk", apkUri)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(installIntent)
                        u.androidInstallerStarted
                    }
                }
            } finally {
                client.close()
            }
        }
    }

    private suspend fun downloadToFile(
        client: HttpClient,
        asset: ReleaseAsset,
        target: File,
        onBytes: (downloaded: Long, total: Long) -> Unit
    ) {
        val response = client.get(asset.downloadUrl) {
            header(HttpHeaders.UserAgent, "EmbyPlayer/${AppUpdateChecker.CURRENT_APP_VERSION}")
        }
        if (!response.status.isSuccess()) {
            error(AppStringsRegistry.current.update.downloadFailedHttp(response.status.value))
        }
        val channel = response.bodyAsChannel()
        val total = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()?.takeIf { it > 0L }
            ?: asset.sizeBytes
        val tempPart = File(target.parentFile, "${target.name}.part")
        if (tempPart.exists()) tempPart.delete()
        val buffer = ByteArray(64 * 1024)
        var downloaded = 0L
        var lastReported = 0L
        try {
            tempPart.outputStream().buffered().use { out ->
                while (true) {
                    val read = channel.readAvailable(buffer, 0, buffer.size)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    downloaded += read
                    if (downloaded - lastReported >= 128 * 1024 || downloaded == total) {
                        lastReported = downloaded
                        onBytes(downloaded, total)
                    }
                }
            }
            onBytes(downloaded, total)
            if (target.exists()) target.delete()
            if (!tempPart.renameTo(target)) {
                tempPart.copyTo(target, overwrite = true)
                tempPart.delete()
            }
        } catch (e: Throwable) {
            tempPart.delete()
            throw e
        }
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(Locale.US, it) }
    }

    private fun formatMb(bytes: Long): String =
        String.format(Locale.US, "%.1f", bytes.toDouble() / (1024.0 * 1024.0))
}
