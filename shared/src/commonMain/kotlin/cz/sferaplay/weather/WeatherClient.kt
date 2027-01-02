package cz.sferaplay.weather

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import cz.sferaplay.i18n.WeatherStrings
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Clock

@Immutable
data class HourlyForecast(
    val timeHm: String,
    val hour: Int,
    val tempC: Double,
    val precipProbability: Int,
    val weatherCode: Int,
    val isDay: Boolean
)

@Immutable
data class DailyForecast(
    val dateIso: String,
    val dayOfWeekOrdinal: Int, // 0 = Monday .. 6 = Sunday
    val dayNum: Int,
    val monthNum: Int,
    val weatherCode: Int,
    val tempMaxC: Double,
    val tempMinC: Double,
    val precipProbability: Int,
    val precipSumMm: Double,
    val windSpeedMaxKmh: Double,
    val sunriseHm: String,
    val sunsetHm: String,
    val uvIndexMax: Double
)

@Immutable
data class WeatherData(
    val locationName: String,
    val latitude: Double,
    val longitude: Double,
    val temperatureC: Double,
    val apparentTempC: Double,
    val humidityPercent: Int,
    val windSpeedKmh: Double,
    val weatherCode: Int,
    val isDay: Boolean,
    val todayMinC: Double,
    val todayMaxC: Double,
    val todayPrecipProb: Int,
    val todayUvMax: Double,
    val sunriseHm: String,
    val sunsetHm: String,
    val hourly: List<HourlyForecast>,
    val daily: List<DailyForecast>,
    val updatedAtEpochMs: Long,
    val updatedAtHm: String
)

@Immutable
data class GeocodingCity(
    val name: String,
    val country: String = "",
    val admin1: String = "",
    val latitude: Double,
    val longitude: Double
) {
    val displayLabel: String
        get() = listOf(name, admin1, country)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(", ")
}

@Serializable
private data class GeoJsResponse(
    val city: String? = null,
    val region: String? = null,
    val country: String? = null,
    val latitude: String? = null,
    val longitude: String? = null
)

@Serializable
private data class IpWhoResponse(
    val success: Boolean = true,
    val city: String? = null,
    val region: String? = null,
    val country: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null
)

@Serializable
private data class GeocodingResponse(
    val results: List<GeocodingResultDto>? = null
)

@Serializable
private data class GeocodingResultDto(
    val name: String = "",
    val country: String? = null,
    val admin1: String? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0
)

@Serializable
private data class OpenMeteoResponse(
    val current: OpenMeteoCurrent? = null,
    val hourly: OpenMeteoHourly? = null,
    val daily: OpenMeteoDaily? = null
)

@Serializable
private data class OpenMeteoCurrent(
    @SerialName("temperature_2m") val temperature2m: Double = 0.0,
    @SerialName("relative_humidity_2m") val relativeHumidity2m: Int = 0,
    @SerialName("apparent_temperature") val apparentTemperature: Double = 0.0,
    @SerialName("is_day") val isDay: Int = 1,
    @SerialName("weather_code") val weatherCode: Int = 0,
    @SerialName("wind_speed_10m") val windSpeed10m: Double = 0.0
)

@Serializable
private data class OpenMeteoHourly(
    val time: List<String> = emptyList(),
    @SerialName("temperature_2m") val temperature2m: List<Double> = emptyList(),
    @SerialName("precipitation_probability") val precipProb: List<Int?> = emptyList(),
    @SerialName("weather_code") val weatherCode: List<Int> = emptyList(),
    @SerialName("is_day") val isDay: List<Int> = emptyList()
)

@Serializable
private data class OpenMeteoDaily(
    val time: List<String> = emptyList(),
    @SerialName("weather_code") val weatherCode: List<Int> = emptyList(),
    @SerialName("temperature_2m_max") val tempMax: List<Double> = emptyList(),
    @SerialName("temperature_2m_min") val tempMin: List<Double> = emptyList(),
    @SerialName("precipitation_probability_max") val precipProbMax: List<Int?> = emptyList(),
    @SerialName("precipitation_sum") val precipSum: List<Double?> = emptyList(),
    @SerialName("wind_speed_10m_max") val windSpeedMax: List<Double?> = emptyList(),
    val sunrise: List<String> = emptyList(),
    val sunset: List<String> = emptyList(),
    @SerialName("uv_index_max") val uvIndexMax: List<Double?> = emptyList()
)

class WeatherClient {
    private val jsonConfig = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    private val client = HttpClient {
        install(ContentNegotiation) { json(jsonConfig) }
        install(HttpTimeout) {
            requestTimeoutMillis = 12_000
            connectTimeoutMillis = 8_000
            socketTimeoutMillis = 12_000
        }
    }

    suspend fun detectLocationByIp(languageCode: String = "en"): Result<GeocodingCity> =
        withContext(Dispatchers.Default) {
            // Primary: geojs.io (HTTPS, free, no API key)
            val primary = runCatching {
                val dto: GeoJsResponse = client.get("https://get.geojs.io/v1/ip/geo.json").body()
                val lat = dto.latitude?.toDoubleOrNull() ?: error("missing latitude")
                val lon = dto.longitude?.toDoubleOrNull() ?: error("missing longitude")
                val name = dto.city?.takeIf { it.isNotBlank() }
                    ?: dto.region?.takeIf { it.isNotBlank() }
                    ?: dto.country?.takeIf { it.isNotBlank() }
                    ?: "Praha"
                GeocodingCity(
                    name = name,
                    country = dto.country.orEmpty(),
                    admin1 = dto.region.orEmpty(),
                    latitude = lat,
                    longitude = lon
                )
            }
            val detected = if (primary.isSuccess) {
                primary
            } else {
                // Fallback: ipwho.is (HTTPS, free, no API key)
                runCatching {
                    val dto: IpWhoResponse = client.get("https://ipwho.is/").body()
                    if (!dto.success) error("ipwho failed")
                    val lat = dto.latitude ?: error("missing latitude")
                    val lon = dto.longitude ?: error("missing longitude")
                    val name = dto.city?.takeIf { it.isNotBlank() }
                        ?: dto.region?.takeIf { it.isNotBlank() }
                        ?: dto.country?.takeIf { it.isNotBlank() }
                        ?: "Praha"
                    GeocodingCity(
                        name = name,
                        country = dto.country.orEmpty(),
                        admin1 = dto.region.orEmpty(),
                        latitude = lat,
                        longitude = lon
                    )
                }
            }
            val lang = languageCode.lowercase().take(2).ifBlank { "en" }
            val city = detected.getOrNull() ?: return@withContext detected
            if (lang == "en" || city.name.length < 2) return@withContext detected
            val localized = searchCities(city.name, lang).getOrNull()?.firstOrNull { candidate ->
                abs(candidate.latitude - city.latitude) < 0.5 &&
                    abs(candidate.longitude - city.longitude) < 0.5
            }
            Result.success(
                if (localized != null && localized.name.isNotBlank()) {
                    city.copy(
                        name = localized.name,
                        admin1 = localized.admin1.ifBlank { city.admin1 },
                        country = localized.country.ifBlank { city.country }
                    )
                } else {
                    city
                }
            )
        }

    suspend fun searchCities(query: String, languageCode: String): Result<List<GeocodingCity>> =
        withContext(Dispatchers.Default) {
            val trimmed = query.trim()
            if (trimmed.length < 2) return@withContext Result.success(emptyList())
            runCatching {
                val lang = languageCode.lowercase().take(2).ifBlank { "en" }
                val res: GeocodingResponse = client.get("https://geocoding-api.open-meteo.com/v1/search") {
                    parameter("name", trimmed)
                    parameter("count", 8)
                    parameter("language", lang)
                    parameter("format", "json")
                }.body()
                res.results.orEmpty().mapNotNull { dto ->
                    if (dto.name.isBlank()) null
                    else GeocodingCity(
                        name = dto.name,
                        country = dto.country.orEmpty(),
                        admin1 = dto.admin1.orEmpty(),
                        latitude = dto.latitude,
                        longitude = dto.longitude
                    )
                }
            }
        }

    suspend fun fetchForecast(
        latitude: Double,
        longitude: Double,
        locationName: String
    ): Result<WeatherData> = withContext(Dispatchers.Default) {
        runCatching {
            val res: OpenMeteoResponse = client.get("https://api.open-meteo.com/v1/forecast") {
                parameter("latitude", latitude)
                parameter("longitude", longitude)
                parameter("current", "temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,wind_speed_10m")
                parameter("hourly", "temperature_2m,precipitation_probability,weather_code,is_day")
                parameter("daily", "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,precipitation_sum,wind_speed_10m_max,sunrise,sunset,uv_index_max")
                parameter("timezone", "auto")
                parameter("forecast_days", 14)
                parameter("forecast_hours", 24)
            }.body()

            val current = res.current ?: error("missing current weather")
            val hourlyDto = res.hourly
            val hourly = if (hourlyDto != null) {
                hourlyDto.time.indices.mapNotNull { i ->
                    val iso = hourlyDto.time.getOrNull(i) ?: return@mapNotNull null
                    val dt = runCatching { LocalDateTime.parse(iso) }.getOrNull() ?: return@mapNotNull null
                    val hh = dt.hour.toString().padStart(2, '0')
                    HourlyForecast(
                        timeHm = "$hh:00",
                        hour = dt.hour,
                        tempC = hourlyDto.temperature2m.getOrNull(i) ?: current.temperature2m,
                        precipProbability = hourlyDto.precipProb.getOrNull(i) ?: 0,
                        weatherCode = hourlyDto.weatherCode.getOrNull(i) ?: 0,
                        isDay = (hourlyDto.isDay.getOrNull(i) ?: 1) == 1
                    )
                }
            } else emptyList()

            val dailyDto = res.daily
            val daily = if (dailyDto != null) {
                dailyDto.time.indices.mapNotNull { i ->
                    val iso = dailyDto.time.getOrNull(i) ?: return@mapNotNull null
                    val d = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return@mapNotNull null
                    DailyForecast(
                        dateIso = iso,
                        dayOfWeekOrdinal = d.dayOfWeek.ordinal,
                        dayNum = d.day,
                        monthNum = d.month.number,
                        weatherCode = dailyDto.weatherCode.getOrNull(i) ?: 0,
                        tempMaxC = dailyDto.tempMax.getOrNull(i) ?: current.temperature2m,
                        tempMinC = dailyDto.tempMin.getOrNull(i) ?: current.temperature2m,
                        precipProbability = dailyDto.precipProbMax.getOrNull(i) ?: 0,
                        precipSumMm = dailyDto.precipSum.getOrNull(i) ?: 0.0,
                        windSpeedMaxKmh = dailyDto.windSpeedMax.getOrNull(i) ?: 0.0,
                        sunriseHm = extractHm(dailyDto.sunrise.getOrNull(i)),
                        sunsetHm = extractHm(dailyDto.sunset.getOrNull(i)),
                        uvIndexMax = dailyDto.uvIndexMax.getOrNull(i) ?: 0.0
                    )
                }
            } else emptyList()

            val today = daily.firstOrNull()
            val nowInstant = Clock.System.now()
            val nowLocal = nowInstant.toLocalDateTime(TimeZone.currentSystemDefault())
            val hh = nowLocal.hour.toString().padStart(2, '0')
            val mm = nowLocal.minute.toString().padStart(2, '0')

            WeatherData(
                locationName = locationName.ifBlank { "—" },
                latitude = latitude,
                longitude = longitude,
                temperatureC = current.temperature2m,
                apparentTempC = current.apparentTemperature,
                humidityPercent = current.relativeHumidity2m,
                windSpeedKmh = current.windSpeed10m,
                weatherCode = current.weatherCode,
                isDay = current.isDay == 1,
                todayMinC = today?.tempMinC ?: current.temperature2m,
                todayMaxC = today?.tempMaxC ?: current.temperature2m,
                todayPrecipProb = today?.precipProbability ?: 0,
                todayUvMax = today?.uvIndexMax ?: 0.0,
                sunriseHm = today?.sunriseHm.orEmpty(),
                sunsetHm = today?.sunsetHm.orEmpty(),
                hourly = hourly,
                daily = daily,
                updatedAtEpochMs = nowInstant.toEpochMilliseconds(),
                updatedAtHm = "$hh:$mm"
            )
        }
    }

    private fun extractHm(isoDateTime: String?): String {
        if (isoDateTime.isNullOrBlank()) return ""
        val tIdx = isoDateTime.indexOf('T')
        if (tIdx < 0 || tIdx + 5 >= isoDateTime.length) return ""
        return isoDateTime.substring(tIdx + 1, tIdx + 6)
    }

    companion object {
        const val REFRESH_INTERVAL_MS = 30L * 60L * 1000L

        fun formatTemp(tempC: Double, useFahrenheit: Boolean, includeUnit: Boolean = true): String {
            val value = if (useFahrenheit) (tempC * 9.0 / 5.0 + 32.0).roundToInt() else tempC.roundToInt()
            return if (includeUnit) {
                if (useFahrenheit) "$value°F" else "$value°C"
            } else {
                "$value°"
            }
        }

        fun formatWind(windKmh: Double, useFahrenheit: Boolean): String {
            return if (useFahrenheit) {
                "${(windKmh * 0.621371).roundToInt()} mph"
            } else {
                "${windKmh.roundToInt()} km/h"
            }
        }

        fun iconFor(weatherCode: Int, isDay: Boolean = true): ImageVector = when (weatherCode) {
            0 -> if (isDay) Icons.Rounded.WbSunny else Icons.Rounded.DarkMode
            1, 2 -> if (isDay) Icons.Rounded.WbCloudy else Icons.Rounded.Cloud
            3 -> Icons.Rounded.Cloud
            45, 48 -> Icons.Rounded.Cloud
            51, 53, 55, 56, 57 -> Icons.Rounded.Grain
            61, 63, 65, 66, 67, 80, 81, 82 -> Icons.Rounded.WaterDrop
            71, 73, 75, 77, 85, 86 -> Icons.Rounded.AcUnit
            95, 96, 99 -> Icons.Rounded.Thunderstorm
            else -> if (isDay) Icons.Rounded.WbCloudy else Icons.Rounded.Cloud
        }

        fun iconTintFor(weatherCode: Int, isDay: Boolean = true): Color = when (weatherCode) {
            0 -> if (isDay) Color(0xFFFFD54F) else Color(0xFFB3C7FF)
            1, 2 -> if (isDay) Color(0xFFFFE082) else Color(0xFFBAC8DC)
            3, 45, 48 -> Color(0xFFB0BEC5)
            51, 53, 55, 56, 57 -> Color(0xFF81D4FA)
            61, 63, 65, 66, 67, 80, 81, 82 -> Color(0xFF4FC3F7)
            71, 73, 75, 77, 85, 86 -> Color(0xFFE1F5FE)
            95, 96, 99 -> Color(0xFFFFB74D)
            else -> Color(0xFFCFD8DC)
        }

        fun conditionLabel(weatherCode: Int, strings: WeatherStrings): String = when (weatherCode) {
            0 -> strings.condClear
            1 -> strings.condMainlyClear
            2 -> strings.condPartlyCloudy
            3 -> strings.condOvercast
            45, 48 -> strings.condFog
            51, 53, 55, 56, 57 -> strings.condDrizzle
            61, 63, 65, 66, 67 -> strings.condRain
            71, 73, 75, 77 -> strings.condSnow
            80, 81, 82 -> strings.condShowers
            85, 86 -> strings.condSnowShowers
            95, 96, 99 -> strings.condThunderstorm
            else -> strings.condOvercast
        }
    }
}
