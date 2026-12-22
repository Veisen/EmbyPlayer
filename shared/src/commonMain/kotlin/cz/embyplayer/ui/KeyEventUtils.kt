package cz.embyplayer.ui

import androidx.compose.ui.input.key.KeyEvent

/**
 * Returns true when this [KeyEvent] is an OS-generated auto-repeat from a held key
 * (as opposed to a fresh physical press).
 */
expect fun isRepeatKeyEvent(event: KeyEvent): Boolean
