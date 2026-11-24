package com.recall.app.core.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface IndexedPhotoDao {

    @Upsert
    suspend fun upsert(entity: IndexedPhotoEntity)

    @Upsert
    suspend fun upsertAll(entities: List<IndexedPhotoEntity>)

    @Query("SELECT * FROM indexed_photos ORDER BY dateTakenMillis DESC")
    fun observeAll(): Flow<List<IndexedPhotoEntity>>

    @Query("SELECT * FROM indexed_photos ORDER BY dateTakenMillis DESC")
    suspend fun getAllOnce(): List<IndexedPhotoEntity>

    @Query("SELECT * FROM indexed_photos WHERE category = :category ORDER BY dateTakenMillis DESC")
    fun observeByCategory(category: String): Flow<List<IndexedPhotoEntity>>

    @Query("SELECT * FROM indexed_photos WHERE category = :category ORDER BY dateTakenMillis DESC")
    suspend fun getByCategoryOnce(category: String): List<IndexedPhotoEntity>

    @Query(
        """
        SELECT indexed_photos.* FROM indexed_photos
        JOIN indexed_photos_fts ON indexed_photos.rowid = indexed_photos_fts.rowid
        WHERE indexed_photos_fts MATCH :ftsQuery
        ORDER BY indexed_photos.dateTakenMillis DESC
        """
    )
    fun searchFts(ftsQuery: String): Flow<List<IndexedPhotoEntity>>

    @Query(
        """
        SELECT indexed_photos.* FROM indexed_photos
        JOIN indexed_photos_fts ON indexed_photos.rowid = indexed_photos_fts.rowid
        WHERE indexed_photos_fts MATCH :ftsQuery
        ORDER BY indexed_photos.dateTakenMillis DESC
        """
    )
    suspend fun searchFtsOnce(ftsQuery: String): List<IndexedPhotoEntity>

    @Query(
        """
        SELECT * FROM indexed_photos
        WHERE isScreenshot = 1
          AND category IN ('ORDER_SCREENSHOT', 'PRODUCT_PRICE', 'RECEIPT')
          AND dateTakenMillis < :cutoffMillis
        ORDER BY dateTakenMillis ASC
        """
    )
    fun observeStaleScreenshots(cutoffMillis: Long): Flow<List<IndexedPhotoEntity>>

    @Query("DELETE FROM indexed_photos WHERE mediaStoreId IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("SELECT mediaStoreId FROM indexed_photos")
    suspend fun getIndexedIds(): List<Long>

    @Query("SELECT COUNT(*) FROM indexed_photos")
    fun getCountFlow(): Flow<Int>
}
