package cz.sferaplay

import android.Manifest
import android.app.PictureInPictureParams
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Rational
import android.view.Display
import android.view.InputDevice
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import cz.sferaplay.emby.EmbyApiClient
import cz.sferaplay.model.PlatformKind
import cz.sferaplay.model.RemoteActionKind
import cz.sferaplay.state.AppRoute
import cz.sferaplay.state.SferaAppViewModel
import cz.sferaplay.files.FileManagerPlatform
import cz.sferaplay.system.AppUpdateInstaller
import cz.sferaplay.system.LocalAdbControl
import cz.sferaplay.system.RemoteKeyMapper
import cz.sferaplay.system.TvAppsLauncher
import cz.sferaplay.ui.SferaApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.abs

class MainActivity : ComponentActivity() {

    private lateinit var playerController: AndroidExoPlayerController
    private lateinit var voiceSearchController: AndroidVoiceSearchController
    private lateinit var offlineDownloadStorage: AndroidOfflineDownloadStorage
    private lateinit var viewModel: SferaAppViewModel
    private lateinit var displayManager: DisplayManager
    private lateinit var inputManager: InputManager
    private var isCarEnvironment: Boolean = false
    private var composeInputModeManager: InputModeManager? = null
    private var composeDirectionalHandler: ((FocusDirection) -> Boolean)? = null
    private var currentPreferredDisplayModeId: Int = 0
    private var hasHardwareKeyboard by mutableStateOf(false)
    private var isSleepServiceEnabled by mutableStateOf(false)
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* handled gracefully by AndroidOfflineDownloadStorage */ }
    private val openDownloadTreeLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (::offlineDownloadStorage.isInitialized) {
            offlineDownloadStorage.handlePickedTreeUri(uri)
        }
    }
    private val assistantRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        RemoteKeyMapper.refreshStatus()
    }

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppUpdateInstaller.configure(applicationContext) { file ->
            FileProvider.getUriForFile(applicationContext, "cz.sferaplay.fileprovider", file)
        }
        FileManagerPlatform.configure(applicationContext) { file ->
            FileProvider.getUriForFile(applicationContext, "cz.sferaplay.fileprovider", file)
        }
        TvAppsLauncher.configure(applicationContext) { ctx ->
            SferaSleepAccessibilityService.isEnabled(ctx)
        }
        LocalAdbControl.configure(applicationContext)
        RemoteKeyMapper.configure(
            context = applicationContext,
            isAccessibilityEnabled = { ctx -> SferaSleepAccessibilityService.isEnabled(ctx) },
            onLaunchAssistantRoleIntent = { roleIntent ->
                runCatching { assistantRoleLauncher.launch(roleIntent) }
            }
        )
        enableEdgeToEdge()
        isSleepServiceEnabled = SferaSleepAccessibilityService.isEnabled(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        applyImmersiveSystemBars(isPlayingVideo = false)

        displayManager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        inputManager = getSystemService(Context.INPUT_SERVICE) as InputManager
        hasHardwareKeyboard = detectHardwareKeyboard()
        val uiModeManager = getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
        val uiModeType = uiModeManager.currentModeType
        isCarEnvironment = packageManager.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE) ||
            uiModeType == Configuration.UI_MODE_TYPE_CAR

        val platformKind = when {
            isCarEnvironment -> PlatformKind.ANDROID_AUTO
            uiModeType == Configuration.UI_MODE_TYPE_TELEVISION -> PlatformKind.ANDROID_TV
            resources.configuration.smallestScreenWidthDp >= 600 -> PlatformKind.ANDROID_TABLET
            else -> PlatformKind.ANDROID_PHONE
        }

        playerController = AndroidExoPlayerController(applicationContext)
        voiceSearchController = AndroidVoiceSearchController(this)
        offlineDownloadStorage = AndroidOfflineDownloadStorage(
            context = applicationContext,
            onEnsureNotificationPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    runCatching {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            },
            onLaunchDirectoryPicker = {
                runCatching {
                    openDownloadTreeLauncher.launch(null)
                }.onFailure { err ->
                    offlineDownloadStorage.handlePickerUnavailable(err)
                }
            }
        )
        viewModel = SferaAppViewModel(
            apiClient = EmbyApiClient(),
            storage = AndroidPreferencesStorage(applicationContext),
            playerController = playerController,
            platformKind = platformKind,
            cacheStorage = AndroidLibraryCacheStorage(applicationContext),
            voiceSearchController = voiceSearchController,
            downloadStorage = offlineDownloadStorage
        )

        if (platformKind == PlatformKind.ANDROID_TV || TvLauncherPublisher.isAndroidTv(applicationContext)) {
            viewModel.onHomeDataUpdated = { session, libs, sections ->
                lifecycleScope.launch(Dispatchers.IO) {
                    TvLauncherPublisher.syncFromHome(
                        context = applicationContext,
                        apiClient = viewModel.apiClient,
                        session = session,
                        libraries = libs,
                        sections = sections
                    )
                }
            }
            viewModel.onLoggedOut = {
                lifecycleScope.launch(Dispatchers.IO) {
                    TvLauncherPublisher.clear(applicationContext)
                }
            }
            TvLauncherSyncWorker.schedulePeriodic(applicationContext)
        }

        handleIncomingIntent(intent)

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (!viewModel.navigateBack()) {
                        val actingAsHome = TvAppsLauncher.state.value.isOverrideActive ||
                            TvAppsLauncher.state.value.isDefaultLauncher ||
                            intent?.hasCategory(Intent.CATEGORY_HOME) == true
                        if (actingAsHome) {
                            // Keep launcher alive when pressing Back on the home screen.
                            return
                        }
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        )

        setContent {
            val activePlayer by playerController.activePlayerFlow.collectAsState()
            val playerUiState by playerController.state.collectAsState()
            val appUiState by viewModel.uiState.collectAsState()

            DisposableEffect(Unit) {
                refreshActiveDisplayModeLabel()
                val listener = object : DisplayManager.DisplayListener {
                    override fun onDisplayAdded(displayId: Int) = Unit
                    override fun onDisplayRemoved(displayId: Int) = Unit
                    override fun onDisplayChanged(displayId: Int) {
                        if (displayId == Display.DEFAULT_DISPLAY) {
                            refreshActiveDisplayModeLabel()
                        }
                    }
                }
                displayManager.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
                val inputListener = object : InputManager.InputDeviceListener {
                    override fun onInputDeviceAdded(deviceId: Int) {
                        hasHardwareKeyboard = detectHardwareKeyboard()
                    }
                    override fun onInputDeviceRemoved(deviceId: Int) {
                        hasHardwareKeyboard = detectHardwareKeyboard()
                    }
                    override fun onInputDeviceChanged(deviceId: Int) {
                        hasHardwareKeyboard = detectHardwareKeyboard()
                    }
                }
                inputManager.registerInputDeviceListener(inputListener, Handler(Looper.getMainLooper()))
                onDispose {
                    displayManager.unregisterDisplayListener(listener)
                    inputManager.unregisterInputDeviceListener(inputListener)
                }
            }

            LaunchedEffect(playerUiState.isActive) {
                applyImmersiveSystemBars(isPlayingVideo = playerUiState.isActive)
            }

            LaunchedEffect(
                playerUiState.isActive,
                playerUiState.videoWidth,
                playerUiState.videoHeight,
                playerUiState.videoFrameRate,
                playerUiState.isHdrVideo,
                appUiState.playbackSettings.autoSwitchDisplayMode
            ) {
                applyPreferredDisplayMode(
                    isPlayingVideo = playerUiState.isActive,
                    autoSwitchEnabled = appUiState.playbackSettings.autoSwitchDisplayMode,
                    videoWidth = playerUiState.videoWidth,
                    videoHeight = playerUiState.videoHeight,
                    videoFrameRate = playerUiState.videoFrameRate,
                    isHdr = playerUiState.isHdrVideo
                )
            }

            if (isCarEnvironment) {
                LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
                    playerController.pause()
                }
            }
            LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                val inPip = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N && isInPictureInPictureMode
                playerController.onHostStopped(isInPictureInPictureMode = inPip)
            }
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                playerController.onHostResumed()
            }

            SferaApp(
                viewModel = viewModel,
                hasHardwareKeyboard = hasHardwareKeyboard,
                platformSleepPermissionEnabled = if (isCarEnvironment) null else isSleepServiceEnabled,
                onDisplaySleepChanged = { asleep ->
                    if (!isCarEnvironment) {
                        runOnUiThread {
                            window.attributes = window.attributes.apply {
                                screenBrightness = if (asleep) 0.0f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                            }
                        }
                    }
                },
                onTriggerPlatformSleep = {
                    if (isCarEnvironment) false else SferaSleepAccessibilityService.lockScreenNow()
                },
                onOpenPlatformSleepSettings = {
                    if (!isCarEnvironment) {
                        SferaSleepAccessibilityService.openAccessibilitySettings(this@MainActivity)
                    }
                },
                videoSurface = { modifier ->
                    AndroidView(
                        modifier = modifier,
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                keepScreenOn = playerUiState.isPlaying
                                isFocusable = false
                                isFocusableInTouchMode = false
                                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                                player = activePlayer
                            }
                        },
                        update = { view ->
                            if (view.player !== activePlayer) {
                                view.player = activePlayer
                            }
                            view.keepScreenOn = playerUiState.isPlaying
                            val settings = appUiState.playbackSettings
                            val fgColor = when (settings.subtitleTextColor.uppercase()) {
                                "YELLOW" -> AndroidColor.parseColor("#FFFFE066")
                                "CYAN" -> AndroidColor.parseColor("#FF7AE7FF")
                                else -> AndroidColor.WHITE
                            }
                            val bgAlpha = (settings.subtitleBackgroundOpacity.coerceIn(0f, 1f) * 255).toInt()
                            val bgColor = AndroidColor.argb(bgAlpha, 0, 0, 0)
                            val edgeType = if (bgAlpha < 30) {
                                CaptionStyleCompat.EDGE_TYPE_OUTLINE
                            } else {
                                CaptionStyleCompat.EDGE_TYPE_NONE
                            }
                            view.subtitleView?.apply {
                                setApplyEmbeddedStyles(false)
                                setApplyEmbeddedFontSizes(false)
                                setFractionalTextSize(
                                    SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * settings.subtitleFontScale.coerceIn(0.6f, 2.0f)
                                )
                                setStyle(
                                    CaptionStyleCompat(
                                        fgColor,
                                        bgColor,
                                        AndroidColor.TRANSPARENT,
                                        edgeType,
                                        AndroidColor.BLACK,
                                        null
                                    )
                                )
                            }
                        }
                    )
                },
                onFocusEnvironment = { _, imm ->
                    composeInputModeManager = imm
                },
                onRegisterDirectionalHandler = { handler ->
                    composeDirectionalHandler = handler
                }
            )
        }
    }

    private fun currentDisplay(): Display? =
        displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: window.decorView.display

    private fun formatDisplayMode(mode: Display.Mode): String {
        val roundedHz = (mode.refreshRate * 100f).toInt() / 100.0
        return "${mode.physicalWidth}×${mode.physicalHeight}@${roundedHz}Hz"
    }

    private fun refreshActiveDisplayModeLabel() {
        val mode = currentDisplay()?.mode ?: return
        playerController.updateDisplayModeLabel(formatDisplayMode(mode))
    }

    private fun applyPreferredDisplayMode(
        isPlayingVideo: Boolean,
        autoSwitchEnabled: Boolean,
        videoWidth: Int,
        videoHeight: Int,
        videoFrameRate: Float,
        isHdr: Boolean
    ) {
        if (!isPlayingVideo || !autoSwitchEnabled || videoWidth <= 0 || videoHeight <= 0) {
            if (currentPreferredDisplayModeId != 0) {
                currentPreferredDisplayModeId = 0
                window.attributes = window.attributes.apply { preferredDisplayModeId = 0 }
                Log.i("EmbyDisplayMode", "Restored default display mode (preferredDisplayModeId=0)")
            }
            refreshActiveDisplayModeLabel()
            return
        }

        val display = currentDisplay() ?: return
        val supported = display.supportedModes.toList()
        if (supported.isEmpty()) return
        val activeMode = display.mode
        val bestMode = selectBestDisplayMode(
            supportedModes = supported,
            activeMode = activeMode,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            videoFrameRate = videoFrameRate,
            isHdr = isHdr
        ) ?: return

        if (currentPreferredDisplayModeId != bestMode.modeId) {
            currentPreferredDisplayModeId = bestMode.modeId
            window.attributes = window.attributes.apply {
                preferredDisplayModeId = bestMode.modeId
            }
            Log.i(
                "EmbyDisplayMode",
                "Requested display mode ${bestMode.modeId} (${formatDisplayMode(bestMode)}) for video ${videoWidth}x${videoHeight}@${videoFrameRate}fps hdr=$isHdr"
            )
        }
        refreshActiveDisplayModeLabel()
    }

    private fun selectBestDisplayMode(
        supportedModes: List<Display.Mode>,
        activeMode: Display.Mode,
        videoWidth: Int,
        videoHeight: Int,
        videoFrameRate: Float,
        isHdr: Boolean
    ): Display.Mode? {
        val resolutions = supportedModes
            .map { it.physicalWidth to it.physicalHeight }
            .distinct()

        val targetResolution: Pair<Int, Int> = when {
            videoWidth >= 3000 || videoHeight >= 1800 -> {
                resolutions.filter { (w, _) -> w >= 3000 }
                    .minByOrNull { (w, h) -> w * h }
                    ?: resolutions.maxByOrNull { (w, h) -> w * h }
            }
            videoWidth >= 1400 || videoHeight >= 900 -> {
                resolutions.firstOrNull { (w, h) -> w in 1800..2560 && h in 900..1440 }
                    ?: resolutions.filter { (w, h) -> w >= 1400 && h >= 800 }
                        .minByOrNull { (w, h) -> w * h }
                    ?: resolutions.maxByOrNull { (w, h) -> w * h }
            }
            videoWidth >= 960 || videoHeight >= 600 -> {
                resolutions.firstOrNull { (w, h) -> w in 1200..1600 && h in 650..900 }
                    ?: resolutions.filter { (w, h) -> w >= 960 && h >= 600 }
                        .minByOrNull { (w, h) -> w * h }
                    ?: resolutions.minByOrNull { (w, h) -> w * h }
            }
            else -> {
                resolutions.filter { (w, h) -> w in 640..960 && h in 480..600 }
                    .maxByOrNull { (w, h) -> w * h }
                    ?: resolutions.minByOrNull { (w, h) -> w * h }
            }
        } ?: return null

        val resolutionModes = supportedModes.filter {
            it.physicalWidth == targetResolution.first && it.physicalHeight == targetResolution.second
        }
        if (resolutionModes.isEmpty()) return null

        val hdrFiltered = if (isHdr && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            resolutionModes.filter { it.supportedHdrTypes.isNotEmpty() }.ifEmpty { resolutionModes }
        } else {
            resolutionModes
        }

        if (videoFrameRate > 0f) {
            return hdrFiltered.minWithOrNull(
                compareBy<Display.Mode>(
                    { mode ->
                        val hz = mode.refreshRate
                        val exactDiff = abs(hz - videoFrameRate)
                        val mult2Diff = abs(hz - videoFrameRate * 2f)
                        val mult25Diff = abs(hz - videoFrameRate * 2.5f)
                        val mult3Diff = abs(hz - videoFrameRate * 3f)
                        when {
                            exactDiff <= 0.15f -> 0
                            mult2Diff <= 0.25f || mult25Diff <= 0.25f || mult3Diff <= 0.25f -> 1
                            else -> 2
                        }
                    },
                    { mode ->
                        val hz = mode.refreshRate
                        minOf(
                            abs(hz - videoFrameRate),
                            abs(hz - videoFrameRate * 2f),
                            abs(hz - videoFrameRate * 2.5f),
                            abs(hz - videoFrameRate * 3f)
                        )
                    },
                    { mode ->
                        if (isHdr &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                            mode.supportedHdrTypes.contains(Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION)
                        ) 0 else 1
                    },
                    { mode -> -mode.refreshRate }
                )
            )
        }

        return hdrFiltered.minByOrNull { mode -> abs(mode.refreshRate - activeMode.refreshRate) }
            ?: hdrFiltered.first()
    }

    private fun detectHardwareKeyboard(config: Configuration = resources.configuration): Boolean {
        val hasRealAlphabeticKeyboard = InputDevice.getDeviceIds().any { id ->
            val dev = InputDevice.getDevice(id) ?: return@any false
            if (dev.isVirtual) return@any false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !dev.isExternal) return@any false
            val isAlphabetic = dev.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC &&
                (dev.sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD
            if (!isAlphabetic) return@any false
            val n = dev.name.lowercase()
            !n.contains("mic") && !n.contains("remote") && !n.contains("rcu") && !n.contains("keypad")
        }
        if (hasRealAlphabeticKeyboard) return true
        val isTv = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            config.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION
        return !isTv &&
            config.keyboard == Configuration.KEYBOARD_QWERTY &&
            config.hardKeyboardHidden == Configuration.HARDKEYBOARDHIDDEN_NO
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME) && ::viewModel.isInitialized) {
            viewModel.goHomeFromLauncher()
            return
        }
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val remoteAction = intent.getStringExtra(EXTRA_REMOTE_ACTION)
        if (!remoteAction.isNullOrBlank() && ::viewModel.isInitialized) {
            val targetPkg = intent.getStringExtra(EXTRA_REMOTE_TARGET_PKG)
            viewModel.executeRemoteAction(remoteAction, targetPkg)
            return
        }
        val act = intent.action
        if ((act == Intent.ACTION_ASSIST || act == "android.intent.action.VOICE_COMMAND") && ::viewModel.isInitialized) {
            viewModel.executeRemoteAction(RemoteActionKind.VOICE_SEARCH.id, null)
            return
        }
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (!data.scheme.equals("sferaplay", ignoreCase = true)) return
        val action = data.host?.lowercase().orEmpty()
        val itemId = data.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() }
        if (action == "play" && itemId != null) {
            val resume = data.getQueryParameter("resume")?.toBooleanStrictOrNull() ?: true
            viewModel.handleDeepLink(action = "play", itemId = itemId, resume = resume)
        } else if (action == "detail" && itemId != null) {
            viewModel.handleDeepLink(action = "detail", itemId = itemId, resume = false)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        hasHardwareKeyboard = detectHardwareKeyboard(newConfig)
    }

    override fun onResume() {
        super.onResume()
        TvAppsLauncher.clearStockLauncherBypass(this)
        TvAppsLauncher.refreshStatus()
        RemoteKeyMapper.refreshStatus()
        RemoteKeyMapper.refreshConnectedDevices()
        RemoteKeyMapper.setForegroundActive(true) { actionId, targetPkg ->
            if (::viewModel.isInitialized) {
                viewModel.executeRemoteAction(actionId, targetPkg)
            } else {
                false
            }
        }
        isSleepServiceEnabled = SferaSleepAccessibilityService.isEnabled(this)
        val isPlaying = if (::playerController.isInitialized) playerController.state.value.isActive else false
        applyImmersiveSystemBars(isPlayingVideo = isPlaying)
    }

    override fun onPause() {
        RemoteKeyMapper.setForegroundActive(false)
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            val isPlaying = if (::playerController.isInitialized) playerController.state.value.isActive else false
            applyImmersiveSystemBars(isPlayingVideo = isPlaying)
        }
    }

    private fun applyImmersiveSystemBars(isPlayingVideo: Boolean) {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (isPlayingVideo) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.statusBars())
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode !in setOf(
                KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent.KEYCODE_VOLUME_MUTE,
                KeyEvent.KEYCODE_POWER,
                KeyEvent.KEYCODE_SLEEP,
                KeyEvent.KEYCODE_TV_POWER
            ) && viewModel.screensaverBackIntercept?.invoke() == true
        ) {
            return true
        }
        if (keyCode in setOf(
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_CENTER
            )
        ) {
            composeInputModeManager?.requestInputMode(InputMode.Keyboard)
        }

        if (RemoteKeyMapper.state.value.isCapturingKey) {
            if (event?.repeatCount == 0 && RemoteKeyMapper.onKeyCaptured(keyCode, event.device)) {
                return true
            }
        } else {
            val deviceDescriptor = event?.device?.takeUnless { it.isVirtual }?.let {
                RemoteKeyMapper.stableDeviceDescriptor(it)
            }
            val customMapping = RemoteKeyMapper.findMapping(keyCode, deviceDescriptor)
            if (customMapping != null) {
                val kind = RemoteActionKind.fromId(customMapping.actionId)
                if (kind == RemoteActionKind.LOCK_SCREEN) {
                    if (SferaSleepAccessibilityService.lockScreenNow()) return true
                } else if (kind != RemoteActionKind.DEFAULT) {
                    if (viewModel.executeRemoteAction(customMapping.actionId, customMapping.targetPackageName)) {
                        return true
                    }
                }
            }
        }
        if (keyCode == KeyEvent.KEYCODE_HOME) {
            viewModel.goHomeFromLauncher()
            return true
        }
        if (viewModel.uiState.value.session != null &&
            (keyCode == KeyEvent.KEYCODE_SEARCH ||
                keyCode == KeyEvent.KEYCODE_VOICE_ASSIST ||
                keyCode == KeyEvent.KEYCODE_ASSIST)
        ) {
            if (viewModel.uiState.value.voiceSearchSupported) {
                viewModel.startVoiceSearch()
            } else {
                viewModel.navigateTo(AppRoute.Search)
            }
            return true
        }
        val handledBySuper = super.onKeyDown(keyCode, event)
        if (!handledBySuper) {
            if (viewModel.playerState.value.isActive) {
                when (keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_SPACE -> {
                        playerController.togglePlayPause()
                        return true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY -> {
                        playerController.resume()
                        return true
                    }
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        playerController.pause()
                        return true
                    }
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        playerController.seekBy(30_000L)
                        return true
                    }
                    KeyEvent.KEYCODE_MEDIA_REWIND -> {
                        playerController.seekBy(-10_000L)
                        return true
                    }
                    KeyEvent.KEYCODE_MEDIA_NEXT -> {
                        viewModel.playNextInQueue()
                        return true
                    }
                    KeyEvent.KEYCODE_MEDIA_STOP -> {
                        viewModel.navigateBack()
                        return true
                    }
                }
            }
            val fallbackDir = when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> FocusDirection.Up
                KeyEvent.KEYCODE_DPAD_DOWN -> FocusDirection.Down
                KeyEvent.KEYCODE_DPAD_LEFT -> FocusDirection.Left
                KeyEvent.KEYCODE_DPAD_RIGHT -> FocusDirection.Right
                else -> null
            }
            if (fallbackDir != null && composeDirectionalHandler?.invoke(fallbackDir) == true) {
                return true
            }
        }
        return handledBySuper
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val uiModeType = (getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType
        val isTv = uiModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        if (!isTv && !isCarEnvironment && ::playerController.isInitialized) {
            val ps = playerController.state.value
            if (ps.isActive && ps.isPlaying && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
                val aspect = if (ps.videoWidth > 0 && ps.videoHeight > 0) {
                    Rational(ps.videoWidth.coerceIn(1, 2390), ps.videoHeight.coerceIn(1, 1000))
                } else {
                    Rational(16, 9)
                }
                val safeAspect = aspect.toFloat().let { ratio ->
                    when {
                        ratio < 0.42f -> Rational(42, 100)
                        ratio > 2.38f -> Rational(238, 100)
                        else -> aspect
                    }
                }
                runCatching {
                    enterPictureInPictureMode(
                        PictureInPictureParams.Builder()
                            .setAspectRatio(safeAspect)
                            .build()
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        RemoteKeyMapper.setForegroundActive(false)
        TvAppsLauncher.release()
        if (::voiceSearchController.isInitialized) {
            voiceSearchController.cancelVoiceSearch()
        }
        playerController.releaseResources()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_REMOTE_ACTION = "cz.sferaplay.extra.REMOTE_ACTION"
        const val EXTRA_REMOTE_TARGET_PKG = "cz.sferaplay.extra.REMOTE_TARGET_PKG"
    }
}
