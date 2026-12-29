package cz.embyplayer.files

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.Settings
import cz.embyplayer.model.FileEntry
import cz.embyplayer.model.FileEntryKind
import cz.embyplayer.model.FileLocation
import cz.embyplayer.model.FileTransferProgress
import cz.embyplayer.model.QrTransferInfo
import cz.embyplayer.model.SmbShareConfig
import cz.embyplayer.model.StorageBookmark
import cz.embyplayer.model.StorageBookmarkKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

actual object FileManagerPlatform {
    private var appContext: Context? = null
    private var fileUriResolver: ((File) -> Uri)? = null

    fun configure(context: Context, uriResolver: (File) -> Uri) {
        appContext = context.applicationContext
        fileUriResolver = uriResolver
    }

    private fun resolveUri(file: File): Uri {
        val resolver = fileUriResolver ?: error("FileManagerPlatform URI resolver není nastavený.")
        return resolver(file)
    }

    private fun requireContext(): Context =
        appContext ?: error("FileManagerPlatform není inicializovaný.")

    actual fun hasAllFilesAccess(): Boolean = Environment.isExternalStorageManager()

    actual fun requestAllFilesAccess() {
        val ctx = appContext ?: return
        val appIntent = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${ctx.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val fallbackIntent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(appIntent) }
            .onFailure { runCatching { ctx.startActivity(fallbackIntent) } }
    }

    actual fun listLocalBookmarks(offlineDownloadPath: String?): List<StorageBookmark> {
        val result = mutableListOf<StorageBookmark>()
        val extRoot = Environment.getExternalStorageDirectory()
        if (extRoot != null) {
            result.add(
                StorageBookmark(
                    id = "internal",
                    label = "Interní úložiště",
                    kind = StorageBookmarkKind.INTERNAL,
                    location = FileLocation.Local(extRoot.absolutePath),
                    detail = extRoot.absolutePath
                )
            )
            val downloadsDir = File(extRoot, Environment.DIRECTORY_DOWNLOADS)
            if (downloadsDir.exists()) {
                result.add(
                    StorageBookmark(
                        id = "downloads",
                        label = "Stažené soubory",
                        kind = StorageBookmarkKind.DOWNLOADS,
                        location = FileLocation.Local(downloadsDir.absolutePath),
                        detail = downloadsDir.absolutePath
                    )
                )
            }
            val moviesDir = File(extRoot, Environment.DIRECTORY_MOVIES)
            if (moviesDir.exists()) {
                result.add(
                    StorageBookmark(
                        id = "movies",
                        label = "Filmy / Videa",
                        kind = StorageBookmarkKind.VIDEOS,
                        location = FileLocation.Local(moviesDir.absolutePath),
                        detail = moviesDir.absolutePath
                    )
                )
            }
        }
        if (!offlineDownloadPath.isNullOrBlank() && !offlineDownloadPath.startsWith("content://")) {
            val f = File(offlineDownloadPath)
            if (f.exists()) {
                result.add(
                    StorageBookmark(
                        id = "offline",
                        label = "Offline Emby",
                        kind = StorageBookmarkKind.OFFLINE_EMBY,
                        location = FileLocation.Local(f.absolutePath),
                        detail = f.absolutePath
                    )
                )
            }
        }
        // Dynamically detect USB flash drives / SD cards
        appContext?.let { ctx ->
            val sm = ctx.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            sm?.storageVolumes?.forEach { vol ->
                if (!vol.isPrimary) {
                    val dir = runCatching { vol.directory }.getOrNull()
                    if (dir != null && dir.exists()) {
                        val label = vol.getDescription(ctx)?.takeIf { it.isNotBlank() } ?: dir.name
                        result.add(
                            StorageBookmark(
                                id = "vol:${dir.absolutePath}",
                                label = label,
                                kind = StorageBookmarkKind.USB,
                                location = FileLocation.Local(dir.absolutePath),
                                detail = dir.absolutePath
                            )
                        )
                    }
                }
            }
            ctx.getExternalFilesDir(null)?.let { appDir ->
                if (result.none { (it.location as? FileLocation.Local)?.path == appDir.absolutePath }) {
                    result.add(
                        StorageBookmark(
                            id = "app_files",
                            label = "Složka aplikace",
                            kind = StorageBookmarkKind.DRIVE,
                            location = FileLocation.Local(appDir.absolutePath),
                            detail = appDir.absolutePath
                        )
                    )
                }
            }
        }
        return result
    }

    actual fun parentOf(location: FileLocation): FileLocation? {
        val parent = FileManagerJvmCore.parentOf(location) ?: return null
        if (parent is FileLocation.Local) {
            val parentFile = File(parent.path)
            if (!parentFile.canRead()) return null
        }
        return parent
    }

    actual fun formatLocationLabel(location: FileLocation, smbShares: List<SmbShareConfig>): String =
        FileManagerJvmCore.formatLocationLabel(location, smbShares)

    actual suspend fun listDirectory(
        location: FileLocation,
        smbShares: List<SmbShareConfig>,
        showHidden: Boolean
    ): Result<List<FileEntry>> = FileManagerJvmCore.listDirectory(location, smbShares, showHidden)

    actual suspend fun createDirectory(
        parent: FileLocation,
        name: String,
        smbShares: List<SmbShareConfig>
    ): Result<Unit> = FileManagerJvmCore.createDirectory(parent, name, smbShares)

    actual suspend fun renameEntry(
        entry: FileEntry,
        newName: String,
        smbShares: List<SmbShareConfig>
    ): Result<Unit> = FileManagerJvmCore.renameEntry(entry, newName, smbShares)

    actual suspend fun deleteEntries(
        entries: List<FileEntry>,
        smbShares: List<SmbShareConfig>,
        onProgress: (FileTransferProgress) -> Unit
    ): Result<Unit> = FileManagerJvmCore.deleteEntries(entries, smbShares, onProgress)

    actual suspend fun copyOrMoveEntries(
        entries: List<FileEntry>,
        destinationDir: FileLocation,
        move: Boolean,
        smbShares: List<SmbShareConfig>,
        onProgress: (FileTransferProgress) -> Unit
    ): Result<Unit> = FileManagerJvmCore.copyOrMoveEntries(entries, destinationDir, move, smbShares, onProgress)

    actual suspend fun testSmbShare(config: SmbShareConfig): Result<String> =
        FileManagerJvmCore.testSmbShare(config)

    actual suspend fun openOrInstallFile(
        entry: FileEntry,
        smbShares: List<SmbShareConfig>,
        onStatus: (String) -> Unit
    ): Result<String> = runCatching {
        val ctx = requireContext()
        val localFile = when (val loc = entry.location) {
            is FileLocation.Local -> File(loc.path)
            is FileLocation.Smb -> {
                val targetDir = if (entry.kind == FileEntryKind.APK) {
                    File(ctx.cacheDir, "updates")
                } else {
                    File(ctx.cacheDir, "fm_open")
                }
                FileManagerJvmCore.downloadSmbFileToLocal(
                    entry = entry,
                    smbShares = smbShares,
                    targetFile = File(targetDir, entry.name),
                    onStatus = onStatus
                )
            }
        }
        withContext(Dispatchers.Main) {
            if (entry.kind == FileEntryKind.APK) {
                if (!ctx.packageManager.canRequestPackageInstalls()) {
                    val settingsIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${ctx.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ctx.startActivity(settingsIntent)
                    return@withContext "Povolte instalaci z neznámých zdrojů a klepněte znovu."
                }
                val uri = resolveUri(localFile)
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    clipData = ClipData.newRawUri("apk", uri)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                ctx.startActivity(installIntent)
                "Spuštěn instalátor APK: ${entry.name}"
            } else {
                val uri = resolveUri(localFile)
                val mime = FileManagerJvmCore.guessMimeType(entry.name)
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mime)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                ctx.startActivity(viewIntent)
                "Otevřeno: ${entry.name}"
            }
        }
    }

    actual suspend fun resolvePlaybackUrl(
        entry: FileEntry,
        smbShares: List<SmbShareConfig>
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            when (val loc = entry.location) {
                is FileLocation.Local -> {
                    "file://${loc.path.replace('\\', '/')}"
                }
                is FileLocation.Smb -> {
                    val cfg = smbShares.firstOrNull { it.id == loc.shareId }
                        ?: error("SMB sdílení nenalezeno.")
                    FileManagerJvmCore.startSmbMediaProxy(cfg, loc.path, entry.name)
                }
            }
        }
    }

    actual fun startQrTransferServer(
        targetDir: FileLocation,
        smbShares: List<SmbShareConfig>,
        onFilesChanged: (uploadedFileName: String?) -> Unit
    ): Result<QrTransferInfo> = QrFileTransferServer.start(targetDir, smbShares, onFilesChanged)

    actual fun stopQrTransferServer() = QrFileTransferServer.stop()

    actual fun stopMediaProxy() = FileManagerJvmCore.stopMediaProxy()
}
