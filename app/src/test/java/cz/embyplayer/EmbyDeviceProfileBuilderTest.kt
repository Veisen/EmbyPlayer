package cz.embyplayer

import cz.embyplayer.emby.EmbyDeviceProfileBuilder
import cz.embyplayer.model.AudioCodec
import cz.embyplayer.model.AudioPassthroughSettings
import cz.embyplayer.model.DetectedAudioCapabilities
import cz.embyplayer.model.PlatformKind
import cz.embyplayer.model.PlaybackSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbyDeviceProfileBuilderTest {

    @Test
    fun passthroughCodecsAreIncludedInDirectPlayProfileWhenEnabled() {
        val audio = AudioPassthroughSettings(
            passthroughEnabled = true,
            ac3Enabled = true,
            eac3Enabled = true,
            trueHdEnabled = true,
            dtsEnabled = true,
            dtsHdEnabled = true
        )
        val profile = EmbyDeviceProfileBuilder.build(
            audioSettings = audio,
            playbackSettings = PlaybackSettings(maxBitrateMbps = 0, forceTranscoding = false),
            detectedCapabilities = DetectedAudioCapabilities(
                outputDeviceName = "HDMI AVR",
                isExternalOrHdmi = true,
                supportedPassthroughCodecs = AudioCodec.entries.toSet(),
                maxChannelCount = 8
            ),
            platformKind = PlatformKind.ANDROID_TV
        )

        val videoProfile = profile.directPlayProfiles.first { it.type == "Video" }
        val codecs = videoProfile.audioCodec!!.split(",")
        assertTrue(codecs.contains("truehd"))
        assertTrue(codecs.contains("dts"))
        assertTrue(codecs.contains("dca"))
        assertTrue(codecs.contains("ac3"))
        assertTrue(codecs.contains("eac3"))
    }

    @Test
    fun passthroughDisabledExcludesTrueHdAndDtsFromDirectPlay() {
        val audio = AudioPassthroughSettings(
            passthroughEnabled = false,
            trueHdEnabled = true,
            dtsEnabled = true,
            preferMultichannelPcmFallback = false
        )
        val profile = EmbyDeviceProfileBuilder.build(
            audioSettings = audio,
            playbackSettings = PlaybackSettings(),
            detectedCapabilities = DetectedAudioCapabilities(),
            platformKind = PlatformKind.ANDROID_TV
        )

        val videoProfile = profile.directPlayProfiles.first { it.type == "Video" }
        val codecs = videoProfile.audioCodec!!.split(",")
        assertFalse(codecs.contains("truehd"))
        assertFalse(codecs.contains("dts"))
        assertFalse(codecs.contains("ac3"))
    }

    @Test
    fun forceTranscodingClearsDirectPlayProfilesAndSetsMaxBitrate() {
        val profile = EmbyDeviceProfileBuilder.build(
            audioSettings = AudioPassthroughSettings(),
            playbackSettings = PlaybackSettings(maxBitrateMbps = 10, forceTranscoding = true),
            detectedCapabilities = DetectedAudioCapabilities(),
            platformKind = PlatformKind.ANDROID_PHONE
        )

        assertTrue(profile.directPlayProfiles.isEmpty())
        assertEquals(10_000_000L, profile.maxStreamingBitrate)
        assertTrue(profile.transcodingProfiles.any { it.protocol == "hls" && it.type == "Video" })
    }

    @Test
    fun extendedDirectPlayContainersAndCodecsAreAdvertised() {
        val profile = EmbyDeviceProfileBuilder.build(
            audioSettings = AudioPassthroughSettings(),
            playbackSettings = PlaybackSettings(),
            detectedCapabilities = DetectedAudioCapabilities(),
            platformKind = PlatformKind.DESKTOP
        )

        val videoProfile = profile.directPlayProfiles.first { it.type == "Video" }
        val containers = videoProfile.container.split(",")
        val videoCodecs = videoProfile.videoCodec!!.split(",")
        val audioCodecs = videoProfile.audioCodec!!.split(",")
        assertTrue(containers.containsAll(listOf("mkv", "wmv", "flv", "vob", "mxf", "mpg")))
        assertTrue(videoCodecs.containsAll(listOf("h264", "hevc", "av1", "vp8", "wmv3", "mpeg1video", "mpeg2video")))
        assertTrue(audioCodecs.containsAll(listOf("aac", "mp2", "wma", "pcm_s32le")))
        assertTrue(profile.subtitleProfiles.any { it.format == "ass" && it.method == "External" })
        assertTrue(profile.subtitleProfiles.any { it.format == "ssa" && it.method == "External" })
    }
}
