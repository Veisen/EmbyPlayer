package cz.embyplayer.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import cz.embyplayer.model.EmbyItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun EstuaryBadge(
    text: String,
    containerColor: Color = EstuaryColors.SurfaceElevated,
    contentColor: Color = EstuaryColors.TextPrimary
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(3.dp)
    ) {
        Text(
            text = text,
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun KodiClockText(
    clockText: String,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (clockText.isBlank()) return
    Text(
        text = clockText,
        color = Color.White,
        fontSize = if (compact) 20.sp else 36.sp,
        fontWeight = FontWeight.Light,
        modifier = modifier
    )
}

val LocalIsTv = compositionLocalOf { false }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.kodiItemInteraction(
    onClick: () -> Unit,
    onContextMenu: () -> Unit
): Modifier {
    val isTv = LocalIsTv.current
    var longPressConsumed by remember { mutableStateOf(false) }
    var repeatCount by remember { mutableIntStateOf(0) }
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnContextMenu by rememberUpdatedState(onContextMenu)

    return this
        .then(
            if (!isTv) {
                Modifier.pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                event.changes.forEach { it.consume() }
                                latestOnContextMenu()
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
                            latestOnContextMenu()
                            true
                        }
                        Key.Enter, Key.NumPadEnter, Key.DirectionCenter -> {
                            repeatCount++
                            if (!longPressConsumed && repeatCount >= 5) {
                                longPressConsumed = true
                                latestOnContextMenu()
                                true
                            } else {
                                longPressConsumed
                            }
                        }
                        else -> false
                    }
                }
                KeyEventType.KeyUp -> {
                    if (key == Key.Enter || key == Key.NumPadEnter || key == Key.DirectionCenter) {
                        repeatCount = 0
                        if (longPressConsumed) {
                            longPressConsumed = false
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
            onClick = {
                if (longPressConsumed) {
                    longPressConsumed = false
                } else {
                    latestOnClick()
                }
            },
            onLongClick = {
                longPressConsumed = true
                latestOnContextMenu()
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
    val footerColor = if (hasFocus) EstuaryColors.Accent else Color(0xCC04121E)
    val borderColor = if (hasFocus) EstuaryColors.AccentBright else Color(0x28FFFFFF)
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
            .border(borderWidth, borderColor, RectangleShape)
            .background(Color(0xFF061626))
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

            // Bottom-right Kodi mini media flags inside thumbnail (e.g. DV, UHD, 1080)
            val miniFlags = remember(summary) { listOfNotNull(summary?.hdrLabel, summary?.shortResolutionLabel) }
            if (miniFlags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    miniFlags.forEach { flag ->
                        Box(
                            modifier = Modifier
                                .background(Color(0xCC04121F), RoundedCornerShape(2.dp))
                                .border(1.dp, Color(0x88FFFFFF), RoundedCornerShape(2.dp))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = flag,
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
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
                .background(footerColor)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val line1 = remember(item.id, item.type, item.seriesName, item.name) {
                when {
                    item.type == "Episode" && !item.seriesName.isNullOrBlank() -> item.seriesName
                    else -> item.name
                }
            }
            val line2 = remember(
                item.id,
                item.type,
                item.parentIndexNumber,
                item.indexNumber,
                item.name,
                item.recursiveItemCount,
                item.childCount,
                item.productionYear,
                item.albumArtist
            ) {
                when {
                    item.type == "Episode" -> {
                        val s = item.parentIndexNumber ?: 0
                        val e = item.indexNumber ?: 0
                        "${s}x$e: ${item.name}"
                    }
                    item.type == "Series" -> {
                        val count = item.recursiveItemCount ?: item.childCount
                        if (count != null && count > 0) "$count Epizod" else (item.productionYear?.toString() ?: "Seriál")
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

    Column(
        modifier = modifier
            .border(if (compact) 2.dp else 3.dp, EstuaryColors.BannerBlue, RectangleShape)
            .background(Color(0xFF04111D))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(EstuaryColors.BannerBlue)
                .padding(vertical = if (compact) 4.dp else 8.dp, horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = bannerLabel,
                color = Color.White,
                fontSize = if (compact) 13.sp else 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
            durationLabel?.let { add(it) }
            summary?.videoCodec?.let { add(it) }
            summary?.resolutionLabel?.let { add(it) }
            summary?.aspectRatio?.let { add(it) }
            summary?.audioCodec?.let { add(it) }
            summary?.audioChannels?.let { add(it) }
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
                    maxLines = 1
                )
            }
        }

        flags.forEach { flag ->
            Box(
                modifier = Modifier
                    .border(BorderStroke(1.5.dp, Color(0xCCFFFFFF)), RectangleShape)
                    .background(Color(0x99020B14))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = flag,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }

    if (singleLine) {
        Row(
            modifier = modifier,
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
    val shape = RoundedCornerShape(4.dp)
    val aspect = if (isLandscape) 16f / 9f else 2f / 3f
    val summary = item.primaryMediaSummary()

    Column(
        modifier = Modifier
            .width(cardWidth)
            .clip(shape)
            .estuaryFocusBorder(shape = shape, onFocused = onFocus)
            .background(EstuaryColors.Surface)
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

            val badgeText = listOfNotNull(summary?.resolutionLabel, summary?.audioCodec).firstOrNull()
            if (badgeText != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .background(Color(0xCC04121F), RoundedCornerShape(2.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badgeText,
                        color = EstuaryColors.AccentBright,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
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
    val shape = RoundedCornerShape(4.dp)
    Button(
        onClick = onClick,
        shape = shape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isPrimary) EstuaryColors.Accent else EstuaryColors.SurfaceElevated,
            contentColor = Color.White
        ),
        modifier = modifier.estuaryFocusBorder(shape = shape, scaleOnFocus = 1.02f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (leadingIcon != null) leadingIcon()
            Text(text = text, fontWeight = FontWeight.SemiBold)
        }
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
    val shape = RoundedCornerShape(4.dp)
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = shape,
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = Color.Transparent,
            selectedBorderColor = Color.Transparent
        ),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = selectedContainerColor,
            selectedLabelColor = selectedLabelColor,
            containerColor = containerColor,
            labelColor = labelColor
        ),
        modifier = modifier.estuaryFocusBorder(shape = shape, scaleOnFocus = 1.02f)
    )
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

