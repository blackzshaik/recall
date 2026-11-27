package com.recall.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.recall.app.core.data.IndexedPhotoDao
import com.recall.app.core.data.IndexedPhotoEntity
import com.recall.app.core.data.PhotoRepository
import com.recall.app.core.data.RecallDatabase
import com.recall.app.core.model.InferenceSource
import com.recall.app.core.model.PhotoCategory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecallDatabaseIntegrationTest {

    private lateinit var database: RecallDatabase
    private lateinit var dao: IndexedPhotoDao
    private lateinit var repository: PhotoRepository

    private val now = System.currentTimeMillis()
    private val dayMs = 24L * 60L * 60L * 1000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, RecallDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.indexedPhotoDao()
        repository = PhotoRepository(dao)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun fts4Search_matchesPrescriptionAndOrderPrefixQueries() = runTest {
        dao.upsertAll(sampleLibrary())

        val prescriptionMatches = dao.searchFtsOnce("amoxicillin*")
        assertEquals(listOf(1L), prescriptionMatches.map { it.mediaStoreId })

        val orderMatches = dao.searchFtsOnce("RCL*")
        assertEquals(listOf(2L), orderMatches.map { it.mediaStoreId })

        val repoOrderExact = repository.searchOnce("RCL-98421")
        assertEquals(listOf(2L), repoOrderExact.map { it.mediaStoreId })

        val repoOrderOr = repository.searchOnce("Order #RCL-98421")
        assertEquals(listOf(6L, 2L), repoOrderOr.map { it.mediaStoreId })
    }

    @Test
    fun observeByCategory_filtersAndOrdersByDateTakenDescending() = runTest {
        dao.upsertAll(sampleLibrary())

        val wardrobe = dao.observeByCategory(PhotoCategory.WARDROBE.name).first()
        assertEquals(listOf(5L, 4L), wardrobe.map { it.mediaStoreId })

        val prescriptions = dao.observeByCategory(PhotoCategory.PRESCRIPTION.name).first()
        assertEquals(listOf(1L), prescriptions.map { it.mediaStoreId })
    }

    @Test
    fun observeStaleScreenshots_appliesCutoffCategoryAndScreenshotFilters() = runTest {
        dao.upsertAll(sampleLibrary())

        // Cutoff at 30 days ago: should only return old ORDER_SCREENSHOT (id=2, 45d old) and PRODUCT_PRICE (id=3, 35d old),
        // excluding recent ORDER_SCREENSHOT (id=6, 3d old), non-screenshot RECEIPT (id=7, 50d old),
        // and non-stale-category screenshot PRESCRIPTION (id=1, 40d old, isScreenshot=false).
        val cutoff30Days = now - 30 * dayMs
        val stale30 = dao.observeStaleScreenshots(cutoff30Days).first()
        assertEquals(listOf(2L, 3L), stale30.map { it.mediaStoreId })

        // Cutoff at now: includes recent ORDER_SCREENSHOT (id=6) too, sorted oldest first
        val staleAll = dao.observeStaleScreenshots(now).first()
        assertEquals(listOf(2L, 3L, 6L), staleAll.map { it.mediaStoreId })
    }

    @Test
    fun deleteByIds_removesRowsFromMainTableAndFtsIndex() = runTest {
        dao.upsertAll(sampleLibrary())

        dao.deleteByIds(listOf(1L, 2L))

        val remainingIds = dao.getIndexedIds().toSet()
        assertTrue(1L !in remainingIds)
        assertTrue(2L !in remainingIds)
        assertEquals(5, remainingIds.size)

        assertTrue(dao.searchFtsOnce("amoxicillin*").isEmpty())
        assertTrue(dao.searchFtsOnce("RCL*").isEmpty())
    }

    private fun sampleLibrary(): List<IndexedPhotoEntity> = listOf(
        IndexedPhotoEntity(
            mediaStoreId = 1L,
            contentUri = "content://media/external/images/media/1",
            displayName = "rx_amoxicillin.jpg",
            bucketName = "Camera",
            isScreenshot = false,
            dateTakenMillis = now - 40 * dayMs,
            ocrText = "City Care Pharmacy Rx #RX-448210 Amoxicillin 500mg Take 1 capsule 3x daily",
            category = PhotoCategory.PRESCRIPTION.name,
            summary = "Amoxicillin 500mg prescription from City Care Pharmacy",
            tagsJoined = "prescription, amoxicillin, pharmacy",
            merchant = "City Care Pharmacy",
            orderNumber = null,
            extractedPrice = null,
            inferenceSource = InferenceSource.ON_DEVICE_NANO.name,
            indexedAtMillis = now
        ),
        IndexedPhotoEntity(
            mediaStoreId = 2L,
            contentUri = "content://media/external/images/media/2",
            displayName = "screenshot_order_rcl.png",
            bucketName = "Screenshots",
            isScreenshot = true,
            dateTakenMillis = now - 45 * dayMs,
            ocrText = "SoundCraft Direct Order #RCL-98421 Wireless Headphones Total $348.00",
            category = PhotoCategory.ORDER_SCREENSHOT.name,
            summary = "Order #RCL-98421 confirmation for wireless headphones",
            tagsJoined = "order, headphones, soundcraft",
            merchant = "SoundCraft Direct",
            orderNumber = "RCL-98421",
            extractedPrice = "$348.00",
            inferenceSource = InferenceSource.ON_DEVICE_NANO.name,
            indexedAtMillis = now
        ),
        IndexedPhotoEntity(
            mediaStoreId = 3L,
            contentUri = "content://media/external/images/media/3",
            displayName = "screenshot_price_jacket.png",
            bucketName = "Screenshots",
            isScreenshot = true,
            dateTakenMillis = now - 35 * dayMs,
            ocrText = "Northwind Denim Jacket $129.99 Sale",
            category = PhotoCategory.PRODUCT_PRICE.name,
            summary = "Price watch screenshot for denim jacket at $129.99",
            tagsJoined = "price, jacket, denim",
            merchant = "Northwind",
            extractedPrice = "$129.99",
            inferenceSource = InferenceSource.ON_DEVICE_NANO.name,
            indexedAtMillis = now
        ),
        IndexedPhotoEntity(
            mediaStoreId = 4L,
            contentUri = "content://media/external/images/media/4",
            displayName = "wardrobe_olive_top.jpg",
            bucketName = "Camera",
            isScreenshot = false,
            dateTakenMillis = now - 10 * dayMs,
            ocrText = "",
            category = PhotoCategory.WARDROBE.name,
            summary = "Olive green sleeveless linen top",
            tagsJoined = "wardrobe, olive, top, linen",
            garmentType = "top",
            garmentColor = "olive green",
            garmentStyle = "sleeveless linen",
            inferenceSource = InferenceSource.ON_DEVICE_NANO.name,
            indexedAtMillis = now
        ),
        IndexedPhotoEntity(
            mediaStoreId = 5L,
            contentUri = "content://media/external/images/media/5",
            displayName = "wardrobe_navy_blazer.jpg",
            bucketName = "Camera",
            isScreenshot = false,
            dateTakenMillis = now - 2 * dayMs,
            ocrText = "",
            category = PhotoCategory.WARDROBE.name,
            summary = "Navy blue tailored blazer",
            tagsJoined = "wardrobe, navy, blazer",
            garmentType = "blazer",
            garmentColor = "navy blue",
            garmentStyle = "tailored",
            inferenceSource = InferenceSource.ON_DEVICE_NANO.name,
            indexedAtMillis = now
        ),
        IndexedPhotoEntity(
            mediaStoreId = 6L,
            contentUri = "content://media/external/images/media/6",
            displayName = "screenshot_recent_order.png",
            bucketName = "Screenshots",
            isScreenshot = true,
            dateTakenMillis = now - 3 * dayMs,
            ocrText = "FreshRoast Order #FR-2041 Coffee Beans $24.00",
            category = PhotoCategory.ORDER_SCREENSHOT.name,
            summary = "Recent coffee beans order",
            tagsJoined = "order, coffee",
            merchant = "FreshRoast",
            orderNumber = "FR-2041",
            extractedPrice = "$24.00",
            inferenceSource = InferenceSource.ON_DEVICE_NANO.name,
            indexedAtMillis = now
        ),
        IndexedPhotoEntity(
            mediaStoreId = 7L,
            contentUri = "content://media/external/images/media/7",
            displayName = "paper_receipt.jpg",
            bucketName = "Camera",
            isScreenshot = false,
            dateTakenMillis = now - 50 * dayMs,
            ocrText = "Hardware Store Receipt Total $52.10",
            category = PhotoCategory.RECEIPT.name,
            summary = "Camera photo of paper hardware receipt",
            tagsJoined = "receipt, hardware",
            extractedPrice = "$52.10",
            inferenceSource = InferenceSource.LOCAL_OCR_ONLY.name,
            indexedAtMillis = now
        )
    )
}
