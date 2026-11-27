package com.recall.app

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.recall.app.core.ai.AiResult
import com.recall.app.core.ai.GarmentAttributes
import com.recall.app.core.ai.HybridAiEngine
import com.recall.app.core.ai.HybridTelemetry
import com.recall.app.core.ai.PhotoAnalysisResult
import com.recall.app.core.ai.TryOnResult
import com.recall.app.core.data.IndexedPhotoDao
import com.recall.app.core.data.IndexedPhotoEntity
import com.recall.app.core.data.PhotoRepository
import com.recall.app.core.model.IndexedPhoto
import com.recall.app.core.model.InferenceSource
import com.recall.app.core.model.PhotoCategory
import com.recall.app.core.ui.components.PhotoThumbCard
import com.recall.app.core.ui.theme.RecallTheme
import com.recall.app.feature.recall.RecallScreen
import com.recall.app.feature.recall.RecallViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecallUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun recallScreen_rendersBottomAskInputAndSnapButton_withNoPromptChips() {
        val repository = PhotoRepository(FakeUiPhotoDao(listOf(sampleOrderEntity())))
        val viewModel = RecallViewModel(repository, FakeUiHybridAiEngine())

        composeRule.setContent {
            RecallTheme {
                RecallScreen(
                    viewModel = viewModel,
                    isIndexing = false,
                    indexingStatusText = null,
                    hasMediaPermission = true,
                    onRequestMediaPermission = {},
                    onTriggerScan = {},
                    onOpenSnap = {},
                    onOpenLibrary = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.onNodeWithText("Ask or search photos…").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Voice search").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Snap an item").assertIsDisplayed()

        val removedSuggestedPrompts = listOf(
            "Find my prescription & dosage",
            "My latest order number",
            "Saved product prices",
            "Show my wardrobe tops"
        )
        for (prompt in removedSuggestedPrompts) {
            composeRule.onNodeWithText(prompt).assertDoesNotExist()
        }
    }

    @Test
    fun photoThumbCard_hidesZeroPriceAndShowsNonZeroPrice() {
        val zeroPricePhoto = IndexedPhoto(
            mediaStoreId = 10L,
            contentUri = "content://media/external/images/media/10",
            displayName = "zero.png",
            bucketName = "Screenshots",
            isScreenshot = true,
            dateTakenMillis = 1_760_000_000_000L,
            ocrText = "Free sample $0.00",
            category = PhotoCategory.PRODUCT_PRICE,
            summary = "Zero dollar item",
            tags = listOf("price"),
            extractedPrice = "$0.00",
            orderNumber = null
        )
        val pricedPhoto = zeroPricePhoto.copy(
            mediaStoreId = 11L,
            displayName = "jacket.png",
            summary = "Denim jacket price",
            extractedPrice = "$129.99"
        )

        composeRule.setContent {
            RecallTheme {
                Column {
                    PhotoThumbCard(photo = zeroPricePhoto, onClick = {})
                    PhotoThumbCard(photo = pricedPhoto, onClick = {})
                }
            }
        }

        composeRule.onNodeWithText("$0.00").assertDoesNotExist()
        composeRule.onNodeWithText("$129.99").assertIsDisplayed()
    }

    @Test
    fun tappingPhotoThumbCard_opensViewerDialogThenDetailSheetWithOcr() {
        val orderEntity = sampleOrderEntity()
        val repository = PhotoRepository(FakeUiPhotoDao(listOf(orderEntity)))
        val viewModel = RecallViewModel(repository, FakeUiHybridAiEngine())

        composeRule.setContent {
            RecallTheme {
                RecallScreen(
                    viewModel = viewModel,
                    isIndexing = false,
                    indexingStatusText = null,
                    hasMediaPermission = true,
                    onRequestMediaPermission = {},
                    onTriggerScan = {},
                    onOpenSnap = {},
                    onOpenLibrary = {},
                    onOpenSettings = {}
                )
            }
        }

        // Wait for photo card to render and tap it
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("$348.00").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("$348.00").performClick()

        // PhotoViewerOverlay should open with counter pill and bottom AI summary banner
        composeRule.onNodeWithContentDescription("Close photo viewer").assertIsDisplayed()
        composeRule.onNodeWithText("1 / 1").assertIsDisplayed()
        composeRule.onNodeWithText(orderEntity.summary).assertIsDisplayed()
        composeRule.onNodeWithText("Details").assertIsDisplayed()

        // Tap the bottom AI summary banner to open PhotoDetailSheet
        composeRule.onNodeWithText("Details").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Extracted Local OCR Text").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("AI Summary").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Extracted Details").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Extracted Local OCR Text").performScrollTo().assertIsDisplayed()

        // Expand OCR section and verify full OCR text is displayed
        composeRule.onNodeWithText("Extracted Local OCR Text").performClick()
        composeRule.onNodeWithText(orderEntity.ocrText).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun submittingQuestionInAskBar_invokesAskRecallAndRendersPrivateBadge() {
        val fakeAi = FakeUiHybridAiEngine(
            nextAnswer = AiResult(
                data = "Take Amoxicillin 500mg three times daily for 10 days.",
                source = InferenceSource.ON_DEVICE_NANO,
                latencyMs = 118L
            )
        )
        val repository = PhotoRepository(FakeUiPhotoDao(listOf(samplePrescriptionEntity())))
        val viewModel = RecallViewModel(repository, fakeAi)

        composeRule.setContent {
            RecallTheme {
                RecallScreen(
                    viewModel = viewModel,
                    isIndexing = false,
                    indexingStatusText = null,
                    hasMediaPermission = true,
                    onRequestMediaPermission = {},
                    onTriggerScan = {},
                    onOpenSnap = {},
                    onOpenLibrary = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.onNode(hasSetTextAction()).performTextInput("Amoxicillin dosage")
        composeRule.onNodeWithContentDescription("Ask Recall").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Take Amoxicillin 500mg three times daily for 10 days.")
                .fetchSemanticsNodes().isNotEmpty()
        }

        assertEquals(1, fakeAi.answerCalls)
        composeRule.onNodeWithText("Take Amoxicillin 500mg three times daily for 10 days.").assertIsDisplayed()
        composeRule.onNodeWithText("🔒 Private", substring = true).assertIsDisplayed()
    }

    private fun sampleOrderEntity() = IndexedPhotoEntity(
        mediaStoreId = 2L,
        contentUri = "content://media/external/images/media/2",
        displayName = "order_headphones.png",
        bucketName = "Screenshots",
        isScreenshot = true,
        dateTakenMillis = 1_760_100_000_000L,
        ocrText = "Order #RCL-98421 SoundCraft Direct Wireless Headphones Total $348.00",
        category = PhotoCategory.ORDER_SCREENSHOT.name,
        summary = "Order #RCL-98421 for wireless headphones",
        tagsJoined = "order, headphones, soundcraft",
        merchant = "SoundCraft Direct",
        orderNumber = "RCL-98421",
        extractedPrice = "$348.00",
        inferenceSource = InferenceSource.ON_DEVICE_NANO.name,
        indexedAtMillis = 1_760_100_000_000L
    )

    private fun samplePrescriptionEntity() = IndexedPhotoEntity(
        mediaStoreId = 1L,
        contentUri = "content://media/external/images/media/1",
        displayName = "prescription_oct.png",
        bucketName = "Camera",
        isScreenshot = false,
        dateTakenMillis = 1_760_000_000_000L,
        ocrText = "Rx #RX-448210 Amoxicillin 500mg Take 1 capsule three times daily for 10 days",
        category = PhotoCategory.PRESCRIPTION.name,
        summary = "Amoxicillin 500mg prescription",
        tagsJoined = "prescription, amoxicillin, dosage",
        merchant = "City Care Pharmacy",
        inferenceSource = InferenceSource.ON_DEVICE_NANO.name,
        indexedAtMillis = 1_760_000_000_000L
    )
}

private class FakeUiPhotoDao(
    initial: List<IndexedPhotoEntity>
) : IndexedPhotoDao {
    private val items = MutableStateFlow(initial)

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

    override fun observeStaleScreenshots(cutoffMillis: Long): Flow<List<IndexedPhotoEntity>> =
        items.map { list ->
            list.filter { it.isScreenshot && it.dateTakenMillis < cutoffMillis }
                .sortedBy { it.dateTakenMillis }
        }

    override suspend fun deleteByIds(ids: List<Long>) {
        val idSet = ids.toSet()
        items.value = items.value.filterNot { it.mediaStoreId in idSet }
    }

    override suspend fun getIndexedIds(): List<Long> = items.value.map { it.mediaStoreId }

    override fun getCountFlow(): Flow<Int> = items.map { it.size }
}

private class FakeUiHybridAiEngine(
    private val nextAnswer: AiResult<String> = AiResult(
        data = "Default answer",
        source = InferenceSource.ON_DEVICE_NANO,
        latencyMs = 100L
    )
) : HybridAiEngine {
    var answerCalls: Int = 0
        private set

    private val _telemetry = MutableStateFlow(
        HybridTelemetry(
            onDeviceAvailable = true,
            totalOnDeviceCalls = 0,
            totalCloudFallbackCalls = 0,
            totalCloudStudioCalls = 0,
            lastSource = null
        )
    )
    override val telemetry: StateFlow<HybridTelemetry> = _telemetry.asStateFlow()

    override suspend fun checkOnDeviceAvailability(): Boolean = true

    override suspend fun analyzePhotoForIndex(
        bitmap: Bitmap,
        ocrText: String,
        isScreenshot: Boolean
    ): AiResult<PhotoAnalysisResult> = AiResult(
        PhotoAnalysisResult(PhotoCategory.GENERAL, "Photo", emptyList()),
        InferenceSource.ON_DEVICE_NANO,
        50L
    )

    override suspend fun answerMemoryQuery(
        query: String,
        candidates: List<IndexedPhoto>
    ): AiResult<String> {
        answerCalls++
        return nextAnswer
    }

    override suspend fun analyzeGarment(bitmap: Bitmap): AiResult<GarmentAttributes> = AiResult(
        GarmentAttributes("top", "olive", "solid", "casual", "Olive top"),
        InferenceSource.ON_DEVICE_NANO,
        50L
    )

    override suspend fun compareGarmentToMatches(
        snapped: GarmentAttributes,
        matches: List<IndexedPhoto>
    ): AiResult<String> = AiResult("Match", InferenceSource.ON_DEVICE_NANO, 50L)

    override suspend fun generateVirtualTryOn(
        personBitmap: Bitmap,
        garmentBitmap: Bitmap,
        garmentDescription: String
    ): AiResult<TryOnResult> = AiResult(TryOnResult(null, null), InferenceSource.CLOUD_STUDIO, 50L)
}
