package cz.embyplayer.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PublicSystemInfo(
    @SerialName("ServerName") val serverName: String = "",
    @SerialName("Version") val version: String = "",
    @SerialName("Id") val id: String = "",
    @SerialName("ProductName") val productName: String = ""
) {
    fun detectedServerKind(): ServerKind =
        if (productName.contains("jellyfin", ignoreCase = true) ||
            serverName.contains("jellyfin", ignoreCase = true)
        ) {
            ServerKind.JELLYFIN
        } else {
            ServerKind.EMBY
        }
}

@Serializable
data class AuthenticateRequest(
    @SerialName("Username") val username: String,
    @SerialName("Pw") val pw: String
)

@Serializable
data class AuthenticationResult(
    @SerialName("User") val user: EmbyUser,
    @SerialName("AccessToken") val accessToken: String,
    @SerialName("ServerId") val serverId: String = ""
)

@Serializable
data class EmbyUser(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String = "",
    @SerialName("HasPassword") val hasPassword: Boolean = true,
    @SerialName("PrimaryImageTag") val primaryImageTag: String? = null,
    @SerialName("ServerId") val serverId: String? = null,
    @SerialName("Policy") val policy: EmbyUserPolicy? = null
)

@Serializable
data class EmbyItemsResponse(
    @SerialName("Items") val items: List<EmbyItem> = emptyList(),
    @SerialName("TotalRecordCount") val totalRecordCount: Int = 0
)

@Immutable
@Serializable
data class EmbyItem(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String = "",
    @SerialName("OriginalTitle") val originalTitle: String? = null,
    @SerialName("Type") val type: String = "",
    @SerialName("CollectionType") val collectionType: String? = null,
    @SerialName("Overview") val overview: String? = null,
    @SerialName("ProductionYear") val productionYear: Int? = null,
    @SerialName("PremiereDate") val premiereDate: String? = null,
    @SerialName("DateCreated") val dateCreated: String? = null,
    @SerialName("OfficialRating") val officialRating: String? = null,
    @SerialName("CommunityRating") val communityRating: Float? = null,
    @SerialName("RunTimeTicks") val runTimeTicks: Long? = null,
    @SerialName("ChildCount") val childCount: Int? = null,
    @SerialName("RecursiveItemCount") val recursiveItemCount: Int? = null,
    @SerialName("SeriesName") val seriesName: String? = null,
    @SerialName("SeriesId") val seriesId: String? = null,
    @SerialName("SeasonId") val seasonId: String? = null,
    @SerialName("SeasonName") val seasonName: String? = null,
    @SerialName("IndexNumber") val indexNumber: Int? = null,
    @SerialName("ParentIndexNumber") val parentIndexNumber: Int? = null,
    @SerialName("MediaType") val mediaType: String? = null,
    @SerialName("IsFolder") val isFolder: Boolean = false,
    @SerialName("Genres") val genres: List<String> = emptyList(),
    @SerialName("Tags") val tags: List<String> = emptyList(),
    @SerialName("Taglines") val taglines: List<String> = emptyList(),
    @SerialName("BackdropImageTags") val backdropImageTags: List<String> = emptyList(),
    @SerialName("ImageTags") val imageTags: Map<String, String> = emptyMap(),
    @SerialName("ParentBackdropItemId") val parentBackdropItemId: String? = null,
    @SerialName("ParentBackdropImageTags") val parentBackdropImageTags: List<String> = emptyList(),
    @SerialName("UserData") val userData: EmbyUserData? = null,
    @SerialName("MediaSources") val mediaSources: List<EmbyMediaSource> = emptyList(),
    @SerialName("People") val people: List<EmbyPerson> = emptyList(),
    @SerialName("Chapters") val chapters: List<EmbyChapterInfo> = emptyList(),
    @SerialName("AlbumArtist") val albumArtist: String? = null,
    @SerialName("Artists") val artists: List<String> = emptyList(),
    @SerialName("LocalTrailerCount") val localTrailerCount: Int? = null,
    @SerialName("RemoteTrailers") val remoteTrailers: List<EmbyRemoteTrailer> = emptyList()
) {
    val durationMs: Long get() = (runTimeTicks ?: 0L) / 10_000L
    val resumePositionMs: Long get() = (userData?.playbackPositionTicks ?: 0L) / 10_000L
    val playedPercentage: Float get() = ((userData?.playedPercentage ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)

    fun formattedPremiereDate(): String? {
        val raw = premiereDate?.take(10) ?: return productionYear?.toString()
        val parts = raw.split("-")
        return if (parts.size == 3) {
            val d = parts[2].toIntOrNull() ?: return raw
            val m = parts[1].toIntOrNull() ?: return raw
            "$d.$m.${parts[0]}"
        } else {
            raw
        }
    }

    fun primaryMediaSummary(): MediaTechnicalSummary? {
        val source = mediaSources.firstOrNull() ?: return null
        val video = source.mediaStreams.firstOrNull { it.type == "Video" }
        val audio = source.mediaStreams.firstOrNull { it.type == "Audio" && it.isDefault }
            ?: source.mediaStreams.firstOrNull { it.type == "Audio" }
        val aspect = video?.aspectRatio?.takeIf { it.isNotBlank() }
            ?: if ((video?.width ?: 0) > 0 && (video?.height ?: 0) > 0) {
                val ratio = video!!.width!!.toDouble() / video.height!!.toDouble()
                val rounded = ((ratio * 100).toInt() / 100.0).toString()
                "$rounded:1"
            } else {
                null
            }
        return MediaTechnicalSummary(
            resolutionLabel = when {
                (video?.width ?: 0) >= 3800 -> "4K UHD"
                (video?.width ?: 0) >= 1900 -> "1080 HD"
                (video?.width ?: 0) >= 1260 -> "720p"
                video?.width != null -> "${video.height ?: 480}p"
                else -> null
            },
            shortResolutionLabel = when {
                (video?.width ?: 0) >= 3800 -> "UHD"
                (video?.width ?: 0) >= 1900 -> "1080"
                (video?.width ?: 0) >= 1260 -> "720"
                video?.width != null -> "${video.height ?: 480}p"
                else -> null
            },
            videoCodec = when (video?.codec?.lowercase()) {
                "hevc", "h265" -> "H.265"
                "h264", "avc" -> "H.264"
                else -> video?.codec?.uppercase()
            },
            aspectRatio = aspect,
            hdrLabel = video?.let(::formatHdrLabel),
            audioCodec = audio?.codec?.uppercase(),
            audioChannels = when (audio?.channels) {
                8 -> "7.1"
                6 -> "5.1"
                2 -> "2.0"
                1 -> "1.0"
                else -> audio?.channels?.let { "${it}ch" }
            }
        )
    }
}

fun formatHdrLabel(stream: EmbyMediaStream): String? = formatHdrLabel(
    videoRange = stream.videoRange,
    videoRangeType = stream.videoRangeType,
    extendedVideoType = stream.extendedVideoType,
    extendedVideoSubType = stream.extendedVideoSubType,
    videoDoViTitle = stream.videoDoViTitle,
    colorTransfer = stream.colorTransfer,
    displayTitle = stream.displayTitle
)

fun formatHdrLabel(
    videoRange: String?,
    videoRangeType: String?,
    extendedVideoType: String? = null,
    extendedVideoSubType: String? = null,
    videoDoViTitle: String? = null,
    colorTransfer: String? = null,
    displayTitle: String? = null
): String? {
    val type = videoRangeType?.trim()?.uppercase().orEmpty()
    val range = videoRange?.trim()?.uppercase().orEmpty()
    val ext = extendedVideoType?.trim()?.uppercase().orEmpty()
    val extSub = extendedVideoSubType?.trim()?.uppercase().orEmpty()
    val transfer = colorTransfer?.trim()?.uppercase().orEmpty()
    val title = displayTitle?.trim()?.uppercase().orEmpty()

    return when {
        !videoDoViTitle.isNullOrBlank() ||
            type.contains("DOVI") || type.contains("DOLBY") ||
            range.contains("DOVI") || range.contains("DOLBY") ||
            ext.contains("DOVI") || ext.contains("DOLBY") ||
            extSub.contains("DOVI") || extSub.contains("DOLBY") ||
            title.contains("DOLBY VISION") || title.contains("DOVI") -> "DV"
        type.contains("HDR10PLUS") || type.contains("HDR10+") ||
            range.contains("HDR10PLUS") || range.contains("HDR10+") ||
            ext.contains("HDR10PLUS") || ext.contains("HDR10+") ||
            title.contains("HDR10+") || title.contains("HDR10PLUS") -> "HDR10+"
        type.contains("HLG") || range.contains("HLG") ||
            ext.contains("HYPERLOGGAMMA") || ext.contains("HLG") ||
            transfer.contains("ARIB-STD-B67") || transfer.contains("HLG") ||
            Regex("\\bHLG\\b").containsMatchIn(title) -> "HLG"
        type.contains("HDR10") || range.contains("HDR10") ||
            ext.contains("HDR10") ||
            transfer.contains("SMPTE2084") || transfer.contains("SMPTEST2084") ||
            Regex("\\bHDR10\\b").containsMatchIn(title) -> "HDR10"
        range.contains("HDR") ||
            (ext.isNotEmpty() && ext != "NONE" && ext != "SDR" && ext != "UNKNOWN") ||
            (type.isNotEmpty() && type != "SDR" && type != "UNKNOWN") ||
            Regex("\\bHDR\\b").containsMatchIn(title) -> "HDR"
        else -> null
    }
}

@Immutable
data class MediaTechnicalSummary(
    val resolutionLabel: String?,
    val shortResolutionLabel: String?,
    val videoCodec: String?,
    val aspectRatio: String?,
    val hdrLabel: String?,
    val audioCodec: String?,
    val audioChannels: String?
)

@Immutable
@Serializable
data class EmbyUserData(
    @SerialName("PlaybackPositionTicks") val playbackPositionTicks: Long = 0L,
    @SerialName("PlayedPercentage") val playedPercentage: Double? = null,
    @SerialName("Played") val played: Boolean = false,
    @SerialName("PlayCount") val playCount: Int = 0,
    @SerialName("LastPlayedDate") val lastPlayedDate: String? = null,
    @SerialName("IsFavorite") val isFavorite: Boolean = false,
    @SerialName("UnplayedItemCount") val unplayedItemCount: Int? = null
)

@Immutable
@Serializable
data class EmbyRemoteTrailer(
    @SerialName("Url") val url: String = "",
    @SerialName("Name") val name: String? = null
)

@Immutable
@Serializable
data class EmbyPerson(
    @SerialName("Id") val id: String = "",
    @SerialName("Name") val name: String = "",
    @SerialName("Role") val role: String? = null,
    @SerialName("Type") val type: String? = null
)

@Immutable
@Serializable
data class EmbyChapterInfo(
    @SerialName("StartPositionTicks") val startPositionTicks: Long = 0L,
    @SerialName("Name") val name: String? = null,
    @SerialName("ImageTag") val imageTag: String? = null,
    @SerialName("MarkerType") val markerType: String? = null
) {
    val startPositionMs: Long get() = startPositionTicks / 10_000L

    val isIntroStart: Boolean
        get() = markerType.equals("IntroStart", ignoreCase = true) ||
            (markerType.isNullOrBlank() && name?.trim()?.lowercase() in setOf("intro", "opening", "znělka", "znelka", "op"))

    val isIntroEnd: Boolean
        get() = markerType.equals("IntroEnd", ignoreCase = true)

    val isCreditsStart: Boolean
        get() = markerType.equals("CreditsStart", ignoreCase = true) ||
            (markerType.isNullOrBlank() && name?.trim()?.lowercase() in setOf("credits", "end credits", "outro", "ending", "titulky", "závěrečné titulky", "ed"))
}

@Immutable
@Serializable
data class EmbyMediaSegment(
    @SerialName("Id") val id: String = "",
    @SerialName("ItemId") val itemId: String = "",
    @SerialName("Type") val type: String = "",
    @SerialName("StartTicks") val startTicks: Long = 0L,
    @SerialName("EndTicks") val endTicks: Long = 0L
) {
    val startMs: Long get() = startTicks / 10_000L
    val endMs: Long get() = endTicks / 10_000L
}

@Serializable
data class EmbyMediaSegmentsResponse(
    @SerialName("Items") val items: List<EmbyMediaSegment> = emptyList()
)

@Immutable
@Serializable
data class EmbyMediaSource(
    @SerialName("Id") val id: String = "",
    @SerialName("Name") val name: String = "",
    @SerialName("Container") val container: String? = null,
    @SerialName("Path") val path: String? = null,
    @SerialName("Bitrate") val bitrate: Long? = null,
    @SerialName("RunTimeTicks") val runTimeTicks: Long? = null,
    @SerialName("SupportsDirectPlay") val supportsDirectPlay: Boolean = false,
    @SerialName("SupportsDirectStream") val supportsDirectStream: Boolean = false,
    @SerialName("SupportsTranscoding") val supportsTranscoding: Boolean = false,
    @SerialName("DirectStreamUrl") val directStreamUrl: String? = null,
    @SerialName("TranscodingUrl") val transcodingUrl: String? = null,
    @SerialName("DefaultAudioStreamIndex") val defaultAudioStreamIndex: Int? = null,
    @SerialName("DefaultSubtitleStreamIndex") val defaultSubtitleStreamIndex: Int? = null,
    @SerialName("MediaStreams") val mediaStreams: List<EmbyMediaStream> = emptyList()
)

@Immutable
@Serializable
data class EmbyMediaStream(
    @SerialName("Index") val index: Int = 0,
    @SerialName("Type") val type: String = "",
    @SerialName("Codec") val codec: String? = null,
    @SerialName("CodecTag") val codecTag: String? = null,
    @SerialName("Language") val language: String? = null,
    @SerialName("DisplayTitle") val displayTitle: String? = null,
    @SerialName("Title") val title: String? = null,
    @SerialName("ChannelLayout") val channelLayout: String? = null,
    @SerialName("Channels") val channels: Int? = null,
    @SerialName("SampleRate") val sampleRate: Int? = null,
    @SerialName("BitRate") val bitRate: Long? = null,
    @SerialName("Width") val width: Int? = null,
    @SerialName("Height") val height: Int? = null,
    @SerialName("AspectRatio") val aspectRatio: String? = null,
    @SerialName("RealFrameRate") val realFrameRate: Float? = null,
    @SerialName("AverageFrameRate") val averageFrameRate: Float? = null,
    @SerialName("VideoRange") val videoRange: String? = null,
    @SerialName("VideoRangeType") val videoRangeType: String? = null,
    @SerialName("ExtendedVideoType") val extendedVideoType: String? = null,
    @SerialName("ExtendedVideoSubType") val extendedVideoSubType: String? = null,
    @SerialName("VideoDoViTitle") val videoDoViTitle: String? = null,
    @SerialName("ColorTransfer") val colorTransfer: String? = null,
    @SerialName("ColorPrimaries") val colorPrimaries: String? = null,
    @SerialName("BitDepth") val bitDepth: Int? = null,
    @SerialName("IsDefault") val isDefault: Boolean = false,
    @SerialName("IsForced") val isForced: Boolean = false,
    @SerialName("IsExternal") val isExternal: Boolean = false,
    @SerialName("DeliveryUrl") val deliveryUrl: String? = null,
    @SerialName("DeliveryMethod") val deliveryMethod: String? = null
) {
    fun label(): String {
        if (!displayTitle.isNullOrBlank()) return displayTitle
        val parts = listOfNotNull(
            language?.uppercase(),
            codec?.uppercase(),
            channelLayout ?: channels?.let { "${it}ch" },
            title
        )
        return parts.joinToString(" • ").ifBlank { "Stopa #$index" }
    }
}

@Serializable
data class PlaybackInfoRequest(
    @SerialName("UserId") val userId: String,
    @SerialName("MaxStreamingBitrate") val maxStreamingBitrate: Long,
    @SerialName("StartTimeTicks") val startTimeTicks: Long = 0L,
    @SerialName("AudioStreamIndex") val audioStreamIndex: Int? = null,
    @SerialName("SubtitleStreamIndex") val subtitleStreamIndex: Int? = null,
    @SerialName("MediaSourceId") val mediaSourceId: String? = null,
    @SerialName("EnableDirectPlay") val enableDirectPlay: Boolean = true,
    @SerialName("EnableDirectStream") val enableDirectStream: Boolean = true,
    @SerialName("EnableTranscoding") val enableTranscoding: Boolean = true,
    @SerialName("AutoOpenLiveStream") val autoOpenLiveStream: Boolean = true,
    @SerialName("DeviceProfile") val deviceProfile: DeviceProfile
)

@Serializable
data class PlaybackInfoResponse(
    @SerialName("MediaSources") val mediaSources: List<EmbyMediaSource> = emptyList(),
    @SerialName("PlaySessionId") val playSessionId: String? = null,
    @SerialName("ErrorCode") val errorCode: String? = null
)

@Serializable
data class DeviceProfile(
    @SerialName("Name") val name: String = "SferaPlay",
    @SerialName("MaxStreamingBitrate") val maxStreamingBitrate: Long = 140_000_000L,
    @SerialName("MaxStaticBitrate") val maxStaticBitrate: Long = 140_000_000L,
    @SerialName("MusicStreamingTranscodingBitrate") val musicStreamingTranscodingBitrate: Long = 320_000L,
    @SerialName("DirectPlayProfiles") val directPlayProfiles: List<DirectPlayProfile> = emptyList(),
    @SerialName("TranscodingProfiles") val transcodingProfiles: List<TranscodingProfile> = emptyList(),
    @SerialName("CodecProfiles") val codecProfiles: List<CodecProfile> = emptyList(),
    @SerialName("SubtitleProfiles") val subtitleProfiles: List<SubtitleProfile> = emptyList()
)

@Serializable
data class DirectPlayProfile(
    @SerialName("Container") val container: String,
    @SerialName("AudioCodec") val audioCodec: String? = null,
    @SerialName("VideoCodec") val videoCodec: String? = null,
    @SerialName("Type") val type: String
)

@Serializable
data class TranscodingProfile(
    @SerialName("Container") val container: String,
    @SerialName("Type") val type: String,
    @SerialName("VideoCodec") val videoCodec: String? = null,
    @SerialName("AudioCodec") val audioCodec: String,
    @SerialName("Protocol") val protocol: String = "hls",
    @SerialName("EstimateContentLength") val estimateContentLength: Boolean = false,
    @SerialName("EnableMpegtsM2TsMode") val enableMpegtsM2TsMode: Boolean = false,
    @SerialName("TranscodeSeekInfo") val transcodeSeekInfo: String = "Auto",
    @SerialName("CopyTimestamps") val copyTimestamps: Boolean = false,
    @SerialName("Context") val context: String = "Streaming",
    @SerialName("MaxAudioChannels") val maxAudioChannels: String = "6",
    @SerialName("MinSegments") val minSegments: Int = 1,
    @SerialName("SegmentLength") val segmentLength: Int = 3,
    @SerialName("BreakOnNonKeyFrames") val breakOnNonKeyFrames: Boolean = true
)

@Serializable
data class CodecProfile(
    @SerialName("Type") val type: String,
    @SerialName("Codec") val codec: String? = null,
    @SerialName("Conditions") val conditions: List<ProfileCondition> = emptyList()
)

@Serializable
data class ProfileCondition(
    @SerialName("Condition") val condition: String,
    @SerialName("Property") val property: String,
    @SerialName("Value") val value: String,
    @SerialName("IsRequired") val isRequired: Boolean = false
)

@Serializable
data class SubtitleProfile(
    @SerialName("Format") val format: String,
    @SerialName("Method") val method: String
)

@Serializable
data class PlaybackStartRequest(
    @SerialName("ItemId") val itemId: String,
    @SerialName("MediaSourceId") val mediaSourceId: String,
    @SerialName("PlaySessionId") val playSessionId: String? = null,
    @SerialName("PlayMethod") val playMethod: String,
    @SerialName("PositionTicks") val positionTicks: Long = 0L,
    @SerialName("IsPaused") val isPaused: Boolean = false,
    @SerialName("AudioStreamIndex") val audioStreamIndex: Int? = null,
    @SerialName("SubtitleStreamIndex") val subtitleStreamIndex: Int? = null,
    @SerialName("CanSeek") val canSeek: Boolean = true
)

@Serializable
data class PlaybackProgressRequest(
    @SerialName("ItemId") val itemId: String,
    @SerialName("MediaSourceId") val mediaSourceId: String,
    @SerialName("PlaySessionId") val playSessionId: String? = null,
    @SerialName("PlayMethod") val playMethod: String,
    @SerialName("PositionTicks") val positionTicks: Long,
    @SerialName("IsPaused") val isPaused: Boolean,
    @SerialName("AudioStreamIndex") val audioStreamIndex: Int? = null,
    @SerialName("SubtitleStreamIndex") val subtitleStreamIndex: Int? = null
)

@Serializable
data class PlaybackStopRequest(
    @SerialName("ItemId") val itemId: String,
    @SerialName("MediaSourceId") val mediaSourceId: String,
    @SerialName("PlaySessionId") val playSessionId: String? = null,
    @SerialName("PositionTicks") val positionTicks: Long
)
