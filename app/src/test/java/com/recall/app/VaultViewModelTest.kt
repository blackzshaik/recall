package com.recall.app

import android.graphics.Bitmap
import com.recall.app.core.ai.AiResult
import com.recall.app.core.ai.GarmentAttributes
import com.recall.app.core.ai.HybridAiEngine
import com.recall.app.core.ai.HybridTelemetry
import com.recall.app.core.ai.PhotoAnalysisResult
import com.recall.app.core.ai.TryOnResult
import com.recall.app.core.data.PhotoRepository
import com.recall.app.core.data.PreferencesStore
import com.recall.app.core.model.IndexedPhoto
import com.recall.app.core.model.InferenceSource
import com.recall.app.core.model.PhotoCategory
import com.recall.app.feature.vault.VaultViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VaultViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var allPhotosFlow: MutableStateFlow<List<IndexedPhoto>>
    private lateinit var staleDaysFlow: MutableStateFlow<Int>
    private lateinit var refPersonUriFlow: MutableStateFlow<String?>
    private lateinit var mockRepository: PhotoRepository
    private lateinit var mockPrefs: PreferencesStore
    private lateinit var fakeAi: FakeVaultAiEngine

    private val now = System.currentTimeMillis()
    private val dayMs = 24L * 60L * 60L * 1000L

    private val photo45DaysOld = sampleStalePhoto(id = 1L, ageDays = 45, category = PhotoCategory.ORDER_SCREENSHOT)
    private val photo12DaysOld = sampleStalePhoto(id = 2L, ageDays = 12, category = PhotoCategory.PRODUCT_PRICE)
    private val photo2DaysOld = sampleStalePhoto(id = 3L, ageDays = 2, category = PhotoCategory.RECEIPT)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        allPhotosFlow = MutableStateFlow(listOf(photo45DaysOld, photo12DaysOld, photo2DaysOld))
        staleDaysFlow = MutableStateFlow(30)
        refPersonUriFlow = MutableStateFlow(null)

        mockRepository = mockk(relaxed = true)
        every { mockRepository.observeAll() } returns allPhotosFlow
        every { mockRepository.observeStaleScreenshots(any()) } answers {
            val days = firstArg<Int>()
            val cutoff = now - days * dayMs
            allPhotosFlow.map { list ->
                list.filter { it.isScreenshot && it.dateTakenMillis < cutoff }
            }
        }
        coEvery { mockRepository.deleteByIds(any()) } answers {
            val idsToDelete = firstArg<List<Long>>().toSet()
            allPhotosFlow.value = allPhotosFlow.value.filterNot { it.mediaStoreId in idsToDelete }
        }

        mockPrefs = mockk(relaxed = true)
        every { mockPrefs.staleDaysThreshold } returns staleDaysFlow
        every { mockPrefs.referencePersonPhotoUri } returns refPersonUriFlow
        every { mockPrefs.setStaleDaysThreshold(any()) } answers {
            staleDaysFlow.value = firstArg()
        }
        every { mockPrefs.setReferencePersonPhotoUri(any()) } answers {
            refPersonUriFlow.value = firstArg()
        }

        fakeAi = FakeVaultAiEngine()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun staleDaysThreshold_switchesBetween30_7_and_0_andClearsSelection() = runTest {
        val viewModel = VaultViewModel(mockRepository, fakeAi, mockPrefs)
        val collectJob = backgroundScope.launch { viewModel.staleScreenshots.collect {} }
        advanceUntilIdle()

        assertEquals(30, viewModel.staleDaysThreshold.value)
        assertEquals(listOf(1L), viewModel.staleScreenshots.value.map { it.mediaStoreId })

        viewModel.toggleStaleSelection(1L)
        assertEquals(setOf(1L), viewModel.selectedStaleIds.value)

        viewModel.setStaleThreshold(7)
        advanceUntilIdle()

        assertEquals(7, viewModel.staleDaysThreshold.value)
        assertEquals(listOf(1L, 2L), viewModel.staleScreenshots.value.map { it.mediaStoreId })
        assertTrue(viewModel.selectedStaleIds.value.isEmpty())

        viewModel.setStaleThreshold(0)
        advanceUntilIdle()

        assertEquals(0, viewModel.staleDaysThreshold.value)
        assertEquals(listOf(1L, 2L, 3L), viewModel.staleScreenshots.value.map { it.mediaStoreId })

        verify { mockPrefs.setStaleDaysThreshold(7) }
        verify { mockPrefs.setStaleDaysThreshold(0) }
        collectJob.cancel()
    }

    @Test
    fun toggleSelectAllAndClearSelection_manageSelectedIds() = runTest {
        staleDaysFlow.value = 0
        val viewModel = VaultViewModel(mockRepository, fakeAi, mockPrefs)
        val collectJob = backgroundScope.launch { viewModel.staleScreenshots.collect {} }
        advanceUntilIdle()

        viewModel.toggleStaleSelection(1L)
        assertEquals(setOf(1L), viewModel.selectedStaleIds.value)

        viewModel.toggleStaleSelection(2L)
        assertEquals(setOf(1L, 2L), viewModel.selectedStaleIds.value)

        viewModel.toggleStaleSelection(1L)
        assertEquals(setOf(2L), viewModel.selectedStaleIds.value)

        viewModel.selectAllStale()
        assertEquals(setOf(1L, 2L, 3L), viewModel.selectedStaleIds.value)

        viewModel.clearSelection()
        assertTrue(viewModel.selectedStaleIds.value.isEmpty())

        collectJob.cancel()
    }

    @Test
    fun removeIdsFromIndex_deletesFromRepositoryAndPrunesSelection() = runTest {
        staleDaysFlow.value = 0
        val viewModel = VaultViewModel(mockRepository, fakeAi, mockPrefs)
        val collectJob = backgroundScope.launch { viewModel.staleScreenshots.collect {} }
        advanceUntilIdle()

        viewModel.selectAllStale()
        assertEquals(setOf(1L, 2L, 3L), viewModel.selectedStaleIds.value)

        viewModel.removeIdsFromIndex(listOf(1L, 3L))
        advanceUntilIdle()

        coVerify(exactly = 1) { mockRepository.deleteByIds(listOf(1L, 3L)) }
        assertEquals(setOf(2L), viewModel.selectedStaleIds.value)
        assertEquals(listOf(2L), viewModel.staleScreenshots.value.map { it.mediaStoreId })

        collectJob.cancel()
    }

    @Test
    fun setReferencePersonUri_updatesPreferencesAndExposedState() = runTest {
        val viewModel = VaultViewModel(mockRepository, fakeAi, mockPrefs)
        advanceUntilIdle()

        assertNull(viewModel.referencePersonPhotoUri.value)

        val uri = "content://media/external/images/media/999"
        viewModel.setReferencePersonUri(uri)
        assertEquals(uri, viewModel.referencePersonPhotoUri.value)
        verify { mockPrefs.setReferencePersonPhotoUri(uri) }

        viewModel.setReferencePersonUri(null)
        assertNull(viewModel.referencePersonPhotoUri.value)
        verify { mockPrefs.setReferencePersonPhotoUri(null) }
    }

    @Test
    fun refreshOnDeviceStatus_checksEngineAndResetsLoadingFlag() = runTest {
        val viewModel = VaultViewModel(mockRepository, fakeAi, mockPrefs)
        advanceUntilIdle()

        // init block already ran one check
        assertEquals(1, fakeAi.availabilityChecks)
        assertFalse(viewModel.isCheckingOnDevice.value)
        assertTrue(viewModel.telemetry.value.onDeviceAvailable)

        fakeAi.nextAvailability = false
        viewModel.refreshOnDeviceStatus()
        advanceUntilIdle()

        assertEquals(2, fakeAi.availabilityChecks)
        assertFalse(viewModel.isCheckingOnDevice.value)
        assertFalse(viewModel.telemetry.value.onDeviceAvailable)
    }

    private fun sampleStalePhoto(
        id: Long,
        ageDays: Long,
        category: PhotoCategory
    ): IndexedPhoto = IndexedPhoto(
        mediaStoreId = id,
        contentUri = "content://media/external/images/media/$id",
        displayName = "screenshot_$id.png",
        bucketName = "Screenshots",
        isScreenshot = true,
        dateTakenMillis = now - ageDays * dayMs,
        ocrText = "Order #$id",
        category = category,
        summary = "Screenshot $id",
        tags = listOf("screenshot"),
        inferenceSource = InferenceSource.ON_DEVICE_NANO
    )
}

private class FakeVaultAiEngine : HybridAiEngine {
    var nextAvailability: Boolean = true
    var availabilityChecks: Int = 0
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

    override suspend fun checkOnDeviceAvailability(): Boolean {
        availabilityChecks++
        _telemetry.value = _telemetry.value.copy(onDeviceAvailable = nextAvailability)
        return nextAvailability
    }

    override suspend fun analyzePhotoForIndex(
        bitmap: Bitmap,
        ocrText: String,
        isScreenshot: Boolean
    ): AiResult<PhotoAnalysisResult> = AiResult(
        data = PhotoAnalysisResult(PhotoCategory.GENERAL, "Photo", emptyList()),
        source = InferenceSource.ON_DEVICE_NANO,
        latencyMs = 50L
    )

    override suspend fun answerMemoryQuery(
        query: String,
        candidates: List<IndexedPhoto>
    ): AiResult<String> = AiResult("Answer", InferenceSource.ON_DEVICE_NANO, 50L)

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
