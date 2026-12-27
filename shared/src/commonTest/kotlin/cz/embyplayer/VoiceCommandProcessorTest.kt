package cz.embyplayer

import cz.embyplayer.i18n.AppLanguage
import cz.embyplayer.i18n.VoiceAiRuntimeText
import cz.embyplayer.model.EmbyItem
import cz.embyplayer.model.EmbyPerson
import cz.embyplayer.model.EmbyUserData
import cz.embyplayer.voice.AiAssistantClient
import cz.embyplayer.voice.LocalCatalogRecommender
import cz.embyplayer.voice.UserTasteProfile
import cz.embyplayer.voice.VoiceAction
import cz.embyplayer.voice.VoiceCommandProcessor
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
        assertEquals(VoiceAction.OpenSettings, VoiceCommandProcessor.parse("ustawienia", false, sampleLibraries, false))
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
}
