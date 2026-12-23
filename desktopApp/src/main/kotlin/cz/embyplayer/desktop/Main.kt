package cz.embyplayer.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import cz.embyplayer.emby.EmbyApiClient
import cz.embyplayer.model.PlatformKind
import cz.embyplayer.state.EmbyAppViewModel
import cz.embyplayer.ui.EmbyApp
import embyplayer.shared.generated.resources.Res
import embyplayer.shared.generated.resources.app_icon
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.painterResource
import org.openani.mediamp.mpv.compose.MpvMediampPlayerSurface
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.Window as AwtWindow
import java.awt.event.KeyEvent as AwtKeyEvent
import javax.swing.SwingUtilities
import kotlin.time.Duration.Companion.milliseconds

import java.io.File

private fun detectPhysicalKeyboardOnLinux(): Boolean {
    return runCatching {
        val f = File("/proc/bus/input/devices")
        if (!f.exists()) return@runCatching false
        f.readText().split("\n\n").any { block ->
            val lower = block.lowercase()
            if (lower.contains("embyplayer hdmi-cec")) return@any false
            val hasKbd = lower.contains("handlers=") && lower.contains("kbd")
            val isRealBus = lower.contains("bus=0003") || lower.contains("bus=0005") || lower.contains("bus=0011")
            val looksLikeKeyboard = lower.contains("keyboard") || lower.contains("ev=120013") || lower.contains("ev=100013")
            hasKbd && isRealBus && looksLikeKeyboard
        }
    }.getOrDefault(false)
}

fun main() = application {
    val isWindows = remember {
        System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true)
    }
    val isKioskMode = remember {
        System.getenv("EMBYPLAYER_KIOSK") == "1"
    }
    val hasHardwareKeyboard = remember(isWindows, isKioskMode) {
        if (isKioskMode) detectPhysicalKeyboardOnLinux() else true
    }
    val prefsStorage = remember { DesktopPreferencesStorage() }
    val initialFullscreen = remember { if (isKioskMode) true else prefsStorage.loadStartFullscreenBlocking() }
    val playerController = remember { DesktopMediampPlayerController() }
    val voiceSearchController = remember { DesktopVoiceSearchController() }
    val downloadStorage = remember { DesktopOfflineDownloadStorage() }
    val systemControls = remember { LinuxSystemControls() }
    val viewModel = EmbyAppViewModel(
        apiClient = EmbyApiClient(),
        storage = prefsStorage,
        playerController = playerController,
        platformKind = PlatformKind.DESKTOP,
        cacheStorage = DesktopLibraryCacheStorage(),
        voiceSearchController = voiceSearchController,
        downloadStorage = downloadStorage,
        systemControls = systemControls
    )
    var isFullscreen by remember { mutableStateOf(initialFullscreen) }
    var awtWindow by remember { mutableStateOf<AwtWindow?>(null) }
    val windowState = rememberWindowState(
        placement = if (isWindows || !initialFullscreen) WindowPlacement.Floating else WindowPlacement.Fullscreen,
        position = WindowPosition.Aligned(Alignment.Center),
        width = 1280.dp,
        height = 760.dp
    )
    fun setFullscreenMode(fullscreen: Boolean) {
        isFullscreen = fullscreen
        prefsStorage.saveStartFullscreenBlocking(fullscreen)
        if (isWindows) {
            awtWindow?.let { win ->
                SwingUtilities.invokeLater {
                    WindowsBorderlessFullscreen.setFullscreen(win, fullscreen)
                }
            }
        } else {
            windowState.placement = if (fullscreen) {
                WindowPlacement.Fullscreen
            } else {
                WindowPlacement.Floating
            }
        }
    }
    fun toggleFullscreen() {
        setFullscreenMode(!isFullscreen)
    }
    val focusBridge = remember {
        object {
            var inputModeManager: InputModeManager? = null
            var directionalHandler: ((FocusDirection) -> Boolean)? = null
            var isClosing: Boolean = false
        }
    }
    fun shutdownAndExit() {
        if (focusBridge.isClosing) return
        focusBridge.isClosing = true
        prefsStorage.saveStartFullscreenBlocking(isFullscreen)
        voiceSearchController.cancelVoiceSearch()
        runBlocking {
            withTimeoutOrNull(1500.milliseconds) {
                viewModel.flushPlaybackStopForShutdown()
            }
        }
        playerController.releaseResources()
        downloadStorage.release()
        exitApplication()
    }

    Window(
        onCloseRequest = { shutdownAndExit() },
        state = windowState,
        title = "EmbyPlayer",
        icon = painterResource(Res.drawable.app_icon),
        onPreviewKeyEvent = { keyEvent ->
            if (keyEvent.type == KeyEventType.KeyDown) {
                if (keyEvent.key in setOf(
                        Key.DirectionUp,
                        Key.DirectionDown,
                        Key.DirectionLeft,
                        Key.DirectionRight,
                        Key.DirectionCenter,
                        Key.Enter,
                        Key.Tab
                    )
                ) {
                    focusBridge.inputModeManager?.requestInputMode(InputMode.Keyboard)
                }
            }
            false
        },
        onKeyEvent = { keyEvent ->
            if (keyEvent.type == KeyEventType.KeyDown) {
                when (keyEvent.key) {
                    Key.DirectionUp -> focusBridge.directionalHandler?.invoke(FocusDirection.Up) ?: false
                    Key.DirectionDown -> focusBridge.directionalHandler?.invoke(FocusDirection.Down) ?: false
                    Key.DirectionLeft -> focusBridge.directionalHandler?.invoke(FocusDirection.Left) ?: false
                    Key.DirectionRight -> focusBridge.directionalHandler?.invoke(FocusDirection.Right) ?: false
                    Key.F2 -> {
                        if (viewModel.uiState.value.session != null && viewModel.uiState.value.voiceSearchSupported) {
                            viewModel.startVoiceSearch()
                            true
                        } else {
                            false
                        }
                    }
                    Key.Escape -> viewModel.navigateBack()
                    Key.Spacebar -> {
                        if (viewModel.playerState.value.isActive) {
                            playerController.togglePlayPause()
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            } else {
                false
            }
        }
    ) {
        LaunchedEffect(window, isWindows) {
            awtWindow = window
            if (isWindows && isFullscreen) {
                SwingUtilities.invokeLater {
                    WindowsBorderlessFullscreen.setFullscreen(window, true)
                }
            }
        }
        DisposableEffect(window) {
            val kfm = KeyboardFocusManager.getCurrentKeyboardFocusManager()
            var toggleHeld = false
            val dispatcher = KeyEventDispatcher { e ->
                val isForThisWindow = e.component === window ||
                    (e.component != null && SwingUtilities.getWindowAncestor(e.component) === window) ||
                    window.isFocused ||
                    window.isActive
                if (!isForThisWindow) return@KeyEventDispatcher false
                if (e.keyCode == AwtKeyEvent.VK_F4 && e.isAltDown) {
                    if (e.id == AwtKeyEvent.KEY_PRESSED) {
                        SwingUtilities.invokeLater { shutdownAndExit() }
                    }
                    return@KeyEventDispatcher true
                }
                val isToggleCombo = e.keyCode == AwtKeyEvent.VK_F11 ||
                    (e.keyCode == AwtKeyEvent.VK_ENTER && e.isAltDown)
                if (!isToggleCombo) return@KeyEventDispatcher false
                when (e.id) {
                    AwtKeyEvent.KEY_PRESSED -> {
                        if (!toggleHeld) {
                            toggleHeld = true
                            toggleFullscreen()
                        }
                        true
                    }
                    AwtKeyEvent.KEY_RELEASED -> {
                        toggleHeld = false
                        true
                    }
                    else -> true
                }
            }
            kfm.addKeyEventDispatcher(dispatcher)
            onDispose {
                kfm.removeKeyEventDispatcher(dispatcher)
            }
        }
        val mpvPlayer by playerController.activeMpvPlayer.collectAsState()
        val fallbackFrame by playerController.fallbackVideoFrameFlow.collectAsState()
        EmbyApp(
            viewModel = viewModel,
            hasHardwareKeyboard = hasHardwareKeyboard,
            isKioskMode = isKioskMode,
            isDesktopFullscreen = isFullscreen,
            onSetDesktopFullscreen = ::setFullscreenMode,
            videoSurface = { modifier ->
                Box(
                    modifier = modifier.background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    val activeMpv = mpvPlayer
                    val frame = fallbackFrame
                    if (activeMpv != null) {
                        MpvMediampPlayerSurface(
                            player = activeMpv,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (frame != null) {
                        Image(
                            bitmap = frame,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            },
            onFocusEnvironment = { _, imm ->
                focusBridge.inputModeManager = imm
            },
            onRegisterDirectionalHandler = { handler ->
                focusBridge.directionalHandler = handler
            }
        )
    }
}
