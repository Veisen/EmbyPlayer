package cz.embyplayer.system

actual object AppUpdateInstaller {
    actual fun getSupport(info: AppUpdateInfo): UpdateInstallSupport =
        UpdateInstallSupport(
            supported = false,
            note = "Na Androidu stáhněte nový APK balíček z odkazu níže."
        )

    actual suspend fun downloadAndInstall(
        info: AppUpdateInfo,
        onProgress: (progress: Float?, status: String) -> Unit
    ): Result<String> = Result.failure(UnsupportedOperationException("Automatická instalace není na Androidu podporována."))
}
