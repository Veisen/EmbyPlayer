package cz.embyplayer.ui

import androidx.compose.ui.input.key.KeyEvent

actual fun isRepeatKeyEvent(event: KeyEvent): Boolean = event.nativeKeyEvent.repeatCount > 0
