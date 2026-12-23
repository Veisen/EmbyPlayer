package cz.embyplayer

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import cz.embyplayer.emby.EmbyApiClient
import cz.embyplayer.emby.RemoteAuthHeaderStore
import java.util.concurrent.TimeUnit

class TvLauncherSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (!TvLauncherPublisher.isAndroidTv(applicationContext)) {
            return Result.success()
        }
        val storage = AndroidPreferencesStorage(applicationContext)
        val session = storage.loadSession() ?: return Result.success()
        RemoteAuthHeaderStore.updateForSession(session)

        return try {
            val apiClient = EmbyApiClient()
            val libs = apiClient.getLibraries(session)
            val resume = runCatching { apiClient.getResumeItems(session, limit = 16) }.getOrDefault(emptyList())
            val nextUp = runCatching { apiClient.getNextUp(session, limit = 16) }.getOrDefault(emptyList())

            val latestMovies = libs
                .filter { it.collectionType.equals("movies", ignoreCase = true) }
                .flatMap { lib ->
                    runCatching { apiClient.getLatestItems(session, lib.id, limit = 16) }
                        .getOrDefault(emptyList())
                }
                .filterNot { it.type.equals("BoxSet", ignoreCase = true) }
                .distinctBy { it.id }

            val latestTv = libs
                .filter { it.collectionType.equals("tvshows", ignoreCase = true) }
                .flatMap { lib ->
                    runCatching { apiClient.getLatestItems(session, lib.id, limit = 16) }
                        .getOrDefault(emptyList())
                }
                .distinctBy { it.id }

            TvLauncherPublisher.sync(
                context = applicationContext,
                apiClient = apiClient,
                session = session,
                resumeItems = resume,
                nextUpItems = nextUp,
                latestMovies = latestMovies,
                latestTv = latestTv
            )
            Result.success()
        } catch (err: Throwable) {
            Log.w(TAG, "Background TV launcher sync failed: ${err.message}")
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }

    companion object {
        private const val TAG = "TvLauncherSyncWorker"
        private const val UNIQUE_WORK_NAME = "embyplayer_tv_launcher_sync"

        fun schedulePeriodic(context: Context) {
            if (!TvLauncherPublisher.isAndroidTv(context)) return
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<TvLauncherSyncWorker>(45, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
