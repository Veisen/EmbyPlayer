package cz.klipper.embyplayer

import cz.klipper.embyplayer.model.EmbyItem
import cz.klipper.embyplayer.voice.LocalCatalogRecommender
import cz.klipper.embyplayer.voice.VoiceAction
import cz.klipper.embyplayer.voice.VoiceCommandProcessor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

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
}
