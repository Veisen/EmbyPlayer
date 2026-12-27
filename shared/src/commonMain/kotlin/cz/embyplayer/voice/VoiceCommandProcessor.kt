package cz.embyplayer.voice

import cz.embyplayer.model.EmbyItem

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

        // 2. Global navigation & system commands (all 9 UI languages)
        if (norm in HOME_COMMANDS) return VoiceAction.GoHome
        if (norm in BACK_COMMANDS) return VoiceAction.GoBack
        if (norm in SETTINGS_COMMANDS) return VoiceAction.OpenSettings
        if (norm in LOGOUT_COMMANDS) return VoiceAction.Logout
        if (norm in REFRESH_COMMANDS) return VoiceAction.Refresh
        if (norm in SEARCH_COMMANDS) return VoiceAction.OpenSearch

        // If user enabled "always AI" or the utterance is conversational / descriptive / plot-based,
        // send directly to AI Assistant instead of rigid keyword shortcuts.
        if (alwaysUseAi || isConversationalOrPlotQuery(norm)) {
            return VoiceAction.AskAiAssistant(trimmed)
        }

        // 3. Explicit playback commands (all 9 languages)
        for (prefix in PLAY_PREFIXES) {
            if (norm.startsWith(prefix)) {
                val rest = extractOriginalRemainder(trimmed, prefix.trim().split(" ").size)
                val restNorm = normalizeCzech(rest)
                if (isConversationalRest(restNorm)) {
                    return VoiceAction.AskAiAssistant(trimmed)
                }
                val fromBeginning = FROM_START_MARKERS.any { prefix.contains(it) }
                val targetQuery = if (restNorm.isBlank() || restNorm in GENERIC_PLAY_TARGETS) null else rest
                return VoiceAction.PlayFocusedOrSearch(
                    query = targetQuery,
                    resumeFromSaved = !fromBeginning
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

        // 5. Library / Category / Sort / Filter navigation commands
        val wantsNew = containsAny(norm, *NEW_KEYWORDS)
        val wantsBest = containsAny(norm, *BEST_KEYWORDS)
        val wantsUnwatched = containsAny(norm, *UNWATCHED_KEYWORDS)
        val wantsFavorites = containsAny(norm, *FAVORITE_KEYWORDS)
        val wantsMovies = containsAny(norm, *MOVIE_KEYWORDS)
        val wantsSeries = containsAny(norm, *SERIES_KEYWORDS)
        val wantsMusic = containsAny(norm, *MUSIC_KEYWORDS)
        val wantsResetFilter = containsAny(norm, *RESET_FILTER_KEYWORDS)

        val sortHint = when {
            wantsNew -> "DateCreated"
            wantsBest -> "CommunityRating"
            containsAny(norm, *SORT_YEAR_KEYWORDS) -> "PremiereDate"
            containsAny(norm, *SORT_NAME_KEYWORDS) -> "SortName"
            else -> null
        }

        val cleanTokens = norm.split(" ").filter { it.isNotBlank() && it !in LIBRARY_FILLER_TOKENS }.toSet()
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
        if (wantsUnwatched && !norm.contains(" ")) {
            return VoiceAction.OpenLibraryFiltered(collectionTypeHint = "movies", onlyUnwatched = true)
        }

        // 6. Explicit search prefixes (all 9 languages)
        for (prefix in SEARCH_PREFIXES) {
            if (norm.startsWith(prefix)) {
                val rest = extractOriginalRemainder(trimmed, prefix.trim().split(" ").size)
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
        val number = Regex("""\d+""").find(norm)?.value?.toLongOrNull() ?: return defaultSeconds
        return if (containsAny(norm, "minut", "minuten", "minute", "minuto", "хвилин", "минут", "min")) {
            number * 60L
        } else {
            number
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

    private val HOME_COMMANDS = setOf(
        "domu", "domov", "hlavni obrazovka", "hlavni stranka", "uvod", "home", "na zacatek",
        "startseite", "start", "strona glowna", "inicio", "accueil", "головна", "додому", "главная", "домой"
    )
    private val BACK_COMMANDS = setOf(
        "zpet", "spat", "zavrit", "zavriet", "navrat", "back", "vrat se", "zpatky", "predchozi",
        "zuruck", "schliessen", "wstecz", "powrot", "atras", "volver", "retour", "назад", "закрити", "закрыть"
    )
    private val SETTINGS_COMMANDS = setOf(
        "nastaveni", "nastavenia", "predvolby", "settings", "einstellungen", "ustawienia",
        "ajustes", "configuracion", "parametres", "налаштування", "настройки"
    )
    private val LOGOUT_COMMANDS = setOf(
        "zmenit uzivatele", "prepni uzivatele", "odhlasit", "odhlasit se", "logout", "sign out",
        "abmelden", "wyloguj", "cerrar sesion", "deconnexion", "вийти", "выйти"
    )
    private val REFRESH_COMMANDS = setOf(
        "obnovit", "aktualizovat", "obnov", "aktualizuj", "refresh", "reload",
        "aktualisieren", "odswiez", "actualizar", "actualiser", "оновити", "обновить"
    )
    private val SEARCH_COMMANDS = setOf(
        "hledat", "vyhledavani", "vyhledat", "hladat", "vyhladat", "najit", "search",
        "suchen", "suche", "szukaj", "buscar", "rechercher", "пошук", "поиск"
    )

    private val PLAY_PREFIXES = listOf(
        // CS / SK
        "prehrat od zacatku ", "pustit od zacatku ", "pust od zacatku ", "spustit od zacatku ",
        "prehraj od zacatku ", "od zacatku ", "prehrat od zaciatku ", "pustit od zaciatku ",
        "prehrat film ", "prehrat serial ", "prehrat epizodu ",
        "prehrat ", "prehraj ", "pustit ", "pust ", "spustit ", "spust ",
        // EN
        "play from the beginning ", "play from beginning ", "play from start ", "play ", "watch ",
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
        "neshlednute", "nevidene", "nerozkoukane", "nepozrete", "unwatched", "ungesehen",
        "nieobejrzane", "no vistos", "non vus", "непереглянуті", "непросмотренные"
    )
    private val FAVORITE_KEYWORDS = arrayOf(
        "oblibene", "oblibeny", "oblubene", "favorites", "favourites", "favorite",
        "favoriten", "ulubione", "favoritos", "favoris", "улюблені", "избранные"
    )
    private val MOVIE_KEYWORDS = arrayOf(
        "filmy", "film", "filmu", "movies", "movie", "filme", "peliculas", "pelicula",
        "фільми", "фільм", "фильмы", "фильм"
    )
    private val SERIES_KEYWORDS = arrayOf(
        "serialy", "serial", "serialu", "tv shows", "shows", "series", "serien", "serie",
        "seriale", "серіали", "сериалы"
    )
    private val MUSIC_KEYWORDS = arrayOf(
        "hudba", "hudbu", "pisnicky", "music", "musik", "muzyka", "musica", "musique", "музика", "музыка"
    )
    private val RESET_FILTER_KEYWORDS = arrayOf(
        "zrusit filtr", "zrus filtry", "vsechny filmy", "vsechny serialy", "vsechno",
        "clear filter", "reset filter", "filter zurucksetzen", "wyczysc filtr",
        "limpiar filtro", "effacer le filtre", "скинути фільтр", "сбросить фильтр"
    )
    private val SORT_YEAR_KEYWORDS = arrayOf("podle roku", "roku vydani", "by year", "nach jahr", "po roku", "por ano", "par annee", "за роком", "по году")
    private val SORT_NAME_KEYWORDS = arrayOf("podle nazvu", "abecedy", "abecedne", "by name", "nach name", "alfabetycznie", "por nombre", "par nom", "за назвою", "по названию")

    private val LIBRARY_FILLER_TOKENS = setOf(
        "otevri", "otvor", "jdi", "do", "ukaz", "zobraz", "nove", "novy", "novych", "nejnovejsi",
        "nejlepsi", "top", "oblibene", "neshlednute", "nevidene", "podle", "nazvu",
        "roku", "hodnoceni", "pridane", "nedavno", "open", "show", "go", "to", "new", "best",
        "favorites", "unwatched", "offne", "zeige", "otworz", "pokaz", "abrir", "mostrar", "ouvrir", "montre"
    )

    private val SEARCH_PREFIXES = listOf(
        "najdi ", "vyhledej ", "hledej ", "hledat ", "vyhladaj ", "search ", "find ",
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
        "filmy o ", "filmy kde ", "filmy od ", "filmy bez ", "filmy z ",
        "serial o ", "serial kde ", "serial s ", "serial od ", "serial bez ", "serial jako ",
        "serialy o ", "serialy kde ", "serialy od ", "serialy bez ",
        "nejaky film", "nejakou", "nejakej", "nejaky serial", "neco vtipn", "neco akcn",
        "neco strasideln", "neco napinav", "neco kratk", "neco dlouh", "neco nov", "neco star",
        "neco z ", "kde hraje", "od reziser", "co tam mate", "co mate na", "asistent", "ai ",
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

    private val PLAYER_PAUSE_COMMANDS = setOf(
        "pauza", "pozastavit", "pause", "zastav na chvili", "wstrzymaj", "pausa", "пауза"
    )
    private val PLAYER_RESUME_COMMANDS = setOf(
        "pokracuj", "pokracovat", "prehrat", "play", "spust", "resume", "weiter", "fortsetzen",
        "wznow", "continuar", "reanudar", "reprendre", "продовжити", "продолжить"
    )
    private val PLAYER_STOP_COMMANDS = setOf(
        "stop", "zastavit", "ukoncit", "zavrit", "zpet", "konec", "stopp", "beenden",
        "zatrzymaj", "detener", "parar", "arreter", "стоп", "зупинити", "остановить"
    )
    private val PLAYER_NEXT_COMMANDS = setOf(
        "dalsi", "dalsia", "dalsi epizoda", "dalsi dil", "preskocit", "next", "next episode",
        "nachste", "nachster", "nachstes", "nastepny", "nastepna", "siguiente", "suivant",
        "наступна", "наступний", "следующая", "следующий", "далее"
    )
    private val PLAYER_SEEK_FORWARD_KEYWORDS = arrayOf(
        "dopredu", "vpred", "preskoc dopredu", "pretoc dopredu", "forward", "skip forward",
        "vorspulen", "vorwarts", "do przodu", "adelantar", "avancer", "вперед"
    )
    private val PLAYER_SEEK_BACKWARD_KEYWORDS = arrayOf(
        "dozadu", "zpatky", "zpet", "pretoc zpatky", "pretoc dozadu", "rewind", "back ", "go back",
        "zuruckspulen", "do tylu", "retroceder", "reculer", "назад"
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
