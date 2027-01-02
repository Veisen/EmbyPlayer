package cz.sferaplay

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import cz.sferaplay.model.RemoteActionKind

/**
 * Allows SferaPlay to be selected as the system Digital Assistant app on Android TV
 * (RoleManager.ROLE_ASSISTANT / Settings -> Default apps -> Digital assistant app).
 */
class SferaVoiceInteractionService : VoiceInteractionService()

class SferaVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        return SferaVoiceInteractionSession(this)
    }
}

private class SferaVoiceInteractionSession(
    private val serviceContext: Context
) : VoiceInteractionSession(serviceContext) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        hide()
        finish()
        val intent = Intent(serviceContext, MainActivity::class.java).apply {
            action = Intent.ACTION_ASSIST
            putExtra(MainActivity.EXTRA_REMOTE_ACTION, RemoteActionKind.VOICE_SEARCH.id)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        }
        runCatching { serviceContext.startActivity(intent) }
    }
}

/**
 * Minimal RecognitionService entry required by Android's VoiceInteractionServiceInfo parser.
 * Actual voice recognition inside SferaPlay uses the platform SpeechRecognizer directly.
 */
class SferaRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        runCatching { listener?.error(SpeechRecognizer.ERROR_CLIENT) }
    }

    override fun onCancel(listener: Callback?) = Unit

    override fun onStopListening(listener: Callback?) = Unit
}
