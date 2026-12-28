package cz.embyplayer.system

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

actual object TvAppsLauncher {
    private val _state = MutableStateFlow(TvLauncherState(isSupported = false))
    actual val state: StateFlow<TvLauncherState> = _state.asStateFlow()

    actual fun refreshApps() = Unit
    actual fun refreshStatus() = Unit
    actual fun launchApp(packageName: String, activityName: String?): Boolean = false
    actual fun openAppDetails(packageName: String): Boolean = false
    actual fun uninstallApp(packageName: String): Boolean = false
    actual fun setLauncherModeEnabled(enabled: Boolean): Boolean = false
    actual fun openHomeSettings(): Boolean = false
    actual fun openAccessibilitySettings(): Boolean = false
    actual fun openSystemSettings(): Boolean = false
    actual fun openOtherLauncher(): Boolean = false
    actual suspend fun loadBannerBytes(app: InstalledTvApp): ByteArray? = null
    actual suspend fun loadIconBytes(app: InstalledTvApp): ByteArray? = null
}
