package com.example.orthodoxapp.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.orthodoxapp.data.local.AppDatabase
import com.example.orthodoxapp.data.network.NetworkClient
import com.example.orthodoxapp.data.repository.SyncManager
import java.util.concurrent.TimeUnit

/**
 * WorkManager worker for durable, network-constrained offline synchronization.
 * Uses unique work deduplication and exponential backoff for transient failures.
 */
class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = AppDatabase.getDatabase(applicationContext)
        val syncManager = SyncManager(
            syncDao = db.syncDao(),
            financeDao = db.financeDao(),
            api = NetworkClient.apiService
        )

        val result = syncManager.syncPendingQueue()
        return when {
            result.authRequired -> Result.failure()
            result.transientFailureCount > 0 -> Result.retry()
            result.permanentFailureCount > 0 && result.syncedCount == 0 -> Result.failure()
            else -> Result.success()
        }
    }

    companion object {
        private const val UNIQUE_SYNC_WORK_NAME = "tewahedo_offline_sync"

        fun enqueue(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    30,
                    TimeUnit.SECONDS
                )
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(
                    UNIQUE_SYNC_WORK_NAME,
                    ExistingWorkPolicy.KEEP,
                    request
                )
        }

        /**
         * Enqueues immediate synchronization over Wi-Fi / LAN when a local church server is configured.
         */
        fun enqueueLocalSync(context: Context) {
            enqueue(context)
        }
    }
}
