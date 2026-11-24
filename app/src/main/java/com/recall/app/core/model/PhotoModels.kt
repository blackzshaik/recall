package com.recall.app.core.model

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
