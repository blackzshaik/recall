package com.recall.app.core.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.recall.app.core.model.IndexedPhoto
import com.recall.app.core.model.InferenceSource
import com.recall.app.core.model.PhotoCategory

@Entity(tableName = "indexed_photos")
data class IndexedPhotoEntity(
    @PrimaryKey
    val mediaStoreId: Long,
    val contentUri: String,
    val displayName: String,
    val bucketName: String,
    val isScreenshot: Boolean,
    val dateTakenMillis: Long,
    val ocrText: String,
    val category: String,
    val summary: String,
    val tagsJoined: String,
    val merchant: String? = null,
    val orderNumber: String? = null,
    val extractedPrice: String? = null,
    val garmentType: String? = null,
    val garmentColor: String? = null,
    val garmentStyle: String? = null,
    val inferenceSource: String = InferenceSource.LOCAL_OCR_ONLY.name,
    val indexedAtMillis: Long = System.currentTimeMillis()
)

fun IndexedPhotoEntity.toDomain(): IndexedPhoto {
    val parsedCategory = runCatching { PhotoCategory.valueOf(category) }
        .getOrDefault(PhotoCategory.GENERAL)
    val parsedSource = runCatching { InferenceSource.valueOf(inferenceSource) }
        .getOrDefault(InferenceSource.LOCAL_OCR_ONLY)
    val parsedTags = tagsJoined
        .split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    return IndexedPhoto(
        mediaStoreId = mediaStoreId,
        contentUri = contentUri,
        displayName = displayName,
        bucketName = bucketName,
        isScreenshot = isScreenshot,
        dateTakenMillis = dateTakenMillis,
        ocrText = ocrText,
        category = parsedCategory,
        summary = summary,
        tags = parsedTags,
        merchant = merchant,
        orderNumber = orderNumber,
        extractedPrice = extractedPrice,
        garmentType = garmentType,
        garmentColor = garmentColor,
        garmentStyle = garmentStyle,
        inferenceSource = parsedSource,
        indexedAtMillis = indexedAtMillis
    )
}

fun IndexedPhoto.toEntity(): IndexedPhotoEntity = IndexedPhotoEntity(
    mediaStoreId = mediaStoreId,
    contentUri = contentUri,
    displayName = displayName,
    bucketName = bucketName,
    isScreenshot = isScreenshot,
    dateTakenMillis = dateTakenMillis,
    ocrText = ocrText,
    category = category.name,
    summary = summary,
    tagsJoined = tags.joinToString(", "),
    merchant = merchant,
    orderNumber = orderNumber,
    extractedPrice = extractedPrice,
    garmentType = garmentType,
    garmentColor = garmentColor,
    garmentStyle = garmentStyle,
    inferenceSource = inferenceSource.name,
    indexedAtMillis = indexedAtMillis
)
