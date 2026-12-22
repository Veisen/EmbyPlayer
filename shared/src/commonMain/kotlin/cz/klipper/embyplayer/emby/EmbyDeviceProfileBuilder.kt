package cz.klipper.embyplayer.emby

import cz.klipper.embyplayer.model.AudioCodec
import cz.klipper.embyplayer.model.AudioPassthroughSettings
import cz.klipper.embyplayer.model.CodecProfile
import cz.klipper.embyplayer.model.DetectedAudioCapabilities
import cz.klipper.embyplayer.model.DeviceProfile
import cz.klipper.embyplayer.model.DirectPlayProfile
import cz.klipper.embyplayer.model.PlatformKind
import cz.klipper.embyplayer.model.PlaybackSettings
import cz.klipper.embyplayer.model.ProfileCondition
import cz.klipper.embyplayer.model.SubtitleProfile
import cz.klipper.embyplayer.model.TranscodingProfile

object EmbyDeviceProfileBuilder {

    fun build(
        audioSettings: AudioPassthroughSettings,
        playbackSettings: PlaybackSettings,
        detectedCapabilities: DetectedAudioCapabilities,
        platformKind: PlatformKind
    ): DeviceProfile {
        val maxBitrateBps = when {
            playbackSettings.maxBitrateMbps > 0 -> playbackSettings.maxBitrateMbps * 1_000_000L
            platformKind == PlatformKind.ANDROID_AUTO -> 8_000_000L
            else -> 140_000_000L
        }

        val passthroughCodecs = if (audioSettings.passthroughEnabled &&
            (platformKind == PlatformKind.DESKTOP || detectedCapabilities.isExternalOrHdmi)
        ) {
            audioSettings.enabledCodecs()
                .filter { codec ->
                    platformKind == PlatformKind.DESKTOP ||
                        detectedCapabilities.supportedPassthroughCodecs.contains(codec)
                }
                .flatMap { AudioCodec.embyAliases(it) }
        } else {
            emptyList()
        }

        val softwareAudioCodecs = buildList {
            add("aac")
            add("mp3")
            add("flac")
            add("opus")
            add("vorbis")
            add("alac")
            add("pcm")
            add("pcm_s16le")
            add("pcm_s24le")
            if (audioSettings.preferMultichannelPcmFallback) {
                add("ac3")
                add("eac3")
                add("dts")
                add("dca")
                add("truehd")
                add("mlp")
            }
        }

        val allowedAudioCodecs = (softwareAudioCodecs + passthroughCodecs).distinct().joinToString(",")
        val transcodeVideoCodecs = if (playbackSettings.preferHevcInTranscode) "hevc,h264" else "h264"
        val transcodeAudioCodec = when {
            audioSettings.isCodecEnabled(AudioCodec.AC3) &&
                (detectedCapabilities.supportedPassthroughCodecs.contains(AudioCodec.AC3) || !detectedCapabilities.isExternalOrHdmi) ->
                "ac3,aac"
            else -> "aac,mp3"
        }

        val directPlayProfiles = if (playbackSettings.forceTranscoding) {
            emptyList()
        } else {
            listOf(
                DirectPlayProfile(
                    container = "mkv,mp4,m4v,mov,webm,ts,m2ts,avi",
                    videoCodec = "h264,hevc,h265,vp9,av1,mpeg4,vc1,mpeg2video",
                    audioCodec = allowedAudioCodecs,
                    type = "Video"
                ),
                DirectPlayProfile(
                    container = "mp3,flac,aac,m4a,ogg,opus,wav,alac",
                    audioCodec = "mp3,flac,aac,vorbis,opus,pcm,alac",
                    type = "Audio"
                )
            )
        }

        val maxAudioChannels = if (audioSettings.passthroughEnabled) "8" else "6"

        val transcodingProfiles = listOf(
            TranscodingProfile(
                container = "ts",
                type = "Video",
                videoCodec = transcodeVideoCodecs,
                audioCodec = transcodeAudioCodec,
                protocol = "hls",
                maxAudioChannels = maxAudioChannels,
                context = "Streaming"
            ),
            TranscodingProfile(
                container = "aac",
                type = "Audio",
                audioCodec = "aac",
                protocol = "hls",
                maxAudioChannels = "2",
                context = "Streaming"
            )
        )

        val codecProfiles = buildList {
            if (maxBitrateBps < 140_000_000L) {
                add(
                    CodecProfile(
                        type = "Video",
                        conditions = listOf(
                            ProfileCondition(
                                condition = "LessThanEqual",
                                property = "VideoBitrate",
                                value = maxBitrateBps.toString(),
                                isRequired = false
                            )
                        )
                    )
                )
            }
        }

        val subtitleProfiles = listOf(
            SubtitleProfile(format = "srt", method = "External"),
            SubtitleProfile(format = "srt", method = "Embed"),
            SubtitleProfile(format = "ass", method = "Embed"),
            SubtitleProfile(format = "ssa", method = "Embed"),
            SubtitleProfile(format = "subrip", method = "Embed"),
            SubtitleProfile(format = "vtt", method = "External"),
            SubtitleProfile(format = "pgssub", method = "Embed"),
            SubtitleProfile(format = "dvdsub", method = "Embed")
        )

        return DeviceProfile(
            name = "EmbyPlayer (${platformKind.name})",
            maxStreamingBitrate = maxBitrateBps,
            maxStaticBitrate = maxBitrateBps,
            directPlayProfiles = directPlayProfiles,
            transcodingProfiles = transcodingProfiles,
            codecProfiles = codecProfiles,
            subtitleProfiles = subtitleProfiles
        )
    }
}
