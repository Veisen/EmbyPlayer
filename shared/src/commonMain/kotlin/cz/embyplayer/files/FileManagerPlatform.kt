package cz.embyplayer.files

import cz.embyplayer.model.FileEntry
import cz.embyplayer.model.FileLocation
import cz.embyplayer.model.FileTransferProgress
import cz.embyplayer.model.QrTransferInfo
import cz.embyplayer.model.SmbShareConfig
import cz.embyplayer.model.StorageBookmark

expect object FileManagerPlatform {
    fun hasAllFilesAccess(): Boolean

    fun requestAllFilesAccess()

    fun listLocalBookmarks(offlineDownloadPath: String?): List<StorageBookmark>

    fun parentOf(location: FileLocation): FileLocation?

    fun formatLocationLabel(location: FileLocation, smbShares: List<SmbShareConfig>): String

    suspend fun listDirectory(
        location: FileLocation,
        smbShares: List<SmbShareConfig>,
        showHidden: Boolean
    ): Result<List<FileEntry>>

    suspend fun createDirectory(
        parent: FileLocation,
        name: String,
        smbShares: List<SmbShareConfig>
    ): Result<Unit>

    suspend fun renameEntry(
        entry: FileEntry,
        newName: String,
        smbShares: List<SmbShareConfig>
    ): Result<Unit>

    suspend fun deleteEntries(
        entries: List<FileEntry>,
        smbShares: List<SmbShareConfig>,
        onProgress: (FileTransferProgress) -> Unit
    ): Result<Unit>

    suspend fun copyOrMoveEntries(
        entries: List<FileEntry>,
        destinationDir: FileLocation,
        move: Boolean,
        smbShares: List<SmbShareConfig>,
        onProgress: (FileTransferProgress) -> Unit
    ): Result<Unit>

    suspend fun testSmbShare(config: SmbShareConfig): Result<String>

    suspend fun openOrInstallFile(
        entry: FileEntry,
        smbShares: List<SmbShareConfig>,
        onStatus: (String) -> Unit
    ): Result<String>

    suspend fun resolvePlaybackUrl(
        entry: FileEntry,
        smbShares: List<SmbShareConfig>
    ): Result<String>

    fun startQrTransferServer(
        targetDir: FileLocation,
        smbShares: List<SmbShareConfig>,
        onFilesChanged: (uploadedFileName: String?) -> Unit
    ): Result<QrTransferInfo>

    fun stopQrTransferServer()

    fun stopMediaProxy()
}
