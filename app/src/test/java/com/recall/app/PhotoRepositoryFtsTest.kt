package com.recall.app

import com.recall.app.core.data.IndexedPhotoDao
import com.recall.app.core.data.IndexedPhotoEntity
import com.recall.app.core.data.PhotoRepository
import com.recall.app.core.model.PhotoCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoRepositoryFtsTest {

    @Test
    fun buildFtsQuery_blankAndWhitespaceReturnEmpty() {
        assertEquals("", PhotoRepository.buildFtsQuery(""))
        assertEquals("", PhotoRepository.buildFtsQuery("    \t\n  "))
    }

    @Test
    fun buildFtsQuery_sanitizesPunctuationAndBuildsOrPrefixSyntax() {
        val result = PhotoRepository.buildFtsQuery("Order #RCL-98421! ($129.99)")
        assertEquals("order* OR rcl* OR 98421* OR 129* OR 99*", result)
    }

    @Test
    fun buildFtsQuery_dropsSingleCharacterTokens() {
        assertEquals("", PhotoRepository.buildFtsQuery("a b c ! ?"))
        assertEquals("rx* OR 500mg*", PhotoRepository.buildFtsQuery("a Rx & I 500mg"))
    }

    @Test
    fun buildFtsQuery_lowercasesAndDeduplicatesTokens() {
        val result = PhotoRepository.buildFtsQuery("Amoxicillin AMOXICILLIN dosage, Dosage!")
        assertEquals("amoxicillin* OR dosage*", result)
    }

    @Test
    fun observeStaleScreenshots_filtersOldOrderPriceAndReceiptScreenshotsOnly() = runTest {
        val now = System.currentTimeMillis()
        val dayMs = 24L * 60L * 60L * 1000L

        val fakeDao = InMemoryPhotoDao(
            listOf(
                entity(id = 1L, isScreenshot = true, category = PhotoCategory.ORDER_SCREENSHOT, dateTakenMillis = now - 45 * dayMs),
                entity(id = 2L, isScreenshot = true, category = PhotoCategory.PRODUCT_PRICE, dateTakenMillis = now - 35 * dayMs),
                entity(id = 3L, isScreenshot = true, category = PhotoCategory.ORDER_SCREENSHOT, dateTakenMillis = now - 5 * dayMs),
                entity(id = 4L, isScreenshot = false, category = PhotoCategory.RECEIPT, dateTakenMillis = now - 60 * dayMs),
                entity(id = 5L, isScreenshot = true, category = PhotoCategory.PRESCRIPTION, dateTakenMillis = now - 60 * dayMs)
            )
        )
        val repository = PhotoRepository(fakeDao)

        val stale30Days = repository.observeStaleScreenshots(olderThanDays = 30).first()
        assertEquals(listOf(1L, 2L), stale30Days.map { it.mediaStoreId })

        val staleAllDays = repository.observeStaleScreenshots(olderThanDays = 0).first()
        assertEquals(listOf(1L, 2L, 3L), staleAllDays.map { it.mediaStoreId })
    }

    @Test
    fun search_blankQueryFallsBackToObserveAll() = runTest {
        val fakeDao = InMemoryPhotoDao(
            listOf(
                entity(id = 10L, isScreenshot = false, category = PhotoCategory.PRESCRIPTION, dateTakenMillis = 2_000L),
                entity(id = 11L, isScreenshot = true, category = PhotoCategory.ORDER_SCREENSHOT, dateTakenMillis = 1_000L)
            )
        )
        val repository = PhotoRepository(fakeDao)

        val results = repository.search("   !!!  ").first()
        assertEquals(listOf(10L, 11L), results.map { it.mediaStoreId })
        assertTrue(fakeDao.lastFtsQuery == null)
    }

    private fun entity(
        id: Long,
        isScreenshot: Boolean,
        category: PhotoCategory,
        dateTakenMillis: Long
    ): IndexedPhotoEntity = IndexedPhotoEntity(
        mediaStoreId = id,
        contentUri = "content://media/external/images/media/$id",
        displayName = "item_$id.png",
        bucketName = if (isScreenshot) "Screenshots" else "Camera",
        isScreenshot = isScreenshot,
        dateTakenMillis = dateTakenMillis,
        ocrText = "sample ocr $id",
        category = category.name,
        summary = "summary $id",
        tagsJoined = "tag$id",
        merchant = null,
        orderNumber = null,
        extractedPrice = null,
        garmentType = null,
        garmentColor = null,
        garmentStyle = null,
        inferenceSource = "ON_DEVICE_NANO",
        indexedAtMillis = dateTakenMillis
    )
}

internal class InMemoryPhotoDao(
    initial: List<IndexedPhotoEntity> = emptyList()
) : IndexedPhotoDao {

    private val items = MutableStateFlow(initial)
    var lastFtsQuery: String? = null
        private set

    override suspend fun upsert(entity: IndexedPhotoEntity) {
        items.value = items.value.filterNot { it.mediaStoreId == entity.mediaStoreId } + entity
    }

    override suspend fun upsertAll(entities: List<IndexedPhotoEntity>) {
        val ids = entities.map { it.mediaStoreId }.toSet()
        items.value = items.value.filterNot { it.mediaStoreId in ids } + entities
    }

    override fun observeAll(): Flow<List<IndexedPhotoEntity>> =
        items.map { list -> list.sortedByDescending { it.dateTakenMillis } }

    override suspend fun getAllOnce(): List<IndexedPhotoEntity> =
        items.value.sortedByDescending { it.dateTakenMillis }

    override fun observeByCategory(category: String): Flow<List<IndexedPhotoEntity>> =
        items.map { list -> list.filter { it.category == category }.sortedByDescending { it.dateTakenMillis } }

    override suspend fun getByCategoryOnce(category: String): List<IndexedPhotoEntity> =
        items.value.filter { it.category == category }.sortedByDescending { it.dateTakenMillis }

    override fun searchFts(ftsQuery: String): Flow<List<IndexedPhotoEntity>> {
        lastFtsQuery = ftsQuery
        val prefixes = ftsQuery.split(" OR ").map { it.removeSuffix("*").trim() }.filter { it.isNotEmpty() }
        return items.map { list ->
            list.filter { entity ->
                val haystack = "${entity.ocrText} ${entity.summary} ${entity.tagsJoined} ${entity.merchant.orEmpty()} ${entity.orderNumber.orEmpty()}".lowercase()
                prefixes.any { prefix -> haystack.contains(prefix) }
            }.sortedByDescending { it.dateTakenMillis }
        }
    }

    override suspend fun searchFtsOnce(ftsQuery: String): List<IndexedPhotoEntity> =
        searchFts(ftsQuery).first()

    override fun observeStaleScreenshots(cutoffMillis: Long): Flow<List<IndexedPhotoEntity>> {
        val staleCategories = setOf("ORDER_SCREENSHOT", "PRODUCT_PRICE", "RECEIPT")
        return items.map { list ->
            list.filter { it.isScreenshot && it.category in staleCategories && it.dateTakenMillis < cutoffMillis }
                .sortedBy { it.dateTakenMillis }
        }
    }

    override suspend fun deleteByIds(ids: List<Long>) {
        val idSet = ids.toSet()
        items.value = items.value.filterNot { it.mediaStoreId in idSet }
    }

    override suspend fun getIndexedIds(): List<Long> = items.value.map { it.mediaStoreId }

    override fun getCountFlow(): Flow<Int> = items.map { it.size }
}
