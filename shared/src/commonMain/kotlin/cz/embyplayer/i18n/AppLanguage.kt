package cz.embyplayer.i18n

/**
 * Supported UI languages for EmbyPlayer.
 * Default is [SYSTEM], which follows the OS locale and falls back to [EN].
 */
enum class AppLanguage(
    val code: String,
    val nativeName: String,
    val shortCode: String
) {
    SYSTEM(code = "system", nativeName = "System", shortCode = "AUTO"),
    EN(code = "en", nativeName = "English", shortCode = "EN"),
    CS(code = "cs", nativeName = "Čeština", shortCode = "CS");

    fun resolve(systemCode: String = detectSystemLanguageCode()): AppLanguage {
        if (this != SYSTEM) return this
        val norm = systemCode.trim().lowercase().substringBefore('-').substringBefore('_')
        return when (norm) {
            "cs", "cz" -> CS
            else -> EN
        }
    }

    companion object {
        fun fromCode(code: String?): AppLanguage {
            val norm = code?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.code == norm } ?: SYSTEM
        }
    }
}

expect fun detectSystemLanguageCode(): String
