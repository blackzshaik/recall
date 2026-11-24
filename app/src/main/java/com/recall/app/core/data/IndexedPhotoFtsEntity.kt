package com.recall.app.core.data

import androidx.room.Entity
import androidx.room.Fts4

@Fts4(contentEntity = IndexedPhotoEntity::class)
@Entity(tableName = "indexed_photos_fts")
data class IndexedPhotoFtsEntity(
    val displayName: String,
    val ocrText: String,
    val category: String,
    val summary: String,
    val tagsJoined: String,
    val merchant: String?,
    val orderNumber: String?,
    val extractedPrice: String?,
    val garmentType: String?,
    val garmentColor: String?,
    val garmentStyle: String?
)
