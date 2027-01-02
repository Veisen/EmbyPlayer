package cz.sferaplay.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import cz.sferaplay.i18n.LocalAppStrings
import cz.sferaplay.model.PlaybackSettings
import cz.sferaplay.system.InstalledTvApp
import cz.sferaplay.system.TvAppsLauncher
import cz.sferaplay.system.TvLauncherState
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

private enum class AppDrawerFilter {
    ALL,
    PINNED,
    TV,
    OTHER
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppsDrawerScreen(
    launcherState: TvLauncherState,
    playbackSettings: PlaybackSettings,
    isCompactWidth: Boolean,
    showHeaderRow: Boolean = true,
    firstTileFocusRequester: FocusRequester = remember { FocusRequester() },
    onUpdatePlaybackSettings: (PlaybackSettings) -> Unit,
    onOpenAppContextMenu: ((InstalledTvApp) -> Unit)? = null,
    onExitLeftToSidebar: () -> Unit = {},
    onRegisterRecoverFocus: ((() -> Boolean)?) -> Unit = {}
) {
    val s = LocalAppStrings.current.tvLauncher
    val common = LocalAppStrings.current.common
    var filter by remember { mutableStateOf(AppDrawerFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var showHidden by remember { mutableStateOf(false) }
    var isManagingPinned by remember { mutableStateOf(false) }
    var localContextApp by remember { mutableStateOf<InstalledTvApp?>(null) }
    var lastFocusedAppKey by remember { mutableStateOf<String?>(null) }
    val itemRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val coroutineScope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()

    val pinnedSet = remember(playbackSettings.tvPinnedAppPackages) {
        playbackSettings.tvPinnedAppPackages.toSet()
    }
    val hiddenSet = remember(playbackSettings.tvHiddenAppPackages) {
        playbackSettings.tvHiddenAppPackages.toSet()
    }

    LaunchedEffect(Unit) {
        TvAppsLauncher.refreshStatus()
        TvAppsLauncher.refreshApps()
    }

    DisposableEffect(Unit) {
        onRegisterRecoverFocus {
            val lastFocusedReq = lastFocusedAppKey?.let { itemRequesters[it] }
            if (lastFocusedReq != null && runCatching { lastFocusedReq.requestFocus() }.getOrDefault(false)) {
                return@onRegisterRecoverFocus true
            }
            if (runCatching { firstTileFocusRequester.requestFocus() }.getOrDefault(false)) {
                return@onRegisterRecoverFocus true
            }
            if (itemRequesters.values.any { req -> runCatching { req.requestFocus() }.getOrDefault(false) }) {
                return@onRegisterRecoverFocus true
            }
            if (gridState.layoutInfo.totalItemsCount > 0) {
                coroutineScope.launch {
                    gridState.scrollToItem(0)
                    withFrameNanos { }
                    runCatching { firstTileFocusRequester.requestFocus() }
                }
                return@onRegisterRecoverFocus true
            }
            false
        }
        onDispose { onRegisterRecoverFocus(null) }
    }

    fun togglePin(pkg: String) {
        val updated = if (pkg in pinnedSet) {
            playbackSettings.tvPinnedAppPackages.filterNot { it == pkg }
        } else {
            (playbackSettings.tvPinnedAppPackages + pkg).distinct()
        }
        onUpdatePlaybackSettings(playbackSettings.copy(tvPinnedAppPackages = updated))
    }

    val visibleApps = remember(
        launcherState.apps,
        playbackSettings.tvLauncherShowSideloadedApps,
        pinnedSet,
        hiddenSet,
        showHidden,
        filter,
        searchQuery
    ) {
        val q = searchQuery.trim()
        launcherState.apps.filter { app ->
            if (!showHidden && app.packageName in hiddenSet) return@filter false
            if (!playbackSettings.tvLauncherShowSideloadedApps && !app.isTvApp && app.packageName !in pinnedSet) {
                return@filter false
            }
            if (q.isNotEmpty() &&
                !app.label.contains(q, ignoreCase = true) &&
                !app.packageName.contains(q, ignoreCase = true)
            ) {
                return@filter false
            }
            when (filter) {
                AppDrawerFilter.ALL -> true
                AppDrawerFilter.PINNED -> app.packageName in pinnedSet
                AppDrawerFilter.TV -> app.isTvApp
                AppDrawerFilter.OTHER -> !app.isTvApp
            }
        }
    }

    val pinnedApps = remember(visibleApps, pinnedSet, filter, searchQuery, playbackSettings.tvPinnedAppPackages) {
        if (filter == AppDrawerFilter.ALL && searchQuery.isBlank()) {
            val order = playbackSettings.tvPinnedAppPackages
            visibleApps.filter { it.packageName in pinnedSet }
                .sortedBy { order.indexOf(it.packageName).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }
        } else {
            emptyList()
        }
    }

    val remainingApps = remember(visibleApps, pinnedApps) {
        if (pinnedApps.isEmpty()) visibleApps
        else {
            val pinnedPkgs = pinnedApps.map { it.packageName }.toSet()
            visibleApps.filterNot { it.packageName in pinnedPkgs }
        }
    }

    val hasHiddenApps = remember(launcherState.apps, hiddenSet) {
        launcherState.apps.any { it.packageName in hiddenSet }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = if (isCompactWidth) 12.dp else 20.dp,
                end = if (isCompactWidth) 12.dp else 20.dp,
                top = if (showHeaderRow) 10.dp else 2.dp,
                bottom = 8.dp
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showHeaderRow) {
            // Header + quick launcher actions (compact screens / standalone fallback)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Apps,
                    contentDescription = null,
                    tint = EstuaryColors.AccentBright,
                    modifier = Modifier.size(if (isCompactWidth) 20.dp else 24.dp)
                )
                Text(
                    text = s.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(modifier = Modifier.weight(1f))
                TvLauncherTopBarActions(
                    launcherState = launcherState,
                    compact = isCompactWidth
                )
            }
        }

        // Filters + Manage favorites + compact TV-safe search pill
        if (!isCompactWidth) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppsFilterPill(
                        selected = filter == AppDrawerFilter.ALL,
                        onClick = { filter = AppDrawerFilter.ALL },
                        label = s.filterAll,
                        onExitLeft = onExitLeftToSidebar
                    )
                    AppsFilterPill(
                        selected = filter == AppDrawerFilter.PINNED,
                        onClick = { filter = AppDrawerFilter.PINNED },
                        label = if (pinnedSet.isEmpty()) s.filterPinned else "${s.filterPinned} (${pinnedSet.size})"
                    )
                    AppsFilterPill(
                        selected = filter == AppDrawerFilter.TV,
                        onClick = { filter = AppDrawerFilter.TV },
                        label = s.filterTv
                    )
                    AppsFilterPill(
                        selected = filter == AppDrawerFilter.OTHER,
                        onClick = { filter = AppDrawerFilter.OTHER },
                        label = s.filterOther
                    )
                    AppsFilterPill(
                        selected = isManagingPinned,
                        onClick = { isManagingPinned = !isManagingPinned },
                        label = if (isManagingPinned) common.done else s.btnManagePinned,
                        accentOverride = EstuaryColors.Gold
                    )
                    if (hasHiddenApps) {
                        AppsFilterPill(
                            selected = showHidden,
                            onClick = { showHidden = !showHidden },
                            label = if (showHidden) s.hideHidden else s.showHidden
                        )
                    }
                }
                AppsSearchPill(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = s.searchPlaceholder,
                    clearLabel = common.close,
                    compact = false,
                    modifier = Modifier.width(220.dp)
                )
            }
        } else {
            AppsSearchPill(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = s.searchPlaceholder,
                clearLabel = common.close,
                compact = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppsFilterPill(
                    selected = filter == AppDrawerFilter.ALL,
                    onClick = { filter = AppDrawerFilter.ALL },
                    label = s.filterAll,
                    compact = true,
                    onExitLeft = onExitLeftToSidebar
                )
                AppsFilterPill(
                    selected = filter == AppDrawerFilter.PINNED,
                    onClick = { filter = AppDrawerFilter.PINNED },
                    label = if (pinnedSet.isEmpty()) s.filterPinned else "${s.filterPinned} (${pinnedSet.size})",
                    compact = true
                )
                AppsFilterPill(
                    selected = filter == AppDrawerFilter.TV,
                    onClick = { filter = AppDrawerFilter.TV },
                    label = s.filterTv,
                    compact = true
                )
                AppsFilterPill(
                    selected = filter == AppDrawerFilter.OTHER,
                    onClick = { filter = AppDrawerFilter.OTHER },
                    label = s.filterOther,
                    compact = true
                )
                AppsFilterPill(
                    selected = isManagingPinned,
                    onClick = { isManagingPinned = !isManagingPinned },
                    label = if (isManagingPinned) common.done else s.btnManagePinned,
                    compact = true,
                    accentOverride = EstuaryColors.Gold
                )
                if (hasHiddenApps) {
                    AppsFilterPill(
                        selected = showHidden,
                        onClick = { showHidden = !showHidden },
                        label = if (showHidden) s.hideHidden else s.showHidden,
                        compact = true
                    )
                }
            }
        }

        if (isManagingPinned) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(EstuaryColors.Gold.copy(alpha = 0.14f))
                    .border(1.dp, EstuaryColors.Gold.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PushPin,
                    contentDescription = null,
                    tint = EstuaryColors.Gold,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = s.managePinnedHint,
                    color = EstuaryColors.TextPrimary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        // Grid content
        if (launcherState.isLoading && launcherState.apps.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = EstuaryColors.AccentBright)
            }
        } else if (visibleApps.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = s.emptyState,
                    style = MaterialTheme.typography.bodyLarge,
                    color = EstuaryColors.TextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            val minCellWidth = if (isCompactWidth) 136.dp else 188.dp
            val hSpacing = if (isCompactWidth) 10.dp else 14.dp
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val colCount = ((maxWidth + hSpacing) / (minCellWidth + hSpacing)).toInt().coerceAtLeast(1)
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = minCellWidth),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(hSpacing),
                    verticalArrangement = Arrangement.spacedBy(if (isCompactWidth) 12.dp else 16.dp)
                ) {
                    if (pinnedApps.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "header-pinned") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PushPin,
                                    contentDescription = null,
                                    tint = EstuaryColors.Gold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = s.pinnedSection,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = EstuaryColors.Gold
                                )
                            }
                        }
                        itemsIndexed(
                            items = pinnedApps,
                            key = { _, app -> "pinned-${app.packageName}" }
                        ) { idx, app ->
                            val itemKey = "pinned-${app.packageName}"
                            val fallbackRequester = remember(itemKey) { FocusRequester() }
                            val tileRequester = if (idx == 0) firstTileFocusRequester else fallbackRequester
                            DisposableEffect(itemKey, tileRequester) {
                                itemRequesters[itemKey] = tileRequester
                                onDispose {
                                    if (itemRequesters[itemKey] === tileRequester) {
                                        itemRequesters.remove(itemKey)
                                    }
                                }
                            }
                            AppTileCard(
                                app = app,
                                isPinned = true,
                                isHidden = app.packageName in hiddenSet,
                                isManagingPinned = isManagingPinned,
                                sideloadBadge = s.badgeSideload,
                                hiddenBadge = s.badgeHidden,
                                modifier = Modifier.focusRequester(tileRequester),
                                onFocused = { lastFocusedAppKey = itemKey },
                                onExitLeft = if (idx % colCount == 0) onExitLeftToSidebar else null,
                                onClick = {
                                    if (isManagingPinned) togglePin(app.packageName)
                                    else TvAppsLauncher.launchApp(app.packageName, app.activityName)
                                },
                                onLongClick = {
                                    if (onOpenAppContextMenu != null) onOpenAppContextMenu(app)
                                    else localContextApp = app
                                }
                            )
                        }
                        if (remainingApps.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "divider-all") {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    HorizontalDivider(
                                        color = EstuaryColors.BorderSubtle,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                    Text(
                                        text = s.allAppsSection,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = EstuaryColors.TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    itemsIndexed(
                        items = remainingApps,
                        key = { _, app -> "app-${app.packageName}" }
                    ) { idx, app ->
                        val isFirstOverall = pinnedApps.isEmpty() && idx == 0
                        val itemKey = "app-${app.packageName}"
                        val fallbackRequester = remember(itemKey) { FocusRequester() }
                        val tileRequester = if (isFirstOverall) firstTileFocusRequester else fallbackRequester
                        DisposableEffect(itemKey, tileRequester) {
                            itemRequesters[itemKey] = tileRequester
                            onDispose {
                                if (itemRequesters[itemKey] === tileRequester) {
                                    itemRequesters.remove(itemKey)
                                }
                            }
                        }
                        val isPinned = app.packageName in pinnedSet
                        AppTileCard(
                            app = app,
                            isPinned = isPinned,
                            isHidden = app.packageName in hiddenSet,
                            isManagingPinned = isManagingPinned,
                            sideloadBadge = s.badgeSideload,
                            hiddenBadge = s.badgeHidden,
                            modifier = Modifier.focusRequester(tileRequester),
                            onFocused = { lastFocusedAppKey = itemKey },
                            onExitLeft = if (idx % colCount == 0) onExitLeftToSidebar else null,
                            onClick = {
                                if (isManagingPinned) togglePin(app.packageName)
                                else TvAppsLauncher.launchApp(app.packageName, app.activityName)
                            },
                            onLongClick = {
                                if (onOpenAppContextMenu != null) onOpenAppContextMenu(app)
                                else localContextApp = app
                            }
                        )
                    }
                }
            }
        }
    }

    // Fallback local context menu when caller does not hoist overlay
    localContextApp?.let { app ->
        TvAppContextMenuDialog(
            app = app,
            playbackSettings = playbackSettings,
            onUpdatePlaybackSettings = onUpdatePlaybackSettings,
            onDismiss = { localContextApp = null }
        )
    }
}

@Composable
private fun AppsFilterPill(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    compact: Boolean = false,
    accentOverride: Color? = null,
    onExitLeft: (() -> Unit)? = null
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = EstuaryShapes.Chip
    val bgBrush = when {
        hasFocus && accentOverride != null && selected -> Brush.horizontalGradient(
            listOf(Color(0xFF8A6508), accentOverride.copy(alpha = 0.85f))
        )
        hasFocus -> Brush.horizontalGradient(
            listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
        )
        selected && accentOverride != null -> Brush.horizontalGradient(
            listOf(accentOverride.copy(alpha = 0.30f), accentOverride.copy(alpha = 0.18f))
        )
        selected -> Brush.horizontalGradient(
            listOf(EstuaryColors.Accent.copy(alpha = 0.45f), EstuaryColors.AccentGradientEnd.copy(alpha = 0.38f))
        )
        else -> Brush.verticalGradient(
            listOf(Color(0xC00A243D), Color(0xCC061727))
        )
    }
    val borderColor = when {
        hasFocus && accentOverride != null && selected -> accentOverride
        hasFocus -> EstuaryColors.AccentBright
        selected && accentOverride != null -> accentOverride.copy(alpha = 0.85f)
        selected -> EstuaryColors.AccentBright.copy(alpha = 0.72f)
        else -> EstuaryColors.SoftWhiteBorder
    }
    val textColor = when {
        hasFocus -> Color.White
        selected && accentOverride != null -> accentOverride
        selected -> Color.White
        else -> EstuaryColors.TextPrimary
    }
    Box(
        modifier = Modifier
            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft && onExitLeft != null) {
                    onExitLeft()
                    true
                } else {
                    false
                }
            }
            .graphicsLayer {
                val s = if (hasFocus) 1.05f else 1f
                scaleX = s
                scaleY = s
                shadowElevation = if (hasFocus) 10.dp.toPx() else 2.dp.toPx()
                this.shape = shape
                clip = true
            }
            .background(brush = bgBrush, shape = shape)
            .border(
                width = if (hasFocus) 1.5.dp else 1.dp,
                color = borderColor,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 13.dp else 16.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = if (compact) 12.sp else 14.sp,
            fontWeight = if (hasFocus || selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun TvLauncherTopBarActions(
    launcherState: TvLauncherState,
    compact: Boolean = false,
    onExitLeft: (() -> Unit)? = null
) {
    val s = LocalAppStrings.current.tvLauncher
    val common = LocalAppStrings.current.common
    Row(
        modifier = if (compact) Modifier.horizontalScroll(rememberScrollState()) else Modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TopBarCompactPill(
            icon = Icons.Default.Refresh,
            label = if (compact) "" else common.refresh,
            contentDescription = common.refresh,
            onExitLeft = onExitLeft,
            onClick = {
                TvAppsLauncher.refreshStatus()
                TvAppsLauncher.refreshApps()
            }
        )
        if (launcherState.isLauncherAliasEnabled && !launcherState.hasHomeRole && !launcherState.isDefaultLauncher) {
            TopBarCompactPill(
                icon = Icons.Default.Home,
                label = s.btnSetDefault,
                isPrimary = true,
                onClick = { TvAppsLauncher.openHomeSettings() }
            )
        }
        if (launcherState.isLauncherAliasEnabled && !launcherState.isDefaultLauncher && !launcherState.isAccessibilityEnabled) {
            TopBarCompactPill(
                icon = Icons.Default.Home,
                label = s.btnEnableAccessibility,
                isPrimary = true,
                onClick = { TvAppsLauncher.openAccessibilitySettings() }
            )
        }
        if (launcherState.isOverrideActive) {
            TopBarCompactPill(
                icon = Icons.Default.Home,
                label = s.btnStockLauncher,
                onClick = { TvAppsLauncher.openOtherLauncher() }
            )
        }
        TopBarCompactPill(
            icon = Icons.Default.Settings,
            label = s.btnSystemSettings,
            onClick = { TvAppsLauncher.openSystemSettings() }
        )
    }
}

@Composable
private fun TopBarCompactPill(
    icon: ImageVector,
    label: String,
    isPrimary: Boolean = false,
    contentDescription: String? = null,
    onExitLeft: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = EstuaryShapes.Badge
    val bgBrush = when {
        hasFocus -> Brush.horizontalGradient(
            listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
        )
        isPrimary -> Brush.horizontalGradient(
            listOf(EstuaryColors.Accent.copy(alpha = 0.45f), EstuaryColors.AccentGradientEnd.copy(alpha = 0.38f))
        )
        else -> Brush.verticalGradient(
            listOf(Color(0xC00A243D), Color(0xCC061727))
        )
    }
    Row(
        modifier = Modifier
            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft && onExitLeft != null) {
                    onExitLeft()
                    true
                } else {
                    false
                }
            }
            .graphicsLayer {
                val scale = if (hasFocus) 1.05f else 1f
                scaleX = scale
                scaleY = scale
                shadowElevation = if (hasFocus) 10.dp.toPx() else 2.dp.toPx()
                this.shape = shape
                clip = true
            }
            .background(bgBrush, shape)
            .border(
                width = if (hasFocus) 1.5.dp else 1.dp,
                color = when {
                    hasFocus -> EstuaryColors.AccentBright
                    isPrimary -> EstuaryColors.AccentBright.copy(alpha = 0.72f)
                    else -> EstuaryColors.SoftWhiteBorder
                },
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = if (label.isEmpty()) 6.dp else 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (hasFocus || isPrimary) Color.White else EstuaryColors.AccentBright,
            modifier = Modifier.size(13.dp)
        )
        if (label.isNotEmpty()) {
            Text(
                text = label,
                color = if (hasFocus || isPrimary) Color.White else EstuaryColors.TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AppsSearchPill(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    clearLabel: String,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val host = LocalCustomKeyboardHost.current
    val autoOpenCustomOsk = host?.autoOpenOnClick == true
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    val requester = remember { FocusRequester() }
    var hasFocus by remember { mutableStateOf(false) }
    val shape = EstuaryShapes.Chip
    val bgBrush = if (hasFocus) {
        Brush.horizontalGradient(
            listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
        )
    } else {
        Brush.verticalGradient(
            listOf(Color(0xC00A243D), Color(0xCC061727))
        )
    }

    DisposableEffect(host, requester) {
        onDispose {
            if (host?.activeRequest?.originFocusRequester === requester) {
                host.close(restoreFocus = false)
            }
        }
    }

    val openKeyboard: () -> Unit = {
        softwareKeyboard?.hide()
        host?.open(
            CustomKeyboardRequest(
                label = placeholder,
                initialValue = query,
                placeholder = placeholder,
                originFocusRequester = requester,
                onConfirm = onQueryChange
            )
        )
    }

    Row(
        modifier = modifier
            .height(if (compact) 32.dp else 34.dp)
            .focusRequester(requester)
            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
            .then(
                if (autoOpenCustomOsk) {
                    Modifier.onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown &&
                            (ev.key == Key.Enter || ev.key == Key.NumPadEnter || ev.key == Key.DirectionCenter)
                        ) {
                            openKeyboard()
                            true
                        } else {
                            false
                        }
                    }
                } else {
                    Modifier
                }
            )
            .graphicsLayer {
                val s = if (hasFocus) 1.05f else 1f
                scaleX = s
                scaleY = s
                shadowElevation = if (hasFocus) 10.dp.toPx() else 2.dp.toPx()
                this.shape = shape
                clip = true
            }
            .background(brush = bgBrush, shape = shape)
            .border(
                width = if (hasFocus) 1.5.dp else 1.dp,
                color = if (hasFocus) EstuaryColors.AccentBright else EstuaryColors.SoftWhiteBorder,
                shape = shape
            )
            .then(
                if (autoOpenCustomOsk) Modifier.clickable(onClick = openKeyboard)
                else Modifier
            )
            .padding(horizontal = if (compact) 12.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = if (hasFocus) Color.White else EstuaryColors.TextSecondary,
            modifier = Modifier.size(if (compact) 14.dp else 16.dp)
        )
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (autoOpenCustomOsk) {
                Text(
                    text = query.ifEmpty { placeholder },
                    color = when {
                        hasFocus -> Color.White
                        query.isEmpty() -> EstuaryColors.TextPrimary.copy(alpha = 0.78f)
                        else -> Color.White
                    },
                    fontSize = if (compact) 12.sp else 14.sp,
                    fontWeight = if (hasFocus) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                val textFieldState = rememberTextFieldState(initialText = query)
                LaunchedEffect(query) {
                    if (textFieldState.text.toString() != query) {
                        textFieldState.setTextAndPlaceCursorAtEnd(query)
                    }
                }
                LaunchedEffect(textFieldState) {
                    snapshotFlow { textFieldState.text.toString() }
                        .collect { latest ->
                            if (latest != query) {
                                onQueryChange(latest)
                            }
                        }
                }
                BasicTextField(
                    state = textFieldState,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = TextStyle(
                        color = Color.White,
                        fontSize = if (compact) 12.sp else 14.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    cursorBrush = SolidColor(EstuaryColors.AccentBright),
                    modifier = Modifier.fillMaxWidth(),
                    decorator = { inner ->
                        if (textFieldState.text.isEmpty()) {
                            Text(
                                text = placeholder,
                                color = EstuaryColors.TextPrimary.copy(alpha = 0.78f),
                                fontSize = if (compact) 12.sp else 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        inner()
                    }
                )
            }
        }
        if (query.isNotEmpty()) {
            IconButton(
                onClick = { onQueryChange("") },
                modifier = Modifier.size(20.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = clearLabel,
                    tint = EstuaryColors.TextSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
internal fun TvAppContextMenuDialog(
    app: InstalledTvApp,
    playbackSettings: PlaybackSettings,
    onUpdatePlaybackSettings: (PlaybackSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current.tvLauncher
    val isPinned = app.packageName in playbackSettings.tvPinnedAppPackages
    val isFirstPinned = playbackSettings.tvPinnedAppPackages.firstOrNull() == app.packageName
    val isHidden = app.packageName in playbackSettings.tvHiddenAppPackages
    val firstActionFocus = remember(app.packageName) { FocusRequester() }
    var ignoreHeldConfirm by remember(app.packageName) {
        mutableStateOf(ContextMenuGuard.consumeOpenedByLongPress())
    }
    var lastHeldDownMark by remember(app.packageName) {
        mutableStateOf(TimeSource.Monotonic.markNow())
    }

    LaunchedEffect(app.packageName) {
        runCatching { firstActionFocus.requestFocus() }
    }

    DisposableEffect(app.packageName) {
        onDispose { ContextMenuGuard.clear() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAD020912))
            .onPreviewKeyEvent { ev ->
                val isConfirmKey = ev.key == Key.Enter ||
                    ev.key == Key.NumPadEnter ||
                    ev.key == Key.DirectionCenter
                if (isConfirmKey) {
                    when (ev.type) {
                        KeyEventType.KeyDown -> {
                            if (isRepeatKeyEvent(ev)) {
                                lastHeldDownMark = TimeSource.Monotonic.markNow()
                                true
                            } else if (ignoreHeldConfirm &&
                                ContextMenuGuard.isConfirmStillHeld &&
                                lastHeldDownMark.elapsedNow() <= 1500.milliseconds
                            ) {
                                lastHeldDownMark = TimeSource.Monotonic.markNow()
                                true
                            } else {
                                ignoreHeldConfirm = false
                                ContextMenuGuard.clear()
                                false
                            }
                        }
                        KeyEventType.KeyUp -> {
                            if (ignoreHeldConfirm) {
                                ignoreHeldConfirm = false
                                ContextMenuGuard.clear()
                                true
                            } else {
                                false
                            }
                        }
                        else -> false
                    }
                } else if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.Back)) {
                    ContextMenuGuard.clear()
                    onDismiss()
                    true
                } else {
                    false
                }
            }
            .pointerInput(Unit) {
                detectTapGestures {
                    ContextMenuGuard.clear()
                    onDismiss()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = EstuaryColors.SidebarBackground,
            shape = EstuaryShapes.Dialog,
            shadowElevation = 20.dp,
            border = BorderStroke(1.5.dp, Color(0x55A8DEFF)),
            modifier = Modifier
                .width(420.dp)
                .fillMaxWidth(0.82f)
                .pointerInput(Unit) { detectTapGestures { /* consume */ } }
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup()
        ) {
            Column {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(EstuaryColors.BannerGradientStart, EstuaryColors.BannerGradientEnd)
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = app.label,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = app.packageName,
                        color = Color(0xFFE0F2FE),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    KodiContextMenuRow(
                        label = s.actionLaunch,
                        icon = Icons.AutoMirrored.Filled.Launch,
                        modifier = Modifier.focusRequester(firstActionFocus),
                        onClick = {
                            if (ignoreHeldConfirm) return@KodiContextMenuRow
                            ContextMenuGuard.clear()
                            onDismiss()
                            TvAppsLauncher.launchApp(app.packageName, app.activityName)
                        }
                    )
                    KodiContextMenuRow(
                        label = if (isPinned) s.actionUnpin else s.actionPin,
                        icon = Icons.Default.PushPin,
                        iconTint = if (isPinned) EstuaryColors.Gold else EstuaryColors.AccentBright,
                        onClick = {
                            if (ignoreHeldConfirm) return@KodiContextMenuRow
                            ContextMenuGuard.clear()
                            val updated = if (isPinned) {
                                playbackSettings.tvPinnedAppPackages.filterNot { it == app.packageName }
                            } else {
                                (playbackSettings.tvPinnedAppPackages + app.packageName).distinct()
                            }
                            onUpdatePlaybackSettings(playbackSettings.copy(tvPinnedAppPackages = updated))
                            onDismiss()
                        }
                    )
                    if (!isFirstPinned) {
                        KodiContextMenuRow(
                            label = s.actionMoveFirst,
                            icon = Icons.Default.ArrowUpward,
                            iconTint = EstuaryColors.Gold,
                            onClick = {
                                if (ignoreHeldConfirm) return@KodiContextMenuRow
                                ContextMenuGuard.clear()
                                val updated = listOf(app.packageName) +
                                    playbackSettings.tvPinnedAppPackages.filterNot { it == app.packageName }
                                onUpdatePlaybackSettings(playbackSettings.copy(tvPinnedAppPackages = updated))
                                onDismiss()
                            }
                        )
                    }
                    KodiContextMenuRow(
                        label = if (isHidden) s.actionUnhide else s.actionHide,
                        icon = if (isHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        onClick = {
                            if (ignoreHeldConfirm) return@KodiContextMenuRow
                            ContextMenuGuard.clear()
                            val updated = if (isHidden) {
                                playbackSettings.tvHiddenAppPackages.filterNot { it == app.packageName }
                            } else {
                                (playbackSettings.tvHiddenAppPackages + app.packageName).distinct()
                            }
                            onUpdatePlaybackSettings(playbackSettings.copy(tvHiddenAppPackages = updated))
                            onDismiss()
                        }
                    )
                    KodiContextMenuRow(
                        label = s.actionAppInfo,
                        icon = Icons.Default.Info,
                        onClick = {
                            if (ignoreHeldConfirm) return@KodiContextMenuRow
                            ContextMenuGuard.clear()
                            onDismiss()
                            TvAppsLauncher.openAppDetails(app.packageName)
                        }
                    )
                    if (!app.isSystemApp) {
                        KodiContextMenuRow(
                            label = s.actionUninstall,
                            icon = Icons.Default.Delete,
                            iconTint = Color(0xFFFF6B6B),
                            textColor = Color(0xFFFFB4B4),
                            onClick = {
                                if (ignoreHeldConfirm) return@KodiContextMenuRow
                                ContextMenuGuard.clear()
                                onDismiss()
                                TvAppsLauncher.uninstallApp(app.packageName)
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AppTileCard(
    app: InstalledTvApp,
    isPinned: Boolean,
    isHidden: Boolean = false,
    isManagingPinned: Boolean = false,
    sideloadBadge: String = LocalAppStrings.current.tvLauncher.badgeSideload,
    hiddenBadge: String = LocalAppStrings.current.tvLauncher.badgeHidden,
    modifier: Modifier = Modifier,
    onFocused: (() -> Unit)? = null,
    onExitLeft: (() -> Unit)? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var hasFocus by remember { mutableStateOf(false) }
    val bannerBytes by produceState<ByteArray?>(initialValue = null, app.packageName, app.activityName) {
        value = if (app.isTvApp) TvAppsLauncher.loadBannerBytes(app) else null
    }
    val iconBytes by produceState<ByteArray?>(initialValue = null, app.packageName, app.activityName, bannerBytes) {
        value = if (bannerBytes == null) TvAppsLauncher.loadIconBytes(app) else null
    }

    val cardShape = EstuaryShapes.Card
    val footerBrush = when {
        hasFocus && isManagingPinned -> Brush.horizontalGradient(
            listOf(Color(0xFF8A6508), EstuaryColors.Gold.copy(alpha = 0.85f))
        )
        hasFocus -> Brush.horizontalGradient(
            listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
        )
        else -> Brush.verticalGradient(
            listOf(Color(0xE0071C30), Color(0xEE041322))
        )
    }
    val borderBrush = when {
        hasFocus && isManagingPinned -> Brush.verticalGradient(
            listOf(EstuaryColors.Gold, Color(0xFFE5A93B))
        )
        hasFocus -> Brush.verticalGradient(
            listOf(Color(0xCC6CE4FF), EstuaryColors.AccentBright)
        )
        isManagingPinned && isPinned -> Brush.verticalGradient(
            listOf(EstuaryColors.Gold.copy(alpha = 0.9f), EstuaryColors.Gold.copy(alpha = 0.55f))
        )
        else -> Brush.verticalGradient(
            listOf(EstuaryColors.SurfaceTopHighlight, Color(0x14FFFFFF))
        )
    }
    val borderWidth = if (hasFocus || (isManagingPinned && isPinned)) 2.dp else 1.dp
    val subtitleText = when {
        isHidden -> hiddenBadge
        !app.isTvApp -> sideloadBadge
        else -> LocalAppStrings.current.tvLauncher.title
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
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
            .graphicsLayer {
                val scale = if (hasFocus) 1.035f else 1f
                scaleX = scale
                scaleY = scale
                shadowElevation = if (hasFocus) 14.dp.toPx() else 4.dp.toPx()
                shape = cardShape
                clip = true
                alpha = if (isHidden && !hasFocus) 0.55f else 1f
            }
            .background(EstuaryColors.CardBackgroundBottom, cardShape)
            .border(borderWidth, borderBrush, cardShape)
            .kodiItemInteraction(
                onClick = onClick,
                onContextMenu = onLongClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(EstuaryColors.SurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            when {
                bannerBytes != null -> {
                    AsyncImage(
                        model = bannerBytes,
                        contentDescription = app.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                iconBytes != null -> {
                    AsyncImage(
                        model = iconBytes,
                        contentDescription = app.label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
                else -> {
                    Icon(
                        imageVector = Icons.Default.Apps,
                        contentDescription = app.label,
                        tint = EstuaryColors.AccentBright.copy(alpha = 0.7f),
                        modifier = Modifier.size(42.dp)
                    )
                }
            }

            if (isManagingPinned) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isPinned) EstuaryColors.Gold.copy(alpha = 0.92f)
                            else Color.Black.copy(alpha = 0.68f)
                        )
                        .padding(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = null,
                        tint = if (isPinned) Color(0xFF111827) else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            // Corner badges (pin / hidden / sideload)
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isPinned && !isManagingPinned) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.68f))
                            .padding(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = null,
                            tint = EstuaryColors.Gold,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                if (isHidden) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = hiddenBadge,
                            color = Color(0xFFFFB74D),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else if (!app.isTvApp) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.68f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = sideloadBadge,
                            color = EstuaryColors.TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(footerBrush)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = app.label,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitleText,
                color = if (hasFocus) Color.White else EstuaryColors.TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}
