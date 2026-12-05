package com.alaminitbd.onecreatorsoft.audio.mastering

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import java.util.concurrent.TimeUnit

/**
 * WorkManager periodic worker that deletes Recycle Bin items whose 30-day retention window has expired,
 * while strictly protecting original recordings still referenced by active processed/master/export items.
 */
class RecycleBinCleanupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val nowMs = inputData.getLong(KEY_NOW_TIMESTAMP_MS, System.currentTimeMillis())
            val db = AppDatabase.getDatabase(applicationContext)
            val repo = RecycleBinRepository(applicationContext, db)
            val summary = repo.purgeExpiredItems(nowMs)
            Result.success(
                workDataOf(
                    KEY_EXPIRED_COUNT to summary.inspectedExpiredCount,
                    KEY_PURGED_COUNT to summary.purgedCount,
                    KEY_PROTECTED_SKIPPED_COUNT to summary.skippedProtectedCount
                )
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Recycle Bin periodic cleanup failed", t)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "RecycleBinWorker"
        const val UNIQUE_WORK_NAME = "ar_creator_recycle_bin_cleanup_30d"
        const val KEY_NOW_TIMESTAMP_MS = "now_timestamp_ms"
        const val KEY_EXPIRED_COUNT = "expired_count"
        const val KEY_PURGED_COUNT = "purged_count"
        const val KEY_PROTECTED_SKIPPED_COUNT = "protected_skipped_count"

        fun schedulePeriodicCleanup(context: Context) {
            try {
                val constraints = Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .build()

                val request = PeriodicWorkRequestBuilder<RecycleBinCleanupWorker>(
                    24L, TimeUnit.HOURS
                )
                    .setConstraints(constraints)
                    .addTag(UNIQUE_WORK_NAME)
                    .build()

                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            } catch (t: Throwable) {
                Log.w(TAG, "Could not schedule RecycleBinCleanupWorker: ${t.message}")
            }
        }
    }
}
