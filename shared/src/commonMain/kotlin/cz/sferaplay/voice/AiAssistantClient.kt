package cz.sferaplay.voice

import cz.sferaplay.i18n.VoiceAiRuntimeText
import cz.sferaplay.model.AiAssistantSettings
import cz.sferaplay.model.EmbyItem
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
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.abs
import kotlin.math.ln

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
    val settingsCategory: String? = null,
    val mediaType: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val suggestedTitles: List<String> = emptyList(),
    val recommendations: List<AiRecommendationDto> = emptyList()
)

data class AiChatTurn(
    val isUser: Boolean,
    val text: String,
    val recommendedTitles: List<String> = emptyList()
)

data class AiScreenContext(
    val currentScreen: String,
    val focusedItemId: String?,
    val focusedItemName: String?,
    val isPlayerActive: Boolean,
    val playingItemName: String?,
    val responseLanguage: String = "English"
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

@Serializable
private data class GeminiGenerateContentRequest(
    @SerialName("system_instruction")
    val systemInstruction: GeminiContent? = null,
    val contents: List<GeminiContent>,
    val generationConfig: GeminiGenerationConfig? = null
)

@Serializable
private data class GeminiContent(
    val parts: List<GeminiPart>
)

@Serializable
private data class GeminiPart(
    val text: String? = null,
    @SerialName("inline_data")
    val inlineData: GeminiInlineData? = null
)

@Serializable
private data class GeminiInlineData(
    @SerialName("mime_type")
    val mimeType: String,
    val data: String
)

@Serializable
private data class GeminiGenerationConfig(
    val temperature: Double = 0.1,
    @SerialName("response_mime_type")
    val responseMimeType: String? = null
)

@Serializable
private data class GeminiGenerateContentResponse(
    val candidates: List<GeminiCandidate> = emptyList(),
    val error: ChatApiError? = null
)

@Serializable
private data class GeminiCandidate(
    val content: GeminiContent? = null
)

data class ScoredCatalogItem(
    val item: EmbyItem,
    val score: Int,
    val matchedReasons: List<String>,
    val conceptHits: Int = 0,
    val matchedTitleSuggestion: Boolean = false
)

data class UserTasteProfile(
    val favoriteCount: Int,
    val watchedCount: Int,
    val genreWeights: Map<String, Double>,
    val directorWeights: Map<String, Double>,
    val actorWeights: Map<String, Double>,
    val preferredYear: Double?,
    val topGenreDisplayNames: List<String>,
    val topDirectorDisplayNames: List<String>,
    val topActorDisplayNames: List<String>
) {
    val hasSignals: Boolean
        get() = favoriteCount > 0 || watchedCount >= 2 || genreWeights.isNotEmpty()

    fun affinityScore(item: EmbyItem): Double {
        if (!hasSignals) return 0.0
        var total = 0.0

        val normGenres = item.genres.map { VoiceCommandProcessor.normalizeCzech(it) }.filter { it.isNotBlank() }
        if (normGenres.isNotEmpty()) {
            var genreSum = 0.0
            for (g in normGenres) {
                genreSum += genreWeights[g] ?: 0.0
            }
            total += (genreSum / normGenres.size.coerceAtLeast(1)) * 18.0
        }

        val itemDirectors = item.people.filter { it.type.equals("Director", ignoreCase = true) }
        for (d in itemDirectors) {
            val w = directorWeights[VoiceCommandProcessor.normalizeCzech(d.name)] ?: 0.0
            total += w * 12.0
        }

        val itemActors = item.people.filter { it.type.equals("Actor", ignoreCase = true) }.take(6)
        var actorBoost = 0.0
        for (a in itemActors) {
            actorBoost += (actorWeights[VoiceCommandProcessor.normalizeCzech(a.name)] ?: 0.0) * 5.0
        }
        total += actorBoost.coerceAtMost(10.0)

        val yr = item.productionYear
        if (yr != null && preferredYear != null) {
            val diff = abs(yr - preferredYear)
            if (diff <= 6) total += 3.0 else if (diff <= 12) total += 1.5
        }
        return total.coerceIn(0.0, 32.0)
    }

    fun matchingTasteReason(item: EmbyItem): String? {
        val rt = VoiceAiRuntimeText.current
        val topDir = item.people
            .firstOrNull { it.type.equals("Director", ignoreCase = true) && (directorWeights[VoiceCommandProcessor.normalizeCzech(it.name)] ?: 0.0) >= 0.4 }
            ?.name
        if (topDir != null) return rt.reasonDirectorStyle(topDir)

        val matchedGenres = item.genres
            .filter { (genreWeights[VoiceCommandProcessor.normalizeCzech(it)] ?: 0.0) >= 0.45 }
            .take(2)
        if (matchedGenres.isNotEmpty()) return rt.reasonMatchesTaste(matchedGenres.joinToString(", "))
        return null
    }

    fun toPromptSummary(): String {
        if (!hasSignals) return "No watch history yet."
        return buildString {
            append("watched=$watchedCount, favorites=$favoriteCount")
            if (topGenreDisplayNames.isNotEmpty()) {
                append(", topGenres=[${topGenreDisplayNames.joinToString(", ")}]")
            }
            if (topDirectorDisplayNames.isNotEmpty()) {
                append(", favoriteDirectors=[${topDirectorDisplayNames.joinToString(", ")}]")
            }
            if (topActorDisplayNames.isNotEmpty()) {
                append(", favoriteActors=[${topActorDisplayNames.joinToString(", ")}]")
            }
            if (preferredYear != null) {
                append(", preferredEra≈${preferredYear.toInt()}")
            }
        }
    }

    companion object {
        val EMPTY = UserTasteProfile(0, 0, emptyMap(), emptyMap(), emptyMap(), null, emptyList(), emptyList(), emptyList())

        fun fromCatalog(items: List<EmbyItem>): UserTasteProfile {
            val rawGenres = mutableMapOf<String, Double>()
            val genreDisplay = mutableMapOf<String, String>()
            val rawDirectors = mutableMapOf<String, Double>()
            val dirDisplay = mutableMapOf<String, String>()
            val dirCounts = mutableMapOf<String, Int>()
            val rawActors = mutableMapOf<String, Double>()
            val actorDisplay = mutableMapOf<String, String>()
            val actorCounts = mutableMapOf<String, Int>()

            var favCount = 0
            var watchedCount = 0
            var weightedYearSum = 0.0
            var yearWeightTotal = 0.0

            for (item in items) {
                if (item.type !in setOf("Movie", "Series")) continue
                val ud = item.userData ?: continue
                val isFav = ud.isFavorite
                val isPlayed = ud.played
                val playCount = ud.playCount
                val inProgress = (ud.playedPercentage ?: 0.0) >= 15.0

                if (isFav) favCount++
                if (isPlayed) watchedCount++

                val weight = when {
                    isFav && playCount >= 2 -> 4.0
                    isFav -> 3.0
                    playCount >= 2 -> 2.0
                    isPlayed -> 1.0
                    inProgress -> 1.15
                    else -> 0.0
                }
                if (weight <= 0.0) continue

                item.genres.forEach { g ->
                    val norm = VoiceCommandProcessor.normalizeCzech(g)
                    if (norm.isNotBlank()) {
                        rawGenres[norm] = (rawGenres[norm] ?: 0.0) + weight
                        genreDisplay.putIfAbsent(norm, g)
                    }
                }
                item.people.forEach { p ->
                    val norm = VoiceCommandProcessor.normalizeCzech(p.name)
                    if (norm.length < 3) return@forEach
                    if (p.type.equals("Director", ignoreCase = true)) {
                        rawDirectors[norm] = (rawDirectors[norm] ?: 0.0) + weight
                        dirCounts[norm] = (dirCounts[norm] ?: 0) + 1
                        dirDisplay.putIfAbsent(norm, p.name)
                    } else if (p.type.equals("Actor", ignoreCase = true)) {
                        rawActors[norm] = (rawActors[norm] ?: 0.0) + weight * 0.7
                        actorCounts[norm] = (actorCounts[norm] ?: 0) + 1
                        actorDisplay.putIfAbsent(norm, p.name)
                    }
                }
                item.productionYear?.let { yr ->
                    if (yr in 1920..2035) {
                        weightedYearSum += yr * weight
                        yearWeightTotal += weight
                    }
                }
            }

            if (rawGenres.isEmpty() && rawDirectors.isEmpty() && rawActors.isEmpty()) return EMPTY

            val maxGenre = rawGenres.values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
            val normGenreWeights = rawGenres.mapValues { (it.value / maxGenre).coerceIn(0.0, 1.0) }

            val qualDirectors = rawDirectors.filter { (k, _) -> (dirCounts[k] ?: 0) >= 2 || (rawDirectors[k] ?: 0.0) >= 3.0 }
            val maxDir = qualDirectors.values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
            val normDirWeights = qualDirectors.mapValues { (it.value / maxDir).coerceIn(0.0, 1.0) }

            val qualActors = rawActors.filter { (k, _) -> (actorCounts[k] ?: 0) >= 2 || (rawActors[k] ?: 0.0) >= 2.5 }
            val maxActor = qualActors.values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
            val normActorWeights = qualActors.mapValues { (it.value / maxActor).coerceIn(0.0, 1.0) }

            val topGenreNames = normGenreWeights.entries
                .sortedByDescending { it.value }
                .take(5)
                .mapNotNull { genreDisplay[it.key] }
            val topDirNames = normDirWeights.entries
                .sortedByDescending { it.value }
                .take(4)
                .mapNotNull { dirDisplay[it.key] }
            val topActorNames = normActorWeights.entries
                .sortedByDescending { it.value }
                .take(5)
                .mapNotNull { actorDisplay[it.key] }

            return UserTasteProfile(
                favoriteCount = favCount,
                watchedCount = watchedCount,
                genreWeights = normGenreWeights,
                directorWeights = normDirWeights,
                actorWeights = normActorWeights,
                preferredYear = if (yearWeightTotal > 0.0) weightedYearSum / yearWeightTotal else null,
                topGenreDisplayNames = topGenreNames,
                topDirectorDisplayNames = topDirNames,
                topActorDisplayNames = topActorNames
            )
        }
    }
}

class AiAssistantClient {

    private val client = HttpClient {
        install(ContentNegotiation) {
            json(defaultJson)
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 12_000L
            requestTimeoutMillis = 35_000L
            socketTimeoutMillis = 35_000L
        }
    }

    suspend fun testConnection(settings: AiAssistantSettings): String {
        val baseUrl = settings.apiBaseUrl.trim().trimEnd('/')
        if (baseUrl.isBlank()) error("API URL is required.")
        if (settings.modelName.isBlank()) error("Model name is required.")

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
                            content = "Reply with one word: OK"
                        )
                    ),
                    temperature = 0.0
                )
            )
        }
        val bodyText = resp.bodyAsText()
        if (!resp.status.isSuccess()) {
            val apiErr = runCatching { defaultJson.decodeFromString<ChatCompletionResponse>(bodyText).error?.message }.getOrNull()
            error("HTTP ${resp.status.value}: ${apiErr ?: bodyText.take(180)}")
        }
        val parsed = defaultJson.decodeFromString<ChatCompletionResponse>(bodyText)
        val content = parsed.choices.firstOrNull()?.message?.content?.trim().orEmpty()
        if (content.isBlank()) error("API returned an empty response.")
        return "Connected (${settings.modelName}): $content"
    }

    suspend fun askAssistant(
        settings: AiAssistantSettings,
        userPrompt: String,
        history: List<AiChatTurn>,
        libraries: List<EmbyItem>,
        candidates: List<ScoredCatalogItem>,
        context: AiScreenContext,
        tasteProfile: UserTasteProfile = UserTasteProfile.EMPTY,
        analysisSummary: String? = null
    ): AiDecisionDto {
        val baseUrl = settings.apiBaseUrl.trim().trimEnd('/')
        val systemPrompt = buildSystemPrompt(
            libraries = libraries,
            candidates = candidates,
            context = context,
            tasteProfile = tasteProfile,
            analysisSummary = analysisSummary
        )
        val messages = buildList {
            add(ChatMessagePayload(role = "system", content = systemPrompt))
            history.takeLast(8).forEach { turn ->
                val text = if (!turn.isUser && turn.recommendedTitles.isNotEmpty()) {
                    val numbered = turn.recommendedTitles.mapIndexed { i, t -> "${i + 1}. $t" }.joinToString(", ")
                    "${turn.text}\n[Previously recommended items: $numbered]"
                } else {
                    turn.text
                }
                add(
                    ChatMessagePayload(
                        role = if (turn.isUser) "user" else "assistant",
                        content = text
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
                    temperature = 0.25
                )
            )
        }

        val bodyText = resp.bodyAsText()
        if (!resp.status.isSuccess()) {
            val apiErr = runCatching { defaultJson.decodeFromString<ChatCompletionResponse>(bodyText).error?.message }.getOrNull()
            error("HTTP ${resp.status.value}: ${apiErr ?: bodyText.take(200)}")
        }

        val completion = defaultJson.decodeFromString<ChatCompletionResponse>(bodyText)
        val rawContent = completion.choices.firstOrNull()?.message?.content?.trim()
            ?: error("AI returned an empty response.")
        return parseDecisionJson(rawContent)
    }

    @OptIn(ExperimentalEncodingApi::class)
    suspend fun askAssistantWithAudio(
        settings: AiAssistantSettings,
        audioBytes: ByteArray,
        mimeType: String,
        history: List<AiChatTurn>,
        libraries: List<EmbyItem>,
        candidates: List<ScoredCatalogItem>,
        context: AiScreenContext,
        tasteProfile: UserTasteProfile = UserTasteProfile.EMPTY
    ): AiDecisionDto {
        val model = settings.modelName.trim().ifBlank { "gemini-2.5-flash" }
        val apiKey = settings.apiKey.trim()
        if (apiKey.isBlank()) error("Gemini API key is required.")

        val baseSystemPrompt = buildSystemPrompt(
            libraries = libraries,
            candidates = candidates,
            context = context,
            tasteProfile = tasteProfile,
            analysisSummary = "Direct multimodal AUDIO input from microphone — transcribe carefully using the movie/series catalog context!"
        ) + """

AUDIO TRANSCRIPTION & INTENT RULES:
- Listen directly to the user's voice recording (typically Czech, Slovak, or English).
- Fix Czech/Slovak phonetic quirks using the catalog above (e.g. "živý mrtvý" -> "Živí mrtví", English titles like "The Walking Dead", "Peaky Blinders", "Breaking Bad", "Harry Potter").
- Distinguish Movie vs. Series strictly. If the user asks for a series WITHOUT a specific episode number, return action="play_item", mediaType="Series", seasonNumber=null, episodeNumber=null (the app opens the series page instead of starting a random episode).
- If the user asks to "najdi" / "vyhledej" a specific title, return action="search" with clean "searchQuery" and optional "mediaType".
- Never trigger a random item if unsure — return action="search" or "clarify".
- Include a short natural confirmation in "reply" (in ${context.responseLanguage}).
        """.trimIndent()

        val historyText = history.takeLast(4).joinToString("\n") { turn ->
            val role = if (turn.isUser) "User" else "Assistant"
            "$role: ${turn.text}"
        }
        val userText = buildString {
            append("Listen to the attached audio command from the user and return ONLY the JSON decision object.")
            if (historyText.isNotBlank()) {
                append("\n\nRecent conversation:\n")
                append(historyText)
            }
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val body = GeminiGenerateContentRequest(
            systemInstruction = GeminiContent(parts = listOf(GeminiPart(text = baseSystemPrompt))),
            contents = listOf(
                GeminiContent(
                    parts = listOf(
                        GeminiPart(text = userText),
                        GeminiPart(
                            inlineData = GeminiInlineData(
                                mimeType = mimeType,
                                data = Base64.encode(audioBytes)
                            )
                        )
                    )
                )
            ),
            generationConfig = GeminiGenerationConfig(
                temperature = 0.1,
                responseMimeType = "application/json"
            )
        )

        val resp = client.post(url) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        val bodyText = resp.bodyAsText()
        if (!resp.status.isSuccess()) {
            val apiErr = runCatching {
                defaultJson.decodeFromString<GeminiGenerateContentResponse>(bodyText).error?.message
            }.getOrNull()
            error("Gemini HTTP ${resp.status.value}: ${apiErr ?: bodyText.take(200)}")
        }
        val parsed = defaultJson.decodeFromString<GeminiGenerateContentResponse>(bodyText)
        val rawContent = parsed.candidates.firstOrNull()?.content?.parts
            ?.firstOrNull { !it.text.isNullOrBlank() }?.text?.trim().orEmpty()
        if (rawContent.isBlank()) error("Gemini returned an empty response.")
        return parseDecisionJson(rawContent)
    }

    companion object {
        internal val defaultJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
        }

        internal fun parseDecisionJson(raw: String): AiDecisionDto {
            // Strip <think>...</think> or <reasoning>...</reasoning> blocks produced by reasoning models
            val withoutThinking = raw
                .replace(Regex("(?is)<think>.*?</think>"), "")
                .replace(Regex("(?is)<reasoning>.*?</reasoning>"), "")
                .trim()

            // Prefer content inside a ```json ... ``` or ``` ... ``` fence if present
            val fencedMatch = Regex("(?is)```(?:json)?\\s*(\\{.*?\\})\\s*```").find(withoutThinking)
            val candidateText = fencedMatch?.groupValues?.getOrNull(1) ?: withoutThinking

            // Extract balanced JSON object containing "action" or "reply"
            val jsonSnippet = extractBestJsonObject(candidateText) ?: candidateText
            return runCatching { defaultJson.decodeFromString<AiDecisionDto>(jsonSnippet) }
                .getOrElse {
                    AiDecisionDto(
                        action = "recommend",
                        reply = withoutThinking.take(500)
                    )
                }
        }

        private fun extractBestJsonObject(text: String): String? {
            val candidates = mutableListOf<String>()
            var i = 0
            while (i < text.length) {
                if (text[i] == '{') {
                    var depth = 0
                    var inString = false
                    var escaped = false
                    var j = i
                    while (j < text.length) {
                        val ch = text[j]
                        if (inString) {
                            if (escaped) {
                                escaped = false
                            } else if (ch == '\\') {
                                escaped = true
                            } else if (ch == '"') {
                                inString = false
                            }
                        } else {
                            when (ch) {
                                '"' -> inString = true
                                '{' -> depth++
                                '}' -> {
                                    depth--
                                    if (depth == 0) {
                                        candidates.add(text.substring(i, j + 1))
                                        i = j
                                        break
                                    }
                                }
                            }
                        }
                        j++
                    }
                }
                i++
            }
            return candidates.firstOrNull { it.contains("\"action\"") || it.contains("\"recommendations\"") }
                ?: candidates.firstOrNull { it.contains("\"reply\"") }
                ?: candidates.maxByOrNull { it.length }
        }
    }

    private fun buildSystemPrompt(
        libraries: List<EmbyItem>,
        candidates: List<ScoredCatalogItem>,
        context: AiScreenContext,
        tasteProfile: UserTasteProfile,
        analysisSummary: String?
    ): String {
        val libsDesc = libraries.joinToString("\n") { lib ->
            "- id=${lib.id} | name=${lib.name} | type=${lib.collectionType ?: "unknown"}"
        }
        val itemsDesc = candidates.take(60).joinToString("\n") { scored ->
            val item = scored.item
            val year = item.productionYear?.toString() ?: "?"
            val orig = item.originalTitle?.takeIf { it.isNotBlank() && !it.equals(item.name, ignoreCase = true) }
                ?.let { " [$it]" }.orEmpty()
            val runtime = item.runTimeTicks?.let { ticks ->
                val min = ticks / 600_000_000L
                if (min > 0) "${min}m" else null
            } ?: "-"
            val genres = item.genres.take(4).joinToString(",")
            val tags = item.tags.take(4).joinToString(",")
            val rating = item.communityRating?.let { ((it * 10).toInt() / 10.0).toString() } ?: "-"
            val status = buildList {
                if (item.userData?.isFavorite == true) add("FAVORITE")
                add(if (item.userData?.played == true) "watched" else "unwatched")
            }.joinToString(",")
            val directors = item.people.filter { it.type.equals("Director", ignoreCase = true) }
                .take(2).joinToString(",") { it.name }
            val cast = item.people.filter { it.type.equals("Actor", ignoreCase = true) }
                .take(4).joinToString(",") { it.name }
            val tagline = item.taglines.firstOrNull()?.take(80)?.let { " | tagline=$it" }.orEmpty()
            val overview = item.overview?.replace("\n", " ")?.replace(Regex("\\s+"), " ")?.trim()?.take(360).orEmpty()
            val dirPart = if (directors.isNotBlank()) " | dir=[$directors]" else ""
            val tagPart = if (tags.isNotBlank()) " | tags=[$tags]" else ""
            "id=${item.id} | ${item.type} | ${item.name}$orig ($year) | $runtime | rating=$rating | $status | genres=[$genres]$tagPart$dirPart | cast=[$cast]$tagline | plot=$overview"
        }

        val detectedBlock = analysisSummary?.takeIf { it.isNotBlank() }?.let {
            "\nParsed query constraints: $it"
        }.orEmpty()

        return """
You are a smart media assistant inside SferaPlay. You understand natural language (especially Czech, Slovak, English, German, Polish, Spanish, French, Ukrainian, Russian) and world cinema.
Return ONLY one valid JSON object with NO markdown fences and NO extra text outside the JSON.
Always write "reply" and each recommendation "reason" in: ${context.responseLanguage}.

Current app state:
- Screen: ${context.currentScreen}
- Focused item: ${context.focusedItemName ?: "none"} (id=${context.focusedItemId ?: "null"})
- Player active: ${context.isPlayerActive} (${context.playingItemName ?: "-"})

User taste profile (from Emby watch history & favorites):
${tasteProfile.toPromptSummary()}$detectedBlock

Available Emby libraries:
$libsDesc

Top ranked candidates from the user's Emby server:
$itemsDesc

Allowed values of "action":
- "navigate_home", "navigate_back", "open_search", "logout", "refresh"
- "open_settings" (optional "settingsCategory": playback|audio|subtitles|display|screensaver|weather|launcher|remote|ai_voice|server|offline|security|system)
- "open_weather", "open_file_manager", "open_apps", "open_favorites", "open_server_admin", "open_system_controls"
- "open_youtube" (optional "searchQuery" to immediately search inside YouTube)
- "open_library" ("libraryId", optional "sortBy": SortName|DateCreated|PremiereDate|CommunityRating, "onlyFavorites": bool, "onlyUnwatched": bool)
- "filter_library" ("sortBy", "onlyFavorites", "onlyUnwatched")
- "play_item" ("itemId" or clean "searchQuery" WITHOUT words like "film", "filmy", "movie", "serial", "serialy", "series", "kolekce", "collection", "episode"; optional "mediaType": "Movie"|"Series"|"BoxSet"|"Episode", optional "seasonNumber", optional "episodeNumber")
- "open_detail" ("itemId" or clean "searchQuery"; optional "mediaType": "Movie"|"Series"|"BoxSet")
- "mark_watched" ("watched": true/false), "toggle_favorite"
- "player_pause", "player_resume", "player_stop", "player_next"
- "player_seek" ("seekSeconds"), "player_audio" ("langCode"), "player_subtitle" ("langCode")
- "search" ("searchQuery")
- "recommend" -> recommend movies/series matching plot, mood, constraints, similarity, or user taste
- "clarify" -> ask a concise follow-up question

NATURAL LANGUAGE INTENT RULES:
- Treat everyday casual Czech/Slovak/English speech naturally:
  - "pusť film Matrix" -> action="play_item", mediaType="Movie", searchQuery="Matrix"
  - "pusť seriál Peaky Blinders" (NO episode specified!) -> action="play_item", mediaType="Series", searchQuery="Peaky Blinders", seasonNumber=null, episodeNumber=null (the app will OPEN the series page so the user picks an episode, instead of playing a random episode!)
  - "pusť seriál Peaky Blinders 2. série 3. díl" -> action="play_item", mediaType="Series", searchQuery="Peaky Blinders", seasonNumber=2, episodeNumber=3
  - "skoč do nastavení zvuku" -> action="open_settings", settingsCategory="audio"
  - "ukaž počasí" -> action="open_weather"
  - "najdi na youtube recenzi Duny" -> action="open_youtube", searchQuery="recenzi Duny"
- ALWAYS distinguish Movie vs. Series when the user mentions it. Never start a random item if unsure — use "search" or "clarify" instead.
- For vague mood/plot requests ("pusť něco vtipného na večer"), use "recommend".

STRICT RULES for "recommend":
1. Respect ALL user constraints: negations (e.g. "without horror"), year/decade ranges, max/min runtime, movie vs. series, director/actor, and similarity to a named title.
2. Prefer UNWATCHED titles unless the user explicitly asks for favorites, rewatches, or a specific watched title.
3. For follow-up references like "play the second one", "similar to the first", or "something else", use the numbered [Previously recommended items] from conversation history and never repeat rejected titles.
4. Put ONLY truly relevant items from the candidates above into "recommendations" (exact matching "itemId"). NEVER pad with unrelated movies. Order best match first.
5. Keep each "reason" concise (1 short sentence grounded in plot, director, cast, similarity, or user taste).
6. In "suggestedTitles", provide 5 to 10 exact official movie/series titles (include both original English title and local title when helpful) that genuinely fit the request — the app will cross-check them against the full Emby server catalog even if they weren't in the candidate slice above.
7. Output EXACTLY this JSON schema:
{"action":"...","reply":"...","libraryId":null,"sortBy":null,"onlyFavorites":null,"onlyUnwatched":null,"itemId":null,"searchQuery":null,"seekSeconds":null,"langCode":null,"watched":null,"settingsCategory":null,"mediaType":null,"seasonNumber":null,"episodeNumber":null,"suggestedTitles":["..."],"recommendations":[{"itemId":"...","reason":"..."}]}
        """.trimIndent()
    }
}

object LocalCatalogRecommender {

    private val stopWords = setOf(
        // Czech / Slovak conversational fillers
        "chci", "chceme", "chtel", "chtela", "chteli", "bych", "bychom", "videt", "podivat",
        "mrknout", "skouknout", "zkouknout", "nejaky", "nejakou", "nejake", "nejakych", "nejakeho",
        "nejakej", "nejakym", "film", "filmy", "filmu", "filmem", "serial", "serialy", "serialu",
        "epizoda", "epizodu", "kde", "ktery", "ktera", "ktere", "kdyz", "jako", "neco", "prosim",
        "doporuc", "doporucte", "navrhni", "porad", "najdi", "vyhledej", "hledej", "ukaz", "pust",
        "pustit", "pustime", "prehraj", "prehrat", "mam", "mame", "chut", "na", "o", "s", "se",
        "v", "ve", "z", "ze", "do", "pro", "od", "po", "podle", "ale", "nebo", "ani", "tak",
        "ten", "ta", "to", "ty", "toho", "tomu", "tim", "tam", "tady", "jsou", "byl", "byla",
        "bylo", "bude", "budeme", "ma", "maji", "mas", "mate", "dejem", "dej", "obsahem", "obsah",
        "tema", "tematem", "hlavne", "uplne", "moc", "hodne", "dobry", "dobra", "dobre", "dobrym",
        "nejlepsi", "skvely", "skvela", "skvele", "zajimavy", "zajimava", "zajimave", "podobny",
        "podobna", "podobne", "podobneho", "podobnou", "hezky", "hezka", "asi", "treba", "kdy",
        "kdo", "co", "jak", "proc", "atd", "jaky", "jaka", "jake", "nevidel", "nevidela", "nevideli",
        "neshlednut", "nevidene", "nerozkoukan", "nove", "novy", "nova", "noveho", "novejsi",
        "stary", "stara", "stare", "starsi", "klasika", "moderni", "kratky", "kratka", "kratke",
        "kratsi", "dlouhy", "dlouha", "dlouhe", "delsi", "top", "kvalitni", "behem", "nekdo",
        "nikdo", "nekde", "nekdy", "nekam", "hraje", "hraji", "hrat", "hral", "hrala", "hrali",
        "dela", "delat", "stane", "stalo", "vecer", "dnes", "dneska", "zitra", "ted", "momentalne",
        "trochu", "spis", "spise", "radsi", "radeji", "mozna", "jeste", "uz", "jen", "jenom",
        "fakt", "opravdu", "super", "bezva", "pohodovy", "pohodova", "pohodove", "oddechovy",
        "oddechova", "odpocinkovy", "vecerni", "serveru", "knihovne", "knihovny", "seznamu",
        "manzelkou", "pritelkyni", "pritelem", "partnerem", "partnerkou", "kamarady", "kamaradem",
        "kamaradkou", "lidmi", "nuda", "nudim", "tip", "tipy", "vyber", "vybrat", "zvolit", "zvol",
        "rozhodne", "urcite", "ciste", "pripadne", "nejradsi", "nejradeji", "velmi", "hrozne",
        "strasne", "stylu", "let", "leta", "roce", "roku", "rok", "roky", "minut", "minuty",
        "minuta", "hodin", "hodiny", "hodina", "nad", "pres", "pod", "mezi", "bez", "mimo",
        "krome", "nechci", "ne", "neni", "jsi", "mi", "me", "nam", "nas", "ti", "te",
        "si", "som", "alebo", "chcem", "pozerat", "nieco", "aky", "aka", "ake", "rezisera", "reziser",
        "rezie", "herce", "herec", "herecka", "natocil", "natoceny", "vznikl", "vznikla", "vydany",
        "vydan", "prekvap", "vlastne", "zase", "znovu", "jinak", "jine", "jiny", "jinou",
        "vsechno", "vsechny", "někoho", "nekoho",
        // English fillers
        "the", "and", "for", "with", "about", "movie", "movies", "films", "show", "shows",
        "series", "watch", "want", "recommend", "suggest", "find", "good", "best", "great",
        "something", "like", "similar", "tonight", "today", "please", "some", "from", "that",
        "where", "who", "have", "has", "without", "not", "directed", "starring", "short", "long",
        "new", "newer", "old", "older", "classic", "modern", "unwatched", "seen", "year", "years",
        "minutes", "min", "hour", "hours", "over", "under", "after", "before", "between", "into",
        "surprise", "else", "another", "more", "what", "should", "could", "would", "can", "you"
    )

    // Bilingual (CZ/SK/EN + common synonyms) vocabulary thesaurus (zero movie/series names).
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
                "det", "dite", "chlapc", "chlapec", "kluk", "mladez", "sirotek", "sirot",
                "osirel", "dospivaj", "teenager", "sourozen", "dvojcat", "zak", "spoluzak",
                "kids", "child", "children", "boy", "girl", "teen"
            ),
            relatedStems = setOf("mlad", "divk", "holk", "skol", "student", "ucen", "trid", "rodin", "family"),
            genres = setOf("rodinny", "detsky", "family")
        ),
        LexicalGroup(
            coreStems = setOf(
                "kouzelnik", "kouzelnick", "carodej", "carodejk", "carodejnic",
                "mag", "zaklinac", "druid", "wizard", "witch", "sorcer"
            ),
            relatedStems = setOf(
                "kouzl", "kouzel", "kouzeln", "magi", "magick",
                "car", "lektvar", "hulk", "kletb", "magic", "spell"
            ),
            genres = setOf("fantasy", "pohadka")
        ),
        LexicalGroup(
            coreStems = setOf(
                "pohadk", "drak", "princezn", "princ", "kral", "kralovstv", "cert", "vodnik", "trpasl",
                "fairytal", "dragon", "princess", "kingdom"
            ),
            genres = setOf("pohadka", "rodinny", "fantasy", "animovany", "animation", "family")
        ),
        LexicalGroup(
            coreStems = setOf(
                "vesmir", "kosm", "planet", "raket", "hvezd", "mimozem", "galax",
                "astronaut", "kosmonaut", "scifi", "space", "alien", "mars", "orbit", "starship"
            ),
            genres = setOf("sci-fi", "scifi", "science fiction")
        ),
        LexicalGroup(
            coreStems = setOf(
                "cas", "cestov", "cestuj", "minulost", "budoucnost", "smyck",
                "time", "loop", "future", "past", "temporal"
            ),
            genres = setOf("sci-fi", "scifi", "science fiction")
        ),
        LexicalGroup(
            coreStems = setOf(
                "robot", "android", "kyber", "kyborg", "umel", "inteligenc", "hacker",
                "pocitac", "stroj", "cyber", "cyberpunk", "ai", "dystop", "matrix"
            ),
            genres = setOf("sci-fi", "scifi", "science fiction")
        ),
        LexicalGroup(
            coreStems = setOf(
                "vtip", "srand", "komed", "humor", "smich", "legrac", "zabavn",
                "comedy", "funny", "parod", "sitcom", "satir", "комед"
            ),
            genres = setOf("komedie", "comedy")
        ),
        LexicalGroup(
            coreStems = setOf(
                "strach", "desiv", "strasid", "horor", "horror", "duch", "monstr", "upir",
                "zomb", "demon", "proklet", "kletb", "slasher", "vampir", "ghost", "haunt",
                "scary", "creepy", "жахи", "ужас"
            ),
            genres = setOf("horor", "horror", "mysteriozni", "mystery")
        ),
        LexicalGroup(
            coreStems = setOf(
                "akcn", "action", "boj", "prestrel", "honick", "agent", "spion", "vybuch",
                "zbran", "mise", "pomst", "zabijak", "assassin", "spy", "explosion", "fight",
                "martial", "kung", "екшн", "боевик"
            ),
            genres = setOf("akcni", "action", "thriller")
        ),
        LexicalGroup(
            coreStems = setOf(
                "detektiv", "vrazd", "vrah", "vysetrov", "krimi", "crime", "zlocin", "polic",
                "zlodej", "lupic", "loupez", "mafie", "gangster", "heist", "murder", "killer",
                "noir", "podvod", "kradez", "kartel", "drogy", "soud", "lawyer", "pravn", "кримин"
            ),
            genres = setOf("krimi", "crime", "mysteriozni", "mystery", "thriller")
        ),
        LexicalGroup(
            coreStems = setOf(
                "napinav", "napet", "thriller", "psycholog", "tajemstv", "zmiz",
                "myster", "suspense", "konspirac", "paranoi", "twist", "zvrat", "zahad", "трилер", "триллер"
            ),
            genres = setOf("thriller", "mysteriozni", "mystery")
        ),
        LexicalGroup(
            coreStems = setOf(
                "drama", "dramat", "emoce", "emocn", "doj", "smutn", "rodinn", "osud",
                "traged", "tragic", "psychodram", "драм"
            ),
            genres = setOf("drama")
        ),
        LexicalGroup(
            coreStems = setOf(
                "lask", "romant", "zamilov", "vztah", "svatb", "srdc", "romance", "romantic",
                "love", "couple", "dating", "romcom", "мелодрам"
            ),
            genres = setOf("romanticky", "romance")
        ),
        LexicalGroup(
            coreStems = setOf(
                "valk", "valec", "vojak", "vojen", "bitv", "armad", "front", "nacist", "ponork",
                "war", "soldier", "army", "battle", "submarine", "military", "wwii", "ww2", "vietnam",
                "trench", "війн", "войн"
            ),
            genres = setOf("valecny", "war", "historicky", "history")
        ),
        LexicalGroup(
            coreStems = setOf(
                "histor", "stredovek", "antick", "rimsk", "viking", "samuraj", "rytir",
                "monarch", "dynast", "revoluc", "epic", "medieval", "knight", "samurai", "empire"
            ),
            genres = setOf("historicky", "history", "drama")
        ),
        LexicalGroup(
            coreStems = setOf(
                "western", "kovboj", "pistolnik", "divok", "zapad", "cowboy", "outlaw", "sheriff", "serif", "saloon"
            ),
            genres = setOf("western")
        ),
        LexicalGroup(
            coreStems = setOf(
                "postapo", "apokalyps", "katastrof", "prezit", "trosecn", "virus", "nakaz", "ostrov",
                "survival", "apocalyp", "disaster", "pandemic", "epidemi", "island", "bunker"
            ),
            genres = setOf("katastroficky", "dobrodruzny", "adventure", "sci-fi", "scifi")
        ),
        LexicalGroup(
            coreStems = setOf(
                "superhrdin", "superschop", "komiks", "hrdin", "schopnost", "superhero", "comic", "mutant"
            ),
            genres = setOf("akcni", "action", "dobrodruzny", "adventure", "sci-fi", "scifi")
        ),
        LexicalGroup(
            coreStems = setOf(
                "pirat", "korab", "poklad", "more", "namorn", "kapitan", "lod",
                "pirate", "treasure", "ship", "sailor", "expedic", "dobrodruz", "adventure", "jungl", "dzungl"
            ),
            genres = setOf("dobrodruzny", "adventure")
        ),
        LexicalGroup(
            coreStems = setOf("dinosaur", "pravek", "jursk", "jurassic", "prehistoric"),
            genres = setOf("dobrodruzny", "adventure", "sci-fi", "scifi")
        ),
        LexicalGroup(
            coreStems = setOf("animov", "kreslen", "anime", "animation", "animated", "cartoon", "pixar", "disney", "анімац", "анимац"),
            genres = setOf("animovany", "animation", "anime", "rodinny", "family")
        ),
        LexicalGroup(
            coreStems = setOf(
                "dokument", "prirod", "zvir", "ved", "ocean", "documentary", "nature",
                "wildlife", "science", "biography", "biograf", "zivotopis", "skutecn", "true story"
            ),
            genres = setOf("dokumentarni", "documentary", "zivotopisny", "biography")
        ),
        LexicalGroup(
            coreStems = setOf("hudebn", "muzikal", "kapel", "koncert", "zpevak", "rock", "jazz", "music", "musical", "band", "singer"),
            genres = setOf("hudebni", "music", "musical", "muzikal")
        ),
        LexicalGroup(
            coreStems = setOf("sport", "fotbal", "hokej", "box", "zapas", "trener", "olymp", "zavod", "racing", "formula", "soccer", "boxing"),
            genres = setOf("sportovni", "sport")
        ),
        LexicalGroup(
            coreStems = setOf("fantas", "elf", "stredozem", "monstr", "mytolog", "myth", "fantasy", "magical", "фентез", "фэнтез"),
            genres = setOf("fantasy", "dobrodruzny", "adventure")
        ),
        LexicalGroup(
            coreStems = setOf("scifi", "sci", "fantast", "фантаст"),
            genres = setOf("sci-fi", "scifi", "science fiction")
        )
    )

    private val czechSuffixes = listOf(
        "icich", "icim", "ovani", "ovate", "ujeme", "ujete", "ovali", "ovala", "ovalo",
        "nych", "nemu", "neho", "skou", "skych", "skym", "skymi",
        "ich", "imi", "eho", "emu", "ych", "ymi", "ovi", "ove", "ova", "ovo", "ovou",
        "ovat", "uje", "uji", "ice", "ici", "ika", "iku", "iky", "ikem",
        "sky", "ska", "ske", "sti", "nou", "ach", "ech", "ami", "emi",
        "ni", "ny", "na", "ne", "ek", "ik", "ka", "ku", "ky",
        "em", "am", "um", "ou", "mi", "ov", "at", "et", "it", "ot", "ut",
        "ing", "ers", "ies", "ed", "es", "ly",
        "a", "e", "i", "o", "u", "y"
    )

    private val metaAudienceNextPrefixes = listOf(
        "serial", "knih", "kniz", "ctenar", "divak", "publik", "posluch", "fanousk", "milovnik"
    )

    private val negationCues = setOf("bez", "nechci", "ne", "mimo", "krome", "without", "not", "no", "exclude")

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
        val concepts: List<QueryConcept>,
        val excludedStems: Set<String> = emptySet(),
        val excludedGenres: Set<String> = emptySet(),
        val yearFrom: Int? = null,
        val yearTo: Int? = null,
        val exactYear: Int? = null,
        val maxRuntimeMin: Int? = null,
        val minRuntimeMin: Int? = null,
        val preferRecent: Boolean = false,
        val preferClassic: Boolean = false,
        val wantsMovieOnly: Boolean = false,
        val wantsSeriesOnly: Boolean = false,
        val wantsUnwatched: Boolean = false,
        val wantsFavoritesOnly: Boolean = false,
        val wantsBest: Boolean = false,
        val wantsFamilyFriendly: Boolean = false,
        val similarToQuery: String? = null,
        val isOpenEndedRecommendation: Boolean = false
    ) {
        val conceptCount: Int get() = concepts.size
        val webKeywords: List<String> get() = contentTokens

        fun toConstraintSummary(): String? {
            val parts = buildList {
                if (similarToQuery != null) add("similarTo=\"$similarToQuery\"")
                if (wantsMovieOnly) add("type=Movie")
                if (wantsSeriesOnly) add("type=Series")
                if (exactYear != null) add("year=$exactYear")
                else if (yearFrom != null || yearTo != null) add("years=${yearFrom ?: ""}..${yearTo ?: ""}")
                if (maxRuntimeMin != null) add("maxRuntime=${maxRuntimeMin}m")
                if (minRuntimeMin != null) add("minRuntime=${minRuntimeMin}m")
                if (preferRecent) add("preferRecent=true")
                if (preferClassic) add("preferClassic=true")
                if (wantsUnwatched) add("preferUnwatched=true")
                if (wantsFavoritesOnly) add("onlyFavorites=true")
                if (wantsFamilyFriendly) add("familyFriendly=true")
                if (excludedGenres.isNotEmpty()) add("excludeGenres=[${excludedGenres.joinToString(",")}]")
                if (excludedStems.isNotEmpty()) add("excludeTerms=[${excludedStems.take(5).joinToString(",")}]")
                if (isOpenEndedRecommendation) add("mode=taste_prediction")
            }
            return parts.takeIf { it.isNotEmpty() }?.joinToString("; ")
        }
    }

    fun analyzeQuery(query: String): QueryAnalysis {
        val norm = VoiceCommandProcessor.normalizeCzech(query)
        val allTokens = norm.split(" ").filter { it.isNotBlank() }

        // 1. Extract "similar to X" target (e.g. "něco podobného jako Matrix", "similar to Inception")
        val similarToQuery = extractSimilarToTarget(norm)

        // 2. Parse temporal filters
        var yearFrom: Int? = null
        var yearTo: Int? = null
        var exactYear: Int? = null
        val consumedIndices = HashSet<Int>()

        val decadePatterns = listOf(
            Regex("""\b(?:z\s+)?(?:90|devadesat)\w*(?:\s+let|\s+leta|\s+s)?\b""") to (1990 to 1999),
            Regex("""\b(?:z\s+)?(?:80|osmdesat)\w*(?:\s+let|\s+leta|\s+s)?\b""") to (1980 to 1989),
            Regex("""\b(?:z\s+)?(?:70|sedmdesat)\w*(?:\s+let|\s+leta|\s+s)?\b""") to (1970 to 1979),
            Regex("""\b(?:z\s+)?(?:60|sedesat)\w*(?:\s+let|\s+leta|\s+s)?\b""") to (1960 to 1969),
            Regex("""\b(?:z\s+)?(?:50|padesat)\w*(?:\s+let|\s+leta|\s+s)?\b""") to (1950 to 1959),
            Regex("""\b(?:90s|1990s)\b""") to (1990 to 1999),
            Regex("""\b(?:80s|1980s)\b""") to (1980 to 1989),
            Regex("""\b(?:70s|1970s)\b""") to (1970 to 1979),
            Regex("""\b(?:00s|2000s)\b""") to (2000 to 2009),
            Regex("""\b(?:10s|2010s)\b""") to (2010 to 2019),
            Regex("""\b(?:20s|2020s)\b""") to (2020 to 2029)
        )
        for ((rx, range) in decadePatterns) {
            if (rx.containsMatchIn(norm)) {
                yearFrom = range.first
                yearTo = range.second
                break
            }
        }
        Regex("""\b(?:po roce|od roku|od|novejsi nez|after|since|from)\s+((?:19|20)\d{2})\b""")
            .find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { yearFrom = it }
        Regex("""\b(?:pred rokem|do roku|starsi nez|before|until|up to)\s+((?:19|20)\d{2})\b""")
            .find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { yearTo = it }
        if (yearFrom == null && yearTo == null) {
            Regex("""\b((?:19|20)\d{2})\b""").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                exactYear = it
            }
        }

        // 3. Parse runtime filters
        var maxRuntimeMin: Int? = null
        var minRuntimeMin: Int? = null
        Regex("""\b(?:do|pod|max|under|below|less than)\s+(\d{1,3})\s*(?:min|minut\w*|m)\b""")
            .find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { maxRuntimeMin = it }
        Regex("""\b(?:nad|pres|min|over|above|more than)\s+(\d{1,3})\s*(?:min|minut\w*|m)\b""")
            .find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { minRuntimeMin = it }
        Regex("""\b(?:do|pod|max|under)\s+(\d)\s*(?:hod|hodin\w*|h)\b""")
            .find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { maxRuntimeMin = it * 60 }
        Regex("""\b(?:nad|pres|min|over)\s+(\d)\s*(?:hod|hodin\w*|h)\b""")
            .find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { minRuntimeMin = it * 60 }
        if (maxRuntimeMin == null && listOf("kratky", "kratka", "kratke", "kratsi", "short ").any { norm.contains(it) }) {
            maxRuntimeMin = 100
        }
        if (minRuntimeMin == null && listOf("dlouhy", "dlouha", "dlouhe", "epos", "delsi").any { norm.contains(it) }) {
            minRuntimeMin = 125
        }

        // 4. Parse negations (e.g. "bez hororu", "ne komedie", "without horror")
        val excludedStems = LinkedHashSet<String>()
        val excludedGenres = LinkedHashSet<String>()
        var idx = 0
        while (idx < allTokens.size) {
            val tok = allTokens[idx]
            if (tok in negationCues && idx + 1 < allTokens.size) {
                var j = idx + 1
                var consumed = 0
                while (j < allTokens.size && consumed < 2) {
                    val next = allTokens[j]
                    if (next.length >= 2 && next !in setOf("film", "filmu", "serial", "serialu", "movie", "movies", "a", "i", "nebo", "and", "or")) {
                        val nextStem = stemAlreadyNormalized(next)
                        excludedStems.add(next)
                        excludedStems.add(nextStem)
                        lexicalGroups.forEach { g ->
                            if (g.allStems.any { stemMatchesWord(it, next, nextStem) || stemMatchesWord(it, nextStem, nextStem) }) {
                                excludedGenres.addAll(g.genres)
                                excludedStems.addAll(g.coreStems)
                            }
                        }
                        consumedIndices.add(j)
                        consumed++
                    }
                    if (j + 1 < allTokens.size && allTokens[j + 1] in setOf("a", "i", "nebo", "ani", "and", "or")) {
                        j += 2
                        continue
                    }
                    break
                }
                consumedIndices.add(idx)
            }
            idx++
        }

        // 5. High-level intent flags
        val wantsMovieOnly = (norm.contains("film") || norm.contains("movie")) &&
            !norm.contains("serial") && !norm.contains("series") && !norm.contains("show")
        val wantsSeriesOnly = (norm.contains("serial") || norm.contains("series") || norm.contains("tv show")) &&
            !norm.contains("film") && !norm.contains("movie")
        val isRecommendTone = listOf(
            "doporuc", "navrhni", "porad", "co si", "co bych", "prekvap", "chut na",
            "recommend", "suggest", "surprise", "tonight", "vecer"
        ).any { norm.contains(it) }
        val wantsUnwatched = isRecommendTone || listOf(
            "nevidel", "neshlednut", "nevidene", "nerozkoukan", "unwatched", "not seen"
        ).any { norm.contains(it) }
        val wantsFavoritesOnly = listOf("obliben", "favorite", "favourite", "znovu", "rewatch").any { norm.contains(it) }
        val wantsBest = listOf("nejlepsi", "top", "kvalitni", "dobre hodnocen", "best", "highest rated").any { norm.contains(it) }
        val preferRecent = listOf("novy", "nova", "nove", "novejsi", "moderni", "recent", "newer", "nejnovejsi").any {
            allTokens.contains(it)
        }
        val preferClassic = listOf("stary", "stara", "stare", "starsi", "klasika", "klasicky", "retro", "classic", "older").any {
            allTokens.contains(it)
        }
        val wantsFamilyFriendly = listOf("s rodinou", "pro rodinu", "rodinny", "pro deti", "s detmi", "family friendly", "with kids").any {
            norm.contains(it)
        }

        // If "s rodinou" was said as context, exclude the generic token "rodinou" from mandatory plot concept
        if (norm.contains("s rodinou") || norm.contains("pro rodinu")) {
            allTokens.forEachIndexed { i, t ->
                if (t == "rodinou" || t == "rodinu") consumedIndices.add(i)
            }
        }

        // 6. Build positive semantic concepts (excluding negations, years, numbers, stop words)
        val rawTokens = if (similarToQuery != null) {
            // Keep non-seed tokens if user combined "něco podobného jako Matrix ale vtipnější"
            val simNorm = VoiceCommandProcessor.normalizeCzech(similarToQuery)
            val simTokenSet = simNorm.split(" ").filter { it.isNotBlank() }.toSet()
            allTokens.filterIndexed { i, t ->
                i !in consumedIndices && t.length >= 3 && t !in stopWords && t !in simTokenSet && !isPureYearOrDecade(t)
            }.distinct()
        } else {
            allTokens.filterIndexed { i, t ->
                i !in consumedIndices && t.length >= 3 && t !in stopWords && !isPureYearOrDecade(t)
            }.distinct()
        }

        val concepts = mutableListOf<QueryConcept>()
        val usedGroupIndices = HashSet<Int>()

        for (token in rawTokens) {
            val stem = stemAlreadyNormalized(token)
            val matchedGroupIndices = lexicalGroups.indices.filter { gIdx ->
                val group = lexicalGroups[gIdx]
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

                for (gIdx in targetIndices) {
                    val group = lexicalGroups[gIdx]
                    val hitCore = group.coreStems.any { gStem ->
                        stemMatchesWord(gStem, token, stem) || stemMatchesWord(gStem, stem, stem)
                    }
                    if (hitCore || group.relatedStems.isEmpty()) {
                        coreStems.addAll(group.coreStems)
                        relatedStems.addAll(group.relatedStems)
                    } else {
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
                val single = LinkedHashSet<String>().apply {
                    add(token)
                    add(stem)
                    val personStem = stemPersonName(token)
                    if (personStem.length >= 3) add(personStem)
                }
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

        val isOpenEnded = concepts.isEmpty() && similarToQuery == null &&
            (isRecommendTone || wantsFamilyFriendly || yearFrom != null || yearTo != null ||
                maxRuntimeMin != null || minRuntimeMin != null || preferRecent || preferClassic ||
                wantsBest || wantsFavoritesOnly || excludedGenres.isNotEmpty() || wantsMovieOnly || wantsSeriesOnly)

        return QueryAnalysis(
            contentTokens = rawTokens,
            concepts = concepts,
            excludedStems = excludedStems,
            excludedGenres = excludedGenres,
            yearFrom = yearFrom,
            yearTo = yearTo,
            exactYear = exactYear,
            maxRuntimeMin = maxRuntimeMin,
            minRuntimeMin = minRuntimeMin,
            preferRecent = preferRecent,
            preferClassic = preferClassic,
            wantsMovieOnly = wantsMovieOnly,
            wantsSeriesOnly = wantsSeriesOnly,
            wantsUnwatched = wantsUnwatched && !wantsFavoritesOnly,
            wantsFavoritesOnly = wantsFavoritesOnly,
            wantsBest = wantsBest,
            wantsFamilyFriendly = wantsFamilyFriendly,
            similarToQuery = similarToQuery,
            isOpenEndedRecommendation = isOpenEnded
        )
    }

    private fun extractSimilarToTarget(norm: String): String? {
        val patterns = listOf(
            Regex("""(?:podobneho|podobny|podobna|podobne|similar)\s+(?:jako je|jako|to)\s+(.+)"""),
            Regex("""(?:ve stylu|v stylu|in the style of)\s+(.+)"""),
            Regex("""(?:something like|film jako|serial jako|neco jako|jako je)\s+(.+)""")
        )
        for (rx in patterns) {
            val raw = rx.find(norm)?.groupValues?.getOrNull(1)?.trim() ?: continue
            // Stop at modifier clauses ("...ale kratší", "...bez hororu", "...s novějším rokem")
            val trimmed = raw
                .split(Regex("""\s+(?:ale|jen|bez|ne|s |without|but|only)\b"""))
                .firstOrNull()
                ?.trim()
                ?.replace(Regex("""\b(?:film|movie|serial|series)\b"""), "")
                ?.replace(Regex("""\s+"""), " ")
                ?.trim()
            if (!trimmed.isNullOrBlank() && trimmed.length >= 2 &&
                !trimmed.startsWith("by ") && !trimmed.startsWith("napr") && !trimmed.startsWith("treba")
            ) {
                return trimmed
            }
        }
        return null
    }

    private fun isPureYearOrDecade(token: String): Boolean {
        if (token.matches(Regex("""(?:19|20)\d{2}"""))) return true
        if (token.matches(Regex("""\d{2}s|\d{4}s"""))) return true
        if (token.matches(Regex("""\d+"""))) return true
        return token in setOf("devadesatky", "devadesatek", "devadesatych", "osmdesatky", "osmdesatek", "osmdesatych", "sedmdesatky", "sedmdesatych")
    }

    fun extractSearchKeywords(query: String): List<String> =
        analyzeQuery(query).webKeywords

    fun findSeedItems(similarToQuery: String?, catalog: List<EmbyItem>): List<EmbyItem> {
        if (similarToQuery.isNullOrBlank()) return emptyList()
        val normTarget = VoiceCommandProcessor.normalizeCzech(similarToQuery)
        if (normTarget.length < 2) return emptyList()

        return catalog
            .asSequence()
            .filter { it.type in setOf("Movie", "Series") }
            .distinctBy { it.id }
            .mapNotNull { item ->
                val score = titleMatchStrength(item, normTarget)
                if (score > 0) item to score else null
            }
            .sortedWith(compareByDescending<Pair<EmbyItem, Int>> { it.second }.thenByDescending { it.first.communityRating ?: 0f })
            .take(2)
            .map { it.first }
            .toList()
    }

    /**
     * Word-boundary-safe title matcher so short titles like "It", "Up", "Her", "Us"
     * never accidentally match inside longer unrelated titles ("Limitless", "Gravity").
     */
    fun matchesSuggestedTitle(item: EmbyItem, suggestedTitle: String): Boolean {
        val normSug = VoiceCommandProcessor.normalizeCzech(suggestedTitle)
        return titleMatchStrength(item, normSug) >= 60
    }

    private fun titleMatchStrength(item: EmbyItem, normTarget: String): Int {
        if (normTarget.length < 2) return 0
        val nName = VoiceCommandProcessor.normalizeCzech(item.name)
        val nOrig = VoiceCommandProcessor.normalizeCzech(item.originalTitle.orEmpty())

        if (nName == normTarget || (nOrig.isNotBlank() && nOrig == normTarget)) return 100

        // Short titles (<= 4 chars like "It", "Up", "Her", "Us") require exact equality
        if (normTarget.length <= 4 && !normTarget.contains(" ")) return 0

        val targetPadded = " $normTarget "
        if (" $nName ".contains(targetPadded) || (nOrig.isNotBlank() && " $nOrig ".contains(targetPadded))) {
            return 85
        }
        val namePadded = " $nName "
        if (nName.length >= 5 && targetPadded.contains(namePadded)) return 75
        if (nOrig.length >= 5 && targetPadded.contains(" $nOrig ")) return 75

        val targetTokens = normTarget.split(" ").filter { it.length >= 2 && it !in setOf("the", "and", "der", "die", "das") }.toSet()
        if (targetTokens.size >= 2) {
            val nameTokens = (nName.split(" ") + nOrig.split(" ")).filter { it.length >= 2 }.toSet()
            val hits = targetTokens.intersect(nameTokens).size
            val ratio = hits.toDouble() / targetTokens.size.toDouble()
            if (ratio >= 0.85) return 70
            if (hits >= 2 && ratio >= 0.66) return 60
        }
        return 0
    }

    private fun stemPersonName(w: String): String {
        if (w.length <= 4) return w
        return when {
            w.endsWith("eho") && w.length > 6 -> w.dropLast(3)
            w.endsWith("ovi") && w.length > 6 -> w.dropLast(3)
            w.endsWith("em") && w.length > 5 -> w.dropLast(2)
            w.endsWith("a") -> w.dropLast(1)
            w.endsWith("u") -> w.dropLast(1)
            w.endsWith("y") -> w.dropLast(1)
            else -> w
        }
    }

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
            .split(" ")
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
        if (matchedStem in setOf("det", "dite", "mlad", "mladez")) {
            if (prev1 in setOf("pro", "urcen", "urcena", "urceno", "urceny")) return true
            if (next1 != null && metaAudienceNextPrefixes.any { next1.startsWith(it) }) return true
        }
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
            val normW = VoiceCommandProcessor.normalizeCzech(w).replace(" ", "")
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

    private fun buildDocumentFrequency(items: List<EmbyItem>, analysis: QueryAnalysis): Map<String, Double> {
        if (items.isEmpty() || analysis.concepts.isEmpty()) return emptyMap()
        val n = items.size.toDouble()
        val df = HashMap<String, Int>()
        for (item in items) {
            if (item.overview.isNullOrBlank() && item.tags.isEmpty()) continue
            val text = VoiceCommandProcessor.normalizeCzech("${item.name} ${item.overview.orEmpty()} ${item.tags.joinToString(" ")}")
            val tokenSet = text.split(" ").filter { it.length >= 3 }.map { stemAlreadyNormalized(it) }.toHashSet()
            for (c in analysis.concepts) {
                if (c.coreStems.any { it in tokenSet }) {
                    df[c.originalToken] = (df[c.originalToken] ?: 0) + 1
                }
            }
        }
        return analysis.concepts.associate { c ->
            val count = df[c.originalToken] ?: 0
            // Smooth IDF factor in [0.75, 1.65] so rare words like "šachy"/"ponorka" outweigh generic words
            val idf = (0.75 + ln((n + 1.0) / (count + 1.0)) * 0.22).coerceIn(0.75, 1.65)
            c.originalToken to idf
        }
    }

    private fun computeItemSimilarity(
        seed: EmbyItem,
        candidate: EmbyItem,
        seedKeywords: Set<String>
    ): Pair<Int, String?> {
        var score = 0
        val reasons = mutableListOf<String>()

        val seedGenres = seed.genres.map { VoiceCommandProcessor.normalizeCzech(it) }.toSet()
        val candGenres = candidate.genres.map { VoiceCommandProcessor.normalizeCzech(it) }.toSet()
        val sharedGenres = seedGenres.intersect(candGenres)
        if (sharedGenres.isNotEmpty()) {
            score += sharedGenres.size * 22
            if (seedGenres.size >= 2 && sharedGenres.size >= 2) score += 18
            reasons.add(candidate.genres.filter { VoiceCommandProcessor.normalizeCzech(it) in sharedGenres }.take(2).joinToString(", "))
        }

        val rt = VoiceAiRuntimeText.current
        val seedDirs = seed.people.filter { it.type.equals("Director", ignoreCase = true) }
            .map { VoiceCommandProcessor.normalizeCzech(it.name) }.toSet()
        val sharedDir = candidate.people.firstOrNull {
            it.type.equals("Director", ignoreCase = true) && VoiceCommandProcessor.normalizeCzech(it.name) in seedDirs
        }
        if (sharedDir != null) {
            score += 48
            reasons.add(rt.reasonDirector(sharedDir.name))
        }

        val seedActors = seed.people.filter { it.type.equals("Actor", ignoreCase = true) }
            .take(6).map { VoiceCommandProcessor.normalizeCzech(it.name) }.toSet()
        val sharedActors = candidate.people.filter {
            it.type.equals("Actor", ignoreCase = true) && VoiceCommandProcessor.normalizeCzech(it.name) in seedActors
        }.take(2)
        if (sharedActors.isNotEmpty()) {
            score += sharedActors.size * 18
            reasons.add(rt.reasonCast(sharedActors.joinToString(", ") { it.name }))
        }

        val seedTags = seed.tags.map { VoiceCommandProcessor.normalizeCzech(it) }.toSet()
        val candTags = candidate.tags.map { VoiceCommandProcessor.normalizeCzech(it) }.toSet()
        val sharedTags = seedTags.intersect(candTags)
        if (sharedTags.isNotEmpty()) score += sharedTags.size * 12

        if (seedKeywords.isNotEmpty()) {
            val candKeywords = tokenizeNormalized("${candidate.overview.orEmpty()} ${candidate.taglines.joinToString(" ")}")
                .map { it.stem }
                .filter { it.length >= 4 && it !in stopWords }
                .toSet()
            val overlap = seedKeywords.intersect(candKeywords).size
            if (overlap >= 2) score += (overlap.coerceAtMost(8)) * 9
        }

        if (seed.productionYear != null && candidate.productionYear != null) {
            val diff = abs(seed.productionYear - candidate.productionYear)
            if (diff <= 5) score += 10 else if (diff <= 10) score += 5
        }
        if (seed.type == candidate.type) score += 8

        val reason = if (reasons.isNotEmpty()) rt.reasonSimilarTo(seed.name, reasons.joinToString(" • ")) else null
        return score to reason
    }

    fun scoreCatalog(
        query: String,
        items: List<EmbyItem>,
        webCandidates: List<WebMovieCandidate> = emptyList(),
        maxResults: Int = 75,
        tasteProfile: UserTasteProfile = UserTasteProfile.EMPTY,
        similarSeedItems: List<EmbyItem> = emptyList(),
        embySimilarIds: Set<String> = emptySet()
    ): List<ScoredCatalogItem> {
        val rt = VoiceAiRuntimeText.current
        val normQuery = VoiceCommandProcessor.normalizeCzech(query)
        val analysis = analyzeQuery(query)
        val effectiveSeeds = similarSeedItems.ifEmpty { findSeedItems(analysis.similarToQuery, items) }
        val seedIds = effectiveSeeds.map { it.id }.toSet()
        val seedOverviewKeywords = effectiveSeeds.flatMap { seed ->
            tokenizeNormalized("${seed.overview.orEmpty()} ${seed.taglines.joinToString(" ")} ${seed.tags.joinToString(" ")}")
                .map { it.stem }
                .filter { it.length >= 4 && it !in stopWords }
        }.toSet()

        val idfWeights = buildDocumentFrequency(items, analysis)

        val webTitleMap = LinkedHashMap<String, WebMovieCandidate>()
        webCandidates.forEach { cand ->
            val normTitle = VoiceCommandProcessor.normalizeCzech(cand.title)
            if (normTitle.length >= 2 && !webTitleMap.containsKey(normTitle)) {
                webTitleMap[normTitle] = cand
            }
        }

        val hasFamilyYouthConcept = analysis.wantsFamilyFriendly || analysis.concepts.any { c ->
            c.coreStems.any { it in setOf("det", "dite", "pohadk", "animov") }
        }
        val wantsHorror = analysis.concepts.any { c ->
            c.coreStems.any { it in setOf("horor", "horror", "strach", "desiv", "strasid") }
        }

        val scored = items
            .asSequence()
            .filter { it.type in setOf("Movie", "Series", "BoxSet") }
            .distinctBy { it.id }
            .filter { it.id !in seedIds }
            .map { item ->
                val nName = VoiceCommandProcessor.normalizeCzech(item.name)
                val nOrig = VoiceCommandProcessor.normalizeCzech(item.originalTitle.orEmpty())
                val runtimeMin = item.runTimeTicks?.let { (it / 600_000_000L).toInt() }?.takeIf { it > 0 }

                val nameTokens = tokenizeNormalized(item.name) + tokenizeNormalized(item.originalTitle.orEmpty())
                val overviewTokens = tokenizeNormalized(item.overview.orEmpty()) +
                    item.taglines.flatMap { tokenizeNormalized(it) }
                val tagTokens = item.tags.flatMap { tokenizeNormalized(it) }
                val peopleTokens = item.people.flatMap { p -> tokenizeNormalized(p.name) }
                val nGenres = item.genres.map { VoiceCommandProcessor.normalizeCzech(it) }

                var score = 0
                val reasons = mutableListOf<String>()
                var hasPersonReason = false
                var conceptHits = 0
                var coreConceptHits = 0
                var genreOnlyConceptHits = 0
                var firstMatchedOverviewWord: String? = null
                var preferredCoreOverviewWord: String? = null
                val matchedPlotWords = LinkedHashSet<String>()
                var excludedViolation = false

                // 0. Hard-penalize negated genres/terms
                if (analysis.excludedGenres.isNotEmpty() &&
                    analysis.excludedGenres.any { eg -> nGenres.any { it.contains(eg) } }
                ) {
                    excludedViolation = true
                    score -= 180
                }
                if (!excludedViolation && analysis.excludedStems.isNotEmpty()) {
                    val hasExcludedPlot = findMatchedWordInText(analysis.excludedStems, nameTokens) != null ||
                        findMatchedWordInText(analysis.excludedStems, overviewTokens) != null
                    if (hasExcludedPlot) {
                        excludedViolation = true
                        score -= 90
                    }
                }

                // 1. Exact or word-boundary title match against full query
                if (nName == normQuery || (nOrig.isNotBlank() && nOrig == normQuery)) {
                    score += 260
                    reasons.add(rt.reasonExactTitle)
                } else if (normQuery.length >= 4 && effectiveSeeds.isEmpty()) {
                    val tStrength = titleMatchStrength(item, normQuery)
                    if (tStrength >= 75) {
                        score += 130
                        reasons.add(rt.reasonTitleMatch)
                    }
                }

                // 2. Similarity scoring (when user asked "něco podobného jako X")
                var similarBoost = 0
                if (item.id in embySimilarIds) {
                    similarBoost += 85
                    reasons.add(rt.reasonEmbySimilar)
                }
                for (seed in effectiveSeeds) {
                    val (simScore, simReason) = computeItemSimilarity(seed, item, seedOverviewKeywords)
                    if (simScore > 0) {
                        similarBoost += simScore
                        if (simReason != null && reasons.isEmpty()) reasons.add(simReason)
                    }
                }
                score += similarBoost

                // 3. Score every user concept with IDF weighting
                for (concept in analysis.concepts) {
                    val idf = idfWeights[concept.originalToken] ?: 1.0
                    val ev = analyzeOverviewConcept(concept, overviewTokens)
                    val nameCoreWord = findMatchedWordInText(concept.coreStems, nameTokens)
                    val nameRelatedWord = if (nameCoreWord == null) findMatchedWordInText(concept.relatedStems, nameTokens) else null
                    val tagWord = findMatchedWordInText(concept.synonymStems, tagTokens)
                    val personStems = setOf(concept.originalToken, concept.primaryStem, stemPersonName(concept.originalToken))
                        .filter { it.length >= 3 }.toSet()
                    val peopleWord = findMatchedWordInText(personStems, peopleTokens)
                    val genreMatch = concept.associatedGenres.any { g -> nGenres.any { it.contains(g) } }

                    var strongConceptMatch = false
                    var matchedCoreRole = false

                    if (nameCoreWord != null) {
                        score += (30 * idf).toInt()
                        strongConceptMatch = true
                        matchedCoreRole = true
                        matchedPlotWords.add(nameCoreWord)
                    } else if (nameRelatedWord != null) {
                        score += (10 * idf).toInt()
                        matchedPlotWords.add(nameRelatedWord)
                    }

                    if (ev.coreDistinctCount > 0) {
                        val base = if (ev.directExactMatch) 54 else 46
                        score += (base * idf).toInt()
                        score += (ev.coreDistinctCount - 1).coerceIn(0, 2) * 16
                        score += (ev.coreHitCount - 1).coerceIn(0, 3) * 6
                        score += ev.relatedDistinctCount.coerceIn(0, 2) * 8
                        strongConceptMatch = true
                        matchedCoreRole = true
                        if (preferredCoreOverviewWord == null) preferredCoreOverviewWord = ev.bestMatchedWord
                        if (firstMatchedOverviewWord == null) firstMatchedOverviewWord = ev.bestMatchedWord
                        ev.bestMatchedWord?.let { matchedPlotWords.add(it) }
                    } else if (ev.relatedDistinctCount > 0) {
                        score += (24 * idf).toInt()
                        score += (ev.relatedDistinctCount - 1).coerceIn(0, 2) * 8
                        score += (ev.relatedHitCount - 1).coerceIn(0, 2) * 4
                        val isOnlyWeakMagicNoun = concept.relatedStems.contains("kouzl") &&
                            ev.relatedDistinctCount == 1 && !genreMatch && nameCoreWord == null && tagWord == null
                        if (analysis.conceptCount <= 1 || !isOnlyWeakMagicNoun) {
                            strongConceptMatch = true
                        }
                        if (firstMatchedOverviewWord == null) firstMatchedOverviewWord = ev.bestMatchedWord
                        ev.bestMatchedWord?.let { matchedPlotWords.add(it) }
                    } else if (ev.metaHitCount > 0) {
                        score += 10
                        if (analysis.conceptCount <= 1) {
                            strongConceptMatch = true
                        }
                        if (firstMatchedOverviewWord == null) firstMatchedOverviewWord = ev.bestMatchedWord
                    }

                    if (tagWord != null) {
                        score += (26 * idf).toInt()
                        strongConceptMatch = true
                        matchedPlotWords.add(tagWord)
                    }
                    if (peopleWord != null) {
                        val isDirector = item.people.any { p ->
                            p.type.equals("Director", ignoreCase = true) &&
                                findMatchedWordInText(personStems, tokenizeNormalized(p.name)) != null
                        }
                        score += if (isDirector) 85 else 60
                        strongConceptMatch = true
                        matchedCoreRole = true
                        if (reasons.isEmpty()) {
                            val personFull = item.people.firstOrNull {
                                findMatchedWordInText(personStems, tokenizeNormalized(it.name)) != null
                            }?.name
                            if (personFull != null) {
                                reasons.add(if (isDirector) rt.reasonDirector(personFull) else rt.reasonCast(personFull))
                                hasPersonReason = true
                            }
                        }
                    }

                    if (strongConceptMatch) {
                        conceptHits++
                        if (matchedCoreRole) coreConceptHits++
                        if (genreMatch) score += 16
                    } else if (genreMatch) {
                        genreOnlyConceptHits++
                        score += 12
                    }
                }

                // Multi-concept coherence bonus
                if (analysis.conceptCount >= 2 && conceptHits >= 2) {
                    val allCoreBonus = if (coreConceptHits >= analysis.conceptCount) 35 else 0
                    score += 75 + (conceptHits - 2) * 25 + coreConceptHits * 25 + allCoreBonus
                }

                // 4. Temporal & runtime filters
                val yr = item.productionYear
                if (analysis.exactYear != null && yr != null) {
                    if (yr == analysis.exactYear) score += 45 else score -= 25
                }
                if (analysis.yearFrom != null) {
                    if (yr != null && yr >= analysis.yearFrom) score += 20 else score -= 50
                }
                if (analysis.yearTo != null) {
                    if (yr != null && yr <= analysis.yearTo) score += 20 else score -= 50
                }
                if (analysis.preferRecent && yr != null) {
                    score += ((yr - 2005).coerceIn(-10, 22))
                }
                if (analysis.preferClassic && yr != null) {
                    score += ((2005 - yr).coerceIn(-10, 24))
                }
                if (analysis.maxRuntimeMin != null && runtimeMin != null && item.type == "Movie") {
                    if (runtimeMin <= analysis.maxRuntimeMin) score += 20 else score -= 55
                }
                if (analysis.minRuntimeMin != null && runtimeMin != null && item.type == "Movie") {
                    if (runtimeMin >= analysis.minRuntimeMin) score += 20 else score -= 55
                }

                // 5. Family safety penalty (only when family/kids requested without horror)
                if (hasFamilyYouthConcept && !wantsHorror) {
                    val isHorror = nGenres.any { it.contains("horor") || it.contains("horror") }
                    val hasFamilySafe = nGenres.any {
                        it.contains("rodinny") || it.contains("family") || it.contains("pohadka") || it.contains("animov")
                    }
                    if (isHorror && !hasFamilySafe) {
                        score -= 70
                    } else if (analysis.wantsFamilyFriendly && hasFamilySafe) {
                        score += 28
                    }
                }

                // 6. Optional boost from dynamic online plot search (Wikipedia / ČSFD)
                val matchedWeb = webTitleMap.entries.firstOrNull { (webTitle, _) ->
                    titleMatchStrength(item, webTitle) >= 75
                }?.value

                var webMatch = false
                if (matchedWeb != null && !excludedViolation) {
                    val webTokens = tokenizeNormalized(matchedWeb.snippet) + tokenizeNormalized(matchedWeb.title)
                    val webConceptSupport = analysis.concepts.count { c ->
                        findMatchedWordInText(c.synonymStems, webTokens) != null
                    }
                    if (conceptHits >= 1 || webConceptSupport >= 1 || item.overview.isNullOrBlank()) {
                        score += 55 + webConceptSupport * 20
                        webMatch = true
                        reasons.add(rt.reasonWebMatch(matchedWeb.source))
                    }
                }

                // 7. User taste profile affinity & prediction boost
                val tasteBoost = tasteProfile.affinityScore(item)
                if (analysis.isOpenEndedRecommendation || effectiveSeeds.isNotEmpty()) {
                    score += tasteBoost.toInt()
                    score += ((item.communityRating ?: 0f) * 3.5f).toInt()
                    if (reasons.isEmpty() && !excludedViolation) {
                        tasteProfile.matchingTasteReason(item)?.let { reasons.add(it) }
                    }
                } else {
                    // Subtle tie-breaker for specific queries without overriding explicit plot matches
                    score += (tasteBoost * 0.45).toInt()
                }

                // 8. Build concise human-readable reason from server metadata
                if (conceptHits > 0 && !hasPersonReason) {
                    val excerpt = extractPlotExcerpt(item.overview, preferredCoreOverviewWord ?: firstMatchedOverviewWord)
                    if (excerpt != null) {
                        reasons.add(rt.reasonPlotExcerpt(excerpt))
                    } else if (matchedPlotWords.isNotEmpty()) {
                        reasons.add(rt.reasonMetadata(matchedPlotWords.take(3).joinToString(", ")))
                    }
                } else if (genreOnlyConceptHits > 0 && analysis.conceptCount == 1 && reasons.isEmpty()) {
                    reasons.add(rt.reasonGenre(item.genres.take(2).joinToString(", ")))
                }

                // 9. Type / watched / rating adjustments
                if (analysis.wantsMovieOnly) {
                    score += when (item.type) {
                        "Movie" -> 18
                        "BoxSet" -> 4
                        else -> -25
                    }
                }
                if (analysis.wantsSeriesOnly) {
                    score += if (item.type == "Series") 18 else -25
                }
                if (analysis.wantsFavoritesOnly) {
                    score += if (item.userData?.isFavorite == true) 35 else -40
                }
                if (analysis.wantsUnwatched) {
                    if (item.userData?.played != true) {
                        score += 16
                    } else if (analysis.isOpenEndedRecommendation || effectiveSeeds.isNotEmpty()) {
                        score -= 22
                    }
                }
                if (analysis.wantsBest) {
                    score += ((item.communityRating ?: 0f) * 3.5f).toInt()
                }
                if ((item.communityRating ?: 0f) >= 7.2f) score += 4

                ScoredCatalogItem(
                    item = item,
                    score = score,
                    matchedReasons = reasons,
                    conceptHits = conceptHits,
                    matchedTitleSuggestion = webMatch || (similarBoost >= 45)
                )
            }
            .sortedWith(
                compareByDescending<ScoredCatalogItem> { it.conceptHits }
                    .thenByDescending { it.matchedTitleSuggestion }
                    .thenByDescending { it.score }
            )
            .toList()

        // Never pad LLM candidates with random alphabetical junk!
        // For open-ended taste prediction, return top taste+rating ranked items directly.
        if (analysis.isOpenEndedRecommendation || effectiveSeeds.isNotEmpty()) {
            return scored.filter { it.score > 0 }.take(maxResults)
        }

        val strong = scored.filter {
            it.score > 0 && (it.conceptHits > 0 || it.matchedTitleSuggestion || (analysis.conceptCount <= 1 && it.score >= 22))
        }.take(maxResults)

        return if (strong.size >= 18) {
            strong
        } else {
            // Supplement only with high-rated, taste-aligned unwatched items (never arbitrary A-Z order)
            val usedIds = strong.map { it.item.id }.toHashSet()
            val tasteBackfill = scored
                .filter { it.item.id !in usedIds && it.score >= 0 }
                .sortedByDescending {
                    tasteProfile.affinityScore(it.item) + (it.item.communityRating ?: 0f) * 2.0 +
                        (if (it.item.userData?.played != true) 6.0 else 0.0)
                }
                .take((maxResults - strong.size).coerceAtMost(20))
            strong + tasteBackfill
        }
    }

    private fun diversifyRecommendations(candidates: List<ScoredCatalogItem>, limit: Int = 20): List<ScoredCatalogItem> {
        if (candidates.size <= 4) return candidates.take(limit)
        val result = ArrayList<ScoredCatalogItem>(limit)
        val franchiseCounts = HashMap<String, Int>()
        val overflow = ArrayList<ScoredCatalogItem>()

        for (cand in candidates) {
            val key = VoiceCommandProcessor.normalizeCzech(cand.item.name)
                .substringBefore(" a ")
                .substringBefore(" ")
            val count = franchiseCounts[key] ?: 0
            if (key.length >= 4 && count >= 2) {
                overflow.add(cand)
            } else {
                result.add(cand)
                franchiseCounts[key] = count + 1
                if (result.size >= limit) return result
            }
        }
        for (cand in overflow) {
            if (result.size >= limit) break
            result.add(cand)
        }
        return result
    }

    fun buildLocalRecommendationDecision(
        query: String,
        items: List<EmbyItem>,
        webCandidates: List<WebMovieCandidate> = emptyList(),
        hasLlmConfigured: Boolean,
        tasteProfile: UserTasteProfile = UserTasteProfile.EMPTY,
        similarSeedItems: List<EmbyItem> = emptyList(),
        embySimilarIds: Set<String> = emptySet()
    ): AiDecisionDto {
        val analysis = analyzeQuery(query)
        val effectiveSeeds = similarSeedItems.ifEmpty { findSeedItems(analysis.similarToQuery, items) }
        val ranked = scoreCatalog(
            query = query,
            items = items,
            webCandidates = webCandidates,
            maxResults = 100,
            tasteProfile = tasteProfile,
            similarSeedItems = effectiveSeeds,
            embySimilarIds = embySimilarIds
        )
        val hasMultiConceptMatch = analysis.conceptCount >= 2 && ranked.any { it.conceptHits >= 2 }

        val strictlyMatched = when {
            analysis.isOpenEndedRecommendation -> ranked.filter { it.score >= 12 }
            effectiveSeeds.isNotEmpty() -> ranked.filter { it.score >= 30 }
            else -> ranked.filter { scored ->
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
            }
        }

        // Only diversify for open-ended / similar recommendations so specific queries (actor, director, franchise) show all matches
        val finalSelection = if (analysis.isOpenEndedRecommendation || effectiveSeeds.isNotEmpty()) {
            diversifyRecommendations(strictlyMatched, limit = 20)
        } else {
            strictlyMatched.take(50)
        }

        val rt = VoiceAiRuntimeText.current
        val recDtos = finalSelection.map { scored ->
            val genres = scored.item.genres.take(3).joinToString(", ")
            val rating = scored.item.communityRating?.let { "★ ${((it * 10).toInt() / 10.0)}" }
            val reasonText = buildList {
                if (scored.matchedReasons.isNotEmpty()) add(scored.matchedReasons.joinToString(" • "))
                if (genres.isNotBlank()) add(genres)
                if (rating != null) add(rating)
            }.joinToString(" • ").ifBlank { rt.reasonAvailable }
            AiRecommendationDto(itemId = scored.item.id, reason = reasonText)
        }

        val hintSuffix = if (!hasLlmConfigured) {
            rt.replyLocalTip(webCandidates.isNotEmpty())
        } else {
            ""
        }

        val reply = when {
            recDtos.isNotEmpty() && effectiveSeeds.isNotEmpty() -> {
                "${rt.replySimilar(recDtos.size, effectiveSeeds.first().name)}$hintSuffix"
            }
            recDtos.isNotEmpty() && analysis.isOpenEndedRecommendation -> {
                val base = if (tasteProfile.hasSignals && tasteProfile.topGenreDisplayNames.isNotEmpty()) {
                    rt.replyTaste(recDtos.size, tasteProfile.topGenreDisplayNames.take(3).joinToString(", "))
                } else {
                    rt.replyTasteGeneric(recDtos.size)
                }
                "$base$hintSuffix"
            }
            recDtos.isNotEmpty() -> {
                "${rt.replyMatched(recDtos.size)}$hintSuffix"
            }
            else -> {
                val webTips = webCandidates
                    .map { it.title }
                    .distinct()
                    .take(5)
                    .joinToString(", ")
                val webNote = if (webTips.isNotBlank()) {
                    rt.replyNoMatchWebNote(webTips)
                } else {
                    ""
                }
                "${rt.replyNoMatch}$webNote$hintSuffix"
            }
        }

        return AiDecisionDto(
            action = "recommend",
            reply = reply,
            recommendations = recDtos
        )
    }
}
