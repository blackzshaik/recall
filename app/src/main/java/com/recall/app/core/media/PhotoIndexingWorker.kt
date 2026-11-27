package com.recall.app.core.media

import android.content.Context
import android.provider.MediaStore
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.recall.app.RecallApplication
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

class PhotoIndexingWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val recallApp = applicationContext as? RecallApplication
            ?: return Result.failure()

        val daysBack = inputData.getInt(KEY_DAYS_BACK, PhotoIndexer.DEFAULT_DAYS_BACK)
        val forceRescan = inputData.getBoolean(KEY_FORCE_RESCAN, false)
        val rescheduleContentTrigger = inputData.getBoolean(KEY_RESCHEDULE_CONTENT_TRIGGER, false)

        return try {
            val container = recallApp.container
            container.photoIndexer.indexRecentPhotos(daysBack = daysBack, forceRescan = forceRescan)

            if (rescheduleContentTrigger) {
                enqueuePeriodicOrContentTriggeredScan(applicationContext)
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "PhotoIndexingWorker failed, scheduling retry: ${e.message}")
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "PhotoIndexingWorker"
        private const val UNIQUE_IMMEDIATE_WORK_NAME = "recall_immediate_photo_index"
        private const val UNIQUE_CONTENT_TRIGGER_WORK_NAME = "recall_media_content_trigger_index"

        private const val KEY_DAYS_BACK = "days_back"
        private const val KEY_FORCE_RESCAN = "force_rescan"
        private const val KEY_RESCHEDULE_CONTENT_TRIGGER = "reschedule_content_trigger"

        fun enqueueImmediateScan(
            context: Context,
            daysBack: Int = PhotoIndexer.DEFAULT_DAYS_BACK,
            forceRescan: Boolean = false
        ) {
            val input = Data.Builder()
                .putInt(KEY_DAYS_BACK, daysBack)
                .putBoolean(KEY_FORCE_RESCAN, forceRescan)
                .build()

            val request = OneTimeWorkRequestBuilder<PhotoIndexingWorker>()
                .setInputData(input)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }

        fun enqueuePeriodicOrContentTriggeredScan(context: Context) {
            val constraints = Constraints.Builder()
                .addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)
                .setTriggerContentUpdateDelay(2, TimeUnit.SECONDS)
                .setTriggerContentMaxDelay(10, TimeUnit.SECONDS)
                .build()

            val input = Data.Builder()
                .putInt(KEY_DAYS_BACK, PhotoIndexer.DEFAULT_DAYS_BACK)
                .putBoolean(KEY_FORCE_RESCAN, false)
                .putBoolean(KEY_RESCHEDULE_CONTENT_TRIGGER, true)
                .build()

            val request = OneTimeWorkRequestBuilder<PhotoIndexingWorker>()
                .setConstraints(constraints)
                .setInputData(input)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_CONTENT_TRIGGER_WORK_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request
            )
        }
    }
}
