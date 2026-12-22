package cz.embyplayer.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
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
import kotlin.time.Duration.Companion.milliseconds

fun main() = application {
    val playerController = DesktopEmbeddedPlayerController()
    val voiceSearchController = DesktopVoiceSearchController()
    val viewModel = EmbyAppViewModel(
        apiClient = EmbyApiClient(),
        storage = DesktopPreferencesStorage(),
        playerController = playerController,
        platformKind = PlatformKind.DESKTOP,
        cacheStorage = DesktopLibraryCacheStorage(),
        voiceSearchController = voiceSearchController
    )
    val windowState = rememberWindowState(
        placement = WindowPlacement.Fullscreen,
        width = 1280.dp,
        height = 760.dp
    )
    fun toggleFullscreen() {
        windowState.placement = if (windowState.placement == WindowPlacement.Fullscreen) {
            WindowPlacement.Floating
        } else {
            WindowPlacement.Fullscreen
        }
    }
    var desktopInputModeManager: InputModeManager? = null
    var desktopDirectionalHandler: ((FocusDirection) -> Boolean)? = null

    Window(
        onCloseRequest = {
            voiceSearchController.cancelVoiceSearch()
            runBlocking {
                withTimeoutOrNull(1500.milliseconds) {
                    viewModel.flushPlaybackStopForShutdown()
                }
            }
            playerController.releaseResources()
            exitApplication()
        },
        state = windowState,
        title = "EmbyPlayer",
        icon = painterResource(Res.drawable.app_icon),
        onPreviewKeyEvent = { keyEvent ->
            if (keyEvent.type == KeyEventType.KeyDown) {
                if (keyEvent.key == Key.F11 || (keyEvent.key == Key.Enter && keyEvent.isAltPressed)) {
                    toggleFullscreen()
                    return@Window true
                }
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
                    desktopInputModeManager?.requestInputMode(InputMode.Keyboard)
                }
            }
            false
        },
        onKeyEvent = { keyEvent ->
            if (keyEvent.type == KeyEventType.KeyDown) {
                when (keyEvent.key) {
                    Key.DirectionUp -> desktopDirectionalHandler?.invoke(FocusDirection.Up) ?: false
                    Key.DirectionDown -> desktopDirectionalHandler?.invoke(FocusDirection.Down) ?: false
                    Key.DirectionLeft -> desktopDirectionalHandler?.invoke(FocusDirection.Left) ?: false
                    Key.DirectionRight -> desktopDirectionalHandler?.invoke(FocusDirection.Right) ?: false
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
        val videoFrame by playerController.videoFrameFlow.collectAsState()
        EmbyApp(
            viewModel = viewModel,
            videoSurface = { modifier ->
                Box(
                    modifier = modifier.background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    val frame = videoFrame
                    if (frame != null) {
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
                desktopInputModeManager = imm
            },
            onRegisterDirectionalHandler = { handler ->
                desktopDirectionalHandler = handler
            }
        )
    }
}
