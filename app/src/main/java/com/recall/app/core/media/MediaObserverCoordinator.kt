package com.recall.app.core.media

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log

class MediaObserverCoordinator(
    context: Context,
    private val debounceMillis: Long = DEFAULT_DEBOUNCE_MILLIS
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isRegistered = false

    private val triggerScanRunnable = Runnable {
        PhotoIndexingWorker.enqueueImmediateScan(appContext)
    }

    private val contentObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            scheduleDebouncedScan()
        }

        override fun onChange(selfChange: Boolean, uri: Uri?) {
            scheduleDebouncedScan()
        }
    }

    fun start() {
        if (isRegistered) return
        try {
            appContext.contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                contentObserver
            )
            isRegistered = true
        } catch (e: SecurityException) {
            Log.w(TAG, "Unable to register MediaStore observer: ${e.message}")
        }
    }

    fun stop() {
        mainHandler.removeCallbacks(triggerScanRunnable)
        if (!isRegistered) return
        try {
            appContext.contentResolver.unregisterContentObserver(contentObserver)
        } catch (e: Exception) {
            Log.w(TAG, "Error unregistering MediaStore observer: ${e.message}")
        } finally {
            isRegistered = false
        }
    }

    private fun scheduleDebouncedScan() {
        mainHandler.removeCallbacks(triggerScanRunnable)
        mainHandler.postDelayed(triggerScanRunnable, debounceMillis)
    }

    companion object {
        private const val TAG = "MediaObserverCoordinator"
        const val DEFAULT_DEBOUNCE_MILLIS = 2_000L
    }
}
