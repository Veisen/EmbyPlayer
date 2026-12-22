package cz.klipper.embyplayer

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioCapabilities
import cz.klipper.embyplayer.model.AudioCodec
import cz.klipper.embyplayer.model.AudioPassthroughSettings
import cz.klipper.embyplayer.model.DetectedAudioCapabilities

class AndroidAudioCapabilityDetector(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun detect(): DetectedAudioCapabilities {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val externalDevice = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_HDMI ||
                it.type == AudioDeviceInfo.TYPE_HDMI_ARC ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == AudioDeviceInfo.TYPE_HDMI_EARC) ||
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == AudioDeviceInfo.TYPE_LINE_DIGITAL
        }
        val activeDevice = externalDevice ?: outputs.firstOrNull()
        val deviceName = activeDevice?.productName?.toString()?.takeIf { it.isNotBlank() }
            ?: when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && activeDevice?.type == AudioDeviceInfo.TYPE_HDMI_EARC -> "HDMI eARC"
                activeDevice?.type == AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI ARC"
                activeDevice?.type == AudioDeviceInfo.TYPE_HDMI -> "HDMI výstup"
                activeDevice?.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth Audio"
                activeDevice?.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Vestavěné reproduktory"
                else -> "Výchozí výstup"
            }

        val supportedEncodings = mutableSetOf<Int>()
        var maxChannels = 2

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                .build()
            val directProfiles = audioManager.getDirectProfilesForAttributes(attrs)
            directProfiles.forEach { profile ->
                supportedEncodings.add(profile.format)
                val maxForProfile = profile.channelMasks.maxOfOrNull { Integer.bitCount(it) } ?: 2
                if (maxForProfile > maxChannels) maxChannels = maxForProfile
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            outputs.forEach { device ->
                device.audioProfiles.forEach { profile ->
                    supportedEncodings.add(profile.format)
                    val maxForProfile = profile.channelMasks.maxOfOrNull { Integer.bitCount(it) } ?: 2
                    if (maxForProfile > maxChannels) maxChannels = maxForProfile
                }
            }
        }

        outputs.forEach { device ->
            supportedEncodings.addAll(device.encodings.toList())
            val maxMask = device.channelCounts.maxOrNull() ?: 2
            if (maxMask > maxChannels) maxChannels = maxMask
        }

        val codecs = buildSet {
            if (supportedEncodings.contains(AudioFormat.ENCODING_AC3)) add(AudioCodec.AC3)
            if (supportedEncodings.contains(AudioFormat.ENCODING_E_AC3) ||
                supportedEncodings.contains(AudioFormat.ENCODING_E_AC3_JOC)
            ) {
                add(AudioCodec.EAC3)
            }
            if (supportedEncodings.contains(AudioFormat.ENCODING_DOLBY_TRUEHD)) add(AudioCodec.TRUEHD)
            if (supportedEncodings.contains(AudioFormat.ENCODING_DTS)) add(AudioCodec.DTS)
            if (supportedEncodings.contains(AudioFormat.ENCODING_DTS_HD)) add(AudioCodec.DTS_HD)
        }

        val isHdmiOrDigital = externalDevice != null
        val note = when {
            isHdmiOrDigital && codecs.isNotEmpty() ->
                "Detekován digitální výstup ($deviceName). Zesilovač hlásí podporu passthrough."
            isHdmiOrDigital ->
                "Detekován HDMI výstup, ale systém nehlásí bitstream kodeky (možná je TV nastavena na PCM)."
            else ->
                "Přehráváš na interních reproduktorech / BT; passthrough se aktivuje po připojení k TV/AVR přes HDMI."
        }

        return DetectedAudioCapabilities(
            outputDeviceName = deviceName,
            isExternalOrHdmi = isHdmiOrDigital,
            supportedPassthroughCodecs = codecs,
            maxChannelCount = maxChannels,
            note = note
        )
    }

    @OptIn(UnstableApi::class)
    fun buildMedia3AudioCapabilities(settings: AudioPassthroughSettings): AudioCapabilities {
        val detected = detect()
        val encodings = mutableListOf(
            AudioFormat.ENCODING_PCM_16BIT,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        if (settings.passthroughEnabled && detected.isExternalOrHdmi) {
            if (settings.ac3Enabled && detected.supportedPassthroughCodecs.contains(AudioCodec.AC3)) {
                encodings.add(AudioFormat.ENCODING_AC3)
            }
            if (settings.eac3Enabled && detected.supportedPassthroughCodecs.contains(AudioCodec.EAC3)) {
                encodings.add(AudioFormat.ENCODING_E_AC3)
                encodings.add(AudioFormat.ENCODING_E_AC3_JOC)
            }
            if (settings.trueHdEnabled && detected.supportedPassthroughCodecs.contains(AudioCodec.TRUEHD)) {
                encodings.add(AudioFormat.ENCODING_DOLBY_TRUEHD)
            }
            if (settings.dtsEnabled && detected.supportedPassthroughCodecs.contains(AudioCodec.DTS)) {
                encodings.add(AudioFormat.ENCODING_DTS)
            }
            if (settings.dtsHdEnabled && detected.supportedPassthroughCodecs.contains(AudioCodec.DTS_HD)) {
                encodings.add(AudioFormat.ENCODING_DTS_HD)
            }
        }
        val maxChannels = if (settings.passthroughEnabled && detected.isExternalOrHdmi) {
            detected.maxChannelCount.coerceAtLeast(6)
        } else {
            6
        }
        @Suppress("DEPRECATION")
        return AudioCapabilities(encodings.toIntArray(), maxChannels)
    }
}
