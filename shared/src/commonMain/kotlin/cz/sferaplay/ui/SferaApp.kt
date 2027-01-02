package cz.sferaplay.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sferaplay.shared.generated.resources.Res
import sferaplay.shared.generated.resources.app_icon
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.zIndex
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.ktor3.KtorNetworkFetcherFactory
import cz.sferaplay.emby.RemoteAuthHeaderStore
import cz.sferaplay.emby.EmbyApiClient
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.plugin
import io.ktor.client.request.header
import cz.sferaplay.i18n.AppLanguage
import cz.sferaplay.i18n.AppStringsRegistry
import cz.sferaplay.i18n.LocalAppLanguage
import cz.sferaplay.i18n.LocalAppStrings
import cz.sferaplay.i18n.stringsFor
import cz.sferaplay.model.EmbyItem
import cz.sferaplay.model.OnScreenKeyboardMode
import cz.sferaplay.model.PlatformKind
import cz.sferaplay.model.ScreensaverTheme
import cz.sferaplay.model.ServerSession
import cz.sferaplay.state.AppRoute
import cz.sferaplay.state.DownloadToastKind
import cz.sferaplay.state.SferaAppViewModel
import cz.sferaplay.state.LibraryFilterPreset
import cz.sferaplay.storage.DownloadStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

@Composable
fun SferaApp(
    viewModel: SferaAppViewModel,
    hasHardwareKeyboard: Boolean = (viewModel.platformKind == PlatformKind.DESKTOP),
    isKioskMode: Boolean = false,
    isDesktopFullscreen: Boolean = false,
    onSetDesktopFullscreen: ((Boolean) -> Unit)? = null,
    videoSurface: @Composable (Modifier) -> Unit,
    onFocusEnvironment: (FocusManager, InputModeManager) -> Unit = { _, _ -> },
    onRegisterDirectionalHandler: ((FocusDirection) -> Boolean) -> Unit = {},
    platformSleepPermissionEnabled: Boolean? = null,
    onDisplaySleepChanged: ((Boolean) -> Unit)? = null,
    onTriggerPlatformSleep: (() -> Boolean)? = null,
    onOpenPlatformSleepSettings: (() -> Unit)? = null
) {
    setSingletonImageLoaderFactory { context ->
        val imageHttpClient = HttpClient().apply {
            plugin(HttpSend).intercept { request ->
                val remoteHeaders = RemoteAuthHeaderStore.headersForUrl(request.url.buildString())
                remoteHeaders.forEach { (k, v) -> request.header(k, v) }
                execute(request)
            }
        }
        ImageLoader.Builder(context)
            .components {
                add(KtorNetworkFetcherFactory(httpClient = { imageHttpClient }))
            }
            .build()
    }

    val uiState by viewModel.uiState.collectAsState()
    val playerState by viewModel.playerState.collectAsState()
    val detectedCaps by viewModel.detectedAudioCapabilities.collectAsState()
    val systemState by viewModel.systemControls.state.collectAsState()
    val focusManager = LocalFocusManager.current
    val inputModeManager = LocalInputModeManager.current
    val homeNavFocusRequester = remember { FocusRequester() }
    val firstTileFocusRequester = remember { FocusRequester() }

    var anyChildHasFocus by remember { mutableStateOf(false) }
    var isSidebarFocused by remember { mutableStateOf(false) }
    var isRestoringFromOverlay by remember { mutableStateOf(false) }
    var savedSidebarFocusedBeforeOverlay by remember { mutableStateOf(false) }
    var savedRouteBeforeOverlay by remember { mutableStateOf<AppRoute?>(null) }
    var savedSidebarPreviewBeforeOverlay by remember { mutableStateOf<SidebarPreviewTarget?>(null) }
    var screenRecoverFocus by remember { mutableStateOf<(() -> Boolean)?>(null) }
    var fileManagerTopBarActions by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    var lastSidebarItemFocus by remember { mutableStateOf(homeNavFocusRequester) }
    var previousRoute by remember { mutableStateOf<AppRoute?>(null) }
    var pendingSidebarPreviewTarget by remember { mutableStateOf<SidebarPreviewTarget>(SidebarPreviewTarget.Home) }
    var sidebarPreviewTarget by remember { mutableStateOf<SidebarPreviewTarget>(SidebarPreviewTarget.Home) }
    var pendingHomeFocusRestoreKey by remember { mutableStateOf<String?>(null) }

    fun homePreviewFocusKey(target: SidebarPreviewTarget): String = when (target) {
        is SidebarPreviewTarget.Library -> "preview-lib|${target.libraryId}"
        SidebarPreviewTarget.Favorites -> "preview-fav"
        else -> "home"
    }

    fun focusActiveSidebar(): Boolean {
        return runCatching { lastSidebarItemFocus.requestFocus() }.getOrDefault(false) ||
            runCatching { homeNavFocusRequester.requestFocus() }.getOrDefault(false)
    }

    fun recoverCurrentFocus(): Boolean {
        if (screenRecoverFocus?.invoke() == true) return true
        if (focusManager.moveFocus(FocusDirection.Enter)) return true
        if (focusManager.moveFocus(FocusDirection.Next)) return true
        return focusActiveSidebar()
    }

    val handleDirectionalArrow: (FocusDirection) -> Boolean = { direction ->
        inputModeManager.requestInputMode(InputMode.Keyboard)
        if (!anyChildHasFocus) {
            recoverCurrentFocus()
        } else {
            focusManager.moveFocus(direction)
        }
    }

    LaunchedEffect(focusManager, inputModeManager) {
        onFocusEnvironment(focusManager, inputModeManager)
        onRegisterDirectionalHandler(handleDirectionalArrow)
    }

    val selectedLanguage = AppLanguage.fromCode(uiState.playbackSettings.appLanguage)
    val resolvedLanguage = selectedLanguage.resolve()
    val appStrings = remember(resolvedLanguage) { stringsFor(resolvedLanguage) }
    AppStringsRegistry.update(selectedLanguage)

    var clockText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }
    LaunchedEffect(resolvedLanguage) {
        val dayNames = appStrings.common.weekdayNames
        while (true) {
            val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
            val hh = now.hour.toString()
            val mm = now.minute.toString().padStart(2, '0')
            clockText = "$hh:$mm"
            val dayName = dayNames.getOrNull(now.dayOfWeek.ordinal).orEmpty()
            dateText = "$dayName ${now.day}. ${now.month.number}. ${now.year}"
            delay(15.seconds)
        }
    }

    LaunchedEffect(
        uiState.playbackSettings.weatherEnabled,
        uiState.playbackSettings.topBarShowWeather,
        uiState.playbackSettings.screensaverShowWeather,
        uiState.playbackSettings.playerShowWeather,
        uiState.playbackSettings.weatherCity,
        uiState.playbackSettings.weatherLatitude,
        uiState.playbackSettings.weatherLongitude
    ) {
        val anyWeatherActive =
            uiState.playbackSettings.weatherEnabled ||
                uiState.playbackSettings.topBarShowWeather ||
                uiState.playbackSettings.screensaverShowWeather ||
                uiState.playbackSettings.playerShowWeather
        if (!anyWeatherActive) return@LaunchedEffect
        while (true) {
            viewModel.refreshWeather(force = false)
            delay(cz.sferaplay.weather.WeatherClient.REFRESH_INTERVAL_MS)
        }
    }

    // Idle screensaver & display sleep state (never sets keepScreenOn / wake lock / DPMS inhibit)
    var lastInteractionMs by remember { mutableStateOf(Clock.System.now().toEpochMilliseconds()) }
    var isScreensaverActive by remember { mutableStateOf(false) }
    var isDisplayAsleep by remember { mutableStateOf(false) }
    var showPowerMenuDialog by remember { mutableStateOf(false) }
    var activeAppContextMenu by remember { mutableStateOf<cz.sferaplay.system.InstalledTvApp?>(null) }
    var showPreLoginSystemControls by remember { mutableStateOf(false) }
    var preLoginSystemStartOnWifi by remember { mutableStateOf(true) }
    var preLoginHealthLoaded by remember { mutableStateOf(false) }
    var pendingSettingsCategory by remember { mutableStateOf(SettingsCategory.PLAYBACK) }
    var consumeNextKeyUp by remember { mutableStateOf(false) }
    val recordUserInteraction = {
        lastInteractionMs = Clock.System.now().toEpochMilliseconds()
    }
    val dismissScreensaver = {
        isScreensaverActive = false
        lastInteractionMs = Clock.System.now().toEpochMilliseconds()
    }
    val wakeFromDisplaySleep = {
        if (isDisplayAsleep) {
            isDisplayAsleep = false
            onDisplaySleepChanged?.invoke(false)
            if (viewModel.systemControls.isSupported) {
                viewModel.systemControls.wakeDisplay()
            }
        }
        isScreensaverActive = false
        lastInteractionMs = Clock.System.now().toEpochMilliseconds()
    }
    LaunchedEffect(uiState.session?.userId, viewModel.systemControls.isSupported) {
        if (!viewModel.systemControls.isSupported) return@LaunchedEffect
        if (uiState.session == null) {
            while (uiState.session == null) {
                viewModel.systemControls.refreshHealth()
                preLoginHealthLoaded = true
                delay(15.seconds)
            }
            return@LaunchedEffect
        }
        showPreLoginSystemControls = false
        while (true) {
            viewModel.systemControls.refreshHealth()
            delay(60.seconds)
        }
    }
    LaunchedEffect(playerState.isActive, uiState.session?.userId) {
        if (playerState.isActive || uiState.session == null) {
            isScreensaverActive = false
            if (isDisplayAsleep) {
                isDisplayAsleep = false
                onDisplaySleepChanged?.invoke(false)
                if (viewModel.systemControls.isSupported) {
                    viewModel.systemControls.wakeDisplay()
                }
            }
        }
        lastInteractionMs = Clock.System.now().toEpochMilliseconds()
    }
    LaunchedEffect(
        uiState.session?.userId,
        playerState.isActive,
        uiState.playbackSettings.screensaverEnabled,
        uiState.playbackSettings.screensaverTimeoutMinutes,
        isScreensaverActive,
        isDisplayAsleep
    ) {
        val enabled = uiState.playbackSettings.screensaverEnabled
        val timeoutMin = uiState.playbackSettings.screensaverTimeoutMinutes
        if (!enabled || timeoutMin <= 0 || playerState.isActive || uiState.session == null || isScreensaverActive || isDisplayAsleep) {
            return@LaunchedEffect
        }
        val timeoutMs = timeoutMin * 60_000L
        while (!isScreensaverActive && !isDisplayAsleep) {
            val elapsed = Clock.System.now().toEpochMilliseconds() - lastInteractionMs
            val remaining = timeoutMs - elapsed
            if (remaining <= 0L) {
                isScreensaverActive = true
                break
            }
            delay(minOf(remaining, 1_000L))
        }
    }
    LaunchedEffect(
        uiState.session?.userId,
        playerState.isActive,
        uiState.playbackSettings.displaySleepTimeoutMinutes,
        uiState.playbackSettings.displaySleepStandbyTv,
        isDisplayAsleep
    ) {
        val timeoutMin = uiState.playbackSettings.displaySleepTimeoutMinutes
        if (timeoutMin <= 0 || playerState.isActive || uiState.session == null || isDisplayAsleep) {
            return@LaunchedEffect
        }
        val timeoutMs = timeoutMin * 60_000L
        while (!isDisplayAsleep) {
            val elapsed = Clock.System.now().toEpochMilliseconds() - lastInteractionMs
            val remaining = timeoutMs - elapsed
            if (remaining <= 0L) {
                isScreensaverActive = false
                isDisplayAsleep = true
                onDisplaySleepChanged?.invoke(true)
                if (viewModel.systemControls.isSupported) {
                    viewModel.systemControls.enterSleepMode(
                        standbyTv = uiState.playbackSettings.displaySleepStandbyTv
                    )
                } else {
                    onTriggerPlatformSleep?.invoke()
                }
                break
            }
            delay(minOf(remaining, 2_000L))
        }
    }

    val screensaverCandidates = remember(
        uiState.homeSections,
        uiState.previewSectionsByLibraryId,
        uiState.allLibraryItems,
        uiState.favoriteItems
    ) {
        buildList {
            uiState.homeSections.forEach { addAll(it.items) }
            uiState.previewSectionsByLibraryId.values.forEach { sections ->
                sections.forEach { addAll(it.items) }
            }
            addAll(uiState.favoriteItems)
            addAll(uiState.allLibraryItems.take(80))
        }
    }

    val hasAnyModal = uiState.aiAssistantState.isOpen ||
        uiState.pendingStreamSelectionItem != null ||
        uiState.pendingResumeSelection != null ||
        uiState.contextMenuItem != null ||
        activeAppContextMenu != null ||
        uiState.infoModalItem != null ||
        uiState.pendingPinPromptTitle != null ||
        uiState.stillWatchingPrompt != null

    val isOverlayActive = hasAnyModal || playerState.isActive
    var wasOverlayActive by remember { mutableStateOf(false) }
    val suppressSidebarFocusLeak = isOverlayActive || wasOverlayActive || isRestoringFromOverlay
    LaunchedEffect(uiState.session?.userId, uiState.currentRoute, hasAnyModal, playerState.isActive) {
        val overlayActive = hasAnyModal || playerState.isActive
        if (overlayActive && !wasOverlayActive) {
            savedSidebarFocusedBeforeOverlay = isSidebarFocused
            savedRouteBeforeOverlay = uiState.currentRoute
            savedSidebarPreviewBeforeOverlay = pendingSidebarPreviewTarget
        }
        if (uiState.session != null && !overlayActive) {
            if (wasOverlayActive) {
                isRestoringFromOverlay = true
                try {
                    val sameRoute = savedRouteBeforeOverlay == uiState.currentRoute
                    if (sameRoute && uiState.currentRoute is AppRoute.Home) {
                        savedSidebarPreviewBeforeOverlay?.let {
                            pendingSidebarPreviewTarget = it
                            sidebarPreviewTarget = it
                        }
                    }
                    withFrameNanos { }
                    if (sameRoute && savedSidebarFocusedBeforeOverlay) {
                        focusActiveSidebar()
                    } else {
                        recoverCurrentFocus()
                    }
                    withFrameNanos { }
                } finally {
                    isRestoringFromOverlay = false
                }
            } else {
                delay(80)
                if (!anyChildHasFocus) {
                    recoverCurrentFocus()
                }
            }
        }
        wasOverlayActive = overlayActive
    }

    LaunchedEffect(uiState.currentRoute) {
        val prevRoute = previousRoute
        previousRoute = uiState.currentRoute
        if (uiState.currentRoute is AppRoute.Home) {
            val kept = when (pendingSidebarPreviewTarget) {
                is SidebarPreviewTarget.Library,
                SidebarPreviewTarget.Favorites,
                SidebarPreviewTarget.Apps -> pendingSidebarPreviewTarget
                else -> SidebarPreviewTarget.Home
            }
            pendingSidebarPreviewTarget = kept
            sidebarPreviewTarget = kept
            val returningFromMediaFlow = prevRoute is AppRoute.Seasons ||
                prevRoute is AppRoute.Episodes ||
                prevRoute is AppRoute.Detail ||
                prevRoute is AppRoute.Library ||
                prevRoute is AppRoute.Favorites
            val previewKey = homePreviewFocusKey(kept)
            val hasSavedHomeFocus = returningFromMediaFlow &&
                viewModel.getRememberedHomeFocus(previewKey) != null
            if (hasSavedHomeFocus) {
                pendingHomeFocusRestoreKey = previewKey
                if (kept == SidebarPreviewTarget.Home) {
                    lastSidebarItemFocus = homeNavFocusRequester
                }
            } else if (prevRoute != null && prevRoute !is AppRoute.Home && kept == SidebarPreviewTarget.Home) {
                pendingHomeFocusRestoreKey = null
                lastSidebarItemFocus = homeNavFocusRequester
                withFrameNanos { }
                if (isSidebarFocused || !anyChildHasFocus) {
                    runCatching { homeNavFocusRequester.requestFocus() }
                }
                // Guard against a stray focus-restore frame leaving preview out of sync with Home
                pendingSidebarPreviewTarget = SidebarPreviewTarget.Home
                sidebarPreviewTarget = SidebarPreviewTarget.Home
            } else {
                pendingHomeFocusRestoreKey = null
            }
        } else {
            pendingHomeFocusRestoreKey = null
        }
    }

    LaunchedEffect(uiState.currentRoute, pendingSidebarPreviewTarget) {
        if (uiState.currentRoute !is AppRoute.Home) return@LaunchedEffect
        val target = pendingSidebarPreviewTarget
        if (target != sidebarPreviewTarget) {
            delay(240)
            sidebarPreviewTarget = target
        } else {
            delay(100)
        }
        when (target) {
            is SidebarPreviewTarget.Library -> {
                viewModel.loadLibraryPreview(target.libraryId, target.title, target.collectionType)
                val firstPreviewItem = uiState.previewSectionsByLibraryId[target.libraryId]
                    ?.firstOrNull()?.items?.firstOrNull()
                if (firstPreviewItem != null) {
                    viewModel.onItemFocused(firstPreviewItem)
                }
            }
            SidebarPreviewTarget.Favorites -> {
                viewModel.loadFavoritesPreview()
                cz.sferaplay.system.TvAppsLauncher.refreshApps()
                val firstFavItem = uiState.previewSectionsByLibraryId[SferaAppViewModel.FAVORITES_PREVIEW_ID]
                    ?.firstOrNull()?.items?.firstOrNull()
                if (firstFavItem != null) {
                    viewModel.onItemFocused(firstFavItem)
                }
            }
            SidebarPreviewTarget.Home -> {
                uiState.homeSections.firstOrNull()?.items?.firstOrNull()?.let(viewModel::onItemFocused)
            }
            SidebarPreviewTarget.Apps -> {
                cz.sferaplay.system.TvAppsLauncher.refreshStatus()
                cz.sferaplay.system.TvAppsLauncher.refreshApps()
            }
            else -> Unit
        }
    }

    val onScreenKeyboardMode = OnScreenKeyboardMode.fromSettings(uiState.playbackSettings)
    val isTvLike = (viewModel.platformKind == PlatformKind.ANDROID_TV) ||
        isKioskMode ||
        onScreenKeyboardMode == OnScreenKeyboardMode.ALWAYS
    val effectiveHasHardwareKeyboard = when (onScreenKeyboardMode) {
        OnScreenKeyboardMode.AUTO -> hasHardwareKeyboard
        OnScreenKeyboardMode.ALWAYS -> false
        OnScreenKeyboardMode.NEVER -> true
    }
    val keyboardHostState = remember(isTvLike, effectiveHasHardwareKeyboard) {
        CustomKeyboardHostState(
            isTv = isTvLike,
            hasHardwareKeyboard = effectiveHasHardwareKeyboard
        )
    }
    androidx.compose.runtime.DisposableEffect(viewModel) {
        viewModel.onGoHomeUiReset = {
            showPreLoginSystemControls = false
            showPowerMenuDialog = false
            activeAppContextMenu = null
            pendingSidebarPreviewTarget = SidebarPreviewTarget.Home
            sidebarPreviewTarget = SidebarPreviewTarget.Home
            lastSidebarItemFocus = homeNavFocusRequester
            runCatching { homeNavFocusRequester.requestFocus() }
        }
        viewModel.onOpenSettingsCategory = { hint ->
            pendingSettingsCategory = when (hint.lowercase()) {
                "audio" -> SettingsCategory.AUDIO
                "subtitles" -> SettingsCategory.SUBTITLES
                "display" -> SettingsCategory.DISPLAY
                "screensaver" -> SettingsCategory.SCREENSAVER
                "weather" -> SettingsCategory.WEATHER
                "launcher" -> SettingsCategory.LAUNCHER
                "remote" -> SettingsCategory.REMOTE
                "ai_voice" -> SettingsCategory.AI_VOICE
                "server" -> SettingsCategory.SERVER
                "offline" -> SettingsCategory.OFFLINE
                "security" -> SettingsCategory.SECURITY
                "system" -> SettingsCategory.SYSTEM
                else -> SettingsCategory.PLAYBACK
            }
        }
        onDispose {
            viewModel.onGoHomeUiReset = null
            viewModel.onOpenSettingsCategory = null
        }
    }
    androidx.compose.runtime.DisposableEffect(keyboardHostState) {
        viewModel.customKeyboardBackIntercept = {
            if (keyboardHostState.isOpen) {
                keyboardHostState.close(restoreFocus = true)
                true
            } else {
                false
            }
        }
        onDispose {
            viewModel.customKeyboardBackIntercept = null
        }
    }
    androidx.compose.runtime.DisposableEffect(isScreensaverActive, isDisplayAsleep) {
        viewModel.screensaverBackIntercept = if (isDisplayAsleep) {
            {
                wakeFromDisplaySleep()
                true
            }
        } else if (isScreensaverActive) {
            {
                dismissScreensaver()
                true
            }
        } else {
            null
        }
        onDispose {
            viewModel.screensaverBackIntercept = null
        }
    }

    CompositionLocalProvider(
        LocalIsTv provides isTvLike,
        LocalIsDesktop provides (viewModel.platformKind == PlatformKind.DESKTOP),
        LocalAppStrings provides appStrings,
        LocalAppLanguage provides selectedLanguage
    ) {
    EstuaryTheme {
        CustomKeyboardHost(hostState = keyboardHostState) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onFocusChanged { anyChildHasFocus = it.hasFocus || it.isFocused }
                .pointerInput(isScreensaverActive, isDisplayAsleep) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Press ||
                                event.type == PointerEventType.Scroll ||
                                event.type == PointerEventType.Move
                            ) {
                                if (isDisplayAsleep) {
                                    if (event.type == PointerEventType.Press || event.type == PointerEventType.Scroll) {
                                        wakeFromDisplaySleep()
                                    }
                                } else if (!isScreensaverActive) {
                                    recordUserInteraction()
                                } else if (event.type == PointerEventType.Press || event.type == PointerEventType.Scroll) {
                                    dismissScreensaver()
                                }
                            }
                        }
                    }
                }
                .onPreviewKeyEvent { keyEvent ->
                    if (isDisplayAsleep) {
                        if (keyEvent.type == KeyEventType.KeyDown) {
                            consumeNextKeyUp = true
                            wakeFromDisplaySleep()
                            return@onPreviewKeyEvent true
                        }
                        return@onPreviewKeyEvent true
                    }
                    if (isScreensaverActive) {
                        if (keyEvent.type == KeyEventType.KeyDown) {
                            consumeNextKeyUp = true
                            dismissScreensaver()
                            return@onPreviewKeyEvent true
                        }
                        if (keyEvent.type == KeyEventType.KeyUp) {
                            return@onPreviewKeyEvent true
                        }
                        return@onPreviewKeyEvent true
                    }
                    if (consumeNextKeyUp && keyEvent.type == KeyEventType.KeyUp) {
                        consumeNextKeyUp = false
                        return@onPreviewKeyEvent true
                    }
                    if (keyEvent.type == KeyEventType.KeyDown) {
                        recordUserInteraction()
                    }
                    if (keyEvent.type == KeyEventType.KeyDown &&
                        keyEvent.key in setOf(
                            Key.DirectionUp,
                            Key.DirectionDown,
                            Key.DirectionLeft,
                            Key.DirectionRight,
                            Key.DirectionCenter,
                            Key.Enter,
                            Key.Tab
                        )
                    ) {
                        inputModeManager.requestInputMode(InputMode.Keyboard)
                    }
                    false
                }
                .onKeyEvent { keyEvent ->
                    if (keyEvent.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (keyEvent.key) {
                        Key.DirectionUp -> handleDirectionalArrow(FocusDirection.Up)
                        Key.DirectionDown -> handleDirectionalArrow(FocusDirection.Down)
                        Key.DirectionLeft -> handleDirectionalArrow(FocusDirection.Left)
                        Key.DirectionRight -> handleDirectionalArrow(FocusDirection.Right)
                        Key.SystemHome,
                        Key.Tv,
                        Key.Guide -> {
                            viewModel.goHomeFromLauncher()
                            true
                        }
                        Key.F2, Key.Search, Key.VoiceAssist, Key.Assist -> {
                            if (uiState.session != null) {
                                if (uiState.voiceSearchSupported) {
                                    viewModel.startVoiceSearch()
                                } else {
                                    viewModel.navigateTo(AppRoute.Search)
                                }
                                true
                            } else {
                                false
                            }
                        }
                        Key.Menu, Key.Settings, Key.Button13 -> {
                            if (uiState.session != null && !playerState.isActive) {
                                if (uiState.currentRoute is AppRoute.Settings) {
                                    viewModel.navigateBack()
                                } else {
                                    viewModel.navigateTo(AppRoute.Settings)
                                }
                                true
                            } else {
                                false
                            }
                        }
                        Key.Info -> {
                            if (uiState.session != null && !playerState.isActive) {
                                if (uiState.infoModalItem != null) {
                                    viewModel.dismissDetailedInfo()
                                    true
                                } else {
                                    val target = if (uiState.currentRoute is AppRoute.Detail) {
                                        uiState.detailItem ?: uiState.focusedItem
                                    } else {
                                        uiState.focusedItem
                                    }
                                    if (target != null) {
                                        viewModel.openDetailedInfo(target)
                                        true
                                    } else {
                                        false
                                    }
                                }
                            } else {
                                false
                            }
                        }
                        Key.MediaPlayPause, Key.MediaPlay -> {
                            if (uiState.session != null && !playerState.isActive) {
                                val target = uiState.infoModalItem ?: if (uiState.currentRoute is AppRoute.Detail) {
                                    uiState.detailItem ?: uiState.focusedItem
                                } else {
                                    uiState.focusedItem
                                }
                                if (target != null) {
                                    val isContainer = target.type.equals("Series", true) ||
                                        target.type.equals("Season", true) ||
                                        target.type.equals("BoxSet", true) ||
                                        target.type.equals("Playlist", true) ||
                                        (target.isFolder && target.type.equals("Folder", true))
                                    if (isContainer) {
                                        viewModel.openMediaItem(target)
                                    } else {
                                        viewModel.playItem(target, resumeFromSaved = true)
                                    }
                                    true
                                } else {
                                    false
                                }
                            } else {
                                false
                            }
                        }
                        Key.Bookmark -> {
                            if (uiState.session != null && !playerState.isActive) {
                                val target = uiState.infoModalItem ?: if (uiState.currentRoute is AppRoute.Detail) {
                                    uiState.detailItem ?: uiState.focusedItem
                                } else {
                                    uiState.focusedItem
                                }
                                if (target != null) {
                                    viewModel.toggleFavorite(target)
                                } else {
                                    viewModel.navigateTo(AppRoute.Favorites)
                                }
                                true
                            } else {
                                false
                            }
                        }
                        Key.ProgramRed -> {
                            if (uiState.session != null && !playerState.isActive) {
                                if (uiState.currentRoute is AppRoute.Search && uiState.voiceSearchSupported) {
                                    viewModel.startVoiceSearch()
                                } else {
                                    viewModel.navigateTo(AppRoute.Search)
                                }
                                true
                            } else {
                                false
                            }
                        }
                        Key.ProgramGreen -> {
                            if (uiState.session != null && !playerState.isActive) {
                                if (uiState.currentRoute is AppRoute.Favorites) {
                                    viewModel.navigateBack()
                                } else {
                                    viewModel.navigateTo(AppRoute.Favorites)
                                }
                                true
                            } else {
                                false
                            }
                        }
                        Key.ProgramYellow -> {
                            if (uiState.session != null && !playerState.isActive) {
                                if (uiState.aiAssistantState.isOpen) {
                                    viewModel.dismissAiAssistantDialog()
                                } else {
                                    viewModel.openAiAssistantDialog()
                                }
                                true
                            } else {
                                false
                            }
                        }
                        Key.ProgramBlue, Key.AllApps -> {
                            if (uiState.session != null && !playerState.isActive) {
                                val dest = if (cz.sferaplay.system.TvAppsLauncher.state.value.isSupported) {
                                    AppRoute.Apps
                                } else {
                                    AppRoute.FileManager
                                }
                                if (uiState.currentRoute == dest) {
                                    viewModel.navigateBack()
                                } else {
                                    viewModel.navigateTo(dest)
                                }
                                true
                            } else {
                                false
                            }
                        }
                        Key.Button4 -> {
                            if (uiState.session != null && !playerState.isActive) {
                                if (uiState.currentRoute is AppRoute.YouTube) {
                                    viewModel.navigateBack()
                                } else {
                                    viewModel.navigateTo(AppRoute.YouTube)
                                }
                                true
                            } else {
                                false
                            }
                        }
                        Key.Notification, Key.TvTeletext -> {
                            if (uiState.session != null && !playerState.isActive) {
                                if (uiState.currentRoute is AppRoute.Weather) {
                                    viewModel.navigateBack()
                                } else {
                                    viewModel.navigateTo(AppRoute.Weather)
                                }
                                true
                            } else {
                                false
                            }
                        }
                        Key.ChannelUp, Key.PageUp -> {
                            if (!playerState.isActive && !keyboardHostState.isOpen) {
                                var moved = false
                                repeat(3) {
                                    if (handleDirectionalArrow(FocusDirection.Up)) moved = true
                                }
                                moved
                            } else {
                                false
                            }
                        }
                        Key.ChannelDown, Key.PageDown -> {
                            if (!playerState.isActive && !keyboardHostState.isOpen) {
                                var moved = false
                                repeat(3) {
                                    if (handleDirectionalArrow(FocusDirection.Down)) moved = true
                                }
                                moved
                            } else {
                                false
                            }
                        }
                        Key.Backspace -> {
                            if (viewModel.navigateBack()) true
                            else if (uiState.session == null && showPreLoginSystemControls) {
                                showPreLoginSystemControls = false
                                viewModel.discoverServers()
                                true
                            } else false
                        }
                        Key.Escape -> {
                            if (uiState.session == null && showPreLoginSystemControls) {
                                showPreLoginSystemControls = false
                                viewModel.discoverServers()
                                true
                            } else if (uiState.session != null) {
                                viewModel.navigateBack()
                            } else {
                                false
                            }
                        }
                        else -> false
                    }
                }
        ) {
            if (uiState.isBootstrapping) {
                Box(
                    modifier = Modifier.fillMaxSize().background(EstuaryColors.Background),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = EstuaryColors.AccentBright)
                }
                return@Box
            }

            val session = uiState.session
            if ((session == null || uiState.showAddServerModal) && !playerState.isActive) {
                if (showPreLoginSystemControls && viewModel.systemControls.isSupported) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(EstuaryColors.Background)
                            .systemBarsPadding()
                            .displayCutoutPadding()
                    ) {
                        SystemControlsScreen(
                            state = systemState,
                            controller = viewModel.systemControls,
                            startOnWifi = preLoginSystemStartOnWifi,
                            onBack = {
                                showPreLoginSystemControls = false
                                viewModel.systemControls.refreshHealth()
                                viewModel.discoverServers()
                            },
                            onRegisterRecoverFocus = { screenRecoverFocus = it }
                        )
                    }
                    return@Box
                }
                LoginScreen(
                    isLoggingIn = uiState.isLoggingIn,
                    loginError = uiState.loginError,
                    serverTestInfo = uiState.serverTestInfo,
                    discoveredServers = uiState.discoveredServers,
                    isDiscoveringServers = uiState.isDiscoveringServers,
                    publicUsers = uiState.publicUsers,
                    isLoadingPublicUsers = uiState.isLoadingPublicUsers,
                    hasLoadedPublicUsers = uiState.hasLoadedPublicUsers,
                    savedSessions = uiState.savedSessions,
                    userImageUrlProvider = viewModel.apiClient::userImageUrl,
                    onDiscoverServers = viewModel::discoverServers,
                    onLoadPublicUsers = { localUrl, remoteUrl, headerName, token ->
                        viewModel.loadPublicUsers(
                            serverUrl = localUrl,
                            silentIfError = false,
                            remoteServerUrl = remoteUrl,
                            remoteAuthHeaderName = headerName,
                            remoteAuthToken = token
                        )
                    },
                    onSwitchSession = viewModel::switchSession,
                    onRemoveSavedSession = viewModel::removeSavedSession,
                    onTestServer = { localUrl, remoteUrl, headerName, token ->
                        viewModel.testServer(
                            url = localUrl,
                            remoteServerUrl = remoteUrl,
                            remoteAuthHeaderName = headerName,
                            remoteAuthToken = token
                        )
                    },
                    onLogin = { localUrl, user, pass, remoteUrl, headerName, token ->
                        viewModel.login(
                            serverUrl = localUrl,
                            username = user,
                            password = pass,
                            remoteServerUrl = remoteUrl,
                            remoteAuthHeaderName = headerName,
                            remoteAuthToken = token
                        )
                    },
                    onApplyImportedAiConfig = viewModel::applyImportedAiConfig,
                    onCancel = if (session != null && uiState.showAddServerModal) viewModel::dismissAddServerDialog else null,
                    isSystemControlsSupported = viewModel.systemControls.isSupported,
                    systemIpAddresses = systemState.health.ipAddresses,
                    systemHealthLoaded = preLoginHealthLoaded,
                    onOpenWifiSettings = {
                        preLoginSystemStartOnWifi = true
                        showPreLoginSystemControls = true
                        viewModel.systemControls.refreshHealth()
                        viewModel.systemControls.refreshWifi(rescan = true)
                    },
                    onOpenSystemControls = {
                        preLoginSystemStartOnWifi = true
                        showPreLoginSystemControls = true
                        viewModel.systemControls.refreshAll()
                        viewModel.systemControls.refreshWifi(rescan = true)
                    },
                    onSelectLanguage = { lang ->
                        viewModel.updatePlaybackSettings(
                            uiState.playbackSettings.copy(appLanguage = lang.code)
                        )
                    },
                    onRegisterRecoverFocus = { screenRecoverFocus = it }
                )
                return@Box
            }

            if (session != null) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(EstuaryColors.Background)
                        .focusProperties { onEnter = { if (playerState.isActive || hasAnyModal) cancelFocusChange() } }
                        .focusGroup()
                ) {
                val isLandscape = maxWidth > maxHeight
                val useBottomNav = !isLandscape && maxWidth < 600.dp
                val isCompactWidth = useBottomNav || maxWidth < 720.dp
                val sidebarWidth = if (maxWidth < 860.dp || maxHeight < 500.dp) 196.dp else 248.dp

                // Dynamic Kodi Estuary Fanart backdrop (debounced and isolated so scrolling never recomposes root)
                EstuaryBackdrop(
                    session = session,
                    apiClient = viewModel.apiClient,
                    focusedItemFlow = viewModel.backdropItem,
                    fallbackItem = uiState.focusedItem
                )

                // Kodi Estuary signature deep cyan-blue translucent veil over fanart
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    EstuaryColors.BackdropTintTop,
                                    EstuaryColors.BackdropTintMid,
                                    EstuaryColors.BackdropTintBottom
                                )
                            )
                        )
                )

                val route = uiState.currentRoute
                val isFullScreenMediaList = route is AppRoute.Library ||
                    route is AppRoute.Favorites ||
                    route is AppRoute.Seasons ||
                    route is AppRoute.Episodes ||
                    route is AppRoute.Settings

                if (isFullScreenMediaList) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        when (route) {
                            is AppRoute.Library -> {
                                val isCurrentLibrary = uiState.activeLibraryId == route.libraryId
                                val routeKey = "library|${route.libraryId}"
                                KodiMediaListScreen(
                                    headerPath = "${route.title} / ${session.serverName}",
                                    session = session,
                                    apiClient = viewModel.apiClient,
                                    items = if (isCurrentLibrary) uiState.libraryItems else emptyList(),
                                    allItemsForFilterCounts = if (isCurrentLibrary) uiState.allLibraryItems else emptyList(),
                                    totalCount = if (isCurrentLibrary) uiState.libraryTotalCount else 0,
                                    currentSortBy = uiState.librarySortBy,
                                    onlyFavorites = uiState.libraryOnlyFavorites,
                                    onlyUnwatched = uiState.libraryOnlyUnwatched,
                                    onlyInProgress = uiState.libraryOnlyInProgress,
                                    selectedGenre = uiState.librarySelectedGenre,
                                    selectedYearBucket = uiState.librarySelectedYearBucket,
                                    selectedMinRating = uiState.librarySelectedMinRating,
                                    initialFilterPreset = route.initialFilterPreset,
                                    textFilter = uiState.libraryTextFilter,
                                    isLoading = !isCurrentLibrary || uiState.isLibraryLoading,
                                    isSyncing = uiState.isLibrarySyncing,
                                    isEpisodeMode = false,
                                    showSortAndFilterInOptions = true,
                                    clockText = clockText,
                                    dateText = dateText,
                                    weatherData = uiState.weatherData,
                                    useFahrenheit = uiState.playbackSettings.weatherUseFahrenheit,
                                    showTopBarClock = uiState.playbackSettings.topBarShowClock,
                                    showTopBarDate = uiState.playbackSettings.topBarShowDate,
                                    showTopBarWeather = uiState.playbackSettings.topBarShowWeather,
                                    onWeatherClick = { viewModel.navigateTo(AppRoute.Weather) },
                                    voiceSearchSupported = uiState.voiceSearchSupported,
                                    onChangeSort = { sort -> viewModel.updateLibraryFilters(sortBy = sort) },
                                    onToggleFavorites = {
                                        viewModel.updateLibraryFilters(onlyFavorites = !uiState.libraryOnlyFavorites)
                                    },
                                    onToggleUnwatched = {
                                        viewModel.updateLibraryFilters(onlyUnwatched = !uiState.libraryOnlyUnwatched)
                                    },
                                    onToggleInProgress = {
                                        viewModel.updateLibraryFilters(onlyInProgress = !uiState.libraryOnlyInProgress)
                                    },
                                    onSelectGenre = { genre -> viewModel.updateLibraryFilters(selectedGenre = genre) },
                                    onSelectYearBucket = { bucket -> viewModel.updateLibraryFilters(selectedYearBucket = bucket) },
                                    onSelectMinRating = { min -> viewModel.updateLibraryFilters(selectedMinRating = min) },
                                    onResetAllFilters = viewModel::resetLibraryFilters,
                                    onTextFilterChange = { txt -> viewModel.updateLibraryFilters(textFilter = txt) },
                                    onRefreshFromServer = {
                                        viewModel.loadLibrary(route.libraryId, route.collectionType, forceRefresh = true)
                                    },
                                    onVoiceSearch = viewModel::startVoiceSearch,
                                    onOpenSearch = { viewModel.navigateTo(AppRoute.Search) },
                                    onGoHome = { viewModel.navigateTo(AppRoute.Home, addToBackStack = false) },
                                    onBack = { viewModel.navigateBack() },
                                    onItemClick = { item ->
                                        viewModel.rememberSelectedItem(routeKey, item.id)
                                        viewModel.openMediaItem(item)
                                    },
                                    onItemDetail = { item ->
                                        viewModel.rememberSelectedItem(routeKey, item.id)
                                        viewModel.openDetailedInfo(item)
                                    },
                                    onItemPlay = { item ->
                                        viewModel.rememberSelectedItem(routeKey, item.id)
                                        viewModel.openMediaItem(item)
                                    },
                                    onItemContextMenu = { item ->
                                        viewModel.rememberSelectedItem(routeKey, item.id)
                                        viewModel.openContextMenu(item)
                                    },
                                    onItemFocus = viewModel::onItemFocused,
                                    initialSelectedItemId = viewModel.getRememberedSelectedItemId(routeKey),
                                    onSelectedItemChanged = { id -> viewModel.rememberSelectedItem(routeKey, id) },
                                    onRegisterRecoverFocus = { screenRecoverFocus = it }
                                )
                            }

                            is AppRoute.Seasons -> {
                                val expectedKey = "seasons|${route.seriesId}"
                                val isCurrentSeries = uiState.activeSeriesKey == expectedKey
                                KodiMediaListScreen(
                                    headerPath = "${appStrings.nav.series} / ${route.seriesName}",
                                    session = session,
                                    apiClient = viewModel.apiClient,
                                    items = if (isCurrentSeries) uiState.seriesSeasons else emptyList(),
                                    totalCount = if (isCurrentSeries) uiState.seriesSeasons.size else 0,
                                    currentSortBy = "SortName",
                                    onlyFavorites = false,
                                    onlyUnwatched = false,
                                    textFilter = "",
                                    isLoading = !isCurrentSeries || uiState.isSeriesLoading,
                                    isSyncing = false,
                                    isEpisodeMode = false,
                                    showSortAndFilterInOptions = false,
                                    clockText = clockText,
                                    dateText = dateText,
                                    weatherData = uiState.weatherData,
                                    useFahrenheit = uiState.playbackSettings.weatherUseFahrenheit,
                                    showTopBarClock = uiState.playbackSettings.topBarShowClock,
                                    showTopBarDate = uiState.playbackSettings.topBarShowDate,
                                    showTopBarWeather = uiState.playbackSettings.topBarShowWeather,
                                    onWeatherClick = { viewModel.navigateTo(AppRoute.Weather) },
                                    voiceSearchSupported = uiState.voiceSearchSupported,
                                    onChangeSort = {},
                                    onToggleFavorites = {},
                                    onToggleUnwatched = {},
                                    onTextFilterChange = {},
                                    onRefreshFromServer = { viewModel.loadSeriesSeasons(route.seriesId) },
                                    onVoiceSearch = viewModel::startVoiceSearch,
                                    onOpenSearch = { viewModel.navigateTo(AppRoute.Search) },
                                    onGoHome = { viewModel.navigateTo(AppRoute.Home, addToBackStack = false) },
                                    onBack = { viewModel.navigateBack() },
                                    onItemClick = { season ->
                                        viewModel.rememberSelectedItem(expectedKey, season.id)
                                        viewModel.openMediaItem(season)
                                    },
                                    onItemDetail = { season ->
                                        viewModel.rememberSelectedItem(expectedKey, season.id)
                                        viewModel.openDetailedInfo(season)
                                    },
                                    onItemPlay = { season ->
                                        viewModel.rememberSelectedItem(expectedKey, season.id)
                                        viewModel.playItem(season, true)
                                    },
                                    onItemContextMenu = { season ->
                                        viewModel.rememberSelectedItem(expectedKey, season.id)
                                        viewModel.openContextMenu(season)
                                    },
                                    onItemFocus = viewModel::onItemFocused,
                                    initialSelectedItemId = viewModel.getRememberedSelectedItemId(expectedKey),
                                    onSelectedItemChanged = { id -> viewModel.rememberSelectedItem(expectedKey, id) },
                                    onRegisterRecoverFocus = { screenRecoverFocus = it }
                                )
                            }

                            is AppRoute.Episodes -> {
                                val expectedKey = "episodes|${route.seriesId}|${route.seasonId}"
                                val isCurrentEpisodes = uiState.activeSeriesKey == expectedKey
                                KodiMediaListScreen(
                                    headerPath = "${appStrings.nav.series} / ${route.seriesName} / ${route.seasonName}",
                                    session = session,
                                    apiClient = viewModel.apiClient,
                                    items = if (isCurrentEpisodes) uiState.seasonEpisodes else emptyList(),
                                    totalCount = if (isCurrentEpisodes) uiState.seasonEpisodes.size else 0,
                                    currentSortBy = "Episode",
                                    onlyFavorites = false,
                                    onlyUnwatched = false,
                                    textFilter = "",
                                    isLoading = !isCurrentEpisodes || uiState.isSeriesLoading,
                                    isSyncing = false,
                                    isEpisodeMode = true,
                                    showSortAndFilterInOptions = false,
                                    clockText = clockText,
                                    dateText = dateText,
                                    weatherData = uiState.weatherData,
                                    useFahrenheit = uiState.playbackSettings.weatherUseFahrenheit,
                                    showTopBarClock = uiState.playbackSettings.topBarShowClock,
                                    showTopBarDate = uiState.playbackSettings.topBarShowDate,
                                    showTopBarWeather = uiState.playbackSettings.topBarShowWeather,
                                    onWeatherClick = { viewModel.navigateTo(AppRoute.Weather) },
                                    voiceSearchSupported = uiState.voiceSearchSupported,
                                    onChangeSort = {},
                                    onToggleFavorites = {},
                                    onToggleUnwatched = {},
                                    onTextFilterChange = {},
                                    onRefreshFromServer = { viewModel.loadSeasonEpisodes(route.seriesId, route.seasonId) },
                                    onVoiceSearch = viewModel::startVoiceSearch,
                                    onOpenSearch = { viewModel.navigateTo(AppRoute.Search) },
                                    onGoHome = { viewModel.navigateTo(AppRoute.Home, addToBackStack = false) },
                                    onBack = { viewModel.navigateBack() },
                                    onItemClick = { ep ->
                                        viewModel.rememberSelectedItem(expectedKey, ep.id)
                                        viewModel.openMediaItem(ep)
                                    },
                                    onItemDetail = { ep ->
                                        viewModel.rememberSelectedItem(expectedKey, ep.id)
                                        viewModel.openDetailedInfo(ep)
                                    },
                                    onItemPlay = { ep ->
                                        viewModel.rememberSelectedItem(expectedKey, ep.id)
                                        viewModel.openMediaItem(ep)
                                    },
                                    onItemContextMenu = { ep ->
                                        viewModel.rememberSelectedItem(expectedKey, ep.id)
                                        viewModel.openContextMenu(ep)
                                    },
                                    onItemFocus = viewModel::onItemFocused,
                                    initialSelectedItemId = viewModel.getRememberedSelectedItemId(expectedKey),
                                    onSelectedItemChanged = { id -> viewModel.rememberSelectedItem(expectedKey, id) },
                                    onRegisterRecoverFocus = { screenRecoverFocus = it }
                                )
                            }

                            is AppRoute.Favorites -> {
                                val routeKey = "favorites"
                                KodiMediaListScreen(
                                    headerPath = "${appStrings.nav.favorites} / ${session.serverName}",
                                    session = session,
                                    apiClient = viewModel.apiClient,
                                    items = uiState.favoriteItems,
                                    allItemsForFilterCounts = uiState.allFavoriteItems,
                                    totalCount = uiState.favoriteItems.size,
                                    currentSortBy = uiState.librarySortBy,
                                    onlyFavorites = true,
                                    onlyUnwatched = uiState.libraryOnlyUnwatched,
                                    onlyInProgress = uiState.libraryOnlyInProgress,
                                    selectedGenre = uiState.librarySelectedGenre,
                                    selectedYearBucket = uiState.librarySelectedYearBucket,
                                    selectedMinRating = uiState.librarySelectedMinRating,
                                    textFilter = uiState.libraryTextFilter,
                                    isLoading = uiState.isFavoritesLoading,
                                    isSyncing = false,
                                    isEpisodeMode = false,
                                    showSortAndFilterInOptions = true,
                                    clockText = clockText,
                                    dateText = dateText,
                                    weatherData = uiState.weatherData,
                                    useFahrenheit = uiState.playbackSettings.weatherUseFahrenheit,
                                    showTopBarClock = uiState.playbackSettings.topBarShowClock,
                                    showTopBarDate = uiState.playbackSettings.topBarShowDate,
                                    showTopBarWeather = uiState.playbackSettings.topBarShowWeather,
                                    onWeatherClick = { viewModel.navigateTo(AppRoute.Weather) },
                                    voiceSearchSupported = uiState.voiceSearchSupported,
                                    onChangeSort = { sort -> viewModel.updateLibraryFilters(sortBy = sort) },
                                    onToggleFavorites = {},
                                    onToggleUnwatched = {
                                        viewModel.updateLibraryFilters(onlyUnwatched = !uiState.libraryOnlyUnwatched)
                                    },
                                    onToggleInProgress = {
                                        viewModel.updateLibraryFilters(onlyInProgress = !uiState.libraryOnlyInProgress)
                                    },
                                    onSelectGenre = { genre -> viewModel.updateLibraryFilters(selectedGenre = genre) },
                                    onSelectYearBucket = { bucket -> viewModel.updateLibraryFilters(selectedYearBucket = bucket) },
                                    onSelectMinRating = { min -> viewModel.updateLibraryFilters(selectedMinRating = min) },
                                    onResetAllFilters = viewModel::resetLibraryFilters,
                                    onTextFilterChange = { txt -> viewModel.updateLibraryFilters(textFilter = txt) },
                                    onRefreshFromServer = { viewModel.loadFavoritesLibrary() },
                                    onVoiceSearch = viewModel::startVoiceSearch,
                                    onOpenSearch = { viewModel.navigateTo(AppRoute.Search) },
                                    onGoHome = { viewModel.navigateTo(AppRoute.Home, addToBackStack = false) },
                                    onBack = { viewModel.navigateBack() },
                                    onItemClick = { item ->
                                        viewModel.rememberSelectedItem(routeKey, item.id)
                                        viewModel.openMediaItem(item)
                                    },
                                    onItemDetail = { item ->
                                        viewModel.rememberSelectedItem(routeKey, item.id)
                                        viewModel.openDetailedInfo(item)
                                    },
                                    onItemPlay = { item ->
                                        viewModel.rememberSelectedItem(routeKey, item.id)
                                        viewModel.openMediaItem(item)
                                    },
                                    onItemContextMenu = { item ->
                                        viewModel.rememberSelectedItem(routeKey, item.id)
                                        viewModel.openContextMenu(item)
                                    },
                                    onItemFocus = viewModel::onItemFocused,
                                    initialSelectedItemId = viewModel.getRememberedSelectedItemId(routeKey),
                                    onSelectedItemChanged = { id -> viewModel.rememberSelectedItem(routeKey, id) },
                                    onRegisterRecoverFocus = { screenRecoverFocus = it }
                                )
                            }

                            is AppRoute.Settings -> SettingsScreen(
                                session = session,
                                platformKind = viewModel.platformKind,
                                audioSettings = uiState.audioSettings,
                                playbackSettings = uiState.playbackSettings,
                                isDesktopFullscreen = isDesktopFullscreen,
                                onSetDesktopFullscreen = onSetDesktopFullscreen,
                                aiSettings = uiState.aiSettings,
                                aiTestStatus = uiState.aiTestStatus,
                                isTestingAi = uiState.isTestingAi,
                                connectionTestStatus = uiState.connectionTestStatus,
                                isTestingConnection = uiState.isTestingConnection,
                                detectedCapabilities = detectedCaps,
                                cacheStats = uiState.cacheStats,
                                offlineDownloads = uiState.offlineDownloads,
                                downloadDirectoryPath = uiState.downloadDirectoryPath,
                                canOpenDownloadDirectory = uiState.canOpenDownloadDirectory,
                                canChangeDownloadDirectory = uiState.canChangeDownloadDirectory,
                                hasCustomDownloadDirectory = uiState.hasCustomDownloadDirectory,
                                onPlayOfflineDownload = viewModel::playOfflineDownload,
                                onCancelOrDeleteDownload = viewModel::cancelOrDeleteDownload,
                                onOpenDownloadDirectory = viewModel::openDownloadDirectory,
                                onPickDownloadDirectory = viewModel::pickDownloadDirectory,
                                onResetDownloadDirectory = viewModel::resetDownloadDirectory,
                                onTogglePassthrough = viewModel::updateAudioPassthroughEnabled,
                                onToggleCodec = viewModel::updateAudioCodec,
                                onTogglePcmFallback = viewModel::updateMultichannelPcmFallback,
                                onUpdatePlaybackSettings = viewModel::updatePlaybackSettings,
                                onUpdateAiSettings = viewModel::updateAiSettings,
                                onTestAiConnection = viewModel::testAiConnection,
                                onUpdateConnectionConfig = viewModel::updateConnectionConfig,
                                onSwitchConnectionEndpoint = viewModel::switchConnectionEndpoint,
                                onTestRemoteConnection = viewModel::testRemoteConnection,
                                onApplyImportedAiConfig = viewModel::applyImportedAiConfig,
                                onRequestParentalPin = viewModel::requestParentalPin,
                                isServerAdmin = uiState.isServerAdmin,
                                onOpenServerAdmin = viewModel::openServerAdmin,
                                isSystemControlsSupported = viewModel.systemControls.isSupported,
                                onOpenSystemControls = { viewModel.navigateTo(AppRoute.SystemControls) },
                                platformSleepPermissionEnabled = platformSleepPermissionEnabled,
                                onOpenPlatformSleepSettings = onOpenPlatformSleepSettings,
                                onTestPlatformSleep = onTriggerPlatformSleep?.let { fn -> { fn() } },
                                onPreviewScreensaver = { isScreensaverActive = true },
                                onRefreshCapabilities = viewModel.playerController::refreshAudioCapabilities,
                                onClearCache = viewModel::clearLibraryCache,
                                onLogout = viewModel::logout,
                                onBack = { viewModel.navigateBack() },
                                initialCategory = pendingSettingsCategory,
                                clockText = clockText,
                                dateText = dateText,
                                weatherData = uiState.weatherData,
                                weatherCityResults = uiState.weatherCityResults,
                                isSearchingWeatherCity = uiState.isSearchingWeatherCity,
                                onSearchWeatherCity = viewModel::searchWeatherCities,
                                onClearWeatherCitySearch = viewModel::clearWeatherCityResults,
                                onSelectWeatherCity = viewModel::selectWeatherCity,
                                onResetWeatherToAutoLocation = viewModel::resetWeatherToAutoLocation,
                                onOpenWeather = { viewModel.navigateTo(AppRoute.Weather) },
                                savedSessions = uiState.savedSessions,
                                serverStatuses = uiState.serverStatuses,
                                onSetMultiServerMode = viewModel::setMultiServerModeEnabled,
                                onOpenAddServer = viewModel::openAddServerDialog,
                                onSwitchSession = viewModel::switchSession,
                                onRenameSavedSession = viewModel::renameSavedSession,
                                onSetDefaultSavedSession = viewModel::setDefaultSavedSession,
                                onRemoveSavedSession = viewModel::removeSavedSession,
                                onRefreshServerStatuses = viewModel::refreshServerStatuses,
                                onRegisterRecoverFocus = { screenRecoverFocus = it }
                            )
                        }

                        if (!uiState.errorBanner.isNullOrBlank()) {
                            Surface(
                                color = EstuaryColors.Error.copy(alpha = 0.92f),
                                shape = EstuaryShapes.Button,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(20.dp)
                                    .pointerInput(Unit) { detectTapGestures { viewModel.clearErrorBanner() } }
                            ) {
                                Text(
                                    text = appStrings.shell.tapToDismiss(uiState.errorBanner.orEmpty()),
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                } else {
                    // Home / Search / Settings / Detail layout with classic Kodi Left Sidebar (Photos 5 & 6)
                    val navContent: @Composable (Modifier) -> Unit = { contentModifier ->
                        Column(modifier = contentModifier) {
                            val showTopBarBack = uiState.backStack.isNotEmpty() || route !is AppRoute.Home
                            // Top Kodi Bar: Back button (when needed) on left, large Clock on right
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (showTopBarBack) {
                                        EstuaryBackButton(
                                            onClick = { viewModel.navigateBack() },
                                            contentDescription = appStrings.common.back,
                                            onExitLeft = if (!useBottomNav) {
                                                { focusActiveSidebar() }
                                            } else {
                                                null
                                            }
                                        )
                                    }
                                    if (!isCompactWidth && route is AppRoute.FileManager) {
                                        fileManagerTopBarActions?.invoke()
                                    } else if (isCompactWidth) {
                                        Text(
                                            text = session.serverName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!isCompactWidth && (
                                            (route is AppRoute.Home && sidebarPreviewTarget == SidebarPreviewTarget.Apps) ||
                                                route is AppRoute.Apps
                                            )
                                    ) {
                                        val topBarLauncherState by cz.sferaplay.system.TvAppsLauncher.state.collectAsState()
                                        TvLauncherTopBarActions(
                                            launcherState = topBarLauncherState,
                                            compact = false,
                                            // On AppRoute.Apps the Back button sits to the left of Obnovit,
                                            // so let D-Pad Left step onto Back first instead of jumping to sidebar.
                                            onExitLeft = if (showTopBarBack) null else {
                                                { focusActiveSidebar() }
                                            }
                                        )
                                    }
                                    val tempHigh = (systemState.health.cpuTempCelsius ?: 0f) >= 80f
                                    val hwWarning = systemState.health.throttlingWarning
                                    if (viewModel.systemControls.isSupported && (!hwWarning.isNullOrBlank() || tempHigh)) {
                                        val badgeLabel = when {
                                            hwWarning?.contains("Podpětí", ignoreCase = true) == true ||
                                                hwWarning?.contains("Undervoltage", ignoreCase = true) == true ||
                                                hwWarning?.equals(appStrings.systemControls.linuxWarnUndervoltage, ignoreCase = true) == true ->
                                                appStrings.shell.undervoltageBadge
                                            hwWarning?.contains("Přehřívání", ignoreCase = true) == true ||
                                                hwWarning?.contains("overheat", ignoreCase = true) == true ||
                                                hwWarning?.contains("throttl", ignoreCase = true) == true ||
                                                tempHigh ->
                                                appStrings.shell.tempBadge(systemState.health.cpuTempCelsius?.toInt()?.toString().orEmpty())
                                            else -> appStrings.shell.powerBadge
                                        }
                                        Row(
                                            modifier = Modifier
                                                .clip(EstuaryShapes.Button)
                                                .background(EstuaryColors.Warning.copy(alpha = 0.28f), EstuaryShapes.Button)
                                                .clickable { viewModel.navigateTo(AppRoute.SystemControls) }
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Warning,
                                                contentDescription = hwWarning ?: badgeLabel,
                                                tint = EstuaryColors.Warning,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = badgeLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = EstuaryColors.Warning
                                            )
                                        }
                                    }
                                    if (uiState.audioSettings.passthroughEnabled) {
                                        EstuaryBadge(
                                            text = "AVR PASSTHROUGH",
                                            containerColor = EstuaryColors.Accent.copy(alpha = 0.28f),
                                            contentColor = EstuaryColors.AccentBright
                                        )
                                    }
                                    KodiClockText(
                                        clockText = clockText,
                                        compact = isCompactWidth,
                                        dateText = dateText,
                                        weather = uiState.weatherData,
                                        useFahrenheit = uiState.playbackSettings.weatherUseFahrenheit,
                                        showClock = uiState.playbackSettings.topBarShowClock,
                                        showDate = uiState.playbackSettings.topBarShowDate,
                                        showWeather = uiState.playbackSettings.topBarShowWeather,
                                        onWeatherClick = { viewModel.navigateTo(AppRoute.Weather) }
                                    )
                                }
                            }

                            if (!uiState.errorBanner.isNullOrBlank()) {
                                Surface(
                                    color = EstuaryColors.Error.copy(alpha = 0.9f),
                                    shape = EstuaryShapes.Button,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 4.dp)
                                        .pointerInput(Unit) { detectTapGestures { viewModel.clearErrorBanner() } }
                                ) {
                                    Text(
                                        text = appStrings.shell.tapToDismiss(uiState.errorBanner.orEmpty()),
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                when (route) {
                                    is AppRoute.Home -> when (val preview = sidebarPreviewTarget) {
                                        SidebarPreviewTarget.Home -> HomeScreen(
                                            session = session,
                                            apiClient = viewModel.apiClient,
                                            sections = uiState.homeSections,
                                            isLoading = uiState.isHomeLoading,
                                            isCompactWidth = isCompactWidth,
                                            firstTileFocusRequester = firstTileFocusRequester,
                                            onItemClick = { item -> viewModel.openMediaItem(item) },
                                            onItemContextMenu = viewModel::openContextMenu,
                                            onItemFocus = viewModel::onItemFocused,
                                            onExitLeftToSidebar = { focusActiveSidebar() },
                                            initialFocus = viewModel.getRememberedHomeFocus("home"),
                                            shouldAutoRestoreFocus = pendingHomeFocusRestoreKey == "home",
                                            onAutoRestoreCompleted = {
                                                if (pendingHomeFocusRestoreKey == "home") pendingHomeFocusRestoreKey = null
                                            },
                                            onSaveFocus = { focus -> viewModel.rememberHomeFocus("home", focus) },
                                            onRegisterRecoverFocus = { screenRecoverFocus = it },
                                            sessionForItem = viewModel::resolveSessionForItem,
                                            onRefresh = viewModel::loadHome
                                        )

                                        is SidebarPreviewTarget.Library -> key(preview.libraryId) {
                                            val previewSections = uiState.previewSectionsByLibraryId[preview.libraryId].orEmpty()
                                            val isPreviewLoading = uiState.loadingPreviewLibraryId == preview.libraryId
                                            val libraryFilterChips = remember(preview.libraryId, appStrings) {
                                                listOf(
                                                    HomeHeaderChip("ALL", appStrings.shell.chipAll),
                                                    HomeHeaderChip("GENRES", appStrings.shell.chipGenres),
                                                    HomeHeaderChip("YEARS", appStrings.shell.chipYears),
                                                    HomeHeaderChip("RATINGS", appStrings.shell.chipRatings),
                                                    HomeHeaderChip("UNWATCHED", appStrings.shell.chipUnwatched),
                                                    HomeHeaderChip("IN_PROGRESS", appStrings.shell.chipInProgress),
                                                    HomeHeaderChip("FAVORITES", appStrings.shell.chipFavorites)
                                                )
                                            }
                                            HomeScreen(
                                                session = session,
                                                apiClient = viewModel.apiClient,
                                                sections = previewSections,
                                                isLoading = isPreviewLoading,
                                                isCompactWidth = isCompactWidth,
                                                firstTileFocusRequester = firstTileFocusRequester,
                                                emptyText = appStrings.shell.emptyLibraryNamed(preview.title),
                                                headerChips = libraryFilterChips,
                                                onHeaderChipClick = { chipId ->
                                                    val preset = when (chipId) {
                                                        "GENRES" -> LibraryFilterPreset.GENRES
                                                        "YEARS" -> LibraryFilterPreset.YEARS
                                                        "RATINGS" -> LibraryFilterPreset.RATINGS
                                                        "UNWATCHED" -> LibraryFilterPreset.UNWATCHED
                                                        "IN_PROGRESS" -> LibraryFilterPreset.IN_PROGRESS
                                                        "FAVORITES" -> LibraryFilterPreset.FAVORITES
                                                        else -> LibraryFilterPreset.NONE
                                                    }
                                                    viewModel.navigateTo(
                                                        AppRoute.Library(
                                                            libraryId = preview.libraryId,
                                                            title = preview.title,
                                                            collectionType = preview.collectionType,
                                                            initialFilterPreset = preset
                                                        )
                                                    )
                                                },
                                                onItemClick = { item -> viewModel.openMediaItem(item) },
                                                onItemContextMenu = viewModel::openContextMenu,
                                                onItemFocus = viewModel::onItemFocused,
                                                onExitLeftToSidebar = { focusActiveSidebar() },
                                                initialFocus = viewModel.getRememberedHomeFocus("preview-lib|${preview.libraryId}"),
                                                shouldAutoRestoreFocus = pendingHomeFocusRestoreKey == "preview-lib|${preview.libraryId}",
                                                onAutoRestoreCompleted = {
                                                    if (pendingHomeFocusRestoreKey == "preview-lib|${preview.libraryId}") {
                                                        pendingHomeFocusRestoreKey = null
                                                    }
                                                },
                                                onSaveFocus = { focus -> viewModel.rememberHomeFocus("preview-lib|${preview.libraryId}", focus) },
                                                onRegisterRecoverFocus = { screenRecoverFocus = it },
                                                onRefresh = {
                                                    viewModel.loadLibraryPreview(
                                                        preview.libraryId,
                                                        preview.title,
                                                        preview.collectionType,
                                                        forceRefresh = true
                                                    )
                                                }
                                            )
                                        }

                                        SidebarPreviewTarget.Favorites -> {
                                            val previewSections = uiState.previewSectionsByLibraryId[SferaAppViewModel.FAVORITES_PREVIEW_ID].orEmpty()
                                            val isPreviewLoading = uiState.loadingPreviewLibraryId == SferaAppViewModel.FAVORITES_PREVIEW_ID
                                            val launcherState by cz.sferaplay.system.TvAppsLauncher.state.collectAsState()
                                            val pinnedApps = remember(
                                                launcherState.isSupported,
                                                launcherState.apps,
                                                uiState.playbackSettings.tvPinnedAppPackages,
                                                uiState.playbackSettings.tvHiddenAppPackages
                                            ) {
                                                if (!launcherState.isSupported) {
                                                    emptyList()
                                                } else {
                                                    val order = uiState.playbackSettings.tvPinnedAppPackages
                                                    val pinnedSet = order.toSet()
                                                    val hiddenSet = uiState.playbackSettings.tvHiddenAppPackages.toSet()
                                                    launcherState.apps
                                                        .filter { it.packageName in pinnedSet && it.packageName !in hiddenSet }
                                                        .sortedBy { order.indexOf(it.packageName).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }
                                                }
                                            }
                                            HomeScreen(
                                                session = session,
                                                apiClient = viewModel.apiClient,
                                                sections = previewSections,
                                                isLoading = isPreviewLoading,
                                                isCompactWidth = isCompactWidth,
                                                firstTileFocusRequester = firstTileFocusRequester,
                                                emptyText = appStrings.shell.emptyFavorites,
                                                pinnedApps = pinnedApps,
                                                pinnedAppsTitle = appStrings.tvLauncher.pinnedSection,
                                                onAppClick = { app ->
                                                    cz.sferaplay.system.TvAppsLauncher.launchApp(app.packageName, app.activityName)
                                                },
                                                onAppContextMenu = { app -> activeAppContextMenu = app },
                                                onItemClick = { item -> viewModel.openMediaItem(item) },
                                                onItemContextMenu = viewModel::openContextMenu,
                                                onItemFocus = viewModel::onItemFocused,
                                                onExitLeftToSidebar = { focusActiveSidebar() },
                                                initialFocus = viewModel.getRememberedHomeFocus("preview-fav"),
                                                shouldAutoRestoreFocus = pendingHomeFocusRestoreKey == "preview-fav",
                                                onAutoRestoreCompleted = {
                                                    if (pendingHomeFocusRestoreKey == "preview-fav") pendingHomeFocusRestoreKey = null
                                                },
                                                onSaveFocus = { focus -> viewModel.rememberHomeFocus("preview-fav", focus) },
                                                onRegisterRecoverFocus = { screenRecoverFocus = it },
                                                onRefresh = {
                                                    viewModel.loadFavoritesPreview(forceRefresh = true)
                                                    cz.sferaplay.system.TvAppsLauncher.refreshApps()
                                                }
                                            )
                                        }

                                        SidebarPreviewTarget.Apps -> {
                                            val launcherState by cz.sferaplay.system.TvAppsLauncher.state.collectAsState()
                                            AppsDrawerScreen(
                                                launcherState = launcherState,
                                                playbackSettings = uiState.playbackSettings,
                                                isCompactWidth = isCompactWidth,
                                                showHeaderRow = isCompactWidth,
                                                firstTileFocusRequester = firstTileFocusRequester,
                                                onUpdatePlaybackSettings = viewModel::updatePlaybackSettings,
                                                onOpenAppContextMenu = { activeAppContextMenu = it },
                                                onExitLeftToSidebar = { focusActiveSidebar() },
                                                onRegisterRecoverFocus = { screenRecoverFocus = it }
                                            )
                                        }

                                        else -> {
                                            val suggested = when (preview) {
                                                SidebarPreviewTarget.AiAssistant -> {
                                                    uiState.aiAssistantState.recommendations.map { it.item }
                                                        .ifEmpty { uiState.homeSections.flatMap { it.items } }
                                                }
                                                SidebarPreviewTarget.Search -> {
                                                    uiState.searchResults.ifEmpty { uiState.homeSections.flatMap { it.items } }
                                                }
                                                else -> emptyList()
                                            }
                                            SidebarCategoryPreviewPane(
                                                target = preview,
                                                session = session,
                                                apiClient = viewModel.apiClient,
                                                savedSessions = uiState.savedSessions,
                                                suggestedItems = suggested,
                                                audioSettings = uiState.audioSettings,
                                                playbackSettings = uiState.playbackSettings,
                                                aiSettings = uiState.aiSettings,
                                                detectedCapabilities = detectedCaps,
                                                cacheStats = uiState.cacheStats,
                                                offlineDownloadsCount = uiState.offlineDownloads.size,
                                                isSystemControlsSupported = viewModel.systemControls.isSupported,
                                                voiceSearchSupported = uiState.voiceSearchSupported,
                                                isCompactWidth = isCompactWidth,
                                                onOpenSearch = { viewModel.navigateTo(AppRoute.Search) },
                                                onStartVoiceSearch = viewModel::startVoiceSearch,
                                                onOpenAiAssistant = viewModel::openAiAssistantDialog,
                                                onSubmitAiPreset = { q -> viewModel.submitAiQuery(q, openedFromDialog = true) },
                                                onSwitchSession = viewModel::switchSession,
                                                onLogout = viewModel::logout,
                                                onOpenSettings = { category ->
                                                    pendingSettingsCategory = category
                                                    viewModel.navigateTo(AppRoute.Settings)
                                                },
                                                onOpenFileManager = { viewModel.navigateTo(AppRoute.FileManager) },
                                                onOpenWeather = { viewModel.navigateTo(AppRoute.Weather) },
                                                onItemClick = { item -> viewModel.openMediaItem(item) },
                                                onItemContextMenu = viewModel::openContextMenu,
                                                onItemFocus = viewModel::onItemFocused,
                                                onExitLeftToSidebar = { focusActiveSidebar() },
                                                onRegisterRecoverFocus = { screenRecoverFocus = it }
                                            )
                                        }
                                    }

                                    is AppRoute.Detail -> DetailScreen(
                                        session = session,
                                        apiClient = viewModel.apiClient,
                                        item = uiState.detailItem,
                                        seasons = uiState.detailSeasons,
                                        episodes = uiState.detailEpisodes,
                                        tracks = uiState.detailTracks,
                                        selectedSeasonId = uiState.selectedSeasonId,
                                        selectedMediaSourceId = uiState.selectedMediaSourceId,
                                        selectedAudioStreamIndex = uiState.selectedAudioStreamIndex,
                                        selectedSubtitleStreamIndex = uiState.selectedSubtitleStreamIndex,
                                        isLoading = uiState.isDetailLoading,
                                        isCompactWidth = isCompactWidth,
                                        remoteSubtitles = uiState.remoteSubtitles,
                                        isSearchingSubtitles = uiState.isSearchingSubtitles,
                                        isDownloadingSubtitleId = uiState.isDownloadingSubtitleId,
                                        subtitleSearchStatus = uiState.subtitleSearchStatus,
                                        subtitleSearchLanguage = uiState.subtitleSearchLanguage,
                                        playlists = uiState.playlists,
                                        isLoadingPlaylists = uiState.isLoadingPlaylists,
                                        playlistActionStatus = uiState.playlistActionStatus,
                                        offlineDownload = uiState.detailItem?.let { d -> uiState.offlineDownloads.firstOrNull { it.itemId == d.id } },
                                        onSearchRemoteSubtitles = viewModel::searchRemoteSubtitles,
                                        onDownloadRemoteSubtitle = viewModel::downloadRemoteSubtitle,
                                        onLoadPlaylists = viewModel::loadPlaylists,
                                        onAddToPlaylist = viewModel::addItemToPlaylist,
                                        onCreatePlaylistAndAdd = viewModel::createPlaylistAndAdd,
                                        onPlayLocalTrailer = viewModel::playLocalTrailer,
                                        onStartOfflineDownload = viewModel::startOfflineDownload,
                                        onPlayOfflineDownload = viewModel::playOfflineDownload,
                                        onCancelOrDeleteDownload = viewModel::cancelOrDeleteDownload,
                                        onSelectSeason = viewModel::selectSeason,
                                        onSelectMediaSource = viewModel::selectMediaSource,
                                        onSelectAudioStream = viewModel::selectDetailAudioStream,
                                        onSelectSubtitleStream = viewModel::selectDetailSubtitleStream,
                                        onToggleWatched = viewModel::toggleWatched,
                                        onToggleFavorite = viewModel::toggleFavorite,
                                        onPlay = { item, resume -> viewModel.playItem(item, resume) },
                                        initialEpisodeId = uiState.detailItem?.id?.let { viewModel.getRememberedDetailEpisodeId(it) },
                                        onEpisodeSelected = { epId ->
                                            uiState.detailItem?.id?.let { seriesId ->
                                                viewModel.rememberDetailEpisode(seriesId, epId)
                                            }
                                        },
                                        onRegisterRecoverFocus = { screenRecoverFocus = it }
                                    )

                                    is AppRoute.Search -> SearchScreen(
                                        query = uiState.searchQuery,
                                        results = uiState.searchResults,
                                        isSearching = uiState.isSearching,
                                        voiceSearchSupported = uiState.voiceSearchSupported,
                                        isVoiceListening = uiState.isVoiceListening,
                                        voiceStatusMessage = uiState.voiceStatusMessage,
                                        session = session,
                                        apiClient = viewModel.apiClient,
                                        onQueryChange = viewModel::search,
                                        onStartVoiceSearch = viewModel::startVoiceSearch,
                                        onItemClick = { item ->
                                            viewModel.rememberSelectedItem("search", item.id)
                                            viewModel.openMediaItem(item)
                                        },
                                        onItemContextMenu = { item ->
                                            viewModel.rememberSelectedItem("search", item.id)
                                            viewModel.openContextMenu(item)
                                        },
                                        onItemFocus = viewModel::onItemFocused,
                                        onExitLeftToSidebar = { focusActiveSidebar() },
                                        initialSelectedItemId = viewModel.getRememberedSelectedItemId("search"),
                                        onSelectedItemChanged = { id -> viewModel.rememberSelectedItem("search", id) },
                                        sessionForItem = viewModel::resolveSessionForItem,
                                        serverBadgeProvider = viewModel::multiServerBadgeForItem,
                                        onRegisterRecoverFocus = { screenRecoverFocus = it }
                                    )

                                    is AppRoute.Settings -> Unit

                                    is AppRoute.ServerAdmin -> {
                                        val adminState by viewModel.serverAdmin.state.collectAsState()
                                        ServerAdminScreen(
                                            state = adminState,
                                            controller = viewModel.serverAdmin,
                                            onBack = { viewModel.navigateBack() },
                                            onRegisterRecoverFocus = { screenRecoverFocus = it }
                                        )
                                    }

                                    is AppRoute.SystemControls -> {
                                        val sysState by viewModel.systemControls.state.collectAsState()
                                        SystemControlsScreen(
                                            state = sysState,
                                            controller = viewModel.systemControls,
                                            onBack = { viewModel.navigateBack() },
                                            onExportBackup = viewModel::exportSystemBackup,
                                            onImportBackup = viewModel::importSystemBackup,
                                            onRegisterRecoverFocus = { screenRecoverFocus = it }
                                        )
                                    }

                                    is AppRoute.YouTube -> {
                                        val ytState by viewModel.youTubeController.state.collectAsState()
                                        YouTubeScreen(
                                            state = ytState,
                                            controller = viewModel.youTubeController,
                                            voiceSearchSupported = uiState.voiceSearchSupported,
                                            isVoiceListening = uiState.isVoiceListening,
                                            onVoiceSearch = viewModel::startYouTubeVoiceSearch,
                                            onExitLeftToSidebar = { focusActiveSidebar() },
                                            onRegisterRecoverFocus = { screenRecoverFocus = it }
                                        )
                                    }

                                    is AppRoute.Apps -> {
                                        val launcherState by cz.sferaplay.system.TvAppsLauncher.state.collectAsState()
                                        AppsDrawerScreen(
                                            launcherState = launcherState,
                                            playbackSettings = uiState.playbackSettings,
                                            isCompactWidth = isCompactWidth,
                                            showHeaderRow = isCompactWidth,
                                            firstTileFocusRequester = firstTileFocusRequester,
                                            onUpdatePlaybackSettings = viewModel::updatePlaybackSettings,
                                            onOpenAppContextMenu = { activeAppContextMenu = it },
                                            onExitLeftToSidebar = { focusActiveSidebar() },
                                            onRegisterRecoverFocus = { screenRecoverFocus = it }
                                        )
                                    }

                                    is AppRoute.FileManager -> {
                                        FileManagerScreen(
                                            playbackSettings = uiState.playbackSettings,
                                            offlineDownloadPath = uiState.downloadDirectoryPath,
                                            isCompactWidth = isCompactWidth,
                                            onUpdatePlaybackSettings = viewModel::updatePlaybackSettings,
                                            onPlayMedia = { title, streamUrl, container ->
                                                viewModel.playLocalOrSmbFile(title, streamUrl, container)
                                            },
                                            onRegisterBackIntercept = { handler ->
                                                viewModel.fileManagerBackIntercept = handler
                                            },
                                            onRegisterTopBarActions = { actions ->
                                                fileManagerTopBarActions = actions
                                            },
                                            onExitLeftToSidebar = { focusActiveSidebar() },
                                            onRegisterRecoverFocus = { screenRecoverFocus = it }
                                        )
                                    }

                                    is AppRoute.Weather -> {
                                        WeatherScreen(
                                            weatherData = uiState.weatherData,
                                            isLoading = uiState.isWeatherLoading,
                                            errorMessage = uiState.weatherError,
                                            playbackSettings = uiState.playbackSettings,
                                            cityResults = uiState.weatherCityResults,
                                            isSearchingCity = uiState.isSearchingWeatherCity,
                                            isCompactWidth = isCompactWidth,
                                            onRefresh = { viewModel.refreshWeather(force = true) },
                                            onToggleUnit = { fahrenheit ->
                                                viewModel.updatePlaybackSettings(
                                                    uiState.playbackSettings.copy(weatherUseFahrenheit = fahrenheit)
                                                )
                                            },
                                            onSearchCity = viewModel::searchWeatherCities,
                                            onClearCitySearch = viewModel::clearWeatherCityResults,
                                            onSelectCity = viewModel::selectWeatherCity,
                                            onUseAutoLocation = viewModel::resetWeatherToAutoLocation,
                                            onExitLeftToSidebar = { focusActiveSidebar() },
                                            onRegisterRecoverFocus = { screenRecoverFocus = it }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val activeDownloads = uiState.offlineDownloads.filter { it.status == DownloadStatus.DOWNLOADING }
                    val downloadBadgeText = if (activeDownloads.isNotEmpty()) {
                        val first = activeDownloads.first()
                        val pctText = if (first.totalBytes > 0L) "${(first.progressFraction * 100).toInt()} %" else "…"
                        if (activeDownloads.size == 1) pctText else "${activeDownloads.size} • $pctText"
                    } else {
                        null
                    }

                    if (useBottomNav) {
                        LaunchedEffect(uiState.currentRoute, uiState.homeSections.isNotEmpty()) {
                            if (uiState.currentRoute is AppRoute.Home && uiState.homeSections.isNotEmpty() && !anyChildHasFocus) {
                                delay(40)
                                recoverCurrentFocus()
                            }
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .systemBarsPadding()
                                .displayCutoutPadding()
                        ) {
                            navContent(Modifier.weight(1f).fillMaxWidth())
                            val tvLauncherStateForBottom by cz.sferaplay.system.TvAppsLauncher.state.collectAsState()
                            EstuaryBottomNavigation(
                                currentRoute = uiState.currentRoute,
                                libraries = uiState.libraries,
                                voiceSearchSupported = uiState.voiceSearchSupported,
                                isVoiceListening = uiState.isVoiceListening,
                                downloadBadgeText = downloadBadgeText,
                                showAppsButton = tvLauncherStateForBottom.isSupported && uiState.playbackSettings.showAppsTab,
                                showWeatherButton = uiState.playbackSettings.weatherEnabled,
                                onNavigate = { targetRoute ->
                                    if (targetRoute is AppRoute.Settings) {
                                        pendingSettingsCategory = SettingsCategory.PLAYBACK
                                    }
                                    viewModel.navigateTo(targetRoute, addToBackStack = (uiState.currentRoute != targetRoute))
                                },
                                onOpenAiAssistant = viewModel::openAiAssistantDialog,
                                onVoiceSearch = viewModel::startVoiceSearch,
                                onLogout = viewModel::logout
                            )
                        }
                    } else {
                        LaunchedEffect(session.userId) {
                            if (pendingHomeFocusRestoreKey != null) return@LaunchedEffect
                            delay(40)
                            if (pendingHomeFocusRestoreKey == null && !anyChildHasFocus) {
                                runCatching { homeNavFocusRequester.requestFocus() }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .systemBarsPadding()
                                .displayCutoutPadding()
                        ) {
                            EstuarySidebar(
                                sidebarWidth = sidebarWidth,
                                sessionUsername = session.username,
                                serverName = session.serverName,
                                currentRoute = uiState.currentRoute,
                                libraries = uiState.libraries,
                                voiceSearchSupported = uiState.voiceSearchSupported,
                                isVoiceListening = uiState.isVoiceListening,
                                downloadBadgeText = downloadBadgeText,
                                homeFocusRequester = homeNavFocusRequester,
                                modifier = Modifier.onFocusChanged {
                                    if (!suppressSidebarFocusLeak) {
                                        isSidebarFocused = it.hasFocus
                                    }
                                },
                                onSidebarItemFocused = { req, target ->
                                    if (suppressSidebarFocusLeak) return@EstuarySidebar
                                    lastSidebarItemFocus = req
                                    if (uiState.currentRoute is AppRoute.Home) {
                                        pendingSidebarPreviewTarget = target
                                    }
                                },
                                onNavigate = { targetRoute ->
                                    if (targetRoute is AppRoute.Home) {
                                        pendingSidebarPreviewTarget = SidebarPreviewTarget.Home
                                        sidebarPreviewTarget = SidebarPreviewTarget.Home
                                        lastSidebarItemFocus = homeNavFocusRequester
                                    } else if (targetRoute is AppRoute.Settings) {
                                        pendingSettingsCategory = SettingsCategory.PLAYBACK
                                    }
                                    viewModel.navigateTo(targetRoute, addToBackStack = (uiState.currentRoute != targetRoute))
                                },
                                onVoiceSearch = viewModel::startVoiceSearch,
                                onOpenAiAssistant = viewModel::openAiAssistantDialog,
                                onExitRightToContent = {
                                    if (uiState.currentRoute is AppRoute.Home && sidebarPreviewTarget != pendingSidebarPreviewTarget) {
                                        sidebarPreviewTarget = pendingSidebarPreviewTarget
                                    }
                                    val isAppsActive =
                                        uiState.currentRoute is AppRoute.Apps ||
                                            (uiState.currentRoute is AppRoute.Home &&
                                                pendingSidebarPreviewTarget == SidebarPreviewTarget.Apps)
                                    val isFavoritesActive =
                                        uiState.currentRoute is AppRoute.Home &&
                                            pendingSidebarPreviewTarget == SidebarPreviewTarget.Favorites
                                    val focusedTarget = when {
                                        uiState.currentRoute is AppRoute.FileManager ->
                                            screenRecoverFocus?.invoke() == true
                                        isAppsActive ->
                                            screenRecoverFocus?.invoke() == true ||
                                                runCatching { firstTileFocusRequester.requestFocus() }.getOrDefault(false)
                                        isFavoritesActive ->
                                            runCatching { firstTileFocusRequester.requestFocus() }.getOrDefault(false) ||
                                                screenRecoverFocus?.invoke() == true
                                        else -> false
                                    }
                                    if (!focusedTarget && !focusManager.moveFocus(FocusDirection.Right)) {
                                        if (screenRecoverFocus?.invoke() != true &&
                                            !runCatching { firstTileFocusRequester.requestFocus() }.getOrDefault(false)
                                        ) {
                                            focusManager.moveFocus(FocusDirection.Next)
                                        }
                                    }
                                },
                                onLogout = viewModel::logout,
                                showPowerButton = viewModel.systemControls.isSupported,
                                onOpenPowerMenu = { showPowerMenuDialog = true },
                                showYouTubeButton = uiState.playbackSettings.youtubeEnabled,
                                showAppsButton = cz.sferaplay.system.TvAppsLauncher.state.collectAsState().value.isSupported &&
                                    uiState.playbackSettings.showAppsTab,
                                showWeatherButton = uiState.playbackSettings.weatherEnabled
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clipToBounds()
                                    .onKeyEvent { keyEvent ->
                                        if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.DirectionLeft) {
                                            if (focusManager.moveFocus(FocusDirection.Left)) {
                                                true
                                            } else {
                                                focusActiveSidebar()
                                            }
                                        } else {
                                            false
                                        }
                                    }
                            ) {
                                navContent(Modifier.fillMaxSize())
                            }
                        }
                    }
                }
                }

                // Kodi Overlays: AI Assistant underneath Stream selection, Resume prompt, Context Menu, and Detailed Info
                val isAiDialogCovered = playerState.isActive ||
                    uiState.infoModalItem != null ||
                    uiState.contextMenuItem != null ||
                    uiState.pendingResumeSelection != null ||
                    uiState.pendingStreamSelectionItem != null ||
                    uiState.pendingPinPromptTitle != null ||
                    uiState.stillWatchingPrompt != null

                if (uiState.aiAssistantState.isOpen) {
                    KodiAiAssistantDialog(
                        state = uiState.aiAssistantState,
                        session = session,
                        apiClient = viewModel.apiClient,
                        voiceSearchSupported = uiState.voiceSearchSupported,
                        isVoiceListening = uiState.isVoiceListening,
                        isCovered = isAiDialogCovered,
                        onSubmitQuery = { q -> viewModel.submitAiQuery(q, openedFromDialog = true) },
                        onStartVoice = viewModel::startVoiceSearch,
                        onPlayItem = { item ->
                            val isNavigationTarget = item.type.equals("Series", ignoreCase = true) ||
                                item.type.equals("Season", ignoreCase = true) ||
                                item.type.equals("BoxSet", ignoreCase = true) ||
                                item.type.equals("Playlist", ignoreCase = true) ||
                                (item.isFolder && item.type.equals("Folder", ignoreCase = true))
                            if (isNavigationTarget) {
                                viewModel.dismissAiAssistantDialog()
                            }
                            viewModel.openMediaItem(item)
                        },
                        onOpenDetail = { item ->
                            viewModel.openDetailedInfo(item)
                        },
                        onOpenSettings = {
                            viewModel.dismissAiAssistantDialog()
                            viewModel.navigateTo(AppRoute.Settings)
                        },
                        onClear = viewModel::clearAiConversation,
                        onDismiss = viewModel::dismissAiAssistantDialog
                    )
                }

                uiState.pendingStreamSelectionItem?.let { streamItem ->
                    KodiStreamSelectionDialog(
                        item = streamItem,
                        onSelectSource = { src ->
                            viewModel.playWithMediaSource(
                                item = streamItem,
                                mediaSourceId = src.id,
                                resumeFromSaved = true,
                                askResumeIfAvailable = true
                            )
                        },
                        onDismiss = viewModel::dismissStreamSelection
                    )
                }

                uiState.pendingResumeSelection?.let { resumeChoice ->
                    KodiResumeChoiceDialog(
                        item = resumeChoice.item,
                        onResume = { viewModel.confirmResumeSelection(resumeFromSaved = true) },
                        onRestart = { viewModel.confirmResumeSelection(resumeFromSaved = false) },
                        onDismiss = viewModel::dismissResumeSelection
                    )
                }

                uiState.contextMenuItem?.let { ctxItem ->
                    KodiContextMenuDialog(
                        item = ctxItem,
                        onPlay = { resume ->
                            viewModel.dismissContextMenu()
                            viewModel.playItem(ctxItem, resumeFromSaved = resume)
                        },
                        onSelectStream = if (ctxItem.mediaSources.size > 1) {
                            {
                                viewModel.dismissContextMenu()
                                viewModel.openMediaItem(ctxItem)
                            }
                        } else {
                            null
                        },
                        onOpenSeriesFolder = when {
                            ctxItem.type.equals("Series", ignoreCase = true) -> {
                                {
                                    viewModel.dismissContextMenu()
                                    viewModel.navigateTo(
                                        AppRoute.Seasons(
                                            seriesId = ctxItem.id,
                                            seriesName = ctxItem.name
                                        )
                                    )
                                }
                            }
                            !ctxItem.seriesId.isNullOrBlank() &&
                                (ctxItem.type.equals("Episode", ignoreCase = true) || ctxItem.type.equals("Season", ignoreCase = true)) -> {
                                {
                                    viewModel.dismissContextMenu()
                                    viewModel.navigateTo(
                                        AppRoute.Seasons(
                                            seriesId = ctxItem.seriesId,
                                            seriesName = ctxItem.seriesName ?: ctxItem.name
                                        )
                                    )
                                }
                            }
                            else -> null
                        },
                        onToggleWatched = { viewModel.toggleWatched(ctxItem) },
                        onToggleFavorite = { viewModel.toggleFavorite(ctxItem) },
                        onShowDetailedInfo = { viewModel.openDetailedInfo(ctxItem) },
                        offlineDownload = uiState.offlineDownloads.firstOrNull { it.itemId == ctxItem.id },
                        onStartDownload = { viewModel.startOfflineDownload(ctxItem) },
                        onCancelOrDeleteDownload = { viewModel.cancelOrDeleteDownload(ctxItem.id) },
                        onPlayOfflineDownload = {
                            uiState.offlineDownloads.firstOrNull { it.itemId == ctxItem.id }
                                ?.let(viewModel::playOfflineDownload)
                        },
                        onDismiss = viewModel::dismissContextMenu
                    )
                }

                activeAppContextMenu?.let { app ->
                    TvAppContextMenuDialog(
                        app = app,
                        playbackSettings = uiState.playbackSettings,
                        onUpdatePlaybackSettings = viewModel::updatePlaybackSettings,
                        onDismiss = { activeAppContextMenu = null }
                    )
                }

                uiState.infoModalItem?.let { infoItem ->
                    KodiDetailedInfoDialog(
                        item = infoItem,
                        isLoading = uiState.isInfoModalLoading,
                        session = session,
                        apiClient = viewModel.apiClient,
                        onPlay = { item, resume ->
                            viewModel.playFromDetailedInfo(item, resumeFromSaved = resume)
                        },
                        onSelectMediaSourceAndPlay = { item, sourceId ->
                            viewModel.playWithMediaSource(item, sourceId, resumeFromSaved = true)
                        },
                        onToggleWatched = viewModel::toggleWatched,
                        onToggleFavorite = viewModel::toggleFavorite,
                        onDismiss = viewModel::dismissDetailedInfo
                    )
                }
            }

            // Parental PIN modal (available on login screen and inside app)
            uiState.pendingPinPromptTitle?.let { pinTitle ->
                var pinDraft by remember(pinTitle) { mutableStateOf("") }
                val pinFocus = remember { FocusRequester() }
                LaunchedEffect(pinTitle) { runCatching { pinFocus.requestFocus() } }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.72f))
                        .clickable(onClick = viewModel::dismissParentalPin),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = EstuaryColors.Surface,
                        shape = EstuaryShapes.Dialog,
                        shadowElevation = 18.dp,
                        modifier = Modifier
                            .widthIn(max = 380.dp)
                            .fillMaxWidth()
                            .padding(24.dp)
                            .clickable(enabled = false) {}
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = pinTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = EstuaryColors.TextPrimary
                            )
                            EstuaryTextInput(
                                value = pinDraft,
                                onValueChange = { pinDraft = it.filter { c -> c.isDigit() }.take(4) },
                                label = appStrings.shell.pinLabel,
                                isPassword = true,
                                focusRequester = pinFocus,
                                onSubmitFromKeyboard = { viewModel.submitParentalPin(it) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (!uiState.pinError.isNullOrBlank()) {
                                Text(
                                    text = uiState.pinError!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EstuaryColors.Error
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                EstuaryActionButton(
                                    text = appStrings.common.cancel,
                                    isPrimary = false,
                                    onClick = viewModel::dismissParentalPin,
                                    modifier = Modifier.weight(1f)
                                )
                                EstuaryActionButton(
                                    text = appStrings.shell.confirm,
                                    isPrimary = true,
                                    onClick = { viewModel.submitParentalPin(pinDraft) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            if (playerState.isActive) {
                EstuaryPlayerScreen(
                    playerState = playerState,
                    session = uiState.session,
                    apiClient = viewModel.apiClient,
                    nextQueueItem = uiState.nextQueueItem,
                    voiceSearchSupported = uiState.voiceSearchSupported,
                    autoPlayNextEpisode = uiState.playbackSettings.autoPlayNextEpisode,
                    autoSkipIntro = uiState.playbackSettings.autoSkipIntro,
                    suppressUpNext = uiState.stillWatchingPrompt != null || uiState.activeServerMessage != null,
                    clockText = clockText,
                    dateText = dateText,
                    weatherData = uiState.weatherData,
                    useFahrenheit = uiState.playbackSettings.weatherUseFahrenheit,
                    showPlayerClock = uiState.playbackSettings.playerShowClock,
                    showPlayerDate = uiState.playbackSettings.playerShowDate,
                    showPlayerWeather = uiState.playbackSettings.playerShowWeather,
                    videoSurface = videoSurface,
                    onTogglePlayPause = viewModel.playerController::togglePlayPause,
                    onSeekTo = viewModel.playerController::seekTo,
                    onSeekBy = viewModel.playerController::seekBy,
                    onSelectAudioStream = viewModel::switchActiveAudioStream,
                    onSelectSubtitleStream = viewModel::switchActiveSubtitleStream,
                    onAdjustAudioDelay = viewModel.playerController::adjustAudioDelay,
                    onAdjustSubtitleDelay = viewModel.playerController::adjustSubtitleDelay,
                    onSetPlaybackSpeed = viewModel.playerController::setPlaybackSpeed,
                    selectedQualityHeight = uiState.playbackQualityOverride ?: uiState.playbackSettings.maxDirectPlayHeight,
                    onSelectQualityHeight = viewModel::switchPlaybackQuality,
                    transcodingAvailable = uiState.serverVideoTranscodingAllowed,
                    playbackNotice = uiState.playbackNotice,
                    playbackNoticeTick = uiState.playbackNoticeTick,
                    onPlayNext = { viewModel.playNextInQueue(isAutomatic = false) },
                    onPlayNextAutomatic = { viewModel.playNextInQueue(isAutomatic = true) },
                    onVoiceSearch = viewModel::startVoiceSearch,
                    onRegisterBackIntercept = { handler -> viewModel.playerBackIntercept = handler },
                    onToggleFavorite = { playingItem -> viewModel.toggleFavorite(playingItem) },
                    onRetry = viewModel::retryCurrentPlayback,
                    onStop = { viewModel.stopPlayback() },
                    onClose = { viewModel.stopPlayback() }
                )
            }

            uiState.stillWatchingPrompt?.let { prompt ->
                val next = prompt.nextItem
                val epCode = when {
                    next.parentIndexNumber != null && next.indexNumber != null ->
                        "S${next.parentIndexNumber.toString().padStart(2, '0')}E${next.indexNumber.toString().padStart(2, '0')}"
                    next.indexNumber != null ->
                        "E${next.indexNumber.toString().padStart(2, '0')}"
                    else -> null
                }
                val nextLabel = listOfNotNull(epCode, next.name).joinToString(" • ")
                StillWatchingDialog(
                    nextItemName = nextLabel,
                    remainingSeconds = prompt.remainingSeconds,
                    onContinue = viewModel::confirmStillWatching,
                    onStop = viewModel::stopPlayback
                )
            }

            uiState.activeServerMessage?.let { msg ->
                ServerMessageDialog(
                    header = msg.header,
                    text = msg.text,
                    onAcknowledge = viewModel::dismissServerMessage
                )
            }

            // Voice recognition / command confirmation pill (visible across all screens including player)
            uiState.voiceStatusMessage?.let { statusMsg ->
                Surface(
                    color = EstuaryColors.SidebarBackground.copy(alpha = 0.95f),
                    shape = EstuaryShapes.Dialog,
                    shadowElevation = 14.dp,
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, EstuaryColors.AccentBright),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 24.dp)
                        .pointerInput(uiState.isVoiceListening) {
                            detectTapGestures {
                                if (uiState.isVoiceListening) {
                                    viewModel.startVoiceSearch()
                                }
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (uiState.isVoiceListening) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = EstuaryColors.AccentBright
                            )
                            Text(
                                text = appStrings.shell.tapToCancel(statusMsg),
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = null,
                                tint = EstuaryColors.AccentBright,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = statusMsg,
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            if (!playerState.isActive) {
                uiState.downloadToast?.let { toast ->
                    val accent = when (toast.kind) {
                        DownloadToastKind.STARTED -> EstuaryColors.AccentBright
                        DownloadToastKind.COMPLETED -> EstuaryColors.Success
                        DownloadToastKind.FAILED -> EstuaryColors.Error
                    }
                    val icon = when (toast.kind) {
                        DownloadToastKind.STARTED -> Icons.Default.Download
                        DownloadToastKind.COMPLETED -> Icons.Default.CheckCircle
                        DownloadToastKind.FAILED -> Icons.Default.ErrorOutline
                    }
                    Surface(
                        color = EstuaryColors.SidebarBackground.copy(alpha = 0.96f),
                        shape = EstuaryShapes.Panel,
                        shadowElevation = 14.dp,
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, accent),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .systemBarsPadding()
                            .displayCutoutPadding()
                            .padding(top = 20.dp, end = 20.dp)
                            .widthIn(min = 240.dp, max = 380.dp)
                            .focusProperties { canFocus = false }
                            .clickable {
                                val playable = toast.playableEntry
                                viewModel.dismissDownloadToast()
                                if (toast.kind == DownloadToastKind.COMPLETED && playable != null) {
                                    viewModel.playOfflineDownload(playable)
                                } else {
                                    pendingSettingsCategory = SettingsCategory.OFFLINE
                                    viewModel.navigateTo(AppRoute.Settings)
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = toast.title,
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = toast.message,
                                    color = EstuaryColors.TextSecondary,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = viewModel::dismissDownloadToast,
                                modifier = Modifier
                                    .size(28.dp)
                                    .focusProperties { canFocus = false }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = appStrings.common.close,
                                    tint = EstuaryColors.TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (showPowerMenuDialog && viewModel.systemControls.isSupported) {
                var confirmPowerAction by remember { mutableStateOf<String?>(null) }
                val sh = appStrings.shell
                AlertDialog(
                    onDismissRequest = { showPowerMenuDialog = false },
                    containerColor = EstuaryColors.SurfaceSolid,
                    title = {
                        Text(
                            text = when (confirmPowerAction) {
                                "RESTART_APP" -> sh.powerRestartAppTitle
                                "REBOOT" -> sh.powerRebootTitle
                                "SHUTDOWN" -> sh.powerShutdownTitle
                                else -> sh.powerTitle
                            },
                            color = EstuaryColors.TextPrimary
                        )
                    },
                    text = {
                        when (confirmPowerAction) {
                            "RESTART_APP" -> Text(
                                sh.powerRestartAppBody,
                                color = EstuaryColors.TextSecondary
                            )
                            "REBOOT" -> Text(
                                sh.powerRebootBody,
                                color = EstuaryColors.TextSecondary
                            )
                            "SHUTDOWN" -> Text(
                                if (systemState.cecSettings.turnOffTvOnShutdown && systemState.health.cecAvailable) {
                                    sh.powerShutdownBodyCec
                                } else {
                                    sh.powerShutdownBody
                                },
                                color = EstuaryColors.TextSecondary
                            )
                            else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                EstuaryActionButton(
                                    text = sh.powerSleepDisplay,
                                    isPrimary = true,
                                    onClick = {
                                        showPowerMenuDialog = false
                                        isScreensaverActive = false
                                        isDisplayAsleep = true
                                        viewModel.systemControls.enterSleepMode(standbyTv = false)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (systemState.health.cecAvailable) {
                                    EstuaryActionButton(
                                        text = sh.powerSleepDisplayAndTv,
                                        isPrimary = false,
                                        onClick = {
                                            showPowerMenuDialog = false
                                            isScreensaverActive = false
                                            isDisplayAsleep = true
                                            viewModel.systemControls.enterSleepMode(standbyTv = true)
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    EstuaryActionButton(
                                        text = sh.powerWakeTv,
                                        isPrimary = false,
                                        onClick = {
                                            showPowerMenuDialog = false
                                            viewModel.systemControls.sendCecWakeTv()
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                if (systemState.health.suspendSupported) {
                                    EstuaryActionButton(
                                        text = sh.powerSuspendOs,
                                        isPrimary = false,
                                        onClick = {
                                            showPowerMenuDialog = false
                                            viewModel.systemControls.suspendDevice()
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                HorizontalDivider(color = EstuaryColors.BorderSubtle)
                                EstuaryActionButton(
                                    text = sh.powerRestartApp,
                                    isPrimary = false,
                                    onClick = { confirmPowerAction = "RESTART_APP" },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                EstuaryActionButton(
                                    text = sh.powerRebootDevice,
                                    isPrimary = false,
                                    onClick = { confirmPowerAction = "REBOOT" },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                EstuaryActionButton(
                                    text = sh.powerShutdownDevice,
                                    isPrimary = false,
                                    onClick = { confirmPowerAction = "SHUTDOWN" },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    },
                    confirmButton = {
                        if (confirmPowerAction != null) {
                            EstuaryActionButton(
                                text = sh.confirm,
                                isPrimary = true,
                                onClick = {
                                    val action = confirmPowerAction
                                    showPowerMenuDialog = false
                                    when (action) {
                                        "RESTART_APP" -> viewModel.systemControls.restartApp()
                                        "REBOOT" -> viewModel.systemControls.rebootDevice()
                                        "SHUTDOWN" -> viewModel.systemControls.shutdownDevice(
                                            standbyTv = systemState.cecSettings.turnOffTvOnShutdown
                                        )
                                    }
                                }
                            )
                        }
                    },
                    dismissButton = {
                        EstuaryActionButton(
                            text = if (confirmPowerAction != null) appStrings.common.back else appStrings.common.close,
                            isPrimary = false,
                            onClick = {
                                if (confirmPowerAction != null) confirmPowerAction = null
                                else showPowerMenuDialog = false
                            }
                        )
                    }
                )
            }

            if (isScreensaverActive && !isDisplayAsleep && !playerState.isActive && session != null) {
                ScreensaverOverlay(
                    theme = ScreensaverTheme.fromId(uiState.playbackSettings.screensaverTheme),
                    showClock = uiState.playbackSettings.screensaverShowClock,
                    showDate = uiState.playbackSettings.screensaverShowDate,
                    showWeather = uiState.playbackSettings.screensaverShowWeather,
                    weather = uiState.weatherData,
                    useFahrenheit = uiState.playbackSettings.weatherUseFahrenheit,
                    clockScale = uiState.playbackSettings.screensaverClockScale,
                    clockText = clockText,
                    dateText = dateText,
                    slideSeconds = uiState.playbackSettings.screensaverSlideSeconds,
                    dimPercent = uiState.playbackSettings.screensaverDimPercent,
                    session = session,
                    apiClient = viewModel.apiClient,
                    candidateItems = screensaverCandidates,
                    onDismiss = dismissScreensaver
                )
            }

            if (isDisplayAsleep && !playerState.isActive && session != null) {
                androidx.compose.ui.window.Dialog(
                    onDismissRequest = wakeFromDisplaySleep,
                    properties = androidx.compose.ui.window.DialogProperties(
                        usePlatformDefaultWidth = false,
                        dismissOnBackPress = true,
                        dismissOnClickOutside = false
                    )
                ) {
                    val sleepFocusRequester = remember { FocusRequester() }
                    LaunchedEffect(Unit) {
                        delay(20)
                        runCatching { sleepFocusRequester.requestFocus() }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .focusRequester(sleepFocusRequester)
                            .focusable()
                            .onPreviewKeyEvent { keyEvent ->
                                if (keyEvent.type == KeyEventType.KeyDown) {
                                    wakeFromDisplaySleep()
                                }
                                true
                            }
                            .pointerInput(Unit) {
                                detectTapGestures { wakeFromDisplaySleep() }
                            }
                    )
                }
            }
        }
        }
    }
    }
}

@Composable
private fun EstuarySidebar(
    sidebarWidth: androidx.compose.ui.unit.Dp = 248.dp,
    sessionUsername: String,
    serverName: String,
    currentRoute: AppRoute,
    libraries: List<EmbyItem>,
    voiceSearchSupported: Boolean,
    isVoiceListening: Boolean,
    downloadBadgeText: String? = null,
    homeFocusRequester: FocusRequester,
    onSidebarItemFocused: (FocusRequester, SidebarPreviewTarget) -> Unit,
    onNavigate: (AppRoute) -> Unit,
    onVoiceSearch: () -> Unit,
    onOpenAiAssistant: () -> Unit,
    onExitRightToContent: () -> Unit,
    onLogout: () -> Unit,
    showPowerButton: Boolean = false,
    onOpenPowerMenu: () -> Unit = {},
    showYouTubeButton: Boolean = true,
    showAppsButton: Boolean = false,
    showWeatherButton: Boolean = true,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .width(sidebarWidth)
            .fillMaxHeight()
            .zIndex(1f)
            .background(EstuaryColors.SidebarBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionRight) {
                        onExitRightToContent()
                        true
                    } else {
                        false
                    }
                }
                .padding(top = 14.dp)
        ) {
            // Pinned top user + brand header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Image(
                            painter = painterResource(Res.drawable.app_icon),
                            contentDescription = "SferaPlay",
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "SFERAPLAY",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "$sessionUsername @ $serverName",
                        color = EstuaryColors.TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(
                color = EstuaryColors.BorderSubtle,
                modifier = Modifier.padding(top = 8.dp)
            )

            // Scrollable menu items below pinned header
            val sidebarScrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .mouseVerticalScroll(sidebarScrollState)
                    .verticalScroll(sidebarScrollState)
                    .padding(top = 8.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {

        val nav = LocalAppStrings.current.nav

        SidebarItem(
            label = nav.home,
            icon = Icons.Default.Home,
            selected = currentRoute is AppRoute.Home,
            focusRequester = homeFocusRequester,
            onFocused = { onSidebarItemFocused(homeFocusRequester, SidebarPreviewTarget.Home) },
            onClick = { onNavigate(AppRoute.Home) }
        )

        val favoritesReq = remember { FocusRequester() }
        SidebarItem(
            label = nav.favorites,
            icon = Icons.Default.Star,
            selected = currentRoute is AppRoute.Favorites,
            focusRequester = favoritesReq,
            onFocused = { onSidebarItemFocused(favoritesReq, SidebarPreviewTarget.Favorites) },
            onClick = { onNavigate(AppRoute.Favorites) }
        )

        libraries.forEach { lib ->
            val req = remember(lib.id) { FocusRequester() }
            SidebarItem(
                label = lib.name,
                icon = iconForCollectionType(lib.collectionType),
                selected = currentRoute is AppRoute.Library && currentRoute.libraryId == lib.id,
                focusRequester = req,
                onFocused = {
                    onSidebarItemFocused(
                        req,
                        SidebarPreviewTarget.Library(lib.id, lib.name, lib.collectionType)
                    )
                },
                onClick = { onNavigate(AppRoute.Library(lib.id, lib.name, lib.collectionType)) }
            )
        }

        val searchReq = remember { FocusRequester() }
        SidebarItem(
            label = nav.search,
            icon = Icons.Default.Search,
            selected = currentRoute is AppRoute.Search,
            focusRequester = searchReq,
            onFocused = { onSidebarItemFocused(searchReq, SidebarPreviewTarget.Search) },
            onClick = { onNavigate(AppRoute.Search) }
        )

        if (voiceSearchSupported) {
            val voiceReq = remember { FocusRequester() }
            SidebarItem(
                label = if (isVoiceListening) nav.listening else nav.voiceControl,
                icon = Icons.Default.Mic,
                selected = isVoiceListening,
                focusRequester = voiceReq,
                onFocused = { onSidebarItemFocused(voiceReq, SidebarPreviewTarget.Voice) },
                onClick = onVoiceSearch
            )
        }

        val aiReq = remember { FocusRequester() }
        SidebarItem(
            label = nav.aiAssistant,
            icon = Icons.Default.AutoAwesome,
            selected = false,
            focusRequester = aiReq,
            onFocused = { onSidebarItemFocused(aiReq, SidebarPreviewTarget.AiAssistant) },
            onClick = onOpenAiAssistant
        )

        if (showYouTubeButton) {
            val ytReq = remember { FocusRequester() }
            SidebarItem(
                label = nav.youtube,
                icon = Icons.Default.SmartDisplay,
                selected = currentRoute is AppRoute.YouTube,
                focusRequester = ytReq,
                onFocused = { onSidebarItemFocused(ytReq, SidebarPreviewTarget.Search) },
                onClick = { onNavigate(AppRoute.YouTube) }
            )
        }

        if (showAppsButton) {
            val appsReq = remember { FocusRequester() }
            SidebarItem(
                label = nav.apps,
                icon = Icons.Default.Apps,
                selected = currentRoute is AppRoute.Apps,
                focusRequester = appsReq,
                onFocused = { onSidebarItemFocused(appsReq, SidebarPreviewTarget.Apps) },
                onClick = { onNavigate(AppRoute.Apps) }
            )
        }

        val filesReq = remember { FocusRequester() }
        SidebarItem(
            label = "Soubory",
            icon = Icons.Default.FolderOpen,
            selected = currentRoute is AppRoute.FileManager,
            focusRequester = filesReq,
            onFocused = { onSidebarItemFocused(filesReq, SidebarPreviewTarget.FileManager) },
            onClick = { onNavigate(AppRoute.FileManager) }
        )

        if (showWeatherButton) {
            val weatherReq = remember { FocusRequester() }
            SidebarItem(
                label = nav.weather,
                icon = Icons.Rounded.WbSunny,
                selected = currentRoute is AppRoute.Weather,
                focusRequester = weatherReq,
                onFocused = { onSidebarItemFocused(weatherReq, SidebarPreviewTarget.Weather) },
                onClick = { onNavigate(AppRoute.Weather) }
            )
        }

        Spacer(modifier = Modifier.weight(1f, fill = false))
        HorizontalDivider(
            color = EstuaryColors.BorderSubtle,
            modifier = Modifier.padding(vertical = 8.dp)
        )

        val logoutReq = remember { FocusRequester() }
        SidebarItem(
            label = nav.switchUser,
            icon = Icons.AutoMirrored.Filled.Logout,
            selected = false,
            focusRequester = logoutReq,
            onFocused = { onSidebarItemFocused(logoutReq, SidebarPreviewTarget.SwitchUser) },
            onClick = onLogout
        )

        if (showPowerButton) {
            val powerReq = remember { FocusRequester() }
            SidebarItem(
                label = nav.power,
                icon = Icons.Default.PowerSettingsNew,
                selected = false,
                focusRequester = powerReq,
                onFocused = { onSidebarItemFocused(powerReq, SidebarPreviewTarget.Settings) },
                onClick = onOpenPowerMenu
            )
        }

                val settingsReq = remember { FocusRequester() }
                SidebarItem(
                    label = nav.settings,
                    icon = Icons.Default.Settings,
                    selected = currentRoute is AppRoute.Settings,
                    focusRequester = settingsReq,
                    badgeText = downloadBadgeText,
                    onFocused = { onSidebarItemFocused(settingsReq, SidebarPreviewTarget.Settings) },
                    onClick = { onNavigate(AppRoute.Settings) }
                )
            }
        }
    }
}

@Composable
private fun SidebarItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    onClick: () -> Unit
) {
    var hasFocus by remember { mutableStateOf(false) }
    val bgBrush = when {
        hasFocus -> Brush.horizontalGradient(
            listOf(EstuaryColors.AccentGradientStart, EstuaryColors.AccentGradientEnd)
        )
        selected -> Brush.horizontalGradient(
            listOf(EstuaryColors.Accent.copy(alpha = 0.30f), EstuaryColors.Accent.copy(alpha = 0.14f))
        )
        else -> Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 1.dp)
            .focusRequester(focusRequester)
            .onFocusChanged {
                val focusedNow = it.isFocused || it.hasFocus
                hasFocus = focusedNow
                if (focusedNow) onFocused()
            }
            .clip(EstuaryShapes.RowItem)
            .background(bgBrush, EstuaryShapes.RowItem)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (hasFocus || selected) Color.White else EstuaryColors.TextSecondary,
            modifier = Modifier.size(21.dp)
        )
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = if (hasFocus || selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (hasFocus || selected) Color.White else EstuaryColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!badgeText.isNullOrBlank()) {
            Text(
                text = badgeText,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                modifier = Modifier
                    .clip(EstuaryShapes.Chip)
                    .background(EstuaryColors.Accent.copy(alpha = 0.85f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
    }
}

private data class BottomNavTab(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val badgeText: String? = null,
    val onClick: () -> Unit
)

@Composable
private fun EstuaryBottomNavigation(
    currentRoute: AppRoute,
    libraries: List<EmbyItem>,
    voiceSearchSupported: Boolean,
    isVoiceListening: Boolean,
    downloadBadgeText: String? = null,
    showAppsButton: Boolean = false,
    showWeatherButton: Boolean = true,
    onNavigate: (AppRoute) -> Unit,
    onOpenAiAssistant: () -> Unit,
    onVoiceSearch: () -> Unit,
    onLogout: () -> Unit
) {
    val nav = LocalAppStrings.current.nav
    val tabs = buildList {
        add(
            BottomNavTab(
                id = "home",
                label = nav.home,
                icon = Icons.Default.Home,
                selected = currentRoute is AppRoute.Home,
                onClick = { onNavigate(AppRoute.Home) }
            )
        )
        add(
            BottomNavTab(
                id = "favorites",
                label = nav.favorites,
                icon = Icons.Default.Star,
                selected = currentRoute is AppRoute.Favorites,
                onClick = { onNavigate(AppRoute.Favorites) }
            )
        )
        libraries.forEach { lib ->
            add(
                BottomNavTab(
                    id = "lib-${lib.id}",
                    label = lib.name,
                    icon = iconForCollectionType(lib.collectionType),
                    selected = currentRoute is AppRoute.Library && currentRoute.libraryId == lib.id,
                    onClick = { onNavigate(AppRoute.Library(lib.id, lib.name, lib.collectionType)) }
                )
            )
        }
        if (showAppsButton) {
            add(
                BottomNavTab(
                    id = "apps",
                    label = nav.apps,
                    icon = Icons.Default.Apps,
                    selected = currentRoute is AppRoute.Apps,
                    onClick = { onNavigate(AppRoute.Apps) }
                )
            )
        }
        add(
            BottomNavTab(
                id = "files",
                label = "Soubory",
                icon = Icons.Default.FolderOpen,
                selected = currentRoute is AppRoute.FileManager,
                onClick = { onNavigate(AppRoute.FileManager) }
            )
        )
        if (showWeatherButton) {
            add(
                BottomNavTab(
                    id = "weather",
                    label = nav.weather,
                    icon = Icons.Rounded.WbSunny,
                    selected = currentRoute is AppRoute.Weather,
                    onClick = { onNavigate(AppRoute.Weather) }
                )
            )
        }
        add(
            BottomNavTab(
                id = "search",
                label = nav.search,
                icon = Icons.Default.Search,
                selected = currentRoute is AppRoute.Search,
                onClick = { onNavigate(AppRoute.Search) }
            )
        )
        if (voiceSearchSupported) {
            add(
                BottomNavTab(
                    id = "voice",
                    label = if (isVoiceListening) nav.listeningShort else nav.voiceShort,
                    icon = Icons.Default.Mic,
                    selected = isVoiceListening,
                    onClick = onVoiceSearch
                )
            )
        }
        add(
            BottomNavTab(
                id = "ai",
                label = nav.aiAssistant,
                icon = Icons.Default.AutoAwesome,
                selected = false,
                onClick = onOpenAiAssistant
            )
        )
        add(
            BottomNavTab(
                id = "logout",
                label = nav.userShort,
                icon = Icons.AutoMirrored.Filled.Logout,
                selected = false,
                onClick = onLogout
            )
        )
        add(
            BottomNavTab(
                id = "settings",
                label = nav.settings,
                icon = Icons.Default.Settings,
                selected = currentRoute is AppRoute.Settings,
                badgeText = downloadBadgeText,
                onClick = { onNavigate(AppRoute.Settings) }
            )
        )
    }

    Surface(
        color = EstuaryColors.SidebarBackground,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            HorizontalDivider(color = EstuaryColors.BorderSubtle)
            val navListState = rememberLazyListState()
            HorizontalScrollRowContainer(
                state = navListState,
                arrowSize = 26.dp,
                horizontalInset = 2.dp,
                showArrowsWhenIdleOnDesktop = false,
                modifier = Modifier.fillMaxWidth()
            ) {
                LazyRow(
                    state = navListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                items(tabs, key = { it.id }) { tab ->
                    var hasFocus by remember { mutableStateOf(false) }
                    val bgColor = when {
                        hasFocus -> EstuaryColors.Accent
                        tab.selected -> EstuaryColors.Accent.copy(alpha = 0.28f)
                        else -> Color.Transparent
                    }
                    val fgColor = if (hasFocus || tab.selected) Color.White else EstuaryColors.TextSecondary
                    Column(
                        modifier = Modifier
                            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
                            .clip(EstuaryShapes.Button)
                            .background(bgColor, EstuaryShapes.Button)
                            .estuaryFocusBorder(shape = EstuaryShapes.Button, scaleOnFocus = 1.03f)
                            .clickable(onClick = tab.onClick)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = if (tab.selected && !hasFocus) EstuaryColors.AccentBright else fgColor,
                                modifier = Modifier.size(20.dp)
                            )
                            if (!tab.badgeText.isNullOrBlank()) {
                                Text(
                                    text = tab.badgeText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .clip(EstuaryShapes.Chip)
                                        .background(EstuaryColors.Accent.copy(alpha = 0.9f))
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Text(
                            text = tab.label,
                            fontSize = 11.sp,
                            fontWeight = if (tab.selected || hasFocus) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (tab.selected && !hasFocus) EstuaryColors.AccentBright else fgColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            }
        }
    }
}

private fun iconForCollectionType(type: String?): ImageVector = when (type?.lowercase()) {
    "movies" -> Icons.Default.Movie
    "tvshows" -> Icons.Default.Tv
    "music" -> Icons.Default.MusicNote
    else -> Icons.Default.Folder
}

@Composable
private fun EstuaryBackdrop(
    session: ServerSession,
    apiClient: EmbyApiClient,
    focusedItemFlow: StateFlow<EmbyItem?>,
    fallbackItem: EmbyItem?
) {
    val liveFocusedItem by focusedItemFlow.collectAsState()
    val focusedItem = liveFocusedItem ?: fallbackItem
    val targetUrl = remember(session.serverUrl, session.userId, focusedItem?.id) {
        focusedItem?.let { apiClient.backdropImageUrl(session, it, maxWidth = 960) }
    }
    var settledUrl by remember { mutableStateOf(targetUrl) }
    LaunchedEffect(targetUrl) {
        if (targetUrl == null) {
            settledUrl = null
        } else if (settledUrl == null) {
            settledUrl = targetUrl
        } else {
            delay(320)
            settledUrl = targetUrl
        }
    }
    Crossfade(targetState = settledUrl, modifier = Modifier.fillMaxSize()) { url ->
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
