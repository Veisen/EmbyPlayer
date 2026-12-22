package cz.klipper.embyplayer.voice

import cz.klipper.embyplayer.model.AiAssistantSettings
import cz.klipper.embyplayer.model.EmbyItem
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class AiRecommendationDto(
    val itemId: String,
    val reason: String = ""
)

@Serializable
data class AiDecisionDto(
    val action: String = "recommend",
    val reply: String = "",
    val libraryId: String? = null,
    val sortBy: String? = null,
    val onlyFavorites: Boolean? = null,
    val onlyUnwatched: Boolean? = null,
    val itemId: String? = null,
    val searchQuery: String? = null,
    val seekSeconds: Long? = null,
    val langCode: String? = null,
    val watched: Boolean? = null,
    val suggestedTitles: List<String> = emptyList(),
    val recommendations: List<AiRecommendationDto> = emptyList()
)

data class AiChatTurn(
    val isUser: Boolean,
    val text: String
)

data class AiScreenContext(
    val currentScreen: String,
    val focusedItemId: String?,
    val focusedItemName: String?,
    val isPlayerActive: Boolean,
    val playingItemName: String?
)

@Serializable
private data class ChatCompletionRequest(
    val model: String,
    val messages: List<ChatMessagePayload>,
    val temperature: Double = 0.25
)

@Serializable
private data class ChatMessagePayload(
    val role: String,
    val content: String
)

@Serializable
private data class ChatCompletionResponse(
    val choices: List<ChatChoice> = emptyList(),
    val error: ChatApiError? = null
)

@Serializable
private data class ChatChoice(
    val message: ChatChoiceMessage? = null
)

@Serializable
private data class ChatChoiceMessage(
    val content: String? = null
)

@Serializable
private data class ChatApiError(
    val message: String? = null
)

data class ScoredCatalogItem(
    val item: EmbyItem,
    val score: Int,
    val matchedReasons: List<String>,
    val conceptHits: Int = 0,
    val matchedTitleSuggestion: Boolean = false
)

class AiAssistantClient {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val client = HttpClient {
        install(ContentNegotiation) {
            json(this@AiAssistantClient.json)
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 12_000L
            requestTimeoutMillis = 35_000L
            socketTimeoutMillis = 35_000L
        }
    }

    suspend fun testConnection(settings: AiAssistantSettings): String {
        val baseUrl = settings.apiBaseUrl.trim().trimEnd('/')
        if (baseUrl.isBlank()) error("Zadej API URL.")
        if (settings.modelName.isBlank()) error("Zadej název modelu.")

        val resp = client.post("$baseUrl/chat/completions") {
            if (settings.apiKey.isNotBlank()) {
                header("Authorization", "Bearer ${settings.apiKey.trim()}")
            }
            contentType(ContentType.Application.Json)
            setBody(
                ChatCompletionRequest(
                    model = settings.modelName.trim(),
                    messages = listOf(
                        ChatMessagePayload(
                            role = "user",
                            content = "Odpověz jedním slovem česky: OK"
                        )
                    ),
                    temperature = 0.0
                )
            )
        }
        val bodyText = resp.bodyAsText()
        if (!resp.status.isSuccess()) {
            val apiErr = runCatching { json.decodeFromString<ChatCompletionResponse>(bodyText).error?.message }.getOrNull()
            error("HTTP ${resp.status.value}: ${apiErr ?: bodyText.take(180)}")
        }
        val parsed = json.decodeFromString<ChatCompletionResponse>(bodyText)
        val content = parsed.choices.firstOrNull()?.message?.content?.trim().orEmpty()
        if (content.isBlank()) error("API vrátilo prázdnou odpověď.")
        return "Připojeno (${settings.modelName}): $content"
    }

    suspend fun askAssistant(
        settings: AiAssistantSettings,
        userPrompt: String,
        history: List<AiChatTurn>,
        libraries: List<EmbyItem>,
        candidates: List<ScoredCatalogItem>,
        context: AiScreenContext
    ): AiDecisionDto {
        val baseUrl = settings.apiBaseUrl.trim().trimEnd('/')
        val systemPrompt = buildSystemPrompt(libraries, candidates, context)
        val messages = buildList {
            add(ChatMessagePayload(role = "system", content = systemPrompt))
            history.takeLast(6).forEach { turn ->
                add(
                    ChatMessagePayload(
                        role = if (turn.isUser) "user" else "assistant",
                        content = turn.text
                    )
                )
            }
            add(ChatMessagePayload(role = "user", content = userPrompt))
        }

        val resp = client.post("$baseUrl/chat/completions") {
            if (settings.apiKey.isNotBlank()) {
                header("Authorization", "Bearer ${settings.apiKey.trim()}")
            }
            contentType(ContentType.Application.Json)
            setBody(
                ChatCompletionRequest(
                    model = settings.modelName.trim(),
                    messages = messages,
                    temperature = 0.2
                )
            )
        }

        val bodyText = resp.bodyAsText()
        if (!resp.status.isSuccess()) {
            val apiErr = runCatching { json.decodeFromString<ChatCompletionResponse>(bodyText).error?.message }.getOrNull()
            error("HTTP ${resp.status.value}: ${apiErr ?: bodyText.take(200)}")
        }

        val completion = json.decodeFromString<ChatCompletionResponse>(bodyText)
        val rawContent = completion.choices.firstOrNull()?.message?.content?.trim()
            ?: error("AI nevrátilo žádnou odpověď.")
        return parseDecisionJson(rawContent)
    }

    private fun parseDecisionJson(raw: String): AiDecisionDto {
        val cleaned = raw
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        val jsonSnippet = if (start >= 0 && end > start) cleaned.substring(start, end + 1) else cleaned
        return runCatching { json.decodeFromString<AiDecisionDto>(jsonSnippet) }
            .getOrElse {
                AiDecisionDto(
                    action = "recommend",
                    reply = raw.take(500)
                )
            }
    }

    private fun buildSystemPrompt(
        libraries: List<EmbyItem>,
        candidates: List<ScoredCatalogItem>,
        context: AiScreenContext
    ): String {
        val libsDesc = libraries.joinToString("\n") { lib ->
            "- id=${lib.id} | name=${lib.name} | type=${lib.collectionType ?: "unknown"}"
        }
        val itemsDesc = candidates.take(75).joinToString("\n") { scored ->
            val item = scored.item
            val year = item.productionYear?.toString() ?: "?"
            val genres = item.genres.take(4).joinToString(",")
            val rating = item.communityRating?.let { ((it * 10).toInt() / 10.0).toString() } ?: "-"
            val played = if (item.userData?.played == true) "watched" else "unwatched"
            val people = item.people.take(4).joinToString(",") { it.name }
            val overview = item.overview?.replace("\n", " ")?.trim()?.take(220).orEmpty()
            "id=${item.id} | ${item.type} | ${item.name} ($year) | genres=[$genres] | rating=$rating | $played | cast=[$people] | plot=$overview"
        }

        return """
Jsi chytrý hlasový asistent v českém Emby přehrávači (EmbyPlayer).
Rozumíš přirozené češtině i světové kinematografii. Vrátíš POUZE validní JSON objekt bez markdownu.

Aktuální stav aplikace:
- Obrazovka: ${context.currentScreen}
- Zaměřená položka: ${context.focusedItemName ?: "žádná"} (id=${context.focusedItemId ?: "null"})
- Přehrávač běží: ${context.isPlayerActive} (${context.playingItemName ?: "-"})

Dostupné knihovny na Emby serveru:
$libsDesc

Předvybraní kandidáti ze serveru (seřazení podle lokálních dějů a žánrů):
$itemsDesc

Možné hodnoty pole "action":
- "navigate_home", "navigate_back", "open_settings", "open_search", "logout", "refresh"
- "open_library" ("libraryId", volitelně "sortBy": SortName|DateCreated|PremiereDate|CommunityRating, "onlyFavorites": bool, "onlyUnwatched": bool)
- "filter_library" ("sortBy", "onlyFavorites", "onlyUnwatched")
- "play_item" ("itemId" nebo "searchQuery")
- "open_detail" ("itemId" nebo "searchQuery")
- "mark_watched" ("watched": true/false), "toggle_favorite"
- "player_pause", "player_resume", "player_stop", "player_next"
- "player_seek" ("seekSeconds"), "player_audio" ("langCode"), "player_subtitle" ("langCode")
- "search" ("searchQuery")
- "recommend" -> doporučit filmy/seriály podle děje, tématu, žánru nebo nálady
- "clarify" -> doptání se v konverzaci

PRAVIDLA pro "recommend":
1. Využij své znalosti kinematografie a do pole "suggestedTitles" můžeš doplnit 5 až 10 konkrétních názvů filmů/seriálů (česky nebo anglicky), které přesně sedí na popis – aplikace podle nich prohledá celý Emby server.
2. Do "recommendations" vyber z kandidátů výše POUZE položky, které opravdu odpovídají zadání (id musí přesně sedět). NIKDY nevybírej nesouvisející filmy jen pro zaplnění seznamu.
3. V "reply" odpověz stručně a přirozeně česky.
4. Vrať čistý JSON:
{"action":"...","reply":"...","libraryId":null,"sortBy":null,"onlyFavorites":null,"onlyUnwatched":null,"itemId":null,"searchQuery":null,"seekSeconds":null,"langCode":null,"watched":null,"suggestedTitles":["..."],"recommendations":[{"itemId":"...","reason":"..."}]}
        """.trimIndent()
    }
}

object LocalCatalogRecommender {

    private val wordSplitRegex = Regex("[^a-z0-9]+")

    private val stopWords = setOf(
        "chci", "chtel", "chtela", "bych", "videt", "nejaky", "nejakou", "nejake", "nejakych",
        "film", "filmy", "filmu", "serial", "serialy", "serialu", "epizoda", "epizodu",
        "kde", "ktery", "ktera", "ktere", "kdyz", "jako", "neco", "prosim", "doporuc",
        "navrhni", "porad", "najdi", "vyhledej", "hledej", "ukaz", "pust", "pustit",
        "prehraj", "prehrat", "mam", "chut", "na", "o", "s", "se", "v", "ve", "z", "ze",
        "do", "pro", "od", "po", "podle", "ale", "nebo", "ani", "tak", "ten", "ta", "to",
        "tam", "tady", "jsou", "byl", "byla", "bylo", "bude", "ma", "maji", "dejem", "dej",
        "obsahem", "obsah", "tema", "tematem", "hlavne", "uplne", "moc", "hodne", "dobry",
        "nejlepsi", "skvely", "zajimavy", "podobny", "podobne", "hezky", "asi", "treba", "kdy",
        "kdo", "co", "jak", "proc", "atd", "jaky", "jaka", "jake", "nevidel", "neshlednut",
        "nevidene", "nerozkoukan", "nove", "novy", "top", "kvalitni", "behem",
        "nekdo", "nikdo", "nekde", "nekdy", "nekam", "hraje", "hraji", "hrat", "hral", "hrala", "hrali",
        "dela", "delat", "stane", "stalo"
    )

    // General Czech vocabulary thesaurus (zero movie/series names) to bridge everyday phrasing
    // and Czech plot descriptions stored on Emby (e.g. "děti" <-> "chlapec/dívka/sirotek").
    private data class LexicalGroup(
        val coreStems: Set<String>,
        val relatedStems: Set<String> = emptySet(),
        val genres: Set<String> = emptySet()
    ) {
        val allStems: Set<String> get() = coreStems + relatedStems
    }

    private val lexicalGroups = listOf(
        LexicalGroup(
            coreStems = setOf(
                "det", "dite", "chlapc", "chlapec", "kluk",
                "mladez", "sirotek", "sirot", "osirel", "dospivaj", "teenager",
                "sourozen", "dvojcat", "zak", "spoluzak"
            ),
            relatedStems = setOf("mlad", "divk", "holk", "skol", "student", "ucen", "trid"),
            genres = setOf("rodinny", "detsky", "family")
        ),
        LexicalGroup(
            coreStems = setOf(
                "kouzelnik", "kouzelnick", "carodej", "carodejk", "carodejnic",
                "mag", "zaklinac", "druid"
            ),
            relatedStems = setOf(
                "kouzl", "kouzel", "kouzeln", "magi", "magick",
                "car", "lektvar", "hulk", "kletb"
            ),
            genres = setOf("fantasy", "pohadka")
        ),
        LexicalGroup(
            coreStems = setOf("pohadk", "drak", "princezn", "princ", "kral", "kralovstv", "cert", "vodnik", "trpasl"),
            genres = setOf("pohadka", "rodinny", "fantasy", "animovany")
        ),
        LexicalGroup(
            coreStems = setOf("vesmir", "kosm", "planet", "raket", "hvezd", "mimozem", "galax", "astronaut", "kosmonaut", "scifi"),
            genres = setOf("sci-fi", "science fiction")
        ),
        LexicalGroup(
            coreStems = setOf("cas", "cestov", "cestuj", "minulost", "budoucnost", "smyck"),
            genres = setOf("sci-fi")
        ),
        LexicalGroup(
            coreStems = setOf("robot", "android", "kyber", "kyborg", "umel", "inteligenc", "hacker", "pocitac", "stroj"),
            genres = setOf("sci-fi")
        ),
        LexicalGroup(
            coreStems = setOf("vtip", "srand", "komed", "humor", "smich", "legrac", "zabavn"),
            genres = setOf("komedie", "comedy")
        ),
        LexicalGroup(
            coreStems = setOf("strach", "desiv", "strasid", "horor", "duch", "monstr", "upir", "zomb", "demon", "proklet", "kletb"),
            genres = setOf("horor", "horror", "mysteriozni")
        ),
        LexicalGroup(
            coreStems = setOf("akcn", "boj", "prestrel", "honick", "agent", "spion", "vybuch", "zbran", "mise", "pomst"),
            genres = setOf("akcni", "action", "thriller")
        ),
        LexicalGroup(
            coreStems = setOf("detektiv", "vrazd", "vrah", "vysetrov", "krimi", "zlocin", "polic", "zlodej", "lupic", "loupez", "mafie", "gangster"),
            genres = setOf("krimi", "crime", "mysteriozni", "thriller")
        ),
        LexicalGroup(
            coreStems = setOf("napinav", "napet", "thriller", "psycholog", "tajemstv", "zmiz"),
            genres = setOf("thriller", "mysteriozni")
        ),
        LexicalGroup(
            coreStems = setOf("lask", "romant", "zamilov", "vztah", "svatb", "srdc"),
            genres = setOf("romanticky", "romance")
        ),
        LexicalGroup(
            coreStems = setOf("valk", "valec", "vojak", "vojen", "bitv", "armad", "front", "nacist", "ponork"),
            genres = setOf("valecny", "war", "historicky")
        ),
        LexicalGroup(
            coreStems = setOf("postapo", "apokalyps", "katastrof", "prezit", "trosecn", "virus", "nakaz", "ostrov"),
            genres = setOf("katastroficky", "dobrodruzny", "sci-fi")
        ),
        LexicalGroup(
            coreStems = setOf("superhrdin", "superschop", "komiks", "hrdin", "schopnost"),
            genres = setOf("akcni", "dobrodruzny", "sci-fi")
        ),
        LexicalGroup(
            coreStems = setOf("pirat", "korab", "poklad", "more", "namorn", "kapitan", "lod"),
            genres = setOf("dobrodruzny")
        ),
        LexicalGroup(
            coreStems = setOf("dinosaur", "pravek", "jursk"),
            genres = setOf("dobrodruzny", "sci-fi")
        ),
        LexicalGroup(
            coreStems = setOf("animov", "kreslen"),
            genres = setOf("animovany", "animation", "rodinny")
        ),
        LexicalGroup(
            coreStems = setOf("dokument", "prirod", "zvir", "histori", "ved", "ocean"),
            genres = setOf("dokumentarni", "documentary")
        )
    )

    private val czechSuffixes = listOf(
        "icich", "icim", "ovani", "ovate", "ujeme", "ujete", "ovali", "ovala", "ovalo",
        "nych", "nemu", "neho", "skou", "skych", "skym", "skymi", "skou",
        "ich", "imi", "eho", "emu", "ych", "ymi", "ovi", "ove", "ova", "ovo", "ovou",
        "ovat", "uje", "uji", "ice", "ici", "ika", "iku", "iky", "ikem",
        "sky", "ska", "ske", "sti", "nou", "ach", "ech", "ami", "emi",
        "ni", "ny", "na", "ne", "ek", "ik", "ka", "ku", "ky",
        "em", "am", "um", "ou", "mi", "ov", "at", "et", "it", "ot", "ut",
        "a", "e", "i", "o", "u", "y"
    )

    private val metaAudienceNextPrefixes = listOf(
        "serial", "knih", "kniz", "ctenar", "divak", "publik", "posluch", "fanousk", "milovnik"
    )

    fun stemCzech(rawWord: String): String =
        stemAlreadyNormalized(VoiceCommandProcessor.normalizeCzech(rawWord).trim())

    data class QueryConcept(
        val originalToken: String,
        val primaryStem: String,
        val coreStems: Set<String>,
        val relatedStems: Set<String>,
        val synonymStems: Set<String>,
        val associatedGenres: Set<String>
    )

    data class QueryAnalysis(
        val contentTokens: List<String>,
        val concepts: List<QueryConcept>
    ) {
        val conceptCount: Int get() = concepts.size
        val webKeywords: List<String> get() = contentTokens
    }

    fun analyzeQuery(query: String): QueryAnalysis {
        val norm = VoiceCommandProcessor.normalizeCzech(query)
        val rawTokens = norm.split(wordSplitRegex).filter { it.length >= 3 && it !in stopWords }.distinct()
        val concepts = mutableListOf<QueryConcept>()
        val usedGroupIndices = HashSet<Int>()

        for (token in rawTokens) {
            val stem = stemAlreadyNormalized(token)
            val matchedGroupIndices = lexicalGroups.indices.filter { idx ->
                val group = lexicalGroups[idx]
                group.allStems.any { gStem -> stemMatchesWord(gStem, token, stem) || stemMatchesWord(gStem, stem, stem) }
            }

            if (matchedGroupIndices.isNotEmpty()) {
                val freshIndices = matchedGroupIndices.filter { it !in usedGroupIndices }
                val targetIndices = if (freshIndices.isNotEmpty()) freshIndices else matchedGroupIndices
                targetIndices.forEach { usedGroupIndices.add(it) }

                val coreStems = LinkedHashSet<String>().apply {
                    add(token)
                    add(stem)
                }
                val relatedStems = LinkedHashSet<String>()
                val genres = LinkedHashSet<String>()

                for (idx in targetIndices) {
                    val group = lexicalGroups[idx]
                    val hitCore = group.coreStems.any { gStem ->
                        stemMatchesWord(gStem, token, stem) || stemMatchesWord(gStem, stem, stem)
                    }
                    if (hitCore || group.relatedStems.isEmpty()) {
                        coreStems.addAll(group.coreStems)
                        relatedStems.addAll(group.relatedStems)
                    } else {
                        // User queried with a broad/related term (e.g. "magie" or "skola"): keep both accessible
                        coreStems.addAll(group.coreStems)
                        coreStems.addAll(group.relatedStems)
                    }
                    genres.addAll(group.genres)
                }
                val allSyns = LinkedHashSet<String>().apply {
                    addAll(coreStems)
                    addAll(relatedStems)
                }
                concepts.add(
                    QueryConcept(
                        originalToken = token,
                        primaryStem = stem,
                        coreStems = coreStems,
                        relatedStems = relatedStems,
                        synonymStems = allSyns,
                        associatedGenres = genres
                    )
                )
            } else {
                val single = setOf(token, stem)
                concepts.add(
                    QueryConcept(
                        originalToken = token,
                        primaryStem = stem,
                        coreStems = single,
                        relatedStems = emptySet(),
                        synonymStems = single,
                        associatedGenres = emptySet()
                    )
                )
            }
        }
        return QueryAnalysis(contentTokens = rawTokens, concepts = concepts)
    }

    fun extractSearchKeywords(query: String): List<String> =
        analyzeQuery(query).webKeywords

    private fun stemAlreadyNormalized(w: String): String {
        if (w.length <= 3) return w
        if (w == "deti" || w == "dite" || w == "ditete" || w == "detem" || w == "detmi") return "det"
        if (w.startsWith("kouzelnick")) return "kouzelnick"
        if (w.startsWith("kouzelnik") || w.startsWith("kouzelnic")) return "kouzelnik"
        if (w.startsWith("carodej")) return "carodej"
        if (w.startsWith("cestov") || w.startsWith("cestuj")) return "cestov"

        var stem = w
        for (suffix in czechSuffixes) {
            if (stem.endsWith(suffix) && stem.length - suffix.length >= 3) {
                stem = stem.dropLast(suffix.length)
                break
            }
        }
        // Handle Slavic masculine animate plural palatalization (k + i -> ci)
        if (stem.endsWith("nic") && stem.length >= 5) {
            stem = stem.dropLast(1) + "k"
        } else if (stem == "spoluzac" || stem == "kluc" || stem == "zac" || stem == "vojac") {
            stem = stem.dropLast(1) + "k"
        }
        return stem
    }

    private data class StemmedToken(val word: String, val stem: String)

    private fun stemMatchesWord(stem: String, word: String, wordStem: String = stemAlreadyNormalized(word)): Boolean {
        if (stem.isBlank() || word.isBlank()) return false
        if (word == stem) return true
        if (stem == "det") {
            return word.startsWith("deti") || word.startsWith("detsk") ||
                word.startsWith("detem") || word.startsWith("detmi") || word == "dite" || word == "ditete"
        }
        if (stem == "zak") {
            return word == "zaka" || word == "zakovi" || word == "zaku" ||
                word == "zakum" || word == "zaky" || word == "zaci" ||
                word.startsWith("zakyn") || word.startsWith("zack")
        }
        if (stem == "kouzelnik") {
            return word.startsWith("kouzelnik") || word.startsWith("kouzelnic")
        }
        if (stem == "kouzeln") {
            return word.startsWith("kouzeln") &&
                !word.startsWith("kouzelnik") && !word.startsWith("kouzelnic")
        }
        if (stem == "kouzl") {
            return word == "kouzel" || word.startsWith("kouzl")
        }
        if (stem == "mag") {
            return word == "maga" || word == "magu" || word == "magovi" ||
                word == "magem" || word == "magove" || word == "magy" || word == "magum"
        }
        if (stem == "car") {
            return word == "cary" || word.startsWith("carov") || word.startsWith("carod")
        }
        if (stem == "cas") {
            return word == "casu" || word == "casem" || word == "casy" || word.startsWith("casov")
        }
        if (stem == "lod") {
            return word == "lodi" || word == "lode" || word == "lodni"
        }
        if (stem == "ved") {
            return word == "veda" || word == "vedy" || word == "vede" || word.startsWith("vedec") ||
                word.startsWith("vedeck")
        }
        if (stem.length >= 4 && word.startsWith(stem)) return true
        return wordStem == stem || (stem.length >= 4 && wordStem.startsWith(stem))
    }

    private fun tokenizeNormalized(text: String): List<StemmedToken> {
        if (text.isBlank()) return emptyList()
        return VoiceCommandProcessor.normalizeCzech(text)
            .split(wordSplitRegex)
            .filter { it.length >= 2 }
            .map { StemmedToken(word = it, stem = stemAlreadyNormalized(it)) }
    }

    private fun findMatchedWordInText(
        stems: Set<String>,
        tokens: List<StemmedToken>
    ): String? {
        for (token in tokens) {
            for (s in stems) {
                if (stemMatchesWord(s, token.word, token.stem)) return token.word
            }
        }
        return null
    }

    private data class OverviewConceptEvidence(
        val coreDistinctCount: Int,
        val coreHitCount: Int,
        val relatedDistinctCount: Int,
        val relatedHitCount: Int,
        val metaHitCount: Int,
        val directExactMatch: Boolean,
        val bestMatchedWord: String?
    )

    private fun isMetaTokenAt(tokens: List<StemmedToken>, index: Int, matchedStem: String): Boolean {
        val prev1 = tokens.getOrNull(index - 1)?.word
        val prev2 = tokens.getOrNull(index - 2)?.word
        val next1 = tokens.getOrNull(index + 1)?.word
        // Audience / source medium descriptors like "oblíbeného dětského seriálu", "dětské knihy", "mladé čtenáře", "pro děti"
        if (matchedStem in setOf("det", "dite", "mlad", "mladez")) {
            if (prev1 in setOf("pro", "urcen", "urcena", "urceno", "urceny")) return true
            if (next1 != null && metaAudienceNextPrefixes.any { next1.startsWith(it) }) return true
        }
        // Figurative idiom "neztratil nic ze svého kouzla"
        if (matchedStem in setOf("kouzl", "kouzel") && tokens[index].word in setOf("kouzlo", "kouzla")) {
            if (prev1 in setOf("sveho", "svemu", "svych", "sve") || prev2 in setOf("sveho", "svemu", "svych")) {
                return true
            }
        }
        return false
    }

    private fun analyzeOverviewConcept(
        concept: QueryConcept,
        tokens: List<StemmedToken>
    ): OverviewConceptEvidence {
        val coreDistinct = LinkedHashSet<String>()
        val relatedDistinct = LinkedHashSet<String>()
        var coreHits = 0
        var relatedHits = 0
        var metaHits = 0
        var directExact = false
        var bestCoreWord: String? = null
        var bestRelatedWord: String? = null
        var bestMetaWord: String? = null
        val directStems = setOf(concept.originalToken, concept.primaryStem)

        for (i in tokens.indices) {
            val tok = tokens[i]
            val matchedCore = concept.coreStems.firstOrNull { stemMatchesWord(it, tok.word, tok.stem) }
            if (matchedCore != null) {
                if (isMetaTokenAt(tokens, i, matchedCore)) {
                    metaHits++
                    if (bestMetaWord == null) bestMetaWord = tok.word
                } else {
                    coreDistinct.add(matchedCore)
                    coreHits++
                    val isDirect = directStems.any { stemMatchesWord(it, tok.word, tok.stem) }
                    if (isDirect) directExact = true
                    if (bestCoreWord == null || (isDirect && !directStems.any { stemMatchesWord(it, bestCoreWord) })) {
                        bestCoreWord = tok.word
                    }
                }
                continue
            }

            val matchedRelated = concept.relatedStems.firstOrNull { stemMatchesWord(it, tok.word, tok.stem) }
            if (matchedRelated != null) {
                if (isMetaTokenAt(tokens, i, matchedRelated)) {
                    metaHits++
                    if (bestMetaWord == null) bestMetaWord = tok.word
                } else {
                    relatedDistinct.add(matchedRelated)
                    relatedHits++
                    if (bestRelatedWord == null) bestRelatedWord = tok.word
                }
            }
        }

        return OverviewConceptEvidence(
            coreDistinctCount = coreDistinct.size,
            coreHitCount = coreHits,
            relatedDistinctCount = relatedDistinct.size,
            relatedHitCount = relatedHits,
            metaHitCount = metaHits,
            directExactMatch = directExact,
            bestMatchedWord = bestCoreWord ?: bestRelatedWord ?: bestMetaWord
        )
    }

    private fun extractPlotExcerpt(originalOverview: String?, matchedNormWord: String?): String? {
        val raw = originalOverview?.replace("\n", " ")?.replace(Regex("\\s+"), " ")?.trim() ?: return null
        if (raw.isBlank()) return null
        if (matchedNormWord.isNullOrBlank()) return raw.take(110)

        val words = raw.split(" ")
        val idx = words.indexOfFirst { w ->
            val normW = VoiceCommandProcessor.normalizeCzech(w).replace(wordSplitRegex, "")
            normW == matchedNormWord || normW.startsWith(matchedNormWord)
        }
        if (idx < 0) return raw.take(110)

        val from = (idx - 4).coerceAtLeast(0)
        val to = (idx + 7).coerceAtMost(words.size)
        val snippet = words.subList(from, to).joinToString(" ")
        val prefix = if (from > 0) "…" else ""
        val suffix = if (to < words.size) "…" else ""
        return "„$prefix$snippet$suffix“"
    }

    fun scoreCatalog(
        query: String,
        items: List<EmbyItem>,
        webCandidates: List<WebMovieCandidate> = emptyList(),
        maxResults: Int = 75
    ): List<ScoredCatalogItem> {
        val normQuery = VoiceCommandProcessor.normalizeCzech(query)
        val analysis = analyzeQuery(query)

        val webTitleMap = LinkedHashMap<String, WebMovieCandidate>()
        webCandidates.forEach { cand ->
            val normTitle = VoiceCommandProcessor.normalizeCzech(cand.title)
            if (normTitle.length >= 2 && !webTitleMap.containsKey(normTitle)) {
                webTitleMap[normTitle] = cand
            }
        }

        val wantsMovieOnly = normQuery.contains("film") && !normQuery.contains("serial")
        val wantsSeriesOnly = normQuery.contains("serial") && !normQuery.contains("film")
        val wantsUnwatched = listOf("nevidel", "neshlednut", "nevidene", "nerozkoukan", "nove", "novy")
            .any { normQuery.contains(it) }
        val wantsBest = listOf("nejlepsi", "top", "kvalitni", "dobre hodnocen").any { normQuery.contains(it) }
        val wantsHorror = listOf("horor", "strach", "desiv", "strasid").any { normQuery.contains(it) }
        val hasFamilyYouthConcept = analysis.concepts.any { c ->
            c.coreStems.any { it in setOf("det", "dite", "pohadk", "animov") }
        }

        val scored = items
            .asSequence()
            .filter { it.type in setOf("Movie", "Series", "BoxSet") }
            .distinctBy { it.id }
            .map { item ->
                val nName = VoiceCommandProcessor.normalizeCzech(item.name)
                val nOrig = VoiceCommandProcessor.normalizeCzech(item.originalTitle.orEmpty())

                val nameTokens = tokenizeNormalized(item.name) + tokenizeNormalized(item.originalTitle.orEmpty())
                val overviewTokens = tokenizeNormalized(item.overview.orEmpty()) +
                    item.taglines.flatMap { tokenizeNormalized(it) }
                val tagTokens = item.tags.flatMap { tokenizeNormalized(it) }
                val peopleTokens = item.people.flatMap { tokenizeNormalized(it.name) }
                val nGenres = item.genres.map { VoiceCommandProcessor.normalizeCzech(it) }

                var score = 0
                val reasons = mutableListOf<String>()
                var conceptHits = 0
                var coreConceptHits = 0
                var genreOnlyConceptHits = 0
                var firstMatchedOverviewWord: String? = null
                var preferredCoreOverviewWord: String? = null
                val matchedPlotWords = LinkedHashSet<String>()

                if (nName == normQuery || (nOrig.isNotBlank() && nOrig == normQuery)) {
                    score += 240
                    reasons.add("Přesná shoda názvu")
                }

                // Score every user concept against actual server item fields
                for (concept in analysis.concepts) {
                    val ev = analyzeOverviewConcept(concept, overviewTokens)
                    val nameCoreWord = findMatchedWordInText(concept.coreStems, nameTokens)
                    val nameRelatedWord = if (nameCoreWord == null) findMatchedWordInText(concept.relatedStems, nameTokens) else null
                    val tagWord = findMatchedWordInText(concept.synonymStems, tagTokens)
                    val peopleWord = findMatchedWordInText(setOf(concept.originalToken, concept.primaryStem), peopleTokens)
                    val yearMatch = item.productionYear?.toString() == concept.originalToken
                    val genreMatch = concept.associatedGenres.any { g -> nGenres.any { it.contains(g) } }

                    var strongConceptMatch = false
                    var matchedCoreRole = false

                    if (nameCoreWord != null) {
                        score += 28
                        strongConceptMatch = true
                        matchedCoreRole = true
                        matchedPlotWords.add(nameCoreWord)
                    } else if (nameRelatedWord != null) {
                        score += 10
                        matchedPlotWords.add(nameRelatedWord)
                    }

                    if (ev.coreDistinctCount > 0) {
                        score += if (ev.directExactMatch) 54 else 46
                        score += (ev.coreDistinctCount - 1).coerceIn(0, 2) * 16
                        score += (ev.coreHitCount - 1).coerceIn(0, 3) * 6
                        score += ev.relatedDistinctCount.coerceIn(0, 2) * 8
                        strongConceptMatch = true
                        matchedCoreRole = true
                        if (preferredCoreOverviewWord == null) preferredCoreOverviewWord = ev.bestMatchedWord
                        if (firstMatchedOverviewWord == null) firstMatchedOverviewWord = ev.bestMatchedWord
                        ev.bestMatchedWord?.let { matchedPlotWords.add(it) }
                    } else if (ev.relatedDistinctCount > 0) {
                        score += 24
                        score += (ev.relatedDistinctCount - 1).coerceIn(0, 2) * 8
                        score += (ev.relatedHitCount - 1).coerceIn(0, 2) * 4
                        // Weak figurative magic words ("kouzlo", "čáry") without genre alignment in multi-concept queries shouldn't pass as a full hit
                        val isOnlyWeakMagicNoun = concept.relatedStems.contains("kouzl") &&
                            ev.relatedDistinctCount == 1 && !genreMatch && nameCoreWord == null && tagWord == null
                        if (analysis.conceptCount <= 1 || !isOnlyWeakMagicNoun) {
                            strongConceptMatch = true
                        }
                        if (firstMatchedOverviewWord == null) firstMatchedOverviewWord = ev.bestMatchedWord
                        ev.bestMatchedWord?.let { matchedPlotWords.add(it) }
                    } else if (ev.metaHitCount > 0) {
                        // Audience descriptor (e.g. "dětského seriálu") gives minor signal only
                        score += 10
                        if (analysis.conceptCount <= 1) {
                            strongConceptMatch = true
                        }
                        if (firstMatchedOverviewWord == null) firstMatchedOverviewWord = ev.bestMatchedWord
                    }

                    if (tagWord != null) {
                        score += 24
                        strongConceptMatch = true
                        matchedPlotWords.add(tagWord)
                    }
                    if (peopleWord != null) {
                        score += 36
                        strongConceptMatch = true
                        matchedCoreRole = true
                    }
                    if (yearMatch) {
                        score += 30
                        strongConceptMatch = true
                        matchedCoreRole = true
                    }

                    if (strongConceptMatch) {
                        conceptHits++
                        if (matchedCoreRole) coreConceptHits++
                        if (genreMatch) score += 14
                    } else if (genreMatch) {
                        genreOnlyConceptHits++
                        score += 10
                    }
                }

                // Multi-concept coherence bonus (reward matching all requested core roles)
                if (analysis.conceptCount >= 2 && conceptHits >= 2) {
                    val allCoreBonus = if (coreConceptHits >= analysis.conceptCount) 35 else 0
                    score += 75 + (conceptHits - 2) * 25 + coreConceptHits * 25 + allCoreBonus
                }

                // Penalize pure horror movies when searching for kids/family topics without asking for horror
                if (hasFamilyYouthConcept && !wantsHorror) {
                    val isHorror = nGenres.any { it.contains("horor") || it.contains("horror") }
                    val hasFamilyOrFantasySafe = nGenres.any {
                        it.contains("rodinny") || it.contains("family") || it.contains("pohadka") || it.contains("animov")
                    }
                    if (isHorror && !hasFamilyOrFantasySafe) {
                        score -= 55
                    }
                }

                // Optional boost from dynamic online plot search (Wikipedia / ČSFD)
                val matchedWeb = webTitleMap.entries.firstOrNull { (webTitle, _) ->
                    nName == webTitle || nOrig == webTitle ||
                        (webTitle.length >= 4 && (nName.contains(webTitle) || nOrig.contains(webTitle)))
                }?.value

                var webMatch = false
                if (matchedWeb != null) {
                    val webTokens = tokenizeNormalized(matchedWeb.snippet) + tokenizeNormalized(matchedWeb.title)
                    val webConceptSupport = analysis.concepts.count { c ->
                        findMatchedWordInText(c.synonymStems, webTokens) != null
                    }
                    if (conceptHits >= 1 || webConceptSupport >= 1 || item.overview.isNullOrBlank()) {
                        score += 55 + webConceptSupport * 20
                        webMatch = true
                        reasons.add("Shoda přes ${matchedWeb.source}")
                    }
                }

                // Build human-readable Czech reason directly from the Emby item's plot/tags
                if (conceptHits > 0) {
                    val excerpt = extractPlotExcerpt(item.overview, preferredCoreOverviewWord ?: firstMatchedOverviewWord)
                    if (excerpt != null) {
                        reasons.add("Děj na serveru: $excerpt")
                    } else if (matchedPlotWords.isNotEmpty()) {
                        reasons.add("Shoda v metadatech: ${matchedPlotWords.take(3).joinToString(", ")}")
                    }
                } else if (genreOnlyConceptHits > 0 && analysis.conceptCount == 1) {
                    reasons.add("Žánr: ${item.genres.take(2).joinToString(", ")}")
                }

                if (wantsMovieOnly && item.type == "Movie") score += 12
                if (wantsMovieOnly && item.type == "BoxSet") score += 6
                if (wantsSeriesOnly && item.type == "Series") score += 12
                if (wantsUnwatched && item.userData?.played != true) {
                    score += 10
                    if (reasons.isNotEmpty()) reasons.add("Neshlédnuté")
                }
                if (wantsBest) {
                    score += ((item.communityRating ?: 0f) * 2.5f).toInt()
                }
                if ((item.communityRating ?: 0f) >= 7.0f) score += 3

                ScoredCatalogItem(
                    item = item,
                    score = score,
                    matchedReasons = reasons,
                    conceptHits = conceptHits,
                    matchedTitleSuggestion = webMatch
                )
            }
            .sortedWith(
                compareByDescending<ScoredCatalogItem> { it.conceptHits }
                    .thenByDescending { it.matchedTitleSuggestion }
                    .thenByDescending { it.score }
            )
            .toList()

        val strong = scored.filter { it.conceptHits > 0 || it.matchedTitleSuggestion || (analysis.conceptCount <= 1 && it.score >= 22) }
            .take(maxResults)
        return if (strong.size >= 25) {
            strong
        } else {
            (strong + scored.filter { it !in strong }.take(maxResults - strong.size))
                .distinctBy { it.item.id }
        }
    }

    fun buildLocalRecommendationDecision(
        query: String,
        items: List<EmbyItem>,
        webCandidates: List<WebMovieCandidate> = emptyList(),
        hasLlmConfigured: Boolean
    ): AiDecisionDto {
        val analysis = analyzeQuery(query)
        val ranked = scoreCatalog(query, items, webCandidates = webCandidates, maxResults = 36)
        val hasMultiConceptMatch = analysis.conceptCount >= 2 && ranked.any { it.conceptHits >= 2 }

        val strictlyMatched = ranked.filter { scored ->
            when {
                analysis.conceptCount >= 2 && hasMultiConceptMatch -> {
                    scored.conceptHits >= 2 || (scored.matchedTitleSuggestion && scored.conceptHits >= 1)
                }
                analysis.conceptCount >= 2 -> {
                    (scored.conceptHits >= 1 && scored.score >= 55) ||
                        (scored.matchedTitleSuggestion && scored.score >= 65)
                }
                analysis.conceptCount == 1 -> {
                    scored.conceptHits >= 1 || scored.matchedTitleSuggestion || scored.score >= 28
                }
                else -> scored.score >= 24
            }
        }.take(12)

        val recDtos = strictlyMatched.map { scored ->
            val genres = scored.item.genres.take(3).joinToString(", ")
            val rating = scored.item.communityRating?.let { "★ ${((it * 10).toInt() / 10.0)}" }
            val reasonText = buildList {
                if (scored.matchedReasons.isNotEmpty()) add(scored.matchedReasons.joinToString(" • "))
                if (genres.isNotBlank()) add(genres)
                if (rating != null) add(rating)
            }.joinToString(" • ").ifBlank { "Dostupné na vašem serveru" }
            AiRecommendationDto(itemId = scored.item.id, reason = reasonText)
        }

        val hintSuffix = if (!hasLlmConfigured) {
            "\n\nTip: Vyhledáno přímo v popisech dějů na tvém Emby serveru" +
                (if (webCandidates.isNotEmpty()) " (doplněno o Wikipedia/ČSFD)" else "") +
                ". Pro volnou konverzaci s AI můžeš případně přidat API klíč v Nastavení."
        } else {
            ""
        }

        val reply = if (recDtos.isNotEmpty()) {
            "Našel jsem na tvém serveru ${recDtos.size} titulů podle popisu děje:$hintSuffix"
        } else {
            val webTips = webCandidates
                .map { it.title }
                .distinct()
                .take(5)
                .joinToString(", ")
            val webNote = if (webTips.isNotBlank()) {
                " Na internetu jsem k popisu našel např. $webTips, ale na tvém Emby serveru nebyly nalezeny."
            } else {
                ""
            }
            "V lokálních popisech děje na tvém Emby serveru jsem nenašel přesnou shodu.$webNote$hintSuffix"
        }

        return AiDecisionDto(
            action = "recommend",
            reply = reply,
            recommendations = recDtos
        )
    }
}
