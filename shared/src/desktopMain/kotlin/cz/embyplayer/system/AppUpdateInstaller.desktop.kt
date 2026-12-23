package cz.embyplayer.system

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
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import kotlin.system.exitProcess
import kotlin.time.Duration.Companion.milliseconds

actual object AppUpdateInstaller {
    private const val RPI_UPDATE_SCRIPT = "/usr/local/bin/embyplayer-update.sh"
    private val SHA256_REGEX = Regex("""\b([0-9a-fA-F]{64})\b""")

    private enum class DesktopPlatform {
        WINDOWS,
        LINUX_KIOSK,
        LINUX_DESKTOP,
        MACOS,
        OTHER
    }

    private fun detectPlatform(): DesktopPlatform {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        return when {
            os.contains("win") -> DesktopPlatform.WINDOWS
            os.contains("mac") -> DesktopPlatform.MACOS
            os.contains("linux") -> {
                val isKiosk = System.getenv("EMBYPLAYER_KIOSK") == "1"
                val hasHelper = File(RPI_UPDATE_SCRIPT).isFile
                if (isKiosk && hasHelper) DesktopPlatform.LINUX_KIOSK else DesktopPlatform.LINUX_DESKTOP
            }
            else -> DesktopPlatform.OTHER
        }
    }

    private fun isArm64(): Boolean {
        val arch = System.getProperty("os.arch").orEmpty().lowercase()
        return arch.contains("aarch64") || arch.contains("arm64")
    }

    private fun selectAsset(info: AppUpdateInfo, platform: DesktopPlatform): ReleaseAsset? {
        val arm64 = isArm64()
        return when (platform) {
            DesktopPlatform.WINDOWS -> {
                val msis = info.assets.filter { it.name.endsWith(".msi", ignoreCase = true) }
                if (arm64) {
                    msis.firstOrNull { it.name.contains("arm64", true) || it.name.contains("aarch64", true) }
                        ?: msis.firstOrNull()
                } else {
                    msis.firstOrNull { !it.name.contains("arm64", true) && !it.name.contains("aarch64", true) }
                        ?: msis.firstOrNull()
                }
            }
            DesktopPlatform.LINUX_KIOSK -> {
                val tarballs = info.assets.filter { it.name.endsWith(".tar.gz", ignoreCase = true) }
                if (arm64) {
                    tarballs.firstOrNull { it.name.contains("arm64", true) || it.name.contains("aarch64", true) }
                } else {
                    tarballs.firstOrNull {
                        it.name.contains("x64", true) || it.name.contains("amd64", true) || it.name.contains("x86_64", true)
                    }
                }
            }
            DesktopPlatform.LINUX_DESKTOP -> {
                val debs = info.assets.filter { it.name.endsWith(".deb", ignoreCase = true) }
                if (arm64) {
                    debs.firstOrNull { it.name.contains("arm64", true) || it.name.contains("aarch64", true) }
                } else {
                    debs.firstOrNull {
                        it.name.contains("amd64", true) || it.name.contains("x86_64", true) || it.name.contains("x64", true)
                    } ?: debs.firstOrNull { !it.name.contains("arm64", true) && !it.name.contains("aarch64", true) }
                }
            }
            DesktopPlatform.MACOS, DesktopPlatform.OTHER -> null
        }
    }

    actual fun getSupport(info: AppUpdateInfo): UpdateInstallSupport {
        val u = AppStringsRegistry.current.update
        val platform = detectPlatform()
        val asset = selectAsset(info, platform)
        return when (platform) {
            DesktopPlatform.WINDOWS -> {
                if (asset != null) {
                    UpdateInstallSupport(supported = true, buttonLabel = u.installButtonWindows)
                } else {
                    UpdateInstallSupport(supported = false, note = u.missingInstallerAsset(".msi"))
                }
            }
            DesktopPlatform.LINUX_KIOSK -> {
                if (asset != null) {
                    UpdateInstallSupport(supported = true, buttonLabel = u.installButtonLinuxKiosk)
                } else {
                    UpdateInstallSupport(supported = false, note = u.missingInstallerAsset(".tar.gz"))
                }
            }
            DesktopPlatform.LINUX_DESKTOP -> {
                val isKioskWithoutHelper = System.getenv("EMBYPLAYER_KIOSK") == "1" && !File(RPI_UPDATE_SCRIPT).isFile
                when {
                    isKioskWithoutHelper -> UpdateInstallSupport(
                        supported = false,
                        note = u.olderKioskNote(RPI_UPDATE_SCRIPT)
                    )
                    asset != null -> UpdateInstallSupport(supported = true, buttonLabel = u.installButtonLinuxDeb)
                    else -> UpdateInstallSupport(supported = false, note = u.missingInstallerAsset(".deb"))
                }
            }
            DesktopPlatform.MACOS -> UpdateInstallSupport(supported = false, note = u.macosNote)
            DesktopPlatform.OTHER -> UpdateInstallSupport(supported = false, note = u.unsupportedNote)
        }
    }

    actual suspend fun downloadAndInstall(
        info: AppUpdateInfo,
        onProgress: (progress: Float?, status: String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val u = AppStringsRegistry.current.update
        val platform = detectPlatform()
        val asset = selectAsset(info, platform)
            ?: return@withContext Result.failure(IllegalStateException(u.missingPlatformAsset))
        if (!asset.downloadUrl.startsWith("https://")) {
            return@withContext Result.failure(IllegalStateException(u.invalidHttpsUrl))
        }

        val safeVersion = info.latestVersion.replace(Regex("[^0-9A-Za-z._-]"), "_").ifBlank { "latest" }
        val targetFile = when (platform) {
            DesktopPlatform.WINDOWS -> {
                val tmpDir = System.getProperty("java.io.tmpdir")?.let(::File) ?: File(".")
                File(tmpDir, "embyplayer-update-$safeVersion.msi")
            }
            DesktopPlatform.LINUX_KIOSK -> File("/tmp", "embyplayer-update-$safeVersion.tar.gz")
            DesktopPlatform.LINUX_DESKTOP -> File("/tmp", "embyplayer-update-$safeVersion.deb")
            else -> return@withContext Result.failure(UnsupportedOperationException(u.unsupportedNote))
        }

        runCatching {
            val client = HttpClient()
            try {
                onProgress(0f, u.downloadingSimple(asset.name, "0.0"))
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

                when (platform) {
                    DesktopPlatform.WINDOWS -> {
                        onProgress(null, u.startingWindowsInstaller)
                        ProcessBuilder("msiexec", "/i", targetFile.absolutePath, "/passive", "/norestart")
                            .start()
                        onProgress(1f, u.windowsInstallerStarted)
                        delay(800.milliseconds)
                        exitProcess(0)
                    }
                    DesktopPlatform.LINUX_KIOSK -> {
                        onProgress(null, u.installingKioskUpdate)
                        val shaArg = expectedSha256 ?: "none"
                        val proc = ProcessBuilder(
                            "sudo",
                            "-n",
                            RPI_UPDATE_SCRIPT,
                            targetFile.absolutePath,
                            shaArg
                        )
                            .redirectErrorStream(true)
                            .start()
                        val output = proc.inputStream.bufferedReader().use { it.readText() }.trim()
                        val exitCode = proc.waitFor()
                        if (exitCode != 0) {
                            error(
                                output.lineSequence().lastOrNull()?.takeIf { it.isNotBlank() }
                                    ?: u.scriptFailed(exitCode)
                            )
                        }
                        onProgress(1f, u.kioskUpdateDone)
                        delay(900.milliseconds)
                        exitProcess(0)
                    }
                    DesktopPlatform.LINUX_DESKTOP -> {
                        if (!hasPkexec()) {
                            return@runCatching u.debDownloadedManual(targetFile.absolutePath)
                        }
                        onProgress(null, u.waitingForPkexec)
                        val proc = ProcessBuilder("pkexec", "apt", "install", "-y", targetFile.absolutePath)
                            .redirectErrorStream(true)
                            .start()
                        val output = proc.inputStream.bufferedReader().use { it.readText() }.trim()
                        val exitCode = proc.waitFor()
                        if (exitCode != 0) {
                            error(
                                output.lineSequence().lastOrNull()?.takeIf { it.isNotBlank() }
                                    ?: u.debInstallFailed(exitCode)
                            )
                        }
                        targetFile.delete()
                        u.debInstalledRestart
                    }
                    else -> error(u.unsupportedNote)
                }
            } finally {
                client.close()
            }
        }.onFailure {
            if (platform == DesktopPlatform.LINUX_KIOSK) {
                runCatching { targetFile.delete() }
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
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun hasPkexec(): Boolean {
        return runCatching {
            ProcessBuilder("which", "pkexec")
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
                .waitFor() == 0
        }.getOrDefault(false)
    }

    private fun formatMb(bytes: Long): String {
        val tenths = ((bytes * 10L) / (1024L * 1024L))
        return "${tenths / 10}.${tenths % 10}"
    }
}
