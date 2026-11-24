package com.recall.app.di

import android.content.Context
import com.recall.app.core.ai.FirebaseHybridAiEngine
import com.recall.app.core.ai.HybridAiEngine
import com.recall.app.core.data.PhotoRepository
import com.recall.app.core.data.PreferencesStore
import com.recall.app.core.data.RecallDatabase
import com.recall.app.core.media.MediaObserverCoordinator
import com.recall.app.core.media.PhotoIndexer
import com.recall.app.feature.recall.RecallViewModel
import com.recall.app.feature.snap.SnapViewModel
import com.recall.app.feature.vault.VaultViewModel

class RecallContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: RecallDatabase by lazy {
        RecallDatabase.build(appContext)
    }

    val preferencesStore: PreferencesStore by lazy {
        PreferencesStore(appContext)
    }

    val photoRepository: PhotoRepository by lazy {
        PhotoRepository(database.indexedPhotoDao())
    }

    val hybridAiEngine: HybridAiEngine by lazy {
        FirebaseHybridAiEngine()
    }

    val photoIndexer: PhotoIndexer by lazy {
        PhotoIndexer(
            context = appContext,
            photoRepository = photoRepository,
            hybridAiEngine = hybridAiEngine,
            preferencesStore = preferencesStore
        )
    }

    val mediaObserverCoordinator: MediaObserverCoordinator by lazy {
        MediaObserverCoordinator(appContext)
    }

    fun createRecallViewModel(): RecallViewModel = RecallViewModel(
        photoRepository = photoRepository,
        hybridAiEngine = hybridAiEngine
    )

    fun createSnapViewModel(): SnapViewModel = SnapViewModel(
        photoRepository = photoRepository,
        hybridAiEngine = hybridAiEngine,
        preferencesStore = preferencesStore
    )

    fun createVaultViewModel(): VaultViewModel = VaultViewModel(
        photoRepository = photoRepository,
        hybridAiEngine = hybridAiEngine,
        preferencesStore = preferencesStore
    )
}
