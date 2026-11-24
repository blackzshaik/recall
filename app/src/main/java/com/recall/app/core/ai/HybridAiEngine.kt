package com.recall.app.core.ai

import android.graphics.Bitmap
import com.recall.app.core.model.IndexedPhoto
import com.recall.app.core.model.InferenceSource
import com.recall.app.core.model.PhotoCategory
import kotlinx.coroutines.flow.StateFlow

data class AiResult<T>(
    val data: T,
    val source: InferenceSource,
    val latencyMs: Long
)

data class PhotoAnalysisResult(
    val category: PhotoCategory,
    val summary: String,
    val tags: List<String>,
    val merchant: String? = null,
    val orderNumber: String? = null,
    val extractedPrice: String? = null,
    val garmentType: String? = null,
    val garmentColor: String? = null,
    val garmentStyle: String? = null
)

data class GarmentAttributes(
    val type: String,       // e.g. "top", "shirt", "jacket", "dress"
    val color: String,      // e.g. "olive green"
    val pattern: String,    // e.g. "solid", "striped"
    val style: String,      // e.g. "sleeveless linen casual"
    val description: String
)

data class TryOnResult(
    val generatedBitmap: Bitmap?,
    val caption: String?,
    val requiresBlazeUpgrade: Boolean = false,
    val errorMessage: String? = null
)

data class HybridTelemetry(
    val onDeviceAvailable: Boolean,
    val totalOnDeviceCalls: Int,
    val totalCloudFallbackCalls: Int,
    val totalCloudStudioCalls: Int,
    val lastSource: InferenceSource?
)

interface HybridAiEngine {
    val telemetry: StateFlow<HybridTelemetry>

    suspend fun checkOnDeviceAvailability(): Boolean
    suspend fun analyzePhotoForIndex(bitmap: Bitmap, ocrText: String, isScreenshot: Boolean): AiResult<PhotoAnalysisResult>
    suspend fun answerMemoryQuery(query: String, candidates: List<IndexedPhoto>): AiResult<String>
    suspend fun analyzeGarment(bitmap: Bitmap): AiResult<GarmentAttributes>
    suspend fun compareGarmentToMatches(
        snapped: GarmentAttributes,
        matches: List<IndexedPhoto>
    ): AiResult<String>
    suspend fun generateVirtualTryOn(
        personBitmap: Bitmap,
        garmentBitmap: Bitmap,
        garmentDescription: String
    ): AiResult<TryOnResult>
}
