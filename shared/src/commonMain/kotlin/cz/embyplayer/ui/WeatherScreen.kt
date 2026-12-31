package cz.embyplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.embyplayer.i18n.LocalAppStrings
import cz.embyplayer.model.PlaybackSettings
import cz.embyplayer.weather.DailyForecast
import cz.embyplayer.weather.GeocodingCity
import cz.embyplayer.weather.HourlyForecast
import cz.embyplayer.weather.WeatherClient
import cz.embyplayer.weather.WeatherData
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun WeatherScreen(
    weatherData: WeatherData?,
    isLoading: Boolean,
    errorMessage: String?,
    playbackSettings: PlaybackSettings,
    cityResults: List<GeocodingCity>,
    isSearchingCity: Boolean,
    isCompactWidth: Boolean,
    onRefresh: () -> Unit,
    onToggleUnit: (Boolean) -> Unit,
    onSearchCity: (String) -> Unit,
    onClearCitySearch: () -> Unit,
    onSelectCity: (GeocodingCity) -> Unit,
    onUseAutoLocation: () -> Unit,
    onExitLeftToSidebar: () -> Unit,
    onRegisterRecoverFocus: ((() -> Boolean)?) -> Unit
) {
    val strings = LocalAppStrings.current
    val ws = strings.weather
    val useFahrenheit = playbackSettings.weatherUseFahrenheit
    val firstFocusRequester = remember { FocusRequester() }
    var cityDialogOpen by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onRegisterRecoverFocus { runCatching { firstFocusRequester.requestFocus() }.isSuccess }
        onDispose { onRegisterRecoverFocus(null) }
    }

    LaunchedEffect(Unit) {
        if (weatherData == null && !isLoading) {
            onRefresh()
        }
    }

    val paddingH = if (isCompactWidth) 14.dp else 24.dp
    val listState = rememberLazyListState()
    val hourlyListState = rememberLazyListState()

    val exitLeftModifier = Modifier.onPreviewKeyEvent { ev ->
        if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft && !cityDialogOpen) {
            onExitLeftToSidebar()
            true
        } else {
            false
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .mouseVerticalScroll(listState),
        contentPadding = PaddingValues(horizontal = paddingH, vertical = if (isCompactWidth) 10.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (isCompactWidth) 12.dp else 16.dp)
    ) {
        // Header row: location + updated time + actions
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = EstuaryColors.AccentBright,
                        modifier = Modifier.size(if (isCompactWidth) 20.dp else 26.dp)
                    )
                    Column {
                        Text(
                            text = weatherData?.locationName
                                ?: playbackSettings.weatherCity.ifBlank { ws.title },
                            style = if (isCompactWidth) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = when {
                            weatherData != null && playbackSettings.weatherCity.isBlank() ->
                                "${ws.updatedAt(weatherData.updatedAtHm)} • ${ws.autoLocation}"
                            weatherData != null ->
                                ws.updatedAt(weatherData.updatedAtHm)
                            isLoading -> ws.loading
                            else -> ws.autoLocation
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = EstuaryColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EstuaryActionButton(
                        text = if (useFahrenheit) "°F" else "°C",
                        isPrimary = false,
                        onClick = { onToggleUnit(!useFahrenheit) },
                        modifier = Modifier
                            .focusRequester(firstFocusRequester)
                            .then(exitLeftModifier)
                    )
                    EstuaryActionButton(
                        text = if (isCompactWidth) ws.searchCityTitle else ws.changeCity,
                        isPrimary = false,
                        onClick = { cityDialogOpen = true }
                    )
                    Box(
                        modifier = Modifier
                            .size(if (isCompactWidth) 36.dp else 40.dp)
                            .clip(EstuaryShapes.Button)
                            .background(Color(0x6604121F), EstuaryShapes.Button)
                            .estuaryFocusBorder(shape = EstuaryShapes.Button, scaleOnFocus = 1.06f)
                            .clickable(enabled = !isLoading, onClick = onRefresh),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = EstuaryColors.AccentBright,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = strings.common.refresh,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        if (weatherData == null) {
            item(key = "state") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(EstuaryShapes.Panel)
                        .background(EstuaryColors.SurfaceGlass, EstuaryShapes.Panel)
                        .border(1.dp, EstuaryColors.BorderSubtle, EstuaryShapes.Panel),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = EstuaryColors.AccentBright)
                            Text(ws.loading, color = EstuaryColors.TextSecondary)
                        } else {
                            Text(
                                text = errorMessage ?: ws.loadError,
                                color = EstuaryColors.TextSecondary,
                                textAlign = TextAlign.Center
                            )
                            EstuaryActionButton(
                                text = strings.common.retry,
                                isPrimary = true,
                                onClick = onRefresh,
                                modifier = exitLeftModifier
                            )
                        }
                    }
                }
            }
        } else {
            // Hero current weather card
            item(key = "hero") {
                WeatherHeroCard(
                    data = weatherData,
                    useFahrenheit = useFahrenheit,
                    isCompactWidth = isCompactWidth
                )
            }

            // 24-hour hourly forecast strip
            if (weatherData.hourly.isNotEmpty()) {
                item(key = "hourly") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = ws.hourlyTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        HorizontalScrollRowContainer(state = hourlyListState) {
                            LazyRow(
                                state = hourlyListState,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(vertical = 4.dp, horizontal = 4.dp)
                            ) {
                                itemsIndexed(
                                    weatherData.hourly,
                                    key = { _, it -> it.timeHm + "_" + it.hour }
                                ) { index, hour ->
                                    HourlyForecastTile(
                                        hour = hour,
                                        useFahrenheit = useFahrenheit,
                                        modifier = if (index == 0) exitLeftModifier else Modifier
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 14-day forecast panel
            if (weatherData.daily.isNotEmpty()) {
                val globalMin = weatherData.daily.minOf { it.tempMinC }
                val globalMax = weatherData.daily.maxOf { it.tempMaxC }
                val weekdayNames = strings.common.weekdayNames

                item(key = "daily_header") {
                    Text(
                        text = ws.dailyTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }

                item(key = "daily_card") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(EstuaryShapes.Panel)
                            .background(EstuaryColors.SurfaceGlass, EstuaryShapes.Panel)
                            .border(1.dp, EstuaryColors.BorderSubtle, EstuaryShapes.Panel)
                            .padding(vertical = 6.dp)
                    ) {
                        weatherData.daily.forEachIndexed { index, day ->
                            DailyForecastRow(
                                day = day,
                                dayLabel = if (index == 0) {
                                    ws.todayLabel
                                } else {
                                    weekdayNames.getOrNull(day.dayOfWeekOrdinal).orEmpty()
                                },
                                globalMinC = globalMin,
                                globalMaxC = globalMax,
                                useFahrenheit = useFahrenheit,
                                isCompactWidth = isCompactWidth,
                                modifier = exitLeftModifier
                            )
                            if (index < weatherData.daily.lastIndex) {
                                HorizontalDivider(
                                    color = Color(0x1EFFFFFF),
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "attribution") {
            Text(
                text = "Open-Meteo.com",
                style = MaterialTheme.typography.labelSmall,
                color = EstuaryColors.TextSecondary.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                textAlign = TextAlign.End
            )
        }
    }

    if (cityDialogOpen) {
        WeatherCityPickerDialog(
            currentCity = playbackSettings.weatherCity,
            results = cityResults,
            isSearching = isSearchingCity,
            onSearch = onSearchCity,
            onSelectCity = { city ->
                onSelectCity(city)
                cityDialogOpen = false
            },
            onUseAutoLocation = {
                onUseAutoLocation()
                cityDialogOpen = false
            },
            onDismiss = {
                onClearCitySearch()
                cityDialogOpen = false
            }
        )
    }
}

@Composable
private fun WeatherHeroCard(
    data: WeatherData,
    useFahrenheit: Boolean,
    isCompactWidth: Boolean
) {
    val ws = LocalAppStrings.current.weather
    val condition = WeatherClient.conditionLabel(data.weatherCode, ws)
    val heroBrush = Brush.horizontalGradient(
        listOf(
            Color(0xD90A223B),
            Color(0xC20E2D4C)
        )
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(EstuaryShapes.Panel)
            .background(heroBrush, EstuaryShapes.Panel)
            .border(1.dp, EstuaryColors.BorderSubtle, EstuaryShapes.Panel)
            .padding(if (isCompactWidth) 16.dp else 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isCompactWidth) 14.dp else 20.dp)
            ) {
                Icon(
                    imageVector = WeatherClient.iconFor(data.weatherCode, data.isDay),
                    contentDescription = condition,
                    tint = WeatherClient.iconTintFor(data.weatherCode, data.isDay),
                    modifier = Modifier.size(if (isCompactWidth) 54.dp else 76.dp)
                )
                Column {
                    Text(
                        text = WeatherClient.formatTemp(data.temperatureC, useFahrenheit),
                        color = Color.White,
                        fontSize = if (isCompactWidth) 42.sp else 58.sp,
                        lineHeight = if (isCompactWidth) 44.sp else 60.sp,
                        fontWeight = FontWeight.Light
                    )
                    Text(
                        text = condition,
                        style = if (isCompactWidth) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleLarge,
                        color = EstuaryColors.AccentBright,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = ws.feelsLike(WeatherClient.formatTemp(data.apparentTempC, useFahrenheit)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = EstuaryColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${WeatherClient.formatTemp(data.todayMinC, useFahrenheit, false)}  /  ${WeatherClient.formatTemp(data.todayMaxC, useFahrenheit, false)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = EstuaryColors.TextSecondary
                )
            }
        }

        val stats = listOf(
            Triple(Icons.Rounded.WaterDrop, ws.humidityLabel, "${data.humidityPercent} %"),
            Triple(Icons.Rounded.Air, ws.windLabel, WeatherClient.formatWind(data.windSpeedKmh, useFahrenheit)),
            Triple(Icons.Rounded.Thermostat, ws.precipLabel, "${data.todayPrecipProb} %"),
            Triple(Icons.Rounded.WbSunny, ws.uvLabel, data.todayUvMax.roundToInt().toString()),
            Triple(Icons.Rounded.WbTwilight, ws.sunriseLabel, data.sunriseHm.ifBlank { "—" }),
            Triple(Icons.Rounded.WbTwilight, ws.sunsetLabel, data.sunsetHm.ifBlank { "—" })
        )

        if (isCompactWidth) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                stats.chunked(3).forEach { rowStats ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowStats.forEach { (icon, label, value) ->
                            WeatherStatTile(icon, label, value, Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                stats.forEach { (icon, label, value) ->
                    WeatherStatTile(icon, label, value, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun WeatherStatTile(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0x40020B14))
            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = EstuaryColors.AccentBright,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = EstuaryColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1
        )
    }
}

@Composable
private fun HourlyForecastTile(
    hour: HourlyForecast,
    useFahrenheit: Boolean,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .width(82.dp)
            .clip(shape)
            .background(EstuaryColors.SurfaceGlass, shape)
            .border(1.dp, EstuaryColors.BorderSubtle, shape)
            .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.05f, addFocusable = true)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = hour.timeHm,
            style = MaterialTheme.typography.labelMedium,
            color = EstuaryColors.TextSecondary,
            maxLines = 1
        )
        Icon(
            imageVector = WeatherClient.iconFor(hour.weatherCode, hour.isDay),
            contentDescription = null,
            tint = WeatherClient.iconTintFor(hour.weatherCode, hour.isDay),
            modifier = Modifier.size(26.dp)
        )
        Text(
            text = WeatherClient.formatTemp(hour.tempC, useFahrenheit, includeUnit = false),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
        Text(
            text = if (hour.precipProbability > 0) "${hour.precipProbability}%" else "",
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF4FC3F7),
            maxLines = 1
        )
    }
}

@Composable
private fun DailyForecastRow(
    day: DailyForecast,
    dayLabel: String,
    globalMinC: Double,
    globalMaxC: Double,
    useFahrenheit: Boolean,
    isCompactWidth: Boolean,
    modifier: Modifier = Modifier
) {
    val ws = LocalAppStrings.current.weather
    val condition = WeatherClient.conditionLabel(day.weatherCode, ws)
    val span = (globalMaxC - globalMinC).coerceAtLeast(1.0)
    val startFraction = ((day.tempMinC - globalMinC) / span).toFloat().coerceIn(0f, 1f)
    val endFraction = ((day.tempMaxC - globalMinC) / span).toFloat().coerceIn(startFraction + 0.04f, 1f)
    val shape = RoundedCornerShape(10.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(shape)
            .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.01f, addFocusable = true)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isCompactWidth) 8.dp else 14.dp)
    ) {
        // Day + date
        Column(modifier = Modifier.width(if (isCompactWidth) 74.dp else 128.dp)) {
            Text(
                text = dayLabel,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${day.dayNum}. ${day.monthNum}.",
                style = MaterialTheme.typography.labelSmall,
                color = EstuaryColors.TextSecondary
            )
        }

        // Weather icon + condition text
        Icon(
            imageVector = WeatherClient.iconFor(day.weatherCode, isDay = true),
            contentDescription = condition,
            tint = WeatherClient.iconTintFor(day.weatherCode, isDay = true),
            modifier = Modifier.size(26.dp)
        )
        if (!isCompactWidth) {
            Text(
                text = condition,
                style = MaterialTheme.typography.bodyMedium,
                color = EstuaryColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(0.7f)
            )
        }

        // Precipitation probability
        Box(modifier = Modifier.width(if (isCompactWidth) 42.dp else 56.dp), contentAlignment = Alignment.CenterEnd) {
            if (day.precipProbability > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WaterDrop,
                        contentDescription = null,
                        tint = Color(0xFF4FC3F7),
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "${day.precipProbability}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF81D4FA),
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Min temp
        Text(
            text = WeatherClient.formatTemp(day.tempMinC, useFahrenheit, includeUnit = false),
            style = MaterialTheme.typography.bodyMedium,
            color = EstuaryColors.TextSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.width(if (isCompactWidth) 34.dp else 42.dp)
        )

        // Visual temperature range bar
        Box(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0x28FFFFFF))
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                if (startFraction > 0f) {
                    Spacer(modifier = Modifier.weight(startFraction))
                }
                Box(
                    modifier = Modifier
                        .weight((endFraction - startFraction).coerceAtLeast(0.04f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF4FC3F7), Color(0xFFFFD54F), Color(0xFFFF8A65))
                            )
                        )
                )
                val trailing = (1f - endFraction).coerceAtLeast(0f)
                if (trailing > 0f) {
                    Spacer(modifier = Modifier.weight(trailing))
                }
            }
        }

        // Max temp
        Text(
            text = WeatherClient.formatTemp(day.tempMaxC, useFahrenheit, includeUnit = false),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            textAlign = TextAlign.End,
            modifier = Modifier.width(if (isCompactWidth) 34.dp else 42.dp)
        )
    }
}

@Composable
fun WeatherCityPickerDialog(
    currentCity: String,
    results: List<GeocodingCity>,
    isSearching: Boolean,
    onSearch: (String) -> Unit,
    onSelectCity: (GeocodingCity) -> Unit,
    onUseAutoLocation: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val ws = strings.weather
    var query by remember { mutableStateOf(currentCity) }

    LaunchedEffect(query) {
        delay(350)
        onSearch(query)
    }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EstuaryColors.SidebarBackground,
        shape = EstuaryShapes.Dialog,
        title = {
            Text(
                text = ws.searchCityTitle,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(ws.searchCityPlaceholder) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EstuaryColors.AccentBright,
                        unfocusedBorderColor = EstuaryColors.BorderSubtle,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = EstuaryColors.AccentBright
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // Reset to automatic IP geolocation
                val rowShape = RoundedCornerShape(10.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(rowShape)
                        .background(
                            if (currentCity.isBlank()) EstuaryColors.Accent.copy(alpha = 0.25f) else Color(0x33FFFFFF),
                            rowShape
                        )
                        .estuaryFocusBorder(shape = rowShape, scaleOnFocus = 1.01f)
                        .clickable(onClick = onUseAutoLocation)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = null,
                        tint = EstuaryColors.AccentBright,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(ws.autoLocation, color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(ws.autoLocationSubtitle, style = MaterialTheme.typography.labelSmall, color = EstuaryColors.TextSecondary)
                    }
                }

                if (isSearching) {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = EstuaryColors.AccentBright, modifier = Modifier.size(24.dp))
                    }
                } else if (results.isNotEmpty()) {
                    val resultsScrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .mouseVerticalScroll(resultsScrollState)
                            .verticalScroll(resultsScrollState),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        results.forEach { city ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(rowShape)
                                    .background(Color(0x26FFFFFF), rowShape)
                                    .estuaryFocusBorder(shape = rowShape, scaleOnFocus = 1.01f)
                                    .clickable { onSelectCity(city) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = EstuaryColors.AccentBright,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = city.displayLabel,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else if (query.trim().length >= 2) {
                    Text(
                        text = ws.noCitiesFound,
                        color = EstuaryColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
            }
        },
        confirmButton = {
            EstuaryActionButton(
                text = strings.common.close,
                isPrimary = false,
                onClick = onDismiss
            )
        }
    )
}
