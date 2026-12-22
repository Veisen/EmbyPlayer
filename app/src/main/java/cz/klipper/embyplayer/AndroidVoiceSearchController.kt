package cz.klipper.embyplayer

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import cz.klipper.embyplayer.voice.VoiceSearchController
import java.util.Locale

class AndroidVoiceSearchController(
    private val activity: ComponentActivity
) : VoiceSearchController {

    private var pendingOnResult: ((String) -> Unit)? = null
    private var pendingOnError: ((String) -> Unit)? = null

    private val launcher: ActivityResultLauncher<Intent> =
        activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val onResult = pendingOnResult
            val onError = pendingOnError
            pendingOnResult = null
            pendingOnError = null

            when (result.resultCode) {
                Activity.RESULT_OK -> {
                    val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    val spoken = matches?.firstOrNull()?.trim()
                    if (!spoken.isNullOrBlank()) {
                        onResult?.invoke(spoken)
                    } else {
                        onError?.invoke("Nepodařilo se rozpoznat řeč.")
                    }
                }
                Activity.RESULT_CANCELED -> {
                    onError?.invoke("")
                }
                else -> {
                    onError?.invoke("Hlasové vyhledávání bylo přerušeno.")
                }
            }
        }

    override val isSupported: Boolean
        get() {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            return intent.resolveActivity(activity.packageManager) != null
        }

    override fun startVoiceSearch(onResult: (String) -> Unit, onError: (String) -> Unit) {
        pendingOnResult = onResult
        pendingOnError = onError
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Řekněte název filmu nebo seriálu...")
        }
        runCatching {
            launcher.launch(intent)
        }.onFailure { err ->
            pendingOnResult = null
            pendingOnError = null
            onError("Hlasové vyhledávání není dostupné: ${err.message ?: "Chyba"}")
        }
    }
}
