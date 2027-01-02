package cz.sferaplay.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.sferaplay.emby.EmbyApiClient
import cz.sferaplay.i18n.LocalAppStrings
import cz.sferaplay.model.EmbyItem
import cz.sferaplay.model.ServerSession
import cz.sferaplay.state.HomeSection
import cz.sferaplay.state.SavedHomeFocus
import cz.sferaplay.system.InstalledTvApp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds

// Disable Android TV's default PivotBringIntoViewSpec (which pivots focused LazyRow items
// to 30% from the left edge and causes every subsequent Down press to shift rows horizontally).
@OptIn(ExperimentalFoundationApi::class)
private val NoOpBringIntoViewSpec = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = 0f
}

private class HomeNavCursor {
    var activeSecIdx: Int = 0
    var activeColIdx: Int = 0
    var activeItemId: String? = null
    var preferredCenterX: Float? = null
    var suppressCenterXCapture: Boolean = false
    var lastKeyTimeMs: Long = 0L
    var navJob: Job? = null
    var verticalScrollJob: Job? = null
    val rowScrollJobs: MutableMap<String, Job> = mutableMapOf()
    var backdropJob: Job? = null
}

data class HomeHeaderChip(val id: String, val label: String)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    session: ServerSession,
    apiClient: EmbyApiClient,
    sections: List<HomeSection>,
    isLoading: Boolean,
    isCompactWidth: Boolean,
    firstTileFocusRequester: FocusRequester,
    emptyText: String = LocalAppStrings.current.home.emptyLibrary,
    headerChips: List<HomeHeaderChip> = emptyList(),
    onHeaderChipClick: (String) -> Unit = {},
    pinnedApps: List<InstalledTvApp> = emptyList(),
    pinnedAppsTitle: String = LocalAppStrings.current.tvLauncher.pinnedSection,
    onAppClick: (InstalledTvApp) -> Unit = {},
    onAppContextMenu: (InstalledTvApp) -> Unit = {},
    onItemClick: (EmbyItem) -> Unit,
    onItemContextMenu: (EmbyItem) -> Unit = {},
    onItemFocus: (EmbyItem) -> Unit,
    onExitLeftToSidebar: () -> Unit = {},
    initialFocus: SavedHomeFocus? = null,
    shouldAutoRestoreFocus: Boolean = false,
    onAutoRestoreCompleted: () -> Unit = {},
    onSaveFocus: (SavedHomeFocus) -> Unit = {},
    onRegisterRecoverFocus: ((() -> Boolean)?) -> Unit = {},
    sessionForItem: (EmbyItem) -> ServerSession = { session },
    onRefresh: () -> Unit
) {
    val hasAppsRow = pinnedApps.isNotEmpty()
    val appRowOffset = if (hasAppsRow) 1 else 0

    if (isLoading && sections.isEmpty() && !hasAppsRow) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = EstuaryColors.AccentBright)
        }
        return
    }

    if (sections.isEmpty() && !hasAppsRow) {
        val refreshFocusRequester = remember { FocusRequester() }
        DisposableEffect(emptyText) {
            onRegisterRecoverFocus { runCatching { refreshFocusRequester.requestFocus() }.isSuccess }
            onDispose { onRegisterRecoverFocus(null) }
        }
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = emptyText,
                    color = EstuaryColors.TextSecondary
                )
                EstuaryActionButton(
                    text = LocalAppStrings.current.common.refresh,
                    onClick = onRefresh,
                    modifier = Modifier
                        .focusRequester(refreshFocusRequester)
                        .onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft) {
                                onExitLeftToSidebar()
                                true
                            } else {
                                false
                            }
                        }
                )
            }
        }
        return
    }

    val verticalListState = remember { LazyListState() }
    val rowListStates = remember { mutableMapOf<String, LazyListState>() }
    val allRowRequesters = remember { mutableMapOf<String, MutableMap<Int, FocusRequester>>() }
    val lastColBySectionId = remember { mutableMapOf<String, Int>() }
    val cursor = remember { HomeNavCursor() }
    val coroutineScope = rememberCoroutineScope()
    val chipRequesters = remember(headerChips) { headerChips.map { FocusRequester() } }
    var lastFocusedChipIdx by remember(headerChips) { mutableIntStateOf(0) }
    var isChipRowFocused by remember { mutableStateOf(false) }
    val appsRowState = remember { LazyListState() }
    val appRequesters = remember { mutableMapOf<Int, FocusRequester>() }
    var lastFocusedAppIdx by remember { mutableIntStateOf(0) }
    var isAppsRowFocused by remember { mutableStateOf(false) }

    fun rowStateFor(sectionId: String): LazyListState =
        rowListStates.getOrPut(sectionId) { LazyListState() }

    fun reqMapFor(sectionId: String): MutableMap<Int, FocusRequester> =
        allRowRequesters.getOrPut(sectionId) { mutableMapOf() }

    LaunchedEffect(pinnedApps) {
        if (pinnedApps.isEmpty()) {
            isAppsRowFocused = false
            lastFocusedAppIdx = 0
        } else if (lastFocusedAppIdx > pinnedApps.lastIndex) {
            lastFocusedAppIdx = pinnedApps.lastIndex
        }
    }

    LaunchedEffect(sections) {
        val validIds = sections.map { it.id }.toSet()
        rowListStates.keys.retainAll(validIds)
        allRowRequesters.keys.retainAll(validIds)
        lastColBySectionId.keys.retainAll(validIds)
        val removedJobs = cursor.rowScrollJobs.keys.filter { it !in validIds }
        removedJobs.forEach { cursor.rowScrollJobs.remove(it)?.cancel() }

        if (sections.isNotEmpty()) {
            val clampedSec = cursor.activeSecIdx.coerceIn(0, sections.lastIndex)
            cursor.activeSecIdx = clampedSec
            val sec = sections[clampedSec]
            val matchingIdx = cursor.activeItemId?.let { id -> sec.items.indexOfFirst { it.id == id } }?.takeIf { it >= 0 }
            cursor.activeColIdx = (matchingIdx ?: cursor.activeColIdx).coerceIn(0, sec.items.lastIndex)
        }
    }

    var hasAutoRestoredFocus by remember { mutableStateOf(false) }
    LaunchedEffect(shouldAutoRestoreFocus, initialFocus, sections.isNotEmpty(), pinnedApps.isNotEmpty()) {
        if (!shouldAutoRestoreFocus || hasAutoRestoredFocus) return@LaunchedEffect
        val target = initialFocus ?: return@LaunchedEffect
        if (target.appPackageName != null && hasAppsRow) {
            hasAutoRestoredFocus = true
            val appIdx = pinnedApps.indexOfFirst { it.packageName == target.appPackageName }
                .takeIf { it >= 0 }
                ?: target.fallbackColIdx.coerceIn(0, pinnedApps.lastIndex)
            lastFocusedAppIdx = appIdx
            isAppsRowFocused = true
            isChipRowFocused = false
            verticalListState.scrollToItem(0, 0)
            appsRowState.scrollToItem((appIdx - 1).coerceAtLeast(0), 0)
            repeat(12) {
                withFrameNanos { }
                val req = appRequesters[appIdx]
                if (req != null && runCatching { req.requestFocus() }.isSuccess) {
                    onAutoRestoreCompleted()
                    return@LaunchedEffect
                }
                delay(20.milliseconds)
            }
            onAutoRestoreCompleted()
            return@LaunchedEffect
        }
        if (sections.isEmpty()) return@LaunchedEffect
        hasAutoRestoredFocus = true
        val secIdx = sections.indexOfFirst { it.id == target.sectionId }
            .takeIf { it >= 0 }
            ?: target.fallbackSecIdx.coerceIn(0, sections.lastIndex)
        val sec = sections[secIdx]
        val itemIdx = sec.items.indexOfFirst { it.id == target.itemId }
            .takeIf { it >= 0 }
            ?: target.fallbackColIdx.coerceIn(0, sec.items.lastIndex)
        val listIdx = appRowOffset + secIdx
        val rowState = rowStateFor(sec.id)
        val reqMap = reqMapFor(sec.id)
        isChipRowFocused = false
        isAppsRowFocused = false
        cursor.activeSecIdx = secIdx
        cursor.activeColIdx = itemIdx
        cursor.activeItemId = sec.items[itemIdx].id
        lastColBySectionId[sec.id] = itemIdx
        onItemFocus(sec.items[itemIdx])
        if (listIdx > 0) {
            verticalListState.scrollToItem(listIdx, 0)
        }
        if (itemIdx > 0) {
            rowState.scrollToItem((itemIdx - 1).coerceAtLeast(0), 0)
        }
        repeat(12) { attempt ->
            withFrameNanos { }
            if (itemIdx > 0 && attempt == 1) {
                val info = rowState.layoutInfo
                val vis = info.visibleItemsInfo.firstOrNull { it.index == itemIdx }
                val vStart = info.viewportStartOffset + info.beforeContentPadding
                val vEnd = info.viewportEndOffset - info.afterContentPadding
                if (vis == null || vis.offset < vStart || vis.offset + vis.size > vEnd) {
                    rowState.scrollToItem(itemIdx, 0)
                    withFrameNanos { }
                }
            }
            val req = reqMap[itemIdx]
            if (req != null && runCatching { req.requestFocus() }.isSuccess) {
                onAutoRestoreCompleted()
                return@LaunchedEffect
            }
            delay(20.milliseconds)
        }
        onAutoRestoreCompleted()
    }

    DisposableEffect(Unit) {
        onDispose {
            cursor.navJob?.cancel()
            cursor.verticalScrollJob?.cancel()
            cursor.rowScrollJobs.values.forEach { it.cancel() }
            cursor.rowScrollJobs.clear()
            cursor.backdropJob?.cancel()
        }
    }

    suspend fun ensureItemVisibleInLazyList(
        listState: LazyListState,
        itemIndex: Int,
        marginPx: Int,
        smooth: Boolean
    ) {
        val info = listState.layoutInfo
        val vStart = info.viewportStartOffset + info.beforeContentPadding + marginPx
        val vEnd = info.viewportEndOffset - info.afterContentPadding - marginPx
        val vis = info.visibleItemsInfo.firstOrNull { it.index == itemIndex }
        if (vis != null) {
            val delta = when {
                vis.offset < vStart -> (vis.offset - vStart).toFloat()
                vis.offset + vis.size > vEnd -> (vis.offset + vis.size - vEnd).toFloat()
                else -> 0f
            }
            if (abs(delta) > 1.5f) {
                if (smooth) {
                    listState.animateScrollBy(
                        delta,
                        animationSpec = tween(durationMillis = 65, easing = FastOutSlowInEasing)
                    )
                } else {
                    listState.scrollBy(delta)
                }
            }
        } else {
            val firstVis = info.visibleItemsInfo.firstOrNull()?.index ?: 0
            if (itemIndex <= firstVis) {
                listState.scrollToItem(itemIndex, -marginPx.coerceAtLeast(0))
            } else {
                val itemSize = (info.visibleItemsInfo.firstOrNull()?.size ?: 240).coerceAtLeast(1)
                val viewportSize = (vEnd - vStart).coerceAtLeast(itemSize)
                val visibleCount = (viewportSize / itemSize).coerceAtLeast(1)
                val targetFirst = (itemIndex - visibleCount + 1).coerceAtLeast(0)
                listState.scrollToItem(targetFirst, 0)
                val afterInfo = listState.layoutInfo
                val afterEnd = afterInfo.viewportEndOffset - afterInfo.afterContentPadding - marginPx
                val afterItem = afterInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
                if (afterItem != null && afterItem.offset + afterItem.size > afterEnd) {
                    listState.scrollBy((afterItem.offset + afterItem.size - afterEnd).toFloat())
                }
            }
        }
    }

    fun isItemComfortableInViewport(listState: LazyListState, itemIndex: Int, marginPx: Int = 8): Boolean {
        val info = listState.layoutInfo
        val vStart = info.viewportStartOffset + info.beforeContentPadding + marginPx
        val vEnd = info.viewportEndOffset - info.afterContentPadding - marginPx
        val vis = info.visibleItemsInfo.firstOrNull { it.index == itemIndex } ?: return false
        return vis.offset >= vStart && (vis.offset + vis.size) <= vEnd
    }

    fun predictedCenterXAfterVisible(rowState: LazyListState, itemIndex: Int, marginPx: Int = 20): Float? {
        val info = rowState.layoutInfo
        val vStart = info.viewportStartOffset + info.beforeContentPadding + marginPx
        val vEnd = info.viewportEndOffset - info.afterContentPadding - marginPx
        val vis = info.visibleItemsInfo.firstOrNull { it.index == itemIndex }
        if (vis != null) {
            return when {
                vis.offset < vStart -> vStart + vis.size / 2f
                vis.offset + vis.size > vEnd -> (vEnd - vis.size / 2f).coerceAtLeast(vStart + vis.size / 2f)
                else -> vis.offset + vis.size / 2f
            }
        }
        val avgSize = info.visibleItemsInfo.firstOrNull()?.size ?: return null
        val firstVis = info.visibleItemsInfo.firstOrNull()?.index ?: 0
        return if (itemIndex <= firstVis) {
            vStart + avgSize / 2f
        } else {
            (vEnd - avgSize / 2f).coerceAtLeast(vStart + avgSize / 2f)
        }
    }

    fun pickVisibleColumnClosestToCenterX(rowState: LazyListState, targetSection: HomeSection): Int? {
        val info = rowState.layoutInfo
        val visible = info.visibleItemsInfo
        if (visible.isEmpty()) return null
        val targetX = cursor.preferredCenterX
        if (targetX == null) {
            return (lastColBySectionId[targetSection.id] ?: visible.first().index)
                .coerceIn(0, targetSection.items.lastIndex)
        }
        val vStart = info.viewportStartOffset + info.beforeContentPadding + 4
        val vEnd = info.viewportEndOffset - info.afterContentPadding - 4
        val comfortable = visible.filter { it.offset >= vStart && (it.offset + it.size) <= vEnd }
        val pool = comfortable.ifEmpty { visible }
        val best = pool.minByOrNull { abs((it.offset + it.size / 2f) - targetX) } ?: return null
        return best.index.coerceIn(0, targetSection.items.lastIndex)
    }

    fun focusTarget(
        targetSec: Int,
        targetItemIdx: Int?,
        isRapidHold: Boolean,
        preservePreferredCenterX: Boolean
    ) {
        if (sections.isEmpty()) return
        val clampedSec = targetSec.coerceIn(0, sections.lastIndex)
        val targetSection = sections[clampedSec]
        if (targetSection.items.isEmpty()) return

        val rowState = rowStateFor(targetSection.id)
        val reqMap = reqMapFor(targetSection.id)

        val resolvedIdx = targetItemIdx?.coerceIn(0, targetSection.items.lastIndex)
            ?: pickVisibleColumnClosestToCenterX(rowState, targetSection)

        if (resolvedIdx != null) {
            cursor.activeSecIdx = clampedSec
            cursor.activeColIdx = resolvedIdx
            cursor.activeItemId = targetSection.items[resolvedIdx].id
            lastColBySectionId[targetSection.id] = resolvedIdx
            cursor.suppressCenterXCapture = preservePreferredCenterX

            if (!preservePreferredCenterX) {
                predictedCenterXAfterVisible(rowState, resolvedIdx, marginPx = 20)?.let {
                    cursor.preferredCenterX = it
                }
            }

            // Move focus SYNCHRONOUSLY first whenever the target requester is already composed
            // so D-pad highlight responds in 0 ms without waiting for scroll animations.
            val req = reqMap[resolvedIdx]
            val focusedSynchronously = req != null && runCatching { req.requestFocus() }.isSuccess
            val targetListIdx = appRowOffset + clampedSec

            val needVerticalScroll = !isItemComfortableInViewport(verticalListState, targetListIdx, marginPx = 4)
            val needHorizontalScroll = !preservePreferredCenterX &&
                !isItemComfortableInViewport(rowState, resolvedIdx, marginPx = 12)

            if (focusedSynchronously && !needVerticalScroll && !needHorizontalScroll) {
                cursor.suppressCenterXCapture = false
                return
            }

            if (needVerticalScroll) {
                cursor.verticalScrollJob?.cancel()
                cursor.verticalScrollJob = coroutineScope.launch {
                    ensureItemVisibleInLazyList(verticalListState, targetListIdx, marginPx = 10, smooth = !isRapidHold)
                }
            }
            if (needHorizontalScroll) {
                cursor.rowScrollJobs[targetSection.id]?.cancel()
                cursor.rowScrollJobs[targetSection.id] = coroutineScope.launch {
                    ensureItemVisibleInLazyList(rowState, resolvedIdx, marginPx = 20, smooth = !isRapidHold)
                    val visAfter = rowState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == resolvedIdx }
                    if (visAfter != null && cursor.activeSecIdx == clampedSec && cursor.activeColIdx == resolvedIdx) {
                        cursor.preferredCenterX = visAfter.offset + visAfter.size / 2f
                    }
                    cursor.suppressCenterXCapture = false
                }
            }

            if (!focusedSynchronously) {
                cursor.navJob?.cancel()
                cursor.navJob = coroutineScope.launch {
                    repeat(5) {
                        withFrameNanos { }
                        if (cursor.activeSecIdx != clampedSec || cursor.activeColIdx != resolvedIdx) return@launch
                        val lazyReq = reqMap[resolvedIdx]
                        if (lazyReq != null && runCatching { lazyReq.requestFocus() }.isSuccess) {
                            cursor.suppressCenterXCapture = false
                            return@launch
                        }
                    }
                    cursor.suppressCenterXCapture = false
                }
            } else if (!needHorizontalScroll) {
                cursor.suppressCenterXCapture = false
            }
        } else {
            // Target row was off-screen vertically and not laid out yet: scroll vertically first,
            // then pick the comfortable tile in that row closest to preferredCenterX (no horizontal drift).
            val targetListIdx = appRowOffset + clampedSec
            cursor.activeSecIdx = clampedSec
            cursor.suppressCenterXCapture = true
            cursor.navJob?.cancel()
            cursor.verticalScrollJob?.cancel()
            cursor.navJob = coroutineScope.launch {
                val smooth = !isRapidHold
                ensureItemVisibleInLazyList(verticalListState, targetListIdx, marginPx = 10, smooth = smooth)
                var chosenIdx: Int? = null
                repeat(5) {
                    withFrameNanos { }
                    if (cursor.activeSecIdx != clampedSec) return@launch
                    chosenIdx = pickVisibleColumnClosestToCenterX(rowState, targetSection)
                    if (chosenIdx != null) return@repeat
                }
                val finalIdx = (chosenIdx ?: lastColBySectionId[targetSection.id] ?: 0)
                    .coerceIn(0, targetSection.items.lastIndex)
                cursor.activeColIdx = finalIdx
                cursor.activeItemId = targetSection.items[finalIdx].id
                lastColBySectionId[targetSection.id] = finalIdx
                repeat(4) {
                    if (cursor.activeSecIdx != clampedSec) return@launch
                    val lazyReq = reqMap[finalIdx]
                    if (lazyReq != null && runCatching { lazyReq.requestFocus() }.isSuccess) {
                        cursor.suppressCenterXCapture = false
                        return@launch
                    }
                    withFrameNanos { }
                }
                cursor.suppressCenterXCapture = false
            }
        }
    }

    fun focusAppsRow(targetAppIdx: Int?, isRapidHold: Boolean) {
        if (pinnedApps.isEmpty()) return
        val resolvedIdx = (targetAppIdx ?: lastFocusedAppIdx).coerceIn(0, pinnedApps.lastIndex)
        lastFocusedAppIdx = resolvedIdx
        isAppsRowFocused = true
        val req = appRequesters[resolvedIdx]
        val focusedSynchronously = req != null && runCatching { req.requestFocus() }.isSuccess
        val needVerticalScroll = !isItemComfortableInViewport(verticalListState, 0, marginPx = 4)
        val needHorizontalScroll = !isItemComfortableInViewport(appsRowState, resolvedIdx, marginPx = 12)
        if (needVerticalScroll) {
            cursor.verticalScrollJob?.cancel()
            cursor.verticalScrollJob = coroutineScope.launch {
                ensureItemVisibleInLazyList(verticalListState, 0, marginPx = 10, smooth = !isRapidHold)
            }
        }
        if (needHorizontalScroll) {
            cursor.rowScrollJobs["__fav_apps__"]?.cancel()
            cursor.rowScrollJobs["__fav_apps__"] = coroutineScope.launch {
                ensureItemVisibleInLazyList(appsRowState, resolvedIdx, marginPx = 20, smooth = !isRapidHold)
            }
        }
        if (!focusedSynchronously) {
            cursor.navJob?.cancel()
            cursor.navJob = coroutineScope.launch {
                repeat(5) {
                    withFrameNanos { }
                    if (!isAppsRowFocused || lastFocusedAppIdx != resolvedIdx) return@launch
                    val lazyReq = appRequesters[resolvedIdx]
                    if (lazyReq != null && runCatching { lazyReq.requestFocus() }.isSuccess) {
                        return@launch
                    }
                }
            }
        }
    }

    DisposableEffect(sections.firstOrNull()?.id, pinnedApps.firstOrNull()?.packageName) {
        onRegisterRecoverFocus {
            if (hasAppsRow && (isAppsRowFocused || sections.isEmpty())) {
                val appIdx = lastFocusedAppIdx.coerceIn(0, pinnedApps.lastIndex)
                val req = appRequesters[appIdx] ?: appRequesters.values.firstOrNull()
                val ok = (req != null && runCatching { req.requestFocus() }.isSuccess) ||
                    runCatching { firstTileFocusRequester.requestFocus() }.isSuccess
                if (ok && !isItemComfortableInViewport(verticalListState, 0, marginPx = 4)) {
                    cursor.verticalScrollJob?.cancel()
                    cursor.verticalScrollJob = coroutineScope.launch {
                        ensureItemVisibleInLazyList(verticalListState, 0, marginPx = 10, smooth = true)
                    }
                }
                ok
            } else if (sections.isNotEmpty()) {
                val secIdx = cursor.activeSecIdx.coerceIn(0, sections.lastIndex)
                val sec = sections[secIdx]
                val itemIdx = cursor.activeColIdx.coerceIn(0, sec.items.lastIndex)
                val listIdx = appRowOffset + secIdx
                val rowState = rowStateFor(sec.id)
                val reqMap = reqMapFor(sec.id)
                val req = reqMap[itemIdx] ?: reqMap.values.firstOrNull()
                val ok = (req != null && runCatching { req.requestFocus() }.isSuccess) ||
                    runCatching { firstTileFocusRequester.requestFocus() }.isSuccess
                if (ok) {
                    cursor.rowScrollJobs[sec.id]?.cancel()
                    cursor.rowScrollJobs[sec.id] = coroutineScope.launch {
                        ensureItemVisibleInLazyList(rowState, itemIdx, marginPx = 20, smooth = true)
                    }
                    if (!isItemComfortableInViewport(verticalListState, listIdx, marginPx = 4)) {
                        cursor.verticalScrollJob?.cancel()
                        cursor.verticalScrollJob = coroutineScope.launch {
                            ensureItemVisibleInLazyList(verticalListState, listIdx, marginPx = 10, smooth = true)
                        }
                    }
                }
                ok
            } else {
                false
            }
        }
        onDispose { onRegisterRecoverFocus(null) }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { keyEvent ->
                val k = keyEvent.key
                val isDirectional = k == Key.DirectionUp ||
                    k == Key.DirectionDown ||
                    k == Key.DirectionLeft ||
                    k == Key.DirectionRight
                if (!isDirectional) return@onPreviewKeyEvent false

                if (keyEvent.type == KeyEventType.KeyUp) {
                    return@onPreviewKeyEvent true
                }
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false

                val now = Clock.System.now().toEpochMilliseconds()
                val isRapid = (now - cursor.lastKeyTimeMs) < 160L
                cursor.lastKeyTimeMs = now

                val curSec = if (sections.isNotEmpty()) cursor.activeSecIdx.coerceIn(0, sections.lastIndex) else 0
                val curCol = if (sections.isNotEmpty()) cursor.activeColIdx.coerceIn(0, sections[curSec].items.lastIndex) else 0

                when (k) {
                    Key.DirectionUp -> {
                        if (isChipRowFocused) {
                            true
                        } else if (isAppsRowFocused) {
                            if (headerChips.isNotEmpty()) {
                                val targetChip = chipRequesters.getOrNull(lastFocusedChipIdx)
                                    ?: chipRequesters.firstOrNull()
                                if (targetChip != null) {
                                    runCatching { targetChip.requestFocus() }
                                }
                            }
                            true
                        } else if (curSec > 0) {
                            focusTarget(
                                targetSec = curSec - 1,
                                targetItemIdx = null,
                                isRapidHold = isRapid,
                                preservePreferredCenterX = true
                            )
                            true
                        } else if (hasAppsRow) {
                            focusAppsRow(targetAppIdx = null, isRapidHold = isRapid)
                            true
                        } else if (headerChips.isNotEmpty()) {
                            val targetChip = chipRequesters.getOrNull(lastFocusedChipIdx)
                                ?: chipRequesters.firstOrNull()
                            if (targetChip != null) {
                                runCatching { targetChip.requestFocus() }
                            }
                            true
                        } else {
                            true
                        }
                    }
                    Key.DirectionDown -> {
                        if (isChipRowFocused) {
                            if (hasAppsRow) {
                                focusAppsRow(targetAppIdx = 0, isRapidHold = false)
                            } else if (sections.isNotEmpty()) {
                                focusTarget(
                                    targetSec = 0,
                                    targetItemIdx = 0,
                                    isRapidHold = false,
                                    preservePreferredCenterX = false
                                )
                            }
                        } else if (isAppsRowFocused) {
                            if (sections.isNotEmpty()) {
                                focusTarget(
                                    targetSec = 0,
                                    targetItemIdx = null,
                                    isRapidHold = isRapid,
                                    preservePreferredCenterX = true
                                )
                            }
                        } else if (sections.isNotEmpty() && curSec < sections.lastIndex) {
                            focusTarget(
                                targetSec = curSec + 1,
                                targetItemIdx = null,
                                isRapidHold = isRapid,
                                preservePreferredCenterX = true
                            )
                        }
                        true
                    }
                    Key.DirectionLeft -> {
                        if (isChipRowFocused) {
                            if (lastFocusedChipIdx <= 0) {
                                onExitLeftToSidebar()
                            } else {
                                val next = lastFocusedChipIdx - 1
                                lastFocusedChipIdx = next
                                runCatching { chipRequesters[next].requestFocus() }
                            }
                        } else if (isAppsRowFocused) {
                            if (lastFocusedAppIdx <= 0) {
                                onExitLeftToSidebar()
                            } else {
                                focusAppsRow(targetAppIdx = lastFocusedAppIdx - 1, isRapidHold = isRapid)
                            }
                        } else if (curCol <= 0) {
                            onExitLeftToSidebar()
                        } else {
                            focusTarget(
                                targetSec = curSec,
                                targetItemIdx = curCol - 1,
                                isRapidHold = isRapid,
                                preservePreferredCenterX = false
                            )
                        }
                        true
                    }
                    Key.DirectionRight -> {
                        if (isChipRowFocused) {
                            if (lastFocusedChipIdx < chipRequesters.lastIndex) {
                                val next = lastFocusedChipIdx + 1
                                lastFocusedChipIdx = next
                                runCatching { chipRequesters[next].requestFocus() }
                            }
                        } else if (isAppsRowFocused) {
                            if (lastFocusedAppIdx < pinnedApps.lastIndex) {
                                focusAppsRow(targetAppIdx = lastFocusedAppIdx + 1, isRapidHold = isRapid)
                            }
                        } else if (sections.isNotEmpty() && curCol < sections[curSec].items.lastIndex) {
                            focusTarget(
                                targetSec = curSec,
                                targetItemIdx = curCol + 1,
                                isRapidHold = isRapid,
                                preservePreferredCenterX = false
                            )
                        }
                        true
                    }
                    else -> false
                }
            }
    ) {
        val isCompactHeight = maxHeight < 500.dp
        val tileWidth = when {
            isCompactWidth -> 176.dp
            isCompactHeight -> 182.dp
            else -> 228.dp
        }
        val sectionSpacing = if (isCompactWidth || isCompactHeight) 12.dp else 20.dp

        Column(modifier = Modifier.fillMaxSize()) {
            if (headerChips.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Filtry:",
                        color = EstuaryColors.TextSecondary,
                        fontSize = if (isCompactWidth || isCompactHeight) 12.sp else 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    val chipRowState = rememberLazyListState()
                    HorizontalScrollRowContainer(
                        state = chipRowState,
                        arrowSize = 28.dp,
                        horizontalInset = 2.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        LazyRow(
                            state = chipRowState,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                        itemsIndexed(headerChips, key = { _, chip -> chip.id }) { idx, chip ->
                            var chipFocused by remember { mutableStateOf(false) }
                            val req = chipRequesters[idx]
                            val chipMod = Modifier
                                .focusRequester(req)
                                .let { m -> if (idx == 0) m.focusRequester(firstTileFocusRequester) else m }
                            Box(
                                modifier = chipMod
                                    .onFocusChanged { st ->
                                        val now = st.isFocused || st.hasFocus
                                        chipFocused = now
                                        if (now) {
                                            isChipRowFocused = true
                                            lastFocusedChipIdx = idx
                                        }
                                    }
                                    .graphicsLayer {
                                        val s = if (chipFocused) 1.05f else 1f
                                        scaleX = s
                                        scaleY = s
                                        shadowElevation = if (chipFocused) 10.dp.toPx() else 2.dp.toPx()
                                        shape = EstuaryShapes.Chip
                                        clip = true
                                    }
                                    .background(
                                        brush = if (chipFocused) {
                                            Brush.horizontalGradient(
                                                listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
                                            )
                                        } else {
                                            Brush.verticalGradient(
                                                listOf(Color(0xC00A243D), Color(0xCC061727))
                                            )
                                        },
                                        shape = EstuaryShapes.Chip
                                    )
                                    .border(
                                        width = if (chipFocused) 1.5.dp else 1.dp,
                                        color = if (chipFocused) EstuaryColors.AccentBright else EstuaryColors.SoftWhiteBorder,
                                        shape = EstuaryShapes.Chip
                                    )
                                    .clickable { onHeaderChipClick(chip.id) }
                                    .padding(horizontal = 16.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = chip.label,
                                    color = if (chipFocused) Color.White else EstuaryColors.TextPrimary,
                                    fontSize = if (isCompactWidth || isCompactHeight) 12.sp else 14.sp,
                                    fontWeight = if (chipFocused) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    }
                }
            }

            CompositionLocalProvider(LocalBringIntoViewSpec provides NoOpBringIntoViewSpec) {
                LazyColumn(
                    state = verticalListState,
                    contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(sectionSpacing),
                    modifier = Modifier.weight(1f).fillMaxWidth().mouseVerticalScroll(verticalListState)
                ) {
                if (hasAppsRow) {
                    item(key = "fav-pinned-apps") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 8.dp)
                        ) {
                            Text(
                                text = pinnedAppsTitle,
                                color = Color.White,
                                fontSize = if (isCompactWidth || isCompactHeight) 15.sp else 19.sp,
                                fontWeight = FontWeight.Normal,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )

                            HorizontalScrollRowContainer(
                                state = appsRowState,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                LazyRow(
                                    state = appsRowState,
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    itemsIndexed(pinnedApps, key = { _, app -> "fav-app-${app.packageName}" }) { appIndex, app ->
                                        val appReq = remember(app.packageName) { FocusRequester() }
                                        DisposableEffect(appIndex, appReq) {
                                            appRequesters[appIndex] = appReq
                                            onDispose {
                                                if (appRequesters[appIndex] === appReq) {
                                                    appRequesters.remove(appIndex)
                                                }
                                            }
                                        }
                                        val appMod = Modifier
                                            .width(tileWidth)
                                            .focusRequester(appReq)
                                            .let { m ->
                                                if (headerChips.isEmpty() && appIndex == 0) {
                                                    m.focusRequester(firstTileFocusRequester)
                                                } else {
                                                    m
                                                }
                                            }
                                            .onFocusChanged { st ->
                                                if (st.isFocused || st.hasFocus) {
                                                    isChipRowFocused = false
                                                    isAppsRowFocused = true
                                                    lastFocusedAppIdx = appIndex
                                                    val vis = appsRowState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == appIndex }
                                                    if (vis != null) {
                                                        cursor.preferredCenterX = vis.offset + vis.size / 2f
                                                    }
                                                }
                                            }

                                        AppTileCard(
                                            app = app,
                                            isPinned = true,
                                            modifier = appMod,
                                            onExitLeft = null,
                                            onClick = {
                                                onSaveFocus(
                                                    SavedHomeFocus(
                                                        sectionId = "__fav_apps__",
                                                        itemId = app.packageName,
                                                        fallbackSecIdx = 0,
                                                        fallbackColIdx = appIndex,
                                                        appPackageName = app.packageName
                                                    )
                                                )
                                                onAppClick(app)
                                            },
                                            onLongClick = {
                                                onSaveFocus(
                                                    SavedHomeFocus(
                                                        sectionId = "__fav_apps__",
                                                        itemId = app.packageName,
                                                        fallbackSecIdx = 0,
                                                        fallbackColIdx = appIndex,
                                                        appPackageName = app.packageName
                                                    )
                                                )
                                                onAppContextMenu(app)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                itemsIndexed(sections, key = { _, sec -> sec.id }) { secIndex, section ->
                    val rowListState = rowStateFor(section.id)
                    val rowItemRequesters = reqMapFor(section.id)

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 8.dp)
                    ) {
                        Text(
                            text = section.title,
                            color = Color.White,
                            fontSize = if (isCompactWidth || isCompactHeight) 15.sp else 19.sp,
                            fontWeight = FontWeight.Normal,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )

                        HorizontalScrollRowContainer(
                            state = rowListState,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            LazyRow(
                                state = rowListState,
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                            itemsIndexed(section.items, key = { _, item -> "${section.id}-${item.id}" }) { itemIndex, item ->
                                val itemSession = sessionForItem(item)
                                val imageUrl = remember(itemSession.serverUrl, itemSession.userId, item.id) {
                                    apiClient.thumbOrPrimaryUrl(itemSession, item, maxWidth = 360)
                                }
                                val itemReq = remember(section.id, item.id) { FocusRequester() }
                                DisposableEffect(section.id, itemIndex, itemReq) {
                                    rowItemRequesters[itemIndex] = itemReq
                                    onDispose {
                                        if (rowItemRequesters[itemIndex] === itemReq) {
                                            rowItemRequesters.remove(itemIndex)
                                        }
                                    }
                                }
                                val tileMod = Modifier
                                    .focusRequester(itemReq)
                                    .let { m ->
                                        if (headerChips.isEmpty() && !hasAppsRow && secIndex == 0 && itemIndex == 0) {
                                            m.focusRequester(firstTileFocusRequester)
                                        } else {
                                            m
                                        }
                                    }

                                KodiHomeTile(
                                    item = item,
                                    imageUrl = imageUrl,
                                    tileWidth = tileWidth,
                                    onClick = {
                                        onSaveFocus(
                                            SavedHomeFocus(
                                                sectionId = section.id,
                                                itemId = item.id,
                                                fallbackSecIdx = secIndex,
                                                fallbackColIdx = itemIndex
                                            )
                                        )
                                        onItemClick(item)
                                    },
                                    onContextMenu = {
                                        onSaveFocus(
                                            SavedHomeFocus(
                                                sectionId = section.id,
                                                itemId = item.id,
                                                fallbackSecIdx = secIndex,
                                                fallbackColIdx = itemIndex
                                            )
                                        )
                                        onItemContextMenu(item)
                                    },
                                    onFocus = {
                                        isChipRowFocused = false
                                        isAppsRowFocused = false
                                        cursor.activeSecIdx = secIndex
                                        cursor.activeColIdx = itemIndex
                                        cursor.activeItemId = item.id
                                        lastColBySectionId[section.id] = itemIndex
                                        val rowScrollActive = cursor.rowScrollJobs[section.id]?.isActive == true
                                        if (!rowScrollActive && !isItemComfortableInViewport(rowListState, itemIndex, marginPx = 12)) {
                                            cursor.rowScrollJobs[section.id] = coroutineScope.launch {
                                                ensureItemVisibleInLazyList(rowListState, itemIndex, marginPx = 20, smooth = true)
                                            }
                                        }
                                        if (!cursor.suppressCenterXCapture) {
                                            val vis = rowListState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
                                            if (vis != null) {
                                                cursor.preferredCenterX = vis.offset + vis.size / 2f
                                            }
                                        }
                                        cursor.backdropJob?.cancel()
                                        cursor.backdropJob = coroutineScope.launch {
                                            delay(260.milliseconds)
                                            onItemFocus(item)
                                        }
                                    },
                                    modifier = tileMod
                                )
                            }
                        }
                        }
                    }
                }
            }
        }
        }
    }
}
