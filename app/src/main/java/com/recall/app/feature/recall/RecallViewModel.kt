package com.recall.app.feature.recall

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.recall.app.core.ai.HybridAiEngine
import com.recall.app.core.data.PhotoRepository
import com.recall.app.core.model.IndexedPhoto
import com.recall.app.core.model.InferenceSource
import com.recall.app.core.model.PhotoCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class QaAnswer(
    val query: String,
    val answer: String,
    val source: InferenceSource,
    val latencyMs: Long,
    val matchedPhotos: List<IndexedPhoto>
)

data class RecallUiState(
    val query: String = "",
    val selectedCategory: PhotoCategory? = null,
    val photos: List<IndexedPhoto> = emptyList(),
    val totalIndexedCount: Int = 0,
    val isAskingAi: Boolean = false,
    val qaAnswer: QaAnswer? = null,
    val selectedPhoto: IndexedPhoto? = null,
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class RecallViewModel(
    private val photoRepository: PhotoRepository,
    private val hybridAiEngine: HybridAiEngine
) : ViewModel() {

    private val _query = MutableStateFlow("")
    private val _selectedCategory = MutableStateFlow<PhotoCategory?>(null)
    private val _isAskingAi = MutableStateFlow(false)
    private val _qaAnswer = MutableStateFlow<QaAnswer?>(null)
    private val _selectedPhoto = MutableStateFlow<IndexedPhoto?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private var askJob: Job? = null

    private val filteredPhotosFlow = _query
        .flatMapLatest { rawQuery -> photoRepository.search(rawQuery) }
        .combine(_selectedCategory) { photos, category ->
            if (category == null) photos else photos.filter { it.category == category }
        }

    private val coreFeedFlow = combine(
        _query,
        _selectedCategory,
        filteredPhotosFlow,
        photoRepository.observeIndexedCount()
    ) { query, category, photos, totalCount ->
        FeedSnapshot(
            query = query,
            selectedCategory = category,
            photos = photos,
            totalIndexedCount = totalCount
        )
    }

    private val interactionFlow = combine(
        _isAskingAi,
        _qaAnswer,
        _selectedPhoto,
        _errorMessage
    ) { isAsking, qaAnswer, selectedPhoto, error ->
        InteractionSnapshot(
            isAskingAi = isAsking,
            qaAnswer = qaAnswer,
            selectedPhoto = selectedPhoto,
            errorMessage = error
        )
    }

    val uiState: StateFlow<RecallUiState> = combine(coreFeedFlow, interactionFlow) { feed, interaction ->
        RecallUiState(
            query = feed.query,
            selectedCategory = feed.selectedCategory,
            photos = feed.photos,
            totalIndexedCount = feed.totalIndexedCount,
            isAskingAi = interaction.isAskingAi,
            qaAnswer = interaction.qaAnswer,
            selectedPhoto = interaction.selectedPhoto,
            errorMessage = interaction.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = RecallUiState()
    )

    fun onQueryChange(newQuery: String) {
        _query.value = newQuery
        if (_errorMessage.value != null) {
            _errorMessage.value = null
        }
    }

    fun clearQuery() {
        _query.value = ""
        _qaAnswer.value = null
        _errorMessage.value = null
    }

    fun onCategorySelected(category: PhotoCategory?) {
        _selectedCategory.value = category
    }

    fun askRecall(prompt: String = _query.value) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return

        _query.value = trimmed
        askJob?.cancel()
        askJob = viewModelScope.launch {
            _isAskingAi.value = true
            _errorMessage.value = null
            try {
                val ftsMatches = photoRepository.searchOnce(trimmed, limit = 6)
                val candidates = ftsMatches.ifEmpty {
                    photoRepository.getAllOnce().take(6)
                }

                if (candidates.isEmpty()) {
                    _qaAnswer.value = null
                    _errorMessage.value = "No indexed photos yet. Scan your gallery first to ask Recall."
                    return@launch
                }

                val result = hybridAiEngine.answerMemoryQuery(trimmed, candidates)
                _qaAnswer.value = QaAnswer(
                    query = trimmed,
                    answer = result.data,
                    source = result.source,
                    latencyMs = result.latencyMs,
                    matchedPhotos = candidates
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _errorMessage.value = t.message?.takeIf { it.isNotBlank() }
                    ?: "Couldn't answer right now. Please try again."
            } finally {
                _isAskingAi.value = false
            }
        }
    }

    fun dismissQaAnswer() {
        _qaAnswer.value = null
    }

    fun dismissError() {
        _errorMessage.value = null
    }

    fun selectPhoto(photo: IndexedPhoto?) {
        _selectedPhoto.value = photo
    }

    private data class FeedSnapshot(
        val query: String,
        val selectedCategory: PhotoCategory?,
        val photos: List<IndexedPhoto>,
        val totalIndexedCount: Int
    )

    private data class InteractionSnapshot(
        val isAskingAi: Boolean,
        val qaAnswer: QaAnswer?,
        val selectedPhoto: IndexedPhoto?,
        val errorMessage: String?
    )

    companion object {
        val QUICK_PROMPTS: List<String> = listOf(
            "Find my prescription & dosage",
            "My latest order number",
            "Saved product prices",
            "Show my wardrobe tops"
        )
    }
}
