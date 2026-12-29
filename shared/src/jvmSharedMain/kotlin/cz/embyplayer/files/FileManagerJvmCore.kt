package cz.embyplayer.files

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.protocol.commons.EnumWithValue
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import cz.embyplayer.model.FileEntry
import cz.embyplayer.model.FileLocation
import cz.embyplayer.model.FileTransferProgress
import cz.embyplayer.model.SmbShareConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.coroutines.coroutineContext

internal object FileManagerJvmCore {
    private const val COPY_BUFFER_SIZE = 128 * 1024

    private val smbClientConfig: SmbConfig = SmbConfig.builder()
        .withTimeout(20, TimeUnit.SECONDS)
        .withSoTimeout(25, TimeUnit.SECONDS)
        .build()

    fun findBestLanIpv4(): String? {
        val candidates = mutableListOf<String>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback || nif.isVirtual) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        val host = addr.hostAddress ?: continue
                        candidates.add(host)
                    }
                }
            }
        }
        return candidates.firstOrNull { it.startsWith("192.168.") }
            ?: candidates.firstOrNull { it.startsWith("10.") }
            ?: candidates.firstOrNull { it.startsWith("172.") }
            ?: candidates.firstOrNull()
    }

    fun sanitizeEntryName(raw: String): String {
        val trimmed = raw.trim()
            .replace('\\', '_')
            .replace('/', '_')
            .replace("\u0000", "")
        if (trimmed.isBlank() || trimmed == "." || trimmed == "..") {
            return ""
        }
        return trimmed
    }

    fun normalizeRelativeSmbPath(path: String): String =
        path.replace('\\', '/').trim('/').split('/')
            .filter { it.isNotBlank() && it != "." && it != ".." }
            .joinToString("/")

    private fun joinSmbRelative(base: String, child: String): String {
        val b = normalizeRelativeSmbPath(base)
        val c = normalizeRelativeSmbPath(child)
        return when {
            b.isEmpty() -> c
            c.isEmpty() -> b
            else -> "$b/$c"
        }
    }

    private fun toSmbWirePath(shareCfg: SmbShareConfig, relPath: String): String {
        val combined = joinSmbRelative(shareCfg.basePath, relPath)
        return combined.replace('/', '\\')
    }

    fun parentOf(location: FileLocation): FileLocation? = when (location) {
        is FileLocation.Local -> {
            val f = File(location.path)
            val parent = f.parentFile ?: return null
            if (parent.absolutePath == f.absolutePath) null else FileLocation.Local(parent.absolutePath)
        }
        is FileLocation.Smb -> {
            val norm = normalizeRelativeSmbPath(location.path)
            if (norm.isEmpty()) null
            else {
                val idx = norm.lastIndexOf('/')
                FileLocation.Smb(location.shareId, if (idx < 0) "" else norm.substring(0, idx))
            }
        }
    }

    fun formatLocationLabel(location: FileLocation, smbShares: List<SmbShareConfig>): String = when (location) {
        is FileLocation.Local -> location.path
        is FileLocation.Smb -> {
            val cfg = smbShares.firstOrNull { it.id == location.shareId }
            val name = cfg?.name ?: "SMB"
            val sub = normalizeRelativeSmbPath(location.path)
            if (sub.isEmpty()) "smb://$name/" else "smb://$name/$sub"
        }
    }

    private inline fun <T> withSmbShare(config: SmbShareConfig, block: (DiskShare) -> T): T {
        val client = SMBClient(smbClientConfig)
        var connection: Connection? = null
        var session: Session? = null
        var share: DiskShare? = null
        try {
            connection = client.connect(config.host.trim(), config.port.coerceIn(1, 65535))
            val auth = when {
                config.guest -> AuthenticationContext.guest()
                config.username.isBlank() && config.password.isBlank() -> AuthenticationContext.anonymous()
                else -> AuthenticationContext(
                    config.username.trim(),
                    config.password.toCharArray(),
                    config.domain.trim()
                )
            }
            session = connection.authenticate(auth)
            share = session.connectShare(config.share.trim().trim('/', '\\')) as DiskShare
            return block(share)
        } finally {
            runCatching { share?.close() }
            runCatching { session?.close() }
            runCatching { connection?.close() }
            runCatching { client.close() }
        }
    }

    suspend fun testSmbShare(config: SmbShareConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.host.isNotBlank()) { "Zadejte adresu SMB serveru." }
            require(config.share.isNotBlank()) { "Zadejte název sdílené složky (share)." }
            val count = withSmbShare(config) { disk ->
                val wire = toSmbWirePath(config, "")
                disk.list(wire).count { it.fileName != "." && it.fileName != ".." }
            }
            "Připojení OK ($count položek ve sdílené složce)."
        }
    }

    suspend fun listDirectory(
        location: FileLocation,
        smbShares: List<SmbShareConfig>,
        showHidden: Boolean
    ): Result<List<FileEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            when (location) {
                is FileLocation.Local -> {
                    val dir = File(location.path)
                    if (!dir.exists()) error("Složka neexistuje: ${location.path}")
                    if (!dir.isDirectory) error("Cesta není složka: ${location.path}")
                    val children = dir.listFiles()
                        ?: error("K této složce není oprávnění ke čtení.")
                    children
                        .filter { showHidden || !it.name.startsWith('.') }
                        .map { f ->
                            FileEntry(
                                name = f.name,
                                location = FileLocation.Local(f.absolutePath),
                                isDirectory = f.isDirectory,
                                sizeBytes = if (f.isDirectory) -1L else f.length(),
                                lastModifiedMs = f.lastModified()
                            )
                        }
                }
                is FileLocation.Smb -> {
                    val cfg = smbShares.firstOrNull { it.id == location.shareId }
                        ?: error("SMB sdílení nenalezeno.")
                    val norm = normalizeRelativeSmbPath(location.path)
                    withSmbShare(cfg) { disk ->
                        val wire = toSmbWirePath(cfg, norm)
                        disk.list(wire)
                            .filter { it.fileName != "." && it.fileName != ".." }
                            .filter { showHidden || !it.fileName.startsWith('.') }
                            .map { info ->
                                val isDir = EnumWithValue.EnumUtils.isSet(
                                    info.fileAttributes,
                                    FileAttributes.FILE_ATTRIBUTE_DIRECTORY
                                )
                                FileEntry(
                                    name = info.fileName,
                                    location = FileLocation.Smb(cfg.id, joinSmbRelative(norm, info.fileName)),
                                    isDirectory = isDir,
                                    sizeBytes = if (isDir) -1L else info.endOfFile,
                                    lastModifiedMs = runCatching { info.lastWriteTime.toEpochMillis() }.getOrDefault(0L)
                                )
                            }
                    }
                }
            }
        }
    }

    suspend fun createDirectory(
        parent: FileLocation,
        name: String,
        smbShares: List<SmbShareConfig>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = sanitizeEntryName(name)
            require(cleanName.isNotEmpty()) { "Neplatný název složky." }
            when (parent) {
                is FileLocation.Local -> {
                    val target = File(parent.path, cleanName)
                    if (target.exists()) error("Složka nebo soubor už existuje.")
                    if (!target.mkdirs()) error("Nepodařilo se vytvořit složku.")
                }
                is FileLocation.Smb -> {
                    val cfg = smbShares.firstOrNull { it.id == parent.shareId }
                        ?: error("SMB sdílení nenalezeno.")
                    val newRel = joinSmbRelative(parent.path, cleanName)
                    withSmbShare(cfg) { disk ->
                        val wire = toSmbWirePath(cfg, newRel)
                        if (disk.folderExists(wire) || disk.fileExists(wire)) {
                            error("Složka nebo soubor už existuje.")
                        }
                        disk.mkdir(wire)
                    }
                }
            }
        }
    }

    suspend fun renameEntry(
        entry: FileEntry,
        newName: String,
        smbShares: List<SmbShareConfig>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = sanitizeEntryName(newName)
            require(cleanName.isNotEmpty()) { "Neplatný název." }
            if (cleanName == entry.name) return@runCatching
            when (val loc = entry.location) {
                is FileLocation.Local -> {
                    val src = File(loc.path)
                    val dst = File(src.parentFile, cleanName)
                    if (dst.exists()) error("Cíl s tímto názvem už existuje.")
                    if (!src.renameTo(dst)) error("Přejmenování selhalo.")
                }
                is FileLocation.Smb -> {
                    val cfg = smbShares.firstOrNull { it.id == loc.shareId }
                        ?: error("SMB sdílení nenalezeno.")
                    val parentRel = normalizeRelativeSmbPath(loc.path).substringBeforeLast('/', "")
                    val newRel = joinSmbRelative(parentRel, cleanName)
                    withSmbShare(cfg) { disk ->
                        val oldWire = toSmbWirePath(cfg, loc.path)
                        val newWire = toSmbWirePath(cfg, newRel)
                        if (disk.fileExists(newWire) || disk.folderExists(newWire)) {
                            error("Cíl s tímto názvem už existuje.")
                        }
                        val access = setOf(AccessMask.DELETE, AccessMask.GENERIC_READ)
                        if (entry.isDirectory) {
                            disk.openDirectory(
                                oldWire,
                                access,
                                null,
                                SMB2ShareAccess.ALL,
                                SMB2CreateDisposition.FILE_OPEN,
                                null
                            ).use { it.rename(newWire, false) }
                        } else {
                            disk.openFile(
                                oldWire,
                                access,
                                null,
                                SMB2ShareAccess.ALL,
                                SMB2CreateDisposition.FILE_OPEN,
                                null
                            ).use { it.rename(newWire, false) }
                        }
                    }
                }
            }
        }
    }

    suspend fun deleteEntries(
        entries: List<FileEntry>,
        smbShares: List<SmbShareConfig>,
        onProgress: (FileTransferProgress) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val total = entries.size
            entries.forEachIndexed { idx, entry ->
                coroutineContext.ensureActive()
                onProgress(
                    FileTransferProgress(
                        operationLabel = "Mazání",
                        currentFileName = entry.name,
                        filesDone = idx,
                        filesTotal = total,
                        bytesDone = 0L,
                        bytesTotal = 0L
                    )
                )
                when (val loc = entry.location) {
                    is FileLocation.Local -> {
                        val f = File(loc.path)
                        if (f.exists()) {
                            val ok = if (f.isDirectory) f.deleteRecursively() else f.delete()
                            if (!ok) error("Nepodařilo se smazat: ${entry.name}")
                        }
                    }
                    is FileLocation.Smb -> {
                        val cfg = smbShares.firstOrNull { it.id == loc.shareId }
                            ?: error("SMB sdílení nenalezeno.")
                        withSmbShare(cfg) { disk ->
                            val wire = toSmbWirePath(cfg, loc.path)
                            if (entry.isDirectory) {
                                if (disk.folderExists(wire)) disk.rmdir(wire, true)
                            } else {
                                if (disk.fileExists(wire)) disk.rm(wire)
                            }
                        }
                    }
                }
                onProgress(
                    FileTransferProgress(
                        operationLabel = "Mazání",
                        currentFileName = entry.name,
                        filesDone = idx + 1,
                        filesTotal = total,
                        bytesDone = 0L,
                        bytesTotal = 0L
                    )
                )
            }
        }
    }

    suspend fun copyOrMoveEntries(
        entries: List<FileEntry>,
        destinationDir: FileLocation,
        move: Boolean,
        smbShares: List<SmbShareConfig>,
        onProgress: (FileTransferProgress) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val opLabel = if (move) "Přesouvání" else "Kopírování"
            // Fast local->local or same-SMB-share rename check happens per entry
            val totalFiles = entries.size
            var totalBytes = 0L
            entries.forEach { if (!it.isDirectory && it.sizeBytes > 0L) totalBytes += it.sizeBytes }
            var doneBytes = 0L

            entries.forEachIndexed { idx, entry ->
                coroutineContext.ensureActive()

                // Guard: prevent copying/moving folder into itself or its own descendant
                if (entry.isDirectory && isSameOrDescendant(entry.location, destinationDir)) {
                    error("Nelze ${if (move) "přesunout" else "kopírovat"} složku \"${entry.name}\" samu do sebe.")
                }

                // Skip no-op move into the exact same parent directory
                if (move && parentOf(entry.location) == destinationDir) {
                    return@forEachIndexed
                }

                val targetName = entry.name
                onProgress(
                    FileTransferProgress(
                        operationLabel = opLabel,
                        currentFileName = targetName,
                        filesDone = idx,
                        filesTotal = totalFiles,
                        bytesDone = doneBytes,
                        bytesTotal = totalBytes
                    )
                )

                val copyBytesCallback: (Long) -> Unit = { delta ->
                    doneBytes += delta
                    onProgress(
                        FileTransferProgress(
                            operationLabel = opLabel,
                            currentFileName = targetName,
                            filesDone = idx,
                            filesTotal = totalFiles,
                            bytesDone = doneBytes,
                            bytesTotal = totalBytes
                        )
                    )
                }

                val src = entry.location
                if (src is FileLocation.Local && destinationDir is FileLocation.Local) {
                    val srcFile = File(src.path)
                    val dstFile = uniqueTargetFile(File(destinationDir.path), targetName, avoidOverwrite = !move)
                    if (move && srcFile.renameTo(dstFile)) {
                        if (!entry.isDirectory && entry.sizeBytes > 0L) copyBytesCallback(entry.sizeBytes)
                    } else {
                        copyLocalRecursive(srcFile, dstFile, copyBytesCallback)
                        if (move) {
                            val deleted = if (srcFile.isDirectory) srcFile.deleteRecursively() else srcFile.delete()
                            if (!deleted) error("Soubor zkopírován, ale nepodařilo se smazat původní: ${entry.name}")
                        }
                    }
                } else if (src is FileLocation.Local && destinationDir is FileLocation.Smb) {
                    val cfg = smbShares.firstOrNull { it.id == destinationDir.shareId }
                        ?: error("Cílové SMB sdílení nenalezeno.")
                    val srcFile = File(src.path)
                    withSmbShare(cfg) { disk ->
                        copyLocalToSmbRecursive(srcFile, cfg, disk, destinationDir.path, copyBytesCallback)
                    }
                    if (move) {
                        val deleted = if (srcFile.isDirectory) srcFile.deleteRecursively() else srcFile.delete()
                        if (!deleted) error("Nepodařilo se smazat původní: ${entry.name}")
                    }
                } else if (src is FileLocation.Smb && destinationDir is FileLocation.Local) {
                    val cfg = smbShares.firstOrNull { it.id == src.shareId }
                        ?: error("Zdrojové SMB sdílení nenalezeno.")
                    val dstDir = File(destinationDir.path)
                    withSmbShare(cfg) { disk ->
                        copySmbToLocalRecursive(cfg, disk, src.path, entry.isDirectory, entry.name, dstDir, copyBytesCallback)
                        if (move) {
                            val wire = toSmbWirePath(cfg, src.path)
                            if (entry.isDirectory) disk.rmdir(wire, true) else disk.rm(wire)
                        }
                    }
                } else if (src is FileLocation.Smb && destinationDir is FileLocation.Smb) {
                    val srcCfg = smbShares.firstOrNull { it.id == src.shareId }
                        ?: error("Zdrojové SMB sdílení nenalezeno.")
                    val dstCfg = smbShares.firstOrNull { it.id == destinationDir.shareId }
                        ?: error("Cílové SMB sdílení nenalezeno.")
                    if (move && srcCfg.id == dstCfg.id) {
                        val newRel = joinSmbRelative(destinationDir.path, targetName)
                        withSmbShare(srcCfg) { disk ->
                            val oldWire = toSmbWirePath(srcCfg, src.path)
                            val newWire = toSmbWirePath(dstCfg, newRel)
                            val access = setOf(AccessMask.DELETE, AccessMask.GENERIC_READ)
                            if (entry.isDirectory) {
                                disk.openDirectory(oldWire, access, null, SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null)
                                    .use { it.rename(newWire, true) }
                            } else {
                                disk.openFile(oldWire, access, null, SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null)
                                    .use { it.rename(newWire, true) }
                            }
                        }
                        if (!entry.isDirectory && entry.sizeBytes > 0L) copyBytesCallback(entry.sizeBytes)
                    } else {
                        withSmbShare(srcCfg) { srcDisk ->
                            withSmbShare(dstCfg) { dstDisk ->
                                copySmbToSmbRecursive(
                                    srcCfg, srcDisk, src.path, entry.isDirectory, entry.name,
                                    dstCfg, dstDisk, destinationDir.path, copyBytesCallback
                                )
                            }
                            if (move) {
                                val wire = toSmbWirePath(srcCfg, src.path)
                                if (entry.isDirectory) srcDisk.rmdir(wire, true) else srcDisk.rm(wire)
                            }
                        }
                    }
                }

                onProgress(
                    FileTransferProgress(
                        operationLabel = opLabel,
                        currentFileName = targetName,
                        filesDone = idx + 1,
                        filesTotal = totalFiles,
                        bytesDone = doneBytes,
                        bytesTotal = totalBytes
                    )
                )
            }
        }
    }

    private fun isSameOrDescendant(folder: FileLocation, candidate: FileLocation): Boolean {
        if (folder is FileLocation.Local && candidate is FileLocation.Local) {
            val fPath = runCatching { File(folder.path).canonicalPath }.getOrDefault(folder.path)
            val cPath = runCatching { File(candidate.path).canonicalPath }.getOrDefault(candidate.path)
            return cPath == fPath || cPath.startsWith(fPath.trimEnd(File.separatorChar) + File.separatorChar)
        }
        if (folder is FileLocation.Smb && candidate is FileLocation.Smb && folder.shareId == candidate.shareId) {
            val fRel = normalizeRelativeSmbPath(folder.path)
            val cRel = normalizeRelativeSmbPath(candidate.path)
            return fRel.isEmpty() || cRel == fRel || cRel.startsWith("$fRel/")
        }
        return false
    }

    private fun uniqueTargetFile(dir: File, name: String, avoidOverwrite: Boolean): File {
        val candidate = File(dir, name)
        if (!avoidOverwrite || !candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (true) {
            val next = File(dir, "$stem ($i)$ext")
            if (!next.exists()) return next
            i++
        }
    }

    private suspend fun copyStreamWithProgress(
        input: InputStream,
        output: OutputStream,
        onBytes: (Long) -> Unit
    ) {
        val buf = ByteArray(COPY_BUFFER_SIZE)
        var pending = 0L
        while (true) {
            coroutineContext.ensureActive()
            val n = input.read(buf)
            if (n <= 0) break
            output.write(buf, 0, n)
            pending += n
            if (pending >= 256 * 1024) {
                onBytes(pending)
                pending = 0L
            }
        }
        output.flush()
        if (pending > 0L) onBytes(pending)
    }

    private suspend fun copyLocalRecursive(src: File, dst: File, onBytes: (Long) -> Unit) {
        coroutineContext.ensureActive()
        if (src.isDirectory) {
            if (!dst.exists() && !dst.mkdirs()) error("Nelze vytvořit složku: ${dst.absolutePath}")
            src.listFiles().orEmpty().forEach { child ->
                copyLocalRecursive(child, File(dst, child.name), onBytes)
            }
        } else {
            dst.parentFile?.mkdirs()
            FileInputStream(src).use { input ->
                BufferedOutputStream(FileOutputStream(dst), COPY_BUFFER_SIZE).use { output ->
                    copyStreamWithProgress(input, output, onBytes)
                }
            }
        }
    }

    private suspend fun copyLocalToSmbRecursive(
        src: File,
        dstCfg: SmbShareConfig,
        dstDisk: DiskShare,
        dstParentRel: String,
        onBytes: (Long) -> Unit
    ) {
        coroutineContext.ensureActive()
        val targetRel = joinSmbRelative(dstParentRel, src.name)
        val wire = toSmbWirePath(dstCfg, targetRel)
        if (src.isDirectory) {
            if (!dstDisk.folderExists(wire)) dstDisk.mkdir(wire)
            src.listFiles().orEmpty().forEach { child ->
                copyLocalToSmbRecursive(child, dstCfg, dstDisk, targetRel, onBytes)
            }
        } else {
            dstDisk.openFile(
                wire,
                setOf(AccessMask.GENERIC_WRITE, AccessMask.GENERIC_READ),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OVERWRITE_IF,
                null
            ).use { smbFile ->
                FileInputStream(src).use { input ->
                    smbFile.outputStream.use { output ->
                        copyStreamWithProgress(input, output, onBytes)
                    }
                }
            }
        }
    }

    private suspend fun copySmbToLocalRecursive(
        srcCfg: SmbShareConfig,
        srcDisk: DiskShare,
        srcRel: String,
        isDir: Boolean,
        name: String,
        dstParentDir: File,
        onBytes: (Long) -> Unit
    ) {
        coroutineContext.ensureActive()
        val dst = File(dstParentDir, name)
        val wire = toSmbWirePath(srcCfg, srcRel)
        if (isDir) {
            if (!dst.exists() && !dst.mkdirs()) error("Nelze vytvořit složku: ${dst.absolutePath}")
            srcDisk.list(wire).filter { it.fileName != "." && it.fileName != ".." }.forEach { info ->
                val childIsDir = EnumWithValue.EnumUtils.isSet(info.fileAttributes, FileAttributes.FILE_ATTRIBUTE_DIRECTORY)
                copySmbToLocalRecursive(
                    srcCfg, srcDisk, joinSmbRelative(srcRel, info.fileName),
                    childIsDir, info.fileName, dst, onBytes
                )
            }
        } else {
            dst.parentFile?.mkdirs()
            srcDisk.openFile(
                wire,
                setOf(AccessMask.GENERIC_READ),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                null
            ).use { smbFile ->
                smbFile.inputStream.use { input ->
                    BufferedOutputStream(FileOutputStream(dst), COPY_BUFFER_SIZE).use { output ->
                        copyStreamWithProgress(input, output, onBytes)
                    }
                }
            }
        }
    }

    private suspend fun copySmbToSmbRecursive(
        srcCfg: SmbShareConfig,
        srcDisk: DiskShare,
        srcRel: String,
        isDir: Boolean,
        name: String,
        dstCfg: SmbShareConfig,
        dstDisk: DiskShare,
        dstParentRel: String,
        onBytes: (Long) -> Unit
    ) {
        coroutineContext.ensureActive()
        val targetRel = joinSmbRelative(dstParentRel, name)
        val srcWire = toSmbWirePath(srcCfg, srcRel)
        val dstWire = toSmbWirePath(dstCfg, targetRel)
        if (isDir) {
            if (!dstDisk.folderExists(dstWire)) dstDisk.mkdir(dstWire)
            srcDisk.list(srcWire).filter { it.fileName != "." && it.fileName != ".." }.forEach { info ->
                val childIsDir = EnumWithValue.EnumUtils.isSet(info.fileAttributes, FileAttributes.FILE_ATTRIBUTE_DIRECTORY)
                copySmbToSmbRecursive(
                    srcCfg, srcDisk, joinSmbRelative(srcRel, info.fileName), childIsDir, info.fileName,
                    dstCfg, dstDisk, targetRel, onBytes
                )
            }
        } else {
            srcDisk.openFile(
                srcWire, setOf(AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null
            ).use { sf ->
                dstDisk.openFile(
                    dstWire, setOf(AccessMask.GENERIC_WRITE, AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OVERWRITE_IF, null
                ).use { df ->
                    sf.inputStream.use { input ->
                        df.outputStream.use { output ->
                            copyStreamWithProgress(input, output, onBytes)
                        }
                    }
                }
            }
        }
    }

    suspend fun downloadSmbFileToLocal(
        entry: FileEntry,
        smbShares: List<SmbShareConfig>,
        targetFile: File,
        onStatus: (String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val loc = entry.location as? FileLocation.Smb ?: error("Nejedná se o SMB soubor.")
        val cfg = smbShares.firstOrNull { it.id == loc.shareId } ?: error("SMB sdílení nenalezeno.")
        targetFile.parentFile?.mkdirs()
        onStatus("Stahuji ${entry.name}…")
        withSmbShare(cfg) { disk ->
            val wire = toSmbWirePath(cfg, loc.path)
            disk.openFile(
                wire, setOf(AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null
            ).use { smbFile ->
                val total = smbFile.fileInformation.standardInformation.endOfFile
                var done = 0L
                val buf = ByteArray(COPY_BUFFER_SIZE)
                smbFile.inputStream.use { input ->
                    BufferedOutputStream(FileOutputStream(targetFile), COPY_BUFFER_SIZE).use { out ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0L) {
                                val pct = ((done * 100L) / total).coerceIn(0L, 100L)
                                onStatus("Stahuji ${entry.name} ($pct%)…")
                            }
                        }
                    }
                }
            }
        }
        targetFile
    }

    fun writeUploadedStreamToLocation(
        targetDir: FileLocation,
        smbShares: List<SmbShareConfig>,
        fileName: String,
        inputStream: InputStream
    ): String {
        val clean = sanitizeEntryName(fileName)
        require(clean.isNotEmpty()) { "Neplatný název souboru." }
        val buf = ByteArray(COPY_BUFFER_SIZE)
        when (targetDir) {
            is FileLocation.Local -> {
                val dir = File(targetDir.path)
                if (!dir.exists()) dir.mkdirs()
                val dst = uniqueTargetFile(dir, clean, avoidOverwrite = true)
                BufferedOutputStream(FileOutputStream(dst), COPY_BUFFER_SIZE).use { out ->
                    while (true) {
                        val n = inputStream.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                    }
                    out.flush()
                }
                return dst.name
            }
            is FileLocation.Smb -> {
                val cfg = smbShares.firstOrNull { it.id == targetDir.shareId }
                    ?: error("SMB sdílení nenalezeno.")
                withSmbShare(cfg) { disk ->
                    val rel = joinSmbRelative(targetDir.path, clean)
                    val wire = toSmbWirePath(cfg, rel)
                    disk.openFile(
                        wire,
                        setOf(AccessMask.GENERIC_WRITE, AccessMask.GENERIC_READ),
                        null,
                        SMB2ShareAccess.ALL,
                        SMB2CreateDisposition.FILE_OVERWRITE_IF,
                        null
                    ).use { smbFile ->
                        smbFile.outputStream.use { out ->
                            while (true) {
                                val n = inputStream.read(buf)
                                if (n <= 0) break
                                out.write(buf, 0, n)
                            }
                            out.flush()
                        }
                    }
                }
                return clean
            }
        }
    }

    fun guessMimeType(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "apk" -> "application/vnd.android.package-archive"
        "mkv" -> "video/x-matroska"
        "mp4", "m4v" -> "video/mp4"
        "avi" -> "video/x-msvideo"
        "mov" -> "video/quicktime"
        "webm" -> "video/webm"
        "ts", "m2ts" -> "video/mp2t"
        "mp3" -> "audio/mpeg"
        "flac" -> "audio/flac"
        "aac" -> "audio/aac"
        "m4a" -> "audio/mp4"
        "ogg", "opus" -> "audio/ogg"
        "wav" -> "audio/wav"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "pdf" -> "application/pdf"
        "txt", "log", "nfo", "srt", "vtt", "ass", "md" -> "text/plain; charset=utf-8"
        "json" -> "application/json"
        "xml" -> "application/xml"
        "zip" -> "application/zip"
        else -> "application/octet-stream"
    }

    fun openSmbInputStream(
        cfg: SmbShareConfig,
        relPath: String,
        onStreamOpen: (totalSize: Long, readRange: (offset: Long, out: OutputStream, length: Long) -> Unit) -> Unit
    ) {
        withSmbShare(cfg) { disk ->
            val wire = toSmbWirePath(cfg, relPath)
            disk.openFile(
                wire,
                setOf(AccessMask.GENERIC_READ),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                null
            ).use { smbFile ->
                val total = smbFile.fileInformation.standardInformation.endOfFile
                onStreamOpen(total) { offset, out, length ->
                    var remaining = length
                    var pos = offset
                    val buf = ByteArray(COPY_BUFFER_SIZE)
                    while (remaining > 0L) {
                        val toRead = minOf(buf.size.toLong(), remaining).toInt()
                        val read = smbFile.read(buf, pos, 0, toRead)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        pos += read
                        remaining -= read
                    }
                    out.flush()
                }
            }
        }
    }

    // =========================================================================
    // Loopback HTTP Range Proxy for direct seeking/streaming of SMB media files
    // =========================================================================
    private val proxyLock = Any()
    private var proxyServerSocket: ServerSocket? = null
    private var proxyRunning = AtomicBoolean(false)
    private var activeProxyCfg: SmbShareConfig? = null
    private var activeProxyRelPath: String = ""
    private var activeProxyFileName: String = ""
    private var activeProxyToken: String = ""

    fun startSmbMediaProxy(cfg: SmbShareConfig, relPath: String, fileName: String): String {
        synchronized(proxyLock) {
            stopMediaProxyInternal()
            val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
            val token = UUID.randomUUID().toString().replace("-", "").take(12)
            proxyServerSocket = server
            activeProxyCfg = cfg
            activeProxyRelPath = normalizeRelativeSmbPath(relPath)
            activeProxyFileName = fileName
            activeProxyToken = token
            proxyRunning.set(true)
            thread(isDaemon = true, name = "SmbMediaProxy") {
                while (proxyRunning.get() && !server.isClosed) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: break
                    thread(isDaemon = true, name = "SmbMediaProxyConn") {
                        handleProxyClient(socket)
                    }
                }
            }
            val safeName = java.net.URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
            return "http://127.0.0.1:${server.localPort}/$token/$safeName"
        }
    }

    fun stopMediaProxy() {
        synchronized(proxyLock) {
            stopMediaProxyInternal()
        }
    }

    private fun stopMediaProxyInternal() {
        proxyRunning.set(false)
        runCatching { proxyServerSocket?.close() }
        proxyServerSocket = null
        activeProxyCfg = null
        activeProxyRelPath = ""
    }

    private fun handleProxyClient(socket: Socket) {
        socket.use { s ->
            runCatching {
                s.soTimeout = 30_000
                val input = s.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                val requestLine = input.readLine() ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val rawPath = URLDecoder.decode(parts[1].substringBefore('?'), "UTF-8")
                if (!rawPath.startsWith("/$activeProxyToken/")) {
                    s.getOutputStream().write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\n\r\n".toByteArray())
                    return
                }
                var rangeHeader: String? = null
                while (true) {
                    val line = input.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Range:", ignoreCase = true)) {
                        rangeHeader = line.substringAfter(':').trim()
                    }
                }
                val cfg = activeProxyCfg ?: return
                val rel = activeProxyRelPath
                val mime = guessMimeType(activeProxyFileName)
                val out = s.getOutputStream()

                openSmbInputStream(cfg, rel) { totalSize, readRange ->
                    var start = 0L
                    var end = (totalSize - 1L).coerceAtLeast(0L)
                    var partial = false
                    if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                        val spec = rangeHeader.removePrefix("bytes=").substringBefore(',').trim()
                        val dash = spec.indexOf('-')
                        if (dash >= 0) {
                            val sPart = spec.substring(0, dash).trim()
                            val ePart = spec.substring(dash + 1).trim()
                            if (sPart.isNotEmpty()) {
                                start = sPart.toLongOrNull()?.coerceIn(0L, (totalSize - 1L).coerceAtLeast(0L)) ?: 0L
                                end = ePart.toLongOrNull()?.coerceIn(start, (totalSize - 1L).coerceAtLeast(0L))
                                    ?: (totalSize - 1L).coerceAtLeast(0L)
                                partial = true
                            } else if (ePart.isNotEmpty()) {
                                val suffix = ePart.toLongOrNull() ?: 0L
                                start = (totalSize - suffix).coerceAtLeast(0L)
                                end = (totalSize - 1L).coerceAtLeast(0L)
                                partial = true
                            }
                        }
                    }
                    val contentLength = if (totalSize <= 0L) 0L else (end - start + 1L)
                    val status = if (partial) "206 Partial Content" else "200 OK"
                    val headers = buildString {
                        append("HTTP/1.1 $status\r\n")
                        append("Content-Type: $mime\r\n")
                        append("Accept-Ranges: bytes\r\n")
                        append("Content-Length: $contentLength\r\n")
                        if (partial) {
                            append("Content-Range: bytes $start-$end/$totalSize\r\n")
                        }
                        append("Connection: close\r\n\r\n")
                    }
                    out.write(headers.toByteArray(Charsets.ISO_8859_1))
                    out.flush()
                    if (method != "HEAD" && contentLength > 0L) {
                        readRange(start, out, contentLength)
                    }
                }
            }
        }
    }
}
