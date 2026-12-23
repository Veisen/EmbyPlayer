package cz.embyplayer.youtube

interface YouTubeService {
    suspend fun getTrending(): Result<List<YouTubeVideoItem>>
    suspend fun searchVideos(query: String): Result<List<YouTubeVideoItem>>
    suspend fun getChannelVideos(channelUrl: String): Result<Pair<YouTubeChannelItem, List<YouTubeVideoItem>>>
    suspend fun resolveVideo(videoUrl: String, maxHeight: Int = 1080): Result<YouTubeStreamInfo>
}

expect fun createPlatformYouTubeService(): YouTubeService
