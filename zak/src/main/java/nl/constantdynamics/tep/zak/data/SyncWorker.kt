package nl.constantdynamics.tep.zak.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import nl.constantdynamics.tep.zak.ZakApp
import java.util.concurrent.TimeUnit

/**
 * Sync while the app is closed: every half hour (so the tablet's news is there when you open the app), and once as
 * soon as there is wifi while photos are waiting.
 */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val store = (applicationContext as ZakApp).store
        if (store.state.value.link == null) return Result.success()
        val ok = store.sync()
        // The wifi run tries a few more times when the server could not be reached.
        return if (!ok && WIFI in tags && runAttemptCount < 5) Result.retry() else Result.success()
    }

    companion object {
        private const val PERIODIC = "zak-sync"
        private const val WIFI = "zak-photos"

        fun schedule(ctx: Context) {
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<SyncWorker>(30, TimeUnit.MINUTES)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build(),
            )
        }

        /** One run as soon as the phone is on wifi (for photos waiting to be sent). */
        fun whenWifi(ctx: Context) {
            WorkManager.getInstance(ctx).enqueueUniqueWork(
                WIFI, ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<SyncWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                    .addTag(WIFI)
                    .build(),
            )
        }

        fun cancel(ctx: Context) {
            WorkManager.getInstance(ctx).run {
                cancelUniqueWork(PERIODIC)
                cancelUniqueWork(WIFI)
            }
        }
    }
}
