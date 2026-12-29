package cz.embyplayer.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
data class SmbShareConfig(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 445,
    val share: String,
    val domain: String = "",
    val username: String = "",
    val password: String = "",
    val guest: Boolean = false,
    val basePath: String = ""
) {
    fun displayAddress(): String {
        val portSuffix = if (port != 445) ":$port" else ""
        val sub = basePath.trim().trim('/').let { if (it.isNotEmpty()) "/$it" else "" }
        return "smb://$host$portSuffix/$share$sub"
    }
}

@Immutable
sealed interface FileLocation {
    val displayKey: String

    data class Local(val path: String) : FileLocation {
        override val displayKey: String get() = "local:$path"
    }

    data class Smb(val shareId: String, val path: String) : FileLocation {
        override val displayKey: String get() = "smb:$shareId:$path"
    }
}

enum class FileEntryKind {
    DIRECTORY,
    VIDEO,
    AUDIO,
    IMAGE,
    APK,
    ARCHIVE,
    DOCUMENT,
    OTHER;

    companion object {
        private val VIDEO_EXT = setOf("mkv", "mp4", "avi", "mov", "wmv", "flv", "webm", "m4v", "ts", "m2ts", "mpg", "mpeg", "iso")
        private val AUDIO_EXT = setOf("mp3", "flac", "aac", "m4a", "ogg", "opus", "wav", "wma", "ac3", "dts", "eac3")
        private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "svg", "heic")
        private val ARCHIVE_EXT = setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz")
        private val DOC_EXT = setOf("txt", "log", "json", "xml", "yaml", "yml", "ini", "conf", "md", "nfo", "srt", "ass", "ssa", "sub", "vtt", "pdf", "csv")

        fun fromName(name: String, isDirectory: Boolean): FileEntryKind {
            if (isDirectory) return DIRECTORY
            val ext = name.substringAfterLast('.', "").lowercase()
            return when {
                ext == "apk" -> APK
                ext in VIDEO_EXT -> VIDEO
                ext in AUDIO_EXT -> AUDIO
                ext in IMAGE_EXT -> IMAGE
                ext in ARCHIVE_EXT -> ARCHIVE
                ext in DOC_EXT -> DOCUMENT
                else -> OTHER
            }
        }
    }
}

@Immutable
data class FileEntry(
    val name: String,
    val location: FileLocation,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val kind: FileEntryKind = FileEntryKind.fromName(name, isDirectory)
)

enum class FileSortMode(val label: String) {
    NAME("Název"),
    SIZE("Velikost"),
    DATE("Datum"),
    TYPE("Typ")
}

enum class StorageBookmarkKind {
    INTERNAL,
    DOWNLOADS,
    OFFLINE_EMBY,
    USB,
    HOME,
    VIDEOS,
    DRIVE,
    SMB
}

@Immutable
data class StorageBookmark(
    val id: String,
    val label: String,
    val kind: StorageBookmarkKind,
    val location: FileLocation,
    val detail: String = ""
)

@Immutable
data class FileTransferProgress(
    val operationLabel: String,
    val currentFileName: String,
    val filesDone: Int,
    val filesTotal: Int,
    val bytesDone: Long,
    val bytesTotal: Long
)

@Immutable
data class QrTransferInfo(
    val url: String,
    val targetLabel: String,
    val port: Int
)

fun formatFileSize(bytes: Long): String {
    if (bytes < 0L) return ""
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "${((kb * 10).toInt() / 10.0)} KB"
    val mb = kb / 1024.0
    if (mb < 1024.0) return "${((mb * 10).toInt() / 10.0)} MB"
    val gb = mb / 1024.0
    return "${((gb * 100).toInt() / 100.0)} GB"
}

fun fileExtension(name: String): String = name.substringAfterLast('.', "").lowercase()
