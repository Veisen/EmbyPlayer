package cz.embyplayer.system

import cz.embyplayer.i18n.AppStringsRegistry

actual object AppUpdateInstaller {
    actual fun getSupport(info: AppUpdateInfo): UpdateInstallSupport =
        UpdateInstallSupport(
            supported = false,
            note = AppStringsRegistry.current.update.androidNote
        )

    actual suspend fun downloadAndInstall(
        info: AppUpdateInfo,
        onProgress: (progress: Float?, status: String) -> Unit
    ): Result<String> = Result.failure(UnsupportedOperationException(AppStringsRegistry.current.update.androidNote))
}
