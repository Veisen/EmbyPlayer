package cz.embyplayer.storage

import cz.embyplayer.model.EmbyItem
import kotlinx.serialization.Serializable

@Serializable
data class CachedHomeSection(
    val id: String,
    val title: String,
    val items: List<EmbyItem>,
    val isLandscape: Boolean = false
)

@Serializable
data class CachedHomeData(
    val savedAtEpochMs: Long,
    val libraries: List<EmbyItem>,
    val sections: List<CachedHomeSection>
)

@Serializable
data class CachedPreviewData(
    val savedAtEpochMs: Long,
    val sections: List<CachedHomeSection>
)

@Serializable
data class CachedLibraryData(
    val savedAtEpochMs: Long,
    val totalCount: Int,
    val items: List<EmbyItem>
)

@Serializable
data class CachedSeriesData(
    val savedAtEpochMs: Long,
    val series: EmbyItem,
    val seasons: List<EmbyItem>,
    val episodesBySeasonId: Map<String, List<EmbyItem>> = emptyMap(),
    val allEpisodes: List<EmbyItem> = emptyList()
)

data class CacheStats(
    val fileCount: Int = 0,
    val totalBytes: Long = 0L
)

interface LibraryCacheStorage {
    suspend fun loadHome(cacheKey: String): CachedHomeData?
    suspend fun saveHome(cacheKey: String, data: CachedHomeData)

    suspend fun loadPreview(cacheKey: String): CachedPreviewData?
    suspend fun savePreview(cacheKey: String, data: CachedPreviewData)

    suspend fun loadLibrary(cacheKey: String): CachedLibraryData?
    suspend fun saveLibrary(cacheKey: String, data: CachedLibraryData)

    suspend fun loadSeries(cacheKey: String): CachedSeriesData?
    suspend fun saveSeries(cacheKey: String, data: CachedSeriesData)

    suspend fun getCacheStats(): CacheStats
    suspend fun clearAll()
}

object NoOpLibraryCacheStorage : LibraryCacheStorage {
    override suspend fun loadHome(cacheKey: String): CachedHomeData? = null
    override suspend fun saveHome(cacheKey: String, data: CachedHomeData) {}
    override suspend fun loadPreview(cacheKey: String): CachedPreviewData? = null
    override suspend fun savePreview(cacheKey: String, data: CachedPreviewData) {}
    override suspend fun loadLibrary(cacheKey: String): CachedLibraryData? = null
    override suspend fun saveLibrary(cacheKey: String, data: CachedLibraryData) {}
    override suspend fun loadSeries(cacheKey: String): CachedSeriesData? = null
    override suspend fun saveSeries(cacheKey: String, data: CachedSeriesData) {}
    override suspend fun getCacheStats(): CacheStats = CacheStats()
    override suspend fun clearAll() {}
}
