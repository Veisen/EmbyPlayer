package cz.embyplayer.voice

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class WebMovieCandidate(
    val title: String,
    val snippet: String,
    val source: String
)

@Serializable
private data class WikiSearchResponse(
    val query: WikiSearchQuery? = null
)

@Serializable
private data class WikiSearchQuery(
    val search: List<WikiSearchHit> = emptyList()
)

@Serializable
private data class WikiSearchHit(
    val title: String = "",
    val snippet: String = ""
)

class WebMovieSearchClient {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = HttpClient {
        install(HttpTimeout) {
            connectTimeoutMillis = 3_500L
            requestTimeoutMillis = 5_000L
            socketTimeoutMillis = 5_000L
        }
    }

    suspend fun searchByPlot(
        keywords: List<String>,
        rawQuery: String
    ): List<WebMovieCandidate> = coroutineScope {
        val cleanKeywords = keywords
            .map { it.trim() }
            .filter { it.length >= 3 }
            .distinct()
            .take(6)
        if (cleanKeywords.isEmpty() && rawQuery.isBlank()) return@coroutineScope emptyList()

        val csWikiDeferred = async {
            runCatching { searchWikipedia("cs", cleanKeywords, rawQuery) }.getOrDefault(emptyList())
        }
        val enWikiDeferred = async {
            runCatching { searchWikipedia("en", cleanKeywords, rawQuery) }.getOrDefault(emptyList())
        }
        val seznamCsfdDeferred = async {
            runCatching { searchSeznamCsfd(cleanKeywords) }.getOrDefault(emptyList())
        }

        val combined = csWikiDeferred.await() + seznamCsfdDeferred.await() + enWikiDeferred.await()
        val seen = LinkedHashSet<String>()
        combined.filter { candidate ->
            val key = VoiceCommandProcessor.normalizeCzech(candidate.title)
            key.length >= 2 && seen.add(key)
        }
    }

    private suspend fun searchWikipedia(
        lang: String,
        keywords: List<String>,
        rawQuery: String
    ): List<WebMovieCandidate> {
        val baseUrl = "https://$lang.wikipedia.org/w/api.php"
        val sourceLabel = if (lang == "cs") "Wikipedia CZ" else "Wikipedia EN"
        val terms = if (keywords.isNotEmpty()) {
            keywords.take(5).map { word ->
                if (word.length >= 6) "${word.take(6)}*" else word
            }
        } else {
            return emptyList()
        }

        val strictQueries = if (lang == "cs") {
            listOf(
                "${terms.joinToString(" ")} hastemplate:\"Infobox - film\"",
                "${terms.joinToString(" ")} hastemplate:\"Infobox - seriál\""
            )
        } else {
            val cleanTerms = keywords.take(5).joinToString(" ")
            listOf(
                "$cleanTerms film plot",
                "$cleanTerms television series"
            )
        }

        val results = mutableListOf<WebMovieCandidate>()
        for (srsearch in strictQueries) {
            results += queryWikiApi(baseUrl, srsearch, sourceLabel, limit = 8)
        }

        // If strict AND query returned too few results and we have multiple keywords, relax to OR
        if (results.size < 3 && keywords.size >= 2) {
            val topTerms = keywords.take(4).joinToString(" OR ") { word ->
                if (lang == "cs" && word.length >= 6) "${word.take(6)}*" else word
            }
            val relaxed = if (lang == "cs") {
                "($topTerms) (hastemplate:\"Infobox - film\" OR hastemplate:\"Infobox - seriál\")"
            } else {
                "($topTerms) (film OR \"television series\")"
            }
            results += queryWikiApi(baseUrl, relaxed, sourceLabel, limit = 10)
        }

        // Direct fallback for short natural title/topic lookups if still empty
        if (results.isEmpty() && rawQuery.length in 3..80) {
            results += queryWikiApi(baseUrl, "${rawQuery.trim()} ${if (lang == "cs") "film" else "film"}", sourceLabel, limit = 5)
        }

        return results.distinctBy { VoiceCommandProcessor.normalizeCzech(it.title) }
    }

    private suspend fun queryWikiApi(
        baseUrl: String,
        srsearch: String,
        sourceLabel: String,
        limit: Int
    ): List<WebMovieCandidate> {
        val resp = client.get(baseUrl) {
            header("User-Agent", "EmbyPlayer/1.1")
            parameter("action", "query")
            parameter("list", "search")
            parameter("srsearch", srsearch)
            parameter("srlimit", limit)
            parameter("format", "json")
        }
        if (!resp.status.isSuccess()) return emptyList()
        val parsed = runCatching { json.decodeFromString<WikiSearchResponse>(resp.bodyAsText()) }.getOrNull()
            ?: return emptyList()
        return parsed.query?.search.orEmpty().mapNotNull { hit ->
            val cleanTitle = cleanWikiTitle(hit.title)
            val cleanSnippet = stripHtml(hit.snippet)
            if (cleanTitle.length >= 2 && !isNonTitleWikiPage(cleanTitle)) {
                WebMovieCandidate(
                    title = cleanTitle,
                    snippet = cleanSnippet,
                    source = sourceLabel
                )
            } else {
                null
            }
        }
    }

    private suspend fun searchSeznamCsfd(keywords: List<String>): List<WebMovieCandidate> {
        if (keywords.isEmpty()) return emptyList()
        val q = "site:csfd.cz/film ${keywords.take(5).joinToString(" ")}"
        val resp = client.get("https://search.seznam.cz/") {
            header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
            )
            header("Accept-Language", "cs-CZ,cs;q=0.9")
            parameter("q", q)
        }
        if (!resp.status.isSuccess()) return emptyList()
        val html = resp.bodyAsText()
        val linkRegex = Regex(
            """<a[^>]+href="(https?://(?:www\.)?csfd\.cz/film/[^"]+)"[^>]*>(.*?)</a>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val out = mutableListOf<WebMovieCandidate>()
        for (match in linkRegex.findAll(html)) {
            val rawAnchor = stripHtml(match.groupValues[2])
            if (rawAnchor.length < 3) continue
            if (rawAnchor.contains("lidí hodnotilo", ignoreCase = true) ||
                rawAnchor.contains("csfd.cz/", ignoreCase = true) ||
                rawAnchor.startsWith("►")
            ) {
                continue
            }
            val cleanedTitle = cleanCsfdTitle(rawAnchor)
            if (cleanedTitle.length >= 2) {
                out.add(
                    WebMovieCandidate(
                        title = cleanedTitle,
                        snippet = rawAnchor,
                        source = "ČSFD"
                    )
                )
            }
            if (out.size >= 12) break
        }
        return out
    }

    private fun cleanWikiTitle(raw: String): String {
        return raw
            .replace(Regex("""\s*\((?:film|seriál|televizní seriál|animovaný film|americký film|český film|tv series|\d{4}\s+film)[^)]*\)\s*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\(\d{4}\)\s*$"""), "")
            .trim()
    }

    private fun cleanCsfdTitle(raw: String): String {
        var title = raw
            .substringBefore(" | ČSFD")
            .substringBefore(" | Galerie")
            .substringBefore(" | Tvůrci")
            .substringBefore(" | Recenze")
            .substringBefore(" | Zajímavosti")
            .substringBefore(" | Diskuze")
            .substringBefore(" | Videa")
            .trim()
        title = title
            .replace(Regex("""\s*-\s*[^-]+\(S\d+E\d+\).*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\((?:19|20)\d{2}\)\s*$"""), "")
            .replace("…", "")
            .trim()
        return title
    }

    private fun isNonTitleWikiPage(title: String): Boolean {
        val norm = VoiceCommandProcessor.normalizeCzech(title)
        return norm.startsWith("seznam ") ||
            norm.startsWith("list of ") ||
            norm.contains("rozcestnik") ||
            norm.contains("disambiguation") ||
            norm.startsWith("postavy ")
    }

    private fun stripHtml(raw: String): String {
        return raw
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&hellip;", "…")
            .replace("&ndash;", "–")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
