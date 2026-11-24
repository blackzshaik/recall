package com.recall.app.core.media

data class IndexingProgress(
    val isRunning: Boolean = false,
    val processed: Int = 0,
    val total: Int = 0,
    val currentFileName: String? = null,
    val lastError: String? = null
)
