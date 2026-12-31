package cz.embyplayer.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import cz.embyplayer.emby.EmbyApiClient
import cz.embyplayer.i18n.LibraryStrings
import cz.embyplayer.i18n.LocalAppStrings
import cz.embyplayer.model.EmbyItem
import cz.embyplayer.model.ServerSession
import cz.embyplayer.state.LibraryFilterPreset
import cz.embyplayer.state.libraryYearBucket
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

private data class SortOption(val key: String, val label: String)
private data class LibraryJumpBucket(val index: Int, val label: String)

private enum class FilterTreeView {
    ITEMS,
    ROOT,
    GENRES,
    YEARS,
    RATINGS,
    STATUS
}

private data class FilterTreeEntry(
    val id: String,
    val label: String,
    val rightLabel: String = "",
    val isFolder: Boolean = false,
    val isSelected: Boolean = false,
    val isResetAction: Boolean = false,
    val onClick: () -> Unit
)

@OptIn(ExperimentalFoundationApi::class)
private val LibraryNoOpBringIntoViewSpec = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = 0f
}

private val KODI_ROW_HEIGHT = 44.dp

private fun librarySortOptions(lib: LibraryStrings) = listOf(
    SortOption("SortName", lib.sortName),
    SortOption("DateCreated", lib.sortDateAdded),
    SortOption("PremiereDate", lib.sortReleaseYear),
    SortOption("CommunityRating", lib.sortRating)
)

private fun formatYearBucketLabel(bucket: String, lib: LibraryStrings): String =
    if (bucket == "Starší (< 1990)") lib.olderYearsBucket else bucket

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

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun KodiMediaListScreen(
    headerPath: String,
    session: ServerSession,
    apiClient: EmbyApiClient,
    items: List<EmbyItem>,
    allItemsForFilterCounts: List<EmbyItem> = items,
    totalCount: Int,
    currentSortBy: String,
    onlyFavorites: Boolean,
    onlyUnwatched: Boolean,
    onlyInProgress: Boolean = false,
    selectedGenre: String? = null,
    selectedYearBucket: String? = null,
    selectedMinRating: Int? = null,
    initialFilterPreset: LibraryFilterPreset = LibraryFilterPreset.NONE,
    textFilter: String,
    isLoading: Boolean,
    isSyncing: Boolean,
    isEpisodeMode: Boolean,
    showSortAndFilterInOptions: Boolean,
    clockText: String,
    dateText: String = "",
    weatherData: cz.embyplayer.weather.WeatherData? = null,
    useFahrenheit: Boolean = false,
    showTopBarClock: Boolean = true,
    showTopBarDate: Boolean = true,
    showTopBarWeather: Boolean = true,
    onWeatherClick: (() -> Unit)? = null,
    voiceSearchSupported: Boolean,
    onChangeSort: (String) -> Unit,
    onToggleFavorites: () -> Unit,
    onToggleUnwatched: () -> Unit,
    onToggleInProgress: () -> Unit = {},
    onSelectGenre: (String?) -> Unit = {},
    onSelectYearBucket: (String?) -> Unit = {},
    onSelectMinRating: (Int?) -> Unit = {},
    onResetAllFilters: () -> Unit = {},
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
    initialSelectedItemId: String? = null,
    onSelectedItemChanged: (String) -> Unit = {},
    onRegisterRecoverFocus: ((() -> Boolean)?) -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val lib = strings.library
    val sortOptions = remember(lib) { librarySortOptions(lib) }
    var optionsOpen by remember { mutableStateOf(false) }
    var wasOptionsOpen by remember { mutableStateOf(false) }
    var filterTreeView by remember(headerPath, initialFilterPreset) {
        mutableStateOf(
            when (initialFilterPreset) {
                LibraryFilterPreset.MENU_ROOT -> FilterTreeView.ROOT
                LibraryFilterPreset.GENRES -> FilterTreeView.GENRES
                LibraryFilterPreset.YEARS -> FilterTreeView.YEARS
                LibraryFilterPreset.RATINGS -> FilterTreeView.RATINGS
                else -> FilterTreeView.ITEMS
            }
        )
    }
    var isCursorInList by remember { mutableStateOf(true) }
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()
    val backButtonFocusRequester = remember { FocusRequester() }
    val firstRowFocusRequester = remember { FocusRequester() }
    val optionsFocusRequester = remember { FocusRequester() }
    val playActionFocusRequester = remember { FocusRequester() }
    val favActionFocusRequester = remember { FocusRequester() }
    val emptyOptionsFocusRequester = remember { FocusRequester() }
    val optionsDrawerFocusRequester = remember { FocusRequester() }
    val jumpStripFocusRequester = remember { FocusRequester() }
    val listState = remember(headerPath) { LazyListState() }

    // -1 = "..", 0..items.lastIndex = item row
    val initialRowIdx = remember(headerPath) {
        if (filterTreeView != FilterTreeView.ITEMS) 0
        else initialSelectedItemId?.let { id -> items.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: 0
    }
    var focusedListRowIdx by remember(headerPath) { mutableIntStateOf(initialRowIdx) }
    var pendingRowIdx by remember(headerPath) { mutableIntStateOf(initialRowIdx) }
    var rowNavJob by remember(headerPath) { mutableStateOf<Job?>(null) }
    val rowRequesters = remember(headerPath) { mutableMapOf<Int, FocusRequester>() }

    // Immediate highlight uses focusedListRowIdx; heavy preview (poster/overview/flags/backdrop) settles after 200ms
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
            delay(200.milliseconds)
            previewItem = targetPreviewItem
            onItemFocus(targetPreviewItem)
        }
    }
    val activeItem = previewItem ?: targetPreviewItem

    fun selectListRow(idx: Int, item: EmbyItem, rowReq: FocusRequester) {
        isCursorInList = true
        focusedListRowIdx = idx
        pendingRowIdx = idx
        previewItem = item
        onSelectedItemChanged(item.id)
        onItemFocus(item)
        runCatching { rowReq.requestFocus() }
    }

    var lastInitializedHeader by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(items.isNotEmpty(), headerPath) {
        if (!items.isNotEmpty()) {
            lastInitializedHeader = null
        } else if (lastInitializedHeader != headerPath) {
            if (filterTreeView != FilterTreeView.ITEMS) {
                lastInitializedHeader = headerPath
                return@LaunchedEffect
            }
            val targetIdx = initialSelectedItemId
                ?.let { id -> items.indexOfFirst { it.id == id } }
                ?.takeIf { it >= 0 }
                ?: 0
            focusedListRowIdx = targetIdx
            pendingRowIdx = targetIdx
            previewItem = items[targetIdx]
            onItemFocus(items[targetIdx])
            val restoredTopRowOffset = if (showSortAndFilterInOptions && !isEpisodeMode) 2 else 1
            val lazyIdx = targetIdx + restoredTopRowOffset
            if (targetIdx > 0) {
                listState.scrollToItem((lazyIdx - 3).coerceAtLeast(0), 0)
            }
            repeat(12) { attempt ->
                withFrameNanos { }
                if (targetIdx > 0 && attempt == 1) {
                    val info = listState.layoutInfo
                    val vis = info.visibleItemsInfo.firstOrNull { it.index == lazyIdx }
                    val vStart = info.viewportStartOffset + info.beforeContentPadding
                    val vEnd = info.viewportEndOffset - info.afterContentPadding
                    if (vis == null || vis.offset < vStart || vis.offset + vis.size > vEnd) {
                        listState.scrollToItem(lazyIdx, 0)
                        withFrameNanos { }
                    }
                }
                val target = rowRequesters[targetIdx] ?: if (targetIdx == 0) firstRowFocusRequester else null
                if (target != null && runCatching { target.requestFocus() }.isSuccess) {
                    lastInitializedHeader = headerPath
                    return@LaunchedEffect
                }
                delay(20.milliseconds)
            }
            lastInitializedHeader = headerPath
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

    val hasFilterEntryRow = showSortAndFilterInOptions && !isEpisodeMode
    val isFilterTreeMode = hasFilterEntryRow && filterTreeView != FilterTreeView.ITEMS
    val minRowIdx = if (isFilterTreeMode) -1 else if (hasFilterEntryRow) -2 else -1
    val topRowOffset = if (isFilterTreeMode) 1 else if (hasFilterEntryRow) 2 else 1

    val activeFilterParts = remember(
        selectedGenre,
        selectedYearBucket,
        selectedMinRating,
        onlyFavorites,
        onlyUnwatched,
        onlyInProgress,
        textFilter,
        lib
    ) {
        buildList {
            if (!selectedGenre.isNullOrBlank()) add(selectedGenre)
            if (!selectedYearBucket.isNullOrBlank()) add(formatYearBucketLabel(selectedYearBucket, lib))
            if (selectedMinRating != null) add("★ $selectedMinRating+")
            if (onlyInProgress) add(lib.statusInProgress)
            else if (onlyUnwatched) add(lib.statusUnwatched)
            if (onlyFavorites) add(lib.statusFavorites)
            if (textFilter.isNotBlank()) add("\"${textFilter.trim()}\"")
        }
    }
    val hasActiveFilters = activeFilterParts.isNotEmpty()
    val activeFilterSummary = activeFilterParts.joinToString(", ")

    val filterEntries = remember(
        filterTreeView,
        allItemsForFilterCounts,
        selectedGenre,
        selectedYearBucket,
        selectedMinRating,
        onlyFavorites,
        onlyUnwatched,
        onlyInProgress,
        hasActiveFilters,
        lib
    ) {
        when (filterTreeView) {
            FilterTreeView.ITEMS -> emptyList()
            FilterTreeView.ROOT -> buildList {
                val genreCount = allItemsForFilterCounts.flatMap { it.genres }.distinct().size
                val yearCount = allItemsForFilterCounts.mapNotNull { libraryYearBucket(it.productionYear) }.distinct().size
                add(
                    FilterTreeEntry(
                        id = "root_genres",
                        label = lib.filterGenres,
                        rightLabel = selectedGenre ?: lib.genreCountLabel(genreCount),
                        isFolder = true,
                        isSelected = selectedGenre != null,
                        onClick = { filterTreeView = FilterTreeView.GENRES }
                    )
                )
                add(
                    FilterTreeEntry(
                        id = "root_years",
                        label = lib.filterYears,
                        rightLabel = selectedYearBucket?.let { formatYearBucketLabel(it, lib) } ?: lib.groupCountLabel(yearCount),
                        isFolder = true,
                        isSelected = selectedYearBucket != null,
                        onClick = { filterTreeView = FilterTreeView.YEARS }
                    )
                )
                add(
                    FilterTreeEntry(
                        id = "root_ratings",
                        label = lib.filterRatings,
                        rightLabel = selectedMinRating?.let { "★ $it+" } ?: lib.filterAll,
                        isFolder = true,
                        isSelected = selectedMinRating != null,
                        onClick = { filterTreeView = FilterTreeView.RATINGS }
                    )
                )
                val statusLabel = when {
                    onlyInProgress && onlyFavorites -> "${lib.statusInProgress}, ${lib.statusFavorites}"
                    onlyUnwatched && onlyFavorites -> "${lib.statusUnwatched}, ${lib.statusFavorites}"
                    onlyInProgress -> lib.statusInProgress
                    onlyUnwatched -> lib.statusUnwatched
                    onlyFavorites -> lib.statusFavorites
                    else -> lib.filterAll
                }
                add(
                    FilterTreeEntry(
                        id = "root_status",
                        label = lib.filterStatus,
                        rightLabel = statusLabel,
                        isFolder = true,
                        isSelected = onlyFavorites || onlyUnwatched || onlyInProgress,
                        onClick = { filterTreeView = FilterTreeView.STATUS }
                    )
                )
                if (hasActiveFilters) {
                    add(
                        FilterTreeEntry(
                            id = "root_reset",
                            label = lib.resetAllFilters,
                            rightLabel = "${items.size} / ${allItemsForFilterCounts.size}",
                            isResetAction = true,
                            onClick = {
                                onResetAllFilters()
                                filterTreeView = FilterTreeView.ITEMS
                            }
                        )
                    )
                }
            }
            FilterTreeView.GENRES -> buildList {
                add(
                    FilterTreeEntry(
                        id = "genre_all",
                        label = lib.filterAllGenres,
                        rightLabel = "${allItemsForFilterCounts.size}",
                        isSelected = selectedGenre == null,
                        onClick = {
                            onSelectGenre(null)
                            filterTreeView = FilterTreeView.ITEMS
                        }
                    )
                )
                val counts = mutableMapOf<String, Int>()
                allItemsForFilterCounts.forEach { item ->
                    item.genres.distinct().forEach { g ->
                        if (g.isNotBlank()) counts[g] = (counts[g] ?: 0) + 1
                    }
                }
                counts.entries.sortedBy { it.key.lowercase() }.forEach { (genre, cnt) ->
                    val active = selectedGenre.equals(genre, ignoreCase = true)
                    add(
                        FilterTreeEntry(
                            id = "genre_$genre",
                            label = genre,
                            rightLabel = "$cnt",
                            isSelected = active,
                            onClick = {
                                onSelectGenre(if (active) null else genre)
                                filterTreeView = FilterTreeView.ITEMS
                            }
                        )
                    )
                }
            }
            FilterTreeView.YEARS -> buildList {
                val orderedBuckets = listOf("2020–2026", "2010–2019", "2000–2009", "1990–1999", "Starší (< 1990)")
                add(
                    FilterTreeEntry(
                        id = "year_all",
                        label = lib.filterAllYears,
                        rightLabel = "${allItemsForFilterCounts.size}",
                        isSelected = selectedYearBucket == null,
                        onClick = {
                            onSelectYearBucket(null)
                            filterTreeView = FilterTreeView.ITEMS
                        }
                    )
                )
                orderedBuckets.forEach { bucket ->
                    val cnt = allItemsForFilterCounts.count { libraryYearBucket(it.productionYear) == bucket }
                    if (cnt > 0) {
                        val active = selectedYearBucket == bucket
                        add(
                            FilterTreeEntry(
                                id = "year_$bucket",
                                label = formatYearBucketLabel(bucket, lib),
                                rightLabel = "$cnt",
                                isSelected = active,
                                onClick = {
                                    onSelectYearBucket(if (active) null else bucket)
                                    filterTreeView = FilterTreeView.ITEMS
                                }
                            )
                        )
                    }
                }
            }
            FilterTreeView.RATINGS -> buildList {
                add(
                    FilterTreeEntry(
                        id = "rating_all",
                        label = lib.filterAnyRating,
                        rightLabel = "${allItemsForFilterCounts.size}",
                        isSelected = selectedMinRating == null,
                        onClick = {
                            onSelectMinRating(null)
                            filterTreeView = FilterTreeView.ITEMS
                        }
                    )
                )
                listOf(9, 8, 7, 6, 5).forEach { min ->
                    val cnt = allItemsForFilterCounts.count { (it.communityRating ?: 0f) >= min.toFloat() }
                    if (cnt > 0) {
                        val active = selectedMinRating == min
                        add(
                            FilterTreeEntry(
                                id = "rating_$min",
                                label = "★ $min+",
                                rightLabel = "$cnt",
                                isSelected = active,
                                onClick = {
                                    onSelectMinRating(if (active) null else min)
                                    filterTreeView = FilterTreeView.ITEMS
                                }
                            )
                        )
                    }
                }
            }
            FilterTreeView.STATUS -> buildList {
                val unwatchedCnt = allItemsForFilterCounts.count { it.userData?.played != true }
                val inProgCnt = allItemsForFilterCounts.count { it.playedPercentage > 0.01f && it.userData?.played != true }
                val favCnt = allItemsForFilterCounts.count { it.userData?.isFavorite == true }
                add(
                    FilterTreeEntry(
                        id = "status_all",
                        label = lib.filterAllItems,
                        rightLabel = "${allItemsForFilterCounts.size}",
                        isSelected = !onlyFavorites && !onlyUnwatched && !onlyInProgress,
                        onClick = {
                            if (onlyFavorites) onToggleFavorites()
                            if (onlyUnwatched) onToggleUnwatched()
                            if (onlyInProgress) onToggleInProgress()
                            filterTreeView = FilterTreeView.ITEMS
                        }
                    )
                )
                add(
                    FilterTreeEntry(
                        id = "status_unwatched",
                        label = lib.statusUnwatched,
                        rightLabel = "$unwatchedCnt",
                        isSelected = onlyUnwatched,
                        onClick = {
                            onToggleUnwatched()
                            filterTreeView = FilterTreeView.ITEMS
                        }
                    )
                )
                add(
                    FilterTreeEntry(
                        id = "status_inprogress",
                        label = lib.statusInProgress,
                        rightLabel = "$inProgCnt",
                        isSelected = onlyInProgress,
                        onClick = {
                            onToggleInProgress()
                            filterTreeView = FilterTreeView.ITEMS
                        }
                    )
                )
                add(
                    FilterTreeEntry(
                        id = "status_favorites",
                        label = lib.statusFavorites,
                        rightLabel = "$favCnt",
                        isSelected = onlyFavorites,
                        onClick = {
                            onToggleFavorites()
                            filterTreeView = FilterTreeView.ITEMS
                        }
                    )
                )
            }
        }
    }

    val activeRowCount = if (isFilterTreeMode) filterEntries.size else items.size

    fun handleTreeBack(): Boolean {
        return when (filterTreeView) {
            FilterTreeView.ITEMS -> false
            FilterTreeView.ROOT -> {
                filterTreeView = FilterTreeView.ITEMS
                pendingRowIdx = if (hasFilterEntryRow) -1 else 0
                true
            }
            FilterTreeView.GENRES,
            FilterTreeView.YEARS,
            FilterTreeView.RATINGS,
            FilterTreeView.STATUS -> {
                filterTreeView = FilterTreeView.ROOT
                pendingRowIdx = 0
                true
            }
        }
    }

    var lastFilterTreeView by remember(headerPath) { mutableStateOf(filterTreeView) }
    LaunchedEffect(filterTreeView) {
        if (filterTreeView == lastFilterTreeView) return@LaunchedEffect
        lastFilterTreeView = filterTreeView
        pendingRowIdx = 0
        isCursorInList = true
        listState.scrollToItem(0, 0)
        repeat(6) {
            withFrameNanos { }
            val req = rowRequesters[0] ?: rowRequesters[-1]
            if (req != null && runCatching { req.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }

    fun moveListRowFocus(targetRowIdx: Int) {
        val maxIdx = (activeRowCount - 1).coerceAtLeast(minRowIdx)
        val clamped = targetRowIdx.coerceIn(minRowIdx, maxIdx)
        pendingRowIdx = clamped
        isCursorInList = true
        if (!isFilterTreeMode && clamped in items.indices) {
            focusedListRowIdx = clamped
        }
        val lazyIdx = clamped + topRowOffset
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
            val rowPx = (curInfo.visibleItemsInfo.firstOrNull()?.size ?: 88).coerceAtLeast(1)
            val viewportHeight = (curEnd - curStart).coerceAtLeast(rowPx)
            val rowsPerScreen = (viewportHeight / rowPx).coerceAtLeast(1)

            if (curItem != null) {
                if (curItem.offset < curStart) {
                    listState.scrollToItem(lazyIdx, 0)
                } else if (curItem.offset + curItem.size > curEnd) {
                    val targetFirst = (lazyIdx - rowsPerScreen + 1).coerceAtLeast(0)
                    listState.scrollToItem(targetFirst, 0)
                }
            } else {
                val firstVis = curInfo.visibleItemsInfo.firstOrNull()?.index ?: 0
                if (lazyIdx <= firstVis) {
                    listState.scrollToItem(lazyIdx, 0)
                } else {
                    val targetFirst = (lazyIdx - rowsPerScreen + 1).coerceAtLeast(0)
                    listState.scrollToItem(targetFirst, 0)
                }
            }

            for (attempt in 0 until 8) {
                withFrameNanos { }
                if (pendingRowIdx != clamped) return@launch
                val req = rowRequesters[clamped]
                if (req != null && runCatching { req.requestFocus() }.isSuccess) {
                    return@launch
                }
            }
        }
    }

    val sortLabel = sortOptions.firstOrNull { it.key == currentSortBy }?.label
        ?: if (isEpisodeMode) lib.sortEpisode else lib.sortName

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

    val showJumpStrip = !isFilterTreeMode && items.size >= 15 && jumpBuckets.size > 1
    val currentBucketIdx = remember(jumpBuckets, focusedListRowIdx) {
        if (jumpBuckets.isEmpty()) 0
        else jumpBuckets.indexOfLast { it.index <= focusedListRowIdx.coerceAtLeast(0) }.coerceAtLeast(0)
    }

    fun jumpListToBucket(targetBucket: LibraryJumpBucket) {
        val targetIdx = targetBucket.index.coerceIn(0, items.lastIndex)
        pendingRowIdx = targetIdx
        focusedListRowIdx = targetIdx
        rowNavJob?.cancel()
        rowNavJob = coroutineScope.launch {
            listState.scrollToItem(targetIdx + topRowOffset, 0)
        }
    }

    fun focusLeftActionButtons() {
        isCursorInList = false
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
    }

    fun handleListVerticalKey(ev: KeyEvent): Boolean {
        if (ev.key != Key.DirectionDown && ev.key != Key.DirectionUp) return false
        if (ev.type == KeyEventType.KeyUp) return true
        if (ev.type != KeyEventType.KeyDown) return false

        val dir = if (ev.key == Key.DirectionDown) 1 else -1
        if (dir == -1 && pendingRowIdx <= minRowIdx) {
            isCursorInList = false
            if (!focusManager.moveFocus(FocusDirection.Up)) {
                runCatching { backButtonFocusRequester.requestFocus() }
            }
            return true
        }
        moveListRowFocus(pendingRowIdx + dir)
        return true
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .displayCutoutPadding()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown && (keyEvent.key == Key.Back || keyEvent.key == Key.Escape)) {
                    if (optionsOpen) {
                        optionsOpen = false
                        true
                    } else if (handleTreeBack()) {
                        true
                    } else {
                        false
                    }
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
                    EstuaryBackButton(
                        onClick = { if (!handleTreeBack()) onBack() },
                        contentDescription = lib.backLabel,
                        size = if (isCompactUi) 34.dp else 38.dp,
                        onFocused = { isCursorInList = false },
                        onExitLeft = {
                            isCursorInList = false
                            optionsOpen = true
                        },
                        modifier = Modifier
                            .focusRequester(backButtonFocusRequester)
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown &&
                                    (ev.key == Key.DirectionDown || ev.key == Key.DirectionRight)
                                ) {
                                    if (activeRowCount > 0 || hasFilterEntryRow) {
                                        val fallbackIdx = if (pendingRowIdx >= minRowIdx) pendingRowIdx else 0
                                        moveListRowFocus(if (ev.key == Key.DirectionRight) minRowIdx else fallbackIdx)
                                    } else {
                                        runCatching { emptyOptionsFocusRequester.requestFocus() }
                                    }
                                    true
                                } else {
                                    false
                                }
                            }
                    )
                    Column {
                        val displayHeader = when (filterTreeView) {
                            FilterTreeView.ITEMS -> if (hasActiveFilters) "$headerPath • $activeFilterSummary" else headerPath
                            FilterTreeView.ROOT -> "$headerPath / ${lib.filterTitle}"
                            FilterTreeView.GENRES -> "$headerPath / ${lib.filterTitle} / ${lib.filterGenres}"
                            FilterTreeView.YEARS -> "$headerPath / ${lib.filterTitle} / ${lib.filterYears}"
                            FilterTreeView.RATINGS -> "$headerPath / ${lib.filterTitle} / ${lib.filterRatings}"
                            FilterTreeView.STATUS -> "$headerPath / ${lib.filterTitle} / ${lib.filterStatus}"
                        }
                        Text(
                            text = displayHeader,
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
                            val subText = if (isFilterTreeMode) {
                                lib.chooseFilterLine(filterEntries.size)
                            } else {
                                val displayTotal = totalCount.coerceAtLeast(items.size)
                                val displayPos = if (items.isEmpty() || focusedListRowIdx < 0) {
                                    0
                                } else {
                                    (focusedListRowIdx + 1).coerceAtMost(items.size)
                                }
                                lib.sortByLine(sortLabel, displayPos, displayTotal)
                            }
                            Text(
                                text = subText,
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

                KodiClockText(
                    clockText = clockText,
                    compact = isCompactUi,
                    dateText = dateText,
                    weather = weatherData,
                    useFahrenheit = useFahrenheit,
                    showClock = showTopBarClock,
                    showDate = showTopBarDate,
                    showWeather = showTopBarWeather,
                    onWeatherClick = onWeatherClick
                )
            }

            Spacer(modifier = Modifier.height(if (isCompactUi) 6.dp else 14.dp))

            if (isLoading && items.isEmpty() && !isFilterTreeMode) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(color = EstuaryColors.AccentBright)
                        Text(lib.loadingItems, color = EstuaryColors.TextSecondary)
                    }
                }
            } else if (items.isEmpty() && !isFilterTreeMode) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(lib.emptyFiltered, color = EstuaryColors.TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (hasActiveFilters) {
                                EstuaryActionButton(
                                    text = lib.resetFilters,
                                    onClick = onResetAllFilters,
                                    modifier = Modifier.focusRequester(emptyOptionsFocusRequester)
                                )
                                EstuaryActionButton(
                                    text = lib.optionsAndFilters,
                                    isPrimary = false,
                                    onClick = { optionsOpen = true }
                                )
                            } else {
                                EstuaryActionButton(
                                    text = lib.optionsAndFilters,
                                    onClick = { optionsOpen = true },
                                    modifier = Modifier.focusRequester(emptyOptionsFocusRequester)
                                )
                            }
                            EstuaryActionButton(lib.backLabel, isPrimary = false, onClick = onBack)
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
                                .clip(EstuaryShapes.Panel)
                                .background(EstuaryColors.SurfaceGlass, EstuaryShapes.Panel)
                                .border(1.dp, EstuaryColors.BorderSubtle, EstuaryShapes.Panel)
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
                                        .clip(EstuaryShapes.RowItem)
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
                                        text = strings.common.options,
                                        isPrimary = false,
                                        onClick = { optionsOpen = true }
                                    )
                                    EstuaryActionButton(
                                        text = strings.common.play,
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
                                                    EstuaryShapes.Button
                                                )
                                        ) {
                                            Icon(
                                                imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                contentDescription = lib.favorite,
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
                        CompositionLocalProvider(LocalBringIntoViewSpec provides LibraryNoOpBringIntoViewSpec) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .mouseVerticalScroll(listState)
                                .padding(end = 12.dp)
                                .onPreviewKeyEvent { ev -> handleListVerticalKey(ev) }
                        ) {
                            item(key = "__parent_back__") {
                                val rowReq = remember { FocusRequester() }
                                DisposableEffect(rowReq, minRowIdx) {
                                    rowRequesters[minRowIdx] = rowReq
                                    onDispose { if (rowRequesters[minRowIdx] === rowReq) rowRequesters.remove(minRowIdx) }
                                }
                                KodiParentBackRow(
                                    isSelected = isCursorInList && pendingRowIdx == minRowIdx,
                                    isCursorInList = isCursorInList,
                                    modifier = Modifier.focusRequester(rowReq),
                                    onFocus = {
                                        isCursorInList = true
                                        pendingRowIdx = minRowIdx
                                        if (!isFilterTreeMode) focusedListRowIdx = minRowIdx
                                    },
                                    onClick = { if (!handleTreeBack()) onBack() }
                                )
                            }
                            if (isFilterTreeMode) {
                                itemsIndexed(filterEntries, key = { _, e -> e.id }) { idx, entry ->
                                    val rowReq = remember(entry.id) { FocusRequester() }
                                    DisposableEffect(idx, rowReq) {
                                        rowRequesters[idx] = rowReq
                                        onDispose { if (rowRequesters[idx] === rowReq) rowRequesters.remove(idx) }
                                    }
                                    KodiFilterMenuRow(
                                        entry = entry,
                                        isSelected = isCursorInList && pendingRowIdx == idx,
                                        isCursorInList = isCursorInList,
                                        onFocus = {
                                            isCursorInList = true
                                            pendingRowIdx = idx
                                        },
                                        modifier = Modifier.focusRequester(rowReq)
                                    )
                                }
                            } else {
                                if (hasFilterEntryRow) {
                                    item(key = "__filter_menu__") {
                                        val rowReq = remember { FocusRequester() }
                                        DisposableEffect(rowReq) {
                                            rowRequesters[-1] = rowReq
                                            onDispose { if (rowRequesters[-1] === rowReq) rowRequesters.remove(-1) }
                                        }
                                        KodiFilterMenuRow(
                                            entry = FilterTreeEntry(
                                                id = "__filter_menu__",
                                                label = lib.filterAction,
                                                rightLabel = if (hasActiveFilters) activeFilterSummary else lib.filterHintRight,
                                                isFolder = true,
                                                isSelected = hasActiveFilters,
                                                onClick = { filterTreeView = FilterTreeView.ROOT }
                                            ),
                                            isSelected = isCursorInList && pendingRowIdx == -1,
                                            isCursorInList = isCursorInList,
                                            onFocus = {
                                                isCursorInList = true
                                                pendingRowIdx = -1
                                            },
                                            modifier = Modifier.focusRequester(rowReq)
                                        )
                                    }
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
                                        isSelected = isCursorInList && pendingRowIdx == idx,
                                        isCursorInList = isCursorInList,
                                        onClick = {
                                            onSelectedItemChanged(item.id)
                                            onItemClick(item)
                                        },
                                        onPointerClick = {
                                            if (isCursorInList && pendingRowIdx == idx) {
                                                onSelectedItemChanged(item.id)
                                                onItemClick(item)
                                            } else {
                                                selectListRow(idx, item, rowReq)
                                            }
                                        },
                                        onContextMenu = {
                                            selectListRow(idx, item, rowReq)
                                            onItemContextMenu(item)
                                        },
                                        onFocus = {
                                            isCursorInList = true
                                            focusedListRowIdx = idx
                                            pendingRowIdx = idx
                                        },
                                        modifier = rowMod
                                    )
                                }
                            }
                        }
                        }
                        KodiListScrollbar(
                            listState = listState,
                            totalRows = activeRowCount + topRowOffset,
                            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight()
                        )
                    }

                    if (!isFilterTreeMode && pendingRowIdx >= 0 && activeItem != null) {
                        KodiMediaFlagsBar(item = activeItem)
                    }
                }
            } else {
                // Authentic Kodi Estuary 3-Column (Movies/Series/Seasons) or 2-Column (Episodes) TV/Desktop Layout
                val showItemPreview = !isFilterTreeMode && pendingRowIdx >= 0 && activeItem != null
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
                            if (showItemPreview) {
                                if (isEpisodeMode) {
                                    val thumbUrl = apiClient.thumbOrPrimaryUrl(session, activeItem, maxWidth = 600)
                                    val summary = activeItem.primaryMediaSummary()
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(16f / 9f)
                                            .graphicsLayer {
                                                shadowElevation = 10.dp.toPx()
                                                shape = EstuaryShapes.Card
                                                clip = true
                                            }
                                            .border(1.5.dp, EstuaryColors.SurfaceTopHighlight, EstuaryShapes.Card)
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
                                        val miniItems = buildList {
                                            summary?.hdrLabel?.let { add(it to true) }
                                            summary?.shortResolutionLabel?.let { add(it to false) }
                                            summary?.audioCodec?.let { add(it to false) }
                                            if (summary?.hdrLabel == null) {
                                                summary?.aspectRatio?.let { add(it to false) }
                                            }
                                        }
                                        if (miniItems.isNotEmpty()) {
                                            Row(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(5.dp),
                                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                miniItems.forEach { (label, isHdr) ->
                                                    val style = if (isHdr) hdrBadgeStyle(label, compactSurface = true) else null
                                                    Box(
                                                        modifier = Modifier
                                                            .background(
                                                                style?.containerColor ?: Color(0xCC04121F),
                                                                RoundedCornerShape(4.dp)
                                                            )
                                                            .border(
                                                                1.dp,
                                                                style?.borderColor ?: Color(0x40FFFFFF),
                                                                RoundedCornerShape(4.dp)
                                                            )
                                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                                    ) {
                                                        Text(
                                                            text = label,
                                                            color = style?.contentColor ?: EstuaryColors.AccentBright,
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                }
                                            }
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
                                        ?: lib.noInfoAvailable
                                    Text(
                                        text = overview,
                                        color = EstuaryColors.TextPrimary.copy(alpha = 0.9f),
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp
                                    )
                                }
                            } else {
                                val panelTitle = when {
                                    isFilterTreeMode -> when (filterTreeView) {
                                        FilterTreeView.ROOT -> lib.filterTitle
                                        FilterTreeView.GENRES -> lib.filterGenres
                                        FilterTreeView.YEARS -> lib.filterYears
                                        FilterTreeView.RATINGS -> lib.filterRatings
                                        FilterTreeView.STATUS -> lib.filterStatus
                                        FilterTreeView.ITEMS -> lib.filterTitle
                                    }
                                    pendingRowIdx == -1 && hasFilterEntryRow -> lib.filterLibraryTitle
                                    else -> lib.backLabel
                                }
                                val panelDesc = when {
                                    isFilterTreeMode || (pendingRowIdx == -1 && hasFilterEntryRow) -> buildString {
                                        append(lib.filterPaneDescription)
                                        if (hasActiveFilters) {
                                            append("\n\n")
                                            append(lib.activeFiltersLabel(activeFilterSummary))
                                        }
                                        append("\n\n")
                                        append(lib.shownCountLabel(items.size, allItemsForFilterCounts.size))
                                    }
                                    else -> lib.backOneLevelDesc
                                }
                                Text(
                                    text = panelTitle,
                                    color = Color.White,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = panelDesc,
                                    color = EstuaryColors.TextPrimary.copy(alpha = 0.85f),
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val canPlayDirectly = showItemPreview &&
                                !isEpisodeMode &&
                                !activeItem.type.equals("Series", true) &&
                                !activeItem.type.equals("Season", true)
                            val showFavAction = showItemPreview && onToggleItemFavorite != null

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
                                    .estuaryFocusBorder(shape = EstuaryShapes.Button)
                                    .background(Color(0x99071E33), EstuaryShapes.Button)
                                    .clickable { optionsOpen = true }
                                    .padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = null, tint = EstuaryColors.AccentBright, modifier = Modifier.size(17.dp))
                                Text(lib.optionsArrowLabel, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 13.sp)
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
                                        .estuaryFocusBorder(shape = EstuaryShapes.Button)
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
                                            ),
                                            EstuaryShapes.Button
                                        )
                                        .clickable { onItemPlay(activeItem) }
                                        .padding(horizontal = 11.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                                    Text(strings.common.play, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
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
                                        .estuaryFocusBorder(shape = EstuaryShapes.Button)
                                        .background(
                                            if (isFav) EstuaryColors.Gold.copy(alpha = 0.25f) else Color(0x99071E33),
                                            EstuaryShapes.Button
                                        )
                                        .clickable { onToggleItemFavorite(activeItem) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = if (isFav) lib.removeFromFavorites else lib.addToFavorites,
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
                            BoxWithConstraints(
                                modifier = Modifier
                                    .weight(if (isEpisodeMode) 1f else 0.56f)
                                    .fillMaxHeight()
                                    .clip(EstuaryShapes.Panel)
                                    .background(EstuaryColors.SurfaceGlass, EstuaryShapes.Panel)
                                    .border(1.dp, EstuaryColors.BorderSubtle, EstuaryShapes.Panel)
                            ) {
                                val density = LocalDensity.current
                                val rowHeightPx = with(density) { KODI_ROW_HEIGHT.roundToPx() + 1.dp.roundToPx() * 2 }.coerceAtLeast(1)
                                val verticalMarginPx = with(density) { 8.dp.roundToPx() }
                                val availableHeightPx = (with(density) { maxHeight.roundToPx() } - verticalMarginPx * 2).coerceAtLeast(0)
                                val exactViewportHeight = if (availableHeightPx >= rowHeightPx) {
                                    val rowsPerScreen = availableHeightPx / rowHeightPx
                                    with(density) { (rowsPerScreen * rowHeightPx).toDp() }
                                } else {
                                    with(density) { availableHeightPx.toDp() }
                                }
                                CompositionLocalProvider(LocalBringIntoViewSpec provides LibraryNoOpBringIntoViewSpec) {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .fillMaxWidth()
                                        .height(exactViewportHeight)
                                        .mouseVerticalScroll(listState)
                                        .padding(end = 16.dp)
                                        .onPreviewKeyEvent { ev ->
                                            if (ev.key == Key.DirectionDown || ev.key == Key.DirectionUp) {
                                                return@onPreviewKeyEvent handleListVerticalKey(ev)
                                            }
                                            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                            when (ev.key) {
                                                Key.DirectionLeft -> {
                                                    if (!handleTreeBack()) {
                                                        isCursorInList = false
                                                        optionsOpen = true
                                                    }
                                                    true
                                                }
                                                Key.DirectionRight -> {
                                                    if (showJumpStrip) {
                                                        isCursorInList = false
                                                        if (runCatching { jumpStripFocusRequester.requestFocus() }.isFailure) {
                                                            focusLeftActionButtons()
                                                        }
                                                    } else {
                                                        focusLeftActionButtons()
                                                    }
                                                    true
                                                }
                                                else -> false
                                            }
                                        }
                                ) {
                                    item(key = "__parent_back__") {
                                        val rowReq = remember { FocusRequester() }
                                        DisposableEffect(rowReq, minRowIdx) {
                                            rowRequesters[minRowIdx] = rowReq
                                            onDispose { if (rowRequesters[minRowIdx] === rowReq) rowRequesters.remove(minRowIdx) }
                                        }
                                        KodiParentBackRow(
                                            isSelected = isCursorInList && pendingRowIdx == minRowIdx,
                                            isCursorInList = isCursorInList,
                                            modifier = Modifier.focusRequester(rowReq),
                                            onFocus = {
                                                isCursorInList = true
                                                pendingRowIdx = minRowIdx
                                                if (!isFilterTreeMode) focusedListRowIdx = minRowIdx
                                            },
                                            onClick = { if (!handleTreeBack()) onBack() }
                                        )
                                    }
                                    if (isFilterTreeMode) {
                                        itemsIndexed(filterEntries, key = { _, e -> e.id }) { idx, entry ->
                                            val rowReq = remember(entry.id) { FocusRequester() }
                                            DisposableEffect(idx, rowReq) {
                                                rowRequesters[idx] = rowReq
                                                onDispose { if (rowRequesters[idx] === rowReq) rowRequesters.remove(idx) }
                                            }
                                            KodiFilterMenuRow(
                                                entry = entry,
                                                isSelected = isCursorInList && pendingRowIdx == idx,
                                                isCursorInList = isCursorInList,
                                                onFocus = {
                                                    isCursorInList = true
                                                    pendingRowIdx = idx
                                                },
                                                modifier = Modifier.focusRequester(rowReq)
                                            )
                                        }
                                    } else {
                                        if (hasFilterEntryRow) {
                                            item(key = "__filter_menu__") {
                                                val rowReq = remember { FocusRequester() }
                                                DisposableEffect(rowReq) {
                                                    rowRequesters[-1] = rowReq
                                                    onDispose { if (rowRequesters[-1] === rowReq) rowRequesters.remove(-1) }
                                                }
                                                KodiFilterMenuRow(
                                                    entry = FilterTreeEntry(
                                                        id = "__filter_menu__",
                                                        label = lib.filterAction,
                                                        rightLabel = if (hasActiveFilters) activeFilterSummary else lib.filterHintRight,
                                                        isFolder = true,
                                                        isSelected = hasActiveFilters,
                                                        onClick = { filterTreeView = FilterTreeView.ROOT }
                                                    ),
                                                    isSelected = isCursorInList && pendingRowIdx == -1,
                                                    isCursorInList = isCursorInList,
                                                    onFocus = {
                                                        isCursorInList = true
                                                        pendingRowIdx = -1
                                                    },
                                                    modifier = Modifier.focusRequester(rowReq)
                                                )
                                            }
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
                                                isSelected = isCursorInList && pendingRowIdx == idx,
                                                isCursorInList = isCursorInList,
                                                onClick = {
                                                    onSelectedItemChanged(item.id)
                                                    onItemClick(item)
                                                },
                                                onPointerClick = {
                                                    if (isCursorInList && pendingRowIdx == idx) {
                                                        onSelectedItemChanged(item.id)
                                                        onItemClick(item)
                                                    } else {
                                                        selectListRow(idx, item, rowReq)
                                                    }
                                                },
                                                onContextMenu = {
                                                    selectListRow(idx, item, rowReq)
                                                    onItemContextMenu(item)
                                                },
                                                onFocus = {
                                                    isCursorInList = true
                                                    focusedListRowIdx = idx
                                                    pendingRowIdx = idx
                                                },
                                                modifier = rowMod
                                            )
                                        }
                                    }
                                }
                                }

                                KodiListScrollbar(
                                    listState = listState,
                                    totalRows = activeRowCount + topRowOffset,
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .fillMaxHeight()
                                )
                            }

                            // Right Poster Column (fits available height cleanly on phone landscape & TV)
                            if (!isEpisodeMode) {
                                BoxWithConstraints(
                                    modifier = Modifier
                                        .weight(0.44f)
                                        .fillMaxHeight(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (showItemPreview) {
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
                                    } else {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                            modifier = Modifier.padding(16.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isFilterTreeMode || (pendingRowIdx == -1 && hasFilterEntryRow)) {
                                                    Icons.Default.Tune
                                                } else {
                                                    Icons.AutoMirrored.Filled.ArrowBack
                                                },
                                                contentDescription = null,
                                                tint = EstuaryColors.AccentBright.copy(alpha = 0.7f),
                                                modifier = Modifier.size(if (isCompactHeight) 44.dp else 64.dp)
                                            )
                                            if (isFilterTreeMode || (pendingRowIdx == -1 && hasFilterEntryRow)) {
                                                Text(
                                                    text = lib.itemsCountLabel(items.size, allItemsForFilterCounts.size),
                                                    color = EstuaryColors.TextSecondary,
                                                    fontSize = if (isCompactHeight) 13.sp else 16.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (showJumpStrip) {
                                KodiJumpIndexStrip(
                                    buckets = jumpBuckets,
                                    currentBucketIdx = currentBucketIdx,
                                    isWideLabel = currentSortBy != "SortName",
                                    focusRequester = jumpStripFocusRequester,
                                    onSelectBucketPreview = { bucket -> jumpListToBucket(bucket) },
                                    onConfirmBucket = { bucket -> moveListRowFocus(bucket.index) },
                                    onExitRight = { focusLeftActionButtons() },
                                    modifier = Modifier.fillMaxHeight()
                                )
                            }
                        }

                        // Fixed-height bottom Kodi Media Flags Bar so LazyColumn/poster never jump vertically
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (showItemPreview) {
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

        // Slide-out Options Drawer ("Možnosti") — focus trapped cleanly inside while open
        if (optionsOpen) {
            val isKeyboardOpen = LocalCustomKeyboardHost.current?.isOpen == true
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x88000000))
                    .pointerInput(Unit) { detectTapGestures { optionsOpen = false } }
            ) {
                val drawerShape = RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp)
                Surface(
                    color = EstuaryColors.SidebarBackground,
                    shape = drawerShape,
                    shadowElevation = 20.dp,
                    modifier = Modifier
                        .width(320.dp)
                        .fillMaxHeight()
                        .focusProperties { onExit = { if (!isKeyboardOpen) cancelFocusChange() } }
                        .focusGroup()
                        .pointerInput(Unit) { detectTapGestures { /* consume */ } }
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Pinned header row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = lib.optionsTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            IconButton(
                                onClick = { optionsOpen = false },
                                modifier = Modifier
                                    .size(40.dp)
                                    .estuaryFocusBorder(shape = CircleShape)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = strings.common.close, tint = Color.White)
                            }
                        }

                        HorizontalDivider(color = EstuaryColors.BorderSubtle)

                        // Scrollable options content
                        val optionsScrollState = rememberScrollState()
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .mouseVerticalScroll(optionsScrollState)
                                .verticalScroll(optionsScrollState)
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {

                        if (showSortAndFilterInOptions) {
                            Text(lib.sortByTitle, color = EstuaryColors.AccentBright, style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                modifier = Modifier.revealTopOnFocus(optionsScrollState),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                sortOptions.forEachIndexed { idx, opt ->
                                    EstuaryFilterChip(
                                        selected = currentSortBy == opt.key,
                                        onClick = { onChangeSort(opt.key) },
                                        label = opt.label,
                                        modifier = if (idx == 0) Modifier.focusRequester(optionsDrawerFocusRequester) else Modifier
                                    )
                                }
                            }

                            Text(lib.filtersTitle, color = EstuaryColors.AccentBright, style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                EstuaryFilterChip(
                                    selected = onlyFavorites,
                                    onClick = onToggleFavorites,
                                    label = "★ ${lib.statusFavorites}",
                                    selectedContainerColor = EstuaryColors.Gold.copy(alpha = 0.25f),
                                    selectedLabelColor = EstuaryColors.Gold
                                )
                                EstuaryFilterChip(
                                    selected = onlyUnwatched,
                                    onClick = onToggleUnwatched,
                                    label = lib.statusUnwatched
                                )
                            }

                            EstuaryTextInput(
                                value = textFilter,
                                onValueChange = onTextFilterChange,
                                label = lib.quickFilterLabel,
                                placeholder = lib.quickFilterPlaceholder,
                                confirmLabel = lib.filterAction,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (activeItem != null) {
                            EstuaryActionButton(
                                text = lib.detailAndTracks(activeItem.name),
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
                                    text = if (isFav) lib.removeFromFavorites else lib.addToFavorites,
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
                                text = lib.voiceSearch,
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
                            text = lib.searchOnServer,
                            isPrimary = false,
                            onClick = {
                                optionsOpen = false
                                onOpenSearch()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
                        )

                        EstuaryActionButton(
                            text = lib.refreshCache,
                            isPrimary = false,
                            onClick = {
                                optionsOpen = false
                                onRefreshFromServer()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) }
                        )

                        EstuaryActionButton(
                            text = lib.backToHome,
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
            .padding(top = 10.dp, bottom = 10.dp, end = 4.dp)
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
    isSelected: Boolean = false,
    isCursorInList: Boolean = false,
    onFocus: () -> Unit = {},
    onClick: () -> Unit
) {
    var hasFocus by remember { mutableStateOf(false) }
    val highlighted = if (isCursorInList) isSelected else hasFocus
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .height(KODI_ROW_HEIGHT)
            .onFocusChanged { state ->
                val now = state.isFocused || state.hasFocus
                if (hasFocus != now) {
                    hasFocus = now
                    if (now) onFocus()
                }
            }
            .clip(EstuaryShapes.RowItem)
            .background(
                if (highlighted) {
                    Brush.horizontalGradient(
                        listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
                    )
                } else {
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                },
                EstuaryShapes.RowItem
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(modifier = Modifier.size(18.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = LocalAppStrings.current.library.backLabel,
                tint = Color.White,
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = "..",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun KodiFilterMenuRow(
    entry: FilterTreeEntry,
    isSelected: Boolean = false,
    isCursorInList: Boolean = false,
    onFocus: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var hasFocus by remember { mutableStateOf(false) }
    val highlighted = if (isCursorInList) isSelected else hasFocus
    val iconTint = when {
        highlighted -> Color.White
        entry.isResetAction -> EstuaryColors.Error
        entry.isSelected -> EstuaryColors.AccentBright
        else -> EstuaryColors.AccentBright
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .height(KODI_ROW_HEIGHT)
            .onFocusChanged { state ->
                val now = state.isFocused || state.hasFocus
                if (hasFocus != now) {
                    hasFocus = now
                    if (now) onFocus()
                }
            }
            .clip(EstuaryShapes.RowItem)
            .background(
                when {
                    highlighted -> Brush.horizontalGradient(
                        listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
                    )
                    entry.isSelected && !entry.isFolder -> Brush.horizontalGradient(
                        listOf(EstuaryColors.Accent.copy(alpha = 0.28f), EstuaryColors.Accent.copy(alpha = 0.12f))
                    )
                    else -> Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                },
                EstuaryShapes.RowItem
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = entry.onClick
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(modifier = Modifier.size(18.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = when {
                    entry.isResetAction -> Icons.Default.Close
                    entry.isFolder -> Icons.Default.Folder
                    entry.isSelected -> Icons.Default.Check
                    else -> Icons.Default.Tune
                },
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = entry.label,
            color = if (entry.isResetAction && !highlighted) EstuaryColors.Error else Color.White,
            fontSize = 15.sp,
            fontWeight = if (highlighted || entry.isSelected || entry.isFolder) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (entry.rightLabel.isNotBlank()) {
            Text(
                text = entry.rightLabel,
                color = when {
                    highlighted -> Color.White
                    entry.isSelected -> EstuaryColors.AccentBright
                    else -> EstuaryColors.TextSecondary
                },
                fontSize = 13.sp,
                fontWeight = if (highlighted || entry.isSelected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun KodiListRow(
    item: EmbyItem,
    isEpisodeMode: Boolean,
    isSelected: Boolean = false,
    isCursorInList: Boolean = false,
    onClick: () -> Unit,
    onPointerClick: (() -> Unit)? = null,
    onContextMenu: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier
) {
    var hasFocus by remember { mutableStateOf(false) }
    val highlighted = if (isCursorInList) isSelected else hasFocus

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
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .height(KODI_ROW_HEIGHT)
            .onFocusChanged { state ->
                val now = state.isFocused || state.hasFocus
                if (hasFocus != now) {
                    hasFocus = now
                    if (now) onFocus()
                }
            }
            .clip(EstuaryShapes.RowItem)
            .background(
                if (highlighted) {
                    Brush.horizontalGradient(
                        listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
                    )
                } else {
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                },
                EstuaryShapes.RowItem
            )
            .kodiItemInteraction(
                onClick = onClick,
                onContextMenu = onContextMenu,
                onPointerClick = onPointerClick
            )
            .padding(horizontal = 12.dp),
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
                    contentDescription = LocalAppStrings.current.library.watched,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                item.playedPercentage > 0.01f -> Icon(
                    imageVector = Icons.Default.Visibility,
                    contentDescription = LocalAppStrings.current.library.inProgress,
                    tint = if (highlighted) Color.White else EstuaryColors.AccentBright,
                    modifier = Modifier.size(15.dp)
                )
                else -> Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (highlighted) Color.White else Color(0xCCFFFFFF))
                )
            }
        }

        Text(
            text = rowTitle,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (item.userData?.isFavorite == true) {
            Icon(
                imageVector = Icons.Default.Favorite,
                contentDescription = LocalAppStrings.current.library.favorite,
                tint = if (highlighted) Color.White else EstuaryColors.Gold,
                modifier = Modifier.size(14.dp)
            )
        }

        if (rightLabel.isNotBlank()) {
            Text(
                text = rightLabel,
                color = if (highlighted) Color.White else EstuaryColors.TextSecondary,
                fontSize = 14.sp,
                fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KodiJumpIndexStrip(
    buckets: List<LibraryJumpBucket>,
    currentBucketIdx: Int,
    isWideLabel: Boolean,
    focusRequester: FocusRequester,
    onSelectBucketPreview: (LibraryJumpBucket) -> Unit,
    onConfirmBucket: (LibraryJumpBucket) -> Unit,
    onExitRight: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stripState = rememberLazyListState()
    var hasFocus by remember { mutableStateOf(false) }
    var selectedIdx by remember(buckets) {
        mutableIntStateOf(currentBucketIdx.coerceIn(0, (buckets.size - 1).coerceAtLeast(0)))
    }

    LaunchedEffect(currentBucketIdx, hasFocus, buckets.size) {
        if (!hasFocus && buckets.isNotEmpty()) {
            selectedIdx = currentBucketIdx.coerceIn(0, buckets.lastIndex)
        }
    }

    LaunchedEffect(selectedIdx, buckets.size) {
        if (buckets.isEmpty()) return@LaunchedEffect
        val clamped = selectedIdx.coerceIn(0, buckets.lastIndex)
        val info = stripState.layoutInfo
        val vis = info.visibleItemsInfo.firstOrNull { it.index == clamped }
        if (vis == null) {
            stripState.scrollToItem((clamped - 4).coerceAtLeast(0))
        } else if (vis.offset < info.viewportStartOffset) {
            stripState.scrollBy((vis.offset - info.viewportStartOffset).toFloat())
        } else if (vis.offset + vis.size > info.viewportEndOffset) {
            stripState.scrollBy((vis.offset + vis.size - info.viewportEndOffset).toFloat())
        }
    }

    val stripWidth = if (isWideLabel) 62.dp else 34.dp
    val borderColor = if (hasFocus) EstuaryColors.AccentBright else EstuaryColors.BorderSubtle

    Column(
        modifier = modifier
            .width(stripWidth)
            .clip(RoundedCornerShape(12.dp))
            .background(if (hasFocus) Color(0xD9071E33) else Color(0x99051728))
            .border(if (hasFocus) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
            .focusRequester(focusRequester)
            .onFocusChanged { state ->
                val now = state.isFocused || state.hasFocus
                if (now && !hasFocus && buckets.isNotEmpty()) {
                    selectedIdx = currentBucketIdx.coerceIn(0, buckets.lastIndex)
                }
                hasFocus = now
            }
            .onPreviewKeyEvent { ev ->
                if (buckets.isEmpty()) return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.DirectionUp -> {
                        if (ev.type == KeyEventType.KeyDown) {
                            val next = (selectedIdx - 1).coerceAtLeast(0)
                            selectedIdx = next
                            onSelectBucketPreview(buckets[next])
                        }
                        true
                    }
                    Key.DirectionDown -> {
                        if (ev.type == KeyEventType.KeyDown) {
                            val next = (selectedIdx + 1).coerceAtMost(buckets.lastIndex)
                            selectedIdx = next
                            onSelectBucketPreview(buckets[next])
                        }
                        true
                    }
                    Key.DirectionLeft,
                    Key.DirectionCenter,
                    Key.Enter,
                    Key.NumPadEnter -> {
                        if (ev.type == KeyEventType.KeyDown) {
                            onConfirmBucket(buckets[selectedIdx.coerceIn(0, buckets.lastIndex)])
                        }
                        true
                    }
                    Key.DirectionRight -> {
                        if (ev.type == KeyEventType.KeyDown) {
                            onExitRight()
                        }
                        true
                    }
                    else -> false
                }
            }
            .focusable()
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (isWideLabel) LocalAppStrings.current.library.jumpFilterLabel else "A–Z",
            color = if (hasFocus) EstuaryColors.AccentBright else EstuaryColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(bottom = 2.dp)
        )

        CompositionLocalProvider(LocalBringIntoViewSpec provides LibraryNoOpBringIntoViewSpec) {
            LazyColumn(
                state = stripState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .mouseVerticalScroll(stripState),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                itemsIndexed(buckets, key = { idx, b -> "${idx}_${b.label}" }) { idx, bucket ->
                    val isSelected = idx == selectedIdx
                    val bgColor = when {
                        hasFocus && isSelected -> EstuaryColors.Accent
                        !hasFocus && isSelected -> EstuaryColors.Accent.copy(alpha = 0.28f)
                        else -> Color.Transparent
                    }
                    val txtColor = when {
                        hasFocus && isSelected -> Color.White
                        isSelected -> EstuaryColors.AccentBright
                        else -> EstuaryColors.TextSecondary.copy(alpha = 0.85f)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(EstuaryShapes.Badge)
                            .background(bgColor)
                            .clickable {
                                selectedIdx = idx
                                onSelectBucketPreview(bucket)
                                onConfirmBucket(bucket)
                            }
                            .padding(vertical = 3.dp, horizontal = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = bucket.label,
                            color = txtColor,
                            fontSize = if (isWideLabel) 10.sp else 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

