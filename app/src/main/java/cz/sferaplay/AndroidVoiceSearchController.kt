package cz.sferaplay

import android.Manifest
import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import cz.sferaplay.i18n.AppStringsRegistry
import cz.sferaplay.voice.RecordedVoiceClip
import cz.sferaplay.voice.VoiceSearchController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.sqrt

class AndroidVoiceSearchController(
    private val activity: ComponentActivity
) : VoiceSearchController {

    private companion object {
        const val TAG = "EmbyVoice"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val _statusMessage = MutableStateFlow<String?>(null)
    override val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var pendingOnResult: ((String) -> Unit)? = null
    private var pendingOnAudioReady: ((RecordedVoiceClip) -> Unit)? = null
    private var pendingOnError: ((String) -> Unit)? = null
    private var pendingPermissionToken: Int? = null
    private var pendingPermissionForAudio: Boolean = false
    private var activeToken: Int = 0
    private var speechRecognizer: SpeechRecognizer? = null
    private val isRecordingAudio = AtomicBoolean(false)
    private val finishRecordingRequested = AtomicBoolean(false)

    private val isTvDevice: Boolean by lazy {
        val uiModeManager = activity.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            activity.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }

    private val permissionLauncher: ActivityResultLauncher<String> =
        activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val token = pendingPermissionToken ?: return@registerForActivityResult
            val forAudio = pendingPermissionForAudio
            pendingPermissionToken = null
            pendingPermissionForAudio = false
            if (token != activeToken) return@registerForActivityResult

            if (granted) {
                if (forAudio) {
                    Log.i(TAG, "RECORD_AUDIO granted, starting direct Gemini audio recording")
                    beginAudioRecordLoop(token)
                } else {
                    Log.i(TAG, "RECORD_AUDIO permission granted, starting SpeechRecognizer")
                    startSpeechRecognizer(token)
                }
            } else {
                Log.w(TAG, "RECORD_AUDIO permission denied")
                if (forAudio || isTvDevice) {
                    finishError(token, AppStringsRegistry.current.platform.voiceMicPermissionRequired)
                } else {
                    startIntentFallback(token)
                }
            }
        }

    private val intentLauncher: ActivityResultLauncher<Intent> =
        activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val token = activeToken
            if (pendingOnResult == null && pendingOnError == null) return@registerForActivityResult
            _statusMessage.value = null

            when (result.resultCode) {
                Activity.RESULT_OK -> {
                    val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    val spoken = matches?.firstOrNull()?.trim()
                    if (!spoken.isNullOrBlank()) {
                        finishResult(token, spoken)
                    } else {
                        finishError(token, AppStringsRegistry.current.platform.voiceNotRecognized)
                    }
                }
                Activity.RESULT_CANCELED -> {
                    Log.i(TAG, "RecognizerIntent returned RESULT_CANCELED")
                    finishError(token, "")
                }
                else -> {
                    finishError(token, AppStringsRegistry.current.platform.voiceCancelled)
                }
            }
        }

    override val isSupported: Boolean
        get() {
            if (SpeechRecognizer.isRecognitionAvailable(activity)) return true
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            return intent.resolveActivity(activity.packageManager) != null
        }

    override fun startVoiceSearch(onResult: (String) -> Unit, onError: (String) -> Unit) {
        runOnMain {
            clearSession(cancelRecognizer = true)
            val token = ++activeToken
            pendingOnResult = onResult
            pendingOnError = onError

            // On Android TV / Google TV, Katniss VoiceInputActivity often hangs or returns
            // RESULT_CANCELED to 3rd-party apps. Using SpeechRecognizer directly binds to
            // KatnissRecognitionService (same mechanism as Leanback SearchSupportFragment).
            val shouldUseSpeechRecognizer = isTvDevice && SpeechRecognizer.isRecognitionAvailable(activity)
            if (shouldUseSpeechRecognizer) {
                val hasMicPermission = ContextCompat.checkSelfPermission(
                    activity,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasMicPermission) {
                    startSpeechRecognizer(token)
                } else {
                    Log.i(TAG, "Requesting RECORD_AUDIO permission for TV SpeechRecognizer")
                    _statusMessage.value = AppStringsRegistry.current.platform.voiceGrantMicPrompt
                    pendingPermissionToken = token
                    runCatching {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }.onFailure { err ->
                        Log.w(TAG, "Permission request failed, trying intent fallback", err)
                        pendingPermissionToken = null
                        startIntentFallback(token)
                    }
                }
            } else {
                startIntentFallback(token)
            }
        }
    }

    override val supportsDirectAudioRecording: Boolean = true

    override fun startAudioRecording(
        onAudioReady: (RecordedVoiceClip) -> Unit,
        onError: (String) -> Unit
    ) {
        runOnMain {
            clearSession(cancelRecognizer = true)
            val token = ++activeToken
            pendingOnAudioReady = onAudioReady
            pendingOnError = onError

            val hasMicPermission = ContextCompat.checkSelfPermission(
                activity,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMicPermission) {
                beginAudioRecordLoop(token)
            } else {
                _statusMessage.value = AppStringsRegistry.current.platform.voiceGrantMicPrompt
                pendingPermissionToken = token
                pendingPermissionForAudio = true
                runCatching {
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }.onFailure { err ->
                    pendingPermissionToken = null
                    pendingPermissionForAudio = false
                    finishError(token, err.message ?: AppStringsRegistry.current.platform.voiceMicPermissionRequired)
                }
            }
        }
    }

    override fun finishAudioRecordingIfActive() {
        if (isRecordingAudio.get()) {
            finishRecordingRequested.set(true)
        }
    }

    private fun beginAudioRecordLoop(token: Int) {
        if (token != activeToken) return
        isRecordingAudio.set(true)
        finishRecordingRequested.set(false)
        _statusMessage.value = "Poslouchám pro Gemini AI… mluv (stiskni znovu pro odeslání)"

        thread(name = "SferaGeminiAudioRecord", isDaemon = true) {
            val sampleRate = 16_000
            val channelConfig = AudioFormat.CHANNEL_IN_MONO
            val audioFormat = AudioFormat.ENCODING_PCM_16BIT
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
                .coerceAtLeast(sampleRate / 5 * 2)
            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    channelConfig,
                    audioFormat,
                    minBuf * 2
                )
            }.getOrNull()

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { recorder?.release() }
                isRecordingAudio.set(false)
                runOnMain { finishError(token, AppStringsRegistry.current.platform.voiceErrAudio) }
                return@thread
            }

            val pcmOut = ByteArrayOutputStream()
            val chunk = ByteArray(sampleRate / 10 * 2) // ~100 ms per read
            var speechDetected = false
            var silenceMs = 0L
            var elapsedMs = 0L
            val speechRmsThreshold = 650.0
            val silenceStopMs = 1_200L
            val initialTimeoutMs = 6_000L
            val maxDurationMs = 10_000L

            try {
                recorder.startRecording()
                while (token == activeToken && !finishRecordingRequested.get() && elapsedMs < maxDurationMs) {
                    val read = recorder.read(chunk, 0, chunk.size)
                    if (read <= 0) break
                    pcmOut.write(chunk, 0, read)
                    val chunkMs = (read / 2L) * 1000L / sampleRate
                    elapsedMs += chunkMs

                    var sumSq = 0.0
                    val samples = read / 2
                    var i = 0
                    while (i + 1 < read) {
                        val s = ((chunk[i + 1].toInt() shl 8) or (chunk[i].toInt() and 0xFF)).toShort().toDouble()
                        sumSq += s * s
                        i += 2
                    }
                    val rms = if (samples > 0) sqrt(sumSq / samples) else 0.0
                    if (rms >= speechRmsThreshold) {
                        speechDetected = true
                        silenceMs = 0L
                    } else if (speechDetected) {
                        silenceMs += chunkMs
                        if (silenceMs >= silenceStopMs) break
                    } else if (elapsedMs >= initialTimeoutMs) {
                        break
                    }
                }
            } catch (e: Throwable) {
                Log.w(TAG, "AudioRecord error", e)
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                isRecordingAudio.set(false)
            }

            if (token != activeToken) return@thread
            val pcmBytes = pcmOut.toByteArray()
            if (!speechDetected && !finishRecordingRequested.get() || pcmBytes.size < sampleRate / 4 * 2) {
                runOnMain { finishError(token, AppStringsRegistry.current.platform.voiceErrNoMatch) }
                return@thread
            }

            val wavBytes = wrapPcmAsWav16kMono(pcmBytes)
            runOnMain {
                if (token != activeToken) return@runOnMain
                val cb = pendingOnAudioReady
                clearSession(cancelRecognizer = false)
                cb?.invoke(RecordedVoiceClip(wavBytes, "audio/wav"))
            }
        }
    }

    private fun wrapPcmAsWav16kMono(pcm: ByteArray): ByteArray {
        val sampleRate = 16_000
        val channels = 1
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + pcm.size)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign)
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(pcm.size)
        return header.array() + pcm
    }

    override fun cancelVoiceSearch() {
        runOnMain {
            activeToken++
            finishRecordingRequested.set(true)
            clearSession(cancelRecognizer = true)
        }
    }

    private fun startSpeechRecognizer(token: Int) {
        if (token != activeToken) return
        destroyRecognizer()

        val recognizer = runCatching {
            SpeechRecognizer.createSpeechRecognizer(activity)
        }.getOrElse { err ->
            Log.e(TAG, "Failed to create SpeechRecognizer", err)
            startIntentFallback(token)
            return
        }
        speechRecognizer = recognizer
        _statusMessage.value = AppStringsRegistry.current.platform.voiceListening

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (token != activeToken) return
                Log.i(TAG, "SpeechRecognizer ready for speech")
                _statusMessage.value = AppStringsRegistry.current.platform.voiceSpeakNow
            }

            override fun onBeginningOfSpeech() {
                if (token != activeToken) return
                _statusMessage.value = AppStringsRegistry.current.platform.voiceListening
            }

            override fun onRmsChanged(rmsdB: Float) = Unit

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                if (token != activeToken) return
                _statusMessage.value = AppStringsRegistry.current.platform.voiceProcessing
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (token != activeToken) return
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (!partial.isNullOrBlank()) {
                    _statusMessage.value = AppStringsRegistry.current.platform.voiceRecognizing(partial)
                }
            }

            override fun onResults(results: Bundle?) {
                if (token != activeToken) return
                val spoken = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                Log.i(TAG, "SpeechRecognizer onResults: hasText=${!spoken.isNullOrBlank()}")
                destroyRecognizer()
                if (!spoken.isNullOrBlank()) {
                    finishResult(token, spoken)
                } else {
                    finishError(token, AppStringsRegistry.current.platform.voiceNotRecognized)
                }
            }

            override fun onError(error: Int) {
                if (token != activeToken) return
                val message = mapSpeechError(error)
                Log.w(TAG, "SpeechRecognizer onError=$error ($message)")
                destroyRecognizer()
                finishError(token, message)
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = createRecognizerIntent(includePartialResults = true)
        runCatching {
            Log.i(TAG, "Starting SpeechRecognizer.startListening (lang=${Locale.getDefault().toLanguageTag()})")
            recognizer.startListening(intent)
        }.onFailure { err ->
            Log.e(TAG, "SpeechRecognizer.startListening failed", err)
            destroyRecognizer()
            startIntentFallback(token)
        }
    }

    private fun startIntentFallback(token: Int) {
        if (token != activeToken) return
        _statusMessage.value = null
        val intent = createRecognizerIntent(includePartialResults = false)
        runCatching {
            intentLauncher.launch(intent)
        }.onFailure { err ->
            finishError(
                token,
                AppStringsRegistry.current.platform.voiceUnavailable(
                    err.message ?: AppStringsRegistry.current.common.unknownError
                )
            )
        }
    }

    private fun resolveRecognitionLocaleTag(): String {
        val active = AppStringsRegistry.resolvedLanguage
        return when (active) {
            cz.sferaplay.i18n.AppLanguage.CS -> "cs-CZ"
            cz.sferaplay.i18n.AppLanguage.SK -> "sk-SK"
            cz.sferaplay.i18n.AppLanguage.EN -> Locale.getDefault().takeIf { it.language == "en" }?.toLanguageTag() ?: "en-US"
            cz.sferaplay.i18n.AppLanguage.DE -> "de-DE"
            cz.sferaplay.i18n.AppLanguage.PL -> "pl-PL"
            cz.sferaplay.i18n.AppLanguage.ES -> "es-ES"
            cz.sferaplay.i18n.AppLanguage.FR -> "fr-FR"
            cz.sferaplay.i18n.AppLanguage.UK -> "uk-UA"
            cz.sferaplay.i18n.AppLanguage.RU -> "ru-RU"
            cz.sferaplay.i18n.AppLanguage.SYSTEM -> Locale.getDefault().toLanguageTag()
        }
    }

    private fun createRecognizerIntent(includePartialResults: Boolean): Intent {
        val langTag = resolveRecognitionLocaleTag()
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, activity.packageName)
            putExtra(RecognizerIntent.EXTRA_PROMPT, AppStringsRegistry.current.platform.voicePromptMovieOrSeries)
            if (includePartialResults) {
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
        }
    }

    private fun finishResult(token: Int, text: String) {
        if (token != activeToken) return
        val callback = pendingOnResult
        clearSession(cancelRecognizer = false)
        callback?.invoke(text)
    }

    private fun finishError(token: Int, message: String) {
        if (token != activeToken) return
        val callback = pendingOnError
        clearSession(cancelRecognizer = false)
        callback?.invoke(message)
    }

    private fun clearSession(cancelRecognizer: Boolean) {
        pendingPermissionToken = null
        pendingPermissionForAudio = false
        pendingOnResult = null
        pendingOnAudioReady = null
        pendingOnError = null
        _statusMessage.value = null
        if (cancelRecognizer) {
            destroyRecognizer()
        }
    }

    private fun destroyRecognizer() {
        val existing = speechRecognizer ?: return
        speechRecognizer = null
        runCatching { existing.cancel() }
        runCatching { existing.destroy() }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun mapSpeechError(error: Int): String {
        val p = AppStringsRegistry.current.platform
        return when (error) {
            SpeechRecognizer.ERROR_AUDIO -> p.voiceErrAudio
            SpeechRecognizer.ERROR_CLIENT -> p.voiceErrClient
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> p.voiceErrPermissions
            SpeechRecognizer.ERROR_NETWORK -> p.voiceErrNetwork
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> p.voiceErrNetworkTimeout
            SpeechRecognizer.ERROR_NO_MATCH -> p.voiceErrNoMatch
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> p.voiceErrBusy
            SpeechRecognizer.ERROR_SERVER -> p.voiceErrServer
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> p.voiceErrTimeout
            12 -> p.voiceErrLangUnsupported
            13 -> p.voiceErrLangUnavailable
            else -> p.voiceErrGeneric(error)
        }
    }
}
