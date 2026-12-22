package cz.embyplayer

import android.Manifest
import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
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
import cz.embyplayer.voice.VoiceSearchController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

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
    private var pendingOnError: ((String) -> Unit)? = null
    private var pendingPermissionToken: Int? = null
    private var activeToken: Int = 0
    private var speechRecognizer: SpeechRecognizer? = null

    private val isTvDevice: Boolean by lazy {
        val uiModeManager = activity.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            activity.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }

    private val permissionLauncher: ActivityResultLauncher<String> =
        activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val token = pendingPermissionToken ?: return@registerForActivityResult
            pendingPermissionToken = null
            if (token != activeToken) return@registerForActivityResult

            if (granted) {
                Log.i(TAG, "RECORD_AUDIO permission granted, starting SpeechRecognizer")
                startSpeechRecognizer(token)
            } else {
                Log.w(TAG, "RECORD_AUDIO permission denied")
                if (isTvDevice) {
                    finishError(token, "Pro hlasové zadávání povol přístup k mikrofonu.")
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
                        finishError(token, "Nepodařilo se rozpoznat řeč.")
                    }
                }
                Activity.RESULT_CANCELED -> {
                    Log.i(TAG, "RecognizerIntent returned RESULT_CANCELED")
                    finishError(token, "")
                }
                else -> {
                    finishError(token, "Hlasové vyhledávání bylo přerušeno.")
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
                    _statusMessage.value = "Povol přístup k mikrofonu…"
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

    override fun cancelVoiceSearch() {
        runOnMain {
            activeToken++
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
        _statusMessage.value = "Poslouchám…"

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (token != activeToken) return
                Log.i(TAG, "SpeechRecognizer ready for speech")
                _statusMessage.value = "Mluv teď…"
            }

            override fun onBeginningOfSpeech() {
                if (token != activeToken) return
                _statusMessage.value = "Poslouchám…"
            }

            override fun onRmsChanged(rmsdB: Float) = Unit

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                if (token != activeToken) return
                _statusMessage.value = "Zpracovávám řeč…"
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (token != activeToken) return
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (!partial.isNullOrBlank()) {
                    _statusMessage.value = "Rozpoznávám: „$partial“"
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
                    finishError(token, "Nepodařilo se rozpoznat řeč.")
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
            finishError(token, "Hlasové vyhledávání není dostupné: ${err.message ?: "Chyba"}")
        }
    }

    private fun createRecognizerIntent(includePartialResults: Boolean): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, activity.packageName)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Řekněte název filmu nebo seriálu...")
            if (includePartialResults) {
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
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
        pendingOnResult = null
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

    private fun mapSpeechError(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "Chyba mikrofonu při nahrávání zvuku."
        SpeechRecognizer.ERROR_CLIENT -> "Chyba klienta rozpoznávání řeči."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Chybí oprávnění pro přístup k mikrofonu."
        SpeechRecognizer.ERROR_NETWORK -> "Chyba sítě při rozpoznávání řeči."
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Vypršel časový limit sítě pro rozpoznávání řeči."
        SpeechRecognizer.ERROR_NO_MATCH -> "Nepodařilo se rozpoznat žádný text."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Rozpoznávání řeči je zaneprázdněné, zkus to znovu."
        SpeechRecognizer.ERROR_SERVER -> "Služba rozpoznávání řeči vrátila chybu."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Nebyl zachycen žádný hlas."
        12 -> "Jazyk rozpoznávání řeči není podporován."
        13 -> "Jazyk rozpoznávání řeči není k dispozici."
        else -> "Hlasové vyhledávání selhalo (kód $error)."
    }
}
