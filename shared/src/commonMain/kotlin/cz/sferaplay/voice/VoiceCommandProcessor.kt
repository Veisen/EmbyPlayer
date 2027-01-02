package cz.sferaplay.voice

import cz.sferaplay.model.EmbyItem

sealed interface VoiceAction {
    data object GoHome : VoiceAction
    data object GoBack : VoiceAction
    data class OpenSettings(val categoryHint: String? = null) : VoiceAction
    data object OpenSearch : VoiceAction
    data object OpenWeather : VoiceAction
    data class OpenYouTube(val query: String? = null) : VoiceAction
    data object OpenFileManager : VoiceAction
    data object OpenApps : VoiceAction
    data object OpenFavorites : VoiceAction
    data object OpenServerAdmin : VoiceAction
    data object OpenSystemControls : VoiceAction
    data object Logout : VoiceAction
    data object Refresh : VoiceAction

    data class OpenLibraryFiltered(
        val collectionTypeHint: String?,
        val nameHint: String? = null,
        val sortBy: String? = null,
        val onlyFavorites: Boolean? = null,
        val onlyUnwatched: Boolean? = null,
        val filterPreset: String? = null
    ) : VoiceAction

    data class UpdateCurrentLibraryFilter(
        val sortBy: String? = null,
        val onlyFavorites: Boolean? = null,
        val onlyUnwatched: Boolean? = null,
        val resetAll: Boolean = false
    ) : VoiceAction

    data class PlayFocusedOrSearch(
        val query: String? = null,
        val resumeFromSaved: Boolean = true,
        val mediaTypeHint: String? = null,
        val seasonNumber: Int? = null,
        val episodeNumber: Int? = null
    ) : VoiceAction

    data class OpenItem(
        val query: String,
        val mediaTypeHint: String? = null,
        val seasonNumber: Int? = null,
        val episodeNumber: Int? = null,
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

    data class SearchQuery(
        val query: String,
        val mediaTypeHint: String? = null
    ) : VoiceAction
    data class SearchByPerson(
        val personQuery: String,
        val mediaTypeHint: String? = null,
        val roleHint: String? = null
    ) : VoiceAction
    data class SearchFiltered(
        val mediaTypeHint: String? = null,
        val genreKeys: List<String> = emptyList(),
        val years: List<Int> = emptyList(),
        val minRating: Double? = null,
        val minRuntimeMinutes: Int? = null,
        val maxRuntimeMinutes: Int? = null,
        val qualityHint: String? = null,
        val studioHint: String? = null,
        val tagHints: List<String> = emptyList(),
        val audioLangHint: String? = null,
        val subtitleLangHint: String? = null,
        val hasSubtitles: Boolean? = null,
        val sortBy: String? = null,
        val sortOrder: String = "Descending",
        val onlyFavorites: Boolean? = null,
        val onlyUnwatched: Boolean? = null,
        val onlyWatched: Boolean? = null,
        val onlyResumable: Boolean? = null,
        val personQuery: String? = null,
        val roleHint: String? = null,
        val displayLabel: String = ""
    ) : VoiceAction
    data class SearchSimilar(
        val referenceTitle: String,
        val mediaTypeHint: String? = null
    ) : VoiceAction
    data class SwitchServer(
        val serverQuery: String
    ) : VoiceAction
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

        // 2. Global navigation & system commands (all 9 UI languages + natural Czech/Slovak phrases & STT typos)
        val normHomeCheck = norm
            .replace("doomu", "domu")
            .replace("domoo", "domu")
            .replace("doumu", "domu")
            .replace("domuv", "domu")
            .replace("domun", "domu")
            .replace("do omu", "domu")
            .replace("do mu", "domu")
            .replace("dom u", "domu")
            .replace("domů", "domu")
        if (norm in HOME_COMMANDS || normHomeCheck in HOME_COMMANDS ||
            containsAny(
                normHomeCheck,
                "jdi domu", "bez domu", "skoc domu", "vrat se domu", "pojd domu", "jdeme domu",
                "chci domu", "chci jit domu", "prepni domu", "prejdi domu", "prepnout domu",
                "zpet domu", "zpatky domu", "odjed domu", "zajdi domu", "na domovskou",
                "domovska obrazovka", "domovska stranka", "uvodni obrazovka", "uvodni stranka",
                "na uvod", "ukaz uvod", "na hlavni stranku", "na hlavni obrazovku", "na hlavni",
                "hlavni menu", "hlavni panel", "na zacatek", "zavri vse",
                "go home", "take me home", "back home", "return home"
            )
        ) return VoiceAction.GoHome
        if (norm in BACK_COMMANDS || containsAny(norm, "o krok zpet", "vrat se zpet", "vrat me zpet", "zpatky o krok")) {
            return VoiceAction.GoBack
        }
        if (norm in SETTINGS_COMMANDS) return VoiceAction.OpenSettings()
        if (norm in LOGOUT_COMMANDS || containsAny(norm, "zmenit profil", "prepni profil", "prepnout profil", "prepni uzivatele", "zmenit uzivatele", "chci se odhlasit")) {
            return VoiceAction.Logout
        }
        if (norm in REFRESH_COMMANDS || containsAny(norm, "znovu nacist", "nacti znovu", "aktualizuj knihovnu", "obnov knihovnu", "obnov stranku")) {
            return VoiceAction.Refresh
        }
        if (norm in SEARCH_COMMANDS || containsAny(norm, "otevri vyhledavani", "jdi do vyhledavani", "jdi do hledani", "otevri hledani", "chci hledat", "chci vyhledavat")) {
            return VoiceAction.OpenSearch
        }

        // Prevent "pusť film o počasí" / "jdi na film Počasí" / "najdi film nastavení" from hijacking into Weather/Settings,
        // while keeping "ukaž počasí" / "ukaž nastavení zvuku" / "ukaž aplikace" working.
        val isExplicitMediaPlayOrSearch = PLAY_PREFIXES.any { norm.startsWith(it) } ||
            ((SEARCH_PREFIXES.any { norm.startsWith(it) } || OPEN_ITEM_PREFIXES.any { norm.startsWith(it) }) &&
                (containsAny(norm, *MOVIE_KEYWORDS) || containsAny(norm, *SERIES_KEYWORDS) || containsAny(norm, *COLLECTION_KEYWORDS)))
        val mentionsYouTube = containsAny(norm, "youtube", "joutub", "jutub", "yuotube", "you tube")

        // Natural app-wide navigation ("jdi do počasí", "otevři youtube", "jdi do nastavení", ...)
        if (!isExplicitMediaPlayOrSearch || mentionsYouTube) {
            parseAppNavigationCommand(norm)?.let { return it }
        }

        // Switch server ("přepni na server Doma", "přepni server Jellyfin", "switch server to Home")
        parseSwitchServerCommand(trimmed, norm)?.let { return it }

        // Similar titles ("najdi filmy podobné Matrixu", "něco podobného jako Interstellar")
        if (!alwaysUseAi) {
            parseSimilarSearch(trimmed, norm)?.let { return it }
        }

        // Universal structured filter search (genre + year/decade + rating + runtime + quality + studio + tags + audio/subtitles + optional actor/director)
        // e.g. "najdi filmy žánru scifi", "nejlepší sci-fi filmy z roku 2024", "akční filmy s Brucem Willisem", "filmy podle skutečné události"
        if (!alwaysUseAi) {
            parseFilteredSearch(trimmed, norm, libraries)?.let { return it }
        }

        // Person / actor / director search ("najdi filmy s hercem steavenem segalem", "filmy od režiséra Nolana")
        if (!alwaysUseAi) {
            parsePersonSearch(trimmed, norm)?.let { return it }
        }

        // If user enabled "always AI" or the utterance is conversational / descriptive / plot-based,
        // send directly to AI Assistant instead of rigid keyword shortcuts.
        if (alwaysUseAi || isConversationalOrPlotQuery(norm)) {
            return VoiceAction.AskAiAssistant(trimmed)
        }

        // 3. Explicit playback / open-title commands (all 9 languages)
        for (prefix in PLAY_PREFIXES) {
            if (norm.startsWith(prefix)) {
                val rawRest = extractOriginalRemainder(trimmed, prefix.trim().split(" ").size)
                val parsed = parsePlayTarget(prefix, rawRest)
                val restNorm = normalizeCzech(parsed.cleanQuery)
                if (isConversationalRest(restNorm)) {
                    return VoiceAction.AskAiAssistant(trimmed)
                }
                val fromBeginning = FROM_START_MARKERS.any { prefix.contains(it) }
                val targetQuery = if (restNorm.isBlank() || restNorm in GENERIC_PLAY_TARGETS) null else parsed.cleanQuery
                return VoiceAction.PlayFocusedOrSearch(
                    query = targetQuery,
                    resumeFromSaved = !fromBeginning,
                    mediaTypeHint = parsed.mediaTypeHint,
                    seasonNumber = parsed.seasonNumber,
                    episodeNumber = parsed.episodeNumber
                )
            }
        }
        if (norm in PLAY_EXACT_COMMANDS) {
            return VoiceAction.PlayFocusedOrSearch(query = null, resumeFromSaved = true)
        }
        if (norm in PLAY_FROM_START_EXACT_COMMANDS) {
            return VoiceAction.PlayFocusedOrSearch(query = null, resumeFromSaved = false)
        }

        // 4. Info / Watched / Favorite commands
        for (prefix in INFO_PREFIXES) {
            if (norm.startsWith(prefix)) {
                val rest = extractOriginalRemainder(trimmed, prefix.trim().split(" ").size)
                return VoiceAction.OpenInfo(query = rest.takeIf { it.isNotBlank() })
            }
        }
        if (norm in INFO_EXACT_COMMANDS) return VoiceAction.OpenInfo(query = null)
        if (norm in MARK_WATCHED_COMMANDS) return VoiceAction.MarkWatched(true)
        if (norm in MARK_UNWATCHED_COMMANDS) return VoiceAction.MarkWatched(false)
        if (norm in TOGGLE_FAVORITE_COMMANDS) return VoiceAction.ToggleFavorite

        // 5. Explicit search prefixes BEFORE library keyword matching
        // ("najdi seriál Harry Potter" must search for Series "Harry Potter", NOT open all Series!)
        for (prefix in SEARCH_PREFIXES) {
            if (norm.startsWith(prefix)) {
                val rawRest = extractOriginalRemainder(trimmed, prefix.trim().split(" ").size)
                val parsed = parsePlayTarget(prefix, rawRest)
                val restNorm = normalizeCzech(parsed.cleanQuery)
                val isOnlyFilterOrLib = restNorm.isBlank() ||
                    hasOnlyLibraryOrFilterWords(restNorm, libraries)
                if (!isOnlyFilterOrLib) {
                    return VoiceAction.SearchQuery(
                        query = parsed.cleanQuery,
                        mediaTypeHint = parsed.mediaTypeHint
                    )
                }
                break
            }
        }

        // 5b. Explicit "go to / open" a specific title ("jdi na seriál Harry Potter",
        // "otevři kolekci Harry Potter", "jdi na seriál Živí mrtví 5 série")
        // -> open that item directly (series seasons / collection / movie detail),
        // while "jdi na filmy" / "otevři nové filmy pohádky" falls through to section 6 libraries!
        for (prefix in OPEN_ITEM_PREFIXES) {
            if (norm.startsWith(prefix)) {
                val rawRest = extractOriginalRemainder(trimmed, prefix.trim().split(" ").size)
                val parsed = parsePlayTarget(prefix, rawRest)
                val restNorm = normalizeCzech(parsed.cleanQuery)
                val isOnlyFilterOrLib = restNorm.isBlank() ||
                    hasOnlyLibraryOrFilterWords(restNorm, libraries)
                if (!isOnlyFilterOrLib) {
                    return VoiceAction.OpenItem(
                        query = parsed.cleanQuery,
                        mediaTypeHint = parsed.mediaTypeHint,
                        seasonNumber = parsed.seasonNumber,
                        episodeNumber = parsed.episodeNumber
                    )
                }
                break
            }
        }

        // 6. Library / Category / Sort / Filter navigation commands
        val wantsNew = containsAny(norm, *NEW_KEYWORDS)
        val wantsBest = containsAny(norm, *BEST_KEYWORDS)
        val wantsUnwatched = containsAny(norm, *UNWATCHED_KEYWORDS)
        val wantsInProgress = containsAny(norm, *IN_PROGRESS_KEYWORDS)
        val wantsFavorites = containsAny(norm, *FAVORITE_KEYWORDS)
        val wantsGenres = containsAny(norm, *GENRE_NAV_KEYWORDS)
        val wantsYears = containsAny(norm, *SORT_YEAR_KEYWORDS)
        val wantsRatings = containsAny(norm, *RATING_NAV_KEYWORDS)
        val wantsMovies = containsAny(norm, *MOVIE_KEYWORDS)
        val wantsSeries = containsAny(norm, *SERIES_KEYWORDS)
        val wantsCollections = containsAny(norm, *COLLECTION_KEYWORDS)
        val wantsMusic = containsAny(norm, *MUSIC_KEYWORDS)
        val wantsPlaylists = containsAny(norm, *PLAYLIST_KEYWORDS)
        val wantsHomeVideos = containsAny(norm, *HOME_VIDEO_KEYWORDS)
        val wantsResetFilter = containsAny(norm, *RESET_FILTER_KEYWORDS)

        val sortHint = when {
            wantsNew -> "DateCreated"
            wantsBest || wantsRatings -> "CommunityRating"
            wantsYears -> "PremiereDate"
            containsAny(norm, *SORT_NAME_KEYWORDS) -> "SortName"
            else -> null
        }

        val presetHint = when {
            wantsGenres -> "GENRES"
            wantsYears -> "YEARS"
            wantsRatings -> "RATINGS"
            wantsInProgress -> "IN_PROGRESS"
            wantsUnwatched -> "UNWATCHED"
            wantsFavorites -> "FAVORITES"
            else -> null
        }

        val onlyLibWords = hasOnlyLibraryOrFilterWords(norm, libraries)
        val cleanTokens = norm.split(" ").filter { it.isNotBlank() && it !in LIBRARY_FILLER_TOKENS }.toSet()
        val bestLibMatch = if (onlyLibWords) {
            libraries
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
        } else {
            null
        }

        if (bestLibMatch != null) {
            return VoiceAction.OpenLibraryFiltered(
                collectionTypeHint = bestLibMatch.collectionType,
                nameHint = bestLibMatch.name,
                sortBy = sortHint,
                onlyFavorites = if (wantsFavorites) true else if (wantsResetFilter) false else null,
                onlyUnwatched = if (wantsUnwatched) true else if (wantsResetFilter) false else null,
                filterPreset = presetHint
            )
        }

        if (onlyLibWords && wantsCollections) {
            return VoiceAction.OpenLibraryFiltered(
                collectionTypeHint = "boxsets",
                sortBy = sortHint,
                onlyFavorites = if (wantsFavorites) true else if (wantsResetFilter) false else null,
                onlyUnwatched = if (wantsUnwatched) true else if (wantsResetFilter) false else null,
                filterPreset = presetHint
            )
        }
        if (onlyLibWords && wantsMovies) {
            return VoiceAction.OpenLibraryFiltered(
                collectionTypeHint = "movies",
                sortBy = sortHint,
                onlyFavorites = if (wantsFavorites) true else if (wantsResetFilter) false else null,
                onlyUnwatched = if (wantsUnwatched) true else if (wantsResetFilter) false else null,
                filterPreset = presetHint
            )
        }
        if (onlyLibWords && wantsSeries) {
            return VoiceAction.OpenLibraryFiltered(
                collectionTypeHint = "tvshows",
                sortBy = sortHint,
                onlyFavorites = if (wantsFavorites) true else if (wantsResetFilter) false else null,
                onlyUnwatched = if (wantsUnwatched) true else if (wantsResetFilter) false else null,
                filterPreset = presetHint
            )
        }
        if (onlyLibWords && wantsMusic) {
            return VoiceAction.OpenLibraryFiltered(
                collectionTypeHint = "music",
                sortBy = sortHint,
                filterPreset = presetHint
            )
        }
        if (onlyLibWords && wantsPlaylists) {
            return VoiceAction.OpenLibraryFiltered(
                collectionTypeHint = "playlists",
                sortBy = sortHint
            )
        }
        if (onlyLibWords && wantsHomeVideos) {
            return VoiceAction.OpenLibraryFiltered(
                collectionTypeHint = "homevideos",
                sortBy = sortHint
            )
        }

        // Preset navigation without specifying Movies/Series (e.g. "jdi na žánry", "rozkoukané", "podle roku")
        if (onlyLibWords && (wantsGenres || wantsInProgress || wantsYears || wantsRatings) && !isInLibraryScreen) {
            return VoiceAction.OpenLibraryFiltered(
                collectionTypeHint = "movies",
                sortBy = sortHint,
                onlyFavorites = if (wantsFavorites) true else null,
                onlyUnwatched = if (wantsUnwatched) true else null,
                filterPreset = presetHint
            )
        }

        if (!onlyLibWords && (wantsMovies || wantsSeries || wantsCollections)) {
            val parsed = parsePlayTarget("", trimmed)
            if (parsed.cleanQuery.isNotBlank()) {
                val inferredType = parsed.mediaTypeHint ?: when {
                    wantsCollections -> "BoxSet"
                    wantsSeries -> "Series"
                    else -> "Movie"
                }
                return VoiceAction.SearchQuery(
                    query = parsed.cleanQuery,
                    mediaTypeHint = inferredType
                )
            }
        }

        if (isInLibraryScreen && onlyLibWords && (sortHint != null || wantsFavorites || wantsUnwatched || wantsResetFilter)) {
            return VoiceAction.UpdateCurrentLibraryFilter(
                sortBy = sortHint,
                onlyFavorites = if (wantsFavorites) true else null,
                onlyUnwatched = if (wantsUnwatched) true else null,
                resetAll = wantsResetFilter
            )
        }

        if (wantsFavorites && !norm.contains(" ")) {
            return VoiceAction.OpenLibraryFiltered(collectionTypeHint = "movies", onlyFavorites = true, filterPreset = "FAVORITES")
        }
        if (wantsUnwatched && !norm.contains(" ")) {
            return VoiceAction.OpenLibraryFiltered(collectionTypeHint = "movies", onlyUnwatched = true, filterPreset = "UNWATCHED")
        }
        if (wantsInProgress && !norm.contains(" ")) {
            return VoiceAction.OpenLibraryFiltered(collectionTypeHint = "movies", filterPreset = "IN_PROGRESS")
        }

        // Multi-word natural language sentences are handled intelligently by the AI Assistant
        val wordCount = norm.split(" ").count { it.isNotBlank() }
        if (wordCount >= 4) {
            return VoiceAction.AskAiAssistant(trimmed)
        }

        return VoiceAction.SearchQuery(trimmed)
    }

    private fun hasOnlyLibraryOrFilterWords(norm: String, libraries: List<EmbyItem>): Boolean {
        val knownWords = buildSet {
            addAll(LIBRARY_FILLER_TOKENS)
            NEW_KEYWORDS.forEach { addAll(it.split(" ")) }
            BEST_KEYWORDS.forEach { addAll(it.split(" ")) }
            UNWATCHED_KEYWORDS.forEach { addAll(it.split(" ")) }
            IN_PROGRESS_KEYWORDS.forEach { addAll(it.split(" ")) }
            FAVORITE_KEYWORDS.forEach { addAll(it.split(" ")) }
            GENRE_NAV_KEYWORDS.forEach { addAll(it.split(" ")) }
            RATING_NAV_KEYWORDS.forEach { addAll(it.split(" ")) }
            MOVIE_KEYWORDS.forEach { addAll(it.split(" ")) }
            SERIES_KEYWORDS.forEach { addAll(it.split(" ")) }
            COLLECTION_KEYWORDS.forEach { addAll(it.split(" ")) }
            MUSIC_KEYWORDS.forEach { addAll(it.split(" ")) }
            PLAYLIST_KEYWORDS.forEach { addAll(it.split(" ")) }
            HOME_VIDEO_KEYWORDS.forEach { addAll(it.split(" ")) }
            RESET_FILTER_KEYWORDS.forEach { addAll(it.split(" ")) }
            SORT_YEAR_KEYWORDS.forEach { addAll(it.split(" ")) }
            SORT_NAME_KEYWORDS.forEach { addAll(it.split(" ")) }
            SEARCH_PREFIXES.forEach { addAll(it.trim().split(" ")) }
            libraries.forEach { lib -> addAll(normalizeCzech(lib.name).split(" ")) }
        }
        val tokens = norm.split(" ").filter { it.isNotBlank() }
        return tokens.isNotEmpty() && tokens.all { it in knownWords }
    }

    private fun isConversationalRest(restNorm: String): Boolean {
        return restNorm.startsWith("nejak") || restNorm.startsWith("neco") ||
            restNorm.startsWith("nieco") || restNorm.startsWith("something") ||
            restNorm.startsWith("anything") || restNorm.startsWith("etwas") ||
            restNorm.startsWith("cos ") || restNorm.startsWith("algo ") ||
            restNorm.startsWith("quelque") || restNorm.startsWith("щось") ||
            restNorm.startsWith("что нибудь") || restNorm.startsWith("что то") ||
            containsAny(restNorm, " kde ", " o ", " s dejem", " z vesmiru", " about ", " like ", " without ", " uber ", " ohne ")
    }

    private fun isConversationalOrPlotQuery(norm: String): Boolean {
        return CONVERSATIONAL_PHRASES.any { norm.contains(it) }
    }

    private fun parsePlayerCommand(norm: String): VoiceAction? {
        return when {
            norm in PLAYER_TOGGLE_COMMANDS -> VoiceAction.PlayerTogglePlayPause
            norm in PLAYER_PAUSE_COMMANDS -> VoiceAction.PlayerPause
            norm in PLAYER_RESUME_COMMANDS -> VoiceAction.PlayerResume
            norm in PLAYER_STOP_COMMANDS -> VoiceAction.PlayerStop
            norm in PLAYER_NEXT_COMMANDS -> VoiceAction.PlayerNext
            containsAny(norm, *PLAYER_SEEK_FORWARD_KEYWORDS) -> {
                val sec = extractSeconds(norm, defaultSeconds = 30L)
                VoiceAction.PlayerSeekBy(sec * 1000L)
            }
            containsAny(norm, *PLAYER_SEEK_BACKWARD_KEYWORDS) -> {
                val sec = extractSeconds(norm, defaultSeconds = 15L)
                VoiceAction.PlayerSeekBy(-sec * 1000L)
            }
            containsAny(norm, *PLAYER_SUBTITLES_OFF_KEYWORDS) -> {
                VoiceAction.PlayerSelectSubtitleLanguage(null)
            }
            containsAny(norm, *PLAYER_SUBTITLE_KEYWORDS) -> {
                val lang = extractLanguageCode(norm)
                if (lang != null) VoiceAction.PlayerSelectSubtitleLanguage(lang) else null
            }
            containsAny(norm, *PLAYER_AUDIO_KEYWORDS) -> {
                val lang = extractLanguageCode(norm)
                if (lang != null) VoiceAction.PlayerSelectAudioLanguage(lang) else null
            }
            else -> null
        }
    }

    private fun extractSeconds(norm: String, defaultSeconds: Long): Long {
        if (containsAny(norm, "pul minut", "pol minut", "half minute")) return 30L
        if (containsAny(norm, "ctvrt hodin", "stvrthodin")) return 15L * 60L
        if (containsAny(norm, "pul hodin", "pol hodin", "half hour")) return 30L * 60L
        if (containsAny(norm, "kousek", "trochu", "malo", "chvili", "chvilku")) return 15L

        val digitNumber = Regex("""\d+""").find(norm)?.value?.toLongOrNull()
        val wordNumber = SPOKEN_NUMBERS.entries
            .sortedByDescending { it.key.length }
            .firstOrNull { Regex("""\b${it.key}\b""").containsMatchIn(norm) }
            ?.value

        val isHours = containsAny(norm, "hodin", "hodinu", "hodiny", "hour", "stund")
        val isMinutes = containsAny(norm, "minut", "minutu", "minuty", "minuten", "minute", "minuto", "хвилин", "минут", "min")
        val isSeconds = containsAny(norm, "vterin", "sekund", "second", "sekund", "секунд")

        val number = digitNumber ?: wordNumber ?: when {
            isHours -> 1L
            isMinutes -> 1L
            isSeconds -> defaultSeconds
            else -> return defaultSeconds
        }
        return when {
            isHours -> number * 3600L
            isMinutes -> number * 60L
            else -> number
        }
    }

    private fun extractLanguageCode(norm: String): String? = when {
        containsAny(norm, "cesk", "cestin", "czech", "tschech", "czes", "checo", "tcheq", "чеськ", "чешск") -> "ces"
        containsAny(norm, "sloven", "slovak", "slowak", "slowac", "eslovac", "slovaq", "словац") -> "slk"
        containsAny(norm, "anglic", "english", "englisch", "angiel", "ingles", "anglais", "англій", "англий") -> "eng"
        containsAny(norm, "nemec", "german", "deutsch", "niemiec", "aleman", "allemand", "німец", "немец") -> "deu"
        containsAny(norm, "polsk", "polish", "polnisch", "polaco", "polonais", "польс") -> "pol"
        containsAny(norm, "francouz", "francuz", "french", "franzos", "francus", "frances", "francais", "франц") -> "fra"
        containsAny(norm, "spanel", "spaniel", "spanish", "spanisch", "hiszpan", "espanol", "espagnol", "іспан", "испан") -> "spa"
        containsAny(norm, "ukrajin", "ukrain", "україн", "украин") -> "ukr"
        containsAny(norm, "rusk", "russian", "russisch", "rosyj", "ruso", "russe", "росій", "русск") -> "rus"
        containsAny(norm, "japon", "japan", "japonais", "япон") -> "jpn"
        else -> null
    }

    private fun extractOriginalRemainder(original: String, dropWords: Int): String {
        val parts = original.trim().split(Regex("\\s+"))
        return if (parts.size > dropWords) parts.drop(dropWords).joinToString(" ").trim() else ""
    }

    private fun containsAny(haystack: String, vararg needles: String): Boolean =
        needles.any { haystack.contains(it) }

    fun normalizeCzech(input: String): String {
        val sb = StringBuilder(input.length)
        var lastWasSpace = true
        for (ch in input.lowercase()) {
            val mapped = when (ch) {
                'á', 'à', 'â', 'ã', 'ä', 'å', 'ą' -> 'a'
                'č', 'ć', 'ç' -> 'c'
                'ď' -> 'd'
                'é', 'ě', 'è', 'ê', 'ë', 'ę' -> 'e'
                'í', 'î', 'ï', 'ì' -> 'i'
                'ĺ', 'ľ', 'ł' -> 'l'
                'ň', 'ń', 'ñ' -> 'n'
                'ó', 'ö', 'ô', 'ò', 'õ' -> 'o'
                'ř', 'ŕ' -> 'r'
                'š', 'ś' -> 's'
                'ť' -> 't'
                'ú', 'ů', 'ü', 'û', 'ù' -> 'u'
                'ý', 'ÿ' -> 'y'
                'ž', 'ź', 'ż' -> 'z'
                'ё' -> 'е'
                'ß' -> 's'
                else -> ch
            }
            if (mapped.isLetterOrDigit()) {
                sb.append(mapped)
                lastWasSpace = false
            } else if ((mapped.isWhitespace() || mapped == '-' || mapped == '_' || mapped == '/' || mapped == '.') && !lastWasSpace) {
                sb.append(' ')
                lastWasSpace = true
            }
        }
        return sb.toString().trim()
    }

    /**
     * Phonetic normalization for Czech/Slovak STT quirks (e.g. "živý mrtvý" <-> "Živí mrtví",
     * i/y swaps, double letters, w/v, ph/f). Intended for client-side matching, NOT raw server URLs.
     */
    fun phoneticCzech(input: String): String {
        val norm = normalizeCzech(input)
            .replace("ph", "f")
            .replace('y', 'i')
            .replace('w', 'v')
        val sb = StringBuilder(norm.length)
        var prev: Char? = null
        for (ch in norm) {
            if (ch == prev && ch != ' ' && !ch.isDigit()) continue
            sb.append(ch)
            prev = ch
        }
        return sb.toString().trim()
    }

    /**
     * Parses natural actor/director searches like:
     * "najdi filmy s hercem steavenem segalem", "filmy od režiséra Christophera Nolana",
     * "seriály kde hraje Bryan Cranston", "filmy s Tomem Hanksem".
     * Leaves descriptive phrases like "filmy s dobrým koncem" to AI Assistant.
     */
    private fun parsePersonSearch(rawInput: String, norm: String): VoiceAction.SearchByPerson? {
        // Keep cast questions ("kdo hraje v Pelíškách") routed to AI Assistant
        if (containsAny(norm, "kdo hraje v ", "kdo hral v ", "kdo reziroval ", "kdo natocil ")) {
            return null
        }
        val mediaTypeHint = when {
            containsAny(norm, *SERIES_KEYWORDS) -> "Series"
            containsAny(norm, *COLLECTION_KEYWORDS) -> "BoxSet"
            containsAny(norm, *MOVIE_KEYWORDS) -> "Movie"
            else -> null
        }

        val explicitPatterns = listOf(
            "actor" to Regex("""(?i)\b(?:s\s+hercem|s\s+herečkou|s\s+hereckou|se?\s+jmenem|ve\s+kterých\s+hraje|ve\s+kterych\s+hraje|ve\s+kterých\s+hrál|ve\s+kterych\s+hral|v\s+nichž\s+hraje|v\s+nichz\s+hraje|kde\s+hraje|co\s+hraje|hrají\s+tam|hraji\s+tam|hraje\s+tam|hraje|v\s+hlavní\s+roli|v\s+hlavni\s+roli|v\s+roli|starring|with\s+actor|with\s+actress)\s+(.+)$"""),
            "director" to Regex("""(?i)\b(?:od\s+režiséra|od\s+rezisera|od\s+režisérky|od\s+reziserky|s\s+režisérem|s\s+reziserem|které\s+režíroval|ktere\s+reziroval|které\s+natočil|ktere\s+natocil|co\s+natočil|co\s+natocil|režíroval\s+to|reziroval\s+to|režíroval|reziroval|natočil|natocil|režie|rezie|directed\s+by)\s+(.+)$"""),
            "actor" to Regex("""(?i)^(?:najdi|vyhledej|hledej|ukaz|ukaž|zobraz)?\s*(?:herce|herečku|herecku|actor|actress)\s+(.+)$"""),
            "director" to Regex("""(?i)^(?:najdi|vyhledej|hledej|ukaz|ukaž|zobraz)?\s*(?:režiséra|rezisera|director)\s+(.+)$""")
        )

        for ((role, regex) in explicitPatterns) {
            val match = regex.find(rawInput) ?: continue
            val candidate = match.groupValues[1].trim().trim(',', '.', '!', '?')
            val cleaned = cleanPersonRemainder(candidate)
            val cNorm = normalizeCzech(cleaned)
            if (cleaned.isNotBlank() && cleaned.split(" ").size <= 4 && cNorm !in STUDIO_MATCH_TOKENS) {
                return VoiceAction.SearchByPerson(
                    personQuery = cleaned,
                    mediaTypeHint = mediaTypeHint,
                    roleHint = role
                )
            }
        }

        // Softer pattern: "filmy s Tomem Hanksem", "najdi film komedii s Mádlem", "komedii s Kotkem",
        // "akční filmy s Brucem Willisem", "sci-fi od Nolana", "najdi filmy s Kotkem z roku 2022".
        // Guard against descriptive queries like "filmy s dobrým koncem", studios like "od Netflixu",
        // and titles like "S čerty nejsou žerty".
        val hasGenreInText = GENRE_DEFINITIONS.any { def ->
            def.matchPatterns.any { pat ->
                Regex("""(?<!\p{L})${Regex.escape(pat)}(?=\p{L}*(\s|$))""").containsMatchIn(norm)
            }
        }
        val softMatch = if (mediaTypeHint != null || hasGenreInText) {
            Regex("""(?i)\b(?:film|filmy|filmu|seriál|serial|seriály|serialy|pořad|porad|movies?|shows?|series)(?:\s+\p{L}+){0,2}\s+(s|se|od)\s+(.+)$""").find(rawInput)
                ?: if (hasGenreInText) Regex("""(?i)\b(s|se|od)\s+(.+)$""").find(rawInput) else null
        } else {
            null
        }
        if (softMatch != null) {
            val prep = softMatch.groupValues[1].lowercase()
            val candidate = softMatch.groupValues[2].trim().trim(',', '.', '!', '?')
            val cleaned = stripTrailingFilterWordsFromPerson(cleanPersonRemainder(candidate))
            val candNorm = normalizeCzech(cleaned)
            val tokens = candNorm.split(" ").filter { it.isNotBlank() }
            val isKnownStudio = tokens.any { it in STUDIO_MATCH_TOKENS } || STUDIO_DEFINITIONS.any { s -> s.matchPatterns.any { candNorm.startsWith(it) } }
            val hasNonPersonWord = isKnownStudio ||
                tokens.any { it in NON_PERSON_WORDS || it.any(Char::isDigit) } ||
                containsAny(candNorm, "dobr", "spatn", "vtipn", "napinav", "strasideln", "kratk", "dlouh", "hezk", "dejem", "koncem", "titulk", "dabing", "temat", "pribeh", "hudb", "zvuk", "nejak", "neco", "scifi", "sci fi", "komedi", "horor", "akcn", "cesk", "anglick", "rodinn", "romantick", "dokument", "hodnocen", "rating", "hvezd", "nad", "pres", "alespon", "minimaln", "zanr", "certy", "nejsou", "zerty", "uhd", "hdr", "fullhd")
            val maxTokens = if (hasGenreInText) 2 else 3
            if (tokens.size in 1..maxTokens && !hasNonPersonWord) {
                val role = if (prep == "od") "director" else "actor"
                return VoiceAction.SearchByPerson(
                    personQuery = cleaned,
                    mediaTypeHint = mediaTypeHint,
                    roleHint = role
                )
            }
        }

        return null
    }

    /**
     * Strips trailing filter clauses after a person name, e.g.:
     * "Mádlem komedie" -> "Mádlem", "Kotkem z roku 2022" -> "Kotkem", "Seagalem nad 7" -> "Seagalem".
     */
    private fun stripTrailingFilterWordsFromPerson(raw: String): String {
        val parts = raw.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (parts.size <= 1) return raw
        val kept = mutableListOf<String>()
        for (i in parts.indices) {
            val w = normalizeCzech(parts[i])
            if (i > 0 && (
                    w in setOf("z", "ze", "do", "od", "nad", "pres", "roku", "roce", "let", "leta", "hodnoceni", "hodnocenim", "ve", "v", "uhd", "hdr", "4k", "1080p", "komedie", "komedii", "horor", "horory", "akcni", "scifi", "drama", "thriller", "fantasy", "pohadka", "pohadku", "dokument", "krimi", "western", "muzikal", "nejlepsi", "nejnovejsi", "stare", "nejstarsi", "kratky", "kratke", "dlouhy", "dlouhe", "neshlednute", "zhlednute", "oblibene", "rozkoukaneho", "rozehraneho") ||
                        w.any(Char::isDigit) ||
                        w.startsWith("devadesat") || w.startsWith("osmdesat") || w.startsWith("sedmdesat") || w.startsWith("sedesat") || w.startsWith("padesat")
                    )
            ) {
                break
            }
            kept.add(parts[i])
        }
        return kept.joinToString(" ").trim()
    }

    private fun cleanPersonRemainder(raw: String): String {
        val noise = setOf("prosim", "prosím", "v", "hlavni", "hlavní", "roli", "a", "nebo", "film", "filmy", "serial", "seriál", "serialy", "seriály")
        return raw.split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .dropWhile { normalizeCzech(it) in noise }
            .reversed()
            .dropWhile { normalizeCzech(it) in noise }
            .reversed()
            .joinToString(" ")
            .trim()
    }

    private fun normalizePersonStem(token: String): String {
        var s = phoneticCzech(token)
            .replace("ea", "e")
            .replace("ee", "i")
            .replace("ie", "i")
            .replace("ck", "k")
            .replace("qu", "k")
        // Collapse double letters again after replacements
        val sb = StringBuilder(s.length)
        var prev: Char? = null
        for (ch in s) {
            if (ch == prev && !ch.isDigit()) continue
            sb.append(ch)
            prev = ch
        }
        s = sb.toString()
        // Strip common Czech inflection endings for actor/director names
        // ("segalem" -> "segal", "nolana" -> "nolan", "kotkem" -> "kotk", "madlem" -> "madl", "tomem" -> "tom")
        val suffixes = listOf("ovem", "ovi", "ova", "ovy", "em", "ou", "im", "ym", "am", "um", "a", "e", "i", "u")
        for (suf in suffixes) {
            val minRootLen = if (suf in listOf("em", "ou", "ova", "ovi", "ovy", "ovem")) 3 else 4
            if (s.endsWith(suf) && s.length - suf.length >= minRootLen) {
                s = s.dropLast(suf.length)
                break
            }
        }
        return s
    }

    private fun isVowel(ch: Char): Boolean = ch in "aeiouy"

    /**
     * Checks Czech fleeting-e alternation in declension:
     * "kotk" <-> "kotek", "pavl" <-> "pavel", "karl" <-> "karel", "mark" <-> "marek", "svarec" <-> "svarc".
     */
    private fun isFleetingEMatch(a: String, b: String): Boolean {
        val (shorter, longer) = if (a.length <= b.length) a to b else b to a
        if (longer.length != shorter.length + 1 || shorter.length < 3) return false
        val insertIdx = longer.length - 2
        return longer[insertIdx] == 'e' &&
            longer.removeRange(insertIdx, insertIdx + 1) == shorter
    }

    /**
     * Generates server SearchTerm candidates for `/Persons?SearchTerm=...` so Czech inflected
     * surnames like "kotkem" ("kotek"), "madlem" ("madl"), "steavenem segalem" ("segal", "steven")
     * match immediately even on servers with 20,000+ actors.
     */
    fun personSearchCandidates(query: String): List<String> {
        val out = linkedSetOf<String>()
        val rawNorm = normalizeCzech(query)
        val tokens = rawNorm.split(" ").filter { it.length >= 2 }
        if (tokens.isEmpty()) return emptyList()

        val expandedPerToken = tokens.map { tok ->
            val variants = linkedSetOf<String>()
            val stem = normalizePersonStem(tok)
            // Fleeting-e restoration: "kotk" -> "kotek", "pavl" -> "pavel", "karl" -> "karel", "mark" -> "marek"
            if (stem.length >= 3 && !isVowel(stem[stem.length - 1]) && !isVowel(stem[stem.length - 2])) {
                variants.add(stem.dropLast(1) + "e" + stem.last())
            }
            if (stem.length >= 3) variants.add(stem)
            if (tok.length >= 3) variants.add(tok)
            variants.toList()
        }

        // Prefer surname / last token first for fast exact server hits (e.g. "kotek", "madl", "segal")
        val lastVariants = expandedPerToken.last()
        lastVariants.forEach { out.add(it) }

        // Also try full reconstructed name if multi-word ("steven segal")
        if (expandedPerToken.size >= 2) {
            out.add(expandedPerToken.joinToString(" ") { it.first() })
            out.add(rawNorm)
            expandedPerToken.first().forEach { out.add(it) }
        }

        // Add shorter 3-4 char prefix of stem as fallback for accented names (e.g. "mádl" vs "madl")
        val lastStem = normalizePersonStem(tokens.last())
        if (lastStem.length >= 4) {
            out.add(lastStem.take(4))
        }
        return out.filter { it.length >= 2 }.take(8)
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            for (j in 0..b.length) prev[j] = curr[j]
        }
        return prev[b.length]
    }

    /**
     * Fuzzy-matches a spoken (possibly inflected or STT-misspelled) person name
     * against Emby/Jellyfin `/Persons` entries (e.g. "steavenem segalem" -> "Steven Seagal",
     * "kotkem" -> "Vojtěch Kotek", "madlem" -> "Jiří Mádl").
     */
    fun matchBestPerson(query: String, candidates: List<EmbyItem>): EmbyItem? {
        val qTokens = normalizeCzech(query).split(" ").filter { it.length >= 2 }
        if (qTokens.isEmpty()) return null
        val qStems = qTokens.map(::normalizePersonStem)

        val scored = candidates.mapNotNull { person ->
            val pTokens = normalizeCzech(person.name).split(" ").filter { it.length >= 2 }
            if (pTokens.isEmpty()) return@mapNotNull null
            val pStems = pTokens.map(::normalizePersonStem)

            var matchedCount = 0
            var totalScore = 0
            for (qStem in qStems) {
                var bestTokenScore = 0
                for (pStem in pStems) {
                    val dist = levenshteinDistance(qStem, pStem)
                    val s = when {
                        qStem == pStem -> 100
                        isFleetingEMatch(qStem, pStem) -> 96
                        qStem.length >= 4 && (pStem.startsWith(qStem) || qStem.startsWith(pStem)) -> 78
                        qStem.length >= 5 && pStem.length >= 5 && dist == 1 -> 74
                        qStem.length >= 6 && pStem.length >= 6 && dist == 2 -> 60
                        qStem.length >= 3 && pStem.length >= 3 && dist == 1 -> 62
                        else -> 0
                    }
                    if (s > bestTokenScore) bestTokenScore = s
                }
                if (bestTokenScore >= 60) {
                    matchedCount++
                    totalScore += bestTokenScore
                }
            }

            val enoughMatched = if (qStems.size <= 2) {
                matchedCount == qStems.size
            } else {
                matchedCount * 3 >= qStems.size * 2
            }
            if (!enoughMatched) return@mapNotNull null
            // Prefer exact token count match ("Steven Seagal" over "Steven Seagal Jr.")
            val lengthPenalty = kotlin.math.abs(pStems.size - qStems.size) * 3
            person to (totalScore - lengthPenalty)
        }

        return scored.maxByOrNull { it.second }?.first
    }

    data class GenreDef(
        val key: String,
        val displayLabel: String,
        val matchPatterns: List<String>,
        val serverAliases: List<String>
    )

    data class StudioDef(
        val key: String,
        val displayLabel: String,
        val matchPatterns: List<String>,
        val serverAliases: List<String>
    )

    private fun parseSimilarSearch(rawInput: String, norm: String): VoiceAction.SearchSimilar? {
        // Keep conversational recommendation prompts ("recommend ...", "poleć ...", "doporuč ...") routed to AI
        if (containsAny(norm, "doporuc", "porad", "navrhni", "polec", "recommend", "suggest", "empfiehl", "recommande", "recomienda", "порадь", "посоветуй")) {
            return null
        }
        val mediaTypeHint = when {
            containsAny(norm, *SERIES_KEYWORDS) -> "Series"
            containsAny(norm, *MOVIE_KEYWORDS) -> "Movie"
            else -> null
        }
        val patterns = listOf(
            Regex("""(?i)\b(?:filmy?|seriály?|serialy?|shows?|movies?)\s+(?:podobné|podobne|podobný|podobny)\s+(?:jako\s+|k\s+|ke\s+)?(.+)$"""),
            Regex("""(?i)\b(?:podobné|podobne|podobný|podobny)\s+(?:film|filmy|seriál|serial|seriály|serialy)\s+(?:jako|k|ke)\s+(.+)$"""),
            Regex("""(?i)\b(?:něco|neco)\s+podobného\s+(?:jako|k|ke)\s+(.+)$"""),
            Regex("""(?i)\b(?:najdi|vyhledej|ukaz|ukaž|zobraz)?\s*(?:filmy?|seriály?|serialy?)\s+jako\s+(?:je\s+)?(.+)$"""),
            Regex("""(?i)\bsimilar\s+to\s+(.+)$""")
        )
        for (rx in patterns) {
            val m = rx.find(rawInput) ?: continue
            val ref = m.groupValues[1].trim().trim(',', '.', '!', '?')
                .removePrefix("je ").removePrefix("film ").removePrefix("serial ").removePrefix("seriál ").trim()
            if (ref.length >= 2 && ref.split(Regex("\\s+")).size <= 5) {
                return VoiceAction.SearchSimilar(referenceTitle = ref, mediaTypeHint = mediaTypeHint)
            }
        }
        return null
    }

    private fun parseSwitchServerCommand(rawInput: String, norm: String): VoiceAction.SwitchServer? {
        if (containsAny(norm, "nastaveni", "sprava serveru", "administrace")) return null
        val rx = Regex("""(?i)^(?:přepni|prepni|přepnout|prepnout|změň|zmen|jdi|přejdi|prejdi|switch|change)\s+(?:na\s+|do\s+)?server\s+(?:na\s+|to\s+)?(.+)$""")
        val m = rx.find(rawInput) ?: return null
        val target = m.groupValues[1].trim().trim(',', '.', '!', '?')
        if (target.isBlank() || target.split(Regex("\\s+")).size > 4) return null
        return VoiceAction.SwitchServer(serverQuery = target)
    }

    private fun parseFilteredSearch(
        rawInput: String,
        norm: String,
        libraries: List<EmbyItem>
    ): VoiceAction.SearchFiltered? {
        val currentYear = 2027
        // Never hijack explicit library matches like "otevři nové filmy pohádky" -> "Filmy - Pohádky"
        val strippedForLib = norm.split(" ").filter { it.isNotBlank() && it !in LIBRARY_FILLER_TOKENS }.toSet()
        val matchesExactLibrary = libraries.any { lib ->
            val libNorm = normalizeCzech(lib.name)
            val libTokens = libNorm.split(" ").filter { it.isNotBlank() }.toSet()
            libTokens.size >= 2 && strippedForLib.isNotEmpty() &&
                (strippedForLib == libTokens || strippedForLib.containsAll(libTokens))
        }
        if (matchesExactLibrary) return null

        // Check if query also includes a person ("najdi akční filmy s Brucem Willisem", "najdi filmy s Mádlem komedie")
        val personAction = parsePersonSearch(rawInput, norm)
        var workingNorm = norm
        if (personAction != null) {
            val pNorm = normalizeCzech(personAction.personQuery)
            if (pNorm.isNotBlank()) {
                workingNorm = workingNorm.replace(pNorm, " ")
            }
        }

        // Detect studios / streaming brands ("filmy od Pixaru", "od Disneyho", "Marvel filmy", "seriály HBO", "Netflix")
        var matchedStudio: StudioDef? = null
        for (def in STUDIO_DEFINITIONS) {
            val hit = def.matchPatterns
                .sortedByDescending { it.length }
                .firstOrNull { pat ->
                    Regex("""(?<!\p{L})${Regex.escape(pat)}(?=\p{L}*(\s|$))""").containsMatchIn(workingNorm)
                }
            if (hit != null) {
                matchedStudio = def
                workingNorm = Regex("""(?<!\p{L})${Regex.escape(hit)}\p{L}*""").replace(workingNorm, " ")
                break
            }
        }

        // Detect genres (longest pattern first)
        val matchedGenres = mutableListOf<GenreDef>()
        for (def in GENRE_DEFINITIONS) {
            val hit = def.matchPatterns
                .sortedByDescending { it.length }
                .firstOrNull { pat ->
                    val rx = Regex("""(?<!\p{L})${Regex.escape(pat)}(?=\p{L}*(\s|$))""")
                    rx.containsMatchIn(workingNorm)
                }
            if (hit != null) {
                matchedGenres.add(def)
                workingNorm = Regex("""(?<!\p{L})${Regex.escape(hit)}\p{L}*""").replace(workingNorm, " ")
            }
        }

        // Detect year ranges, relative years, decades, or single year
        val years = mutableListOf<Int>()
        val rangeMatch = Regex("""\b(?:mezi\s+lety|z\s+let|od)\s+(19[5-9]\d|20[0-3]\d)\s+(?:a|az|do|-)\s+(19[5-9]\d|20[0-3]\d)\b""").find(workingNorm)
        val fromYearMatch = if (rangeMatch == null) Regex("""\b(?:od\s+roku|po\s+roce|novejsi\s+nez|od)\s+(19[5-9]\d|20[0-3]\d)\b""").find(workingNorm) else null
        val toYearMatch = if (rangeMatch == null && fromYearMatch == null) Regex("""\b(?:do\s+roku|pred\s+rokem|starsi\s+nez|do)\s+(19[5-9]\d|20[0-3]\d)\b""").find(workingNorm) else null
        val decadeMatch = if (rangeMatch == null && fromYearMatch == null && toYearMatch == null) {
            Regex("""\b(dvacat\p{L}*|desat\p{L}*|nult\p{L}*|devadesat\p{L}*|osmdesat\p{L}*|sedmdesat\p{L}*|sedesat\p{L}*|padesat\p{L}*|90\s*let\p{L}*|80\s*let\p{L}*|70\s*let\p{L}*|60\s*let\p{L}*|50\s*let\p{L}*|2000\s*let\p{L}*|90s|80s|70s|60s|50s)\b""").find(workingNorm)
        } else null

        when {
            rangeMatch != null -> {
                val y1 = rangeMatch.groupValues[1].toIntOrNull()
                val y2 = rangeMatch.groupValues[2].toIntOrNull()
                if (y1 != null && y2 != null && y1 <= y2 && y2 - y1 <= 60) {
                    years.addAll(y1..y2)
                    workingNorm = workingNorm.removeRange(rangeMatch.range)
                }
            }
            fromYearMatch != null -> {
                val y1 = fromYearMatch.groupValues[1].toIntOrNull()
                if (y1 != null && y1 <= currentYear) {
                    years.addAll(y1..currentYear)
                    workingNorm = workingNorm.removeRange(fromYearMatch.range)
                }
            }
            toYearMatch != null -> {
                val y2 = toYearMatch.groupValues[1].toIntOrNull()
                if (y2 != null && y2 >= 1950) {
                    years.addAll(1950..y2)
                    workingNorm = workingNorm.removeRange(toYearMatch.range)
                }
            }
            decadeMatch != null -> {
                val tok = decadeMatch.value
                val startYear = when {
                    tok.startsWith("dvacat") -> 2020
                    tok.startsWith("desat") -> 2010
                    tok.startsWith("nult") || tok.startsWith("2000") -> 2000
                    tok.startsWith("devadesat") || tok.startsWith("90") -> 1990
                    tok.startsWith("osmdesat") || tok.startsWith("80") -> 1980
                    tok.startsWith("sedmdesat") || tok.startsWith("70") -> 1970
                    tok.startsWith("sedesat") || tok.startsWith("60") -> 1960
                    else -> 1950
                }
                years.addAll(startYear..minOf(startYear + 9, currentYear))
                workingNorm = workingNorm.replace(decadeMatch.value, " ")
            }
            else -> {
                if (containsAny(workingNorm, "letons", "letosn", "tento rok", "letos")) {
                    years.add(currentYear)
                    workingNorm = Regex("""\b(?:letons\p{L}*|letosn\p{L}*|tento rok|letos)\b""").replace(workingNorm, " ")
                } else if (containsAny(workingNorm, "lonsk", "minuly rok", "loni")) {
                    years.add(currentYear - 1)
                    workingNorm = Regex("""\b(?:lonsk\p{L}*|minuly rok|loni)\b""").replace(workingNorm, " ")
                }
                val yearMatches = Regex("""\b(19[5-9]\d|20[0-3]\d)\b""").findAll(workingNorm).toList()
                for (ym in yearMatches) {
                    ym.value.toIntOrNull()?.let(years::add)
                }
                if (yearMatches.isNotEmpty()) {
                    workingNorm = Regex("""\b(19[5-9]\d|20[0-3]\d)\b""").replace(workingNorm, " ")
                }
            }
        }

        // Detect runtime constraints BEFORE rating so "přes 2 hodiny" / "nad 120 minut"
        // is never misread as a rating threshold!
        var minRuntimeMin: Int? = null
        var maxRuntimeMin: Int? = null
        val numToken = """(\d+|jednu|jedna|jeden|dve|dva|tri|ctyri|pet|devadesat|sto|padesat|sedesat|osmdesat)"""
        when {
            containsAny(workingNorm, "do hodiny a pul", "do pul druhe hodiny", "do 90 min", "do 90 minut") -> {
                maxRuntimeMin = 95
                workingNorm = Regex("""\b(?:do hodiny a pul|do pul druhe hodiny|do 90 minut?)\b""").replace(workingNorm, " ")
            }
            containsAny(workingNorm, "do hodiny", "kratky film", "kratke filmy", "kratkou", "kratka", "kratkych", "neco kratkeho") -> {
                maxRuntimeMin = if (containsAny(workingNorm, "do hodiny")) 65 else 95
                workingNorm = Regex("""\b(?:do hodiny|kratk\p{L}*)\b""").replace(workingNorm, " ")
            }
            containsAny(workingNorm, "dlouhy film", "dlouhe filmy", "dlouhou", "dlouha", "dlouhych", "neco dlouheho") -> {
                minRuntimeMin = 120
                workingNorm = Regex("""\bdlouh\p{L}*\b""").replace(workingNorm, " ")
            }
        }
        Regex("""\b(?:do|kratsi nez|max|maximalne)\s+$numToken\s*(hodin\p{L}*|minut\p{L}*|min)\b""").find(workingNorm)?.let { m ->
            val raw = m.groupValues[1]
            val unit = m.groupValues[2]
            val n = raw.toIntOrNull() ?: SPOKEN_NUMBERS[raw]?.toInt() ?: when (raw) {
                "devadesat" -> 90; "sto" -> 100; "sedesat" -> 60; "padesat" -> 50; "osmdesat" -> 80; else -> null
            }
            if (n != null) {
                maxRuntimeMin = if (unit.startsWith("hod")) n * 60 else n
                workingNorm = workingNorm.removeRange(m.range)
            }
        }
        Regex("""\b(?:pres|nad|delsi nez|minimalne|aspon)\s+$numToken\s*(hodin\p{L}*|minut\p{L}*|min)\b""").find(workingNorm)?.let { m ->
            val raw = m.groupValues[1]
            val unit = m.groupValues[2]
            val n = raw.toIntOrNull() ?: SPOKEN_NUMBERS[raw]?.toInt() ?: when (raw) {
                "devadesat" -> 90; "sto" -> 100; "sedesat" -> 60; "padesat" -> 50; "osmdesat" -> 80; else -> null
            }
            if (n != null) {
                minRuntimeMin = if (unit.startsWith("hod")) n * 60 else n
                workingNorm = workingNorm.removeRange(m.range)
            }
        }

        // Detect minimum rating ("s hodnocením nad 8", "hodnocení přes 7.5", "nad osm")
        var minRating: Double? = null
        val ratingRx = Regex("""\b(?:hodnocen\p{L}*|rating|hvezd\p{L}*)?\s*(?:nad|pres|alespon|minimalne|min|over|above|>=?)\s*(\d+(?:[.,]\d+)?|jedna|dva|dve|tri|ctyri|pet|sest|sedm|osm|devet|deset)\b(?!\s*(?:hodin|minut|min\b|sec|sekund|vterin))""")
        ratingRx.find(workingNorm)?.let { m ->
            val rawVal = m.groupValues[1].replace(',', '.')
            val parsedVal = rawVal.toDoubleOrNull() ?: SPOKEN_NUMBERS[rawVal]?.toDouble()
            if (parsedVal != null && parsedVal in 1.0..10.0) {
                minRating = parsedVal
                workingNorm = workingNorm.removeRange(m.range)
            }
        }

        // Detect video quality ("4K", "UHD", "HDR", "Full HD", "1080p")
        val qualityHint = when {
            Regex("""\b(4k|uhd|ultra\s*hd)\b""").containsMatchIn(workingNorm) -> {
                workingNorm = Regex("""\b(4k|uhd|ultra\s*hd)\b""").replace(workingNorm, " ")
                "4K"
            }
            Regex("""\bhdr\b""").containsMatchIn(workingNorm) -> {
                workingNorm = Regex("""\bhdr\b""").replace(workingNorm, " ")
                "HDR"
            }
            Regex("""\b(full\s*hd|1080p)\b""").containsMatchIn(workingNorm) -> {
                workingNorm = Regex("""\b(full\s*hd|1080p)\b""").replace(workingNorm, " ")
                "HD"
            }
            else -> null
        }

        // Detect special thematic tags ("podle skutečné události", "vánoční filmy")
        val tagHints = mutableListOf<String>()
        if (containsAny(workingNorm, "podle skutecn", "podle pravdiv", "na motivy skutecn", "based on a true story", "true story")) {
            tagHints.add("true_story")
            workingNorm = Regex("""\b(?:na motivy skutecn\p{L}*\s+udalost\p{L}*|podle skutecn\p{L}*\s+(?:udalost|pribeh)\p{L}*|podle pravdiv\p{L}*\s+(?:udalost|pribeh)\p{L}*|based on a true story|true story)\b""").replace(workingNorm, " ")
        }
        if (containsAny(workingNorm, "vanocn", "vanoce", "christmas", "xmas")) {
            tagHints.add("christmas")
            workingNorm = Regex("""\b(?:vanocn\p{L}*|vanoce|christmas|xmas)\b""").replace(workingNorm, " ")
        }

        // Detect audio dubbing & subtitles ("s českým dabingem", "filmy česky", "v češtině", "české komedie", "s českými titulky", "s titulky")
        var audioLangHint: String? = null
        var subtitleLangHint: String? = null
        var hasSubtitles: Boolean? = null
        val czechSubRx = Regex("""\b(?:s\s+)?(?:cesk\p{L}*|cz)\s+titulk\p{L}*\b""")
        val engSubRx = Regex("""\b(?:s\s+)?(?:anglick\p{L}*|en)\s+titulk\p{L}*\b""")
        val anySubRx = Regex("""\bs\s+titulk\p{L}*\b""")
        val czechDubRx = Regex("""\b(?:s\s+)?(?:cesk\p{L}*\s+dabing\p{L}*|v\s+cestine|cesky|cesk\p{L}*|v\s+cz)\b""")
        val slovakDubRx = Regex("""\b(?:se?\s+)?(?:slovensk\p{L}*\s+dabing\p{L}*|v\s+slovencine|slovensky|slovensk\p{L}*)\b""")
        val engDubRx = Regex("""\b(?:s\s+)?(?:anglick\p{L}*\s+dabing\p{L}*|v\s+anglictine|anglicky)\b""")

        when {
            czechSubRx.containsMatchIn(workingNorm) -> {
                subtitleLangHint = "ces"
                hasSubtitles = true
                workingNorm = czechSubRx.replace(workingNorm, " ")
            }
            engSubRx.containsMatchIn(workingNorm) -> {
                subtitleLangHint = "eng"
                hasSubtitles = true
                workingNorm = engSubRx.replace(workingNorm, " ")
            }
            anySubRx.containsMatchIn(workingNorm) -> {
                hasSubtitles = true
                workingNorm = anySubRx.replace(workingNorm, " ")
            }
        }
        when {
            czechDubRx.containsMatchIn(workingNorm) -> {
                audioLangHint = "ces"
                workingNorm = czechDubRx.replace(workingNorm, " ")
            }
            slovakDubRx.containsMatchIn(workingNorm) -> {
                audioLangHint = "slk"
                workingNorm = slovakDubRx.replace(workingNorm, " ")
            }
            engDubRx.containsMatchIn(workingNorm) -> {
                audioLangHint = "eng"
                workingNorm = engDubRx.replace(workingNorm, " ")
            }
        }

        // Detect watched / resumable / random / oldest
        val wantsWatched = containsAny(workingNorm, "zhlednut", "shlednut", "videl jsem", "uz videne", "prehran") &&
            !containsAny(workingNorm, "neshlednut", "nezhlednut", "nevidel", "nevidene", "nerozkoukan")
        val wantsResumable = containsAny(workingNorm, "rozkoukan", "rozehran", "nedokoukan", "rozpracovan") &&
            !containsAny(workingNorm, "nerozkoukan")
        val wantsRandom = containsAny(workingNorm, "nahodn", "prekvap me", "random", "cokoliv")
        val wantsOldest = containsAny(workingNorm, "nejstarsi", "stare filmy", "stare serialy", "stare komedie", "klasik")
        val wantsBest = containsAny(workingNorm, *BEST_KEYWORDS) || minRating != null
        val wantsNew = containsAny(workingNorm, *NEW_KEYWORDS)
        val wantsFavorites = containsAny(workingNorm, *FAVORITE_KEYWORDS)
        val wantsUnwatched = containsAny(workingNorm, *UNWATCHED_KEYWORDS) ||
            containsAny(workingNorm, "nevidel jsem", "jeste nevidene", "neokoukane")

        // Must have at least one structured search criterion beyond bare "movies"/"series"
        val hasStructuredCriterion = matchedGenres.isNotEmpty() ||
            matchedStudio != null ||
            tagHints.isNotEmpty() ||
            audioLangHint != null ||
            subtitleLangHint != null ||
            hasSubtitles != null ||
            years.isNotEmpty() ||
            minRating != null ||
            minRuntimeMin != null ||
            maxRuntimeMin != null ||
            qualityHint != null ||
            wantsWatched ||
            wantsRandom ||
            wantsOldest
        if (!hasStructuredCriterion) return null

        val wantsSeries = containsAny(workingNorm, *SERIES_KEYWORDS)
        val wantsCollections = containsAny(workingNorm, *COLLECTION_KEYWORDS)
        val wantsMovies = containsAny(workingNorm, *MOVIE_KEYWORDS)
        val mediaTypeHint = when {
            wantsSeries -> "Series"
            wantsCollections -> "BoxSet"
            wantsMovies -> "Movie"
            else -> null
        }

        val sortBy: String?
        val sortOrder: String
        when {
            wantsRandom -> { sortBy = "Random"; sortOrder = "Descending" }
            wantsOldest -> { sortBy = "PremiereDate"; sortOrder = "Ascending" }
            wantsNew -> { sortBy = "DateCreated"; sortOrder = "Descending" }
            wantsBest -> { sortBy = "CommunityRating"; sortOrder = "Descending" }
            else -> { sortBy = null; sortOrder = "Descending" }
        }

        // Strip all recognized filter/nav/preposition words and verify NO unknown movie-title words remain
        // (so "najdi film Horor na Elm Street" stays a title search, NOT a genre filter!)
        val allowedLeftover = buildSet {
            addAll(LIBRARY_FILLER_TOKENS)
            addAll(FILTER_SEARCH_NOISE_WORDS)
            MOVIE_KEYWORDS.forEach { addAll(it.split(" ")) }
            SERIES_KEYWORDS.forEach { addAll(it.split(" ")) }
            COLLECTION_KEYWORDS.forEach { addAll(it.split(" ")) }
            NEW_KEYWORDS.forEach { addAll(it.split(" ")) }
            BEST_KEYWORDS.forEach { addAll(it.split(" ")) }
            UNWATCHED_KEYWORDS.forEach { addAll(it.split(" ")) }
            FAVORITE_KEYWORDS.forEach { addAll(it.split(" ")) }
            SEARCH_PREFIXES.forEach { addAll(it.trim().split(" ")) }
            OPEN_ITEM_PREFIXES.forEach { addAll(it.trim().split(" ")) }
        }
        val leftover = workingNorm.split(Regex("\\s+"))
            .filter { it.isNotBlank() && it !in allowedLeftover }
        if (leftover.isNotEmpty()) return null

        val label = buildList {
            if (wantsRandom) add("Náhodné")
            if (wantsOldest) add("Nejstarší")
            if (wantsNew) add("Nejnovější")
            if (wantsBest && minRating == null) add("Nejlepší")
            if (wantsFavorites) add("Oblíbené")
            if (wantsUnwatched) add("Neshlédnuté")
            if (wantsWatched) add("Zhlédnuté")
            if (wantsResumable) add("Rozkoukané")
            if (qualityHint != null) add(qualityHint)
            if (audioLangHint == "ces") add("Česky")
            if (audioLangHint == "slk") add("Slovensky")
            if (audioLangHint == "eng") add("Anglicky")
            if (subtitleLangHint == "ces") add("CZ titulky")
            else if (subtitleLangHint == "eng") add("EN titulky")
            else if (hasSubtitles == true) add("Titulky")
            if (matchedStudio != null) add(matchedStudio.displayLabel)
            if ("true_story" in tagHints) add("Skutečná událost")
            if ("christmas" in tagHints) add("Vánoční")
            matchedGenres.forEach { add(it.displayLabel) }
            when (mediaTypeHint) {
                "Movie" -> add("Filmy")
                "Series" -> add("Seriály")
                "BoxSet" -> add("Kolekce")
            }
            if (years.size == 1) add("${years.first()}")
            else if (years.size > 1) add("${years.first()}–${years.last()}")
            if (minRating != null) add("★ ${minRating}+")
            if (maxRuntimeMin != null) add("≤ ${maxRuntimeMin}m")
            if (minRuntimeMin != null) add("≥ ${minRuntimeMin}m")
            if (personAction != null) add(personAction.personQuery)
        }.joinToString(" • ")

        return VoiceAction.SearchFiltered(
            mediaTypeHint = mediaTypeHint,
            genreKeys = matchedGenres.map { it.key }.distinct(),
            years = years.distinct(),
            minRating = minRating,
            minRuntimeMinutes = minRuntimeMin,
            maxRuntimeMinutes = maxRuntimeMin,
            qualityHint = qualityHint,
            studioHint = matchedStudio?.key,
            tagHints = tagHints.distinct(),
            audioLangHint = audioLangHint,
            subtitleLangHint = subtitleLangHint,
            hasSubtitles = hasSubtitles,
            sortBy = sortBy,
            sortOrder = sortOrder,
            onlyFavorites = if (wantsFavorites) true else null,
            onlyUnwatched = if (wantsUnwatched) true else null,
            onlyWatched = if (wantsWatched) true else null,
            onlyResumable = if (wantsResumable) true else null,
            personQuery = personAction?.personQuery,
            roleHint = personAction?.roleHint,
            displayLabel = label
        )
    }

    fun resolveStudioNames(studioKey: String, serverStudios: List<EmbyItem>): List<String> {
        val def = STUDIO_DEFINITIONS.firstOrNull { it.key == studioKey } ?: return emptyList()
        val aliasNorms = def.serverAliases.map(::normalizeCzech)
        val matched = serverStudios.map { it.name }.filter { sName ->
            val sn = normalizeCzech(sName)
            aliasNorms.any { a -> sn == a || sn.contains(a) }
        }
        return if (matched.isNotEmpty()) matched else def.serverAliases.take(2)
    }

    /**
     * Resolves canonical genre keys (e.g. "scifi", "action") to the actual genre names
     * returned by the user's Emby/Jellyfin `/Genres` endpoint (handling CS/EN metadata).
     */
    fun resolveGenreNames(genreKeys: List<String>, serverGenres: List<EmbyItem>): List<String> {
        val result = linkedSetOf<String>()
        for (key in genreKeys) {
            val def = GENRE_DEFINITIONS.firstOrNull { it.key == key } ?: continue
            val aliasNorms = def.serverAliases.map(::normalizeCzech).toSet()
            val matchedServer = serverGenres.map { it.name }.filter { serverName ->
                val sNorm = normalizeCzech(serverName)
                sNorm in aliasNorms || aliasNorms.any { a -> sNorm.contains(a) || (sNorm.length >= 4 && a.contains(sNorm)) }
            }
            if (matchedServer.isNotEmpty()) {
                result.addAll(matchedServer)
            } else {
                result.addAll(def.serverAliases.take(2))
            }
        }
        return result.toList()
    }

    fun itemMatchesGenreKeys(item: EmbyItem, genreKeys: List<String>): Boolean {
        if (genreKeys.isEmpty()) return true
        val itemGenresNorm = item.genres.map(::normalizeCzech)
        if (itemGenresNorm.isEmpty()) return false
        return genreKeys.all { key ->
            val def = GENRE_DEFINITIONS.firstOrNull { it.key == key } ?: return@all false
            val aliasNorms = def.serverAliases.map(::normalizeCzech)
            itemGenresNorm.any { ig -> aliasNorms.any { a -> ig == a || ig.contains(a) } }
        }
    }

    private val HOME_COMMANDS = setOf(
        "domu", "doomu", "domoo", "doumu", "domuv", "domun", "domov", "doma",
        "hlavni obrazovka", "hlavni stranka", "hlavni menu", "hlavni panel",
        "domovska obrazovka", "domovska stranka", "uvodni obrazovka", "uvodni stranka",
        "uvod", "na uvod", "home", "na zacatek", "zacatek", "zpet domu", "menu",
        "startseite", "start", "strona glowna", "inicio", "accueil", "головна", "додому", "главная", "домой"
    )
    private val BACK_COMMANDS = setOf(
        "zpet", "spat", "zavrit", "zavriet", "zavri to", "navrat", "back", "vrat se", "zpatky", "predchozi",
        "zuruck", "schliessen", "wstecz", "powrot", "atras", "volver", "retour", "назад", "закрити", "закрыть"
    )
    private val SETTINGS_COMMANDS = setOf(
        "nastaveni", "nastavenia", "predvolby", "konfigurace", "moznosti", "volby",
        "settings", "options", "config", "einstellungen", "ustawienia",
        "ajustes", "configuracion", "parametres", "налаштування", "настройки"
    )
    private val LOGOUT_COMMANDS = setOf(
        "zmenit uzivatele", "prepni uzivatele", "zmenit profil", "prepni profil",
        "odhlasit", "odhlasit se", "logout", "sign out",
        "abmelden", "wyloguj", "cerrar sesion", "deconnexion", "вийти", "выйти"
    )
    private val REFRESH_COMMANDS = setOf(
        "obnovit", "aktualizovat", "obnov", "aktualizuj", "znovu nacist", "nacti znovu",
        "refresh", "reload", "aktualisieren", "odswiez", "actualizar", "actualiser", "оновити", "обновить"
    )
    private val SEARCH_COMMANDS = setOf(
        "hledat", "vyhledavani", "vyhledat", "hladat", "vyhladat", "najit", "lupa", "search",
        "suchen", "suche", "szukaj", "buscar", "rechercher", "пошук", "поиск"
    )

    private val PLAY_PREFIXES = listOf(
        // CS / SK
        "prehrat od zacatku ", "pustit od zacatku ", "pust od zacatku ", "spustit od zacatku ",
        "prehraj od zacatku ", "od zacatku ", "prehrat od zaciatku ", "pustit od zaciatku ",
        "chci se podivat na ", "podivame se na ", "kouknem na ", "rad bych videl ",
        "chci pustit ", "chci prehrat ", "chci videt film ", "chci videt serial ",
        "pust mi film ", "pust mi serial ", "pust mi epizodu ", "pust mi kolekci ", "pust mi ",
        "dej tam film ", "dej tam serial ", "dej tam ", "hod tam ", "nahod ", "rozjed ",
        "otevri film ", "otevri serial ", "otevri kolekci ", "otevri sagu ",
        "zapni film ", "zapni serial ", "zapnout ", "zapni ",
        "prehrat film ", "prehrat serial ", "prehrat epizodu ", "prehrat kolekci ",
        "pust film ", "pust serial ", "pust epizodu ", "pust kolekci ",
        "spust film ", "spust serial ", "spust epizodu ", "pustit film ", "pustit serial ",
        "prehrat ", "prehraj ", "pustit ", "pust ", "spustit ", "spust ",
        // EN
        "play from the beginning ", "play from beginning ", "play from start ",
        "open movie ", "open series ", "open show ", "open collection ",
        "play movie ", "play series ", "play show ", "play episode ", "play ", "watch ",
        // DE
        "von vorne abspielen ", "abspiele ", "abspielen ", "spiele ", "starte ",
        // PL
        "odtworz od poczatku ", "odtworz ", "wlacz ", "zagraj ",
        // ES
        "reproducir desde el principio ", "reproducir ", "reproduce ",
        // FR
        "lire depuis le debut ", "lire ", "regarder ",
        // UK / RU
        "відтворити з початку ", "відтворити ", "включи ", "включить ", "воспроизвести ", "смотреть "
    )

    private data class ParsedPlayTarget(
        val cleanQuery: String,
        val mediaTypeHint: String? = null,
        val seasonNumber: Int? = null,
        val episodeNumber: Int? = null
    )

    private val PLAY_MOVIE_WORDS = setOf("film", "filmy", "filmu", "filmech", "movie", "movies", "snimek", "snimky")
    private val PLAY_SERIES_WORDS = setOf("serial", "serialy", "serialu", "seriale", "series", "show", "shows", "porad", "porady")
    private val PLAY_COLLECTION_WORDS = setOf("kolekce", "kolekci", "kolekcia", "kolekciu", "collection", "collections", "boxset", "saga", "sagu")
    private val PLAY_EPISODE_WORDS = setOf("epizoda", "epizodu", "dil", "díl")
    private val PLAY_NOISE_FIRST_WORDS = setOf(
        "mi", "nam", "prosim", "ten", "tu", "to", "na", "do", "the", "a", "an", "video",
        "jdi", "bez", "skoc", "prepni", "prejdi", "prepnout", "zajdi", "otevri", "otvor",
        "otevrit", "ukaz", "zobraz", "go", "open", "switch"
    )

    private val CZECH_ORDINALS = mapOf(
        "prvni" to 1, "jedna" to 1, "1" to 1,
        "druha" to 2, "druhy" to 2, "druhou" to 2, "dva" to 2, "dve" to 2, "2" to 2,
        "treti" to 3, "tri" to 3, "3" to 3,
        "ctvrta" to 4, "ctvrty" to 4, "ctvrtou" to 4, "ctyri" to 4, "4" to 4,
        "pata" to 5, "paty" to 5, "patou" to 5, "pet" to 5, "5" to 5,
        "sesta" to 6, "sesty" to 6, "sestou" to 6, "sest" to 6, "6" to 6,
        "sedma" to 7, "sedmy" to 7, "sedmou" to 7, "sedm" to 7, "7" to 7,
        "osma" to 8, "osmy" to 8, "osmou" to 8, "osm" to 8, "8" to 8,
        "devata" to 9, "devaty" to 9, "devatou" to 9, "devet" to 9, "9" to 9,
        "desata" to 10, "desaty" to 10, "desatou" to 10, "deset" to 10, "10" to 10
    )

    private fun parsePlayTarget(prefixNorm: String, rawInput: String): ParsedPlayTarget {
        var mediaTypeHint: String? = when {
            containsAny(prefixNorm, "kolekc", "collection", "boxset", "saga", "sagu") -> "BoxSet"
            containsAny(prefixNorm, "serial", "series", "show") -> "Series"
            containsAny(prefixNorm, "film", "movie") -> "Movie"
            containsAny(prefixNorm, "epizod", "episode") -> "Episode"
            else -> null
        }

        val words = rawInput.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.toMutableList()
        while (words.isNotEmpty()) {
            val w = normalizeCzech(words.first())
            when {
                w in PLAY_NOISE_FIRST_WORDS -> words.removeAt(0)
                w in PLAY_COLLECTION_WORDS && words.size > 1 -> {
                    if (mediaTypeHint == null) mediaTypeHint = "BoxSet"
                    words.removeAt(0)
                }
                w in PLAY_MOVIE_WORDS && words.size > 1 -> {
                    if (mediaTypeHint == null) mediaTypeHint = "Movie"
                    words.removeAt(0)
                }
                w in PLAY_SERIES_WORDS && words.size > 1 -> {
                    if (mediaTypeHint == null) mediaTypeHint = "Series"
                    words.removeAt(0)
                }
                w in PLAY_EPISODE_WORDS && words.size > 1 -> {
                    if (mediaTypeHint == null) mediaTypeHint = "Episode"
                    words.removeAt(0)
                }
                else -> break
            }
        }

        var working = words.joinToString(" ").trim()
        var seasonNum: Int? = null
        var episodeNum: Int? = null

        // Pattern: S02E03 / s2 e3
        Regex("(?i)\\bs(\\d{1,2})\\s*e(\\d{1,3})\\b").find(working)?.let { m ->
            seasonNum = m.groupValues[1].toIntOrNull()
            episodeNum = m.groupValues[2].toIntOrNull()
            working = working.removeRange(m.range).trim()
            mediaTypeHint = "Series"
        }

        // Pattern: "2. serie 3. dil", "serie 2 dil 3", "druha serie treti dil", "season 2 episode 3"
        val workingNorm = normalizeCzech(working)
        val ordKeys = CZECH_ORDINALS.keys.sortedByDescending { it.length }.joinToString("|")
        val seasonMatch = Regex("\\b($ordKeys|\\d{1,2})\\.?\\s*(?:serie|serii|rada|radu|season|sezona|sezonu)\\b").find(workingNorm)
            ?: Regex("\\b(?:serie|serii|rada|season|sezona)\\s+($ordKeys|\\d{1,2})\\b").find(workingNorm)
        val epMatch = Regex("\\b($ordKeys|\\d{1,3})\\.?\\s*(?:dil|epizoda|epizodu|episode|ep)\\b").find(workingNorm)
            ?: Regex("\\b(?:dil|epizoda|epizodu|episode|ep)\\s+($ordKeys|\\d{1,3})\\b").find(workingNorm)

        if (seasonMatch != null) {
            val token = seasonMatch.groupValues[1]
            seasonNum = CZECH_ORDINALS[token] ?: token.toIntOrNull()
            mediaTypeHint = "Series"
        }
        if (epMatch != null) {
            val token = epMatch.groupValues[1]
            episodeNum = CZECH_ORDINALS[token] ?: token.toIntOrNull()
            if (mediaTypeHint == null) mediaTypeHint = "Series"
        }

        // Remove matched season/episode words from the end of the title
        if (seasonMatch != null || epMatch != null) {
            val origTokens = working.split(Regex("\\s+")).filter { it.isNotBlank() }
            val normTokens = origTokens.map { normalizeCzech(it) }
            val dropIndices = mutableSetOf<Int>()
            fun markTokensMatching(phrase: String) {
                val pTokens = phrase.split(" ").filter { it.isNotBlank() }
                if (pTokens.isEmpty()) return
                for (i in 0..(normTokens.size - pTokens.size)) {
                    if (normTokens.subList(i, i + pTokens.size) == pTokens) {
                        for (k in i until i + pTokens.size) dropIndices.add(k)
                    }
                }
            }
            seasonMatch?.value?.let(::markTokensMatching)
            epMatch?.value?.let(::markTokensMatching)
            working = origTokens.filterIndexed { idx, _ -> idx !in dropIndices }.joinToString(" ").trim()
        }

        // Also handle trailing "film" / "serial" / "kolekce" if user said "pust Matrix film"
        val finalWords = working.split(Regex("\\s+")).filter { it.isNotBlank() }.toMutableList()
        if (finalWords.size > 1) {
            val lastNorm = normalizeCzech(finalWords.last())
            when {
                lastNorm in PLAY_COLLECTION_WORDS && mediaTypeHint == null -> {
                    mediaTypeHint = "BoxSet"
                    finalWords.removeAt(finalWords.lastIndex)
                }
                lastNorm in PLAY_MOVIE_WORDS && mediaTypeHint == null -> {
                    mediaTypeHint = "Movie"
                    finalWords.removeAt(finalWords.lastIndex)
                }
                lastNorm in PLAY_SERIES_WORDS && mediaTypeHint == null -> {
                    mediaTypeHint = "Series"
                    finalWords.removeAt(finalWords.lastIndex)
                }
            }
        }

        return ParsedPlayTarget(
            cleanQuery = finalWords.joinToString(" ").trim().trim(',', '.', '!', '?'),
            mediaTypeHint = mediaTypeHint,
            seasonNumber = seasonNum,
            episodeNumber = episodeNum
        )
    }

    private fun parseAppNavigationCommand(norm: String): VoiceAction? {
        // Explicit YouTube search ("najdi na youtube ...", "pust na youtube ...", "youtube ...")
        val ytMatch = Regex("^(?:otevri|jdi do|jdi na|bez na|skoc do|skoc na|prepni na|spust|pust|najdi|vyhledej|hledej|ukaz|open|go to|search)?\\s*(?:na\\s+|v\\s+|on\\s+)?(?:youtube|joutub|jutub|yuotube|you tube)u?\\s*(.*)$").find(norm)
        if (ytMatch != null && (norm.startsWith("youtube") || norm.startsWith("joutub") || norm.startsWith("jutub") || norm.startsWith("yuotube") || norm.startsWith("you tube") || containsAny(norm, "na youtube", "v youtube", "on youtube", "otevri youtube", "jdi do youtube", "jdi na youtube", "bez na youtube", "skoc do youtube", "prepni na youtube", "open youtube", "go to youtube"))) {
            val ytQuery = ytMatch.groupValues.getOrNull(1)?.trim()
                ?.removePrefix("a najdi ")
                ?.removePrefix("a vyhledej ")
                ?.removePrefix("a pust ")
                ?.removePrefix("a zobraz ")
                ?.removePrefix("and search ")
                ?.removePrefix("and play ")
                ?.trim()
            return VoiceAction.OpenYouTube(query = ytQuery?.takeIf { it.isNotBlank() })
        }

        val hasNavVerb = containsAny(
            norm,
            "otevri", "otvor", "jdi do", "jdi na", "bez do", "bez na", "skoc do", "skoc na",
            "prepni do", "prepni na", "prejdi do", "prejdi na", "vrat se na", "vrat se do",
            "jdeme na", "jdeme do", "dej mi", "dej me", "zapni", "ukaz", "zobraz", "chci",
            "chci jit", "prepnout na", "prepnout do", "otevrit", "zobrazit",
            "open ", "go to ", "switch to ", "show "
        )

        // Settings with optional specific category
        if (containsAny(norm, "nastaveni", "nastavenia", "predvolby", "konfigurac", "settings", "einstellungen", "ustawienia", "ajustes", "parametres", "налаштування", "настройки")) {
            val cat = when {
                containsAny(norm, "zvuk", "audio", "passthrough", "dolby", "dts", "atmos", "dabing", "sound") -> "audio"
                containsAny(norm, "titulk", "subtitle", "opensubtitles") -> "subtitles"
                containsAny(norm, "pocasi", "weather", "mesto", "poloh") -> "weather"
                containsAny(norm, "sporic", "uspani", "casovac", "sleep", "screensaver") -> "screensaver"
                containsAny(norm, "launcher", "asistent", "mikrofon", "assistant", "adb") -> "launcher"
                containsAny(norm, "ovladac", "tlacitk", "mapovani", "klaves", "remote", "button") -> "remote"
                containsAny(norm, "jazyk", "rozhrani", "vzhled", "klavesnic", "tema", "motiv", "font", "language", "interface", "display") -> "display"
                containsAny(norm, "umela", "hlas", "voice", "gemini", "openai", "api") || Regex("\\bai\\b").containsMatchIn(norm) -> "ai_voice"
                containsAny(norm, "server", "ucet", "account", "emby", "jellyfin", "profil", "uzivatel") -> "server"
                containsAny(norm, "offline", "stazen", "stahovan", "cache", "mezipamet", "ulozist", "download") -> "offline"
                containsAny(norm, "zabezpeceni", "bezpecnost", "pin", "rodicovsk", "zamek", "heslo", "security") -> "security"
                containsAny(norm, "system", "wifi", "wi-fi", "sit", "bluetooth", "cec", "hdmi", "ssh", "aktualizac", "verze") -> "system"
                containsAny(norm, "prehravan", "prehravac", "video", "bitrate", "kvalit", "rozlisen", "intro", "playback") -> "playback"
                else -> null
            }
            if (cat != null || hasNavVerb) return VoiceAction.OpenSettings(categoryHint = cat)
        }

        // Weather
        if (norm in setOf("pocasi", "predpoved", "predpoved pocasi", "teplota", "weather", "wetter", "pogoda", "clima", "meteo", "погода") ||
            (hasNavVerb && containsAny(norm, "pocasi", "predpoved", "weather", "wetter", "pogoda", "meteo", "погода")) ||
            containsAny(norm, "jake je pocasi", "jake bude pocasi", "jak je venku", "kolik je stupnu", "kolik je venku", "bude prset", "ma prset", "jaka je teplota", "what is the weather", "whats the weather")
        ) {
            return VoiceAction.OpenWeather
        }

        // File Manager
        if (norm in setOf("soubory", "spravce souboru", "pruzkumnik", "usb", "flashka", "disk", "slozky", "uloziste", "file manager", "files", "dateien", "pliki", "archivos", "fichiers", "файли", "файлы") ||
            (hasNavVerb && containsAny(norm, "soubor", "pruzkumnik", "usb", "flashk", "slozk", "file manager", "files", "dateien", "pliki", "archivos", "fichiers", "файл"))
        ) {
            return VoiceAction.OpenFileManager
        }

        // Apps Drawer / Launcher apps
        if (norm in setOf("aplikace", "moje aplikace", "apky", "programy", "nainstalovane aplikace", "seznam aplikaci", "apps", "launcher", "menu aplikaci", "приложения", "додатки") ||
            (hasNavVerb && containsAny(norm, "aplikac", "apky", "programy", "apps", "launcher", "приложен", "додатк"))
        ) {
            return VoiceAction.OpenApps
        }

        // Favorites — only open dedicated Favorites screen if user did NOT specify Movies/Series/Collections
        val mentionsLibType = containsAny(norm, *MOVIE_KEYWORDS) || containsAny(norm, *SERIES_KEYWORDS) || containsAny(norm, *COLLECTION_KEYWORDS) || containsAny(norm, *MUSIC_KEYWORDS)
        if (!mentionsLibType && (
                norm in setOf("oblibene", "moje oblibene", "ulozene", "srdicka", "zalozky", "co mam rad", "favorites", "favourites", "favoriten", "ulubione", "favoritos", "favoris", "улюблені", "избранное") ||
                    (hasNavVerb && containsAny(norm, "obliben", "obluben", "srdick", "favorite", "favourite", "ulubion", "favorit", "улюблен", "избранн"))
                )
        ) {
            return VoiceAction.OpenFavorites
        }

        // Server Admin / System Controls
        if (hasNavVerb && containsAny(norm, "sprava serveru", "administrace", "admin server", "server admin", "admin")) {
            return VoiceAction.OpenServerAdmin
        }
        if (hasNavVerb && containsAny(norm, "systemove nastaveni", "systemove ovladani", "system controls", "ovladani systemu")) {
            return VoiceAction.OpenSystemControls
        }

        return null
    }
    private val FROM_START_MARKERS = listOf("zacatku", "zaciatku", "beginning", "start", "vorne", "poczatku", "principio", "debut", "початку", "начала")
    private val GENERIC_PLAY_TARGETS = setOf(
        "film", "filmy", "serial", "serialy", "epizoda", "epizodu", "movie", "series", "episode",
        "toto", "tohle", "vybrane", "vybrany", "rozkliknute", "rozkoukanou", "this", "das", "ceci"
    )
    private val PLAY_EXACT_COMMANDS = setOf(
        "prehrat", "prehraj", "pust", "pustit", "spustit", "spust", "play", "pokracovat", "resume",
        "abspielen", "weiter", "odtworz", "reproducir", "lire", "відтворити", "воспроизвести"
    )
    private val PLAY_FROM_START_EXACT_COMMANDS = setOf(
        "prehrat od zacatku", "od zacatku", "play from start", "play from beginning", "von vorne"
    )

    private val INFO_PREFIXES = listOf(
        "informace o ", "informacie o ", "podrobnosti o ", "detail ", "info o ", "ukaz informace ",
        "info about ", "details about ", "infos zu ", "szczegoly ", "detalles de ", "details sur ",
        "деталі ", "информация о "
    )
    private val INFO_EXACT_COMMANDS = setOf(
        "informace", "informacie", "podrobne informace", "podrobnosti", "detail", "info", "details",
        "szczegoly", "detalles", "деталі", "подробности"
    )
    private val MARK_WATCHED_COMMANDS = setOf(
        "oznacit jako shlednute", "oznac jako shlednute", "shlednuto", "videl jsem", "pozrete",
        "mark watched", "mark as watched", "watched", "als gesehen markieren", "obejrzane",
        "marcar como visto", "marquer comme vu", "переглянуто", "просмотрено"
    )
    private val MARK_UNWATCHED_COMMANDS = setOf(
        "oznacit jako neshlednute", "oznac jako neshlednute", "neshlednuto", "nevidel jsem", "nepozrete",
        "mark unwatched", "mark as unwatched", "unwatched", "als ungesehen markieren", "nieobejrzane",
        "marcar como no visto", "marquer comme non vu", "не переглянуто", "не просмотрено"
    )
    private val TOGGLE_FAVORITE_COMMANDS = setOf(
        "pridat do oblibenych", "odebrat z oblibenych", "oblibit", "oblubene",
        "favorite", "add to favorites", "toggle favorite", "favorit", "ulubione",
        "favorito", "favori", "улюблене", "избранное"
    )

    private val NEW_KEYWORDS = arrayOf(
        "nove", "novy", "novych", "nejnovejsi", "najnovsie", "nedavno pridane", "pridane",
        "newest", "recently added", "latest", "neu", "neueste", "nowe", "najnowsze",
        "nuevas", "nuevos", "recientes", "nouveaux", "recents", "нові", "новые", "недавние"
    )
    private val BEST_KEYWORDS = arrayOf(
        "nejlepsi", "najlepsie", "nejlepe hodnocene", "hodnoceni", "top", "best", "highest rated",
        "beste", "najlepsze", "mejores", "meilleurs", "найкращі", "лучшие"
    )
    private val UNWATCHED_KEYWORDS = arrayOf(
        "neshlednute", "nevidene", "nerozkoukane", "nepozrete", "neshlednutych", "nevidenych",
        "unwatched", "ungesehen", "nieobejrzane", "no vistos", "non vus", "непереглянуті", "непросмотренные"
    )
    private val IN_PROGRESS_KEYWORDS = arrayOf(
        "rozkoukan", "rozehran", "rozpracovan", "nedokoukan", "dokoukat", "pokracovat ve sledovani",
        "in progress", "continue watching", "weiterschauen"
    )
    private val FAVORITE_KEYWORDS = arrayOf(
        "oblibene", "oblibeny", "oblibenych", "oblubene", "favorites", "favourites", "favorite",
        "favoriten", "ulubione", "favoritos", "favoris", "улюблені", "избранные"
    )
    private val GENRE_NAV_KEYWORDS = arrayOf(
        "zanry", "zanru", "zanr", "podle zanru", "podle zanrov", "genres", "genre", "kategorie filmu"
    )
    private val RATING_NAV_KEYWORDS = arrayOf(
        "podle hodnoceni", "hodnoceni", "nejlepe hodnocene", "nejlepe hodnocenych", "by rating", "ratings"
    )
    private val MOVIE_KEYWORDS = arrayOf(
        "filmy", "film", "filmu", "filmech", "bijaky", "snimky", "movies", "movie", "filme", "peliculas", "pelicula",
        "фільми", "фільм", "фильмы", "фильм"
    )
    private val SERIES_KEYWORDS = arrayOf(
        "serialy", "serial", "serialu", "serialech", "seriale", "seros", "serose", "porady",
        "tv shows", "shows", "series", "serien", "serie", "серіали", "сериалы"
    )
    private val COLLECTION_KEYWORDS = arrayOf(
        "kolekce", "kolekci", "kolekcich", "kolekcia", "kolekciu", "collection", "collections",
        "boxset", "boxsets", "saga", "sagu", "sagy", "trilogie", "trilogii", "tetralogie",
        "filmove serie", "serie filmu", "vsechny dily", "sady",
        "sammlungen", "kolekcje", "colecciones", "колекції", "коллекции"
    )
    private val MUSIC_KEYWORDS = arrayOf(
        "hudba", "hudbu", "hudby", "hudbe", "pisnicky", "alba", "koncerty",
        "music", "musik", "muzyka", "musica", "musique", "музика", "музыка"
    )
    private val PLAYLIST_KEYWORDS = arrayOf(
        "playlisty", "playlist", "playlistu", "seznamy", "playlists"
    )
    private val HOME_VIDEO_KEYWORDS = arrayOf(
        "fotky", "fotografie", "domaci videa", "videa", "photos", "home videos"
    )
    private val RESET_FILTER_KEYWORDS = arrayOf(
        "zrusit filtr", "zrus filtry", "vsechny filmy", "vsechny serialy", "vsechno",
        "clear filter", "reset filter", "filter zurucksetzen", "wyczysc filtr",
        "limpiar filtro", "effacer le filtre", "скинути фільтр", "сбросить фильтр"
    )
    private val SORT_YEAR_KEYWORDS = arrayOf("podle roku", "podle let", "roky", "roku vydani", "by year", "years", "nach jahr", "po roku", "por ano", "par annee", "за роком", "по году")
    private val SORT_NAME_KEYWORDS = arrayOf("podle nazvu", "abecedy", "abecedne", "by name", "nach name", "alfabetycznie", "por nombre", "par nom", "за назвою", "по названию")

    private val LIBRARY_FILLER_TOKENS = setOf(
        "otevri", "otevrit", "otvor", "jdi", "jit", "bez", "skoc", "prepni", "prepnout",
        "prejdi", "prejit", "vrat", "se", "do", "na", "ve", "v", "co", "mam", "mame",
        "ukaz", "ukazat", "zobraz", "zobrazit", "dej", "mi", "nam", "vytahni", "moje", "me",
        "sekce", "sekci", "kategorie", "kategorii", "zalozka", "zalozku", "zalozce",
        "stranka", "stranku", "strance", "obrazovka", "obrazovku", "obrazovce", "seznam",
        "vse", "vsech", "vsechny", "vsechno", "prosim", "chci", "bych", "chtel", "muzes", "muzeme",
        "ted", "zase", "radsi", "radeji", "podivat", "kouknout", "nove", "novy", "novych",
        "nejnovejsi", "nejnovejsich", "nejlepsi", "nejlepe", "hodnocene", "hodnocenych",
        "top", "oblibene", "oblibenych", "neshlednute", "neshlednutych", "nevidene", "nevidenych",
        "nerozkoukane", "rozkoukaneho", "rozehraneho", "sledovani", "podle", "nazvu",
        "roku", "let", "hodnoceni", "pridane", "nedavno", "knihovna", "knihovnu", "knihovny", "knihovne",
        "open", "show", "go", "to", "my", "all", "new", "best", "section", "library",
        "favorites", "unwatched", "offne", "zeige", "otworz", "pokaz", "abrir", "mostrar", "ouvrir", "montre"
    )

    private val OPEN_ITEM_PREFIXES = listOf(
        "jdi na ", "jdi do ", "bez na ", "bez do ", "skoc na ", "skoc do ",
        "prepni na ", "prepni do ", "prejdi na ", "prejdi do ",
        "prepnout na ", "prepnout do ", "zajdi na ", "zajdi do ",
        "otevri ", "otvor ", "otevrit ",
        "go to ", "switch to ", "open "
    )

    private val SEARCH_PREFIXES = listOf(
        "najdi mi ", "vyhledej mi ", "hledej mi ", "ukaz mi ", "zobraz mi ", "chci najit ", "podivej se po ",
        "mas tu ", "mate tu ", "je tu ", "je tady ",
        "najdi ", "vyhledej ", "hledej ", "hledat ", "ukaz ", "zobraz ", "vyhladaj ", "search ", "find ",
        "suche ", "suchen ", "finde ", "szukaj ", "znajdz ", "buscar ", "busca ",
        "rechercher ", "cherche ", "знайди ", "пошук ", "найди ", "поиск "
    )

    private val CONVERSATIONAL_PHRASES = listOf(
        // CS / SK
        "chtel bych", "chtela bych", "chci videt", "chci nej", "doporuc", "navrhni", "porad",
        "chcel by som", "chcem vidiet", "odporuc", "mam chut", "hledam neco", "hladam nieco",
        "najdi mi", "co bych", "co si pustit", "co si mam", "co pustit", "prekvap me",
        "jaky film", "jaky serial", "jakou pohadku", "jakou komedii",
        "neco o ", "neco s ", "neco kde ", "neco jako ", "neco bez ", "neco na ",
        "nieco o ", "nieco ako ", "nieco bez ", "s dejem", "s tematem", "o cem je", "podobn",
        "ve stylu ", "v stylu ", "film o ", "film kde ", "film s ", "film od ", "film bez ", "film jako ", "film z ",
        "filmy o ", "filmy kde ", "filmy s ", "filmy od ", "filmy bez ", "filmy z ",
        "serial o ", "serial kde ", "serial s ", "serial od ", "serial bez ", "serial jako ",
        "serialy o ", "serialy kde ", "serialy s ", "serialy od ", "serialy bez ",
        "nejaky film", "nejakou", "nejakej", "nejaky serial", "neco vtipn", "neco akcn",
        "neco strasideln", "neco napinav", "neco kratk", "neco dlouh", "neco nov", "neco star",
        "neco z ", "kde hraje", "od reziser", "co tam mate", "co mate na", "asistent", "ai ",
        "kdo hraje v ", "obsazeni ", "jake ma hodnoceni ", "kdy vysel ", "vysvetleni konce ",
        "konec filmu ", "jak se jmenuje film kde",
        // EN
        "recommend", "suggest", "similar to", "something like", "something funny", "something scary",
        "what should i watch", "without ", "directed by", "starring ", "movie about ", "film about ", "show about ",
        // DE
        "empfiehl", "vorschlag", "ahnlich wie", "etwas wie", "etwas ohne ", "ohne ", "was soll ich", "film uber ", "serie uber ",
        // PL
        "polec", "zaproponuj", "podobn", "cos jak", "cos bez ", "bez ", "co obejrzec", "film o ", "serial o ",
        // ES
        "recomienda", "sugiere", "parecid", "algo como", "algo sin ", "sin ", "que veo", "pelicula sobre ", "serie sobre ",
        // FR
        "recommande", "suggere", "similaire a", "quelque chose comme", "sans ", "quoi regarder", "film sur ", "serie sur ",
        // UK / RU
        "порадь", "рекомендуй", "подібн", "схож", "що подивитися", "фільм про ", "серіал про ", "без ",
        "посоветуй", "порекомендуй", "похож", "что посмотреть", "фильм про ", "сериал про "
    )

    private val FILTER_SEARCH_NOISE_WORDS = setOf(
        "zanru", "zanr", "zanrov", "kategorie", "stylu", "druhu", "typu",
        "z", "ze", "ve", "v", "roku", "roky", "roce", "let", "leta", "od", "s", "se", "a", "i", "nebo",
        "hercem", "hereckou", "herecka", "herec", "rezisera", "reziserem", "reziser", "reziserky",
        "kde", "hraje", "hraji", "reziroval", "natocil", "rezie", "hlavni", "roli", "ktere", "kterych", "nichz",
        "hodnocenim", "hodnoceni", "rating", "hvezd", "hvezdicek", "nad", "pres", "alespon", "minimalne",
        "neco", "doporuc", "navrhni", "typ", "nejlepe", "nejnovejsi", "nejnovsi",
        "naposledy", "cerstve", "pribylo", "uz", "jsem", "videl", "nevidel", "jeste", "neokoukane",
        "zhlednute", "zhlednutych", "shlednute", "prehrane", "nedokoukane", "rozpracovane",
        "nahodny", "nahodna", "nahodne", "nahodnou", "random", "prekvap", "cokoliv",
        "stare", "stary", "starych", "nejstarsi", "klasiky", "klasiku", "klasika",
        "kratky", "kratke", "kratka", "kratkou", "kratkych", "dlouhy", "dlouhe", "dlouha", "dlouhou", "dlouhych",
        "hodina", "hodiny", "hodinu", "hodin", "minuta", "minuty", "minutu", "minut", "pul", "druhe",
        "studia", "studio", "produkce", "pro", "deti",
        "with", "from", "year", "genre", "rated", "above", "over", "best", "top", "newest", "latest"
    )

    private val STUDIO_DEFINITIONS = listOf(
        StudioDef("pixar", "Pixar", listOf("pixar"), listOf("Pixar")),
        StudioDef("disney", "Disney", listOf("disney"), listOf("Disney", "Walt Disney")),
        StudioDef("marvel", "Marvel", listOf("marvel"), listOf("Marvel")),
        StudioDef("dc", "DC", listOf("dc comics", "dc "), listOf("DC", "DC Comics", "DC Entertainment")),
        StudioDef("netflix", "Netflix", listOf("netflix"), listOf("Netflix")),
        StudioDef("hbo", "HBO", listOf("hbo"), listOf("HBO", "Max")),
        StudioDef("dreamworks", "DreamWorks", listOf("dreamworks", "dream works"), listOf("DreamWorks")),
        StudioDef("ghibli", "Ghibli", listOf("ghibli"), listOf("Studio Ghibli", "Ghibli")),
        StudioDef("warner", "Warner Bros", listOf("warner"), listOf("Warner Bros")),
        StudioDef("universal", "Universal", listOf("universal"), listOf("Universal")),
        StudioDef("paramount", "Paramount", listOf("paramount"), listOf("Paramount")),
        StudioDef("sony", "Sony", listOf("sony pictures", "sony "), listOf("Sony")),
        StudioDef("apple", "Apple TV+", listOf("apple tv", "apple"), listOf("Apple TV+", "Apple")),
        StudioDef("amazon", "Amazon", listOf("amazon prime", "amazon"), listOf("Amazon")),
        StudioDef("ct", "Česká televize", listOf("ceska televize", "ceske televize"), listOf("Česká televize"))
    )

    private val STUDIO_MATCH_TOKENS = setOf(
        "pixar", "pixaru", "disney", "disneyho", "marvel", "marvelu", "netflix", "netflixu",
        "hbo", "dreamworks", "ghibli", "warner", "universal", "paramount", "sony", "amazon", "amazonu"
    )

    private val GENRE_DEFINITIONS = listOf(
        GenreDef("scifi", "Sci-Fi", listOf("scifi", "sci fi", "science fiction", "vedeckofantast", "vedecko fantast", "postapo", "kyberpunk"), listOf("Sci-Fi", "Science Fiction", "Sci-Fi & Fantasy")),
        GenreDef("action", "Akční", listOf("akcni", "akcny", "action", "superhrdin"), listOf("Action", "Akční", "Akčný", "Action & Adventure")),
        GenreDef("adventure", "Dobrodružný", listOf("dobrodruzn", "adventure"), listOf("Adventure", "Dobrodružný", "Dobrodružné")),
        GenreDef("comedy", "Komedie", listOf("komedi", "comedy", "parodi", "satir"), listOf("Comedy", "Komedie", "Komédia")),
        GenreDef("horror", "Horor", listOf("horor", "horror"), listOf("Horror", "Horor")),
        GenreDef("thriller", "Thriller", listOf("thriller", "triler", "napinav", "spionaz", "psychologick"), listOf("Thriller")),
        GenreDef("drama", "Drama", listOf("drama", "dramat"), listOf("Drama")),
        GenreDef("fantasy", "Fantasy", listOf("fantasy", "fantast"), listOf("Fantasy", "Sci-Fi & Fantasy")),
        GenreDef("animation", "Animovaný", listOf("animovan", "animac", "animak", "anime", "animation"), listOf("Animation", "Animovaný", "Animované", "Anime")),
        GenreDef("family", "Rodinný", listOf("rodinn", "detsky", "detske", "pro deti", "family", "kids"), listOf("Family", "Rodinný", "Rodinné", "Kids")),
        GenreDef("fairytale", "Pohádky", listOf("pohadk"), listOf("Pohádka", "Pohádky", "Family", "Animation", "Fantasy")),
        GenreDef("crime", "Krimi", listOf("krimi", "detektiv", "noir", "crime"), listOf("Crime", "Krimi", "Kriminální")),
        GenreDef("mystery", "Mysteriózní", listOf("mysteriozn", "zahadn", "mystery"), listOf("Mystery", "Mysteriózní")),
        GenreDef("romance", "Romantický", listOf("romantick", "romance"), listOf("Romance", "Romantický", "Romantické")),
        GenreDef("documentary", "Dokumentární", listOf("dokument", "documentary"), listOf("Documentary", "Dokumentární", "Dokument")),
        GenreDef("war", "Válečný", listOf("valecn", "war"), listOf("War", "Válečný", "Válečné")),
        GenreDef("history", "Historický", listOf("historick", "history"), listOf("History", "Historický", "Historické")),
        GenreDef("biography", "Životopisný", listOf("zivotopisn", "biograf", "biography"), listOf("Biography", "Životopisný", "Biografický")),
        GenreDef("western", "Western", listOf("western", "kovbojk"), listOf("Western")),
        GenreDef("musical", "Muzikál", listOf("muzikal", "musical"), listOf("Musical", "Muzikál")),
        GenreDef("music", "Hudební", listOf("hudebn"), listOf("Music", "Hudební")),
        GenreDef("sport", "Sportovní", listOf("sportov", "sport"), listOf("Sport", "Sports", "Sportovní"))
    )

    private val NON_PERSON_WORDS = setOf(
        "o", "na", "do", "ve", "v", "ze", "z", "k", "bez", "pro", "jako", "ktery", "ktera", "ktere",
        "kde", "co", "jak", "ten", "ta", "to", "ty", "tim", "touto", "roku", "let", "loni", "dnes",
        "oscar", "oscara", "oscarem", "zombie", "upiry", "draky", "vesmir", "valce", "lasce", "psem"
    )

    private val SPOKEN_NUMBERS = mapOf(
        "jedna" to 1L, "jednu" to 1L, "jeden" to 1L,
        "dva" to 2L, "dve" to 2L, "tri" to 3L, "ctyri" to 4L, "pet" to 5L,
        "sest" to 6L, "sedm" to 7L, "osm" to 8L, "devet" to 9L, "deset" to 10L,
        "patnact" to 15L, "dvacet" to 20L, "tricet" to 30L, "petactyricet" to 45L
    )

    private val PLAYER_TOGGLE_COMMANDS = setOf(
        "prepni prehravani", "play pauza", "pauza play", "toggle play"
    )
    private val PLAYER_PAUSE_COMMANDS = setOf(
        "pauza", "pozastavit", "pozastav", "pozastav to", "zastav to", "stopni to", "pauzni to",
        "vypauzuj", "stuj", "moment", "vydrz", "pockej",
        "dej pauzu", "pause", "zastav na chvili", "wstrzymaj", "pausa", "пауза"
    )
    private val PLAYER_RESUME_COMMANDS = setOf(
        "pokracuj", "pokracovat", "prehrat", "play", "spust", "spust to", "pust to", "pust to dal",
        "hraj", "hraj dal", "jed dal", "jed", "dal", "bez", "odpauzuj", "zrus pauzu", "zrusit pauzu",
        "resume", "weiter", "fortsetzen",
        "wznow", "continuar", "reanudar", "reprendre", "продовжити", "продолжить"
    )
    private val PLAYER_STOP_COMMANDS = setOf(
        "stop", "zastavit", "ukoncit", "ukonci to", "zavrit", "zavri to", "vypni to",
        "vypni video", "vypni film", "vypni serial", "skonci", "dost", "odejdi z prehravace",
        "zastav prehravani", "zpet", "konec", "stopp", "beenden",
        "zatrzymaj", "detener", "parar", "arreter", "стоп", "зупинити", "остановить"
    )
    private val PLAYER_NEXT_COMMANDS = setOf(
        "dalsi", "dalsia", "dalsi epizoda", "dalsi dil", "pristi dil", "pristi epizoda",
        "dalsi cast", "dalsi video", "dalsi pisnicka", "nasledujici", "preskoc dil",
        "preskoc na dalsi", "preskocit", "next", "next episode",
        "nachste", "nachster", "nachstes", "nastepny", "nastepna", "siguiente", "suivant",
        "наступна", "наступний", "следующая", "следующий", "далее"
    )
    private val PLAYER_SEEK_FORWARD_KEYWORDS = arrayOf(
        "dopredu", "vpred", "preskoc dopredu", "pretoc dopredu", "skoc dopredu", "posun dopredu",
        "posun to dopredu", "posun to o ", "o kousek dopredu", "trochu dopredu", "forward", "skip forward",
        "vorspulen", "vorwarts", "do przodu", "adelantar", "avancer", "вперед"
    )
    private val PLAYER_SEEK_BACKWARD_KEYWORDS = arrayOf(
        "dozadu", "zpatky", "zpet", "pretoc zpatky", "pretoc dozadu", "skoc dozadu", "vrat to",
        "posun dozadu", "o kousek zpatky", "o kousek dozadu", "trochu dozadu", "trochu zpatky",
        "rewind", "back ", "go back", "zuruckspulen", "do tylu", "retroceder", "reculer", "назад"
    )
    private val PLAYER_SUBTITLES_OFF_KEYWORDS = arrayOf(
        "vypni titulky", "vypnout titulky", "bez titulku", "skryj titulky",
        "subtitles off", "turn off subtitles", "hide subtitles", "no subtitles",
        "untertitel aus", "wylacz napisy", "bez napisow", "subtitulos desactivados", "sin subtitulos",
        "desactiver les sous titres", "sans sous titres", "вимкнути субтитри", "выключить субтитры"
    )
    private val PLAYER_SUBTITLE_KEYWORDS = arrayOf(
        "titulky", "subtitle", "subtitles", "untertitel", "napisy", "subtitulos", "sous titres", "субтитри", "субтитры"
    )
    private val PLAYER_AUDIO_KEYWORDS = arrayOf(
        "zvuk", "dabing", "stopa", "jazyk", "audio", "tonspur", "dzwiek", "lektor", "langue", "аудіо", "аудио", "звук", "язык"
    )
}
