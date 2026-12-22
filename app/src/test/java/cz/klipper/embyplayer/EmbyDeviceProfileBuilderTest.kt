package cz.klipper.embyplayer

import cz.klipper.embyplayer.emby.EmbyDeviceProfileBuilder
import cz.klipper.embyplayer.model.AudioCodec
import cz.klipper.embyplayer.model.AudioPassthroughSettings
import cz.klipper.embyplayer.model.DetectedAudioCapabilities
import cz.klipper.embyplayer.model.PlatformKind
import cz.klipper.embyplayer.model.PlaybackSettings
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
}
