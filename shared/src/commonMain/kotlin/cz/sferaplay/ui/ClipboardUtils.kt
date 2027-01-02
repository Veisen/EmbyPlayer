package cz.sferaplay.ui

import androidx.compose.ui.platform.ClipEntry

expect fun createPlainTextClipEntry(text: String): ClipEntry
