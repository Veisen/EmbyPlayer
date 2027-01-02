package cz.sferaplay.system

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.StateFlow

@Immutable
data class InstalledTvApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val isTvApp: Boolean,
    val isSystemApp: Boolean
)

@Immutable
data class TvLauncherState(
    val isSupported: Boolean = false,
    val isLauncherAliasEnabled: Boolean = false,
    val isDefaultLauncher: Boolean = false,
    val hasHomeRole: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val stockLauncherPackage: String = "com.google.android.tvlauncher",
    val stockLauncherInstalled: Boolean = false,
    val stockLauncherEnabled: Boolean = false,
    val apps: List<InstalledTvApp> = emptyList(),
    val isLoading: Boolean = false
) {
    val isOverrideActive: Boolean
        get() = isDefaultLauncher || (isLauncherAliasEnabled && isAccessibilityEnabled)
}

expect object TvAppsLauncher {
    val state: StateFlow<TvLauncherState>

    fun refreshApps()
    fun refreshStatus()
    fun launchApp(packageName: String, activityName: String? = null): Boolean
    fun openAppDetails(packageName: String): Boolean
    fun uninstallApp(packageName: String): Boolean
    fun setLauncherModeEnabled(enabled: Boolean): Boolean
    fun openHomeSettings(): Boolean
    fun openAccessibilitySettings(): Boolean
    fun openSystemSettings(): Boolean
    fun openOtherLauncher(): Boolean
    suspend fun loadBannerBytes(app: InstalledTvApp): ByteArray?
    suspend fun loadIconBytes(app: InstalledTvApp): ByteArray?
}
