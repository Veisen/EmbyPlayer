package cz.embyplayer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.embyplayer.files.FileManagerPlatform
import cz.embyplayer.model.FileEntry
import cz.embyplayer.model.FileEntryKind
import cz.embyplayer.model.FileLocation
import cz.embyplayer.model.FileSortMode
import cz.embyplayer.model.FileTransferProgress
import cz.embyplayer.model.PlaybackSettings
import cz.embyplayer.model.QrTransferInfo
import cz.embyplayer.model.SmbShareConfig
import cz.embyplayer.model.StorageBookmark
import cz.embyplayer.model.StorageBookmarkKind
import cz.embyplayer.model.fileExtension
import cz.embyplayer.model.formatFileSize
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

private class FilePanelState(
    initialLocation: FileLocation?
) {
    var location by mutableStateOf<FileLocation?>(initialLocation)
    var entries by mutableStateOf<List<FileEntry>>(emptyList())
    var loading by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)
    var selectedKeys by mutableStateOf<Set<String>>(emptySet())
    var focusedEntry by mutableStateOf<FileEntry?>(null)
    var reloadTick by mutableIntStateOf(0)

    fun refresh() {
        reloadTick++
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalUuidApi::class)
@Composable
fun FileManagerScreen(
    playbackSettings: PlaybackSettings,
    offlineDownloadPath: String,
    isCompactWidth: Boolean,
    onUpdatePlaybackSettings: (PlaybackSettings) -> Unit,
    onPlayMedia: (title: String, streamUrl: String, container: String?) -> Unit,
    onRegisterBackIntercept: (((() -> Boolean))?) -> Unit = {},
    onRegisterTopBarActions: ((@Composable () -> Unit)?) -> Unit = {},
    onExitLeftToSidebar: () -> Unit = {},
    onRegisterRecoverFocus: ((() -> Boolean)?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val smbShares = playbackSettings.smbShares
    var showHidden by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf(FileSortMode.NAME) }
    var sortAscending by remember { mutableStateOf(true) }
    var hasAllAccess by remember { mutableStateOf(FileManagerPlatform.hasAllFilesAccess()) }
    var bookmarksTick by remember { mutableIntStateOf(0) }

    val localBookmarks = remember(offlineDownloadPath, bookmarksTick, hasAllAccess) {
        FileManagerPlatform.listLocalBookmarks(offlineDownloadPath.takeIf { it.isNotBlank() })
    }
    val allBookmarks = remember(localBookmarks, smbShares) {
        buildList {
            addAll(localBookmarks)
            smbShares.forEach { cfg ->
                add(
                    StorageBookmark(
                        id = "smb:${cfg.id}",
                        label = cfg.name.ifBlank { cfg.share },
                        kind = StorageBookmarkKind.SMB,
                        location = FileLocation.Smb(cfg.id, ""),
                        detail = cfg.displayAddress()
                    )
                )
            }
        }
    }

    val defaultLeft = remember { localBookmarks.firstOrNull()?.location }
    val defaultRight = remember {
        localBookmarks.getOrNull(1)?.location ?: localBookmarks.firstOrNull()?.location
    }
    val leftPanel = remember { FilePanelState(defaultLeft) }
    val rightPanel = remember { FilePanelState(defaultRight) }
    var activePaneIndex by remember { mutableIntStateOf(0) } // 0 = left, 1 = right
    val activePanel = if (activePaneIndex == 0) leftPanel else rightPanel
    val otherPanel = if (activePaneIndex == 0) rightPanel else leftPanel

    var statusMessage by remember { mutableStateOf<String?>(null) }
    var toolbarHint by remember { mutableStateOf<String?>(null) }
    var actionMenuEntry by remember { mutableStateOf<FileEntry?>(null) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FileEntry?>(null) }
    var deleteTargets by remember { mutableStateOf<List<FileEntry>?>(null) }
    var editingSmbShare by remember { mutableStateOf<SmbShareConfig?>(null) }
    var showSmbDialog by remember { mutableStateOf(false) }
    var qrInfo by remember { mutableStateOf<QrTransferInfo?>(null) }
    val qrUploadedFiles = remember { mutableStateListOf<String>() }
    var transferProgress by remember { mutableStateOf<FileTransferProgress?>(null) }
    var transferJob by remember { mutableStateOf<Job?>(null) }

    val toolbarFirstFocus = remember { FocusRequester() }
    val leftFirstItemFocus = remember { FocusRequester() }
    val rightFirstItemFocus = remember { FocusRequester() }
    val leftBookmarkFocus = remember { FocusRequester() }
    val rightBookmarkFocus = remember { FocusRequester() }

    val anyModalOpen = actionMenuEntry != null ||
        showNewFolderDialog ||
        renameTarget != null ||
        deleteTargets != null ||
        showSmbDialog ||
        qrInfo != null ||
        transferProgress != null

    // Initialize default locations once bookmarks appear
    LaunchedEffect(localBookmarks) {
        if (leftPanel.location == null && localBookmarks.isNotEmpty()) {
            leftPanel.location = localBookmarks.first().location
        }
        if (rightPanel.location == null && localBookmarks.isNotEmpty()) {
            rightPanel.location = localBookmarks.getOrNull(1)?.location ?: localBookmarks.first().location
        }
    }

    fun sortEntries(raw: List<FileEntry>): List<FileEntry> {
        val comparator = when (sortMode) {
            FileSortMode.NAME -> compareBy<FileEntry> { it.name.lowercase() }
            FileSortMode.SIZE -> compareBy<FileEntry> { it.sizeBytes }.thenBy { it.name.lowercase() }
            FileSortMode.DATE -> compareBy<FileEntry> { it.lastModifiedMs }.thenBy { it.name.lowercase() }
            FileSortMode.TYPE -> compareBy<FileEntry> { fileExtension(it.name) }.thenBy { it.name.lowercase() }
        }
        val dirComparator = compareByDescending<FileEntry> { it.isDirectory }
        return if (sortAscending) {
            raw.sortedWith(dirComparator.then(comparator))
        } else {
            raw.sortedWith(dirComparator.then(comparator.reversed()))
        }
    }

    // Load left panel
    LaunchedEffect(leftPanel.location, leftPanel.reloadTick, smbShares, showHidden, sortMode, sortAscending) {
        val loc = leftPanel.location ?: return@LaunchedEffect
        leftPanel.loading = true
        leftPanel.errorMessage = null
        val res = FileManagerPlatform.listDirectory(loc, smbShares, showHidden)
        leftPanel.loading = false
        res.onSuccess { list ->
            leftPanel.entries = sortEntries(list)
            leftPanel.selectedKeys = leftPanel.selectedKeys.intersect(list.map { it.location.displayKey }.toSet())
        }.onFailure { err ->
            leftPanel.entries = emptyList()
            leftPanel.errorMessage = err.message ?: "Nepodařilo se načíst složku."
        }
    }

    // Load right panel
    LaunchedEffect(rightPanel.location, rightPanel.reloadTick, smbShares, showHidden, sortMode, sortAscending) {
        val loc = rightPanel.location ?: return@LaunchedEffect
        rightPanel.loading = true
        rightPanel.errorMessage = null
        val res = FileManagerPlatform.listDirectory(loc, smbShares, showHidden)
        rightPanel.loading = false
        res.onSuccess { list ->
            rightPanel.entries = sortEntries(list)
            rightPanel.selectedKeys = rightPanel.selectedKeys.intersect(list.map { it.location.displayKey }.toSet())
        }.onFailure { err ->
            rightPanel.entries = emptyList()
            rightPanel.errorMessage = err.message ?: "Nepodařilo se načíst složku."
        }
    }

    val stopQrServer: () -> Unit = {
        FileManagerPlatform.stopQrTransferServer()
        qrInfo = null
    }

    val focusActivePanelContent: () -> Boolean = {
        val targetItem = if (activePaneIndex == 0) leftFirstItemFocus else rightFirstItemFocus
        val targetBm = if (activePaneIndex == 0) leftBookmarkFocus else rightBookmarkFocus
        runCatching { targetItem.requestFocus() }.getOrDefault(false) ||
            runCatching { targetBm.requestFocus() }.getOrDefault(false) ||
            runCatching { toolbarFirstFocus.requestFocus() }.getOrDefault(false)
    }

    DisposableEffect(Unit) {
        onRegisterRecoverFocus { focusActivePanelContent() }
        onDispose {
            FileManagerPlatform.stopQrTransferServer()
            onRegisterTopBarActions(null)
            onRegisterRecoverFocus(null)
            onRegisterBackIntercept(null)
        }
    }

    val targetEntriesForAction: (FileEntry?) -> List<FileEntry> = { single ->
        val selected = activePanel.entries.filter { it.location.displayKey in activePanel.selectedKeys }
        when {
            selected.isNotEmpty() -> selected
            single != null -> listOf(single)
            else -> emptyList()
        }
    }

    val refreshBothPanels: () -> Unit = {
        leftPanel.refresh()
        rightPanel.refresh()
        hasAllAccess = FileManagerPlatform.hasAllFilesAccess()
        bookmarksTick++
    }

    fun startCopyOrMove(items: List<FileEntry>, move: Boolean) {
        val dst = otherPanel.location
        when {
            items.isEmpty() -> statusMessage = "Vyber nejdřív soubory nebo složky."
            dst == null -> statusMessage = "Cílový panel nemá otevřenou složku."
            else -> {
                transferJob?.cancel()
                val label = if (move) "Přesouvání" else "Kopírování"
                transferProgress = FileTransferProgress(label, items.first().name, 0, items.size, 0L, 0L)
                transferJob = scope.launch {
                    val res = FileManagerPlatform.copyOrMoveEntries(
                        entries = items,
                        destinationDir = dst,
                        move = move,
                        smbShares = smbShares,
                        onProgress = { progress -> transferProgress = progress }
                    )
                    transferProgress = null
                    transferJob = null
                    res.onSuccess {
                        activePanel.selectedKeys = emptySet()
                        refreshBothPanels()
                        statusMessage = if (move) "Přesunuto (${items.size})." else "Zkopírováno (${items.size})."
                    }.onFailure { err ->
                        refreshBothPanels()
                        statusMessage = err.message ?: "Operace selhala nebo byla zrušena."
                    }
                }
            }
        }
    }

    val openEntry: (FileEntry) -> Unit = { entry ->
        if (entry.isDirectory) {
            activePanel.selectedKeys = emptySet()
            activePanel.location = entry.location
        } else if (entry.kind == FileEntryKind.VIDEO || entry.kind == FileEntryKind.AUDIO) {
            scope.launch {
                statusMessage = "Připravuji přehrávání: ${entry.name}…"
                val res = FileManagerPlatform.resolvePlaybackUrl(entry, smbShares)
                res.onSuccess { url ->
                    statusMessage = null
                    val ext = fileExtension(entry.name).takeIf { it.isNotBlank() }
                    onPlayMedia(entry.name, url, ext)
                }.onFailure { err ->
                    statusMessage = err.message ?: "Nelze přehrát soubor."
                }
            }
        } else {
            scope.launch {
                statusMessage = "Otevírám: ${entry.name}…"
                val res = FileManagerPlatform.openOrInstallFile(
                    entry = entry,
                    smbShares = smbShares,
                    onStatus = { statusMessage = it }
                )
                res.onSuccess { msg -> statusMessage = msg }
                    .onFailure { err -> statusMessage = err.message ?: "Soubor se nepodařilo otevřít." }
            }
        }
    }

    val startQrTransfer: () -> Unit = {
        val target = activePanel.location
        if (target == null) {
            statusMessage = "Otevři nejdřív cílovou složku."
        } else {
            qrUploadedFiles.clear()
            val res = FileManagerPlatform.startQrTransferServer(
                targetDir = target,
                smbShares = smbShares,
                onFilesChanged = { uploaded ->
                    scope.launch {
                        if (!uploaded.isNullOrBlank()) {
                            qrUploadedFiles.add(0, uploaded)
                        }
                        refreshBothPanels()
                    }
                }
            )
            res.onSuccess { info -> qrInfo = info }
                .onFailure { err -> statusMessage = err.message ?: "Nepodařilo se spustit QR server." }
        }
    }

    // Back button closes modals -> clears selection -> navigates up -> exits screen
    DisposableEffect(anyModalOpen, activePanel.selectedKeys, activePanel.location) {
        onRegisterBackIntercept {
            when {
                transferProgress != null -> {
                    transferJob?.cancel()
                    transferJob = null
                    transferProgress = null
                    statusMessage = "Operace zrušena."
                    true
                }
                qrInfo != null -> {
                    stopQrServer()
                    true
                }
                showSmbDialog -> {
                    showSmbDialog = false
                    editingSmbShare = null
                    true
                }
                deleteTargets != null -> {
                    deleteTargets = null
                    true
                }
                renameTarget != null -> {
                    renameTarget = null
                    true
                }
                showNewFolderDialog -> {
                    showNewFolderDialog = false
                    true
                }
                actionMenuEntry != null -> {
                    actionMenuEntry = null
                    true
                }
                activePanel.selectedKeys.isNotEmpty() -> {
                    activePanel.selectedKeys = emptySet()
                    true
                }
                activePanel.location?.let { FileManagerPlatform.parentOf(it) } != null -> {
                    activePanel.location = FileManagerPlatform.parentOf(activePanel.location!!)
                    true
                }
                else -> false
            }
        }
        onDispose {
            onRegisterBackIntercept(null)
        }
    }

    val focusPanel: (Int) -> Unit = { idx ->
        activePaneIndex = idx
        val itemReq = if (idx == 0) leftFirstItemFocus else rightFirstItemFocus
        val bmReq = if (idx == 0) leftBookmarkFocus else rightBookmarkFocus
        if (!runCatching { itemReq.requestFocus() }.getOrDefault(false)) {
            runCatching { bmReq.requestFocus() }
        }
    }

    val openActionsForFocused: () -> Unit = {
        val entry = activePanel.focusedEntry
            ?: activePanel.entries.firstOrNull { it.location.displayKey in activePanel.selectedKeys }
            ?: activePanel.entries.firstOrNull()
        if (entry != null) {
            actionMenuEntry = entry
        } else {
            statusMessage = "Vyber nejdřív soubor nebo složku v panelu."
        }
    }

    val cycleSort: () -> Unit = {
        val values = FileSortMode.entries
        val nextIdx = (values.indexOf(sortMode) + 1) % values.size
        if (nextIdx == 0) sortAscending = !sortAscending
        sortMode = values[nextIdx]
        toolbarHint = "Řadit: ${sortMode.label}${if (sortAscending) " ↑" else " ↓"}"
    }

    // Push compact toolbar into EmbyApp's top bar next to AVR PASSTHROUGH on wide/TV screens
    DisposableEffect(isCompactWidth, sortMode, sortAscending, showHidden, qrInfo != null) {
        if (!isCompactWidth) {
            onRegisterTopBarActions {
                val toolbarScrollState = rememberScrollState()
                HorizontalScrollRowContainer(
                    state = toolbarScrollState,
                    arrowSize = 24.dp,
                    horizontalInset = 2.dp
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(toolbarScrollState),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        FmToolbarChip(
                            label = "Kopír.",
                            hint = "Kopírovat vybrané / fokusovaný soubor do druhého panelu",
                            icon = Icons.Default.ContentCopy,
                            compact = true,
                            modifier = Modifier.focusRequester(toolbarFirstFocus),
                            // Top-bar Back button sits directly left of Kopír. — let D-Pad Left step onto it.
                            onLeft = null,
                            onDown = { focusActivePanelContent() },
                            onHintChange = { toolbarHint = it },
                            onClick = { startCopyOrMove(targetEntriesForAction(activePanel.focusedEntry), move = false) }
                        )
                        FmToolbarChip(
                            label = "Přes.",
                            hint = "Přesunout vybrané / fokusovaný soubor do druhého panelu",
                            icon = Icons.AutoMirrored.Filled.DriveFileMove,
                            compact = true,
                            onDown = { focusActivePanelContent() },
                            onHintChange = { toolbarHint = it },
                            onClick = { startCopyOrMove(targetEntriesForAction(activePanel.focusedEntry), move = true) }
                        )
                        FmToolbarChip(
                            label = "Složka",
                            hint = "Vytvořit novou složku v aktivním panelu",
                            icon = Icons.Default.CreateNewFolder,
                            compact = true,
                            onDown = { focusActivePanelContent() },
                            onHintChange = { toolbarHint = it },
                            onClick = { showNewFolderDialog = true }
                        )
                        FmToolbarChip(
                            label = "Akce",
                            hint = "Otevřít nabídku akcí (přejmenovat, smazat, označit…)",
                            icon = Icons.Default.MoreVert,
                            compact = true,
                            onDown = { focusActivePanelContent() },
                            onHintChange = { toolbarHint = it },
                            onClick = openActionsForFocused
                        )
                        FmToolbarChip(
                            label = "QR",
                            hint = "Spustit QR přenos souborů z mobilu přes Wi-Fi",
                            icon = Icons.Default.QrCode2,
                            compact = true,
                            highlight = qrInfo != null,
                            onDown = { focusActivePanelContent() },
                            onHintChange = { toolbarHint = it },
                            onClick = startQrTransfer
                        )
                        FmToolbarChip(
                            label = "SMB",
                            hint = "Přidat nové SMB / NAS sdílení",
                            icon = Icons.Default.Lan,
                            compact = true,
                            onDown = { focusActivePanelContent() },
                            onHintChange = { toolbarHint = it },
                            onClick = {
                                editingSmbShare = null
                                showSmbDialog = true
                            }
                        )
                        FmToolbarIconChip(
                            hint = "Řadit: ${sortMode.label}${if (sortAscending) " ↑" else " ↓"}",
                            icon = Icons.AutoMirrored.Filled.Sort,
                            onDown = { focusActivePanelContent() },
                            onHintChange = { toolbarHint = it },
                            onClick = cycleSort
                        )
                        FmToolbarIconChip(
                            hint = if (showHidden) "Skryté soubory: ANO" else "Skryté soubory: NE",
                            icon = if (showHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            highlight = showHidden,
                            onDown = { focusActivePanelContent() },
                            onHintChange = { toolbarHint = it },
                            onClick = {
                                showHidden = !showHidden
                                toolbarHint = if (showHidden) "Skryté soubory: ANO" else "Skryté soubory: NE"
                            }
                        )
                        FmToolbarIconChip(
                            hint = "Obnovit oba panely",
                            icon = Icons.Default.Refresh,
                            onDown = { focusActivePanelContent() },
                            onHintChange = { toolbarHint = it },
                            onClick = refreshBothPanels
                        )
                    }
                }
            }
        } else {
            onRegisterTopBarActions(null)
        }
        onDispose {
            // Keep null-cleanup in outer DisposableEffect so state toggles don't flicker top bar
        }
    }

    Box(
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isCompactWidth) 10.dp else 12.dp, vertical = if (isCompactWidth) 8.dp else 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // === COMPACT TOOLBAR (only when top bar isn't hosting actions) ===
            if (isCompactWidth) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    FmToolbarChip(
                        label = "Kopírovat",
                        icon = Icons.Default.ContentCopy,
                        modifier = Modifier.focusRequester(toolbarFirstFocus),
                        onLeft = onExitLeftToSidebar,
                        onClick = { startCopyOrMove(targetEntriesForAction(activePanel.focusedEntry), move = false) }
                    )
                    FmToolbarChip(
                        label = "Přesunout",
                        icon = Icons.AutoMirrored.Filled.DriveFileMove,
                        onClick = { startCopyOrMove(targetEntriesForAction(activePanel.focusedEntry), move = true) }
                    )
                    FmToolbarChip(
                        label = "Složka",
                        icon = Icons.Default.CreateNewFolder,
                        onClick = { showNewFolderDialog = true }
                    )
                    FmToolbarChip(
                        label = "Akce",
                        icon = Icons.Default.MoreVert,
                        onClick = openActionsForFocused
                    )
                    FmToolbarChip(
                        label = "QR",
                        icon = Icons.Default.QrCode2,
                        highlight = qrInfo != null,
                        onClick = startQrTransfer
                    )
                    FmToolbarChip(
                        label = "+ SMB",
                        icon = Icons.Default.Lan,
                        onClick = {
                            editingSmbShare = null
                            showSmbDialog = true
                        }
                    )
                    FmToolbarChip(
                        label = "${sortMode.label}${if (sortAscending) " ↑" else " ↓"}",
                        icon = Icons.AutoMirrored.Filled.Sort,
                        onClick = cycleSort
                    )
                    FmToolbarChip(
                        label = if (showHidden) "Skryté: ANO" else "Skryté: NE",
                        icon = if (showHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        onClick = { showHidden = !showHidden }
                    )
                    FmToolbarChip(
                        label = "Obnovit",
                        icon = Icons.Default.Refresh,
                        onClick = refreshBothPanels
                    )
                }
            }

            // === ALL-FILES PERMISSION BANNER (Android 11+) ===
            if (!hasAllAccess) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF3E2700))
                        .border(1.dp, Color(0xFFFFB74D), RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFFB74D))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pro plný přístup k úložišti a USB diskům povol oprávnění „Přístup ke všem souborům“.",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    EstuaryActionButton(
                        text = "Povolit",
                        isPrimary = true,
                        onClick = {
                            FileManagerPlatform.requestAllFilesAccess()
                            statusMessage = "Po udělení oprávnění se vrať a klepni na Obnovit."
                        }
                    )
                    EstuaryActionButton(
                        text = "Ověřit",
                        isPrimary = false,
                        onClick = refreshBothPanels
                    )
                }
            }

            // === STATUS BAR ===
            if (!statusMessage.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(EstuaryShapes.RowItem)
                        .background(EstuaryColors.Accent.copy(alpha = 0.16f))
                        .border(1.dp, EstuaryColors.AccentBright.copy(alpha = 0.42f), EstuaryShapes.RowItem)
                        .clickable { statusMessage = null }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = statusMessage.orEmpty(),
                        color = Color.White,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Skrýt zprávu",
                        tint = EstuaryColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // === DUAL-PANE OR SINGLE-PANE CONTENT ===
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val dualPane = !isCompactWidth && maxWidth >= 560.dp
                if (dualPane) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FilePanelView(
                            title = "Levý panel",
                            paneIndex = 0,
                            state = leftPanel,
                            isActive = activePaneIndex == 0,
                            bookmarks = allBookmarks,
                            smbShares = smbShares,
                            firstItemFocus = leftFirstItemFocus,
                            firstBookmarkFocus = leftBookmarkFocus,
                            onActivate = { activePaneIndex = 0 },
                            onSelectBookmark = { bm ->
                                activePaneIndex = 0
                                leftPanel.selectedKeys = emptySet()
                                leftPanel.focusedEntry = null
                                leftPanel.location = bm.location
                            },
                            onEditSmbBookmark = { cfg ->
                                editingSmbShare = cfg
                                showSmbDialog = true
                            },
                            onNavigateUp = {
                                activePaneIndex = 0
                                leftPanel.location?.let { FileManagerPlatform.parentOf(it) }?.let { p ->
                                    leftPanel.selectedKeys = emptySet()
                                    leftPanel.focusedEntry = null
                                    leftPanel.location = p
                                }
                            },
                            onEntryFocused = { entry ->
                                activePaneIndex = 0
                                leftPanel.focusedEntry = entry
                            },
                            onEntryClick = { entry ->
                                activePaneIndex = 0
                                leftPanel.focusedEntry = entry
                                openEntry(entry)
                            },
                            onEntryLongClick = { entry ->
                                activePaneIndex = 0
                                leftPanel.focusedEntry = entry
                                actionMenuEntry = entry
                            },
                            onToggleSelect = { entry ->
                                activePaneIndex = 0
                                val key = entry.location.displayKey
                                leftPanel.selectedKeys = if (key in leftPanel.selectedKeys) {
                                    leftPanel.selectedKeys - key
                                } else {
                                    leftPanel.selectedKeys + key
                                }
                            },
                            onSwitchPane = { focusPanel(1) },
                            onExitLeft = onExitLeftToSidebar,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        FilePanelView(
                            title = "Pravý panel",
                            paneIndex = 1,
                            state = rightPanel,
                            isActive = activePaneIndex == 1,
                            bookmarks = allBookmarks,
                            smbShares = smbShares,
                            firstItemFocus = rightFirstItemFocus,
                            firstBookmarkFocus = rightBookmarkFocus,
                            onActivate = { activePaneIndex = 1 },
                            onSelectBookmark = { bm ->
                                activePaneIndex = 1
                                rightPanel.selectedKeys = emptySet()
                                rightPanel.focusedEntry = null
                                rightPanel.location = bm.location
                            },
                            onEditSmbBookmark = { cfg ->
                                editingSmbShare = cfg
                                showSmbDialog = true
                            },
                            onNavigateUp = {
                                activePaneIndex = 1
                                rightPanel.location?.let { FileManagerPlatform.parentOf(it) }?.let { p ->
                                    rightPanel.selectedKeys = emptySet()
                                    rightPanel.focusedEntry = null
                                    rightPanel.location = p
                                }
                            },
                            onEntryFocused = { entry ->
                                activePaneIndex = 1
                                rightPanel.focusedEntry = entry
                            },
                            onEntryClick = { entry ->
                                activePaneIndex = 1
                                rightPanel.focusedEntry = entry
                                openEntry(entry)
                            },
                            onEntryLongClick = { entry ->
                                activePaneIndex = 1
                                rightPanel.focusedEntry = entry
                                actionMenuEntry = entry
                            },
                            onToggleSelect = { entry ->
                                activePaneIndex = 1
                                val key = entry.location.displayKey
                                rightPanel.selectedKeys = if (key in rightPanel.selectedKeys) {
                                    rightPanel.selectedKeys - key
                                } else {
                                    rightPanel.selectedKeys + key
                                }
                            },
                            onSwitchPane = { focusPanel(0) },
                            onExitLeft = { focusPanel(0) },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EstuaryFilterChip(
                                selected = activePaneIndex == 0,
                                onClick = { activePaneIndex = 0 },
                                label = "Panel 1",
                                modifier = Modifier.weight(1f)
                            )
                            EstuaryFilterChip(
                                selected = activePaneIndex == 1,
                                onClick = { activePaneIndex = 1 },
                                label = "Panel 2",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        FilePanelView(
                            title = if (activePaneIndex == 0) "Panel 1" else "Panel 2",
                            paneIndex = activePaneIndex,
                            state = activePanel,
                            isActive = true,
                            bookmarks = allBookmarks,
                            smbShares = smbShares,
                            firstItemFocus = if (activePaneIndex == 0) leftFirstItemFocus else rightFirstItemFocus,
                            firstBookmarkFocus = if (activePaneIndex == 0) leftBookmarkFocus else rightBookmarkFocus,
                            onActivate = {},
                            onSelectBookmark = { bm ->
                                activePanel.selectedKeys = emptySet()
                                activePanel.focusedEntry = null
                                activePanel.location = bm.location
                            },
                            onEditSmbBookmark = { cfg ->
                                editingSmbShare = cfg
                                showSmbDialog = true
                            },
                            onNavigateUp = {
                                activePanel.location?.let { FileManagerPlatform.parentOf(it) }?.let { p ->
                                    activePanel.selectedKeys = emptySet()
                                    activePanel.focusedEntry = null
                                    activePanel.location = p
                                }
                            },
                            onEntryFocused = { entry -> activePanel.focusedEntry = entry },
                            onEntryClick = { entry ->
                                activePanel.focusedEntry = entry
                                openEntry(entry)
                            },
                            onEntryLongClick = { entry ->
                                activePanel.focusedEntry = entry
                                actionMenuEntry = entry
                            },
                            onToggleSelect = { entry ->
                                val key = entry.location.displayKey
                                activePanel.selectedKeys = if (key in activePanel.selectedKeys) {
                                    activePanel.selectedKeys - key
                                } else {
                                    activePanel.selectedKeys + key
                                }
                            },
                            onSwitchPane = { activePaneIndex = if (activePaneIndex == 0) 1 else 0 },
                            onExitLeft = onExitLeftToSidebar,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                }
            }

            // === SUBTLE KEY HINT / TOOLBAR TOOLTIP BAR ===
            if (!isCompactWidth) {
                Text(
                    text = toolbarHint
                        ?: "OK: otevřít / přehrát  •  Dlouhý OK / Menu / Akce: možnosti  •  Mezerník: označit  •  ← / →: panel",
                    color = if (toolbarHint != null) EstuaryColors.AccentBright else EstuaryColors.TextSecondary.copy(alpha = 0.78f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }

        // === MODALS (all use proper .focusProperties { onExit }.focusGroup() ordering!) ===
        actionMenuEntry?.let { entry ->
            val targets = targetEntriesForAction(entry)
            val isSelected = entry.location.displayKey in activePanel.selectedKeys
            FileActionsModal(
                entry = entry,
                selectedCount = activePanel.selectedKeys.size,
                isEntrySelected = isSelected,
                otherPaneLabel = otherPanel.location?.let { FileManagerPlatform.formatLocationLabel(it, smbShares) }.orEmpty(),
                onOpenOrPlay = {
                    actionMenuEntry = null
                    openEntry(entry)
                },
                onToggleSelect = {
                    val key = entry.location.displayKey
                    activePanel.selectedKeys = if (key in activePanel.selectedKeys) {
                        activePanel.selectedKeys - key
                    } else {
                        activePanel.selectedKeys + key
                    }
                    actionMenuEntry = null
                },
                onSelectAll = {
                    activePanel.selectedKeys = if (activePanel.selectedKeys.size == activePanel.entries.size) {
                        emptySet()
                    } else {
                        activePanel.entries.map { it.location.displayKey }.toSet()
                    }
                    actionMenuEntry = null
                },
                onCopy = {
                    actionMenuEntry = null
                    startCopyOrMove(targets, move = false)
                },
                onMove = {
                    actionMenuEntry = null
                    startCopyOrMove(targets, move = true)
                },
                onRename = {
                    actionMenuEntry = null
                    renameTarget = entry
                },
                onDelete = {
                    actionMenuEntry = null
                    deleteTargets = targets
                },
                onDismiss = { actionMenuEntry = null }
            )
        }

        if (showNewFolderDialog) {
            TextPromptModal(
                title = "Nová složka",
                label = "Název složky",
                initialValue = "",
                confirmLabel = "Vytvořit",
                onConfirm = { name ->
                    val parent = activePanel.location
                    showNewFolderDialog = false
                    if (parent != null) {
                        scope.launch {
                            FileManagerPlatform.createDirectory(parent, name, smbShares)
                                .onSuccess {
                                    refreshBothPanels()
                                    statusMessage = "Vytvořena složka: $name"
                                }
                                .onFailure { err ->
                                    statusMessage = err.message ?: "Nepodařilo se vytvořit složku."
                                }
                        }
                    }
                },
                onDismiss = { showNewFolderDialog = false }
            )
        }

        renameTarget?.let { target ->
            TextPromptModal(
                title = "Přejmenovat",
                label = "Nový název",
                initialValue = target.name,
                confirmLabel = "Přejmenovat",
                onConfirm = { newName ->
                    renameTarget = null
                    scope.launch {
                        FileManagerPlatform.renameEntry(target, newName, smbShares)
                            .onSuccess {
                                activePanel.selectedKeys = emptySet()
                                refreshBothPanels()
                                statusMessage = "Přejmenováno na: $newName"
                            }
                            .onFailure { err ->
                                statusMessage = err.message ?: "Přejmenování selhalo."
                            }
                    }
                },
                onDismiss = { renameTarget = null }
            )
        }

        deleteTargets?.let { targets ->
            ConfirmDeleteModal(
                entries = targets,
                onConfirm = {
                    deleteTargets = null
                    transferJob?.cancel()
                    transferProgress = FileTransferProgress("Mazání", targets.firstOrNull()?.name.orEmpty(), 0, targets.size, 0L, 0L)
                    transferJob = scope.launch {
                        val res = FileManagerPlatform.deleteEntries(
                            entries = targets,
                            smbShares = smbShares,
                            onProgress = { transferProgress = it }
                        )
                        transferProgress = null
                        transferJob = null
                        activePanel.selectedKeys = emptySet()
                        refreshBothPanels()
                        res.onSuccess { statusMessage = "Smazáno (${targets.size})." }
                            .onFailure { err -> statusMessage = err.message ?: "Mazání selhalo." }
                    }
                },
                onDismiss = { deleteTargets = null }
            )
        }

        if (showSmbDialog) {
            SmbShareDialog(
                initial = editingSmbShare,
                onSave = { cfg ->
                    val existing = playbackSettings.smbShares
                    val updated = if (existing.any { it.id == cfg.id }) {
                        existing.map { if (it.id == cfg.id) cfg else it }
                    } else {
                        existing + cfg
                    }
                    onUpdatePlaybackSettings(playbackSettings.copy(smbShares = updated))
                    activePanel.selectedKeys = emptySet()
                    activePanel.location = FileLocation.Smb(cfg.id, "")
                    showSmbDialog = false
                    editingSmbShare = null
                    statusMessage = "Uloženo SMB sdílení: ${cfg.name}"
                },
                onDelete = editingSmbShare?.let { old ->
                    {
                        val updated = playbackSettings.smbShares.filterNot { it.id == old.id }
                        onUpdatePlaybackSettings(playbackSettings.copy(smbShares = updated))
                        if ((leftPanel.location as? FileLocation.Smb)?.shareId == old.id) {
                            leftPanel.location = localBookmarks.firstOrNull()?.location
                        }
                        if ((rightPanel.location as? FileLocation.Smb)?.shareId == old.id) {
                            rightPanel.location = localBookmarks.firstOrNull()?.location
                        }
                        showSmbDialog = false
                        editingSmbShare = null
                        statusMessage = "SMB sdílení odstraněno."
                    }
                },
                onDismiss = {
                    showSmbDialog = false
                    editingSmbShare = null
                }
            )
        }

        qrInfo?.let { info ->
            QrTransferModal(
                info = info,
                uploadedFiles = qrUploadedFiles,
                onDismiss = stopQrServer
            )
        }

        transferProgress?.let { progress ->
            TransferProgressModal(
                progress = progress,
                onCancel = {
                    transferJob?.cancel()
                    transferJob = null
                    transferProgress = null
                    refreshBothPanels()
                    statusMessage = "Operace zrušena."
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilePanelView(
    title: String,
    paneIndex: Int,
    state: FilePanelState,
    isActive: Boolean,
    bookmarks: List<StorageBookmark>,
    smbShares: List<SmbShareConfig>,
    firstItemFocus: FocusRequester,
    firstBookmarkFocus: FocusRequester,
    onActivate: () -> Unit,
    onSelectBookmark: (StorageBookmark) -> Unit,
    onEditSmbBookmark: (SmbShareConfig) -> Unit,
    onNavigateUp: () -> Unit,
    onEntryFocused: (FileEntry) -> Unit,
    onEntryClick: (FileEntry) -> Unit,
    onEntryLongClick: (FileEntry) -> Unit,
    onToggleSelect: (FileEntry) -> Unit,
    onSwitchPane: () -> Unit,
    onExitLeft: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val borderColor = if (isActive) EstuaryColors.AccentBright.copy(alpha = 0.85f) else EstuaryColors.SoftWhiteBorder
    val shape = EstuaryShapes.Panel
    val locLabel = state.location?.let { FileManagerPlatform.formatLocationLabel(it, smbShares) } ?: "—"
    val canGoUp = state.location?.let { FileManagerPlatform.parentOf(it) } != null

    Column(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0x9A06192C), Color(0xB804111E))
                )
            )
            .border(BorderStroke(if (isActive) 1.5.dp else 1.dp, borderColor), shape)
            // Use pointerInput (NOT clickable!) so D-Pad focus enters bookmarks & files instead of getting trapped on the outer panel box
            .pointerInput(Unit) { detectTapGestures { onActivate() } }
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Panel Header + Quick Bookmarks
        val bookmarksScrollState = rememberScrollState()
        HorizontalScrollRowContainer(
            state = bookmarksScrollState,
            modifier = Modifier.fillMaxWidth(),
            arrowSize = 24.dp,
            horizontalInset = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(bookmarksScrollState),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = if (isActive) EstuaryColors.AccentBright else EstuaryColors.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                bookmarks.forEachIndexed { bmIdx, bm ->
                    val isCurrentRoot = when (val cur = state.location) {
                        is FileLocation.Local -> (bm.location as? FileLocation.Local)?.path == cur.path
                        is FileLocation.Smb -> (bm.location as? FileLocation.Smb)?.shareId == cur.shareId
                        null -> false
                    }
                    val icon = when (bm.kind) {
                        StorageBookmarkKind.INTERNAL -> Icons.Default.PhoneAndroid
                        StorageBookmarkKind.DOWNLOADS -> Icons.Default.Download
                        StorageBookmarkKind.OFFLINE_EMBY -> Icons.Default.Movie
                        StorageBookmarkKind.USB -> Icons.Default.Usb
                        StorageBookmarkKind.HOME -> Icons.Default.Home
                        StorageBookmarkKind.VIDEOS -> Icons.Default.Movie
                        StorageBookmarkKind.DRIVE -> Icons.Default.Storage
                        StorageBookmarkKind.SMB -> Icons.Default.Lan
                    }
                    var bmFocused by remember { mutableStateOf(false) }
                    val bmShape = EstuaryShapes.Badge
                    val bmBg = when {
                        bmFocused -> Brush.horizontalGradient(
                            listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
                        )
                        isCurrentRoot -> Brush.horizontalGradient(
                            listOf(EstuaryColors.Accent.copy(alpha = 0.45f), EstuaryColors.AccentGradientEnd.copy(alpha = 0.36f))
                        )
                        else -> Brush.verticalGradient(
                            listOf(Color(0xA60A243D), Color(0xB3061727))
                        )
                    }
                    Row(
                        modifier = Modifier
                            .let { m -> if (bmIdx == 0) m.focusRequester(firstBookmarkFocus) else m }
                            .onFocusChanged {
                                bmFocused = it.isFocused || it.hasFocus
                                if (it.isFocused) onActivate()
                            }
                            .onPreviewKeyEvent { ev ->
                                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when {
                                    bmIdx == 0 && ev.key == Key.DirectionLeft -> {
                                        onExitLeft()
                                        true
                                    }
                                    ev.key == Key.Tab -> {
                                        onSwitchPane()
                                        true
                                    }
                                    else -> false
                                }
                            }
                            .graphicsLayer {
                                val s = if (bmFocused) 1.05f else 1f
                                scaleX = s
                                scaleY = s
                                shadowElevation = if (bmFocused) 8.dp.toPx() else 0f
                                this.shape = bmShape
                                clip = true
                            }
                            .background(bmBg, bmShape)
                            .border(
                                width = if (bmFocused) 1.5.dp else 1.dp,
                                color = when {
                                    bmFocused -> EstuaryColors.AccentBright
                                    isCurrentRoot -> EstuaryColors.AccentBright.copy(alpha = 0.72f)
                                    else -> EstuaryColors.SoftWhiteBorder
                                },
                                shape = bmShape
                            )
                            .combinedClickable(
                                onClick = { onSelectBookmark(bm) },
                                onLongClick = {
                                    if (bm.kind == StorageBookmarkKind.SMB) {
                                        val id = (bm.location as? FileLocation.Smb)?.shareId
                                        smbShares.firstOrNull { it.id == id }?.let(onEditSmbBookmark)
                                    }
                                }
                            )
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = if (bmFocused || isCurrentRoot) Color.White else EstuaryColors.AccentBright,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = bm.label,
                            color = if (bmFocused || isCurrentRoot) Color.White else EstuaryColors.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Current Path Bar + Parent Up button
        var upFocused by remember { mutableStateOf(false) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(EstuaryShapes.RowItem)
                .background(Color(0x5A041321))
                .border(1.dp, EstuaryColors.SoftWhiteBorder, EstuaryShapes.RowItem)
                .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .let { m ->
                        if (canGoUp) {
                            m.onFocusChanged {
                                upFocused = it.isFocused || it.hasFocus
                                if (it.isFocused) onActivate()
                            }
                                .graphicsLayer {
                                    val s = if (upFocused) 1.06f else 1f
                                    scaleX = s
                                    scaleY = s
                                    this.shape = EstuaryShapes.Badge
                                    clip = true
                                }
                                .background(
                                    if (upFocused) Brush.horizontalGradient(
                                        listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
                                    ) else Brush.verticalGradient(
                                        listOf(Color(0xB30A243D), Color(0xBF061727))
                                    ),
                                    EstuaryShapes.Badge
                                )
                                .border(
                                    width = if (upFocused) 1.5.dp else 1.dp,
                                    color = if (upFocused) EstuaryColors.AccentBright else EstuaryColors.SoftWhiteBorder,
                                    shape = EstuaryShapes.Badge
                                )
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft) {
                                        onExitLeft()
                                        true
                                    } else false
                                }
                                .clickable(onClick = onNavigateUp)
                        } else m
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.ArrowUpward,
                    contentDescription = "O úroveň výš",
                    tint = when {
                        !canGoUp -> EstuaryColors.TextSecondary.copy(alpha = 0.35f)
                        upFocused -> Color.White
                        else -> EstuaryColors.AccentBright
                    },
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = locLabel,
                color = EstuaryColors.TextPrimary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (state.selectedKeys.isNotEmpty()) {
                EstuaryBadge("${state.selectedKeys.size} vybr.", containerColor = EstuaryColors.Accent)
            }
        }

        HorizontalDivider(color = EstuaryColors.BorderSubtle)

        // File List Body
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.loading -> {
                    CircularProgressIndicator(
                        color = EstuaryColors.AccentBright,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                state.errorMessage != null -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFF8A65))
                        Text(
                            text = state.errorMessage.orEmpty(),
                            color = EstuaryColors.TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
                state.entries.isEmpty() -> {
                    Text(
                        text = "Složka je prázdná",
                        color = EstuaryColors.TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .mouseVerticalScroll(listState)
                    ) {
                        itemsIndexed(state.entries, key = { _, e -> e.location.displayKey }) { idx, entry ->
                            val isSelected = entry.location.displayKey in state.selectedKeys
                            FileEntryRow(
                                entry = entry,
                                isSelected = isSelected,
                                modifier = Modifier
                                    .let { m -> if (idx == 0) m.focusRequester(firstItemFocus) else m }
                                    .onFocusChanged {
                                        if (it.isFocused) {
                                            onActivate()
                                            onEntryFocused(entry)
                                        }
                                    }
                                    .onPreviewKeyEvent { ev ->
                                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                        when (ev.key) {
                                            Key.Menu, Key.Info, Key.ButtonY -> {
                                                onEntryLongClick(entry)
                                                true
                                            }
                                            Key.Spacebar, Key.ButtonX -> {
                                                onToggleSelect(entry)
                                                true
                                            }
                                            Key.Tab -> {
                                                onSwitchPane()
                                                true
                                            }
                                            Key.DirectionRight -> {
                                                if (paneIndex == 0) {
                                                    onSwitchPane()
                                                    true
                                                } else false
                                            }
                                            Key.DirectionLeft -> {
                                                onExitLeft()
                                                true
                                            }
                                            else -> false
                                        }
                                    },
                                onClick = { onEntryClick(entry) },
                                onLongClick = { onEntryLongClick(entry) },
                                onToggleSelect = { onToggleSelect(entry) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileEntryRow(
    entry: FileEntry,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleSelect: () -> Unit
) {
    val iconAndTint: Pair<ImageVector, Color> = when (entry.kind) {
        FileEntryKind.DIRECTORY -> Icons.Default.Folder to Color(0xFFFFD54F)
        FileEntryKind.VIDEO -> Icons.Default.Movie to EstuaryColors.AccentBright
        FileEntryKind.AUDIO -> Icons.Default.MusicNote to Color(0xFF81C784)
        FileEntryKind.IMAGE -> Icons.Default.Image to Color(0xFFCE93D8)
        FileEntryKind.APK -> Icons.Default.Android to Color(0xFFA5D6A7)
        FileEntryKind.ARCHIVE -> Icons.Default.Archive to Color(0xFFFFB74D)
        FileEntryKind.DOCUMENT -> Icons.Default.Description to Color(0xFF90CAF9)
        FileEntryKind.OTHER -> Icons.AutoMirrored.Filled.InsertDriveFile to EstuaryColors.TextSecondary
    }
    var hasFocus by remember { mutableStateOf(false) }
    val shape = EstuaryShapes.RowItem
    val bgBrush = when {
        hasFocus -> Brush.horizontalGradient(
            listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
        )
        isSelected -> Brush.horizontalGradient(
            listOf(EstuaryColors.Accent.copy(alpha = 0.34f), EstuaryColors.AccentGradientEnd.copy(alpha = 0.22f))
        )
        else -> Brush.verticalGradient(
            listOf(Color(0x330E2942), Color(0x28061626))
        )
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
            .graphicsLayer {
                val s = if (hasFocus) 1.014f else 1f
                scaleX = s
                scaleY = s
                shadowElevation = if (hasFocus) 8.dp.toPx() else 0f
                this.shape = shape
                clip = true
            }
            .background(bgBrush, shape)
            .border(
                width = if (hasFocus) 1.5.dp else 0.75.dp,
                color = when {
                    hasFocus -> EstuaryColors.AccentBright
                    isSelected -> EstuaryColors.AccentBright.copy(alpha = 0.65f)
                    else -> Color(0x1EFFFFFF)
                },
                shape = shape
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (isSelected) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
            contentDescription = "Vybrat",
            tint = when {
                hasFocus -> Color.White
                isSelected -> EstuaryColors.AccentBright
                else -> EstuaryColors.TextSecondary.copy(alpha = 0.55f)
            },
            modifier = Modifier
                .size(18.dp)
                .pointerInput(entry.location.displayKey) { detectTapGestures { onToggleSelect() } }
        )
        Icon(
            imageVector = iconAndTint.first,
            contentDescription = null,
            tint = if (hasFocus) Color.White else iconAndTint.second,
            modifier = Modifier.size(19.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                color = if (hasFocus) Color.White else EstuaryColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = if (entry.isDirectory || hasFocus) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = buildList {
                if (entry.isDirectory) add("Složka") else add(formatFileSize(entry.sizeBytes))
                if (entry.lastModifiedMs > 0L) add(formatShortDate(entry.lastModifiedMs))
            }.joinToString(" • ")
            Text(
                text = meta,
                color = if (hasFocus) Color.White.copy(alpha = 0.88f) else EstuaryColors.TextSecondary,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FmToolbarChip(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    hint: String? = null,
    compact: Boolean = false,
    highlight: Boolean = false,
    onLeft: (() -> Unit)? = null,
    onDown: (() -> Boolean)? = null,
    onHintChange: ((String?) -> Unit)? = null,
    onClick: () -> Unit
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = EstuaryShapes.Badge
    val bgBrush = when {
        hasFocus -> Brush.horizontalGradient(
            listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
        )
        highlight -> Brush.horizontalGradient(
            listOf(EstuaryColors.Accent.copy(alpha = 0.45f), EstuaryColors.AccentGradientEnd.copy(alpha = 0.38f))
        )
        else -> Brush.verticalGradient(
            listOf(Color(0xC00A243D), Color(0xCC061727))
        )
    }
    Row(
        modifier = modifier
            .onFocusChanged { st ->
                hasFocus = st.isFocused || st.hasFocus
                if (onHintChange != null && hint != null && st.isFocused) {
                    onHintChange(hint)
                }
            }
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    ev.key == Key.DirectionLeft && onLeft != null -> {
                        onLeft()
                        true
                    }
                    ev.key == Key.DirectionDown && onDown != null -> onDown()
                    else -> false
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
                    highlight -> EstuaryColors.AccentBright.copy(alpha = 0.72f)
                    else -> EstuaryColors.SoftWhiteBorder
                },
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 3.dp else 4.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 4.dp)
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (hasFocus || highlight) Color.White else EstuaryColors.AccentBright,
            modifier = Modifier.size(if (compact) 12.dp else 13.dp)
        )
        Text(
            text = label,
            color = if (hasFocus || highlight) Color.White else EstuaryColors.TextPrimary,
            fontSize = if (compact) 10.sp else 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun FmToolbarIconChip(
    hint: String,
    icon: ImageVector,
    highlight: Boolean = false,
    onDown: (() -> Boolean)? = null,
    onHintChange: ((String?) -> Unit)? = null,
    onClick: () -> Unit
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = EstuaryShapes.Badge
    val bgBrush = when {
        hasFocus -> Brush.horizontalGradient(
            listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
        )
        highlight -> Brush.horizontalGradient(
            listOf(EstuaryColors.Accent.copy(alpha = 0.45f), EstuaryColors.AccentGradientEnd.copy(alpha = 0.38f))
        )
        else -> Brush.verticalGradient(
            listOf(Color(0xC00A243D), Color(0xCC061727))
        )
    }
    Box(
        modifier = Modifier
            .size(23.dp)
            .onFocusChanged { st ->
                hasFocus = st.isFocused || st.hasFocus
                if (onHintChange != null && st.isFocused) onHintChange(hint)
            }
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown && onDown != null) {
                    onDown()
                } else false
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
                    highlight -> EstuaryColors.AccentBright.copy(alpha = 0.72f)
                    else -> EstuaryColors.SoftWhiteBorder
                },
                shape = shape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = hint,
            tint = if (hasFocus || highlight) Color.White else EstuaryColors.AccentBright,
            modifier = Modifier.size(13.dp)
        )
    }
}

@Composable
private fun FmModalShell(
    title: String,
    maxWidthDp: Int = 480,
    contentPaddingDp: Int = 14,
    contentSpacingDp: Int = 8,
    onDismiss: () -> Unit,
    firstFocus: FocusRequester,
    content: @Composable (closeFocus: FocusRequester) -> Unit
) {
    val closeFocus = remember { FocusRequester() }
    var closeFocused by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(60.milliseconds)
        runCatching { firstFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xBA020912))
            .clickable(onClick = onDismiss)
            .padding(vertical = 8.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = EstuaryColors.SidebarBackground,
            shape = EstuaryShapes.Dialog,
            border = BorderStroke(1.5.dp, Color(0x55A8DEFF)),
            shadowElevation = 20.dp,
            modifier = Modifier
                .widthIn(min = 300.dp, max = maxWidthDp.dp)
                .fillMaxWidth(0.92f)
                .clickable(enabled = false) {}
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(EstuaryColors.BannerGradientStart, EstuaryColors.BannerGradientEnd)
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(36.dp)
                            .focusRequester(closeFocus)
                            .focusProperties { down = firstFocus }
                            .onFocusChanged { closeFocused = it.isFocused || it.hasFocus }
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                                    runCatching { firstFocus.requestFocus() }.getOrDefault(false)
                                } else false
                            }
                            .background(if (closeFocused) EstuaryColors.Accent else Color.Transparent, CircleShape)
                            .estuaryFocusBorder(shape = CircleShape)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Zavřít", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
                val contentScrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .mouseVerticalScroll(contentScrollState)
                        .verticalScroll(contentScrollState)
                        .padding(contentPaddingDp.dp),
                    verticalArrangement = Arrangement.spacedBy(contentSpacingDp.dp)
                ) {
                    content(closeFocus)
                }
            }
        }
    }
}

@Composable
private fun FileActionsModal(
    entry: FileEntry,
    selectedCount: Int,
    isEntrySelected: Boolean,
    otherPaneLabel: String,
    onOpenOrPlay: () -> Unit,
    onToggleSelect: () -> Unit,
    onSelectAll: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(entry.location.displayKey) {
        runCatching { firstFocus.requestFocus() }
    }
    FmModalShell(
        title = entry.name,
        maxWidthDp = 500,
        contentPaddingDp = 12,
        contentSpacingDp = 8,
        onDismiss = onDismiss,
        firstFocus = firstFocus
    ) { closeFocus ->
        val openLabel = when (entry.kind) {
            FileEntryKind.DIRECTORY -> "Otevřít složku"
            FileEntryKind.VIDEO, FileEntryKind.AUDIO -> "Přehrát v EmbyPlayeru"
            FileEntryKind.APK -> "Instalovat APK"
            else -> "Otevřít"
        }
        val upMod = Modifier
            .focusProperties { up = closeFocus }
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp) {
                    runCatching { closeFocus.requestFocus() }.getOrDefault(false)
                } else false
            }
        val countSuffix = if (selectedCount > 1) " ($selectedCount)" else ""
        if (otherPaneLabel.isNotBlank()) {
            Text(
                text = "Cíl druhého panelu: $otherPaneLabel",
                color = EstuaryColors.AccentBright,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        EstuaryActionButton(openLabel, isPrimary = true, onClick = onOpenOrPlay, modifier = Modifier.fillMaxWidth().focusRequester(firstFocus).then(upMod))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            EstuaryActionButton(
                text = if (isEntrySelected) "Zrušit výběr" else "Označit",
                isPrimary = false,
                onClick = onToggleSelect,
                modifier = Modifier.weight(1f)
            )
            EstuaryActionButton(
                text = "Vybrat vše",
                isPrimary = false,
                onClick = onSelectAll,
                modifier = Modifier.weight(1f),
                leadingIcon = { Icon(Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            EstuaryActionButton(
                text = "Kopírovat$countSuffix",
                isPrimary = false,
                onClick = onCopy,
                modifier = Modifier.weight(1f),
                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
            EstuaryActionButton(
                text = "Přesunout$countSuffix",
                isPrimary = false,
                onClick = onMove,
                modifier = Modifier.weight(1f),
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            EstuaryActionButton(
                text = "Přejmenovat",
                isPrimary = false,
                onClick = onRename,
                modifier = Modifier.weight(1f),
                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
            EstuaryActionButton(
                text = "Smazat$countSuffix",
                isPrimary = false,
                onClick = onDelete,
                modifier = Modifier.weight(1f),
                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFFF8A80), modifier = Modifier.size(16.dp)) }
            )
        }
    }
}

@Composable
private fun TextPromptModal(
    title: String,
    label: String,
    initialValue: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    FmModalShell(title = title, maxWidthDp = 460, onDismiss = onDismiss, firstFocus = firstFocus) { closeFocus ->
        EstuaryTextInput(
            value = value,
            onValueChange = { value = it },
            label = label,
            confirmLabel = confirmLabel,
            focusRequester = firstFocus,
            modifier = Modifier
                .fillMaxWidth()
                .focusProperties { up = closeFocus }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            EstuaryActionButton("Zrušit", isPrimary = false, onClick = onDismiss, modifier = Modifier.weight(1f))
            EstuaryActionButton(
                confirmLabel,
                isPrimary = true,
                onClick = { if (value.isNotBlank()) onConfirm(value.trim()) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ConfirmDeleteModal(
    entries: List<FileEntry>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    FmModalShell(title = "Potvrdit smazání", maxWidthDp = 460, onDismiss = onDismiss, firstFocus = firstFocus) { closeFocus ->
        val summary = if (entries.size == 1) {
            "Opravdu chceš trvale smazat „${entries.first().name}“?"
        } else {
            "Opravdu chceš trvale smazat ${entries.size} vybraných položek?"
        }
        Text(text = summary, color = EstuaryColors.TextPrimary, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            EstuaryActionButton(
                "Zrušit",
                isPrimary = false,
                onClick = onDismiss,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(firstFocus)
                    .focusProperties { up = closeFocus }
            )
            EstuaryActionButton("Smazat", isPrimary = true, onClick = onConfirm, modifier = Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalUuidApi::class)
@Composable
private fun SmbShareDialog(
    initial: SmbShareConfig?,
    onSave: (SmbShareConfig) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var host by remember(initial) { mutableStateOf(initial?.host.orEmpty()) }
    var portStr by remember(initial) { mutableStateOf((initial?.port ?: 445).toString()) }
    var share by remember(initial) { mutableStateOf(initial?.share.orEmpty()) }
    var basePath by remember(initial) { mutableStateOf(initial?.basePath.orEmpty()) }
    var username by remember(initial) { mutableStateOf(initial?.username.orEmpty()) }
    var password by remember(initial) { mutableStateOf(initial?.password.orEmpty()) }
    var guest by remember(initial) { mutableStateOf(initial?.guest ?: false) }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }

    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    fun buildConfig(): SmbShareConfig = SmbShareConfig(
        id = initial?.id ?: Uuid.random().toString(),
        name = name.trim().ifBlank { share.trim().ifBlank { host.trim() } },
        host = host.trim(),
        port = portStr.trim().toIntOrNull()?.coerceIn(1, 65535) ?: 445,
        share = share.trim().trim('/', '\\'),
        username = username.trim(),
        password = password,
        guest = guest,
        basePath = basePath.trim().trim('/', '\\')
    )

    FmModalShell(
        title = if (initial == null) "Přidat SMB sdílení" else "Upravit SMB sdílení",
        maxWidthDp = 560,
        contentPaddingDp = 12,
        contentSpacingDp = 6,
        onDismiss = onDismiss,
        firstFocus = firstFocus
    ) { closeFocus ->
        EstuaryTextInput(
            value = name,
            onValueChange = { name = it },
            label = "Název (např. NAS Filmy)",
            focusRequester = firstFocus,
            modifier = Modifier
                .fillMaxWidth()
                .focusProperties { up = closeFocus }
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp) {
                        runCatching { closeFocus.requestFocus() }.getOrDefault(false)
                    } else false
                }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            EstuaryTextInput(
                value = host,
                onValueChange = { host = it },
                label = "Server / IP adresa",
                placeholder = "192.168.1.10",
                modifier = Modifier.weight(1f)
            )
            EstuaryTextInput(
                value = portStr,
                onValueChange = { portStr = it.filter { ch -> ch.isDigit() } },
                label = "Port",
                modifier = Modifier.width(96.dp)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            EstuaryTextInput(
                value = share,
                onValueChange = { share = it },
                label = "Sdílení (share)",
                placeholder = "video",
                modifier = Modifier.weight(1f)
            )
            EstuaryTextInput(
                value = basePath,
                onValueChange = { basePath = it },
                label = "Podsložka (volit.)",
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Připojit jako host / anonymně", color = EstuaryColors.TextPrimary, fontSize = 13.sp)
            Switch(checked = guest, onCheckedChange = { guest = it })
        }
        if (!guest) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                EstuaryTextInput(
                    value = username,
                    onValueChange = { username = it },
                    label = "Uživatel",
                    modifier = Modifier.weight(1f)
                )
                EstuaryTextInput(
                    value = password,
                    onValueChange = { password = it },
                    label = "Heslo",
                    isPassword = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (!testStatus.isNullOrBlank()) {
            Text(
                text = testStatus.orEmpty(),
                color = if (testStatus!!.startsWith("Připojení OK")) Color(0xFF81C784) else Color(0xFFFF8A80),
                fontSize = 12.sp
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            EstuaryActionButton(
                text = if (testing) "Testuji…" else "Test připojení",
                isPrimary = false,
                onClick = {
                    if (!testing) {
                        testing = true
                        testStatus = null
                        val cfg = buildConfig()
                        scope.launch {
                            val res = FileManagerPlatform.testSmbShare(cfg)
                            testing = false
                            testStatus = res.getOrElse { it.message ?: "Připojení selhalo." }
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            )
            EstuaryActionButton(
                text = "Uložit",
                isPrimary = true,
                onClick = {
                    val cfg = buildConfig()
                    if (cfg.host.isNotBlank() && cfg.share.isNotBlank()) onSave(cfg)
                    else testStatus = "Vyplň server i název sdílení."
                },
                modifier = Modifier.weight(1f)
            )
        }
        if (onDelete != null) {
            EstuaryActionButton(
                text = "Odstranit SMB sdílení",
                isPrimary = false,
                onClick = onDelete,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun QrTransferModal(
    info: QrTransferInfo,
    uploadedFiles: List<String>,
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(info.url) { runCatching { firstFocus.requestFocus() } }
    FmModalShell(
        title = "QR přenos souborů z mobilu",
        maxWidthDp = 620,
        contentPaddingDp = 14,
        contentSpacingDp = 10,
        onDismiss = onDismiss,
        firstFocus = firstFocus
    ) { closeFocus ->
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val wide = maxWidth >= 420.dp
            val qrBlock: @Composable () -> Unit = {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .padding(8.dp)
                ) {
                    QrCodeImage(content = info.url, size = if (wide) 164.dp else 180.dp)
                }
            }
            val infoBlock: @Composable (Modifier) -> Unit = { mod ->
                Column(
                    modifier = mod,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = info.url,
                        color = EstuaryColors.AccentBright,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Naskenuj QR v telefonu (stejná Wi-Fi). Soubory se nahrají do:\n${info.targetLabel}",
                        color = EstuaryColors.TextSecondary,
                        fontSize = 12.sp
                    )
                    if (uploadedFiles.isNotEmpty()) {
                        HorizontalDivider(color = EstuaryColors.BorderSubtle)
                        Text(
                            text = "Přijaté soubory (${uploadedFiles.size}):",
                            color = Color(0xFF81C784),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        uploadedFiles.take(4).forEach { fname ->
                            Text(
                                text = "• $fname",
                                color = Color.White,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    EstuaryActionButton(
                        text = "Zastavit server a zavřít",
                        isPrimary = true,
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(firstFocus)
                            .focusProperties { up = closeFocus }
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp) {
                                    runCatching { closeFocus.requestFocus() }.getOrDefault(false)
                                } else false
                            }
                    )
                }
            }
            if (wide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    qrBlock()
                    infoBlock(Modifier.weight(1f))
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    qrBlock()
                    infoBlock(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun TransferProgressModal(
    progress: FileTransferProgress,
    onCancel: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    FmModalShell(
        title = "${progress.operationLabel} (${progress.filesDone}/${progress.filesTotal})",
        maxWidthDp = 460,
        onDismiss = onCancel,
        firstFocus = firstFocus
    ) { closeFocus ->
        Text(
            text = progress.currentFileName,
            color = Color.White,
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (progress.bytesTotal > 0L) {
            val fraction = (progress.bytesDone.toFloat() / progress.bytesTotal.toFloat()).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { fraction },
                color = EstuaryColors.AccentBright,
                trackColor = EstuaryColors.SurfaceElevated,
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
            )
            Text(
                text = "${formatFileSize(progress.bytesDone)} / ${formatFileSize(progress.bytesTotal)} (${(fraction * 100).toInt()}%)",
                color = EstuaryColors.TextSecondary,
                fontSize = 12.sp
            )
        } else {
            LinearProgressIndicator(
                color = EstuaryColors.AccentBright,
                trackColor = EstuaryColors.SurfaceElevated,
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
            )
        }
        EstuaryActionButton(
            text = "Zrušit",
            isPrimary = false,
            onClick = onCancel,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(firstFocus)
                .focusProperties { up = closeFocus }
        )
    }
}

private fun formatShortDate(epochMs: Long): String = runCatching {
    val ldt = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZone.currentSystemDefault())
    val dd = ldt.day.toString().padStart(2, '0')
    val mm = ldt.month.ordinal.plus(1).toString().padStart(2, '0')
    val yy = ldt.year
    "$dd.$mm.$yy"
}.getOrDefault("")
