package cz.embyplayer.emby

import cz.embyplayer.model.AudioCodec
import cz.embyplayer.model.AudioPassthroughSettings
import cz.embyplayer.model.CodecProfile
import cz.embyplayer.model.DetectedAudioCapabilities
import cz.embyplayer.model.DeviceProfile
import cz.embyplayer.model.DirectPlayProfile
import cz.embyplayer.model.PlatformKind
import cz.embyplayer.model.PlaybackSettings
import cz.embyplayer.model.ProfileCondition
import cz.embyplayer.model.SubtitleProfile
import cz.embyplayer.model.TranscodingProfile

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
            add("mp2")
            add("flac")
            add("opus")
            add("vorbis")
            add("alac")
            add("wma")
            add("wmav2")
            add("wmavpro")
            add("amr")
            add("ape")
            add("wv")
            add("pcm")
            add("pcm_s16le")
            add("pcm_s24le")
            add("pcm_s32le")
            add("pcm_f32le")
            add("pcm_u8")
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
                    container = "mkv,mp4,m4v,mov,webm,ts,m2ts,avi,wmv,asf,flv,ogv,vob,mxf,mpg,mpeg,wtv,3gp,divx,rmvb",
                    videoCodec = "h264,hevc,h265,vp9,vp8,av1,mpeg4,vc1,mpeg2video,mpeg1video,wmv3,msmpeg4v3,msmpeg4v2,h263,theora,flv1,divx,xvid,prores,rv40",
                    audioCodec = allowedAudioCodecs,
                    type = "Video"
                ),
                DirectPlayProfile(
                    container = "mp3,flac,aac,m4a,m4b,ogg,oga,opus,wav,alac,wma,mka,webm,ape,wv,aiff,dsf,dff",
                    audioCodec = "mp3,mp2,flac,aac,vorbis,opus,pcm,pcm_s16le,pcm_s24le,pcm_s32le,pcm_f32le,pcm_u8,alac,wma,wmav2,wmavpro,ape,wv,amr",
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

        val maxVideoHeight = playbackSettings.maxDirectPlayHeight
        val maxVideoWidth = when (maxVideoHeight) {
            2160 -> 3840
            1080 -> 1920
            720 -> 1280
            480 -> 854
            else -> 0
        }

        val codecProfiles = buildList {
            val videoConditions = buildList {
                if (maxBitrateBps < 140_000_000L) {
                    add(
                        ProfileCondition(
                            condition = "LessThanEqual",
                            property = "VideoBitrate",
                            value = maxBitrateBps.toString(),
                            isRequired = false
                        )
                    )
                }
                if (maxVideoHeight > 0 && maxVideoWidth > 0) {
                    add(
                        ProfileCondition(
                            condition = "LessThanEqual",
                            property = "Width",
                            value = maxVideoWidth.toString(),
                            isRequired = true
                        )
                    )
                    add(
                        ProfileCondition(
                            condition = "LessThanEqual",
                            property = "Height",
                            value = maxVideoHeight.toString(),
                            isRequired = true
                        )
                    )
                }
            }
            if (videoConditions.isNotEmpty()) {
                add(
                    CodecProfile(
                        type = "Video",
                        conditions = videoConditions
                    )
                )
            }
        }

        val subtitleProfiles = buildList {
            add(SubtitleProfile(format = "srt", method = "External"))
            add(SubtitleProfile(format = "srt", method = "Embed"))
            add(SubtitleProfile(format = "ass", method = "External"))
            add(SubtitleProfile(format = "ass", method = "Embed"))
            add(SubtitleProfile(format = "ssa", method = "External"))
            add(SubtitleProfile(format = "ssa", method = "Embed"))
            add(SubtitleProfile(format = "subrip", method = "External"))
            add(SubtitleProfile(format = "subrip", method = "Embed"))
            add(SubtitleProfile(format = "vtt", method = "External"))
            add(SubtitleProfile(format = "webvtt", method = "External"))
            if (platformKind == PlatformKind.DESKTOP) {
                add(SubtitleProfile(format = "smi", method = "External"))
            }
            add(SubtitleProfile(format = "pgssub", method = "Embed"))
            add(SubtitleProfile(format = "dvdsub", method = "Embed"))
        }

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
