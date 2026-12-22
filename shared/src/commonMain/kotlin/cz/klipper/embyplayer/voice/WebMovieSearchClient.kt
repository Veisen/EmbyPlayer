package cz.klipper.embyplayer.voice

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
            .filter { it.length >= 2 }
            .distinct()
            .take(6)
        if (cleanKeywords.isEmpty() && rawQuery.isBlank()) return@coroutineScope emptyList()

        val wikiDeferred = async {
            runCatching { searchCzechWikipedia(cleanKeywords) }.getOrDefault(emptyList())
        }
        val seznamCsfdDeferred = async {
            runCatching { searchSeznamCsfd(cleanKeywords) }.getOrDefault(emptyList())
        }

        val combined = wikiDeferred.await() + seznamCsfdDeferred.await()
        val seen = LinkedHashSet<String>()
        combined.filter { candidate ->
            val key = VoiceCommandProcessor.normalizeCzech(candidate.title)
            key.length >= 2 && seen.add(key)
        }
    }

    private suspend fun searchCzechWikipedia(keywords: List<String>): List<WebMovieCandidate> {
        if (keywords.isEmpty()) return emptyList()
        val wildQuery = keywords.joinToString(" ") { word ->
            if (word.length >= 4) "${word.take(word.length.coerceAtMost(7))}*" else word
        }
        val filmQuery = "$wildQuery hastemplate:\"Infobox - film\""
        val seriesQuery = "$wildQuery hastemplate:\"Infobox - seriál\""

        val results = mutableListOf<WebMovieCandidate>()
        for (srsearch in listOf(filmQuery, seriesQuery)) {
            val resp = client.get("https://cs.wikipedia.org/w/api.php") {
                header("User-Agent", "EmbyPlayer/1.0")
                parameter("action", "query")
                parameter("list", "search")
                parameter("srsearch", srsearch)
                parameter("srlimit", 10)
                parameter("format", "json")
            }
            if (!resp.status.isSuccess()) continue
            val parsed = runCatching { json.decodeFromString<WikiSearchResponse>(resp.bodyAsText()) }.getOrNull()
                ?: continue
            parsed.query?.search.orEmpty().forEach { hit ->
                val cleanTitle = cleanWikiTitle(hit.title)
                val cleanSnippet = stripHtml(hit.snippet)
                if (cleanTitle.length >= 2 && !isNonTitleWikiPage(cleanTitle)) {
                    results.add(
                        WebMovieCandidate(
                            title = cleanTitle,
                            snippet = cleanSnippet,
                            source = "Wikipedia"
                        )
                    )
                }
            }
        }
        return results
    }

    private suspend fun searchSeznamCsfd(keywords: List<String>): List<WebMovieCandidate> {
        if (keywords.isEmpty()) return emptyList()
        val q = "site:csfd.cz/film ${keywords.joinToString(" ")}"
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
            .replace(Regex("""\s*\((?:film|seriál|televizní seriál|animovaný film|americký film|český film)[^)]*\)\s*$""", RegexOption.IGNORE_CASE), "")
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
        // Strip episode suffixes like " - Název (S02E01)" or trailing "(2013)"
        title = title
            .replace(Regex("""\s*-\s*[^-]+\(S\d+E\d+\).*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\((?:19|20)\d{2}\)\s*$"""), "")
            .replace("…", "")
            .trim()
        return title
    }

    private fun isNonTitleWikiPage(title: String): Boolean {
        val norm = VoiceCommandProcessor.normalizeCzech(title)
        return norm.startsWith("seznam ") || norm.contains("rozcestnik") || norm.startsWith("postavy ")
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
