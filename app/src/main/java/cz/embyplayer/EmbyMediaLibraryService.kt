package cz.embyplayer

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import cz.embyplayer.emby.EmbyApiClient
import cz.embyplayer.model.EmbyItem
import cz.embyplayer.model.ServerSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future

@OptIn(UnstableApi::class)
class EmbyMediaLibraryService : MediaLibraryService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val apiClient = EmbyApiClient()
    private lateinit var storage: AndroidPreferencesStorage
    private lateinit var httpDataSourceFactory: DefaultHttpDataSource.Factory
    private lateinit var player: ExoPlayer
    private var mediaLibrarySession: MediaLibrarySession? = null

    override fun onCreate() {
        super.onCreate()
        storage = AndroidPreferencesStorage(applicationContext)
        httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpDataSourceFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        mediaLibrarySession = MediaLibrarySession.Builder(this, player, EmbyLibraryCallback())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onDestroy() {
        mediaLibrarySession?.release()
        mediaLibrarySession = null
        player.release()
        serviceScope.cancel()
        super.onDestroy()
    }

    private inner class EmbyLibraryCallback : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val root = MediaItem.Builder()
                .setMediaId(ROOT_ID)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle("EmbyPlayer")
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                        .build()
                )
                .build()
            return Futures.immediateFuture(LibraryResult.ofItem(root, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            return serviceScope.future {
                val embySession = storage.loadSession()
                    ?: return@future LibraryResult.ofItemList(ImmutableList.of(), params)
                httpDataSourceFactory.setDefaultRequestProperties(embySession.cloudflareAccessHeaders())

                val items: List<MediaItem> = runCatching {
                    when {
                        parentId == ROOT_ID -> {
                            val libs = apiClient.getLibraries(embySession)
                            val audioLibs = libs.filter {
                                it.collectionType in setOf("music", "audiobooks", "podcasts", null)
                            }.ifEmpty { libs }
                            audioLibs.map { toBrowsableMediaItem(it, embySession) }
                        }

                        parentId.startsWith(PREFIX_LIB) -> {
                            val libId = parentId.removePrefix(PREFIX_LIB)
                            val resp = apiClient.getItems(
                                session = embySession,
                                parentId = libId,
                                includeItemTypes = "MusicAlbum,AudioBook,Audio",
                                limit = pageSize.coerceAtLeast(30),
                                startIndex = page * pageSize
                            )
                            resp.items.map { item ->
                                if (item.type.equals("Audio", ignoreCase = true) ||
                                    item.mediaType.equals("Audio", ignoreCase = true)
                                ) {
                                    toPlayableAudioItem(item, embySession)
                                } else {
                                    toBrowsableMediaItem(item, embySession, isLibrary = false)
                                }
                            }
                        }

                        else -> {
                            val folderId = parentId.removePrefix(PREFIX_FOLDER)
                            val resp = apiClient.getItems(
                                session = embySession,
                                parentId = folderId,
                                includeItemTypes = "Audio",
                                sortBy = "IndexNumber,SortName",
                                limit = pageSize.coerceAtLeast(50),
                                startIndex = page * pageSize
                            )
                            resp.items.map { toPlayableAudioItem(it, embySession) }
                        }
                    }
                }.getOrDefault(emptyList())

                LibraryResult.ofItemList(ImmutableList.copyOf(items), params)
            }
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            return serviceScope.future {
                val embySession = storage.loadSession() ?: return@future mediaItems
                val resolved = mediaItems.map { item ->
                    if (item.localConfiguration?.uri != null) {
                        item
                    } else {
                        val streamUrl = "${embySession.serverUrl}/Audio/${item.mediaId}/universal?UserId=${embySession.userId}&DeviceId=${embySession.deviceId}&MaxStreamingBitrate=320000&Container=mp3,aac,flac,opus&TranscodingContainer=mp3&TranscodingProtocol=http&AudioCodec=aac&api_key=${embySession.accessToken}"
                        item.buildUpon().setUri(Uri.parse(streamUrl)).build()
                    }
                }.toMutableList()
                resolved
            }
        }
    }

    private fun toBrowsableMediaItem(
        item: EmbyItem,
        session: ServerSession,
        isLibrary: Boolean = true
    ): MediaItem {
        val id = if (isLibrary) "$PREFIX_LIB${item.id}" else "$PREFIX_FOLDER${item.id}"
        val artwork = apiClient.primaryImageUrl(session, item, maxWidth = 400)?.let { Uri.parse(it) }
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(item.name)
                    .setArtist(item.albumArtist)
                    .setArtworkUri(artwork)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS)
                    .build()
            )
            .build()
    }

    private fun toPlayableAudioItem(item: EmbyItem, session: ServerSession): MediaItem {
        val artwork = apiClient.primaryImageUrl(session, item, maxWidth = 400)?.let { Uri.parse(it) }
        val streamUrl = "${session.serverUrl}/Audio/${item.id}/universal?UserId=${session.userId}&DeviceId=${session.deviceId}&MaxStreamingBitrate=320000&Container=mp3,aac,flac,opus&TranscodingContainer=mp3&TranscodingProtocol=http&AudioCodec=aac&api_key=${session.accessToken}"
        return MediaItem.Builder()
            .setMediaId(item.id)
            .setUri(Uri.parse(streamUrl))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(item.name)
                    .setArtist(item.artists.firstOrNull() ?: item.albumArtist)
                    .setArtworkUri(artwork)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .build()
            )
            .build()
    }

    companion object {
        private const val ROOT_ID = "emby_root"
        private const val PREFIX_LIB = "lib:"
        private const val PREFIX_FOLDER = "folder:"
    }
}
