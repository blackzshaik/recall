package com.recall.app.core.media

import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

object OcrExtractor {
    private const val TAG = "OcrExtractor"

    private val recognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun extractText(bitmap: Bitmap): String = suspendCancellableCoroutine { continuation ->
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(inputImage)
            .addOnSuccessListener { visionText ->
                if (continuation.isActive) {
                    continuation.resume(visionText.text.trim())
                }
            }
            .addOnFailureListener { error ->
                Log.w(TAG, "ML Kit OCR failed: ${error.message}")
                if (continuation.isActive) {
                    continuation.resume("")
                }
            }
            .addOnCanceledListener {
                if (continuation.isActive) {
                    continuation.resume("")
                }
            }
    }
}
