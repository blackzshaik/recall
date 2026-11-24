package com.recall.app.core.media

import android.content.Context
import android.net.Uri
import android.util.Log
import com.recall.app.core.ai.HybridAiEngine
import com.recall.app.core.data.PhotoRepository
import com.recall.app.core.data.PreferencesStore
import com.recall.app.core.model.IndexedPhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex

class PhotoIndexer(
    private val context: Context,
    private val photoRepository: PhotoRepository,
    private val hybridAiEngine: HybridAiEngine,
    private val preferencesStore: PreferencesStore
) {
    private val appContext = context.applicationContext
    private val indexingMutex = Mutex()

    private val _progress = MutableStateFlow(IndexingProgress())
    val progress: StateFlow<IndexingProgress> = _progress.asStateFlow()

    suspend fun indexRecentPhotos(
        daysBack: Int = DEFAULT_DAYS_BACK,
        forceRescan: Boolean = false
    ) {
        if (!indexingMutex.tryLock()) {
            Log.d(TAG, "Indexing already in progress; skipping overlapping trigger.")
            return
        }

        var lastError: String? = null
        try {
            _progress.value = IndexingProgress(isRunning = true, processed = 0, total = 0)

            val scanned = MediaStoreScanner.scanRecentImages(
                context = appContext,
                daysBack = daysBack
            )

            val toIndex = if (forceRescan) {
                scanned
            } else {
                val existingIds = photoRepository.getIndexedIds()
                scanned.filter { it.mediaStoreId !in existingIds }
            }
            Log.i(TAG, "Scanned=${scanned.size}, toIndex=${toIndex.size} (forceRescan=$forceRescan)")

            _progress.value = IndexingProgress(
                isRunning = true,
                processed = 0,
                total = toIndex.size
            )

            toIndex.forEachIndexed { index, image ->
                currentCoroutineContext().ensureActive()
                _progress.value = IndexingProgress(
                    isRunning = true,
                    processed = index,
                    total = toIndex.size,
                    currentFileName = image.displayName,
                    lastError = lastError
                )

                val uri = Uri.parse(image.contentUri)
                val bitmap = BitmapLoader.loadScaledBitmap(appContext, uri, maxDimension = 1024)
                if (bitmap != null) {
                    try {
                        val ocrText = OcrExtractor.extractText(bitmap)
                        val analysisResult = hybridAiEngine.analyzePhotoForIndex(
                            bitmap = bitmap,
                            ocrText = ocrText,
                            isScreenshot = image.isScreenshot
                        )
                        val analysis = analysisResult.data
                        val indexedPhoto = IndexedPhoto(
                            mediaStoreId = image.mediaStoreId,
                            contentUri = image.contentUri,
                            displayName = image.displayName,
                            bucketName = image.bucketName,
                            isScreenshot = image.isScreenshot,
                            dateTakenMillis = image.dateTakenMillis,
                            ocrText = ocrText,
                            category = analysis.category,
                            summary = analysis.summary,
                            tags = analysis.tags,
                            merchant = analysis.merchant,
                            orderNumber = analysis.orderNumber,
                            extractedPrice = analysis.extractedPrice,
                            garmentType = analysis.garmentType,
                            garmentColor = analysis.garmentColor,
                            garmentStyle = analysis.garmentStyle,
                            inferenceSource = analysisResult.source,
                            indexedAtMillis = System.currentTimeMillis()
                        )
                        photoRepository.upsert(indexedPhoto)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        lastError = e.message ?: "Failed to index ${image.displayName}"
                        Log.w(TAG, "Error indexing ${image.displayName}: ${e.message}")
                    } finally {
                        if (!bitmap.isRecycled) {
                            bitmap.recycle()
                        }
                    }
                } else {
                    lastError = "Unable to decode ${image.displayName}"
                }

                _progress.value = IndexingProgress(
                    isRunning = true,
                    processed = index + 1,
                    total = toIndex.size,
                    currentFileName = image.displayName,
                    lastError = lastError
                )
            }

            preferencesStore.setHasCompletedInitialScan(true)
            _progress.value = _progress.value.copy(
                isRunning = false,
                currentFileName = null,
                lastError = lastError
            )
        } catch (e: CancellationException) {
            _progress.value = _progress.value.copy(isRunning = false, currentFileName = null)
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Photo indexing pipeline failed", e)
            _progress.value = _progress.value.copy(
                isRunning = false,
                currentFileName = null,
                lastError = e.message ?: "Indexing failed"
            )
        } finally {
            indexingMutex.unlock()
        }
    }

    companion object {
        private const val TAG = "PhotoIndexer"
        const val DEFAULT_DAYS_BACK = 30
    }
}
