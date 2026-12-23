package cz.embyplayer.system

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
        val platform = detectPlatform()
        val asset = selectAsset(info, platform)
        return when (platform) {
            DesktopPlatform.WINDOWS -> {
                if (asset != null) {
                    UpdateInstallSupport(
                        supported = true,
                        buttonLabel = "Stáhnout a nainstalovat (.msi)"
                    )
                } else {
                    UpdateInstallSupport(
                        supported = false,
                        note = "V tomto vydání nebyl nalezen Windows instalátor (.msi)."
                    )
                }
            }
            DesktopPlatform.LINUX_KIOSK -> {
                if (asset != null) {
                    UpdateInstallSupport(
                        supported = true,
                        buttonLabel = "Stáhnout a aktualizovat kiosk"
                    )
                } else {
                    UpdateInstallSupport(
                        supported = false,
                        note = "Vydání neobsahuje balíček pro Raspberry Pi / Linux kiosk (.tar.gz)."
                    )
                }
            }
            DesktopPlatform.LINUX_DESKTOP -> {
                val isKioskWithoutHelper = System.getenv("EMBYPLAYER_KIOSK") == "1" && !File(RPI_UPDATE_SCRIPT).isFile
                when {
                    isKioskWithoutHelper -> UpdateInstallSupport(
                        supported = false,
                        note = "Tento starší kiosk obraz ještě nemá aktualizační skript ($RPI_UPDATE_SCRIPT). Aktualizujte jej novým obrazem nebo skriptem install-on-linux.sh."
                    )
                    asset != null -> UpdateInstallSupport(
                        supported = true,
                        buttonLabel = "Stáhnout a nainstalovat (.deb)"
                    )
                    else -> UpdateInstallSupport(
                        supported = false,
                        note = "V tomto vydání nebyl nalezen Linux balíček (.deb) pro vaši architekturu."
                    )
                }
            }
            DesktopPlatform.MACOS -> UpdateInstallSupport(
                supported = false,
                note = "Na macOS stáhněte nový DMG balíček z odkazu níže."
            )
            DesktopPlatform.OTHER -> UpdateInstallSupport(
                supported = false,
                note = "Automatická instalace není na tomto systému podporována."
            )
        }
    }

    actual suspend fun downloadAndInstall(
        info: AppUpdateInfo,
        onProgress: (progress: Float?, status: String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val platform = detectPlatform()
        val asset = selectAsset(info, platform)
            ?: return@withContext Result.failure(IllegalStateException("Nenalezen instalační balíček pro tuto platformu."))
        if (!asset.downloadUrl.startsWith("https://")) {
            return@withContext Result.failure(IllegalStateException("Neplatná adresa pro stažení (vyžadováno HTTPS)."))
        }

        val safeVersion = info.latestVersion.replace(Regex("[^0-9A-Za-z._-]"), "_").ifBlank { "latest" }
        val targetFile = when (platform) {
            DesktopPlatform.WINDOWS -> {
                val tmpDir = System.getProperty("java.io.tmpdir")?.let(::File) ?: File(".")
                File(tmpDir, "embyplayer-update-$safeVersion.msi")
            }
            DesktopPlatform.LINUX_KIOSK -> File("/tmp", "embyplayer-update-$safeVersion.tar.gz")
            DesktopPlatform.LINUX_DESKTOP -> File("/tmp", "embyplayer-update-$safeVersion.deb")
            else -> return@withContext Result.failure(UnsupportedOperationException("Platforma není podporována."))
        }

        runCatching {
            val client = HttpClient()
            try {
                onProgress(0f, "Stahuji ${asset.name}…")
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
                        "Stahuji ${asset.name}: $mbDown / ${formatMb(total)} MB (${((frac ?: 0f) * 100).toInt()} %)"
                    } else {
                        "Stahuji ${asset.name}: $mbDown MB…"
                    }
                    onProgress(frac, label)
                }

                if (expectedSha256 != null) {
                    onProgress(null, "Ověřuji kontrolní součet (SHA-256)…")
                    val actualSha256 = computeSha256(targetFile)
                    if (!actualSha256.equals(expectedSha256, ignoreCase = true)) {
                        targetFile.delete()
                        error("Stažený soubor neprošel ověřením SHA-256. Aktualizace byla zrušena.")
                    }
                }

                when (platform) {
                    DesktopPlatform.WINDOWS -> {
                        onProgress(null, "Spouštím Windows instalátor…")
                        ProcessBuilder("msiexec", "/i", targetFile.absolutePath, "/passive", "/norestart")
                            .start()
                        onProgress(1f, "Instalátor spuštěn — ukončuji aplikaci pro dokončení aktualizace…")
                        delay(800.milliseconds)
                        exitProcess(0)
                    }
                    DesktopPlatform.LINUX_KIOSK -> {
                        onProgress(null, "Instaluji aktualizaci kiosku…")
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
                                    ?: "Aktualizační skript skončil chybou (exit $exitCode)."
                            )
                        }
                        onProgress(1f, "Aktualizace dokončena — restartuji aplikaci…")
                        delay(900.milliseconds)
                        exitProcess(0)
                    }
                    DesktopPlatform.LINUX_DESKTOP -> {
                        if (!hasPkexec()) {
                            return@runCatching "Balíček byl stažen do ${targetFile.absolutePath}. Nainstalujte jej příkazem: sudo apt install -y ${targetFile.absolutePath}"
                        }
                        onProgress(null, "Čekám na potvrzení hesla správce (pkexec)…")
                        val proc = ProcessBuilder("pkexec", "apt", "install", "-y", targetFile.absolutePath)
                            .redirectErrorStream(true)
                            .start()
                        val output = proc.inputStream.bufferedReader().use { it.readText() }.trim()
                        val exitCode = proc.waitFor()
                        if (exitCode != 0) {
                            error(
                                output.lineSequence().lastOrNull()?.takeIf { it.isNotBlank() }
                                    ?: "Instalace balíčku selhala nebo byla zrušena (exit $exitCode)."
                            )
                        }
                        targetFile.delete()
                        "Aktualizace byla nainstalována. Restartujte aplikaci pro načtení nové verze."
                    }
                    else -> error("Platforma není podporována.")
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
            error("Stažení selhalo (HTTP ${response.status.value}).")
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
