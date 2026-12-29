package cz.embyplayer.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import cz.embyplayer.emby.EmbyApiClient
import cz.embyplayer.model.EmbyItem
import cz.embyplayer.model.ScreensaverTheme
import cz.embyplayer.model.ServerSession
import kotlinx.coroutines.delay
import kotlin.random.Random

private val CLOCK_ALIGNMENTS = listOf(
    Alignment.BottomStart,
    Alignment.BottomEnd,
    Alignment.TopEnd,
    Alignment.TopStart,
    Alignment.Center
)

/**
 * Celoobrazovkový spořič obrazovky (Android TV / mobil / tablet / Desktop / RPi).
 *
 * Záměrně:
 * - nenastavuje FLAG_KEEP_SCREEN_ON / wake lock,
 * - nevysílá falešné vstupní události a neblokuje DPMS,
 * takže systémové vypnutí TV / uspání obrazovky při nečinnosti funguje dál beze změny.
 */
@Composable
fun ScreensaverOverlay(
    theme: ScreensaverTheme,
    showClock: Boolean,
    showDate: Boolean = true,
    clockScale: Float = 1.0f,
    clockText: String,
    dateText: String = "",
    slideSeconds: Int,
    dimPercent: Int = 0,
    session: ServerSession,
    apiClient: EmbyApiClient,
    candidateItems: List<EmbyItem>,
    onDismiss: () -> Unit
) {
    val safeClockScale = clockScale.coerceIn(0.6f, 1.8f)
    val slides = remember(session.serverUrl, session.userId, candidateItems.size) {
        candidateItems
            .asSequence()
            .filter {
                it.type.equals("Movie", ignoreCase = true) ||
                    it.type.equals("Series", ignoreCase = true) ||
                    it.type.equals("Episode", ignoreCase = true)
            }
            .distinctBy { it.id }
            .mapNotNull { item ->
                val url = apiClient.backdropImageUrl(session, item, maxWidth = 1920)
                    ?: apiClient.primaryImageUrl(session, item, maxWidth = 1280)
                if (url.isNullOrBlank()) null else item to url
            }
            .toList()
            .shuffled(Random.Default)
    }

    var slideIndex by remember(slides.size) { mutableIntStateOf(0) }
    var alignmentIndex by remember { mutableIntStateOf(0) }
    var zoomTarget by remember { mutableStateOf(false) }

    val safeSlideMs = slideSeconds.coerceIn(5, 120) * 1000L

    LaunchedEffect(theme, slides.size, safeSlideMs) {
        if (theme == ScreensaverTheme.FANART_FADE && slides.isNotEmpty()) {
            while (true) {
                zoomTarget = !zoomTarget
                delay(safeSlideMs)
                slideIndex = (slideIndex + 1) % slides.size
                if (slideIndex % 2 == 0) {
                    alignmentIndex = (alignmentIndex + 1) % 4
                }
            }
        }
    }

    // Jemné posouvání hodin proti vypálení OLED obrazovky i u motivů bez obrázků
    LaunchedEffect(theme) {
        if (theme != ScreensaverTheme.FANART_FADE) {
            while (true) {
                delay(45_000L)
                alignmentIndex = (alignmentIndex + 1) % CLOCK_ALIGNMENTS.size
            }
        }
    }

    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (zoomTarget) 1.06f else 1.00f,
        animationSpec = tween(durationMillis = safeSlideMs.toInt(), easing = LinearEasing),
        label = "screensaver_ken_burns"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val overlayFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(20)
        runCatching { overlayFocusRequester.requestFocus() }
    }
    val backgroundColor = when (theme) {
        ScreensaverTheme.BLACK -> Color.Black
        ScreensaverTheme.DIM -> Color.Black.copy(alpha = 0.80f)
        ScreensaverTheme.CLOCK_ONLY -> Color(0xFF030912)
        ScreensaverTheme.FANART_FADE -> Color.Black
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
            .focusRequester(overlayFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown) {
                    onDismiss()
                    true
                } else {
                    true
                }
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press || event.type == PointerEventType.Scroll) {
                            onDismiss()
                        }
                    }
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onDismiss
            )
    ) {
        if (theme == ScreensaverTheme.FANART_FADE && slides.isNotEmpty()) {
            val currentPair = slides[slideIndex % slides.size]
            Crossfade(
                targetState = currentPair,
                animationSpec = tween(durationMillis = 1500),
                modifier = Modifier.fillMaxSize(),
                label = "screensaver_backdrop_fade"
            ) { (_, url) ->
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                )
            }

            // Jemná viněta pro čitelnost hodin a názvu filmu/seriálu
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.35f),
                                Color.Black.copy(alpha = 0.15f),
                                Color.Black.copy(alpha = 0.65f)
                            )
                        )
                    )
            )

            // Volitelné uživatelské ztmavení obrázku (zachová čitelné hodiny nad ním)
            val extraDimAlpha = dimPercent.coerceIn(0, 90) / 100f
            if (extraDimAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = extraDimAlpha))
                )
            }

            // Informace o aktuálně zobrazeném titulu (drifting spolu s hodinami)
            val currentItem = currentPair.first
            val titleText = if (currentItem.type.equals("Episode", ignoreCase = true) && !currentItem.seriesName.isNullOrBlank()) {
                currentItem.seriesName
            } else {
                currentItem.name
            }
            val yearText = currentItem.productionYear?.takeIf { it > 0 }?.toString().orEmpty()
            val clockAlign = CLOCK_ALIGNMENTS[alignmentIndex % 4]
            val clockTextAlpha = (0.90f - extraDimAlpha * 0.35f).coerceAtLeast(0.45f)

            if (showClock || titleText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 40.dp, vertical = 34.dp),
                    contentAlignment = clockAlign
                ) {
                    AnimatedContent(
                        targetState = Pair(titleText, yearText),
                        transitionSpec = { fadeIn(tween(900)) togetherWith fadeOut(tween(600)) },
                        label = "screensaver_meta_fade"
                    ) { (t, y) ->
                        val horizAlign = when (clockAlign) {
                            Alignment.TopEnd, Alignment.BottomEnd -> Alignment.End
                            else -> Alignment.Start
                        }
                        Column(horizontalAlignment = horizAlign) {
                            if (showClock && clockText.isNotBlank()) {
                                Text(
                                    text = clockText,
                                    color = Color.White.copy(alpha = clockTextAlpha),
                                    fontSize = (46f * safeClockScale).sp,
                                    fontWeight = FontWeight.Light
                                )
                                if (showDate && dateText.isNotBlank()) {
                                    Text(
                                        text = dateText,
                                        color = Color.White.copy(alpha = (clockTextAlpha * 0.80f).coerceAtLeast(0.36f)),
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (t.isNotBlank()) {
                                Text(
                                    text = if (y.isNotBlank()) "$t ($y)" else t,
                                    color = Color.White.copy(alpha = (clockTextAlpha * 0.88f).coerceAtLeast(0.40f)),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        } else if (showClock && clockText.isNotBlank()) {
            // Režimy BLACK, DIM, CLOCK_ONLY (i fallback pro FANART_FADE bez načtených obrázků)
            val clockAlign = if (theme == ScreensaverTheme.CLOCK_ONLY) {
                CLOCK_ALIGNMENTS[alignmentIndex % CLOCK_ALIGNMENTS.size]
            } else {
                CLOCK_ALIGNMENTS[alignmentIndex % 4]
            }
            val clockAlpha = when (theme) {
                ScreensaverTheme.BLACK -> 0.28f
                ScreensaverTheme.DIM -> 0.55f
                ScreensaverTheme.CLOCK_ONLY -> 0.88f
                ScreensaverTheme.FANART_FADE -> 0.65f
            }
            val baseClockSize = if (theme == ScreensaverTheme.CLOCK_ONLY) 86f else 48f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 48.dp, vertical = 40.dp),
                contentAlignment = clockAlign
            ) {
                Column(
                    horizontalAlignment = when (clockAlign) {
                        Alignment.Center -> Alignment.CenterHorizontally
                        Alignment.TopEnd, Alignment.BottomEnd -> Alignment.End
                        else -> Alignment.Start
                    }
                ) {
                    Text(
                        text = clockText,
                        color = Color.White.copy(alpha = clockAlpha),
                        fontSize = (baseClockSize * safeClockScale).sp,
                        fontWeight = FontWeight.Light
                    )
                    if (showDate && dateText.isNotBlank()) {
                        Text(
                            text = dateText,
                            color = Color.White.copy(alpha = (clockAlpha * 0.78f).coerceAtMost(0.85f)),
                            style = if (theme == ScreensaverTheme.CLOCK_ONLY) {
                                MaterialTheme.typography.titleMedium
                            } else {
                                MaterialTheme.typography.bodySmall
                            }
                        )
                    }
                    if (theme == ScreensaverTheme.CLOCK_ONLY) {
                        Text(
                            text = session.serverName,
                            color = EstuaryColors.TextSecondary.copy(alpha = 0.55f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
    }
}
