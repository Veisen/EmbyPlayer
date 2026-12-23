package cz.embyplayer.i18n

import java.util.Locale

actual fun detectSystemLanguageCode(): String =
    runCatching { Locale.getDefault().language.orEmpty() }.getOrDefault("en")
