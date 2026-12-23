package cz.embyplayer.system

import androidx.compose.runtime.Immutable

@Immutable
data class UpdateInstallSupport(
    val supported: Boolean,
    val buttonLabel: String = "Stáhnout a nainstalovat",
    val note: String? = null
)

expect object AppUpdateInstaller {
    fun getSupport(info: AppUpdateInfo): UpdateInstallSupport

    suspend fun downloadAndInstall(
        info: AppUpdateInfo,
        onProgress: (progress: Float?, status: String) -> Unit
    ): Result<String>
}
