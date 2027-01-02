package cz.sferaplay.youtube

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

actual fun createPlatformYouTubeService(): YouTubeService = DesktopNewPipeYouTubeService()

private const val YT_WEB_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

private val YT_LOCALIZATION = Localization("cs", "CZ")

private fun buildYouTubePlaybackHeaders(streamUrl: String): Map<String, String> =
    if (YoutubeParsingHelper.isVisionOsStreamingUrl(streamUrl)) {
        mapOf("User-Agent" to YoutubeParsingHelper.getVisionOsUserAgent(YT_LOCALIZATION))
    } else {
        mapOf(
            "User-Agent" to YT_WEB_USER_AGENT,
            "Origin" to "https://www.youtube.com",
            "Referer" to "https://www.youtube.com"
        )
    }

private object DesktopNewPipeBootstrap {
    @Volatile
    private var initialized = false

    fun ensureInitialized() {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                NewPipe.init(
                    DesktopHttpUrlConnDownloader(),
                    YT_LOCALIZATION,
                    ContentCountry("CZ")
                )
                initialized = true
            }
        }
    }
}

private class DesktopHttpUrlConnDownloader : Downloader() {
    companion object {
        private const val USER_AGENT = YT_WEB_USER_AGENT
    }

    override fun execute(request: Request): Response {
        val method = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val conn = (java.net.URI(url).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            headers.forEach { (key, values) ->
                if (values.isNotEmpty() && !key.equals("Accept-Encoding", ignoreCase = true)) {
                    setRequestProperty(key, values.joinToString(", "))
                }
            }
        }

        try {
            if (dataToSend != null && dataToSend.isNotEmpty()) {
                conn.doOutput = true
                conn.outputStream.use { it.write(dataToSend) }
            }

            val status = conn.responseCode
            if (status == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested (HTTP 429)", url)
            }

            val stream = if (status in 200..399) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val responseHeaders = conn.headerFields.filterKeys { it != null }
            return Response(status, conn.responseMessage, responseHeaders, body, conn.url.toString())
        } catch (e: IOException) {
            throw e
        } finally {
            conn.disconnect()
        }
    }
}

private class DesktopNewPipeYouTubeService : YouTubeService {

    override suspend fun getTrending(
        category: YouTubeTrendingCategory
    ): Result<List<YouTubeVideoItem>> = withContext(Dispatchers.IO) {
        runCatching {
            DesktopNewPipeBootstrap.ensureInitialized()
            val kioskList = ServiceList.YouTube.kioskList
            val available = kioskList.availableKiosks.toSet()

            val specificId = category.kioskId
            if (specificId != null) {
                if (specificId !in available) return@runCatching emptyList()
                val extractor = kioskList.getExtractorById(specificId, null)
                extractor.fetchPage()
                return@runCatching extractor.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .map { it.toModel() }
            }

            // YouTube discontinued the combined "Trending" page in 2025; use active category kiosks instead.
            val targetIds = listOf(
                "trending_movies_and_shows",
                "trending_music",
                "trending_gaming",
                "trending_podcasts_episodes",
                "live"
            ).filter { it in available }

            var lastError: Throwable? = null
            val extractors = targetIds.mapNotNull { kioskId ->
                runCatching { kioskList.getExtractorById(kioskId, null) }
                    .onFailure { lastError = it }
                    .getOrNull()
            }

            val perKiosk = coroutineScope {
                extractors.map { extractor ->
                    async(Dispatchers.IO) {
                        runCatching {
                            extractor.fetchPage()
                            extractor.initialPage.items
                                .filterIsInstance<StreamInfoItem>()
                                .map { it.toModel() }
                                .take(12)
                        }.onFailure { lastError = it }
                            .getOrDefault(emptyList())
                    }
                }.awaitAll()
            }

            val collected = linkedMapOf<String, YouTubeVideoItem>()
            val maxPerList = perKiosk.maxOfOrNull { it.size } ?: 0
            for (i in 0 until maxPerList) {
                for (list in perKiosk) {
                    val item = list.getOrNull(i) ?: continue
                    if (item.id !in collected) {
                        collected[item.id] = item
                    }
                }
            }

            if (collected.isNotEmpty()) {
                return@runCatching collected.values.toList()
            }

            val fallback = runCatching {
                val extractor = kioskList.defaultKioskExtractor
                extractor.fetchPage()
                extractor.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .map { it.toModel() }
            }.onFailure { lastError = it }.getOrDefault(emptyList())
            if (fallback.isNotEmpty()) {
                return@runCatching fallback
            }

            val searchResults = runCatching {
                val searchExtractor = ServiceList.YouTube.getSearchExtractor("nejnovější české", listOf("videos"), "")
                searchExtractor.fetchPage()
                searchExtractor.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .map { it.toModel() }
            }.onFailure { lastError = it }.getOrDefault(emptyList())

            if (searchResults.isNotEmpty()) {
                searchResults
            } else {
                throw lastError ?: IllegalStateException("Nebyl dostupný žádný YouTube kanál ani trendy")
            }
        }
    }

    override suspend fun searchVideos(query: String): Result<List<YouTubeVideoItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@runCatching emptyList()
            DesktopNewPipeBootstrap.ensureInitialized()
            val extractor = ServiceList.YouTube.getSearchExtractor(trimmed, listOf("videos"), "")
            extractor.fetchPage()
            extractor.initialPage.items
                .filterIsInstance<StreamInfoItem>()
                .map { it.toModel() }
        }
    }

    override suspend fun getChannelVideos(
        channelUrl: String
    ): Result<Pair<YouTubeChannelItem, List<YouTubeVideoItem>>> = withContext(Dispatchers.IO) {
        runCatching {
            DesktopNewPipeBootstrap.ensureInitialized()
            val info = ChannelInfo.getInfo(ServiceList.YouTube, channelUrl)
            val channel = YouTubeChannelItem(
                url = info.url.ifBlank { channelUrl },
                name = info.name.orEmpty(),
                avatarUrl = info.avatars.bestUrl(),
                subscriberCount = info.subscriberCount,
                description = cleanYouTubeHtmlText(info.description.orEmpty())
            )
            val videosTab = info.tabs.firstOrNull { tab ->
                tab.contentFilters.any { it.equals("videos", ignoreCase = true) }
            } ?: info.tabs.firstOrNull()
            val videos = if (videosTab != null) {
                val tabInfo = ChannelTabInfo.getInfo(ServiceList.YouTube, videosTab)
                tabInfo.relatedItems.filterIsInstance<StreamInfoItem>().map { it.toModel() }
            } else {
                emptyList()
            }
            channel to videos
        }
    }

    override suspend fun resolveVideo(
        videoUrl: String,
        maxHeight: Int
    ): Result<YouTubeStreamInfo> = withContext(Dispatchers.IO) {
        runCatching {
            DesktopNewPipeBootstrap.ensureInitialized()
            val info = StreamInfo.getInfo(ServiceList.YouTube, videoUrl)
            val videoItem = YouTubeVideoItem(
                id = info.id.orEmpty().ifBlank { extractVideoId(videoUrl) },
                url = info.url.ifBlank { videoUrl },
                title = info.name.orEmpty(),
                uploaderName = info.uploaderName.orEmpty(),
                uploaderUrl = info.uploaderUrl.orEmpty(),
                uploaderAvatarUrl = info.uploaderAvatars.bestUrl(),
                thumbnailUrl = info.thumbnails.bestUrl(),
                durationSeconds = info.duration.coerceAtLeast(0L),
                viewCount = info.viewCount,
                uploadDateText = info.textualUploadDate.orEmpty(),
                isLive = info.streamType == StreamType.LIVE_STREAM || info.streamType == StreamType.AUDIO_LIVE_STREAM,
                isShort = info.url.contains("/shorts/", ignoreCase = true)
            )

            val bestAudio = pickBestAudio(info.audioStreams)
            val qualityOptions = buildQualityOptions(info.videoStreams, info.videoOnlyStreams, bestAudio)
            val hlsUrl = info.hlsUrl.orEmpty().trimEnd('?')

            val selected = qualityOptions.firstOrNull { it.height in 1..maxHeight }
                ?: qualityOptions.lastOrNull()

            val useHls = (videoItem.isLive && hlsUrl.isNotBlank()) || (selected == null && hlsUrl.isNotBlank())
            val resolvedStreamUrl = if (useHls) hlsUrl else (selected?.videoUrl ?: error("Nebyl nalezen žádný přehratelný stream"))

            val subs = info.subtitles.mapNotNull { sub ->
                val subUrl = sub.content.orEmpty()
                if (subUrl.isBlank()) return@mapNotNull null
                YouTubeSubtitleTrack(
                    url = subUrl,
                    languageCode = sub.languageTag.orEmpty(),
                    languageName = sub.displayLanguageName.orEmpty().ifBlank { sub.languageTag.orEmpty() },
                    isAutoGenerated = sub.isAutoGenerated,
                    format = sub.format?.suffix.orEmpty().ifBlank { "vtt" }
                )
            }

            val related = info.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .map { it.toModel() }

            val chapters = info.streamSegments.map { seg ->
                YouTubeChapter(
                    title = seg.title.orEmpty(),
                    startSeconds = seg.startTimeSeconds,
                    thumbnailUrl = seg.previewUrl.orEmpty()
                )
            }

            YouTubeStreamInfo(
                video = videoItem,
                description = cleanYouTubeHtmlText(info.description?.content.orEmpty()),
                likeCount = info.likeCount,
                videoUrl = resolvedStreamUrl,
                audioUrl = if (useHls) null else selected?.audioUrl,
                videoCodec = if (useHls) "HLS" else selected?.videoCodec.orEmpty(),
                audioCodec = if (useHls) "" else selected?.audioCodec.orEmpty(),
                width = 0,
                height = if (useHls) 0 else (selected?.height ?: 0),
                fps = if (useHls) 0f else (selected?.fps ?: 0f),
                isHls = useHls,
                availableQualities = qualityOptions,
                subtitles = subs,
                relatedVideos = related,
                chapters = chapters,
                httpHeaders = buildYouTubePlaybackHeaders(resolvedStreamUrl)
            )
        }
    }

    override suspend fun getComments(videoUrl: String): Result<List<YouTubeComment>> = withContext(Dispatchers.IO) {
        runCatching {
            DesktopNewPipeBootstrap.ensureInitialized()
            val extractor = ServiceList.YouTube.getCommentsExtractor(videoUrl) ?: return@runCatching emptyList()
            val info = CommentsInfo.getInfo(extractor)
            if (info.isCommentsDisabled) return@runCatching emptyList()
            info.relatedItems
                .filterIsInstance<CommentsInfoItem>()
                .take(40)
                .map { c ->
                    YouTubeComment(
                        id = c.commentId.orEmpty().ifBlank { "${c.uploaderName}_${c.textualUploadDate}_${c.hashCode()}" },
                        authorName = c.uploaderName.orEmpty().ifBlank { "Anonym" },
                        authorAvatarUrl = c.uploaderAvatars.bestUrl(),
                        text = cleanYouTubeHtmlText(c.commentText.content.orEmpty()),
                        publishedText = c.textualUploadDate.orEmpty(),
                        likeCount = c.likeCount.coerceAtLeast(0),
                        isPinned = c.isPinned,
                        isHeartedByUploader = c.isHeartedByUploader
                    )
                }
        }
    }

    private fun pickBestAudio(audioStreams: List<AudioStream>): AudioStream? {
        return audioStreams
            .filter { it.isUrl && it.content.isNotBlank() }
            .sortedWith(
                compareByDescending<AudioStream> {
                    val mime = it.format?.mimeType.orEmpty().lowercase()
                    mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac")
                }.thenByDescending { it.averageBitrate }
            )
            .firstOrNull()
    }

    private fun buildQualityOptions(
        muxed: List<VideoStream>,
        videoOnly: List<VideoStream>,
        bestAudio: AudioStream?
    ): List<YouTubeQualityOption> {
        val byHeight = linkedMapOf<Int, YouTubeQualityOption>()

        val sortedVideoOnly = if (bestAudio != null) {
            videoOnly
                .filter { it.isUrl && it.content.isNotBlank() && it.height > 0 }
                .sortedWith(
                    compareByDescending<VideoStream> { it.height }
                        .thenByDescending { it.format?.mimeType.orEmpty().contains("mp4", ignoreCase = true) }
                        .thenByDescending { it.fps }
                )
        } else emptyList()

        for (vs in sortedVideoOnly) {
            if (vs.height !in byHeight) {
                val fpsLabel = if (vs.fps > 30) " ${vs.fps}fps" else ""
                byHeight[vs.height] = YouTubeQualityOption(
                    height = vs.height,
                    label = "${vs.height}p$fpsLabel",
                    videoUrl = vs.content,
                    audioUrl = bestAudio?.content,
                    videoCodec = vs.codec.orEmpty().ifBlank { vs.format?.name.orEmpty() },
                    audioCodec = bestAudio?.codec.orEmpty().ifBlank { bestAudio?.format?.name.orEmpty() },
                    fps = vs.fps.toFloat(),
                    isVideoOnly = true
                )
            }
        }

        val sortedMuxed = muxed
            .filter { it.isUrl && it.content.isNotBlank() && it.height > 0 }
            .sortedWith(
                compareByDescending<VideoStream> { it.height }
                    .thenByDescending { it.format?.mimeType.orEmpty().contains("mp4", ignoreCase = true) }
            )

        for (vs in sortedMuxed) {
            if (vs.height !in byHeight) {
                val fpsLabel = if (vs.fps > 30) " ${vs.fps}fps" else ""
                byHeight[vs.height] = YouTubeQualityOption(
                    height = vs.height,
                    label = "${vs.height}p$fpsLabel",
                    videoUrl = vs.content,
                    audioUrl = null,
                    videoCodec = vs.codec.orEmpty().ifBlank { vs.format?.name.orEmpty() },
                    audioCodec = "",
                    fps = vs.fps.toFloat(),
                    isVideoOnly = false
                )
            }
        }

        return byHeight.values.sortedByDescending { it.height }
    }

    private fun StreamInfoItem.toModel(): YouTubeVideoItem = YouTubeVideoItem(
        id = extractVideoId(url.orEmpty()),
        url = url.orEmpty(),
        title = name.orEmpty(),
        uploaderName = uploaderName.orEmpty(),
        uploaderUrl = uploaderUrl.orEmpty(),
        uploaderAvatarUrl = uploaderAvatars.bestUrl(),
        thumbnailUrl = thumbnails.bestUrl(),
        durationSeconds = duration.coerceAtLeast(0L),
        viewCount = viewCount,
        uploadDateText = textualUploadDate.orEmpty(),
        isLive = streamType == StreamType.LIVE_STREAM || streamType == StreamType.AUDIO_LIVE_STREAM,
        isShort = isShortFormContent || url.orEmpty().contains("/shorts/", ignoreCase = true)
    )

    private fun List<Image>?.bestUrl(): String =
        this?.maxByOrNull { it.width }?.url.orEmpty()

    private fun extractVideoId(url: String): String {
        val vMatch = Regex("""[?&]v=([A-Za-z0-9_-]{11})""").find(url)
        if (vMatch != null) return vMatch.groupValues[1]
        val shortMatch = Regex("""(?:youtu\.be/|/shorts/|/live/)([A-Za-z0-9_-]{11})""").find(url)
        return shortMatch?.groupValues?.get(1) ?: url.hashCode().toString()
    }
}
