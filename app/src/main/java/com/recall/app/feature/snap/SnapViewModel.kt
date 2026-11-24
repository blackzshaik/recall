package com.recall.app.feature.snap

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.recall.app.core.ai.GarmentAttributes
import com.recall.app.core.ai.HybridAiEngine
import com.recall.app.core.ai.TryOnResult
import com.recall.app.core.data.PhotoRepository
import com.recall.app.core.data.PreferencesStore
import com.recall.app.core.model.IndexedPhoto
import com.recall.app.core.model.InferenceSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SnapUiState(
    val snappedBitmap: Bitmap? = null,
    val isAnalyzing: Boolean = false,
    val garmentAttributes: GarmentAttributes? = null,
    val analysisSource: InferenceSource? = null,
    val analysisLatencyMs: Long? = null,
    val matchedPhotos: List<IndexedPhoto> = emptyList(),
    val comparisonVerdict: String? = null,
    val comparisonSource: InferenceSource? = null,
    val comparisonLatencyMs: Long? = null,
    val referencePersonUri: String? = null,
    val isGeneratingTryOn: Boolean = false,
    val tryOnResult: TryOnResult? = null,
    val tryOnSource: InferenceSource? = null,
    val tryOnLatencyMs: Long? = null,
    val errorMessage: String? = null
)

class SnapViewModel(
    private val photoRepository: PhotoRepository,
    private val hybridAiEngine: HybridAiEngine,
    private val preferencesStore: PreferencesStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SnapUiState(referencePersonUri = preferencesStore.referencePersonPhotoUri.value)
    )
    val uiState: StateFlow<SnapUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            preferencesStore.referencePersonPhotoUri.collect { uri ->
                _uiState.update { it.copy(referencePersonUri = uri) }
            }
        }
    }

    fun analyzeSnappedBitmap(bitmap: Bitmap) {
        _uiState.update { current ->
            SnapUiState(
                snappedBitmap = bitmap,
                isAnalyzing = true,
                referencePersonUri = current.referencePersonUri
            )
        }

        viewModelScope.launch {
            try {
                val attrResult = hybridAiEngine.analyzeGarment(bitmap)
                val library = photoRepository.getAllOnce()
                val matches = GarmentMatcher.rankWardrobeMatches(
                    target = attrResult.data,
                    library = library
                )

                _uiState.update {
                    it.copy(
                        garmentAttributes = attrResult.data,
                        analysisSource = attrResult.source,
                        analysisLatencyMs = attrResult.latencyMs,
                        matchedPhotos = matches
                    )
                }

                val comparisonResult = hybridAiEngine.compareGarmentToMatches(
                    snapped = attrResult.data,
                    matches = matches
                )

                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        comparisonVerdict = comparisonResult.data,
                        comparisonSource = comparisonResult.source,
                        comparisonLatencyMs = comparisonResult.latencyMs
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        errorMessage = e.message ?: "Could not analyze garment. Please try again."
                    )
                }
            }
        }
    }

    fun setReferencePersonUri(uri: String) {
        preferencesStore.setReferencePersonPhotoUri(uri)
        _uiState.update { it.copy(referencePersonUri = uri) }
    }

    fun runVirtualTryOn(personBitmap: Bitmap) {
        val garmentBitmap = _uiState.value.snappedBitmap ?: return
        val description = _uiState.value.garmentAttributes?.let { attrs ->
            attrs.description.ifBlank {
                listOf(attrs.color, attrs.pattern, attrs.style, attrs.type)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
            }
        } ?: "the snapped garment"

        _uiState.update {
            it.copy(
                isGeneratingTryOn = true,
                tryOnResult = null,
                tryOnSource = null,
                tryOnLatencyMs = null,
                errorMessage = null
            )
        }

        viewModelScope.launch {
            try {
                val result = hybridAiEngine.generateVirtualTryOn(
                    personBitmap = personBitmap,
                    garmentBitmap = garmentBitmap,
                    garmentDescription = description
                )
                _uiState.update {
                    it.copy(
                        isGeneratingTryOn = false,
                        tryOnResult = result.data,
                        tryOnSource = result.source,
                        tryOnLatencyMs = result.latencyMs
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isGeneratingTryOn = false,
                        tryOnResult = TryOnResult(
                            generatedBitmap = null,
                            caption = null,
                            requiresBlazeUpgrade = false,
                            errorMessage = e.message ?: "Virtual try-on failed. Please try again."
                        ),
                        tryOnSource = InferenceSource.CLOUD_STUDIO
                    )
                }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun resetSnap() {
        _uiState.update { current ->
            SnapUiState(referencePersonUri = current.referencePersonUri)
        }
    }
}
