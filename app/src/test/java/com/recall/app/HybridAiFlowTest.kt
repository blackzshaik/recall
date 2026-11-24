package com.recall.app

import android.graphics.Bitmap
import com.recall.app.core.ai.AiResult
import com.recall.app.core.ai.GarmentAttributes
import com.recall.app.core.ai.HybridAiEngine
import com.recall.app.core.ai.HybridTelemetry
import com.recall.app.core.ai.PhotoAnalysisResult
import com.recall.app.core.ai.TryOnResult
import com.recall.app.core.data.IndexedPhotoEntity
import com.recall.app.core.data.PhotoRepository
import com.recall.app.core.data.PreferencesStore
import com.recall.app.core.model.IndexedPhoto
import com.recall.app.core.model.InferenceSource
import com.recall.app.core.model.PhotoCategory
import com.recall.app.feature.recall.RecallViewModel
import com.recall.app.feature.snap.SnapViewModel
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HybridAiFlowTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun recallViewModel_askRecall_surfacesOnDeviceNanoResponse() = runTest {
        val dao = InMemoryPhotoDao(listOf(samplePrescriptionEntity()))
        val repository = PhotoRepository(dao)
        val fakeAi = FakeHybridAiEngine(
            nextAnswerResult = AiResult(
                data = "Take Amoxicillin 500mg three times daily for 10 days.",
                source = InferenceSource.ON_DEVICE_NANO,
                latencyMs = 142L
            )
        )
        val viewModel = RecallViewModel(repository, fakeAi)

        val collectJob = backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.askRecall("What is my Amoxicillin dosage?")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isAskingAi)
        assertNull(state.errorMessage)
        assertNotNull(state.qaAnswer)
        assertEquals(InferenceSource.ON_DEVICE_NANO, state.qaAnswer?.source)
        assertEquals(142L, state.qaAnswer?.latencyMs)
        assertTrue(state.qaAnswer?.answer?.contains("500mg") == true)
        assertEquals(1, state.qaAnswer?.matchedPhotos?.size)
        collectJob.cancel()
    }

    @Test
    fun recallViewModel_askRecall_surfacesCloudFallbackResponse() = runTest {
        val dao = InMemoryPhotoDao(listOf(sampleOrderEntity()))
        val repository = PhotoRepository(dao)
        val fakeAi = FakeHybridAiEngine(
            nextAnswerResult = AiResult(
                data = "Your SoundCraft Direct headphones order number is #RCL-98421.",
                source = InferenceSource.CLOUD_FALLBACK,
                latencyMs = 680L
            )
        )
        val viewModel = RecallViewModel(repository, fakeAi)

        val collectJob = backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.askRecall("My latest order number")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isAskingAi)
        assertEquals(InferenceSource.CLOUD_FALLBACK, state.qaAnswer?.source)
        assertTrue(state.qaAnswer?.answer?.contains("RCL-98421") == true)
        collectJob.cancel()
    }

    @Test
    fun recallViewModel_askRecall_emptyLibraryShowsFriendlyError() = runTest {
        val repository = PhotoRepository(InMemoryPhotoDao(emptyList()))
        val fakeAi = FakeHybridAiEngine()
        val viewModel = RecallViewModel(repository, fakeAi)

        val collectJob = backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.askRecall("Find my prescription")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isAskingAi)
        assertNull(state.qaAnswer)
        assertTrue(state.errorMessage?.contains("No indexed photos yet") == true)
        assertEquals(0, fakeAi.answerCalls)
        collectJob.cancel()
    }

    @Test
    fun snapViewModel_analyzeSnappedBitmap_ranksWardrobeAndSetsVerdict() = runTest {
        val dao = InMemoryPhotoDao(listOf(sampleWardrobeTopEntity(), sampleOrderEntity()))
        val repository = PhotoRepository(dao)
        val fakeAi = FakeHybridAiEngine(
            nextGarmentResult = AiResult(
                data = GarmentAttributes(
                    type = "top",
                    color = "olive green",
                    pattern = "solid",
                    style = "sleeveless linen",
                    description = "Olive green sleeveless linen top"
                ),
                source = InferenceSource.ON_DEVICE_NANO,
                latencyMs = 210L
            ),
            nextCompareResult = AiResult(
                data = "Very close match! You already own an olive green sleeveless top.",
                source = InferenceSource.ON_DEVICE_NANO,
                latencyMs = 120L
            )
        )
        val mockPrefs = mockk<PreferencesStore>(relaxed = true)
        every { mockPrefs.referencePersonPhotoUri } returns MutableStateFlow("content://media/me.jpg")

        val viewModel = SnapViewModel(repository, fakeAi, mockPrefs)
        val garmentBitmap = mockk<Bitmap>(relaxed = true)

        viewModel.analyzeSnappedBitmap(garmentBitmap)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isAnalyzing)
        assertNull(state.errorMessage)
        assertEquals("olive green", state.garmentAttributes?.color)
        assertEquals(InferenceSource.ON_DEVICE_NANO, state.analysisSource)
        assertEquals(listOf(100L), state.matchedPhotos.map { it.mediaStoreId })
        assertEquals(InferenceSource.ON_DEVICE_NANO, state.comparisonSource)
        assertTrue(state.comparisonVerdict?.contains("Very close match") == true)
    }

    @Test
    fun snapViewModel_runVirtualTryOn_handlesBlazeUpgradeGracefully() = runTest {
        val repository = PhotoRepository(InMemoryPhotoDao(listOf(sampleWardrobeTopEntity())))
        val fakeAi = FakeHybridAiEngine(
            nextTryOnResult = AiResult(
                data = TryOnResult(
                    generatedBitmap = null,
                    caption = null,
                    requiresBlazeUpgrade = true,
                    errorMessage = "Cloud image generation requires Firebase Blaze billing."
                ),
                source = InferenceSource.CLOUD_STUDIO,
                latencyMs = 450L
            )
        )
        val mockPrefs = mockk<PreferencesStore>(relaxed = true)
        every { mockPrefs.referencePersonPhotoUri } returns MutableStateFlow("content://media/me.jpg")

        val viewModel = SnapViewModel(repository, fakeAi, mockPrefs)
        val garmentBitmap = mockk<Bitmap>(relaxed = true)
        val personBitmap = mockk<Bitmap>(relaxed = true)

        viewModel.analyzeSnappedBitmap(garmentBitmap)
        advanceUntilIdle()

        viewModel.runVirtualTryOn(personBitmap)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isGeneratingTryOn)
        assertEquals(InferenceSource.CLOUD_STUDIO, state.tryOnSource)
        assertNotNull(state.tryOnResult)
        assertTrue(state.tryOnResult?.requiresBlazeUpgrade == true)
        assertNull(state.tryOnResult?.generatedBitmap)
        assertTrue(state.tryOnResult?.errorMessage?.contains("Blaze") == true)
    }

    @Test
    fun snapViewModel_runVirtualTryOn_successReturnsGeneratedBitmap() = runTest {
        val generatedBitmap = mockk<Bitmap>(relaxed = true)
        val repository = PhotoRepository(InMemoryPhotoDao(listOf(sampleWardrobeTopEntity())))
        val fakeAi = FakeHybridAiEngine(
            nextTryOnResult = AiResult(
                data = TryOnResult(
                    generatedBitmap = generatedBitmap,
                    caption = "Rendered virtual try-on preview.",
                    requiresBlazeUpgrade = false,
                    errorMessage = null
                ),
                source = InferenceSource.CLOUD_STUDIO,
                latencyMs = 1_850L
            )
        )
        val mockPrefs = mockk<PreferencesStore>(relaxed = true)
        every { mockPrefs.referencePersonPhotoUri } returns MutableStateFlow("content://media/me.jpg")

        val viewModel = SnapViewModel(repository, fakeAi, mockPrefs)
        val garmentBitmap = mockk<Bitmap>(relaxed = true)
        val personBitmap = mockk<Bitmap>(relaxed = true)

        viewModel.analyzeSnappedBitmap(garmentBitmap)
        advanceUntilIdle()

        viewModel.runVirtualTryOn(personBitmap)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isGeneratingTryOn)
        assertEquals(InferenceSource.CLOUD_STUDIO, state.tryOnSource)
        assertEquals(generatedBitmap, state.tryOnResult?.generatedBitmap)
        assertFalse(state.tryOnResult?.requiresBlazeUpgrade == true)
        assertNull(state.tryOnResult?.errorMessage)
    }

    private fun samplePrescriptionEntity() = IndexedPhotoEntity(
        mediaStoreId = 1L,
        contentUri = "content://media/external/images/media/1",
        displayName = "prescription_oct.png",
        bucketName = "RecallDemo",
        isScreenshot = false,
        dateTakenMillis = 1_760_000_000_000L,
        ocrText = "Rx #RX-448210 Amoxicillin 500mg Take 1 capsule three times daily for 10 days",
        category = PhotoCategory.PRESCRIPTION.name,
        summary = "Amoxicillin 500mg prescription",
        tagsJoined = "prescription,amoxicillin,dosage",
        merchant = "City Care Pharmacy",
        orderNumber = null,
        extractedPrice = null,
        garmentType = null,
        garmentColor = null,
        garmentStyle = null,
        inferenceSource = InferenceSource.ON_DEVICE_NANO.name,
        indexedAtMillis = 1_760_000_000_000L
    )

    private fun sampleOrderEntity() = IndexedPhotoEntity(
        mediaStoreId = 2L,
        contentUri = "content://media/external/images/media/2",
        displayName = "screenshot_order_headphones.png",
        bucketName = "Screenshots",
        isScreenshot = true,
        dateTakenMillis = 1_760_100_000_000L,
        ocrText = "Order #RCL-98421 SoundCraft Direct Wireless Headphones Total $348.00",
        category = PhotoCategory.ORDER_SCREENSHOT.name,
        summary = "Order confirmation #RCL-98421 for headphones",
        tagsJoined = "order,headphones,soundcraft",
        merchant = "SoundCraft Direct",
        orderNumber = "RCL-98421",
        extractedPrice = "$348.00",
        garmentType = null,
        garmentColor = null,
        garmentStyle = null,
        inferenceSource = InferenceSource.CLOUD_FALLBACK.name,
        indexedAtMillis = 1_760_100_000_000L
    )

    private fun sampleWardrobeTopEntity() = IndexedPhotoEntity(
        mediaStoreId = 100L,
        contentUri = "content://media/external/images/media/100",
        displayName = "wardrobe_olive_top.png",
        bucketName = "RecallDemo",
        isScreenshot = false,
        dateTakenMillis = 1_760_200_000_000L,
        ocrText = "",
        category = PhotoCategory.WARDROBE.name,
        summary = "Olive green sleeveless linen top",
        tagsJoined = "wardrobe,olive,top,sleeveless",
        merchant = null,
        orderNumber = null,
        extractedPrice = null,
        garmentType = "top",
        garmentColor = "olive green",
        garmentStyle = "sleeveless linen",
        inferenceSource = InferenceSource.ON_DEVICE_NANO.name,
        indexedAtMillis = 1_760_200_000_000L
    )
}

private class FakeHybridAiEngine(
    private val onDeviceAvailable: Boolean = true,
    private val nextAnswerResult: AiResult<String> = AiResult(
        data = "Default fake answer",
        source = InferenceSource.ON_DEVICE_NANO,
        latencyMs = 100L
    ),
    private val nextGarmentResult: AiResult<GarmentAttributes> = AiResult(
        data = GarmentAttributes(
            type = "top",
            color = "olive green",
            pattern = "solid",
            style = "sleeveless",
            description = "Olive green sleeveless top"
        ),
        source = InferenceSource.ON_DEVICE_NANO,
        latencyMs = 150L
    ),
    private val nextCompareResult: AiResult<String> = AiResult(
        data = "Similar item found in your wardrobe.",
        source = InferenceSource.ON_DEVICE_NANO,
        latencyMs = 90L
    ),
    private val nextTryOnResult: AiResult<TryOnResult> = AiResult(
        data = TryOnResult(generatedBitmap = null, caption = null),
        source = InferenceSource.CLOUD_STUDIO,
        latencyMs = 500L
    )
) : HybridAiEngine {

    private val _telemetry = MutableStateFlow(
        HybridTelemetry(
            onDeviceAvailable = onDeviceAvailable,
            totalOnDeviceCalls = 0,
            totalCloudFallbackCalls = 0,
            totalCloudStudioCalls = 0,
            lastSource = null
        )
    )
    override val telemetry: StateFlow<HybridTelemetry> = _telemetry.asStateFlow()

    var answerCalls: Int = 0
        private set

    override suspend fun checkOnDeviceAvailability(): Boolean = onDeviceAvailable

    override suspend fun analyzePhotoForIndex(
        bitmap: Bitmap,
        ocrText: String,
        isScreenshot: Boolean
    ): AiResult<PhotoAnalysisResult> = AiResult(
        data = PhotoAnalysisResult(
            category = PhotoCategory.GENERAL,
            summary = "Analyzed photo",
            tags = listOf("photo")
        ),
        source = InferenceSource.ON_DEVICE_NANO,
        latencyMs = 80L
    )

    override suspend fun answerMemoryQuery(
        query: String,
        candidates: List<IndexedPhoto>
    ): AiResult<String> {
        answerCalls++
        return nextAnswerResult
    }

    override suspend fun analyzeGarment(bitmap: Bitmap): AiResult<GarmentAttributes> = nextGarmentResult

    override suspend fun compareGarmentToMatches(
        snapped: GarmentAttributes,
        matches: List<IndexedPhoto>
    ): AiResult<String> = nextCompareResult

    override suspend fun generateVirtualTryOn(
        personBitmap: Bitmap,
        garmentBitmap: Bitmap,
        garmentDescription: String
    ): AiResult<TryOnResult> = nextTryOnResult
}
