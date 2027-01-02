package cz.sferaplay

import cz.sferaplay.i18n.AppLanguage
import cz.sferaplay.i18n.VoiceAiRuntimeText
import cz.sferaplay.model.EmbyItem
import cz.sferaplay.model.EmbyPerson
import cz.sferaplay.model.EmbyUserData
import cz.sferaplay.voice.AiAssistantClient
import cz.sferaplay.voice.LocalCatalogRecommender
import cz.sferaplay.voice.UserTasteProfile
import cz.sferaplay.voice.VoiceAction
import cz.sferaplay.voice.VoiceCommandProcessor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class VoiceCommandProcessorTest {

    private val sampleLibraries = listOf(
        EmbyItem(id = "lib-movies", name = "Filmy", collectionType = "movies"),
        EmbyItem(id = "lib-docs", name = "Filmy - Dokumenty", collectionType = "movies"),
        EmbyItem(id = "lib-fairytales", name = "Filmy - Pohádky", collectionType = "movies"),
        EmbyItem(id = "lib-music", name = "Hudba", collectionType = "music"),
        EmbyItem(id = "lib-tv", name = "TV seriály", collectionType = "tvshows"),
        EmbyItem(id = "lib-tv-docs", name = "TV seriály - Dokumenty", collectionType = "tvshows")
    )

    @Test
    fun newMoviesOpensMoviesSortedByDateCreated() {
        val action = VoiceCommandProcessor.parse(
            rawTranscript = "nové filmy",
            isPlayerActive = false,
            libraries = sampleLibraries,
            isInLibraryScreen = false
        )
        val open = assertIs<VoiceAction.OpenLibraryFiltered>(action)
        assertEquals("DateCreated", open.sortBy)
        assertEquals("Filmy", open.nameHint)
    }

    @Test
    fun specificMultiWordLibraryWinsOverGenericMovies() {
        val action = VoiceCommandProcessor.parse(
            rawTranscript = "otevři nové filmy pohádky",
            isPlayerActive = false,
            libraries = sampleLibraries,
            isInLibraryScreen = false
        )
        val open = assertIs<VoiceAction.OpenLibraryFiltered>(action)
        assertEquals("Filmy - Pohádky", open.nameHint)
        assertEquals("DateCreated", open.sortBy)
    }

    @Test
    fun playCommandsWithAndWithoutTitle() {
        val focusedPlay = VoiceCommandProcessor.parse(
            rawTranscript = "přehrát",
            isPlayerActive = false,
            libraries = sampleLibraries,
            isInLibraryScreen = true
        )
        assertEquals(VoiceAction.PlayFocusedOrSearch(query = null, resumeFromSaved = true), focusedPlay)

        val genericPlay = VoiceCommandProcessor.parse(
            rawTranscript = "přehrát filmy",
            isPlayerActive = false,
            libraries = sampleLibraries,
            isInLibraryScreen = true
        )
        assertEquals(VoiceAction.PlayFocusedOrSearch(query = null, resumeFromSaved = true), genericPlay)

        val namedPlay = VoiceCommandProcessor.parse(
            rawTranscript = "pusť od začátku Smrtonosná past",
            isPlayerActive = false,
            libraries = sampleLibraries,
            isInLibraryScreen = false
        )
        assertEquals(
            VoiceAction.PlayFocusedOrSearch(query = "Smrtonosná past", resumeFromSaved = false),
            namedPlay
        )
    }

    @Test
    fun playerControlsRecognizeSeekAndTracks() {
        val seekFwd = VoiceCommandProcessor.parse(
            rawTranscript = "přetoč dopředu 2 minuty",
            isPlayerActive = true,
            libraries = sampleLibraries,
            isInLibraryScreen = false
        )
        assertEquals(VoiceAction.PlayerSeekBy(120_000L), seekFwd)

        val audioCs = VoiceCommandProcessor.parse(
            rawTranscript = "český zvuk",
            isPlayerActive = true,
            libraries = sampleLibraries,
            isInLibraryScreen = false
        )
        assertEquals(VoiceAction.PlayerSelectAudioLanguage("ces"), audioCs)

        val subOff = VoiceCommandProcessor.parse(
            rawTranscript = "vypni titulky",
            isPlayerActive = true,
            libraries = sampleLibraries,
            isInLibraryScreen = false
        )
        assertEquals(VoiceAction.PlayerSelectSubtitleLanguage(null), subOff)
    }

    @Test
    fun unknownTitleFallsBackToSearch() {
        val action = VoiceCommandProcessor.parse(
            rawTranscript = "Matrix",
            isPlayerActive = false,
            libraries = sampleLibraries,
            isInLibraryScreen = false
        )
        assertEquals(VoiceAction.SearchQuery("Matrix"), action)
    }

    @Test
    fun conversationalPlotRequestsRouteToAiAssistant() {
        val plotReq = VoiceCommandProcessor.parse(
            rawTranscript = "chtěl bych vidět nějaký film kde někdo cestuje časem",
            isPlayerActive = false,
            libraries = sampleLibraries,
            isInLibraryScreen = false
        )
        assertIs<VoiceAction.AskAiAssistant>(plotReq)

        val moodReq = VoiceCommandProcessor.parse(
            rawTranscript = "pusť nějakou vtipnou komedii",
            isPlayerActive = false,
            libraries = sampleLibraries,
            isInLibraryScreen = false
        )
        assertIs<VoiceAction.AskAiAssistant>(moodReq)
    }

    @Test
    fun localCatalogRecommenderRanksByPlotOverview() {
        val catalog = listOf(
            EmbyItem(
                id = "m1",
                name = "Návrat do budoucnosti",
                type = "Movie",
                genres = listOf("Sci-Fi", "Komedie"),
                overview = "Marty McFly omylem cestuje časem pomocí stroje času zpět do roku 1955."
            ),
            EmbyItem(
                id = "m2",
                name = "Smrtonosná past",
                type = "Movie",
                genres = listOf("Akční", "Thriller"),
                overview = "Policista John McClane bojuje proti teroristům v mrakodrapu."
            )
        )
        val decision = LocalCatalogRecommender.buildLocalRecommendationDecision(
            query = "chci film kde někdo cestuje časem",
            items = catalog,
            hasLlmConfigured = false
        )
        assertEquals("m1", decision.recommendations.firstOrNull()?.itemId)
    }

    @Test
    fun kidsWizardsQueryFindsHarryPotterAndRejectsUnrelatedNoise() {
        val catalog = listOf(
            EmbyItem(
                id = "hp1",
                name = "Harry Potter a Kámen mudrců",
                type = "Movie",
                genres = listOf("Dobrodružný", "Fantasy", "Rodinný"),
                overview = "Chlapec Harry zjistí, že je čaroděj a nastoupí do školy čar a kouzel v Bradavicích."
            ),
            EmbyItem(
                id = "unrelated-family",
                name = "Sám doma",
                type = "Movie",
                genres = listOf("Komedie", "Rodinný"),
                overview = "Malý Kevin zůstane sám doma a brání dům před zloději."
            ),
            EmbyItem(
                id = "unrelated-action",
                name = "Smrtonosná past",
                type = "Movie",
                genres = listOf("Akční", "Thriller"),
                overview = "Policista bojuje proti teroristům v mrakodrapu."
            )
        )
        val decision = LocalCatalogRecommender.buildLocalRecommendationDecision(
            query = "chci vidět film kde jsou děti kouzelníci",
            items = catalog,
            hasLlmConfigured = false
        )
        assertEquals(listOf("hp1"), decision.recommendations.map { it.itemId })

        val emptyCatalogDecision = LocalCatalogRecommender.buildLocalRecommendationDecision(
            query = "chci vidět film kde jsou děti kouzelníci",
            items = listOf(catalog[2]),
            hasLlmConfigured = false
        )
        assertEquals(emptyList(), emptyCatalogDecision.recommendations)
    }

    @Test
    fun arbitraryPlotQueryWorksWithoutHardcodedRulesViaCzechStemming() {
        val catalog = listOf(
            EmbyItem(
                id = "sub1",
                name = "Ponorka",
                type = "Movie",
                genres = listOf("Válečný", "Drama"),
                overview = "Německá ponorka během druhé světové války vyplouvá na nebezpečnou misi."
            ),
            EmbyItem(
                id = "chess1",
                name = "Dámský gambit",
                type = "Series",
                genres = listOf("Drama"),
                overview = "Mladá šachistka se stane nejlepší hráčkou šachů na světě."
            )
        )
        val subDecision = LocalCatalogRecommender.buildLocalRecommendationDecision(
            query = "chci vidět film o ponorce za války",
            items = catalog,
            hasLlmConfigured = false
        )
        assertEquals(listOf("sub1"), subDecision.recommendations.map { it.itemId })

        val chessDecision = LocalCatalogRecommender.buildLocalRecommendationDecision(
            query = "seriál kde hraje šachy",
            items = catalog,
            hasLlmConfigured = false
        )
        assertEquals(listOf("chess1"), chessDecision.recommendations.map { it.itemId })
    }

    @Test
    fun kidsWizardsPrefersActualWizardPlotsOverEnchantedObjectsAndMetaPhrases() {
        val catalog = listOf(
            EmbyItem(
                id = "gabinka",
                name = "Gábinin kouzelný domek ve filmu",
                type = "Movie",
                genres = listOf("Rodinný", "Komedie", "Dobrodružný", "Animovaný"),
                overview = "Film Gábinin kouzelný domek ve filmu přivádí titulní hrdinku oblíbeného dětského seriálu na velké plátno. Ukradne jí kouzelný domeček a zbyla jí kouzelná čelenka."
            ),
            EmbyItem(
                id = "harold",
                name = "Harold a kouzelná pastelka",
                type = "Movie",
                genres = listOf("Rodinný", "Komedie", "Dobrodružný", "Fantasy"),
                overview = "Dobrodruh Harold dokáže ve své kouzelné knize stvořit cokoliv. Snímek je první filmovou adaptací oblíbené dětské knihy, která baví mladé čtenáře."
            ),
            EmbyItem(
                id = "holky",
                name = "Holky z porcelánu",
                type = "Movie",
                genres = listOf("Komedie"),
                overview = "Úsměvný příběh ze skladu porcelánky, který ani za dvacet let neztratil nic ze svého kouzla. Jeho hrdinkami jsou dívky a ženy."
            ),
            EmbyItem(
                id = "hp1",
                name = "Harry Potter a Kámen mudrců",
                type = "Movie",
                genres = listOf("Dobrodružný", "Fantasy"),
                overview = "Harry Potter se v den svých jedenáctých narozenin dozvídá, že je osiřelým synem dvou velkých kouzelníků a sám má magické schopnosti. Na Škole čar a kouzel v Bradavicích..."
            ),
            EmbyItem(
                id = "hp5",
                name = "Harry Potter a Fénixův řád",
                type = "Movie",
                genres = listOf("Dobrodružný", "Fantasy"),
                overview = "Pátý film o brýlatém čaroději Harry Potterovi. Ani pro mocného mága není nic jednoduché, v cestě mu stojí Harry, chlapec s jizvou, mladému kouzelníkovi nikdo nevěří."
            )
        )
        val decision = LocalCatalogRecommender.buildLocalRecommendationDecision(
            query = "chci vidět film kde jsou děti kouzelníci",
            items = catalog,
            hasLlmConfigured = false
        )
        assertEquals(listOf("hp5", "hp1"), decision.recommendations.map { it.itemId })
    }

    @Test
    fun negationExcludesUnwantedGenres() {
        val catalog = listOf(
            EmbyItem(
                id = "horcom",
                name = "Děsivá komedie",
                type = "Movie",
                genres = listOf("Komedie", "Horor"),
                overview = "Vtipný příběh plný duchů a strašení."
            ),
            EmbyItem(
                id = "purecom",
                name = "Slunce v duši",
                type = "Movie",
                genres = listOf("Komedie"),
                overview = "Veselý a vtipný film o dovolené."
            )
        )
        val decision = LocalCatalogRecommender.buildLocalRecommendationDecision(
            query = "doporuč něco vtipného bez hororu",
            items = catalog,
            hasLlmConfigured = false
        )
        assertEquals(listOf("purecom"), decision.recommendations.map { it.itemId })
    }

    @Test
    fun decadeAndRuntimeConstraintsRankMatchingMovieFirst() {
        val min = 60L * 10_000_000L
        val catalog = listOf(
            EmbyItem(
                id = "old-short",
                name = "Rychlý útěk",
                type = "Movie",
                productionYear = 1995,
                runTimeTicks = 88L * min,
                genres = listOf("Thriller", "Krimi"),
                overview = "Napínavý útěk před policií."
            ),
            EmbyItem(
                id = "new-long",
                name = "Dlouhá sága",
                type = "Movie",
                productionYear = 2024,
                runTimeTicks = 165L * min,
                genres = listOf("Thriller", "Drama"),
                overview = "Velkolepé napínavé drama."
            )
        )
        val decision = LocalCatalogRecommender.buildLocalRecommendationDecision(
            query = "krátký napínavý film z 90. let",
            items = catalog,
            hasLlmConfigured = false
        )
        assertEquals("old-short", decision.recommendations.firstOrNull()?.itemId)
    }

    @Test
    fun directorMatchingHandlesCzechGenitiveCase() {
        val catalog = listOf(
            EmbyItem(
                id = "nolan1",
                name = "Interstellar",
                type = "Movie",
                genres = listOf("Sci-Fi", "Drama"),
                people = listOf(EmbyPerson(name = "Christopher Nolan", type = "Director")),
                overview = "Expedice červí dírou za záchranou lidstva."
            ),
            EmbyItem(
                id = "other1",
                name = "Hvězdný prach",
                type = "Movie",
                genres = listOf("Fantasy"),
                people = listOf(EmbyPerson(name = "Matthew Vaughn", type = "Director")),
                overview = "Dobrodružství ve fantasy říši."
            )
        )
        val decision = LocalCatalogRecommender.buildLocalRecommendationDecision(
            query = "chci film od Christophera Nolana",
            items = catalog,
            hasLlmConfigured = false
        )
        assertEquals("nolan1", decision.recommendations.firstOrNull()?.itemId)
    }

    @Test
    fun similarToQueryExcludesSeedAndRanksMatchingTraitsFirst() {
        val catalog = listOf(
            EmbyItem(
                id = "seed",
                name = "Interstellar",
                type = "Movie",
                productionYear = 2014,
                genres = listOf("Sci-Fi", "Drama"),
                people = listOf(EmbyPerson(name = "Christopher Nolan", type = "Director")),
                overview = "Astronauti letí červí dírou na vzdálenou planetu."
            ),
            EmbyItem(
                id = "sim1",
                name = "Arrival",
                type = "Movie",
                productionYear = 2016,
                genres = listOf("Sci-Fi", "Drama"),
                communityRating = 8.1f,
                overview = "Lingvistka komunikuje s mimozemšťany na planetě Zemi."
            ),
            EmbyItem(
                id = "unrelated",
                name = "Svatební den",
                type = "Movie",
                productionYear = 2018,
                genres = listOf("Komedie", "Romantický"),
                overview = "Chaos před velkou rodinnou svatbou."
            )
        )
        val decision = LocalCatalogRecommender.buildLocalRecommendationDecision(
            query = "něco podobného jako Interstellar",
            items = catalog,
            hasLlmConfigured = false
        )
        assertFalse(decision.recommendations.any { it.itemId == "seed" })
        assertEquals("sim1", decision.recommendations.firstOrNull()?.itemId)
    }

    @Test
    fun openEndedPredictionUsesTasteProfileAndPrefersUnwatched() {
        val catalog = listOf(
            EmbyItem(
                id = "fav1",
                name = "Oblíbené Sci-Fi 1",
                type = "Movie",
                genres = listOf("Sci-Fi"),
                communityRating = 8.5f,
                userData = EmbyUserData(played = true, isFavorite = true, playCount = 2)
            ),
            EmbyItem(
                id = "fav2",
                name = "Oblíbené Sci-Fi 2",
                type = "Movie",
                genres = listOf("Sci-Fi"),
                communityRating = 8.2f,
                userData = EmbyUserData(played = true, isFavorite = true)
            ),
            EmbyItem(
                id = "pick-unwatched",
                name = "Nové Sci-Fi",
                type = "Movie",
                genres = listOf("Sci-Fi"),
                communityRating = 8.3f,
                userData = EmbyUserData(played = false)
            ),
            EmbyItem(
                id = "other-genre",
                name = "Průměrná komedie",
                type = "Movie",
                genres = listOf("Komedie"),
                communityRating = 6.2f,
                userData = EmbyUserData(played = false)
            )
        )
        val profile = UserTasteProfile.fromCatalog(catalog)
        val decision = LocalCatalogRecommender.buildLocalRecommendationDecision(
            query = "co si mám pustit",
            items = catalog,
            hasLlmConfigured = false,
            tasteProfile = profile
        )
        assertEquals("pick-unwatched", decision.recommendations.firstOrNull()?.itemId)
    }

    @Test
    fun wordBoundaryMatcherPreventsShortTitleFalsePositives() {
        assertFalse(LocalCatalogRecommender.matchesSuggestedTitle(EmbyItem(id = "1", name = "Limitless"), "It"))
        assertFalse(LocalCatalogRecommender.matchesSuggestedTitle(EmbyItem(id = "2", name = "Gravity"), "It"))
        assertTrue(LocalCatalogRecommender.matchesSuggestedTitle(EmbyItem(id = "3", name = "It"), "It"))
        assertTrue(LocalCatalogRecommender.matchesSuggestedTitle(EmbyItem(id = "4", name = "The Matrix Reloaded"), "Matrix"))
    }

    @Test
    fun cyrillicNormalizationAndReasoningJsonParsingWork() {
        val normalized = VoiceCommandProcessor.normalizeCzech("Смішна комедія!")
        assertEquals("смішна комедія", normalized)

        val decision = AiAssistantClient.parseDecisionJson(
            """
            <think>user wants sci-fi movie</think>
            Here is the JSON:
            ```json
            {"action":"recommend","reply":"Zkus tento film.","suggestedTitles":["Arrival"],"recommendations":[{"itemId":"m1","reason":"Sci-Fi"}]}
            ```
            """.trimIndent()
        )
        assertEquals("recommend", decision.action)
        assertEquals("Zkus tento film.", decision.reply)
        assertEquals(listOf("Arrival"), decision.suggestedTitles)
        assertEquals("m1", decision.recommendations.firstOrNull()?.itemId)

        assertIs<VoiceAction.AskAiAssistant>(
            VoiceCommandProcessor.parse(
                rawTranscript = "co si pustit",
                isPlayerActive = false,
                libraries = sampleLibraries,
                isInLibraryScreen = false
            )
        )
    }

    @Test
    fun multilingualNavigationAndPlayerCommandsWork() {
        // Navigation across languages
        assertEquals(VoiceAction.GoHome, VoiceCommandProcessor.parse("home", false, sampleLibraries, false))
        assertEquals(VoiceAction.GoHome, VoiceCommandProcessor.parse("startseite", false, sampleLibraries, false))
        assertEquals(VoiceAction.GoHome, VoiceCommandProcessor.parse("accueil", false, sampleLibraries, false))
        assertEquals(VoiceAction.GoHome, VoiceCommandProcessor.parse("inicio", false, sampleLibraries, false))
        assertEquals(VoiceAction.GoHome, VoiceCommandProcessor.parse("domov", false, sampleLibraries, false))
        assertEquals(VoiceAction.GoHome, VoiceCommandProcessor.parse("головна", false, sampleLibraries, false))
        assertEquals(VoiceAction.GoHome, VoiceCommandProcessor.parse("главная", false, sampleLibraries, false))
        assertEquals(VoiceAction.GoBack, VoiceCommandProcessor.parse("zurück", false, sampleLibraries, false))
        assertEquals(VoiceAction.OpenSettings(), VoiceCommandProcessor.parse("ustawienia", false, sampleLibraries, false))
        assertEquals(VoiceAction.Refresh, VoiceCommandProcessor.parse("refresh", false, sampleLibraries, false))
        assertEquals(VoiceAction.Logout, VoiceCommandProcessor.parse("abmelden", false, sampleLibraries, false))

        // Player controls & language tracks
        assertEquals(VoiceAction.PlayerPause, VoiceCommandProcessor.parse("pause", true, sampleLibraries, false))
        assertEquals(VoiceAction.PlayerResume, VoiceCommandProcessor.parse("weiter", true, sampleLibraries, false))
        assertEquals(VoiceAction.PlayerStop, VoiceCommandProcessor.parse("arrêter", true, sampleLibraries, false))
        assertEquals(VoiceAction.PlayerNext, VoiceCommandProcessor.parse("следующий", true, sampleLibraries, false))
        assertEquals(
            VoiceAction.PlayerSelectSubtitleLanguage(null),
            VoiceCommandProcessor.parse("subtitles off", true, sampleLibraries, false)
        )
        assertEquals(
            VoiceAction.PlayerSelectSubtitleLanguage(null),
            VoiceCommandProcessor.parse("untertitel aus", true, sampleLibraries, false)
        )
        assertEquals(
            VoiceAction.PlayerSelectAudioLanguage("ukr"),
            VoiceCommandProcessor.parse("українська аудіо", true, sampleLibraries, false)
        )
        assertEquals(
            VoiceAction.PlayerSelectSubtitleLanguage("eng"),
            VoiceCommandProcessor.parse("english subtitles", true, sampleLibraries, false)
        )

        // Conversational AI routing in multiple languages
        assertIs<VoiceAction.AskAiAssistant>(
            VoiceCommandProcessor.parse("recommend a funny comedy about space", false, sampleLibraries, false)
        )
        assertIs<VoiceAction.AskAiAssistant>(
            VoiceCommandProcessor.parse("empfiehl mir einen film über zeitreisen", false, sampleLibraries, false)
        )
        assertIs<VoiceAction.AskAiAssistant>(
            VoiceCommandProcessor.parse("poleć film podobny do Interstellar", false, sampleLibraries, false)
        )
        assertIs<VoiceAction.AskAiAssistant>(
            VoiceCommandProcessor.parse("recomienda una película de terror", false, sampleLibraries, false)
        )
        assertIs<VoiceAction.AskAiAssistant>(
            VoiceCommandProcessor.parse("recommande un film de science-fiction", false, sampleLibraries, false)
        )
        assertIs<VoiceAction.AskAiAssistant>(
            VoiceCommandProcessor.parse("порадь фільм про космос", false, sampleLibraries, false)
        )
        assertIs<VoiceAction.AskAiAssistant>(
            VoiceCommandProcessor.parse("посоветуй фильм про космос", false, sampleLibraries, false)
        )
    }

    @Test
    fun runtimeVoiceAndAiTextsAreLocalizedForAllLanguages() {
        val en = VoiceAiRuntimeText.forLanguage(AppLanguage.EN)
        val de = VoiceAiRuntimeText.forLanguage(AppLanguage.DE)
        val pl = VoiceAiRuntimeText.forLanguage(AppLanguage.PL)
        val es = VoiceAiRuntimeText.forLanguage(AppLanguage.ES)
        val fr = VoiceAiRuntimeText.forLanguage(AppLanguage.FR)
        val uk = VoiceAiRuntimeText.forLanguage(AppLanguage.UK)
        val ru = VoiceAiRuntimeText.forLanguage(AppLanguage.RU)
        val sk = VoiceAiRuntimeText.forLanguage(AppLanguage.SK)
        val cs = VoiceAiRuntimeText.forLanguage(AppLanguage.CS)

        assertEquals("Voice: Home", en.voiceHome)
        assertEquals("Sprache: Start", de.voiceHome)
        assertEquals("Głos: Start", pl.voiceHome)
        assertEquals("Voz: Inicio", es.voiceHome)
        assertEquals("Voix : Accueil", fr.voiceHome)
        assertEquals("Голос: Головна", uk.voiceHome)
        assertEquals("Голос: Главная", ru.voiceHome)
        assertEquals("Hlas: Domov", sk.voiceHome)
        assertEquals("Hlas: Domů", cs.voiceHome)

        val nonCzech = listOf(en, de, pl, es, fr, uk, ru)
        nonCzech.forEach { copy ->
            assertFalse(copy.localProviderLabel.contains("Lokální"), "Expected non-Czech label: ${copy.localProviderLabel}")
        }
    }

    @Test
    fun extendedNaturalCzechNavigationAndPlayerCommandsWork() {
        // Home with STT typos and colloquial phrases
        assertEquals(VoiceAction.GoHome, VoiceCommandProcessor.parse("jdi doomu", false, sampleLibraries, false))
        assertEquals(VoiceAction.GoHome, VoiceCommandProcessor.parse("jdi do omu", false, sampleLibraries, false))
        assertEquals(VoiceAction.GoHome, VoiceCommandProcessor.parse("běž domů", false, sampleLibraries, false))
        assertEquals(VoiceAction.GoHome, VoiceCommandProcessor.parse("na úvodní obrazovku", false, sampleLibraries, false))

        // Libraries & filter presets
        val movies = assertIs<VoiceAction.OpenLibraryFiltered>(
            VoiceCommandProcessor.parse("jdi na filmy", false, sampleLibraries, false)
        )
        assertEquals("movies", movies.collectionTypeHint)

        val series = assertIs<VoiceAction.OpenLibraryFiltered>(
            VoiceCommandProcessor.parse("jdi na seriály", false, sampleLibraries, false)
        )
        assertEquals("tvshows", series.collectionTypeHint)

        val collections = assertIs<VoiceAction.OpenLibraryFiltered>(
            VoiceCommandProcessor.parse("ukaž kolekce", false, sampleLibraries, false)
        )
        assertEquals("boxsets", collections.collectionTypeHint)

        val genres = assertIs<VoiceAction.OpenLibraryFiltered>(
            VoiceCommandProcessor.parse("filmy podle žánrů", false, sampleLibraries, false)
        )
        assertEquals("GENRES", genres.filterPreset)

        val inProgress = assertIs<VoiceAction.OpenLibraryFiltered>(
            VoiceCommandProcessor.parse("co mám rozkoukaného", false, sampleLibraries, false)
        )
        assertEquals("IN_PROGRESS", inProgress.filterPreset)

        val favMovies = assertIs<VoiceAction.OpenLibraryFiltered>(
            VoiceCommandProcessor.parse("ukaž oblíbené filmy", false, sampleLibraries, false)
        )
        assertEquals(true, favMovies.onlyFavorites)
        assertEquals("FAVORITES", favMovies.filterPreset)

        // App-wide sections & guard against hijacking movie titles
        assertEquals(VoiceAction.OpenSettings(), VoiceCommandProcessor.parse("jdi do nastavení", false, sampleLibraries, false))
        assertEquals(VoiceAction.OpenSettings("audio"), VoiceCommandProcessor.parse("ukaž nastavení zvuku", false, sampleLibraries, false))
        assertEquals(VoiceAction.OpenWeather, VoiceCommandProcessor.parse("ukaž počasí", false, sampleLibraries, false))
        assertEquals(VoiceAction.OpenFavorites, VoiceCommandProcessor.parse("ukaž oblíbené", false, sampleLibraries, false))
        assertEquals(VoiceAction.OpenFileManager, VoiceCommandProcessor.parse("otevři soubory", false, sampleLibraries, false))
        assertEquals(VoiceAction.OpenApps, VoiceCommandProcessor.parse("jdi na aplikace", false, sampleLibraries, false))
        assertEquals(VoiceAction.OpenYouTube("trailer duna"), VoiceCommandProcessor.parse("najdi na youtube trailer duna", false, sampleLibraries, false))

        val weatherMovie = assertIs<VoiceAction.PlayFocusedOrSearch>(
            VoiceCommandProcessor.parse("pusť film Počasí", false, sampleLibraries, false)
        )
        assertEquals("Počasí", weatherMovie.query)
        assertEquals("Movie", weatherMovie.mediaTypeHint)

        // Natural player seek with Czech words
        assertEquals(
            VoiceAction.PlayerSeekBy(30_000L),
            VoiceCommandProcessor.parse("posuň dopředu o půl minuty", true, sampleLibraries, false)
        )
        assertEquals(
            VoiceAction.PlayerSeekBy(-120_000L),
            VoiceCommandProcessor.parse("vrať to o dvě minuty", true, sampleLibraries, false)
        )
        assertEquals(VoiceAction.PlayerPause, VoiceCommandProcessor.parse("počkej", true, sampleLibraries, false))
        assertEquals(VoiceAction.PlayerResume, VoiceCommandProcessor.parse("pusť to dál", true, sampleLibraries, false))

        // Open specific series / season / collection / movie directly ("jdi na seriál Harry Potter")
        assertEquals(
            VoiceAction.OpenItem(query = "harry potter", mediaTypeHint = "Series"),
            VoiceCommandProcessor.parse("jdi na seriál harry potter", false, sampleLibraries, false)
        )
        assertEquals(
            VoiceAction.OpenItem(query = "Živí mrtví", mediaTypeHint = "Series", seasonNumber = 5),
            VoiceCommandProcessor.parse("jdi na seriál Živí mrtví 5 série", false, sampleLibraries, false)
        )
        assertEquals(
            VoiceAction.OpenItem(query = "Harry Potter", mediaTypeHint = "BoxSet"),
            VoiceCommandProcessor.parse("jdi na kolekci Harry Potter", false, sampleLibraries, false)
        )
        assertEquals(
            VoiceAction.OpenItem(query = "Počasí", mediaTypeHint = "Movie"),
            VoiceCommandProcessor.parse("jdi na film Počasí", false, sampleLibraries, false)
        )
        assertEquals(
            VoiceAction.OpenItem(query = "expanze", mediaTypeHint = "Series"),
            VoiceCommandProcessor.parse("jdi do seriálu expanze", false, sampleLibraries, false)
        )

        // Person / actor / director search with Czech inflections & STT typos
        assertEquals(
            VoiceAction.SearchByPerson(personQuery = "steavenem segalem", mediaTypeHint = "Movie", roleHint = "actor"),
            VoiceCommandProcessor.parse("najdi filmy s hercem steavenem segalem", false, sampleLibraries, false)
        )
        assertEquals(
            VoiceAction.SearchByPerson(personQuery = "Christophera Nolana", mediaTypeHint = "Movie", roleHint = "director"),
            VoiceCommandProcessor.parse("filmy od režiséra Christophera Nolana", false, sampleLibraries, false)
        )
        assertEquals(
            VoiceAction.SearchByPerson(personQuery = "Bryan Cranston", mediaTypeHint = "Series", roleHint = "actor"),
            VoiceCommandProcessor.parse("seriály kde hraje Bryan Cranston", false, sampleLibraries, false)
        )
        assertIs<VoiceAction.AskAiAssistant>(
            VoiceCommandProcessor.parse("filmy s dobrým koncem", false, sampleLibraries, false)
        )

        val candidates = listOf(
            EmbyItem(id = "p1", name = "Steven Seagal", type = "Person"),
            EmbyItem(id = "p2", name = "Stephen Lang", type = "Person"),
            EmbyItem(id = "p3", name = "Christopher Nolan", type = "Person")
        )
        assertEquals("p1", VoiceCommandProcessor.matchBestPerson("steavenem segalem", candidates)?.id)
        assertEquals("p3", VoiceCommandProcessor.matchBestPerson("Christophera Nolana", candidates)?.id)

        // Universal filtered search (genre + year/decade + rating + sort + optional person)
        val scifi = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi filmy žánru scifi", false, sampleLibraries, false)
        )
        assertEquals("Movie", scifi.mediaTypeHint)
        assertEquals(listOf("scifi"), scifi.genreKeys)

        val combo = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi nejlepší sci-fi filmy z roku 2024", false, sampleLibraries, false)
        )
        assertEquals("Movie", combo.mediaTypeHint)
        assertEquals(listOf("scifi"), combo.genreKeys)
        assertEquals(listOf(2024), combo.years)
        assertEquals("CommunityRating", combo.sortBy)

        val nineties = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi filmy z devadesátek", false, sampleLibraries, false)
        )
        assertEquals((1990..1999).toList(), nineties.years)

        val highRated = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi filmy s hodnocením nad 8", false, sampleLibraries, false)
        )
        assertEquals(8.0, highRated.minRating)

        val genreAndPerson = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi akční filmy s Brucem Willisem", false, sampleLibraries, false)
        )
        assertEquals(listOf("action"), genreAndPerson.genreKeys)
        assertEquals("Brucem Willisem", genreAndPerson.personQuery)

        // Title containing a genre word must still search by title, not open genre filter
        val elmStreet = assertIs<VoiceAction.SearchQuery>(
            VoiceCommandProcessor.parse("najdi film Horor na Elm Street", false, sampleLibraries, false)
        )
        assertEquals("Horor na Elm Street", elmStreet.query)
        assertEquals("Movie", elmStreet.mediaTypeHint)

        // Server genre name resolution (CS / EN metadata)
        val serverGenres = listOf(
            EmbyItem(id = "g1", name = "Science Fiction", type = "Genre"),
            EmbyItem(id = "g2", name = "Akční", type = "Genre")
        )
        assertEquals(
            listOf("Science Fiction", "Akční"),
            VoiceCommandProcessor.resolveGenreNames(listOf("scifi", "action"), serverGenres)
        )

        // Czech fleeting-e & inflected surname resolution ("kotkem" -> "Vojtěch Kotek", "madlem" -> "Jiří Mádl")
        assertTrue(VoiceCommandProcessor.personSearchCandidates("kotkem").contains("kotek"))
        assertTrue(VoiceCommandProcessor.personSearchCandidates("madlem").contains("madl"))
        assertTrue(VoiceCommandProcessor.personSearchCandidates("pavlem").contains("pavel"))
        val czechActors = listOf(
            EmbyItem(id = "cz1", name = "Vojtěch Kotek", type = "Person"),
            EmbyItem(id = "cz2", name = "Jiří Mádl", type = "Person"),
            EmbyItem(id = "cz3", name = "Pavel Liška", type = "Person")
        )
        assertEquals("cz1", VoiceCommandProcessor.matchBestPerson("kotkem", czechActors)?.id)
        assertEquals("cz2", VoiceCommandProcessor.matchBestPerson("madlem", czechActors)?.id)
        assertEquals("cz3", VoiceCommandProcessor.matchBestPerson("pavlem", czechActors)?.id)

        // Genre before person ("najdi film komedii s madlem", "najdi komedii s kotkem", "najdi sci-fi od Nolana")
        val comedyMadl = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi film komedii s madlem", false, sampleLibraries, false)
        )
        assertEquals("Movie", comedyMadl.mediaTypeHint)
        assertEquals(listOf("comedy"), comedyMadl.genreKeys)
        assertEquals("madlem", comedyMadl.personQuery)

        val comedyKotek = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi komedii s kotkem", false, sampleLibraries, false)
        )
        assertEquals(listOf("comedy"), comedyKotek.genreKeys)
        assertEquals("kotkem", comedyKotek.personQuery)

        val scifiNolan = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi sci-fi od Nolana", false, sampleLibraries, false)
        )
        assertEquals(listOf("scifi"), scifiNolan.genreKeys)
        assertEquals("Nolana", scifiNolan.personQuery)
        assertEquals("director", scifiNolan.roleHint)

        // Extended combinations: runtime, quality, studio, watched/resumable, ranges, random, reversed order
        val shortMovie = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi krátký film do hodiny a půl", false, sampleLibraries, false)
        )
        assertEquals("Movie", shortMovie.mediaTypeHint)
        assertEquals(95, shortMovie.maxRuntimeMinutes)

        val longMovie = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi film přes 2 hodiny", false, sampleLibraries, false)
        )
        assertEquals(120, longMovie.minRuntimeMinutes)

        val uhd = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi 4K filmy", false, sampleLibraries, false)
        )
        assertEquals("4K", uhd.qualityHint)
        assertEquals("Movie", uhd.mediaTypeHint)

        val netflix = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi seriály od Netflixu", false, sampleLibraries, false)
        )
        assertEquals("netflix", netflix.studioHint)
        assertEquals("Series", netflix.mediaTypeHint)
        assertEquals(null, netflix.personQuery)

        val yearRange = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi filmy mezi lety 2010 a 2020", false, sampleLibraries, false)
        )
        assertEquals((2010..2020).toList(), yearRange.years)

        val watched = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi zhlédnuté filmy", false, sampleLibraries, false)
        )
        assertEquals(true, watched.onlyWatched)

        val randomComedy = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi náhodnou komedii", false, sampleLibraries, false)
        )
        assertEquals("Random", randomComedy.sortBy)
        assertEquals(listOf("comedy"), randomComedy.genreKeys)

        val reversedPersonGenre = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi filmy s Mádlem komedie", false, sampleLibraries, false)
        )
        assertEquals("Mádlem", reversedPersonGenre.personQuery)
        assertEquals(listOf("comedy"), reversedPersonGenre.genreKeys)

        // Web-researched common Czech/English patterns
        val similar = assertIs<VoiceAction.SearchSimilar>(
            VoiceCommandProcessor.parse("najdi filmy podobné Matrixu", false, sampleLibraries, false)
        )
        assertEquals("Matrixu", similar.referenceTitle)
        assertEquals("Movie", similar.mediaTypeHint)

        val trueStory = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi filmy podle skutečné události", false, sampleLibraries, false)
        )
        assertEquals(listOf("true_story"), trueStory.tagHints)
        assertEquals("Movie", trueStory.mediaTypeHint)

        val christmas = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi vánoční komedie", false, sampleLibraries, false)
        )
        assertEquals(listOf("christmas"), christmas.tagHints)
        assertEquals(listOf("comedy"), christmas.genreKeys)

        val czDub = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi sci-fi filmy s českým dabingem", false, sampleLibraries, false)
        )
        assertEquals("ces", czDub.audioLangHint)
        assertEquals(listOf("scifi"), czDub.genreKeys)

        val czSubs = assertIs<VoiceAction.SearchFiltered>(
            VoiceCommandProcessor.parse("najdi filmy s českými titulky", false, sampleLibraries, false)
        )
        assertEquals("ces", czSubs.subtitleLangHint)
        assertEquals(true, czSubs.hasSubtitles)

        assertIs<VoiceAction.AskAiAssistant>(
            VoiceCommandProcessor.parse("kdo hraje v Pelíškách", false, sampleLibraries, false)
        )

        assertEquals(
            VoiceAction.SwitchServer("Doma"),
            VoiceCommandProcessor.parse("přepni na server Doma", false, sampleLibraries, false)
        )
        assertEquals(
            VoiceAction.SwitchServer("Jellyfin"),
            VoiceCommandProcessor.parse("switch server to Jellyfin", false, sampleLibraries, false)
        )
    }
}
