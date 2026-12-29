package cz.embyplayer.files

import cz.embyplayer.model.FileEntry
import cz.embyplayer.model.FileLocation
import cz.embyplayer.model.FileTransferProgress
import cz.embyplayer.model.QrTransferInfo
import cz.embyplayer.model.SmbShareConfig
import cz.embyplayer.model.StorageBookmark
import cz.embyplayer.model.StorageBookmarkKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File

actual object FileManagerPlatform {
    actual fun hasAllFilesAccess(): Boolean = true

    actual fun requestAllFilesAccess() = Unit

    actual fun listLocalBookmarks(offlineDownloadPath: String?): List<StorageBookmark> {
        val result = mutableListOf<StorageBookmark>()
        val home = File(System.getProperty("user.home", "."))
        if (home.exists()) {
            result.add(
                StorageBookmark(
                    id = "home",
                    label = "Domů",
                    kind = StorageBookmarkKind.HOME,
                    location = FileLocation.Local(home.absolutePath),
                    detail = home.absolutePath
                )
            )
            val downloads = File(home, "Downloads")
            if (downloads.exists()) {
                result.add(
                    StorageBookmark(
                        id = "downloads",
                        label = "Stažené",
                        kind = StorageBookmarkKind.DOWNLOADS,
                        location = FileLocation.Local(downloads.absolutePath),
                        detail = downloads.absolutePath
                    )
                )
            }
            val videos = File(home, "Videos")
            if (videos.exists()) {
                result.add(
                    StorageBookmark(
                        id = "videos",
                        label = "Videa",
                        kind = StorageBookmarkKind.VIDEOS,
                        location = FileLocation.Local(videos.absolutePath),
                        detail = videos.absolutePath
                    )
                )
            }
        }
        if (!offlineDownloadPath.isNullOrBlank()) {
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
        File.listRoots()?.forEach { root ->
            if (root.exists()) {
                val label = root.absolutePath.trimEnd('\\').ifEmpty { "/" }
                result.add(
                    StorageBookmark(
                        id = "root:${root.absolutePath}",
                        label = "Disk $label",
                        kind = StorageBookmarkKind.DRIVE,
                        location = FileLocation.Local(root.absolutePath),
                        detail = root.absolutePath
                    )
                )
            }
        }
        return result
    }

    actual fun parentOf(location: FileLocation): FileLocation? = FileManagerJvmCore.parentOf(location)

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
        val localFile = when (val loc = entry.location) {
            is FileLocation.Local -> File(loc.path)
            is FileLocation.Smb -> {
                val tmpDir = File(System.getProperty("java.io.tmpdir"), "embyplayer-fm")
                FileManagerJvmCore.downloadSmbFileToLocal(
                    entry = entry,
                    smbShares = smbShares,
                    targetFile = File(tmpDir, entry.name),
                    onStatus = onStatus
                )
            }
        }
        withContext(Dispatchers.IO) {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(localFile)
                "Otevřeno: ${entry.name}"
            } else {
                error("Systémové otevírání souborů není na této platformě podporováno.")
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
                    File(loc.path).toURI().toString()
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
