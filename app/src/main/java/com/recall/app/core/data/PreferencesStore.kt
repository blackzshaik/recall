package com.recall.app.core.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PreferencesStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _referencePersonPhotoUri = MutableStateFlow(prefs.getString(KEY_REFERENCE_PERSON_URI, null))
    val referencePersonPhotoUri: StateFlow<String?> = _referencePersonPhotoUri.asStateFlow()

    private val _staleDaysThreshold = MutableStateFlow(prefs.getInt(KEY_STALE_DAYS_THRESHOLD, DEFAULT_STALE_DAYS))
    val staleDaysThreshold: StateFlow<Int> = _staleDaysThreshold.asStateFlow()

    private val _hasCompletedInitialScan = MutableStateFlow(prefs.getBoolean(KEY_INITIAL_SCAN_DONE, false))
    val hasCompletedInitialScan: StateFlow<Boolean> = _hasCompletedInitialScan.asStateFlow()

    fun setReferencePersonPhotoUri(uri: String?) {
        prefs.edit().putString(KEY_REFERENCE_PERSON_URI, uri).apply()
        _referencePersonPhotoUri.value = uri
    }

    fun setStaleDaysThreshold(days: Int) {
        val safeDays = days.coerceIn(0, 365)
        prefs.edit().putInt(KEY_STALE_DAYS_THRESHOLD, safeDays).apply()
        _staleDaysThreshold.value = safeDays
    }

    fun setHasCompletedInitialScan(completed: Boolean) {
        prefs.edit().putBoolean(KEY_INITIAL_SCAN_DONE, completed).apply()
        _hasCompletedInitialScan.value = completed
    }

    companion object {
        private const val PREFS_NAME = "recall_preferences"
        private const val KEY_REFERENCE_PERSON_URI = "reference_person_photo_uri"
        private const val KEY_STALE_DAYS_THRESHOLD = "stale_days_threshold"
        private const val KEY_INITIAL_SCAN_DONE = "has_completed_initial_scan"
        const val DEFAULT_STALE_DAYS = 30
    }
}
