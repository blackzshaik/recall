# Recall — Shared Contracts & Package Boundaries

> Single source of truth for all parallel agents. Do not change public signatures here without Engineering Manager approval.

## Package Ownership
- `com.recall.app.core.ai` — `HybridAiEngine`, `FirebaseHybridAiEngine`, `AiModels`, `Prompts`
- `com.recall.app.core.data` — `RecallDatabase`, `IndexedPhotoEntity`, `IndexedPhotoFtsEntity`, `IndexedPhotoDao`, `PhotoRepository`, `PreferencesStore`
- `com.recall.app.core.media` — `MediaStoreScanner`, `OcrExtractor`, `PhotoIndexingWorker`, `MediaObserverCoordinator`, `BitmapLoader`
- `com.recall.app.core.ui` — `theme/*`, `components/*` (`InferenceBadge`, `PhotoThumbCard`, `EmptyStateCard`, `CategoryChipRow`)
- `com.recall.app.di` — `RecallContainer`
- `com.recall.app.feature.recall` — Recall Tab UI + `RecallViewModel`
- `com.recall.app.feature.snap` — Snap & Match + Virtual Try-On UI + `SnapViewModel`
- `com.recall.app.feature.vault` — Vault, Stale Screenshots Cleanup, Hybrid Status UI + `VaultViewModel`

## Core Enums & Models (`com.recall.app.core.model`)

```kotlin
enum class PhotoCategory(val label: String) {
    PRESCRIPTION("Prescription"),
    ORDER_SCREENSHOT("Order"),
    PRODUCT_PRICE("Price Watch"),
    WARDROBE("Wardrobe"),
    RECEIPT("Receipt"),
    GENERAL("Memory")
}

enum class InferenceSource(val badgeLabel: String) {
    ON_DEVICE_NANO("On-Device 🔒"),
    CLOUD_FALLBACK("Cloud Fallback ☁️"),
    CLOUD_STUDIO("Cloud Studio ✨"),
    LOCAL_OCR_ONLY("Local OCR 📱")
}

data class IndexedPhoto(
    val mediaStoreId: Long,
    val contentUri: String,
    val displayName: String,
    val bucketName: String,
    val isScreenshot: Boolean,
    val dateTakenMillis: Long,
    val ocrText: String,
    val category: PhotoCategory,
    val summary: String,
    val tags: List<String>,
    val merchant: String? = null,
    val orderNumber: String? = null,
    val extractedPrice: String? = null,
    val garmentType: String? = null,
    val garmentColor: String? = null,
    val garmentStyle: String? = null,
    val inferenceSource: InferenceSource = InferenceSource.LOCAL_OCR_ONLY,
    val indexedAtMillis: Long = System.currentTimeMillis()
)
```

## AI Engine Contract (`com.recall.app.core.ai`)

```kotlin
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
```
