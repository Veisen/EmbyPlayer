package cz.embyplayer

import android.app.UiModeManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.tvprovider.media.tv.Channel
import androidx.tvprovider.media.tv.ChannelLogoUtils
import androidx.tvprovider.media.tv.PreviewProgram
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram
import cz.embyplayer.emby.EmbyApiClient
import cz.embyplayer.i18n.AppStringsRegistry
import cz.embyplayer.model.EmbyItem
import cz.embyplayer.model.ServerSession
import cz.embyplayer.state.HomeSection
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object TvLauncherPublisher {
    private const val TAG = "TvLauncherPublisher"
    private const val FILE_PROVIDER_AUTHORITY = "cz.embyplayer.fileprovider"
    private const val POSTERS_DIR_NAME = "tv_posters"

    private const val CHANNEL_NEXT_UP = "embyplayer_nextup"
    private const val CHANNEL_LATEST_MOVIES = "embyplayer_latest_movies"
    private const val CHANNEL_LATEST_TV = "embyplayer_latest_tv"

    private const val MAX_WATCH_NEXT_ITEMS = 12
    private const val MAX_CHANNEL_ITEMS = 16
    private const val MAX_IMAGE_BYTES = 2_000_000

    private val syncMutex = Mutex()
    private val knownLauncherPackages = setOf(
        "com.google.android.tvlauncher",
        "com.google.android.apps.tv.launcherx"
    )

    fun isAndroidTv(context: Context): Boolean {
        val uiMode = (context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType
        return uiMode == Configuration.UI_MODE_TYPE_TELEVISION ||
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }

    suspend fun syncFromHome(
        context: Context,
        apiClient: EmbyApiClient,
        session: ServerSession,
        libraries: List<EmbyItem>,
        sections: List<HomeSection>
    ) {
        if (!isAndroidTv(context)) return
        val resume = sections.firstOrNull { it.id == "resume" }?.items.orEmpty()
        val nextUp = sections.firstOrNull { it.id == "nextup" }?.items.orEmpty()
        val movieLibIds = libraries
            .filter { it.collectionType.equals("movies", ignoreCase = true) }
            .map { it.id }
            .toSet()
        val tvLibIds = libraries
            .filter { it.collectionType.equals("tvshows", ignoreCase = true) }
            .map { it.id }
            .toSet()

        val latestMovies = sections
            .filter { it.id.startsWith("latest-") && it.id.removePrefix("latest-") in movieLibIds }
            .flatMap { it.items }
            .filterNot { it.type.equals("BoxSet", ignoreCase = true) }
            .distinctBy { it.id }
        val latestTv = sections
            .filter { it.id.startsWith("latest-") && it.id.removePrefix("latest-") in tvLibIds }
            .flatMap { it.items }
            .distinctBy { it.id }

        sync(
            context = context,
            apiClient = apiClient,
            session = session,
            resumeItems = resume,
            nextUpItems = nextUp,
            latestMovies = latestMovies,
            latestTv = latestTv
        )
    }

    suspend fun sync(
        context: Context,
        apiClient: EmbyApiClient,
        session: ServerSession,
        resumeItems: List<EmbyItem>,
        nextUpItems: List<EmbyItem>,
        latestMovies: List<EmbyItem>,
        latestTv: List<EmbyItem>
    ) = withContext(Dispatchers.IO) {
        if (!isAndroidTv(context)) return@withContext
        syncMutex.withLock {
            runCatching {
                val appContext = context.applicationContext
                val postersDir = File(appContext.cacheDir, POSTERS_DIR_NAME).apply { mkdirs() }
                val usedPosterFiles = mutableSetOf<String>()
                val launcherPackages = resolveLauncherPackages(appContext)
                val posterCache = mutableMapOf<String, CachedPoster>()

                fun resolvePoster(item: EmbyItem): CachedPoster? {
                    posterCache[item.id]?.let { return it }
                    val cached = fetchAndExposePoster(
                        context = appContext,
                        apiClient = apiClient,
                        session = session,
                        item = item,
                        postersDir = postersDir,
                        launcherPackages = launcherPackages
                    )
                    if (cached != null) {
                        posterCache[item.id] = cached
                        usedPosterFiles += cached.fileName
                    }
                    return cached
                }

                // 1) System Watch Next row (Continue Watching + Next Up, direct play on click)
                syncWatchNext(
                    context = appContext,
                    resumeItems = resumeItems,
                    nextUpItems = nextUpItems,
                    resolvePoster = ::resolvePoster
                )

                val p = AppStringsRegistry.current.platform
                // 2) Custom Preview Channels
                val nextUpEntries = nextUpItems.take(MAX_CHANNEL_ITEMS)
                syncPreviewChannel(
                    context = appContext,
                    internalId = CHANNEL_NEXT_UP,
                    displayName = p.tvChannelNextUp,
                    description = p.tvChannelNextUpDesc,
                    items = nextUpEntries,
                    directPlay = true,
                    resolvePoster = ::resolvePoster
                )

                val movieEntries = latestMovies.take(MAX_CHANNEL_ITEMS)
                syncPreviewChannel(
                    context = appContext,
                    internalId = CHANNEL_LATEST_MOVIES,
                    displayName = p.tvChannelMovies,
                    description = p.tvChannelMoviesDesc,
                    items = movieEntries,
                    directPlay = false,
                    resolvePoster = ::resolvePoster
                )

                val tvEntries = latestTv.take(MAX_CHANNEL_ITEMS)
                syncPreviewChannel(
                    context = appContext,
                    internalId = CHANNEL_LATEST_TV,
                    displayName = p.tvChannelSeries,
                    description = p.tvChannelSeriesDesc,
                    items = tvEntries,
                    directPlay = false,
                    resolvePoster = ::resolvePoster
                )

                // Prune unused poster cache files
                postersDir.listFiles()?.forEach { file ->
                    if (file.isFile && file.name !in usedPosterFiles) {
                        runCatching { file.delete() }
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "TV launcher sync failed: ${err.message}", err)
            }
        }
    }

    suspend fun clear(context: Context) = withContext(Dispatchers.IO) {
        if (!isAndroidTv(context)) return@withContext
        syncMutex.withLock {
            runCatching {
                val resolver = context.contentResolver
                val existingWatchNext = readExistingIds(
                    context = context,
                    uri = TvContractCompat.WatchNextPrograms.CONTENT_URI,
                    idColumn = TvContractCompat.WatchNextPrograms._ID,
                    internalIdColumn = TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID
                )
                existingWatchNext.values.forEach { rowId ->
                    runCatching { resolver.delete(TvContractCompat.buildWatchNextProgramUri(rowId), null, null) }
                }

                val existingChannels = readExistingIds(
                    context = context,
                    uri = TvContractCompat.Channels.CONTENT_URI,
                    idColumn = TvContractCompat.Channels._ID,
                    internalIdColumn = TvContractCompat.Channels.COLUMN_INTERNAL_PROVIDER_ID
                )
                existingChannels.values.forEach { channelId ->
                    runCatching { resolver.delete(TvContractCompat.buildChannelUri(channelId), null, null) }
                }

                File(context.cacheDir, POSTERS_DIR_NAME).listFiles()?.forEach { file ->
                    runCatching { file.delete() }
                }
            }.onFailure { err ->
                Log.w(TAG, "TV launcher clear failed: ${err.message}", err)
            }
        }
    }

    private fun syncWatchNext(
        context: Context,
        resumeItems: List<EmbyItem>,
        nextUpItems: List<EmbyItem>,
        resolvePoster: (EmbyItem) -> CachedPoster?
    ) {
        val resolver = context.contentResolver
        val existing = readExistingIds(
            context = context,
            uri = TvContractCompat.WatchNextPrograms.CONTENT_URI,
            idColumn = TvContractCompat.WatchNextPrograms._ID,
            internalIdColumn = TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID
        )

        val resumeIds = resumeItems.map { it.id }.toSet()
        val combined = buildList {
            resumeItems.forEach { add(it to TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE) }
            nextUpItems
                .filterNot { it.id in resumeIds }
                .forEach { add(it to TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_NEXT) }
        }.take(MAX_WATCH_NEXT_ITEMS)

        val activeIds = mutableSetOf<String>()
        val nowMs = System.currentTimeMillis()

        combined.forEachIndexed { index, (item, watchNextType) ->
            activeIds += item.id
            val poster = resolvePoster(item)
            val intentUri = buildDeepLinkUri(action = "play", itemId = item.id, resume = true)
            val builder = WatchNextProgram.Builder()
                .setType(programTypeFor(item))
                .setWatchNextType(watchNextType)
                .setLastEngagementTimeUtcMillis(nowMs - index * 1_000L)
                .setInternalProviderId(item.id)
                .setIntentUri(intentUri)

            applyCommonMetadata(builder = builder, item = item, poster = poster)

            val durMs = item.durationMs
            val posMs = item.resumePositionMs
            if (durMs > 0L) {
                builder.setDurationMillis(durMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                if (watchNextType == TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE && posMs in 1L..durMs) {
                    builder.setLastPlaybackPositionMillis(posMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                }
            }

            val values = builder.build().toContentValues()
            val existingRowId = existing[item.id]
            runCatching {
                if (existingRowId != null) {
                    resolver.update(
                        TvContractCompat.buildWatchNextProgramUri(existingRowId),
                        values,
                        null,
                        null
                    )
                } else {
                    resolver.insert(TvContractCompat.WatchNextPrograms.CONTENT_URI, values)
                }
            }.onFailure { err ->
                Log.w(TAG, "WatchNext upsert failed for ${item.id}: ${err.message}")
            }
        }

        existing.forEach { (internalId, rowId) ->
            if (internalId !in activeIds) {
                runCatching {
                    resolver.delete(TvContractCompat.buildWatchNextProgramUri(rowId), null, null)
                }
            }
        }
    }

    private fun syncPreviewChannel(
        context: Context,
        internalId: String,
        displayName: String,
        description: String,
        items: List<EmbyItem>,
        directPlay: Boolean,
        resolvePoster: (EmbyItem) -> CachedPoster?
    ) {
        val channelId = ensureChannel(
            context = context,
            internalId = internalId,
            displayName = displayName,
            description = description
        ) ?: return

        val resolver = context.contentResolver
        val channelProgramsUri = TvContractCompat.buildPreviewProgramsUriForChannel(channelId)
        val existing = readExistingIds(
            context = context,
            uri = channelProgramsUri,
            idColumn = TvContractCompat.PreviewPrograms._ID,
            internalIdColumn = TvContractCompat.PreviewPrograms.COLUMN_INTERNAL_PROVIDER_ID
        )

        val activeIds = mutableSetOf<String>()
        val total = items.size

        items.forEachIndexed { index, item ->
            activeIds += item.id
            val poster = resolvePoster(item)
            val intentUri = buildDeepLinkUri(
                action = if (directPlay) "play" else "detail",
                itemId = item.id,
                resume = true
            )
            val builder = PreviewProgram.Builder()
                .setChannelId(channelId)
                .setType(programTypeFor(item))
                .setWeight(total - index)
                .setInternalProviderId(item.id)
                .setIntentUri(intentUri)

            applyCommonMetadata(builder = builder, item = item, poster = poster)

            val durMs = item.durationMs
            val posMs = item.resumePositionMs
            if (durMs > 0L) {
                builder.setDurationMillis(durMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                if (posMs in 1L..durMs) {
                    builder.setLastPlaybackPositionMillis(posMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                }
            }

            val values = builder.build().toContentValues()
            val existingRowId = existing[item.id]
            runCatching {
                if (existingRowId != null) {
                    resolver.update(
                        TvContractCompat.buildPreviewProgramUri(existingRowId),
                        values,
                        null,
                        null
                    )
                } else {
                    resolver.insert(TvContractCompat.PreviewPrograms.CONTENT_URI, values)
                }
            }.onFailure { err ->
                Log.w(TAG, "PreviewProgram upsert failed for ${item.id} in $internalId: ${err.message}")
            }
        }

        existing.forEach { (itemId, rowId) ->
            if (itemId !in activeIds) {
                runCatching {
                    resolver.delete(TvContractCompat.buildPreviewProgramUri(rowId), null, null)
                }
            }
        }
    }

    private fun ensureChannel(
        context: Context,
        internalId: String,
        displayName: String,
        description: String
    ): Long? {
        val resolver = context.contentResolver
        val existingChannels = readExistingIds(
            context = context,
            uri = TvContractCompat.Channels.CONTENT_URI,
            idColumn = TvContractCompat.Channels._ID,
            internalIdColumn = TvContractCompat.Channels.COLUMN_INTERNAL_PROVIDER_ID
        )
        val channelValues = Channel.Builder()
            .setType(TvContractCompat.Channels.TYPE_PREVIEW)
            .setDisplayName(displayName)
            .setDescription(description)
            .setAppLinkIntentUri(Uri.parse("embyplayer://home"))
            .setInternalProviderId(internalId)
            .build()
            .toContentValues()

        val existingId = existingChannels[internalId]
        if (existingId != null) {
            runCatching {
                resolver.update(TvContractCompat.buildChannelUri(existingId), channelValues, null, null)
            }
            return existingId
        }

        val insertedUri = runCatching {
            resolver.insert(TvContractCompat.Channels.CONTENT_URI, channelValues)
        }.onFailure { err ->
            Log.w(TAG, "Channel insert failed for $internalId: ${err.message}")
        }.getOrNull() ?: return null

        val channelId = runCatching { ContentUris.parseId(insertedUri) }.getOrNull() ?: return null
        if (channelId <= 0L) return null

        runCatching {
            createChannelLogoBitmap(context)?.let { bitmap ->
                ChannelLogoUtils.storeChannelLogo(context, channelId, bitmap)
                bitmap.recycle()
            }
        }
        runCatching {
            TvContractCompat.requestChannelBrowsable(context, channelId)
        }
        return channelId
    }

    private fun createChannelLogoBitmap(context: Context): Bitmap? {
        val drawable = ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground) ?: return null
        val size = 160
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#0B1220"))
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return bitmap
    }

    private fun programTypeFor(item: EmbyItem): Int = when {
        item.type.equals("Episode", ignoreCase = true) -> TvContractCompat.PreviewProgramColumns.TYPE_TV_EPISODE
        item.type.equals("Series", ignoreCase = true) -> TvContractCompat.PreviewProgramColumns.TYPE_TV_SERIES
        else -> TvContractCompat.PreviewProgramColumns.TYPE_MOVIE
    }

    private fun applyCommonMetadata(
        builder: Any,
        item: EmbyItem,
        poster: CachedPoster?
    ) {
        val isEpisode = item.type.equals("Episode", ignoreCase = true)
        val mainTitle = if (isEpisode && !item.seriesName.isNullOrBlank()) {
            item.seriesName!!
        } else {
            item.name
        }
        val episodeTitle = if (isEpisode) item.name.takeIf { it.isNotBlank() } else null
        val seasonNo = if (isEpisode) item.parentIndexNumber?.takeIf { it >= 0 } else null
        val episodeNo = if (isEpisode) item.indexNumber?.takeIf { it >= 0 } else null
        val description = item.overview?.trim()?.takeIf { it.isNotEmpty() }
        val releaseDate = item.productionYear?.toString()
        val rating = item.communityRating?.takeIf { it > 0f }?.let { String.format("%.1f", it) }
        val aspectRatio = if (poster?.isLandscape != false) {
            TvContractCompat.PreviewProgramColumns.ASPECT_RATIO_16_9
        } else {
            TvContractCompat.PreviewProgramColumns.ASPECT_RATIO_2_3
        }

        when (builder) {
            is WatchNextProgram.Builder -> {
                builder.setTitle(mainTitle)
                episodeTitle?.let { builder.setEpisodeTitle(it) }
                seasonNo?.let { builder.setSeasonNumber(it) }
                episodeNo?.let { builder.setEpisodeNumber(it) }
                description?.let { builder.setDescription(it) }
                releaseDate?.let { builder.setReleaseDate(it) }
                rating?.let { builder.setReviewRating(it) }
                poster?.let {
                    builder.setPosterArtUri(it.uri)
                    builder.setPosterArtAspectRatio(aspectRatio)
                }
            }
            is PreviewProgram.Builder -> {
                builder.setTitle(mainTitle)
                episodeTitle?.let { builder.setEpisodeTitle(it) }
                seasonNo?.let { builder.setSeasonNumber(it) }
                episodeNo?.let { builder.setEpisodeNumber(it) }
                description?.let { builder.setDescription(it) }
                releaseDate?.let { builder.setReleaseDate(it) }
                rating?.let { builder.setReviewRating(it) }
                poster?.let {
                    builder.setPosterArtUri(it.uri)
                    builder.setPosterArtAspectRatio(aspectRatio)
                }
            }
        }
    }

    private fun buildDeepLinkUri(action: String, itemId: String, resume: Boolean): Uri {
        val builder = Uri.Builder()
            .scheme("embyplayer")
            .authority(action)
            .appendPath(itemId)
        if (action == "play") {
            builder.appendQueryParameter("resume", if (resume) "true" else "false")
        }
        return builder.build()
    }

    private fun readExistingIds(
        context: Context,
        uri: Uri,
        idColumn: String,
        internalIdColumn: String
    ): Map<String, Long> {
        val result = mutableMapOf<String, Long>()
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(idColumn, internalIdColumn),
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(idColumn)
                val internalIdx = cursor.getColumnIndex(internalIdColumn)
                if (idIdx >= 0 && internalIdx >= 0) {
                    while (cursor.moveToNext()) {
                        val rowId = cursor.getLong(idIdx)
                        val internalId = cursor.getString(internalIdx)
                        if (!internalId.isNullOrBlank()) {
                            result[internalId] = rowId
                        }
                    }
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Query failed for $uri: ${err.message}")
        }
        return result
    }

    private data class CachedPoster(
        val uri: Uri,
        val fileName: String,
        val isLandscape: Boolean
    )

    private fun fetchAndExposePoster(
        context: Context,
        apiClient: EmbyApiClient,
        session: ServerSession,
        item: EmbyItem,
        postersDir: File,
        launcherPackages: Set<String>
    ): CachedPoster? {
        val hasLandscape = item.imageTags["Thumb"] != null ||
            item.backdropImageTags.isNotEmpty() ||
            (item.parentBackdropItemId != null && item.parentBackdropImageTags.isNotEmpty())
        val imageUrl = apiClient.thumbOrPrimaryUrl(session, item, maxWidth = 640) ?: return null
        val keyHash = sha256Short("${item.id}|$imageUrl")
        val existingFile = postersDir.listFiles()?.firstOrNull {
            it.isFile && it.name.startsWith("${keyHash}.") && it.length() > 0L
        }

        val targetFile = existingFile ?: run {
            val downloaded = downloadImage(imageUrl, session.activeRemoteAuthHeaders()) ?: return null
            val file = File(postersDir, "$keyHash.${downloaded.extension}")
            runCatching {
                file.writeBytes(downloaded.bytes)
            }.onFailure { return null }
            file
        }

        val contentUri = runCatching {
            FileProvider.getUriForFile(context, FILE_PROVIDER_AUTHORITY, targetFile)
        }.getOrNull() ?: return null

        launcherPackages.forEach { pkg ->
            runCatching {
                context.grantUriPermission(pkg, contentUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        return CachedPoster(
            uri = contentUri,
            fileName = targetFile.name,
            isLandscape = hasLandscape
        )
    }

    private data class DownloadedImage(
        val bytes: ByteArray,
        val extension: String
    )

    private fun downloadImage(
        rawUrl: String,
        authHeaders: Map<String, String>
    ): DownloadedImage? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 8_000
                instanceFollowRedirects = true
                authHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            if (conn.responseCode !in 200..299) return null
            val contentType = conn.contentType?.lowercase().orEmpty()
            val ext = when {
                contentType.contains("webp") -> "webp"
                contentType.contains("png") -> "png"
                else -> "jpg"
            }
            val bytes = conn.inputStream.use { input ->
                val buffer = ByteArray(8 * 1024)
                val out = java.io.ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_IMAGE_BYTES) return null
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
            if (bytes.isEmpty()) null else DownloadedImage(bytes, ext)
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun resolveLauncherPackages(context: Context): Set<String> {
        val packages = mutableSetOf<String>()
        packages.addAll(knownLauncherPackages)
        runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            context.packageManager.queryIntentActivities(homeIntent, 0).forEach { info ->
                info.activityInfo?.packageName?.takeIf { it.isNotBlank() }?.let { packages += it }
            }
        }
        return packages
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
