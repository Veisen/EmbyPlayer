package cz.klipper.embyplayer.voice

import cz.klipper.embyplayer.model.EmbyItem

sealed interface VoiceAction {
    data object GoHome : VoiceAction
    data object GoBack : VoiceAction
    data object OpenSettings : VoiceAction
    data object OpenSearch : VoiceAction
    data object Logout : VoiceAction
    data object Refresh : VoiceAction

    data class OpenLibraryFiltered(
        val collectionTypeHint: String?,
        val nameHint: String? = null,
        val sortBy: String? = null,
        val onlyFavorites: Boolean? = null,
        val onlyUnwatched: Boolean? = null
    ) : VoiceAction

    data class UpdateCurrentLibraryFilter(
        val sortBy: String? = null,
        val onlyFavorites: Boolean? = null,
        val onlyUnwatched: Boolean? = null,
        val resetAll: Boolean = false
    ) : VoiceAction

    data class PlayFocusedOrSearch(
        val query: String? = null,
        val resumeFromSaved: Boolean = true
    ) : VoiceAction

    data class OpenInfo(val query: String? = null) : VoiceAction
    data class MarkWatched(val watched: Boolean) : VoiceAction
    data object ToggleFavorite : VoiceAction

    // Player controls
    data object PlayerPause : VoiceAction
    data object PlayerResume : VoiceAction
    data object PlayerTogglePlayPause : VoiceAction
    data object PlayerStop : VoiceAction
    data object PlayerNext : VoiceAction
    data class PlayerSeekBy(val deltaMs: Long) : VoiceAction
    data class PlayerSelectAudioLanguage(val langCode: String) : VoiceAction
    data class PlayerSelectSubtitleLanguage(val langCode: String?) : VoiceAction

    data class SearchQuery(val query: String) : VoiceAction
    data class AskAiAssistant(val query: String) : VoiceAction
}

object VoiceCommandProcessor {

    fun parse(
        rawTranscript: String,
        isPlayerActive: Boolean,
        libraries: List<EmbyItem>,
        isInLibraryScreen: Boolean,
        alwaysUseAi: Boolean = false
    ): VoiceAction {
        val trimmed = rawTranscript.trim()
        val norm = normalizeCzech(trimmed)

        if (norm.isBlank()) return VoiceAction.OpenSearch

        // 1. Player-specific commands when video is playing
        if (isPlayerActive) {
            parsePlayerCommand(norm)?.let { return it }
        }

        // 2. Global navigation & system commands
        if (norm in setOf("domu", "hlavni obrazovka", "hlavni stranka", "uvod", "home", "na zacatek")) {
            return VoiceAction.GoHome
        }
        if (norm in setOf("zpet", "zavrit", "navrat", "back", "vrat se", "zpatky", "predchozi")) {
            return VoiceAction.GoBack
        }
        if (norm in setOf("nastaveni", "predvolby", "settings")) {
            return VoiceAction.OpenSettings
        }
        if (norm in setOf("zmenit uzivatele", "prepni uzivatele", "odhlasit", "odhlasit se", "logout")) {
            return VoiceAction.Logout
        }
        if (norm in setOf("obnovit", "aktualizovat", "obnov", "aktualizuj", "refresh")) {
            return VoiceAction.Refresh
        }
        if (norm in setOf("hledat", "vyhledavani", "vyhledat", "najit", "search")) {
            return VoiceAction.OpenSearch
        }

        // If user enabled "always AI" or the utterance is conversational / descriptive / plot-based,
        // send directly to AI Assistant instead of rigid keyword shortcuts.
        if (alwaysUseAi || isConversationalOrPlotQuery(norm)) {
            return VoiceAction.AskAiAssistant(trimmed)
        }

        // 3. Explicit playback commands ("přehrát ...", "pusť ...", "spustit ...")
        val genericPlayTargets = setOf(
            "film", "filmy", "serial", "serialy", "epizoda", "epizodu",
            "toto", "tohle", "vybrane", "vybrany", "rozkliknute", "rozkoukanou", "rozkoukané"
        )
        val playPrefixes = listOf(
            "prehrat od zacatku ", "pustit od zacatku ", "pust od zacatku ", "spustit od zacatku ",
            "prehraj od zacatku ", "od zacatku ",
            "prehrat film ", "prehrat serial ", "prehrat epizodu ",
            "prehrat ", "prehraj ", "pustit ", "pust ", "spustit ", "spust ", "play "
        )
        for (prefix in playPrefixes) {
            if (norm.startsWith(prefix)) {
                val rest = extractOriginalRemainder(trimmed, prefix.trim().split(" ").size)
                val restNorm = normalizeCzech(rest)
                if (restNorm.startsWith("nejak") || restNorm.startsWith("neco") ||
                    containsAny(restNorm, " kde ", " o ", " s dejem", " z vesmiru")
                ) {
                    return VoiceAction.AskAiAssistant(trimmed)
                }
                val fromBeginning = prefix.contains("zacatku")
                val targetQuery = if (restNorm.isBlank() || restNorm in genericPlayTargets) null else rest
                return VoiceAction.PlayFocusedOrSearch(
                    query = targetQuery,
                    resumeFromSaved = !fromBeginning
                )
            }
        }
        if (norm in setOf("prehrat", "prehraj", "pust", "pustit", "spustit", "spust", "play", "pokracovat")) {
            return VoiceAction.PlayFocusedOrSearch(query = null, resumeFromSaved = true)
        }
        if (norm in setOf("prehrat od zacatku", "od zacatku")) {
            return VoiceAction.PlayFocusedOrSearch(query = null, resumeFromSaved = false)
        }

        // 4. Info / Watched / Favorite commands
        val infoPrefixes = listOf("informace o ", "podrobnosti o ", "detail ", "info o ", "ukaz informace ")
        for (prefix in infoPrefixes) {
            if (norm.startsWith(prefix)) {
                val rest = extractOriginalRemainder(trimmed, prefix.trim().split(" ").size)
                return VoiceAction.OpenInfo(query = rest.takeIf { it.isNotBlank() })
            }
        }
        if (norm in setOf("informace", "podrobne informace", "podrobnosti", "detail", "info")) {
            return VoiceAction.OpenInfo(query = null)
        }
        if (norm in setOf("oznacit jako shlednute", "oznac jako shlednute", "shlednuto", "videl jsem")) {
            return VoiceAction.MarkWatched(true)
        }
        if (norm in setOf("oznacit jako neshlednute", "oznac jako neshlednute", "neshlednuto", "nevidel jsem")) {
            return VoiceAction.MarkWatched(false)
        }
        if (norm in setOf("pridat do oblibenych", "odebrat z oblibenych", "oblibit")) {
            return VoiceAction.ToggleFavorite
        }

        // 5. Library / Category / Sort / Filter navigation commands
        val wantsNew = containsAny(norm, "nove", "novy", "novych", "nejnovejsi", "nedavno pridane", "pridane")
        val wantsBest = containsAny(norm, "nejlepsi", "nejlepe hodnocene", "hodnoceni", "top")
        val wantsUnwatched = containsAny(norm, "neshlednute", "nevidene", "nerozkoukane")
        val wantsFavorites = containsAny(norm, "oblibene", "oblibeny")
        val wantsMovies = containsAny(norm, "filmy", "film", "filmu", "movies")
        val wantsSeries = containsAny(norm, "serialy", "serial", "serialu", "tv shows", "shows")
        val wantsMusic = containsAny(norm, "hudba", "hudbu", "pisnicky", "music")
        val wantsResetFilter = containsAny(norm, "zrusit filtr", "zrus filtry", "vsechny filmy", "vsechny serialy", "vsechno")

        val sortHint = when {
            wantsNew -> "DateCreated"
            wantsBest -> "CommunityRating"
            containsAny(norm, "podle roku", "roku vydani") -> "PremiereDate"
            containsAny(norm, "podle nazvu", "abecedy", "abecedne") -> "SortName"
            else -> null
        }

        // Match specific library name FIRST (so "filmy pohádky" or "tv seriály dokumenty"
        // wins over generic "filmy" or "tv seriály").
        val fillerTokens = setOf(
            "otevri", "jdi", "do", "ukaz", "zobraz", "nove", "novy", "novych", "nejnovejsi",
            "nejlepsi", "top", "oblibene", "neshlednute", "nevidene", "podle", "nazvu",
            "roku", "hodnoceni", "pridane", "nedavno"
        )
        val cleanTokens = norm.split(" ").filter { it.isNotBlank() && it !in fillerTokens }.toSet()
        val bestLibMatch = libraries
            .mapNotNull { lib ->
                val libNorm = normalizeCzech(lib.name)
                if (libNorm.isBlank()) return@mapNotNull null
                val libTokens = libNorm.split(" ").filter { it.isNotBlank() }.toSet()
                val overlap = cleanTokens.intersect(libTokens).size
                val exactClean = cleanTokens.isNotEmpty() && cleanTokens.joinToString(" ") == libNorm
                val score = when {
                    norm == libNorm || exactClean -> 1000 + libTokens.size
                    libTokens.isNotEmpty() && cleanTokens.containsAll(libTokens) -> 500 + libTokens.size * 10
                    overlap > 0 && overlap == cleanTokens.size -> 200 + overlap * 10 - (libTokens.size - overlap)
                    norm.contains(libNorm) -> 100 + libNorm.length
                    else -> 0
                }
                if (score > 0) lib to score else null
            }
            .maxByOrNull { it.second }
            ?.first

        if (bestLibMatch != null) {
            return VoiceAction.OpenLibraryFiltered(
                collectionTypeHint = bestLibMatch.collectionType,
                nameHint = bestLibMatch.name,
                sortBy = sortHint,
                onlyFavorites = if (wantsFavorites) true else if (wantsResetFilter) false else null,
                onlyUnwatched = if (wantsUnwatched) true else if (wantsResetFilter) false else null
            )
        }

        if (wantsMovies) {
            return VoiceAction.OpenLibraryFiltered(
                collectionTypeHint = "movies",
                sortBy = sortHint,
                onlyFavorites = if (wantsFavorites) true else if (wantsResetFilter) false else null,
                onlyUnwatched = if (wantsUnwatched) true else if (wantsResetFilter) false else null
            )
        }
        if (wantsSeries) {
            return VoiceAction.OpenLibraryFiltered(
                collectionTypeHint = "tvshows",
                sortBy = sortHint,
                onlyFavorites = if (wantsFavorites) true else if (wantsResetFilter) false else null,
                onlyUnwatched = if (wantsUnwatched) true else if (wantsResetFilter) false else null
            )
        }
        if (wantsMusic) {
            return VoiceAction.OpenLibraryFiltered(
                collectionTypeHint = "music",
                sortBy = sortHint
            )
        }

        if (isInLibraryScreen && (sortHint != null || wantsFavorites || wantsUnwatched || wantsResetFilter)) {
            return VoiceAction.UpdateCurrentLibraryFilter(
                sortBy = sortHint,
                onlyFavorites = if (wantsFavorites) true else null,
                onlyUnwatched = if (wantsUnwatched) true else null,
                resetAll = wantsResetFilter
            )
        }

        if (wantsFavorites && !norm.contains(" ")) {
            return VoiceAction.OpenLibraryFiltered(collectionTypeHint = "movies", onlyFavorites = true)
        }
        if (wantsUnwatched) {
            return VoiceAction.OpenLibraryFiltered(collectionTypeHint = "movies", onlyUnwatched = true)
        }

        // 6. Explicit search prefixes ("najdi <název>", "vyhledej <název>")
        val searchPrefixes = listOf("najdi ", "vyhledej ", "hledej ", "hledat ", "search ")
        for (prefix in searchPrefixes) {
            if (norm.startsWith(prefix)) {
                val rest = extractOriginalRemainder(trimmed, 1)
                return if (rest.isNotBlank()) VoiceAction.SearchQuery(rest) else VoiceAction.OpenSearch
            }
        }

        // Multi-word natural language sentences are handled intelligently by the AI Assistant
        val wordCount = norm.split(" ").count { it.isNotBlank() }
        if (wordCount >= 4) {
            return VoiceAction.AskAiAssistant(trimmed)
        }

        return VoiceAction.SearchQuery(trimmed)
    }

    private fun isConversationalOrPlotQuery(norm: String): Boolean {
        val conversationalPhrases = listOf(
            "chtel bych", "chtela bych", "chci videt", "doporuc", "navrhni", "porad",
            "mam chut", "hledam neco", "najdi mi", "co bych", "jaky film", "jaky serial",
            "jakou pohadku", "neco o ", "neco s ", "neco kde ", "s dejem", "s tematem",
            "o cem je", "podobn", "film o ", "film kde ", "film s ", "filmy o ", "filmy kde ",
            "serial o ", "serial kde ", "serial s ", "serialy o ", "serialy kde ",
            "nejaky film", "nejakou", "nejakej", "nejaky serial", "neco vtipn", "neco akcn",
            "neco strasideln", "neco napinav", "neco z ", "kde hraje", "co tam mate",
            "co mate na", "asistent", "ai "
        )
        return conversationalPhrases.any { norm.contains(it) }
    }

    private fun parsePlayerCommand(norm: String): VoiceAction? {
        return when {
            norm in setOf("pauza", "pozastavit", "pause", "zastav na chvili") -> VoiceAction.PlayerPause
            norm in setOf("pokracuj", "pokracovat", "prehrat", "play", "spust") -> VoiceAction.PlayerResume
            norm in setOf("stop", "zastavit", "ukoncit", "zavrit", "zpet", "konec") -> VoiceAction.PlayerStop
            norm in setOf("dalsi", "dalsi epizoda", "dalsi dil", "preskocit", "next") -> VoiceAction.PlayerNext
            containsAny(norm, "dopredu", "vpred", "preskoc dopredu", "pretoc dopredu") -> {
                val sec = extractSeconds(norm, defaultSeconds = 30L)
                VoiceAction.PlayerSeekBy(sec * 1000L)
            }
            containsAny(norm, "dozadu", "zpatky", "zpet", "pretoc zpatky", "pretoc dozadu") -> {
                val sec = extractSeconds(norm, defaultSeconds = 15L)
                VoiceAction.PlayerSeekBy(-sec * 1000L)
            }
            containsAny(norm, "vypni titulky", "vypnout titulky", "bez titulku", "skryj titulky") -> {
                VoiceAction.PlayerSelectSubtitleLanguage(null)
            }
            containsAny(norm, "titulky") -> {
                val lang = extractLanguageCode(norm)
                if (lang != null) VoiceAction.PlayerSelectSubtitleLanguage(lang) else null
            }
            containsAny(norm, "zvuk", "dabing", "stopa", "jazyk") -> {
                val lang = extractLanguageCode(norm)
                if (lang != null) VoiceAction.PlayerSelectAudioLanguage(lang) else null
            }
            else -> null
        }
    }

    private fun extractSeconds(norm: String, defaultSeconds: Long): Long {
        val number = Regex("""\d+""").find(norm)?.value?.toLongOrNull() ?: return defaultSeconds
        return if (containsAny(norm, "minut", "minuty", "minuta")) {
            number * 60L
        } else {
            number
        }
    }

    private fun extractLanguageCode(norm: String): String? = when {
        containsAny(norm, "cesk", "cestin") -> "ces"
        containsAny(norm, "sloven") -> "slk"
        containsAny(norm, "anglic") -> "eng"
        containsAny(norm, "nemec") -> "deu"
        containsAny(norm, "polsk") -> "pol"
        containsAny(norm, "francouz") -> "fra"
        containsAny(norm, "spanel") -> "spa"
        containsAny(norm, "japon") -> "jpn"
        containsAny(norm, "rusk") -> "rus"
        else -> null
    }

    private fun extractOriginalRemainder(original: String, dropWords: Int): String {
        val parts = original.trim().split(Regex("\\s+"))
        return if (parts.size > dropWords) parts.drop(dropWords).joinToString(" ").trim() else ""
    }

    private fun containsAny(haystack: String, vararg needles: String): Boolean =
        needles.any { haystack.contains(it) }

    fun normalizeCzech(input: String): String {
        val map = mapOf(
            'á' to 'a', 'č' to 'c', 'ď' to 'd', 'é' to 'e', 'ě' to 'e',
            'í' to 'i', 'ň' to 'n', 'ó' to 'o', 'ř' to 'r', 'š' to 's',
            'ť' to 't', 'ú' to 'u', 'ů' to 'u', 'ý' to 'y', 'ž' to 'z',
            'ä' to 'a', 'ë' to 'e', 'ï' to 'i', 'ö' to 'o', 'ü' to 'u',
            'ĺ' to 'l', 'ľ' to 'l', 'ŕ' to 'r', 'ô' to 'o'
        )
        val sb = StringBuilder(input.length)
        var lastWasSpace = true
        for (ch in input.lowercase()) {
            val mapped = map[ch] ?: ch
            if (mapped.isLetterOrDigit()) {
                sb.append(mapped)
                lastWasSpace = false
            } else if (mapped.isWhitespace() && !lastWasSpace) {
                sb.append(' ')
                lastWasSpace = true
            }
        }
        return sb.toString().trim()
    }
}
