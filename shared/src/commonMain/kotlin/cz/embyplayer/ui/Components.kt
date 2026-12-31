package cz.embyplayer.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import cz.embyplayer.weather.WeatherClient
import cz.embyplayer.weather.WeatherData
import kotlin.math.abs
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import cz.embyplayer.i18n.LocalAppStrings
import cz.embyplayer.model.EmbyItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class HdrBadgeStyle(
    val containerColor: Color,
    val contentColor: Color,
    val borderColor: Color
)

fun hdrBadgeStyle(label: String, compactSurface: Boolean = false): HdrBadgeStyle {
    val isDolbyVision = label.contains("DV", ignoreCase = true) || label.contains("DOVI", ignoreCase = true)
    return if (isDolbyVision) {
        HdrBadgeStyle(
            containerColor = if (compactSurface) Color(0xD93A185F) else Color(0x389D4EDD),
            contentColor = Color(0xFFE3B8FF),
            borderColor = Color(0x99C77DFF)
        )
    } else {
        HdrBadgeStyle(
            containerColor = if (compactSurface) Color(0xD9342504) else EstuaryColors.Gold.copy(alpha = 0.2f),
            contentColor = EstuaryColors.Gold,
            borderColor = EstuaryColors.Gold.copy(alpha = if (compactSurface) 0.72f else 0.55f)
        )
    }
}

@Composable
fun EstuaryBadge(
    text: String,
    containerColor: Color = EstuaryColors.SurfaceElevated,
    contentColor: Color = EstuaryColors.TextPrimary,
    borderColor: Color = EstuaryColors.SoftWhiteBorder
) {
    Surface(
        color = containerColor,
        shape = EstuaryShapes.Badge,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Text(
            text = text,
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun KodiClockText(
    clockText: String,
    compact: Boolean = false,
    dateText: String = "",
    weather: WeatherData? = null,
    useFahrenheit: Boolean = false,
    showClock: Boolean = true,
    showDate: Boolean = true,
    showWeather: Boolean = true,
    onWeatherClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val hasClock = showClock && clockText.isNotBlank()
    val hasDate = showDate && dateText.isNotBlank()
    val hasWeather = showWeather && weather != null
    if (!hasClock && !hasDate && !hasWeather) return

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)
    ) {
        if (hasWeather && weather != null) {
            val shape = RoundedCornerShape(10.dp)
            Row(
                modifier = Modifier
                    .clip(shape)
                    .then(
                        if (onWeatherClick != null) {
                            Modifier
                                .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.04f)
                                .clickable(onClick = onWeatherClick)
                                .padding(horizontal = if (compact) 4.dp else 8.dp, vertical = 4.dp)
                        } else {
                            Modifier.padding(horizontal = if (compact) 2.dp else 4.dp, vertical = 2.dp)
                        }
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp)
            ) {
                Icon(
                    imageVector = WeatherClient.iconFor(weather.weatherCode, weather.isDay),
                    contentDescription = null,
                    tint = WeatherClient.iconTintFor(weather.weatherCode, weather.isDay),
                    modifier = Modifier.size(if (compact) 16.dp else 24.dp)
                )
                Text(
                    text = WeatherClient.formatTemp(weather.temperatureC, useFahrenheit),
                    color = Color.White,
                    fontSize = if (compact) 13.sp else 19.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        if (hasWeather && (hasClock || hasDate)) {
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(if (compact) 18.dp else 30.dp)
                    .background(Color(0x38FFFFFF))
            )
        }

        if (hasClock || hasDate) {
            Column(horizontalAlignment = Alignment.End) {
                if (hasClock) {
                    Text(
                        text = clockText,
                        color = Color.White,
                        fontSize = if (compact) 19.sp else if (hasDate) 29.sp else 36.sp,
                        lineHeight = if (compact) 20.sp else if (hasDate) 30.sp else 38.sp,
                        fontWeight = FontWeight.Light,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (hasDate && !compact) {
                    Text(
                        text = dateText,
                        color = EstuaryColors.TextSecondary,
                        fontSize = if (hasClock) 11.sp else 15.sp,
                        fontWeight = if (hasClock) FontWeight.Normal else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

val LocalIsTv = compositionLocalOf { false }
val LocalIsDesktop = compositionLocalOf { false }

internal object ContextMenuGuard {
    private var openedByLongPress = false
    var isConfirmStillHeld = false
        private set

    fun markOpenedByLongPress() {
        openedByLongPress = true
        isConfirmStillHeld = true
    }

    fun consumeOpenedByLongPress(): Boolean {
        val was = openedByLongPress
        openedByLongPress = false
        return was
    }

    fun clear() {
        openedByLongPress = false
        isConfirmStillHeld = false
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.kodiItemInteraction(
    onClick: () -> Unit,
    onContextMenu: () -> Unit,
    onPointerClick: (() -> Unit)? = null
): Modifier {
    val isTv = LocalIsTv.current
    val scope = rememberCoroutineScope()
    var longPressConsumed by remember { mutableStateOf(false) }
    var isEnterHeld by remember { mutableStateOf(false) }
    var holdJob by remember { mutableStateOf<Job?>(null) }
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnPointerClick by rememberUpdatedState(onPointerClick ?: onClick)
    val latestOnContextMenu by rememberUpdatedState(onContextMenu)

    DisposableEffect(Unit) {
        onDispose {
            holdJob?.cancel()
            holdJob = null
        }
    }

    return this
        .onFocusChanged { state ->
            if (!state.isFocused && !state.hasFocus) {
                holdJob?.cancel()
                holdJob = null
                isEnterHeld = false
                longPressConsumed = false
            }
        }
        .then(
            if (!isTv) {
                Modifier
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                    event.changes.forEach { it.consume() }
                                    ContextMenuGuard.clear()
                                    latestOnContextMenu()
                                }
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        val maxSlop = (viewConfiguration.touchSlop * 0.8f).coerceAtLeast(8f)
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            if (currentEvent.buttons.isSecondaryPressed) {
                                return@awaitEachGesture
                            }
                            if (down.isConsumed || (down.type != PointerType.Touch && down.type != PointerType.Mouse)) {
                                return@awaitEachGesture
                            }
                            val pointerId = down.id
                            val startPos = down.position
                            var aborted = false
                            // Watch on Initial pass so combinedClickable's Main-pass down.consume()
                            // does not immediately abort the gesture, while still blocking fling-stop
                            // and scrolling (ancestor consumption, movement > maxSlop, or multi-touch).
                            val waitResult = withTimeoutOrNull(650L) {
                                while (true) {
                                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == pointerId }
                                    if (change == null || !change.pressed || change.isConsumed ||
                                        event.changes.count { it.pressed } > 1 ||
                                        (change.position - startPos).getDistance() > maxSlop
                                    ) {
                                        aborted = true
                                        return@withTimeoutOrNull true
                                    }
                                }
                            }
                            if (!aborted && waitResult == null) {
                                longPressConsumed = true
                                ContextMenuGuard.clear()
                                latestOnContextMenu()
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                        change.consume()
                                        if (!change.pressed) break
                                    }
                                } finally {
                                    longPressConsumed = false
                                }
                            }
                        }
                    }
            } else {
                Modifier
            }
        )
        .onPreviewKeyEvent { keyEvent ->
            val key = keyEvent.key
            when (keyEvent.type) {
                KeyEventType.KeyDown -> {
                    when (key) {
                        Key.Menu, Key.Info -> {
                            ContextMenuGuard.clear()
                            latestOnContextMenu()
                            true
                        }
                        Key.Enter, Key.NumPadEnter, Key.DirectionCenter -> {
                            if (longPressConsumed || isEnterHeld) {
                                true
                            } else {
                                isEnterHeld = true
                                holdJob?.cancel()
                                holdJob = scope.launch {
                                    delay(550L)
                                    if (isEnterHeld && !longPressConsumed) {
                                        longPressConsumed = true
                                        ContextMenuGuard.markOpenedByLongPress()
                                        latestOnContextMenu()
                                    }
                                }
                                true
                            }
                        }
                        else -> false
                    }
                }
                KeyEventType.KeyUp -> {
                    if (key == Key.Enter || key == Key.NumPadEnter || key == Key.DirectionCenter) {
                        holdJob?.cancel()
                        holdJob = null
                        val wasHeld = isEnterHeld
                        isEnterHeld = false
                        if (longPressConsumed) {
                            longPressConsumed = false
                            ContextMenuGuard.clear()
                            true
                        } else if (wasHeld) {
                            latestOnClick()
                            true
                        } else {
                            false
                        }
                    } else {
                        false
                    }
                }
                else -> false
            }
        }
        .combinedClickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = {
                if (longPressConsumed) {
                    longPressConsumed = false
                } else {
                    latestOnPointerClick()
                }
            },
            onLongClick = if (isTv) {
                {
                    longPressConsumed = true
                    ContextMenuGuard.markOpenedByLongPress()
                    latestOnContextMenu()
                }
            } else {
                null
            }
        )
}

@Composable
fun KodiHomeTile(
    item: EmbyItem,
    imageUrl: String?,
    tileWidth: Dp = 232.dp,
    onClick: () -> Unit,
    onContextMenu: () -> Unit = {},
    onFocus: () -> Unit,
    modifier: Modifier = Modifier
) {
    var hasFocus by remember { mutableStateOf(false) }
    val summary = remember(item.id, item.mediaSources) { item.primaryMediaSummary() }
    val cardShape = EstuaryShapes.Card
    val footerBrush = if (hasFocus) {
        Brush.horizontalGradient(
            listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
        )
    } else {
        Brush.verticalGradient(
            listOf(Color(0xE0071C30), Color(0xEE041322))
        )
    }
    val borderBrush = if (hasFocus) {
        Brush.verticalGradient(
            listOf(Color(0xCC6CE4FF), EstuaryColors.AccentBright)
        )
    } else {
        Brush.verticalGradient(
            listOf(EstuaryColors.SurfaceTopHighlight, Color(0x14FFFFFF))
        )
    }
    val borderWidth = if (hasFocus) 2.dp else 1.dp

    Column(
        modifier = modifier
            .width(tileWidth)
            .onFocusChanged { state ->
                val now = state.isFocused || state.hasFocus
                if (hasFocus != now) {
                    hasFocus = now
                    if (now) onFocus()
                }
            }
            .graphicsLayer {
                val scale = if (hasFocus) 1.035f else 1f
                scaleX = scale
                scaleY = scale
                shadowElevation = if (hasFocus) 14.dp.toPx() else 4.dp.toPx()
                shape = cardShape
                clip = true
            }
            .background(EstuaryColors.CardBackgroundBottom, cardShape)
            .border(borderWidth, borderBrush, cardShape)
            .kodiItemInteraction(onClick = onClick, onContextMenu = onContextMenu)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(EstuaryColors.SurfaceElevated)
        ) {
            if (imageUrl != null) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Movie,
                    contentDescription = null,
                    tint = EstuaryColors.TextSecondary,
                    modifier = Modifier
                        .size(34.dp)
                        .align(Alignment.Center)
                )
            }

            // Bottom-left watched / progress eye indicator (Kodi style)
            if (item.userData?.played == true || item.playedPercentage > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .size(18.dp)
                        .background(Color(0xB3000000), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (item.userData?.played == true) Icons.Default.Check else Icons.Default.Visibility,
                        contentDescription = null,
                        tint = if (item.userData?.played == true) EstuaryColors.AccentBright else Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }

            // Bottom-right Kodi mini media flags inside thumbnail (e.g. DV, HDR10, UHD, 1080)
            val miniFlags = remember(summary) {
                buildList {
                    summary?.hdrLabel?.let { add(it to true) }
                    summary?.shortResolutionLabel?.let { add(it to false) }
                }
            }
            if (miniFlags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    miniFlags.forEach { (flag, isHdr) ->
                        val style = if (isHdr) hdrBadgeStyle(flag, compactSurface = true) else null
                        Box(
                            modifier = Modifier
                                .background(style?.containerColor ?: Color(0xCC04121F), RoundedCornerShape(5.dp))
                                .border(1.dp, style?.borderColor ?: Color(0x48FFFFFF), RoundedCornerShape(5.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = flag,
                                color = style?.contentColor ?: Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            if (item.playedPercentage > 0.01f) {
                LinearProgressIndicator(
                    progress = { item.playedPercentage },
                    color = EstuaryColors.AccentBright,
                    trackColor = Color(0x80000000),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomCenter)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(footerBrush)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val line1 = remember(item.id, item.type, item.seriesName, item.name) {
                when {
                    item.type == "Episode" && !item.seriesName.isNullOrBlank() -> item.seriesName
                    else -> item.name
                }
            }
            val common = LocalAppStrings.current.common
            val line2 = remember(
                item.id,
                item.type,
                item.parentIndexNumber,
                item.indexNumber,
                item.name,
                item.recursiveItemCount,
                item.childCount,
                item.productionYear,
                item.albumArtist,
                common
            ) {
                when {
                    item.type == "Episode" -> {
                        val s = item.parentIndexNumber ?: 0
                        val e = item.indexNumber ?: 0
                        "${s}x$e: ${item.name}"
                    }
                    item.type == "Series" -> {
                        val count = item.recursiveItemCount ?: item.childCount
                        if (count != null && count > 0) common.episodesCount(count) else (item.productionYear?.toString() ?: common.seriesLabel)
                    }
                    item.productionYear != null -> item.productionYear.toString()
                    !item.albumArtist.isNullOrBlank() -> item.albumArtist
                    else -> item.type
                }
            }
            Text(
                text = line1,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = line2,
                color = if (hasFocus) Color.White else EstuaryColors.TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun KodiPosterFrame(
    item: EmbyItem,
    posterUrl: String?,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val summary = remember(item.id, item.mediaSources) { item.primaryMediaSummary() }
    val bannerLabel = remember(item.id, item.type, item.indexNumber, item.name, summary) {
        when {
            item.type.equals("Series", ignoreCase = true) -> "TV Series"
            item.type.equals("Season", ignoreCase = true) -> {
                item.indexNumber?.let { "Season $it" } ?: item.name
            }
            item.type.equals("MusicAlbum", ignoreCase = true) -> "Album"
            summary?.resolutionLabel?.contains("4K") == true -> "4K UHD"
            summary?.resolutionLabel != null -> "HD"
            else -> "HD"
        }
    }

    val bannerHdrLabel = remember(item.id, item.type, summary) {
        if (item.type.equals("Series", ignoreCase = true) ||
            item.type.equals("Season", ignoreCase = true) ||
            item.type.equals("MusicAlbum", ignoreCase = true)
        ) {
            null
        } else {
            summary?.hdrLabel
        }
    }

    val posterShape = EstuaryShapes.Poster
    val headerBrush = Brush.horizontalGradient(
        listOf(EstuaryColors.BannerGradientStart, EstuaryColors.BannerGradientEnd)
    )
    val frameBorderBrush = Brush.verticalGradient(
        listOf(Color(0x66A8DEFF), EstuaryColors.BannerBlue.copy(alpha = 0.85f))
    )

    Column(
        modifier = modifier
            .graphicsLayer {
                shadowElevation = (if (compact) 10.dp else 18.dp).toPx()
                shape = posterShape
                clip = true
            }
            .background(Color(0xFF04111D), posterShape)
            .border(if (compact) 1.5.dp else 2.dp, frameBorderBrush, posterShape)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerBrush)
                .padding(vertical = if (compact) 5.dp else 8.dp, horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = bannerLabel,
                    color = Color.White,
                    fontSize = if (compact) 13.sp else if (bannerHdrLabel != null) 15.sp else 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (bannerHdrLabel != null) {
                    val style = hdrBadgeStyle(bannerHdrLabel, compactSurface = true)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(style.containerColor)
                            .border(1.dp, style.borderColor, RoundedCornerShape(4.dp))
                            .padding(horizontal = if (compact) 4.dp else 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = bannerHdrLabel,
                            color = style.contentColor,
                            fontSize = if (compact) 9.sp else 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(if (item.type == "MusicAlbum") 1f else 2f / 3f)
                .background(EstuaryColors.SurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Crossfade(
                targetState = posterUrl,
                animationSpec = tween(durationMillis = 220),
                modifier = Modifier.fillMaxSize()
            ) { url ->
                if (url != null) {
                    AsyncImage(
                        model = url,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Movie,
                            contentDescription = null,
                            tint = EstuaryColors.TextSecondary,
                            modifier = Modifier.size(if (compact) 34.dp else 48.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KodiMediaFlagsBar(
    item: EmbyItem,
    singleLine: Boolean = false,
    modifier: Modifier = Modifier
) {
    val summary = remember(item.id, item.mediaSources) { item.primaryMediaSummary() }
    val dateLabel = remember(item.id, item.premiereDate, item.productionYear) { item.formattedPremiereDate() }
    val durationLabel = remember(item.id, item.runTimeTicks) {
        if (item.durationMs > 0L) formatKodiFlagDurationMs(item.durationMs) else null
    }

    val flags = remember(summary, durationLabel) {
        buildList {
            durationLabel?.let { add(it to false) }
            summary?.videoCodec?.let { add(it to false) }
            summary?.resolutionLabel?.let { add(it to false) }
            summary?.hdrLabel?.let { add(it to true) }
            summary?.aspectRatio?.let { add(it to false) }
            summary?.audioCodec?.let { add(it to false) }
            summary?.audioChannels?.let { add(it to false) }
        }
    }

    if (dateLabel == null && flags.isEmpty()) return

    val content: @Composable () -> Unit = {
        if (dateLabel != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(end = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = dateLabel,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        flags.forEach { (flag, isHdr) ->
            val style = if (isHdr) hdrBadgeStyle(flag, compactSurface = true) else null
            Box(
                modifier = Modifier
                    .clip(EstuaryShapes.Badge)
                    .background(style?.containerColor ?: Color(0xB3071C30))
                    .border(BorderStroke(1.dp, style?.borderColor ?: Color(0x55A8D8FF)), EstuaryShapes.Badge)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = flag,
                    color = style?.contentColor ?: Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }

    if (singleLine) {
        val scrollState = rememberScrollState()
        Row(
            modifier = modifier.horizontalScroll(scrollState),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            content()
        }
    } else {
        FlowRow(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            content()
        }
    }
}

@Composable
fun EstuaryMediaCard(
    item: EmbyItem,
    imageUrl: String?,
    isLandscape: Boolean,
    cardWidth: Dp = if (isLandscape) 250.dp else 148.dp,
    onClick: () -> Unit,
    onFocus: () -> Unit
) {
    val shape = EstuaryShapes.Card
    val aspect = if (isLandscape) 16f / 9f else 2f / 3f
    val summary = item.primaryMediaSummary()

    Column(
        modifier = Modifier
            .width(cardWidth)
            .graphicsLayer {
                shadowElevation = 5.dp.toPx()
                this.shape = shape
                clip = true
            }
            .estuaryFocusBorder(shape = shape, onFocused = onFocus)
            .background(
                Brush.verticalGradient(
                    listOf(EstuaryColors.CardBackgroundTop, EstuaryColors.CardBackgroundBottom)
                )
            )
            .combinedClickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
                .background(EstuaryColors.SurfaceElevated)
        ) {
            if (imageUrl != null) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Movie,
                    contentDescription = null,
                    tint = EstuaryColors.TextSecondary,
                    modifier = Modifier
                        .size(40.dp)
                        .align(Alignment.Center)
                )
            }

            val topBadges = remember(summary) {
                val hdr = summary?.hdrLabel
                val res = if (hdr != null) summary.shortResolutionLabel else summary?.resolutionLabel
                buildList {
                    if (res != null) {
                        add(res to false)
                    } else if (summary?.audioCodec != null && hdr == null) {
                        add(summary.audioCodec to false)
                    }
                    hdr?.let { add(it to true) }
                }
            }
            if (topBadges.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    topBadges.forEach { (label, isHdr) ->
                        val style = if (isHdr) hdrBadgeStyle(label, compactSurface = true) else null
                        Box(
                            modifier = Modifier
                                .background(style?.containerColor ?: Color(0xCC04121F), RoundedCornerShape(5.dp))
                                .border(1.dp, style?.borderColor ?: Color(0x40FFFFFF), RoundedCornerShape(5.dp))
                                .padding(horizontal = if (isHdr) 5.dp else 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = label,
                                color = style?.contentColor ?: EstuaryColors.AccentBright,
                                fontSize = if (isHdr) 9.sp else 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            if (item.userData?.played == true) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .background(EstuaryColors.Accent, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Shlédnuto",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            if (item.playedPercentage > 0.01f) {
                LinearProgressIndicator(
                    progress = { item.playedPercentage },
                    color = EstuaryColors.AccentBright,
                    trackColor = Color(0x66000000),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .align(Alignment.BottomCenter)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp)
        ) {
            val primaryTitle = if (item.type == "Episode" && !item.seriesName.isNullOrBlank()) {
                item.seriesName
            } else {
                item.name
            }
            Text(
                text = primaryTitle,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = EstuaryColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val subtitle = when {
                item.type == "Episode" -> {
                    val s = item.parentIndexNumber ?: 0
                    val e = item.indexNumber ?: 0
                    "${s}x${e.toString().padStart(2, '0')} • ${item.name}"
                }
                item.productionYear != null -> {
                    val rating = item.communityRating?.let { " • ★ ${((it * 10).toInt() / 10.0)}" } ?: ""
                    "${item.productionYear}$rating"
                }
                !item.albumArtist.isNullOrBlank() -> item.albumArtist
                else -> item.type
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = EstuaryColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun EstuaryActionButton(
    text: String,
    isPrimary: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = EstuaryShapes.Button
    val bgBrush = when {
        hasFocus -> Brush.horizontalGradient(
            listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
        )
        isPrimary -> Brush.horizontalGradient(
            listOf(EstuaryColors.AccentGradientStart.copy(alpha = 0.72f), EstuaryColors.AccentGradientEnd.copy(alpha = 0.72f))
        )
        else -> Brush.verticalGradient(
            listOf(EstuaryColors.SurfaceElevated, Color(0xFF0A2035))
        )
    }
    Box(
        modifier = modifier
            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
            .graphicsLayer {
                val s = if (hasFocus) 1.05f else 1f
                scaleX = s
                scaleY = s
                shadowElevation = if (hasFocus) 12.dp.toPx() else 3.dp.toPx()
                this.shape = shape
                clip = true
            }
            .background(bgBrush, shape)
            .border(
                width = if (hasFocus) 2.dp else 1.dp,
                color = if (hasFocus) EstuaryColors.AccentBright else EstuaryColors.SoftWhiteBorder,
                shape = shape
            )
            .combinedClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (leadingIcon != null) leadingIcon()
            Text(
                text = text,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun EstuaryBackButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    iconSize: Dp = 18.dp,
    onFocused: (() -> Unit)? = null,
    onExitLeft: (() -> Unit)? = null
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = EstuaryShapes.Badge
    val bgBrush = if (hasFocus) {
        Brush.horizontalGradient(
            listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
        )
    } else {
        Brush.verticalGradient(
            listOf(Color(0xC00A243D), Color(0xCC061727))
        )
    }
    Box(
        modifier = modifier
            .size(size)
            .onFocusChanged {
                val focusedNow = it.isFocused || it.hasFocus
                hasFocus = focusedNow
                if (focusedNow) onFocused?.invoke()
            }
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft && onExitLeft != null) {
                    onExitLeft()
                    true
                } else {
                    false
                }
            }
            .zIndex(if (hasFocus) 2f else 0f)
            .graphicsLayer {
                val s = if (hasFocus) 1.08f else 1f
                scaleX = s
                scaleY = s
                shadowElevation = if (hasFocus) 10.dp.toPx() else 2.dp.toPx()
                this.shape = shape
                clip = true
            }
            .background(bgBrush, shape)
            .border(
                width = if (hasFocus) 1.5.dp else 1.dp,
                color = if (hasFocus) EstuaryColors.AccentBright else EstuaryColors.SoftWhiteBorder,
                shape = shape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = contentDescription,
            tint = if (hasFocus) Color.White else EstuaryColors.AccentBright,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun EstuaryFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    selectedContainerColor: Color = EstuaryColors.Accent,
    selectedLabelColor: Color = Color.White,
    containerColor: Color = EstuaryColors.SurfaceElevated,
    labelColor: Color = EstuaryColors.TextSecondary
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = EstuaryShapes.Chip
    val bgColor = if (selected) selectedContainerColor else containerColor
    val fgColor = when {
        hasFocus && !selected -> Color.White
        selected -> selectedLabelColor
        else -> labelColor
    }
    val borderColor = when {
        hasFocus -> EstuaryColors.AccentBright
        selected -> selectedLabelColor.copy(alpha = 0.45f)
        else -> EstuaryColors.SoftWhiteBorder
    }
    Box(
        modifier = modifier
            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
            .graphicsLayer {
                val s = if (hasFocus) 1.04f else 1f
                scaleX = s
                scaleY = s
                shadowElevation = if (hasFocus) 8.dp.toPx() else 2.dp.toPx()
                this.shape = shape
                clip = true
            }
            .background(bgColor, shape)
            .border(
                width = if (hasFocus) 2.dp else 1.dp,
                color = borderColor,
                shape = shape
            )
            .combinedClickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fgColor,
            fontSize = 13.sp,
            fontWeight = if (selected || hasFocus) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun AutoScrollingVerticalBox(
    resetKey: Any?,
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    initialPauseMs: Long = 3200L,
    endPauseMs: Long = 2400L,
    pixelsPerSecond: Float = 26f,
    content: @Composable ColumnScope.() -> Unit
) {
    val scrollState = rememberScrollState()

    LaunchedEffect(resetKey) {
        scrollState.scrollTo(0)
    }

    LaunchedEffect(resetKey, scrollState.maxValue) {
        val maxVal = scrollState.maxValue
        if (maxVal <= 8) return@LaunchedEffect
        delay(initialPauseMs)
        while (isActive) {
            while (scrollState.isScrollInProgress) {
                delay(400L)
            }
            val currentMax = scrollState.maxValue
            if (currentMax <= 8) break
            val remaining = (currentMax - scrollState.value).coerceAtLeast(0)
            if (remaining > 0) {
                val durationMs = ((remaining / pixelsPerSecond) * 1000f).toInt().coerceIn(2200, 60000)
                scrollState.animateScrollTo(
                    currentMax,
                    animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
                )
            }
            delay(endPauseMs)
            while (scrollState.isScrollInProgress) {
                delay(400L)
            }
            scrollState.animateScrollTo(
                0,
                animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
            )
            delay(initialPauseMs)
        }
    }

    Column(
        modifier = modifier
            .clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val fadeHeightPx = 18.dp.toPx().coerceAtMost(size.height * 0.2f)
                if (fadeHeightPx > 1f && scrollState.maxValue > 8) {
                    val topFade = scrollState.value > 2
                    val bottomFade = scrollState.value < scrollState.maxValue - 2
                    if (topFade || bottomFade) {
                        val topFrac = (fadeHeightPx / size.height).coerceIn(0.02f, 0.22f)
                        val bottomFrac = (1f - topFrac).coerceIn(0.78f, 0.98f)
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to if (topFade) Color.Transparent else Color.Black,
                                topFrac to Color.Black,
                                bottomFrac to Color.Black,
                                1f to if (bottomFade) Color.Transparent else Color.Black
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
                }
            }
            .mouseVerticalScroll(scrollState)
            .verticalScroll(scrollState),
        verticalArrangement = verticalArrangement,
        content = content
    )
}

@Composable
fun AutoScrollingOverviewText(
    text: String,
    resetKey: Any?,
    modifier: Modifier = Modifier,
    color: Color = EstuaryColors.TextSecondary,
    fontSize: TextUnit = 14.sp,
    lineHeight: TextUnit = 20.sp,
    maxHeight: Dp = 155.dp
) {
    AutoScrollingVerticalBox(
        resetKey = resetKey ?: text,
        modifier = modifier.heightIn(max = maxHeight)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = fontSize,
            lineHeight = lineHeight
        )
    }
}

/**
 * Keeps non-focusable headers/plots above the topmost focusable row reachable on TV D-pad.
 * Waits one frame after focus enters from below so Compose's built-in BringIntoView doesn't
 * cancel or override the scroll back to top.
 */
fun Modifier.revealTopOnFocus(
    scrollState: ScrollState,
    consumeUpWhileScrolled: Boolean = false
): Modifier = composed {
    val scope = rememberCoroutineScope()
    var hadFocus by remember { mutableStateOf(false) }
    this
        .onFocusChanged { state ->
            val hasFocus = state.hasFocus
            if (hasFocus && !hadFocus && scrollState.value > 0) {
                scope.launch {
                    withFrameNanos { }
                    if (scrollState.value > 0) {
                        scrollState.animateScrollTo(0)
                    }
                }
            }
            hadFocus = hasFocus
        }
        .then(
            if (consumeUpWhileScrolled) {
                Modifier.onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown &&
                        ev.key == Key.DirectionUp &&
                        scrollState.value > 0
                    ) {
                        scope.launch { scrollState.animateScrollTo(0) }
                        true
                    } else {
                        false
                    }
                }
            } else {
                Modifier
            }
        )
}

/**
 * LazyColumn counterpart to [revealTopOnFocus] so returning focus to the header action row
 * scrolls back to item 0 offset 0 and reveals the poster, title, badges, and plot above it.
 */
fun Modifier.revealTopOnFocus(
    listState: LazyListState,
    consumeUpWhileScrolled: Boolean = false
): Modifier = composed {
    val scope = rememberCoroutineScope()
    var hadFocus by remember { mutableStateOf(false) }
    this
        .onFocusChanged { state ->
            val hasFocus = state.hasFocus
            val isScrolled = listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
            if (hasFocus && !hadFocus && isScrolled) {
                scope.launch {
                    withFrameNanos { }
                    if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                        listState.animateScrollToItem(0, 0)
                    }
                }
            }
            hadFocus = hasFocus
        }
        .then(
            if (consumeUpWhileScrolled) {
                Modifier.onPreviewKeyEvent { ev ->
                    val isScrolled = listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
                    if (ev.type == KeyEventType.KeyDown &&
                        ev.key == Key.DirectionUp &&
                        isScrolled
                    ) {
                        scope.launch { listState.animateScrollToItem(0, 0) }
                        true
                    } else {
                        false
                    }
                }
            } else {
                Modifier
            }
        )
}

/**
 * Enables primary-button drag scrolling with native fling physics on any [ScrollableState]
 * ([ScrollState], [LazyListState], [androidx.compose.foundation.lazy.grid.LazyGridState]).
 *
 * Needed on Compose Desktop (Linux/XWayland/RPi/Windows) where single-finger touchscreens
 * are delivered as [PointerType.Mouse] events and Compose Foundation disables mouse drag-scrolling
 * by default. Real [PointerType.Touch] pointers are ignored so native touch scrolling stays untouched.
 */
private fun Modifier.mouseDragScroll(
    scrollState: ScrollableState,
    horizontal: Boolean
): Modifier = composed {
    val flingBehavior = ScrollableDefaults.flingBehavior()
    val scope = rememberCoroutineScope()
    val flingJob = remember(scrollState) { arrayOfNulls<Job>(1) }
    this.pointerInput(scrollState, horizontal) {
        val touchSlop = viewConfiguration.touchSlop.coerceAtLeast(8f)
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.type != PointerType.Mouse ||
                !currentEvent.buttons.isPrimaryPressed ||
                currentEvent.buttons.isSecondaryPressed
            ) {
                return@awaitEachGesture
            }
            if (!scrollState.canScrollForward && !scrollState.canScrollBackward) {
                return@awaitEachGesture
            }
            flingJob[0]?.cancel()
            val pointerId = down.id
            val startPos = down.position
            var lastAxis = if (horizontal) startPos.x else startPos.y
            var dragging = false
            val velocityTracker = VelocityTracker()
            velocityTracker.addPosition(down.uptimeMillis, down.position)
            while (true) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                velocityTracker.addPosition(change.uptimeMillis, change.position)
                if (!change.pressed) {
                    if (dragging) {
                        change.consume()
                        val v = velocityTracker.calculateVelocity()
                        val axisVel = if (horizontal) v.x else v.y
                        if (abs(axisVel) > 120f) {
                            flingJob[0] = scope.launch {
                                runCatching {
                                    scrollState.scroll {
                                        with(flingBehavior) { performFling(-axisVel) }
                                    }
                                }
                            }
                        }
                    }
                    break
                }
                val dx = change.position.x - startPos.x
                val dy = change.position.y - startPos.y
                val primaryDelta = if (horizontal) abs(dx) else abs(dy)
                val secondaryDelta = if (horizontal) abs(dy) else abs(dx)
                if (!dragging) {
                    if (secondaryDelta > touchSlop && secondaryDelta > primaryDelta) {
                        break
                    }
                    if (primaryDelta > touchSlop && primaryDelta >= secondaryDelta) {
                        dragging = true
                        val cur = if (horizontal) change.position.x else change.position.y
                        val step = cur - lastAxis
                        lastAxis = cur
                        scrollState.dispatchRawDelta(-step)
                        change.consume()
                    }
                } else {
                    val cur = if (horizontal) change.position.x else change.position.y
                    val step = cur - lastAxis
                    lastAxis = cur
                    scrollState.dispatchRawDelta(-step)
                    change.consume()
                }
            }
        }
    }
}

/**
 * Enables vertical mouse/touch-as-mouse drag scrolling with fling on any [ScrollableState].
 */
fun Modifier.mouseVerticalScroll(scrollState: ScrollableState): Modifier =
    mouseDragScroll(scrollState, horizontal = false)

/**
 * Enables horizontal scrolling of a [ScrollableState] using a mouse or touch-as-mouse pointer:
 * - Left-button click & drag horizontally (cancels tile click/long-press once dragged past touchSlop)
 * - Shift + vertical mouse wheel (native horizontal wheel / trackpad is already handled natively)
 *
 * Touch pointers are intentionally ignored so native touch scrolling stays untouched.
 */
fun Modifier.mouseHorizontalScroll(scrollState: ScrollableState): Modifier = this
    .pointerInput(scrollState) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                if (event.type == PointerEventType.Scroll && event.keyboardModifiers.isShiftPressed) {
                    val deltaY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                    if (abs(deltaY) > 0.01f) {
                        val consumed = scrollState.dispatchRawDelta(deltaY * 80f)
                        if (abs(consumed) > 0.01f) {
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
            }
        }
    }
    .mouseDragScroll(scrollState, horizontal = true)

/**
 * Wraps a horizontal [androidx.compose.foundation.lazy.LazyRow] to add:
 * - Mouse horizontal drag & Shift+wheel scrolling (works on desktop and Android with a mouse)
 * - Optional edge chevron scroll buttons on desktop (or when hovered with a mouse), hidden on TV
 *   and excluded from D-pad/keyboard focus so remote navigation is unaffected.
 */
@Composable
fun HorizontalScrollRowContainer(
    state: LazyListState,
    modifier: Modifier = Modifier,
    arrowSize: Dp = 36.dp,
    horizontalInset: Dp = 8.dp,
    showArrowsWhenIdleOnDesktop: Boolean = true,
    content: @Composable () -> Unit
) {
    val isTv = LocalIsTv.current
    val isDesktop = LocalIsDesktop.current
    val scope = rememberCoroutineScope()
    val rowInteraction = remember { MutableInteractionSource() }
    val isRowHovered by rowInteraction.collectIsHoveredAsState()
    val showArrows = !isTv && ((isDesktop && showArrowsWhenIdleOnDesktop) || isRowHovered)

    Box(
        modifier = modifier
            .hoverable(rowInteraction)
            .mouseHorizontalScroll(state)
    ) {
        content()

        if (showArrows && state.canScrollBackward) {
            RowScrollArrowButton(
                isLeft = true,
                size = arrowSize,
                isRowHovered = isRowHovered,
                onClick = {
                    val step = (state.layoutInfo.viewportSize.width * 0.75f).coerceAtLeast(180f)
                    scope.launch {
                        state.animateScrollBy(-step, tween(260, easing = FastOutSlowInEasing))
                    }
                },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = horizontalInset)
            )
        }
        if (showArrows && state.canScrollForward) {
            RowScrollArrowButton(
                isLeft = false,
                size = arrowSize,
                isRowHovered = isRowHovered,
                onClick = {
                    val step = (state.layoutInfo.viewportSize.width * 0.75f).coerceAtLeast(180f)
                    scope.launch {
                        state.animateScrollBy(step, tween(260, easing = FastOutSlowInEasing))
                    }
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = horizontalInset)
            )
        }
    }
}

/**
 * Overload of [HorizontalScrollRowContainer] for a [ScrollState] (e.g. a `Row` using `.horizontalScroll`).
 * Adds mouse horizontal drag, Shift+wheel scrolling, and edge chevron buttons on desktop/hover.
 */
@Composable
fun HorizontalScrollRowContainer(
    state: ScrollState,
    modifier: Modifier = Modifier,
    arrowSize: Dp = 28.dp,
    horizontalInset: Dp = 4.dp,
    showArrowsWhenIdleOnDesktop: Boolean = true,
    content: @Composable () -> Unit
) {
    val isTv = LocalIsTv.current
    val isDesktop = LocalIsDesktop.current
    val scope = rememberCoroutineScope()
    val rowInteraction = remember { MutableInteractionSource() }
    val isRowHovered by rowInteraction.collectIsHoveredAsState()
    var viewportWidthPx by remember { mutableIntStateOf(0) }
    val showArrows = !isTv && ((isDesktop && showArrowsWhenIdleOnDesktop) || isRowHovered)

    Box(
        modifier = modifier
            .onSizeChanged { viewportWidthPx = it.width }
            .hoverable(rowInteraction)
            .mouseHorizontalScroll(state)
    ) {
        content()

        if (showArrows && state.canScrollBackward) {
            RowScrollArrowButton(
                isLeft = true,
                size = arrowSize,
                isRowHovered = isRowHovered,
                onClick = {
                    val step = (viewportWidthPx * 0.75f).coerceAtLeast(160f)
                    scope.launch {
                        state.animateScrollBy(-step, tween(260, easing = FastOutSlowInEasing))
                    }
                },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = horizontalInset)
            )
        }
        if (showArrows && state.canScrollForward) {
            RowScrollArrowButton(
                isLeft = false,
                size = arrowSize,
                isRowHovered = isRowHovered,
                onClick = {
                    val step = (viewportWidthPx * 0.75f).coerceAtLeast(160f)
                    scope.launch {
                        state.animateScrollBy(step, tween(260, easing = FastOutSlowInEasing))
                    }
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = horizontalInset)
            )
        }
    }
}

@Composable
private fun RowScrollArrowButton(
    isLeft: Boolean,
    size: Dp,
    isRowHovered: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val bgAlpha = when {
        isHovered -> 0.92f
        isRowHovered -> 0.72f
        else -> 0.48f
    }
    val borderColor = if (isHovered) EstuaryColors.AccentBright else EstuaryColors.SoftWhiteBorder

    Box(
        modifier = modifier
            .size(size)
            .focusProperties { canFocus = false }
            .hoverable(interaction)
            .clip(CircleShape)
            .background(Color(0xFF061626).copy(alpha = bgAlpha), CircleShape)
            .border(width = if (isHovered) 1.5.dp else 1.dp, color = borderColor, shape = CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isLeft) Icons.Default.ChevronLeft else Icons.Default.ChevronRight,
            contentDescription = if (isLeft) "Posunout doleva" else "Posunout doprava",
            tint = Color.White.copy(alpha = if (isHovered) 1f else 0.9f),
            modifier = Modifier.size(size * 0.62f)
        )
    }
}




