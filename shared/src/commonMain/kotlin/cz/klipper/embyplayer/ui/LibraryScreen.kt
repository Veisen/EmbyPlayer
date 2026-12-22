package cz.klipper.embyplayer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import cz.klipper.embyplayer.emby.EmbyApiClient
import cz.klipper.embyplayer.model.EmbyItem
import cz.klipper.embyplayer.model.ServerSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds

private data class SortOption(val key: String, val label: String)
private data class LibraryJumpBucket(val index: Int, val label: String)

private val KODI_ROW_HEIGHT = 44.dp

private val SORT_OPTIONS = listOf(
    SortOption("SortName", "Název"),
    SortOption("DateCreated", "Datum přidání"),
    SortOption("PremiereDate", "Rok vydání"),
    SortOption("CommunityRating", "Hodnocení")
)

private fun libraryBucketLabel(item: EmbyItem, sortBy: String): String {
    return when (sortBy) {
        "PremiereDate" -> item.productionYear?.toString() ?: "?"
        "DateCreated" -> {
            val raw = item.dateCreated?.take(7)
            if (raw != null && raw.length == 7 && raw[4] == '-') {
                "${raw.substring(5, 7)}/${raw.substring(0, 4)}"
            } else {
                "?"
            }
        }
        "CommunityRating" -> {
            val r = item.communityRating ?: 0f
            if (r <= 0f) "★ -" else "★ ${r.toInt()}+"
        }
        else -> {
            val trimmed = item.name.trimStart { ch ->
                ch.isWhitespace() || ch == '"' || ch == '\'' || ch == '(' || ch == '[' || ch == '„' || ch == '-'
            }
            val first = trimmed.firstOrNull()?.lowercaseChar() ?: return "#"
            when (first) {
                'á', 'à', 'â', 'ä' -> "A"
                'č' -> "C"
                'ď' -> "D"
                'é', 'ě', 'è', 'ê', 'ë' -> "E"
                'í', 'ì', 'î', 'ï' -> "I"
                'ň' -> "N"
                'ó', 'ô', 'ö', 'ò' -> "O"
                'ř' -> "R"
                'š' -> "S"
                'ť' -> "T"
                'ú', 'ů', 'ü', 'ù', 'û' -> "U"
                'ý', 'ÿ' -> "Y"
                'ž' -> "Z"
                in 'a'..'z' -> first.uppercaseChar().toString()
                else -> "#"
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KodiMediaListScreen(
    headerPath: String,
    session: ServerSession,
    apiClient: EmbyApiClient,
    items: List<EmbyItem>,
    totalCount: Int,
    currentSortBy: String,
    onlyFavorites: Boolean,
    onlyUnwatched: Boolean,
    textFilter: String,
    isLoading: Boolean,
    isSyncing: Boolean,
    isEpisodeMode: Boolean,
    showSortAndFilterInOptions: Boolean,
    clockText: String,
    voiceSearchSupported: Boolean,
    onChangeSort: (String) -> Unit,
    onToggleFavorites: () -> Unit,
    onToggleUnwatched: () -> Unit,
    onTextFilterChange: (String) -> Unit,
    onRefreshFromServer: () -> Unit,
    onVoiceSearch: () -> Unit,
    onOpenSearch: () -> Unit,
    onGoHome: () -> Unit,
    onBack: () -> Unit,
    onItemClick: (EmbyItem) -> Unit,
    onItemDetail: (EmbyItem) -> Unit,
    onItemPlay: (EmbyItem) -> Unit = onItemClick,
    onToggleItemFavorite: ((EmbyItem) -> Unit)? = null,
    onItemContextMenu: (EmbyItem) -> Unit = {},
    onItemFocus: (EmbyItem) -> Unit,
    onRegisterRecoverFocus: ((() -> Boolean)?) -> Unit = {}
) {
    var optionsOpen by remember { mutableStateOf(false) }
    var wasOptionsOpen by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()
    val backButtonFocusRequester = remember { FocusRequester() }
    val firstRowFocusRequester = remember { FocusRequester() }
    val optionsFocusRequester = remember { FocusRequester() }
    val playActionFocusRequester = remember { FocusRequester() }
    val favActionFocusRequester = remember { FocusRequester() }
    val emptyOptionsFocusRequester = remember { FocusRequester() }
    val optionsDrawerFocusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    // -1 = "..", 0..items.lastIndex = item row
    var focusedListRowIdx by remember(headerPath) { mutableIntStateOf(0) }
    var pendingRowIdx by remember(headerPath) { mutableIntStateOf(0) }
    var rowNavJob by remember(headerPath) { mutableStateOf<Job?>(null) }
    val rowRequesters = remember(headerPath) { mutableMapOf<Int, FocusRequester>() }

    // Immediate highlight uses focusedListRowIdx; heavy preview (poster/overview/flags/backdrop) settles after 95ms
    val targetPreviewItem = remember(items, focusedListRowIdx) {
        when {
            items.isEmpty() -> null
            focusedListRowIdx in items.indices -> items[focusedListRowIdx]
            else -> items.firstOrNull()
        }
    }
    var previewItem by remember(headerPath) { mutableStateOf<EmbyItem?>(null) }

    LaunchedEffect(targetPreviewItem?.id, items.isEmpty(), items) {
        if (targetPreviewItem == null) {
            previewItem = null
        } else if (previewItem == null || items.none { it.id == previewItem?.id }) {
            previewItem = targetPreviewItem
            onItemFocus(targetPreviewItem)
        } else if (previewItem?.id == targetPreviewItem.id) {
            // Keep userData (e.g. favorite/played state) synced immediately when item updates
            if (previewItem != targetPreviewItem) {
                previewItem = targetPreviewItem
            }
        } else {
            delay(95.milliseconds)
            previewItem = targetPreviewItem
            onItemFocus(targetPreviewItem)
        }
    }
    val activeItem = previewItem ?: targetPreviewItem

    var lastInitializedHeader by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(items.isNotEmpty(), headerPath) {
        if (!items.isNotEmpty()) {
            lastInitializedHeader = null
        } else if (lastInitializedHeader != headerPath) {
            focusedListRowIdx = 0
            pendingRowIdx = 0
            repeat(12) {
                withFrameNanos { }
                val target = rowRequesters[0] ?: firstRowFocusRequester
                if (runCatching { target.requestFocus() }.isSuccess) {
                    lastInitializedHeader = headerPath
                    return@LaunchedEffect
                }
                delay(20.milliseconds)
            }
        }
    }

    DisposableEffect(headerPath, items.isEmpty(), optionsOpen) {
        onRegisterRecoverFocus {
            when {
                optionsOpen -> runCatching { optionsDrawerFocusRequester.requestFocus() }.isSuccess
                items.isNotEmpty() -> {
                    val preferred = rowRequesters[focusedListRowIdx.coerceIn(-1, items.lastIndex)]
                    (preferred != null && runCatching { preferred.requestFocus() }.isSuccess) ||
                        runCatching { firstRowFocusRequester.requestFocus() }.isSuccess
                }
                else -> {
                    runCatching { emptyOptionsFocusRequester.requestFocus() }.isSuccess ||
                        runCatching { backButtonFocusRequester.requestFocus() }.isSuccess
                }
            }
        }
        onDispose { onRegisterRecoverFocus(null) }
    }

    fun focusBackIntoList() {
        coroutineScope.launch {
            if (items.isEmpty()) {
                repeat(4) {
                    if (runCatching { emptyOptionsFocusRequester.requestFocus() }.isSuccess) return@launch
                    delay(25.milliseconds)
                }
                runCatching { backButtonFocusRequester.requestFocus() }
                return@launch
            }
            for (attempt in 0 until 6) {
                val preferred = rowRequesters[focusedListRowIdx.coerceIn(-1, items.lastIndex)]
                if (preferred != null && runCatching { preferred.requestFocus() }.isSuccess) return@launch
                if (runCatching { firstRowFocusRequester.requestFocus() }.isSuccess) return@launch
                delay(20.milliseconds)
            }
            runCatching { optionsFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(optionsOpen) {
        if (optionsOpen) {
            wasOptionsOpen = true
            delay(35.milliseconds)
            runCatching { optionsDrawerFocusRequester.requestFocus() }
        } else if (wasOptionsOpen) {
            wasOptionsOpen = false
            focusBackIntoList()
        }
    }

    fun moveListRowFocus(targetRowIdx: Int) {
        val clamped = targetRowIdx.coerceIn(-1, items.lastIndex)
        pendingRowIdx = clamped
        val lazyIdx = clamped + 1 // LazyColumn index 0 is "..", item 0 is LazyColumn index 1
        val info = listState.layoutInfo
        val vStart = info.viewportStartOffset + info.beforeContentPadding
        val vEnd = info.viewportEndOffset - info.afterContentPadding
        val visibleItem = info.visibleItemsInfo.firstOrNull { it.index == lazyIdx }
        val isFullyVisible = visibleItem != null &&
            visibleItem.offset >= vStart &&
            (visibleItem.offset + visibleItem.size) <= vEnd

        val existingReq = rowRequesters[clamped]
        if (isFullyVisible && existingReq != null && runCatching { existingReq.requestFocus() }.isSuccess) {
            return
        }

        rowNavJob?.cancel()
        rowNavJob = coroutineScope.launch {
            val curInfo = listState.layoutInfo
            val curStart = curInfo.viewportStartOffset + curInfo.beforeContentPadding
            val curEnd = curInfo.viewportEndOffset - curInfo.afterContentPadding
            val curItem = curInfo.visibleItemsInfo.firstOrNull { it.index == lazyIdx }

            if (curItem != null) {
                if (curItem.offset < curStart) {
                    listState.scrollBy((curItem.offset - curStart).toFloat())
                } else if (curItem.offset + curItem.size > curEnd) {
                    listState.scrollBy((curItem.offset + curItem.size - curEnd).toFloat())
                }
            } else {
                val firstVis = curInfo.visibleItemsInfo.firstOrNull()?.index ?: 0
                if (lazyIdx <= firstVis) {
                    listState.scrollToItem(lazyIdx, 0)
                } else {
                    val rowPx = (curInfo.visibleItemsInfo.firstOrNull()?.size ?: 88).coerceAtLeast(1)
                    val viewportHeight = (curEnd - curStart).coerceAtLeast(rowPx)
                    val rowsPerScreen = (viewportHeight / rowPx).coerceAtLeast(1)
                    val targetFirst = (lazyIdx - rowsPerScreen + 1).coerceAtLeast(0)
                    listState.scrollToItem(targetFirst, 0)
                    val afterInfo = listState.layoutInfo
                    val afterEnd = afterInfo.viewportEndOffset - afterInfo.afterContentPadding
                    val afterItem = afterInfo.visibleItemsInfo.firstOrNull { it.index == lazyIdx }
                    if (afterItem != null && afterItem.offset + afterItem.size > afterEnd) {
                        listState.scrollBy((afterItem.offset + afterItem.size - afterEnd).toFloat())
                    }
                }
            }

            for (attempt in 0 until 4) {
                withFrameNanos { }
                if (pendingRowIdx != clamped) return@launch
                val req = rowRequesters[clamped]
                if (req != null && runCatching { req.requestFocus() }.isSuccess) {
                    return@launch
                }
            }
        }
    }

    val sortLabel = SORT_OPTIONS.firstOrNull { it.key == currentSortBy }?.label
        ?: if (isEpisodeMode) "Epizoda" else "Název"

    val jumpBuckets = remember(items, currentSortBy) {
        if (items.isEmpty()) emptyList()
        else {
            val list = ArrayList<LibraryJumpBucket>(32)
            var lastLabel: String? = null
            items.forEachIndexed { idx, item ->
                val lbl = libraryBucketLabel(item, currentSortBy)
                if (lbl != lastLabel) {
                    list.add(LibraryJumpBucket(idx, lbl))
                    lastLabel = lbl
                }
            }
            list
        }
    }

    var heldDirection by remember(headerPath) { mutableIntStateOf(0) }
    var holdStartMs by remember(headerPath) { mutableStateOf(0L) }
    var lastKeyDownMs by remember(headerPath) { mutableStateOf(0L) }
    var lastJumpStepMs by remember(headerPath) { mutableStateOf(0L) }
    var repeatCountInHold by remember(headerPath) { mutableIntStateOf(0) }
    var isJumpScrolling by remember(headerPath) { mutableStateOf(false) }
    var jumpOverlayLabel by remember(headerPath) { mutableStateOf<String?>(null) }
    var jumpOverlaySub by remember(headerPath) { mutableStateOf<String?>(null) }
    var hideJumpOverlayJob by remember(headerPath) { mutableStateOf<Job?>(null) }
    var jumpReleaseWatchdogJob by remember(headerPath) { mutableStateOf<Job?>(null) }

    fun jumpToBucket(targetBucket: LibraryJumpBucket) {
        val targetIdx = targetBucket.index.coerceIn(0, items.lastIndex)
        pendingRowIdx = targetIdx
        focusedListRowIdx = targetIdx
        jumpOverlayLabel = targetBucket.label
        jumpOverlaySub = "${targetIdx + 1} / ${items.size} • ${items[targetIdx].name}"
        rowNavJob?.cancel()
        rowNavJob = coroutineScope.launch {
            listState.scrollToItem(targetIdx + 1, 0)
        }
    }

    fun handleListVerticalKey(ev: KeyEvent): Boolean {
        if (ev.key != Key.DirectionDown && ev.key != Key.DirectionUp) return false
        if (ev.type == KeyEventType.KeyUp) {
            jumpReleaseWatchdogJob?.cancel()
            val wasJumping = isJumpScrolling
            heldDirection = 0
            repeatCountInHold = 0
            holdStartMs = 0L
            if (wasJumping) {
                isJumpScrolling = false
                moveListRowFocus(pendingRowIdx)
                hideJumpOverlayJob?.cancel()
                hideJumpOverlayJob = coroutineScope.launch {
                    delay(750.milliseconds)
                    jumpOverlayLabel = null
                }
            }
            return wasJumping
        }
        if (ev.type != KeyEventType.KeyDown) return false

        val dir = if (ev.key == Key.DirectionDown) 1 else -1
        val now = Clock.System.now().toEpochMilliseconds()

        if (dir == -1 && pendingRowIdx <= -1 && !isJumpScrolling) {
            heldDirection = 0
            repeatCountInHold = 0
            if (!focusManager.moveFocus(FocusDirection.Up)) {
                runCatching { backButtonFocusRequester.requestFocus() }
            }
            return true
        }

        if (heldDirection != dir || (now - lastKeyDownMs) > 350L) {
            heldDirection = dir
            holdStartMs = now
            lastKeyDownMs = now
            repeatCountInHold = 0
            isJumpScrolling = false
            moveListRowFocus(pendingRowIdx + dir)
            return true
        }

        repeatCountInHold++
        lastKeyDownMs = now
        val heldMs = now - holdStartMs
        val canBucketJump = items.size >= 25 && jumpBuckets.size > 1

        if (!canBucketJump || (repeatCountInHold < 6 && heldMs < 420L)) {
            moveListRowFocus(pendingRowIdx + dir)
            return true
        }

        isJumpScrolling = true
        hideJumpOverlayJob?.cancel()
        jumpReleaseWatchdogJob?.cancel()
        jumpReleaseWatchdogJob = coroutineScope.launch {
            delay(340.milliseconds)
            if (isJumpScrolling) {
                isJumpScrolling = false
                heldDirection = 0
                repeatCountInHold = 0
                moveListRowFocus(pendingRowIdx)
                hideJumpOverlayJob?.cancel()
                hideJumpOverlayJob = coroutineScope.launch {
                    delay(700.milliseconds)
                    jumpOverlayLabel = null
                }
            }
        }

        if (now - lastJumpStepMs < 140L) {
            return true
        }
        lastJumpStepMs = now

        val targetBucket = if (dir > 0) {
            jumpBuckets.firstOrNull { it.index > pendingRowIdx }
                ?: LibraryJumpBucket(items.lastIndex, jumpBuckets.last().label)
        } else {
            jumpBuckets.lastOrNull { it.index < pendingRowIdx }
                ?: LibraryJumpBucket(0, jumpBuckets.first().label)
        }
        jumpToBucket(targetBucket)
        return true
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .displayCutoutPadding()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown && optionsOpen && (keyEvent.key == Key.Back || keyEvent.key == Key.Escape)) {
                    optionsOpen = false
                    true
                } else {
                    false
                }
            }
    ) {
        val isCompactWidth = maxWidth < 760.dp
        val isCompactHeight = maxHeight < 500.dp
        val isCompactUi = isCompactWidth || isCompactHeight

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = if (isCompactUi) 12.dp else 26.dp,
                    vertical = if (isCompactUi) 8.dp else 18.dp
                )
        ) {
            // Top Kodi Header (Back + Title + Sort/Count on left, Clock on right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(if (isCompactUi) 34.dp else 38.dp)
                            .focusRequester(backButtonFocusRequester)
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown) {
                                    when (ev.key) {
                                        Key.DirectionLeft -> {
                                            optionsOpen = true
                                            true
                                        }
                                        Key.DirectionDown, Key.DirectionRight -> {
                                            if (items.isNotEmpty()) {
                                                val fallbackIdx = if (focusedListRowIdx in items.indices) focusedListRowIdx else 0
                                                moveListRowFocus(if (ev.key == Key.DirectionRight) -1 else fallbackIdx)
                                            } else {
                                                runCatching { emptyOptionsFocusRequester.requestFocus() }
                                            }
                                            true
                                        }
                                        else -> false
                                    }
                                } else {
                                    false
                                }
                            }
                            .estuaryFocusBorder(shape = RoundedCornerShape(4.dp))
                            .background(EstuaryColors.Surface, RoundedCornerShape(4.dp))
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zpět", tint = Color.White)
                    }
                    Column {
                        Text(
                            text = headerPath,
                            color = Color.White,
                            fontSize = if (isCompactUi) 16.sp else 21.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val displayTotal = totalCount.coerceAtLeast(items.size)
                            val displayPos = if (items.isEmpty() || focusedListRowIdx < 0) {
                                0
                            } else {
                                (focusedListRowIdx + 1).coerceAtMost(items.size)
                            }
                            Text(
                                text = "Řadit podle: $sortLabel • $displayPos / $displayTotal",
                                color = EstuaryColors.TextSecondary,
                                fontSize = if (isCompactUi) 12.sp else 14.sp
                            )
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 2.dp,
                                    color = EstuaryColors.AccentBright
                                )
                            }
                        }
                    }
                }

                KodiClockText(clockText = clockText, compact = isCompactUi)
            }

            Spacer(modifier = Modifier.height(if (isCompactUi) 6.dp else 14.dp))

            if (isLoading && items.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(color = EstuaryColors.AccentBright)
                        Text("Načítám položky ze serveru Emby...", color = EstuaryColors.TextSecondary)
                    }
                }
            } else if (items.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Žádné položky neodpovídají filtru.", color = EstuaryColors.TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            EstuaryActionButton(
                                text = "Možnosti / Filtry",
                                onClick = { optionsOpen = true },
                                modifier = Modifier.focusRequester(emptyOptionsFocusRequester)
                            )
                            EstuaryActionButton("Zpět", isPrimary = false, onClick = onBack)
                        }
                    }
                }
            } else if (isCompactWidth) {
                // Compact Phone Layout in Kodi Estuary style
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activeItem != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(EstuaryColors.ListPanelBackground)
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val previewUrl = if (isEpisodeMode) {
                                apiClient.thumbOrPrimaryUrl(session, activeItem, maxWidth = 420)
                            } else {
                                apiClient.primaryImageUrl(session, activeItem, maxWidth = 300)
                            }
                            if (previewUrl != null) {
                                AsyncImage(
                                    model = previewUrl,
                                    contentDescription = activeItem.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(if (isEpisodeMode) 128.dp else 72.dp)
                                        .aspectRatio(if (isEpisodeMode) 16f / 9f else 2f / 3f)
                                        .background(EstuaryColors.SurfaceElevated)
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = activeItem.name,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!activeItem.overview.isNullOrBlank()) {
                                    Text(
                                        text = activeItem.overview,
                                        color = EstuaryColors.TextSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    EstuaryActionButton(
                                        text = "Možnosti",
                                        isPrimary = false,
                                        onClick = { optionsOpen = true }
                                    )
                                    EstuaryActionButton(
                                        text = "Přehrát",
                                        isPrimary = true,
                                        onClick = { onItemPlay(activeItem) }
                                    )
                                    if (onToggleItemFavorite != null) {
                                        val isFav = activeItem.userData?.isFavorite == true
                                        IconButton(
                                            onClick = { onToggleItemFavorite(activeItem) },
                                            modifier = Modifier
                                                .size(38.dp)
                                                .background(
                                                    if (isFav) EstuaryColors.Gold.copy(alpha = 0.22f) else Color(0x6604121F),
                                                    RoundedCornerShape(4.dp)
                                                )
                                        ) {
                                            Icon(
                                                imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                contentDescription = "Oblíbené",
                                                tint = if (isFav) EstuaryColors.Gold else Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(EstuaryColors.ListPanelBackground)
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(end = 12.dp)
                                .onPreviewKeyEvent { ev -> handleListVerticalKey(ev) }
                        ) {
                            item(key = "__parent_back__") {
                                val rowReq = remember { FocusRequester() }
                                DisposableEffect(rowReq) {
                                    rowRequesters[-1] = rowReq
                                    onDispose { if (rowRequesters[-1] === rowReq) rowRequesters.remove(-1) }
                                }
                                KodiParentBackRow(
                                    modifier = Modifier.focusRequester(rowReq),
                                    onFocus = {
                                        focusedListRowIdx = -1
                                        pendingRowIdx = -1
                                    },
                                    onClick = onBack
                                )
                            }
                            itemsIndexed(items, key = { _, it -> it.id }) { idx, item ->
                                val rowReq = remember(idx) { FocusRequester() }
                                DisposableEffect(idx, rowReq) {
                                    rowRequesters[idx] = rowReq
                                    onDispose { if (rowRequesters[idx] === rowReq) rowRequesters.remove(idx) }
                                }
                                val rowMod = Modifier
                                    .focusRequester(rowReq)
                                    .let { m -> if (idx == 0) m.focusRequester(firstRowFocusRequester) else m }
                                KodiListRow(
                                    item = item,
                                    isEpisodeMode = isEpisodeMode,
                                    onClick = { onItemClick(item) },
                                    onContextMenu = { onItemContextMenu(item) },
                                    onFocus = {
                                        focusedListRowIdx = idx
                                        pendingRowIdx = idx
                                    },
                                    modifier = rowMod
                                )
                            }
                        }
                        KodiListScrollbar(
                            listState = listState,
                            totalRows = items.size + 1,
                            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight()
                        )
                    }

                    if (activeItem != null) {
                        KodiMediaFlagsBar(item = activeItem)
                    }
                }
            } else {
                // Authentic Kodi Estuary 3-Column (Movies/Series/Seasons) or 2-Column (Episodes) TV/Desktop Layout
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    // LEFT COLUMN (~29%) — Pinned Title / Episode Thumbnail + Scrolling Overview + Action Buttons
                    Column(
                        modifier = Modifier
                            .weight(0.29f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (activeItem != null) {
                                if (isEpisodeMode) {
                                    val thumbUrl = apiClient.thumbOrPrimaryUrl(session, activeItem, maxWidth = 600)
                                    val summary = activeItem.primaryMediaSummary()
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(16f / 9f)
                                            .border(2.dp, Color(0x55FFFFFF), RectangleShape)
                                            .background(EstuaryColors.SurfaceElevated)
                                    ) {
                                        if (thumbUrl != null) {
                                            AsyncImage(
                                                model = thumbUrl,
                                                contentDescription = activeItem.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        val mini = listOfNotNull(summary?.shortResolutionLabel, summary?.audioCodec, summary?.aspectRatio).joinToString("  ")
                                        if (mini.isNotBlank()) {
                                            Text(
                                                text = mini,
                                                color = EstuaryColors.AccentBright,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .background(Color(0xB3000000))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = activeItem.name,
                                        color = Color.White,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                AutoScrollingVerticalBox(
                                    resetKey = activeItem.id,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                ) {
                                    val overview = activeItem.overview?.takeIf { it.isNotBlank() }
                                        ?: "Nejsou dostupné žádné informace"
                                    Text(
                                        text = overview,
                                        color = EstuaryColors.TextPrimary.copy(alpha = 0.9f),
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val canPlayDirectly = activeItem != null &&
                                !isEpisodeMode &&
                                !activeItem.type.equals("Series", true) &&
                                !activeItem.type.equals("Season", true)
                            val showFavAction = activeItem != null && onToggleItemFavorite != null

                            Row(
                                modifier = Modifier
                                    .focusRequester(optionsFocusRequester)
                                    .onPreviewKeyEvent { ev ->
                                        if (ev.type == KeyEventType.KeyDown) {
                                            when (ev.key) {
                                                Key.DirectionLeft -> {
                                                    optionsOpen = true
                                                    true
                                                }
                                                Key.DirectionUp -> {
                                                    runCatching { backButtonFocusRequester.requestFocus() }
                                                    true
                                                }
                                                Key.DirectionRight -> {
                                                    when {
                                                        canPlayDirectly -> runCatching { playActionFocusRequester.requestFocus() }
                                                        showFavAction -> runCatching { favActionFocusRequester.requestFocus() }
                                                        else -> focusBackIntoList()
                                                    }
                                                    true
                                                }
                                                else -> false
                                            }
                                        } else {
                                            false
                                        }
                                    }
                                    .estuaryFocusBorder(shape = RoundedCornerShape(4.dp))
                                    .background(Color(0x6604121F), RoundedCornerShape(4.dp))
                                    .clickable { optionsOpen = true }
                                    .padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = null, tint = EstuaryColors.AccentBright, modifier = Modifier.size(17.dp))
                                Text("◄ Možnosti", color = Color.White, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                            }

                            if (canPlayDirectly && activeItem != null) {
                                Row(
                                    modifier = Modifier
                                        .focusRequester(playActionFocusRequester)
                                        .onPreviewKeyEvent { ev ->
                                            if (ev.type == KeyEventType.KeyDown) {
                                                when (ev.key) {
                                                    Key.DirectionLeft -> {
                                                        runCatching { optionsFocusRequester.requestFocus() }
                                                        true
                                                    }
                                                    Key.DirectionRight -> {
                                                        if (showFavAction) {
                                                            runCatching { favActionFocusRequester.requestFocus() }
                                                        } else {
                                                            focusBackIntoList()
                                                        }
                                                        true
                                                    }
                                                    Key.DirectionUp -> {
                                                        runCatching { backButtonFocusRequester.requestFocus() }
                                                        true
                                                    }
                                                    else -> false
                                                }
                                            } else {
                                                false
                                            }
                                        }
                                        .estuaryFocusBorder(shape = RoundedCornerShape(4.dp))
                                        .background(EstuaryColors.Accent.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                                        .clickable { onItemPlay(activeItem) }
                                        .padding(horizontal = 11.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                                    Text("Přehrát", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                }
                            }

                            if (showFavAction && activeItem != null && onToggleItemFavorite != null) {
                                val isFav = activeItem.userData?.isFavorite == true
                                Box(
                                    modifier = Modifier
                                        .focusRequester(favActionFocusRequester)
                                        .onPreviewKeyEvent { ev ->
                                            if (ev.type == KeyEventType.KeyDown) {
                                                when (ev.key) {
                                                    Key.DirectionLeft -> {
                                                        if (canPlayDirectly) {
                                                            runCatching { playActionFocusRequester.requestFocus() }
                                                        } else {
                                                            runCatching { optionsFocusRequester.requestFocus() }
                                                        }
                                                        true
                                                    }
                                                    Key.DirectionRight -> {
                                                        focusBackIntoList()
                                                        true
                                                    }
                                                    Key.DirectionUp -> {
                                                        runCatching { backButtonFocusRequester.requestFocus() }
                                                        true
                                                    }
                                                    else -> false
                                                }
                                            } else {
                                                false
                                            }
                                        }
                                        .estuaryFocusBorder(shape = RoundedCornerShape(4.dp))
                                        .background(
                                            if (isFav) EstuaryColors.Gold.copy(alpha = 0.25f) else Color(0x6604121F),
                                            RoundedCornerShape(4.dp)
                                        )
                                        .clickable { onToggleItemFavorite(activeItem) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = if (isFav) "Odebrat z oblíbených" else "Přidat do oblíbených",
                                        tint = if (isFav) EstuaryColors.Gold else Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // CENTER / RIGHT LIST COLUMN + OPTIONAL POSTER COLUMN
                    Column(
                        modifier = Modifier
                            .weight(0.71f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(if (isCompactHeight) 14.dp else 20.dp)
                        ) {
                            // Translucent Kodi List Panel
                            Box(
                                modifier = Modifier
                                    .weight(if (isEpisodeMode) 1f else 0.56f)
                                    .fillMaxHeight()
                                    .background(EstuaryColors.ListPanelBackground)
                            ) {
                                LazyColumn(
                                    state = listState,
                                    contentPadding = PaddingValues(vertical = 8.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(end = 16.dp)
                                        .onPreviewKeyEvent { ev ->
                                            if (ev.key == Key.DirectionDown || ev.key == Key.DirectionUp) {
                                                return@onPreviewKeyEvent handleListVerticalKey(ev)
                                            }
                                            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                            when (ev.key) {
                                                Key.DirectionLeft -> {
                                                    optionsOpen = true
                                                    true
                                                }
                                                Key.DirectionRight -> {
                                                    val canPlay = activeItem != null &&
                                                        !isEpisodeMode &&
                                                        !activeItem.type.equals("Series", true) &&
                                                        !activeItem.type.equals("Season", true)
                                                    val target = when {
                                                        canPlay -> playActionFocusRequester
                                                        activeItem != null && onToggleItemFavorite != null -> favActionFocusRequester
                                                        else -> optionsFocusRequester
                                                    }
                                                    if (runCatching { target.requestFocus() }.isFailure) {
                                                        runCatching { optionsFocusRequester.requestFocus() }
                                                    }
                                                    true
                                                }
                                                else -> false
                                            }
                                        }
                                ) {
                                    item(key = "__parent_back__") {
                                        val rowReq = remember { FocusRequester() }
                                        DisposableEffect(rowReq) {
                                            rowRequesters[-1] = rowReq
                                            onDispose { if (rowRequesters[-1] === rowReq) rowRequesters.remove(-1) }
                                        }
                                        KodiParentBackRow(
                                            modifier = Modifier.focusRequester(rowReq),
                                            onFocus = {
                                                focusedListRowIdx = -1
                                                pendingRowIdx = -1
                                            },
                                            onClick = onBack
                                        )
                                    }
                                    itemsIndexed(items, key = { _, it -> it.id }) { idx, item ->
                                        val rowReq = remember(idx) { FocusRequester() }
                                        DisposableEffect(idx, rowReq) {
                                            rowRequesters[idx] = rowReq
                                            onDispose { if (rowRequesters[idx] === rowReq) rowRequesters.remove(idx) }
                                        }
                                        val rowMod = Modifier
                                            .focusRequester(rowReq)
                                            .let { m -> if (idx == 0) m.focusRequester(firstRowFocusRequester) else m }
                                        KodiListRow(
                                            item = item,
                                            isEpisodeMode = isEpisodeMode,
                                            onClick = { onItemClick(item) },
                                            onContextMenu = { onItemContextMenu(item) },
                                            onFocus = {
                                                focusedListRowIdx = idx
                                                pendingRowIdx = idx
                                            },
                                            modifier = rowMod
                                        )
                                    }
                                }

                                KodiListScrollbar(
                                    listState = listState,
                                    totalRows = items.size + 1,
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .fillMaxHeight()
                                )
                            }

                            // Right Poster Column (fits available height cleanly on phone landscape & TV)
                            if (!isEpisodeMode && activeItem != null) {
                                BoxWithConstraints(
                                    modifier = Modifier
                                        .weight(0.44f)
                                        .fillMaxHeight(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val posterUrl = remember(session.serverUrl, session.userId, activeItem.id) {
                                        apiClient.primaryImageUrl(session, activeItem, maxWidth = 480)
                                    }
                                    val ratio = if (activeItem.type == "MusicAlbum") 1f else 2f / 3f
                                    val bannerAllowance = if (isCompactHeight) 28.dp else 44.dp
                                    val maxPosterWFromH = ((maxHeight - bannerAllowance).coerceAtLeast(80.dp)) * ratio
                                    val fittedWidth = minOf(maxWidth * 0.90f, maxPosterWFromH)
                                    KodiPosterFrame(
                                        item = activeItem,
                                        posterUrl = posterUrl,
                                        compact = isCompactHeight,
                                        modifier = Modifier
                                            .width(fittedWidth)
                                            .pointerInput(activeItem.id) {
                                                detectTapGestures { onItemDetail(activeItem) }
                                            }
                                    )
                                }
                            }
                        }

                        // Fixed-height bottom Kodi Media Flags Bar so LazyColumn/poster never jump vertically
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (activeItem != null) {
                                KodiMediaFlagsBar(
                                    item = activeItem,
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }

        // Floating Alphabet / Section Jump Badge Overlay (when holding Up/Down)
        AnimatedVisibility(
            visible = jumpOverlayLabel != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                color = EstuaryColors.SidebarBackground.copy(alpha = 0.95f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(2.dp, EstuaryColors.AccentBright),
                tonalElevation = 12.dp
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 32.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = jumpOverlayLabel.orEmpty(),
                        color = EstuaryColors.AccentBright,
                        fontSize = 54.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    if (!jumpOverlaySub.isNullOrBlank()) {
                        Text(
                            text = jumpOverlaySub.orEmpty(),
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (currentSortBy == "SortName" && jumpBuckets.size > 1) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            jumpBuckets.forEach { bucket ->
                                val isCurrent = bucket.label == jumpOverlayLabel
                                Text(
                                    text = bucket.label,
                                    color = if (isCurrent) EstuaryColors.AccentBright else EstuaryColors.TextSecondary.copy(alpha = 0.65f),
                                    fontSize = if (isCurrent) 13.sp else 11.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }
        }

        // Slide-out Options Drawer ("Možnosti") — focus trapped cleanly inside while open
        if (optionsOpen) {
            val isKeyboardOpen = LocalCustomKeyboardHost.current?.isOpen == true
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x88000000))
                    .pointerInput(Unit) { detectTapGestures { optionsOpen = false } }
            ) {
                Surface(
                    color = EstuaryColors.SidebarBackground,
                    modifier = Modifier
                        .width(320.dp)
                        .fillMaxHeight()
                        .focusGroup()
                        .focusProperties { onExit = { if (!isKeyboardOpen) cancelFocusChange() } }
                        .pointerInput(Unit) { detectTapGestures { /* consume */ } }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Možnosti zobrazení",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            IconButton(
                                onClick = { optionsOpen = false },
                                modifier = Modifier.estuaryFocusBorder()
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Zavřít", tint = Color.White)
                            }
                        }

                        HorizontalDivider(color = EstuaryColors.BorderSubtle)

                        if (showSortAndFilterInOptions) {
                            Text("Řadit podle", color = EstuaryColors.AccentBright, style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SORT_OPTIONS.forEachIndexed { idx, opt ->
                                    EstuaryFilterChip(
                                        selected = currentSortBy == opt.key,
                                        onClick = { onChangeSort(opt.key) },
                                        label = opt.label,
                                        modifier = if (idx == 0) Modifier.focusRequester(optionsDrawerFocusRequester) else Modifier
                                    )
                                }
                            }

                            Text("Filtry", color = EstuaryColors.AccentBright, style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                EstuaryFilterChip(
                                    selected = onlyFavorites,
                                    onClick = onToggleFavorites,
                                    label = "★ Oblíbené",
                                    selectedContainerColor = EstuaryColors.Gold.copy(alpha = 0.25f),
                                    selectedLabelColor = EstuaryColors.Gold
                                )
                                EstuaryFilterChip(
                                    selected = onlyUnwatched,
                                    onClick = onToggleUnwatched,
                                    label = "Neshlédnuté"
                                )
                            }

                            EstuaryTextInput(
                                value = textFilter,
                                onValueChange = onTextFilterChange,
                                label = "Rychlý filtr v seznamu",
                                placeholder = "Zadej část názvu...",
                                confirmLabel = "Filtrovat",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (activeItem != null) {
                            EstuaryActionButton(
                                text = "Detail a stopy (${activeItem.name})",
                                isPrimary = false,
                                onClick = {
                                    optionsOpen = false
                                    onItemDetail(activeItem)
                                },
                                modifier = if (!showSortAndFilterInOptions) {
                                    Modifier.fillMaxWidth().focusRequester(optionsDrawerFocusRequester)
                                } else {
                                    Modifier.fillMaxWidth()
                                },
                                leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) }
                            )
                            if (onToggleItemFavorite != null) {
                                val isFav = activeItem.userData?.isFavorite == true
                                EstuaryActionButton(
                                    text = if (isFav) "Odebrat z oblíbených" else "Přidat do oblíbených",
                                    isPrimary = false,
                                    onClick = {
                                        onToggleItemFavorite(activeItem)
                                        optionsOpen = false
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                            contentDescription = null,
                                            tint = if (isFav) EstuaryColors.Gold else Color.White
                                        )
                                    }
                                )
                            }
                        }

                        if (voiceSearchSupported) {
                            EstuaryActionButton(
                                text = "Hlasové vyhledávání",
                                isPrimary = false,
                                onClick = {
                                    optionsOpen = false
                                    onVoiceSearch()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                leadingIcon = { Icon(Icons.Default.Mic, contentDescription = null) }
                            )
                        }

                        EstuaryActionButton(
                            text = "Vyhledat na serveru",
                            isPrimary = false,
                            onClick = {
                                optionsOpen = false
                                onOpenSearch()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
                        )

                        EstuaryActionButton(
                            text = "Aktualizovat cache ze serveru",
                            isPrimary = false,
                            onClick = {
                                optionsOpen = false
                                onRefreshFromServer()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) }
                        )

                        EstuaryActionButton(
                            text = "Zpět na hlavní obrazovku",
                            isPrimary = true,
                            onClick = {
                                optionsOpen = false
                                onGoHome()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = { Icon(Icons.Default.Home, contentDescription = null) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KodiListScrollbar(
    listState: LazyListState,
    totalRows: Int,
    modifier: Modifier = Modifier
) {
    val visibleCount by remember(totalRows) {
        derivedStateOf { listState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1) }
    }
    if (totalRows <= visibleCount) return

    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current

    val scrollInfo by remember(totalRows) {
        derivedStateOf {
            val firstIdx = listState.firstVisibleItemIndex.coerceIn(0, (totalRows - 1).coerceAtLeast(0))
            val vis = listState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
            val maxFirst = (totalRows - vis).coerceAtLeast(1)
            val progress = (firstIdx.toFloat() / maxFirst.toFloat()).coerceIn(0f, 1f)
            val thumbRatio = (vis.toFloat() / totalRows.toFloat()).coerceIn(0.06f, 0.85f)
            progress to thumbRatio
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .width(14.dp)
            .padding(vertical = 6.dp)
            .pointerInput(totalRows) {
                detectTapGestures { offset ->
                    val heightPx = size.height.toFloat().coerceAtLeast(1f)
                    val fraction = (offset.y / heightPx).coerceIn(0f, 1f)
                    val targetIdx = ((totalRows - 1) * fraction).roundToInt().coerceIn(0, (totalRows - 1).coerceAtLeast(0))
                    coroutineScope.launch { listState.scrollToItem(targetIdx) }
                }
            }
            .pointerInput(totalRows) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    val heightPx = size.height.toFloat().coerceAtLeast(1f)
                    val fraction = (change.position.y / heightPx).coerceIn(0f, 1f)
                    val targetIdx = ((totalRows - 1) * fraction).roundToInt().coerceIn(0, (totalRows - 1).coerceAtLeast(0))
                    coroutineScope.launch { listState.scrollToItem(targetIdx) }
                }
            },
        contentAlignment = Alignment.TopCenter
    ) {
        val trackHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val progress = scrollInfo.first
        val thumbRatio = scrollInfo.second
        val thumbHeightPx = (trackHeightPx * thumbRatio).coerceAtLeast(with(density) { 26.dp.toPx() })
        val availableTravelPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(0f)
        val thumbOffsetPx = (progress * availableTravelPx).roundToInt()
        val thumbHeightDp = with(density) { thumbHeightPx.toDp() }

        Box(
            modifier = Modifier
                .width(5.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0x28FFFFFF))
        ) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(0, thumbOffsetPx) }
                    .fillMaxWidth()
                    .height(thumbHeightDp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xCCFFFFFF))
            )
        }
    }
}

@Composable
private fun KodiParentBackRow(
    modifier: Modifier = Modifier,
    onFocus: () -> Unit = {},
    onClick: () -> Unit
) {
    var hasFocus by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(KODI_ROW_HEIGHT)
            .onFocusChanged { state ->
                val now = state.isFocused || state.hasFocus
                if (hasFocus != now) {
                    hasFocus = now
                    if (now) onFocus()
                }
            }
            .background(if (hasFocus) EstuaryColors.Accent else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(modifier = Modifier.size(18.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Zpět",
                tint = Color.White,
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = "..",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = if (hasFocus) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun KodiListRow(
    item: EmbyItem,
    isEpisodeMode: Boolean,
    onClick: () -> Unit,
    onContextMenu: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier
) {
    var hasFocus by remember { mutableStateOf(false) }

    val rowTitle = remember(item.id, isEpisodeMode, item.parentIndexNumber, item.indexNumber, item.name) {
        if (isEpisodeMode) {
            val s = item.parentIndexNumber ?: 1
            val e = item.indexNumber ?: 0
            "${s}x${e.toString().padStart(2, '0')}. ${item.name}"
        } else {
            item.name
        }
    }

    val rightLabel = remember(item.id, isEpisodeMode, item.communityRating, item.productionYear) {
        when {
            isEpisodeMode -> item.communityRating?.let {
                val rounded = ((it * 10).toInt() / 10.0)
                rounded.toString()
            } ?: ""
            else -> item.productionYear?.toString() ?: ""
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(KODI_ROW_HEIGHT)
            .onFocusChanged { state ->
                val now = state.isFocused || state.hasFocus
                if (hasFocus != now) {
                    hasFocus = now
                    if (now) onFocus()
                }
            }
            .background(if (hasFocus) EstuaryColors.Accent else Color.Transparent)
            .kodiItemInteraction(onClick = onClick, onContextMenu = onContextMenu)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Kodi Watched / In-Progress / Unwatched / Collection indicator
        Box(modifier = Modifier.size(18.dp), contentAlignment = Alignment.Center) {
            when {
                item.type.equals("BoxSet", true) -> Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                item.userData?.played == true -> Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Shlédnuto",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                item.playedPercentage > 0.01f -> Icon(
                    imageVector = Icons.Default.Visibility,
                    contentDescription = "Rozkoukáno",
                    tint = if (hasFocus) Color.White else EstuaryColors.AccentBright,
                    modifier = Modifier.size(15.dp)
                )
                else -> Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(if (hasFocus) Color.White else Color(0xCCFFFFFF))
                )
            }
        }

        Text(
            text = rowTitle,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = if (hasFocus) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (item.userData?.isFavorite == true) {
            Icon(
                imageVector = Icons.Default.Favorite,
                contentDescription = "Oblíbené",
                tint = if (hasFocus) Color.White else EstuaryColors.Gold,
                modifier = Modifier.size(14.dp)
            )
        }

        if (rightLabel.isNotBlank()) {
            Text(
                text = rightLabel,
                color = if (hasFocus) Color.White else EstuaryColors.TextSecondary,
                fontSize = 14.sp,
                fontWeight = if (hasFocus) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}
