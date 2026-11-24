package com.recall.app.core.media

import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DeviceImage(
    val mediaStoreId: Long,
    val contentUri: String,
    val displayName: String,
    val bucketName: String,
    val isScreenshot: Boolean,
    val dateTakenMillis: Long
)

object MediaStoreScanner {
    private const val TAG = "MediaStoreScanner"
    private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

    suspend fun scanRecentImages(
        context: Context,
        daysBack: Int = 30,
        maxCount: Int = 120
    ): List<DeviceImage> = withContext(Dispatchers.IO) {
        val safeMaxCount = maxCount.coerceAtLeast(1)
        val nowMillis = System.currentTimeMillis()
        val cutoffMillis = if (daysBack > 0) nowMillis - daysBack * MILLIS_PER_DAY else 0L
        val cutoffSeconds = cutoffMillis / 1000L

        val projection = buildList {
            add(MediaStore.Images.Media._ID)
            add(MediaStore.Images.Media.DISPLAY_NAME)
            add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            add(MediaStore.Images.Media.DATE_TAKEN)
            add(MediaStore.Images.Media.DATE_ADDED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Images.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val selection = if (daysBack > 0) {
            "(${MediaStore.Images.Media.DATE_ADDED} >= ? OR ${MediaStore.Images.Media.DATE_TAKEN} >= ?)"
        } else {
            null
        }
        val selectionArgs = if (daysBack > 0) {
            arrayOf(cutoffSeconds.toString(), cutoffMillis.toString())
        } else {
            null
        }
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        val results = ArrayList<DeviceImage>(safeMaxCount.coerceAtMost(128))
        try {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameIdx = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val bucketIdx = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val dateTakenIdx = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                val dateAddedIdx = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                val relativePathIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                } else {
                    -1
                }

                while (cursor.moveToNext() && results.size < safeMaxCount) {
                    val id = cursor.getLong(idIdx)
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                    val bucketName = if (bucketIdx >= 0) cursor.getString(bucketIdx).orEmpty() else ""
                    val relativePath = if (relativePathIdx >= 0) cursor.getString(relativePathIdx).orEmpty() else ""
                    val dateTaken = if (dateTakenIdx >= 0) cursor.getLong(dateTakenIdx) else 0L
                    val dateAddedSeconds = if (dateAddedIdx >= 0) cursor.getLong(dateAddedIdx) else 0L

                    val effectiveDateMillis = when {
                        dateTaken > 0L -> dateTaken
                        dateAddedSeconds > 0L -> dateAddedSeconds * 1000L
                        else -> nowMillis
                    }

                    if (daysBack > 0 && effectiveDateMillis < cutoffMillis) {
                        continue
                    }

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()

                    val isScreenshot =
                        bucketName.contains("screenshot", ignoreCase = true) ||
                            relativePath.contains("screenshot", ignoreCase = true) ||
                            displayName.contains("screenshot", ignoreCase = true)

                    results.add(
                        DeviceImage(
                            mediaStoreId = id,
                            contentUri = contentUri,
                            displayName = displayName.ifBlank { "IMG_$id" },
                            bucketName = bucketName.ifBlank { "Gallery" },
                            isScreenshot = isScreenshot,
                            dateTakenMillis = effectiveDateMillis
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "MediaStore read permission not granted: ${e.message}")
            return@withContext emptyList()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to scan MediaStore images", e)
            return@withContext emptyList()
        }

        Log.i(TAG, "scanRecentImages(daysBack=$daysBack) found ${results.size} images (cutoffSec=$cutoffSeconds)")
        results
    }

    fun createDeleteRequestIntentSender(context: Context, uris: List<Uri>): IntentSender? {
        if (uris.isEmpty()) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender
            } catch (e: Exception) {
                Log.w(TAG, "Unable to create MediaStore delete request: ${e.message}")
                null
            }
        } else {
            null
        }
    }

    suspend fun deleteMediaImages(context: Context, uris: List<Uri>): Boolean =
        withContext(Dispatchers.IO) {
            if (uris.isEmpty()) return@withContext false
            var deletedCount = 0
            for (uri in uris) {
                try {
                    val rows = context.contentResolver.delete(uri, null, null)
                    if (rows > 0) {
                        deletedCount++
                    }
                } catch (e: SecurityException) {
                    Log.w(TAG, "SecurityException deleting $uri (requires user consent): ${e.message}")
                } catch (e: Exception) {
                    Log.w(TAG, "Error deleting $uri: ${e.message}")
                }
            }
            deletedCount == uris.size
        }
}
