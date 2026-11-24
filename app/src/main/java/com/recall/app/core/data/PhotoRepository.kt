package com.recall.app.core.data

import com.recall.app.core.model.IndexedPhoto
import com.recall.app.core.model.PhotoCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PhotoRepository(
    private val dao: IndexedPhotoDao
) {
    fun observeAll(): Flow<List<IndexedPhoto>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeByCategory(category: PhotoCategory): Flow<List<IndexedPhoto>> =
        dao.observeByCategory(category.name).map { list -> list.map { it.toDomain() } }

    fun search(rawQuery: String): Flow<List<IndexedPhoto>> {
        val fts = buildFtsQuery(rawQuery)
        return if (fts.isBlank()) {
            observeAll()
        } else {
            dao.searchFts(fts).map { list -> list.map { it.toDomain() } }
        }
    }

    suspend fun searchOnce(rawQuery: String, limit: Int = 12): List<IndexedPhoto> {
        val fts = buildFtsQuery(rawQuery)
        val rows = if (fts.isBlank()) {
            dao.getAllOnce()
        } else {
            runCatching { dao.searchFtsOnce(fts) }
                .getOrElse { dao.getAllOnce() }
        }
        return rows.take(limit).map { it.toDomain() }
    }

    suspend fun getAllOnce(): List<IndexedPhoto> =
        dao.getAllOnce().map { it.toDomain() }

    suspend fun getByCategoryOnce(category: PhotoCategory): List<IndexedPhoto> =
        dao.getByCategoryOnce(category.name).map { it.toDomain() }

    fun observeStaleScreenshots(olderThanDays: Int): Flow<List<IndexedPhoto>> {
        val cutoffMillis = System.currentTimeMillis() - olderThanDays.coerceAtLeast(0) * MILLIS_PER_DAY
        return dao.observeStaleScreenshots(cutoffMillis).map { list -> list.map { it.toDomain() } }
    }

    fun observeIndexedCount(): Flow<Int> = dao.getCountFlow()

    suspend fun upsert(photo: IndexedPhoto) {
        dao.upsert(photo.toEntity())
    }

    suspend fun upsertAll(photos: List<IndexedPhoto>) {
        dao.upsertAll(photos.map { it.toEntity() })
    }

    suspend fun deleteByIds(ids: List<Long>) {
        if (ids.isNotEmpty()) {
            dao.deleteByIds(ids)
        }
    }

    suspend fun getIndexedIds(): Set<Long> = dao.getIndexedIds().toSet()

    companion object {
        private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

        internal fun buildFtsQuery(rawQuery: String): String {
            val tokens = rawQuery
                .lowercase()
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .trim()
                .split(Regex("\\s+"))
                .filter { it.length >= 2 }
                .distinct()
            if (tokens.isEmpty()) return ""
            return tokens.joinToString(" OR ") { "$it*" }
        }
    }
}
