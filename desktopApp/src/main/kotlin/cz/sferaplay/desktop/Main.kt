package cz.sferaplay.desktop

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
import cz.sferaplay.emby.EmbyApiClient
import cz.sferaplay.model.PlatformKind
import cz.sferaplay.state.SferaAppViewModel
import cz.sferaplay.ui.SferaApp
import sferaplay.shared.generated.resources.Res
import sferaplay.shared.generated.resources.app_icon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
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

private val KBD_HANDLER_REGEX = Regex("""\bkbd\b""")
private const val QWERTY_TOP_ROW_MASK = 0x03FF0000UL // KEY_Q (16) .. KEY_P (25)

private fun detectPhysicalKeyboardOnLinux(): Boolean {
    return runCatching {
        val f = File("/proc/bus/input/devices")
        if (!f.exists()) return@runCatching false
        f.readText().split("\n\n").any { block ->
            val lower = block.lowercase()
            if (lower.contains("sferaplay hdmi-cec") || lower.contains("consumer control")) {
                return@any false
            }
            val lines = lower.lineSequence().toList()
            val handlersLine = lines.firstOrNull { it.startsWith("h: handlers=") }.orEmpty()
            val hasKbd = KBD_HANDLER_REGEX.containsMatchIn(handlersLine)
            if (!hasKbd) return@any false

            val infoLine = lines.firstOrNull { it.startsWith("i: ") }.orEmpty()
            val isRealBus = infoLine.contains("bus=0003") ||
                infoLine.contains("bus=0005") ||
                infoLine.contains("bus=0011") ||
                infoLine.contains("bus=0018")
            if (!isRealBus) return@any false

            val keyBitmapLine = lines.firstOrNull { it.startsWith("b: key=") }
                ?.removePrefix("b: key=")
                ?.trim()
            val hasQwertyTopRow = keyBitmapLine
                ?.split(Regex("\\s+"))
                ?.lastOrNull()
                ?.takeLast(16)
                ?.toULongOrNull(16)
                ?.let { (it and QWERTY_TOP_ROW_MASK) == QWERTY_TOP_ROW_MASK }
                ?: false

            val evLine = lines.firstOrNull { it.startsWith("b: ev=") }.orEmpty()
            val nameLine = lines.firstOrNull { it.startsWith("n: name=") }.orEmpty()
            hasQwertyTopRow ||
                nameLine.contains("keyboard") ||
                evLine == "b: ev=120013" ||
                evLine == "b: ev=100013"
        }
    }.getOrDefault(false)
}

private fun startupLogFile(name: String): File {
    val home = System.getProperty("user.home").orEmpty().ifBlank { "." }
    val dir = File(home, ".sferaplay").apply { mkdirs() }
    return File(dir, name)
}

private fun writeStartupDiagnostic(name: String, message: String) {
    runCatching {
        val header = buildString {
            appendLine("=== SferaPlay ${java.time.Instant.now()} ===")
            appendLine("os=${System.getProperty("os.name")} arch=${System.getProperty("os.arch")} ver=${System.getProperty("os.version")}")
            appendLine("java=${System.getProperty("java.version")} vendor=${System.getProperty("java.vendor")}")
        }
        startupLogFile(name).writeText(header + message + "\n")
    }
}

private fun writeStartupCrashLog(source: String, throwable: Throwable) {
    val sw = java.io.StringWriter()
    throwable.printStackTrace(java.io.PrintWriter(sw))
    val details = "source=$source\n$sw"
    System.err.println("[SferaPlay crash] $details")
    writeStartupDiagnostic("startup-crash.log", details)
}

private fun installStartupCrashLogger() {
    writeStartupDiagnostic("startup-last.log", "Entered main()")
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        writeStartupCrashLog("thread:${thread.name}", throwable)
    }
}

fun main() {
    installStartupCrashLogger()
    try {
        application {
    val isWindows = remember {
        System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true)
    }
    val isKioskMode = remember {
        System.getenv("SFERAPLAY_KIOSK") == "1"
    }
    var hasHardwareKeyboard by remember(isWindows, isKioskMode) {
        mutableStateOf(if (isKioskMode) detectPhysicalKeyboardOnLinux() else true)
    }
    LaunchedEffect(isKioskMode) {
        if (!isKioskMode) return@LaunchedEffect
        while (true) {
            val detected = withContext(Dispatchers.IO) { detectPhysicalKeyboardOnLinux() }
            if (detected != hasHardwareKeyboard) {
                hasHardwareKeyboard = detected
            }
            delay(3_000.milliseconds)
        }
    }
    val prefsStorage = remember { DesktopPreferencesStorage() }
    val initialFullscreen = remember { if (isKioskMode) true else prefsStorage.loadStartFullscreenBlocking() }
    val playerController = remember { DesktopMediampPlayerController() }
    val voiceSearchController = remember { DesktopVoiceSearchController() }
    val downloadStorage = remember { DesktopOfflineDownloadStorage() }
    val systemControls = remember { LinuxSystemControls() }
    val sleepInhibitor = remember { DesktopSleepInhibitor() }
    val viewModel = remember {
        SferaAppViewModel(
            apiClient = EmbyApiClient(),
            storage = prefsStorage,
            playerController = playerController,
            platformKind = PlatformKind.DESKTOP,
            cacheStorage = DesktopLibraryCacheStorage(),
            voiceSearchController = voiceSearchController,
            downloadStorage = downloadStorage,
            systemControls = systemControls
        )
    }
    LaunchedEffect(playerController, sleepInhibitor) {
        playerController.state
            .map { it.isPlaying }
            .distinctUntilChanged()
            .collect { isPlaying ->
                sleepInhibitor.setActive(isPlaying)
            }
    }
    DisposableEffect(Unit) {
        onDispose { sleepInhibitor.release() }
    }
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
        sleepInhibitor.release()
        exitApplication()
    }

    Window(
        onCloseRequest = { shutdownAndExit() },
        state = windowState,
        title = "SferaPlay",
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
        SferaApp(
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
    } catch (t: Throwable) {
        writeStartupCrashLog("main", t)
        throw t
    }
}
