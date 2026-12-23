package cz.embyplayer.youtube

interface YouTubeService {
    suspend fun getTrending(category: YouTubeTrendingCategory = YouTubeTrendingCategory.ALL): Result<List<YouTubeVideoItem>>
    suspend fun searchVideos(query: String): Result<List<YouTubeVideoItem>>
    suspend fun getChannelVideos(channelUrl: String): Result<Pair<YouTubeChannelItem, List<YouTubeVideoItem>>>
    suspend fun resolveVideo(videoUrl: String, maxHeight: Int = 1080): Result<YouTubeStreamInfo>
    suspend fun getComments(videoUrl: String): Result<List<YouTubeComment>>
}

expect fun createPlatformYouTubeService(): YouTubeService
