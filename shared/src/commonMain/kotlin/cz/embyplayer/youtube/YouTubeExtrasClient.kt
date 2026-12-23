package cz.embyplayer.youtube

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Volitelné komunitní rozšíření pro YouTube:
 *  - SponsorBlock (automatické přeskakování sponzorů, inter, outer a sebepropagace)
 *  - Return YouTube Dislike (odhad počtu palců dolů / hodnocení)
 *
 * Všechny dotazy jsou non-blocking s krátkým timeoutem; při chybě nebo 404 vrací prázdný výsledek.
 */
class YouTubeExtrasClient {
    private val httpClient = HttpClient()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchSponsorBlockSegments(videoId: String): List<YouTubeSponsorSegment> {
        val cleanId = videoId.trim()
        if (cleanId.length != 11) return emptyList()
        return withTimeoutOrNull(5_000L) {
            runCatching {
                val resp = httpClient.get("https://sponsor.ajay.app/api/skipSegments") {
                    parameter("videoID", cleanId)
                    parameter("categories", """["sponsor","intro","outro","selfpromo","interaction"]""")
                }
                if (resp.status != HttpStatusCode.OK) return@runCatching emptyList()
                val arr = json.parseToJsonElement(resp.bodyAsText()).jsonArray
                arr.mapNotNull { el ->
                    val obj = el.jsonObject
                    val segment = obj["segment"]?.jsonArray ?: return@mapNotNull null
                    if (segment.size < 2) return@mapNotNull null
                    val startSec = segment[0].jsonPrimitive.doubleOrNull ?: return@mapNotNull null
                    val endSec = segment[1].jsonPrimitive.doubleOrNull ?: return@mapNotNull null
                    val category = obj["category"]?.jsonPrimitive?.content.orEmpty()
                    val uuid = obj["UUID"]?.jsonPrimitive?.content.orEmpty().ifBlank { "$category:$startSec-$endSec" }
                    if (endSec <= startSec + 0.5) return@mapNotNull null
                    YouTubeSponsorSegment(
                        uuid = uuid,
                        startMs = (startSec * 1000.0).toLong().coerceAtLeast(0L),
                        endMs = (endSec * 1000.0).toLong().coerceAtLeast(0L),
                        category = category
                    )
                }.sortedBy { it.startMs }
            }.getOrDefault(emptyList())
        } ?: emptyList()
    }

    suspend fun fetchReturnYouTubeDislike(videoId: String): YouTubeDislikeInfo? {
        val cleanId = videoId.trim()
        if (cleanId.length != 11) return null
        return withTimeoutOrNull(5_000L) {
            runCatching {
                val resp = httpClient.get("https://returnyoutubedislikeapi.com/votes") {
                    parameter("videoId", cleanId)
                }
                if (resp.status != HttpStatusCode.OK) return@runCatching null
                val obj: JsonObject = json.parseToJsonElement(resp.bodyAsText()).jsonObject
                val likes = obj["likes"]?.jsonPrimitive?.longOrNull ?: return@runCatching null
                val dislikes = obj["dislikes"]?.jsonPrimitive?.longOrNull ?: return@runCatching null
                val rating = obj["rating"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                YouTubeDislikeInfo(
                    likes = likes.coerceAtLeast(0L),
                    dislikes = dislikes.coerceAtLeast(0L),
                    rating = rating
                )
            }.getOrNull()
        }
    }
}
