package com.recall.app.feature.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.recall.app.core.ai.HybridAiEngine
import com.recall.app.core.ai.HybridTelemetry
import com.recall.app.core.data.PhotoRepository
import com.recall.app.core.data.PreferencesStore
import com.recall.app.core.model.IndexedPhoto
import com.recall.app.core.model.PhotoCategory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class VaultViewModel(
    private val photoRepository: PhotoRepository,
    private val hybridAiEngine: HybridAiEngine,
    private val preferencesStore: PreferencesStore
) : ViewModel() {

    val allPhotos: StateFlow<List<IndexedPhoto>> = photoRepository
        .observeAll()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val categoryCounts: StateFlow<Map<PhotoCategory, Int>> = allPhotos
        .map { photos ->
            val counts = mutableMapOf<PhotoCategory, Int>()
            for (category in PhotoCategory.entries) {
                counts[category] = 0
            }
            for (photo in photos) {
                counts[photo.category] = (counts[photo.category] ?: 0) + 1
            }
            counts
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = PhotoCategory.entries.associateWith { 0 }
        )

    val staleDaysThreshold: StateFlow<Int> = preferencesStore.staleDaysThreshold

    val staleScreenshots: StateFlow<List<IndexedPhoto>> = staleDaysThreshold
        .flatMapLatest { days -> photoRepository.observeStaleScreenshots(days) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _selectedStaleIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedStaleIds: StateFlow<Set<Long>> = _selectedStaleIds.asStateFlow()

    val telemetry: StateFlow<HybridTelemetry> = hybridAiEngine.telemetry

    val referencePersonPhotoUri: StateFlow<String?> = preferencesStore.referencePersonPhotoUri

    private val _isCheckingOnDevice = MutableStateFlow(false)
    val isCheckingOnDevice: StateFlow<Boolean> = _isCheckingOnDevice.asStateFlow()

    init {
        refreshOnDeviceStatus()
    }

    fun setStaleThreshold(days: Int) {
        preferencesStore.setStaleDaysThreshold(days)
        _selectedStaleIds.value = emptySet()
    }

    fun toggleStaleSelection(id: Long) {
        _selectedStaleIds.update { current ->
            if (id in current) current - id else current + id
        }
    }

    fun selectAllStale() {
        _selectedStaleIds.value = staleScreenshots.value.mapTo(mutableSetOf()) { it.mediaStoreId }
    }

    fun clearSelection() {
        _selectedStaleIds.value = emptySet()
    }

    fun removeSelectedFromIndex() {
        val ids = _selectedStaleIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            photoRepository.deleteByIds(ids)
            _selectedStaleIds.value = emptySet()
        }
    }

    fun removeIdsFromIndex(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            photoRepository.deleteByIds(ids)
            _selectedStaleIds.update { current -> current - ids.toSet() }
        }
    }

    fun setReferencePersonUri(uri: String?) {
        preferencesStore.setReferencePersonPhotoUri(uri)
    }

    fun refreshOnDeviceStatus() {
        if (_isCheckingOnDevice.value) return
        viewModelScope.launch {
            _isCheckingOnDevice.value = true
            try {
                runCatching { hybridAiEngine.checkOnDeviceAvailability() }
            } finally {
                _isCheckingOnDevice.value = false
            }
        }
    }
}
