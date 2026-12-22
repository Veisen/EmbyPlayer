package cz.embyplayer.desktop

import cz.embyplayer.storage.CacheStats
import cz.embyplayer.storage.CachedHomeData
import cz.embyplayer.storage.CachedLibraryData
import cz.embyplayer.storage.CachedPreviewData
import cz.embyplayer.storage.CachedSeriesData
import cz.embyplayer.storage.LibraryCacheStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File

@OptIn(ExperimentalSerializationApi::class)
class DesktopLibraryCacheStorage : LibraryCacheStorage {

    private val cacheDir: File by lazy {
        File(File(System.getProperty("user.home"), ".embyplayer"), "cache").apply {
            if (!exists()) mkdirs()
        }
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun safeFile(prefix: String, key: String): File {
        val hash = key.hashCode().toUInt().toString(16)
        return File(cacheDir, "${prefix}_$hash.json")
    }

    private inline fun <reified T> readJsonStream(file: File): T? {
        if (!file.exists()) return null
        return runCatching {
            BufferedInputStream(file.inputStream(), 64 * 1024).use { stream ->
                json.decodeFromStream<T>(stream)
            }
        }.getOrNull()
    }

    private inline fun <reified T> writeJsonStream(file: File, value: T) {
        runCatching {
            val tmpFile = File(cacheDir, "${file.name}.tmp")
            BufferedOutputStream(tmpFile.outputStream(), 64 * 1024).use { stream ->
                json.encodeToStream(value, stream)
                stream.flush()
            }
            if (!tmpFile.renameTo(file)) {
                tmpFile.copyTo(file, overwrite = true)
                tmpFile.delete()
            }
        }
    }

    override suspend fun loadHome(cacheKey: String): CachedHomeData? = withContext(Dispatchers.IO) {
        readJsonStream<CachedHomeData>(safeFile("home", cacheKey))
    }

    override suspend fun saveHome(cacheKey: String, data: CachedHomeData) {
        withContext(Dispatchers.IO) {
            writeJsonStream(safeFile("home", cacheKey), data)
        }
    }

    override suspend fun loadPreview(cacheKey: String): CachedPreviewData? = withContext(Dispatchers.IO) {
        readJsonStream<CachedPreviewData>(safeFile("preview", cacheKey))
    }

    override suspend fun savePreview(cacheKey: String, data: CachedPreviewData) {
        withContext(Dispatchers.IO) {
            writeJsonStream(safeFile("preview", cacheKey), data)
        }
    }

    override suspend fun loadLibrary(cacheKey: String): CachedLibraryData? = withContext(Dispatchers.IO) {
        readJsonStream<CachedLibraryData>(safeFile("lib", cacheKey))
    }

    override suspend fun saveLibrary(cacheKey: String, data: CachedLibraryData) {
        withContext(Dispatchers.IO) {
            writeJsonStream(safeFile("lib", cacheKey), data)
        }
    }

    override suspend fun loadSeries(cacheKey: String): CachedSeriesData? = withContext(Dispatchers.IO) {
        readJsonStream<CachedSeriesData>(safeFile("series", cacheKey))
    }

    override suspend fun saveSeries(cacheKey: String, data: CachedSeriesData) {
        withContext(Dispatchers.IO) {
            writeJsonStream(safeFile("series", cacheKey), data)
        }
    }

    override suspend fun getCacheStats(): CacheStats = withContext(Dispatchers.IO) {
        val files = cacheDir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") }.orEmpty()
        CacheStats(
            fileCount = files.size,
            totalBytes = files.sumOf { it.length() }
        )
    }

    override suspend fun clearAll() {
        withContext(Dispatchers.IO) {
            cacheDir.listFiles()?.forEach { it.delete() }
        }
    }
}
