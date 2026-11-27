package com.recall.app.core.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.DownloadStatus
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.InferenceMode
import com.google.firebase.ai.InferenceSource as FirebaseInferenceSource
import com.google.firebase.ai.OnDeviceConfig
import com.google.firebase.ai.OnDeviceModelStatus
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.recall.app.core.model.IndexedPhoto
import com.recall.app.core.model.InferenceSource
import com.recall.app.core.model.PhotoCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.ConnectException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(PublicPreviewAPI::class)
class FirebaseHybridAiEngine : HybridAiEngine {

    private val _telemetry = MutableStateFlow(
        HybridTelemetry(
            onDeviceAvailable = false,
            totalOnDeviceCalls = 0,
            totalCloudFallbackCalls = 0,
            totalCloudStudioCalls = 0,
            lastSource = null
        )
    )
    override val telemetry: StateFlow<HybridTelemetry> = _telemetry.asStateFlow()

    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val nanoDownloadInFlight = AtomicBoolean(false)

    private val hybridModel: GenerativeModel by lazy {
        val ai = Firebase.ai(
            backend = GenerativeBackend.googleAI(),
            useLimitedUseAppCheckTokens = true
        )
        ai.generativeModel(
            modelName = AiModels.HYBRID_TEXT_MODEL,
            generationConfig = generationConfig {
                temperature = 0.2f
            },
            onDeviceConfig = OnDeviceConfig(mode = InferenceMode.PREFER_ON_DEVICE)
        )
    }

    private val cloudImageModel: GenerativeModel by lazy {
        val ai = Firebase.ai(
            backend = GenerativeBackend.googleAI(),
            useLimitedUseAppCheckTokens = true
        )
        ai.generativeModel(
            modelName = AiModels.CLOUD_IMAGE_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.TEXT, ResponseModality.IMAGE)
            },
            onDeviceConfig = OnDeviceConfig(mode = InferenceMode.ONLY_IN_CLOUD)
        )
    }

    private fun isFirebaseReady(): Boolean =
        runCatching { FirebaseApp.getApps(FirebaseApp.getInstance().applicationContext).isNotEmpty() }
            .getOrDefault(false)

    override suspend fun checkOnDeviceAvailability(): Boolean = withContext(Dispatchers.IO) {
        if (!isFirebaseReady()) {
            _telemetry.update { it.copy(onDeviceAvailable = false) }
            return@withContext false
        }
        val available = runCatching {
            val extension = hybridModel.onDeviceExtension
            val status = extension?.checkStatus()
            if (status == OnDeviceModelStatus.DOWNLOADABLE &&
                nanoDownloadInFlight.compareAndSet(false, true)
            ) {
                Log.i(TAG, "Gemini Nano is DOWNLOADABLE; triggering background download.")
                downloadScope.launch {
                    try {
                        extension.download().collect { downloadStatus ->
                            when (downloadStatus) {
                                is DownloadStatus.DownloadCompleted -> {
                                    Log.i(TAG, "Gemini Nano download completed.")
                                    _telemetry.update { it.copy(onDeviceAvailable = true) }
                                }
                                is DownloadStatus.DownloadFailed -> {
                                    Log.w(TAG, "Gemini Nano download failed: $downloadStatus")
                                }
                                else -> Unit
                            }
                        }
                    } catch (err: Exception) {
                        Log.w(TAG, "Gemini Nano background download interrupted", err)
                    } finally {
                        nanoDownloadInFlight.set(false)
                    }
                }
            }
            status == OnDeviceModelStatus.AVAILABLE
        }.getOrDefault(false)

        _telemetry.update { it.copy(onDeviceAvailable = available) }
        available
    }

    override suspend fun analyzePhotoForIndex(
        bitmap: Bitmap,
        ocrText: String,
        isScreenshot: Boolean
    ): AiResult<PhotoAnalysisResult> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        if (!isFirebaseReady()) {
            val fallback = heuristicPhotoAnalysis(ocrText, isScreenshot)
            return@withContext AiResult(
                data = fallback,
                source = InferenceSource.LOCAL_OCR_ONLY,
                latencyMs = System.currentTimeMillis() - start
            )
        }

        val response = runCatching {
            val prompt = Prompts.photoIndexPrompt(ocrText, isScreenshot)
            if (shouldUseTextOnlyIndexing(ocrText, isScreenshot)) {
                hybridModel.generateContent(prompt)
            } else {
                hybridModel.generateContent(
                    content {
                        image(bitmap)
                        text(prompt)
                    }
                )
            }
        }.onFailure { err ->
            Log.w(TAG, "Hybrid photo analysis failed, using local OCR heuristics", err)
        }.getOrNull()

        if (response == null || response.text.isNullOrBlank()) {
            val fallback = heuristicPhotoAnalysis(ocrText, isScreenshot)
            return@withContext AiResult(
                data = fallback,
                source = InferenceSource.LOCAL_OCR_ONLY,
                latencyMs = System.currentTimeMillis() - start
            )
        }

        val source = resolveHybridSource(response)
        recordSource(source)
        val parsed = parsePhotoAnalysisJson(response.text.orEmpty(), ocrText, isScreenshot)
        AiResult(
            data = parsed,
            source = source,
            latencyMs = System.currentTimeMillis() - start
        )
    }

    override suspend fun answerMemoryQuery(
        query: String,
        candidates: List<IndexedPhoto>
    ): AiResult<String> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        if (candidates.isEmpty()) {
            return@withContext AiResult(
                data = "I couldn't find any indexed photos matching \"$query\" yet. Try indexing more photos in the Vault tab.",
                source = InferenceSource.LOCAL_OCR_ONLY,
                latencyMs = System.currentTimeMillis() - start
            )
        }

        if (!isFirebaseReady()) {
            return@withContext AiResult(
                data = buildOfflineMemoryAnswer(query, candidates),
                source = InferenceSource.LOCAL_OCR_ONLY,
                latencyMs = System.currentTimeMillis() - start
            )
        }

        val response = runCatching {
            hybridModel.generateContent(Prompts.memoryQaPrompt(query, candidates))
        }.onFailure { err ->
            Log.w(TAG, "Hybrid memory Q&A failed, falling back to local summary", err)
        }.getOrNull()

        if (response == null || response.text.isNullOrBlank()) {
            return@withContext AiResult(
                data = buildOfflineMemoryAnswer(query, candidates),
                source = InferenceSource.LOCAL_OCR_ONLY,
                latencyMs = System.currentTimeMillis() - start
            )
        }

        val source = resolveHybridSource(response)
        recordSource(source)
        AiResult(
            data = response.text.orEmpty().trim(),
            source = source,
            latencyMs = System.currentTimeMillis() - start
        )
    }

    override suspend fun analyzeGarment(bitmap: Bitmap): AiResult<GarmentAttributes> =
        withContext(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            if (!isFirebaseReady()) {
                return@withContext AiResult(
                    data = defaultGarmentAttributes(),
                    source = InferenceSource.LOCAL_OCR_ONLY,
                    latencyMs = System.currentTimeMillis() - start
                )
            }

            val response = runCatching {
                hybridModel.generateContent(
                    content {
                        image(bitmap)
                        text(Prompts.garmentAnalysisPrompt())
                    }
                )
            }.onFailure { err ->
                Log.w(TAG, "Garment analysis failed", err)
            }.getOrNull()

            if (response == null || response.text.isNullOrBlank()) {
                return@withContext AiResult(
                    data = defaultGarmentAttributes(),
                    source = InferenceSource.LOCAL_OCR_ONLY,
                    latencyMs = System.currentTimeMillis() - start
                )
            }

            val source = resolveHybridSource(response)
            recordSource(source)
            AiResult(
                data = parseGarmentJson(response.text.orEmpty()),
                source = source,
                latencyMs = System.currentTimeMillis() - start
            )
        }

    override suspend fun compareGarmentToMatches(
        snapped: GarmentAttributes,
        matches: List<IndexedPhoto>
    ): AiResult<String> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        if (matches.isEmpty()) {
            return@withContext AiResult(
                data = "No similar ${snapped.color} ${snapped.type} found in your indexed wardrobe — this looks like a fresh addition!",
                source = InferenceSource.LOCAL_OCR_ONLY,
                latencyMs = System.currentTimeMillis() - start
            )
        }

        if (!isFirebaseReady()) {
            val top = matches.first()
            return@withContext AiResult(
                data = "You already have ${matches.size} similar wardrobe item(s), including \"${top.summary}\". Compare the fit and fabric before buying.",
                source = InferenceSource.LOCAL_OCR_ONLY,
                latencyMs = System.currentTimeMillis() - start
            )
        }

        val response = runCatching {
            hybridModel.generateContent(Prompts.compareGarmentPrompt(snapped, matches))
        }.onFailure { err ->
            Log.w(TAG, "Garment comparison failed", err)
        }.getOrNull()

        if (response == null || response.text.isNullOrBlank()) {
            val top = matches.first()
            return@withContext AiResult(
                data = "Found ${matches.size} potential match(es) in your wardrobe, closest being \"${top.summary}\".",
                source = InferenceSource.LOCAL_OCR_ONLY,
                latencyMs = System.currentTimeMillis() - start
            )
        }

        val source = resolveHybridSource(response)
        recordSource(source)
        AiResult(
            data = response.text.orEmpty().trim(),
            source = source,
            latencyMs = System.currentTimeMillis() - start
        )
    }

    override suspend fun generateVirtualTryOn(
        personBitmap: Bitmap,
        garmentBitmap: Bitmap,
        garmentDescription: String
    ): AiResult<TryOnResult> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        if (!isFirebaseReady()) {
            return@withContext AiResult(
                data = TryOnResult(
                    generatedBitmap = null,
                    caption = null,
                    requiresBlazeUpgrade = false,
                    errorMessage = "Firebase is not configured yet. Add app/google-services.json and run Firebase AI Logic init to enable Cloud Virtual Try-On."
                ),
                source = InferenceSource.CLOUD_STUDIO,
                latencyMs = System.currentTimeMillis() - start
            )
        }

        val result = runCatching {
            val response = cloudImageModel.generateContent(
                content {
                    image(personBitmap)
                    image(garmentBitmap)
                    text(Prompts.virtualTryOnPrompt(garmentDescription))
                }
            )
            recordSource(InferenceSource.CLOUD_STUDIO)
            val generatedBitmap = extractFirstBitmap(response)
            TryOnResult(
                generatedBitmap = generatedBitmap,
                caption = response.text?.trim()?.takeIf { it.isNotEmpty() },
                requiresBlazeUpgrade = false,
                errorMessage = if (generatedBitmap == null) {
                    "Cloud Studio responded without an image. Try a clearer photo of the garment."
                } else {
                    null
                }
            )
        }.getOrElse { err ->
            Log.w(TAG, "Cloud Virtual Try-On failed", err)
            val msg = err.message.orEmpty()
            val isOffline = isNetworkError(err)
            val blazeRequired = !isOffline && (
                msg.contains("billing", ignoreCase = true) ||
                    msg.contains("quota", ignoreCase = true) ||
                    msg.contains("403", ignoreCase = true) ||
                    msg.contains("429", ignoreCase = true) ||
                    msg.contains("PERMISSION_DENIED", ignoreCase = true) ||
                    msg.contains("RESOURCE_EXHAUSTED", ignoreCase = true)
                )
            TryOnResult(
                generatedBitmap = null,
                caption = null,
                requiresBlazeUpgrade = blazeRequired,
                errorMessage = when {
                    isOffline -> "You're offline — Cloud Virtual Try-On needs an internet connection. Your private Wardrobe Match still works locally!"
                    blazeRequired -> "Virtual Try-On (${AiModels.CLOUD_IMAGE_MODEL}) requires a Firebase Blaze billing plan or active AI Logic quota."
                    else -> "Virtual Try-On failed: ${msg.ifBlank { err.javaClass.simpleName }}"
                }
            )
        }

        AiResult(
            data = result,
            source = InferenceSource.CLOUD_STUDIO,
            latencyMs = System.currentTimeMillis() - start
        )
    }

    private fun extractFirstBitmap(response: GenerateContentResponse): Bitmap? {
        for (candidate in response.candidates) {
            for (part in candidate.content.parts) {
                when (part) {
                    is ImagePart -> return part.image
                    is InlineDataPart -> {
                        if (part.mimeType.startsWith("image/")) {
                            val bytes = part.inlineData
                            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            if (bmp != null) return bmp
                        }
                    }
                    else -> Unit
                }
            }
        }
        return null
    }

    private fun resolveHybridSource(response: GenerateContentResponse): InferenceSource {
        return if (response.inferenceSource == FirebaseInferenceSource.ON_DEVICE) {
            InferenceSource.ON_DEVICE_NANO
        } else {
            InferenceSource.CLOUD_FALLBACK
        }
    }

    private fun recordSource(source: InferenceSource) {
        _telemetry.update { current ->
            when (source) {
                InferenceSource.ON_DEVICE_NANO -> current.copy(
                    onDeviceAvailable = true,
                    totalOnDeviceCalls = current.totalOnDeviceCalls + 1,
                    lastSource = source
                )
                InferenceSource.CLOUD_FALLBACK -> current.copy(
                    totalCloudFallbackCalls = current.totalCloudFallbackCalls + 1,
                    lastSource = source
                )
                InferenceSource.CLOUD_STUDIO -> current.copy(
                    totalCloudStudioCalls = current.totalCloudStudioCalls + 1,
                    lastSource = source
                )
                InferenceSource.LOCAL_OCR_ONLY -> current.copy(
                    lastSource = source
                )
            }
        }
    }

    private fun parsePhotoAnalysisJson(
        rawText: String,
        ocrText: String,
        isScreenshot: Boolean
    ): PhotoAnalysisResult {
        val json = extractJsonObject(rawText) ?: return heuristicPhotoAnalysis(ocrText, isScreenshot)
        val catStr = json.optString("category", "GENERAL").uppercase().trim()
        val category = runCatching { PhotoCategory.valueOf(catStr) }
            .getOrDefault(heuristicPhotoAnalysis(ocrText, isScreenshot).category)
        val summary = json.optString("summary").takeIf { it.isNotBlank() }
            ?: heuristicPhotoAnalysis(ocrText, isScreenshot).summary
        val tagsJson = json.optJSONArray("tags")
        val tags = buildList {
            if (tagsJson != null) {
                for (i in 0 until tagsJson.length()) {
                    val t = tagsJson.optString(i).trim()
                    if (t.isNotEmpty()) add(t)
                }
            }
        }.ifEmpty { listOf(category.label.lowercase()) }

        return PhotoAnalysisResult(
            category = category,
            summary = summary,
            tags = tags,
            merchant = json.optNullableString("merchant"),
            orderNumber = json.optNullableString("orderNumber"),
            extractedPrice = sanitizePrice(json.optNullableString("extractedPrice")),
            garmentType = json.optNullableString("garmentType"),
            garmentColor = json.optNullableString("garmentColor"),
            garmentStyle = json.optNullableString("garmentStyle")
        )
    }

    private fun parseGarmentJson(rawText: String): GarmentAttributes {
        val json = extractJsonObject(rawText) ?: return defaultGarmentAttributes()
        return GarmentAttributes(
            type = json.optString("type", "garment").ifBlank { "garment" },
            color = json.optString("color", "neutral").ifBlank { "neutral" },
            pattern = json.optString("pattern", "solid").ifBlank { "solid" },
            style = json.optString("style", "casual").ifBlank { "casual" },
            description = json.optString("description", "Clothing item").ifBlank { "Clothing item" }
        )
    }

    private fun defaultGarmentAttributes(): GarmentAttributes = GarmentAttributes(
        type = "top",
        color = "neutral",
        pattern = "solid",
        style = "casual",
        description = "Garment captured for wardrobe comparison"
    )

    private fun heuristicPhotoAnalysis(ocrText: String, isScreenshot: Boolean): PhotoAnalysisResult {
        val lower = ocrText.lowercase()
        val category = when {
            listOf("rx", "mg", "dosage", "tablet", "capsule", "prescription", "pharmacy", "refill")
                .any { lower.contains(it) } -> PhotoCategory.PRESCRIPTION
            listOf("order #", "order id", "tracking", "delivered", "shipped", "estimated delivery")
                .any { lower.contains(it) } -> PhotoCategory.ORDER_SCREENSHOT
            listOf("receipt", "subtotal", "tax", "total due", "visa", "mastercard")
                .any { lower.contains(it) } -> PhotoCategory.RECEIPT
            isScreenshot && (lower.contains("$") || lower.contains("₹") || lower.contains("€") || lower.contains("add to cart")) ->
                PhotoCategory.PRODUCT_PRICE
            listOf("shirt", "dress", "jacket", "linen", "cotton", "denim", "sneaker", "wardrobe")
                .any { lower.contains(it) } -> PhotoCategory.WARDROBE
            else -> PhotoCategory.GENERAL
        }

        val priceMatch = Regex("""(\$|€|£|₹)\s?\d+(?:[.,]\d{2})?""")
            .findAll(ocrText)
            .mapNotNull { sanitizePrice(it.value) }
            .firstOrNull()
        val orderMatch = Regex("""(?i)(?:order\s*#?\s*|#)[A-Z0-9-]{5,}""").find(ocrText)?.value
        val snippet = ocrText.replace(Regex("\\s+"), " ").trim().take(120)
        val summary = if (snippet.isNotBlank()) {
            "${category.label}: $snippet"
        } else {
            if (isScreenshot) "Screenshot indexed locally" else "Photo indexed locally"
        }

        return PhotoAnalysisResult(
            category = category,
            summary = summary,
            tags = listOf(category.label.lowercase(), if (isScreenshot) "screenshot" else "photo"),
            orderNumber = orderMatch,
            extractedPrice = sanitizePrice(priceMatch)
        )
    }

    private fun buildOfflineMemoryAnswer(query: String, candidates: List<IndexedPhoto>): String {
        val top = candidates.take(3)
        return buildString {
            appendLine("Found ${candidates.size} local match(es) for \"$query\":")
            top.forEachIndexed { i, photo ->
                append("${i + 1}. [${photo.category.label}] ${photo.summary}")
                sanitizePrice(photo.extractedPrice)?.let { append(" • Price: $it") }
                photo.orderNumber?.let { append(" • Order: $it") }
                appendLine()
            }
        }.trim()
    }

    private fun extractJsonObject(raw: String): JSONObject? {
        val trimmed = raw.trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return runCatching { JSONObject(trimmed.substring(start, end + 1)) }.getOrNull()
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = optString(key).trim()
        return value.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    }

    private fun shouldUseTextOnlyIndexing(ocrText: String, isScreenshot: Boolean): Boolean {
        val trimmed = ocrText.trim()
        if (trimmed.length < TEXT_ONLY_OCR_MIN_CHARS) return false
        if (isScreenshot) return true
        val lower = trimmed.lowercase()
        return TEXT_ONLY_DOC_KEYWORDS.any { lower.contains(it) }
    }

    private fun isNetworkError(throwable: Throwable): Boolean {
        return generateSequence(throwable) { it.cause }.any { err ->
            err is UnknownHostException ||
                err is ConnectException ||
                err.message.orEmpty().contains("Unable to resolve host", ignoreCase = true) ||
                err.message.orEmpty().contains("network", ignoreCase = true)
        }
    }

    companion object {
        private const val TAG = "FirebaseHybridAiEngine"
        private const val TEXT_ONLY_OCR_MIN_CHARS = 60
        private val TEXT_ONLY_DOC_KEYWORDS = listOf(
            "rx", "mg", "dosage", "tablet", "capsule", "prescription", "pharmacy", "refill",
            "receipt", "subtotal", "tax", "total due", "order", "invoice", "tracking",
            "delivered", "shipped", "confirmation"
        )

        internal fun sanitizePrice(raw: String?): String? {
            val trimmed = raw?.trim() ?: return null
            if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) return null

            val numericChars = buildString(trimmed.length) {
                for (ch in trimmed) {
                    if (ch.isDigit() || ch == '.' || ch == ',' || ch == '-') {
                        append(ch)
                    }
                }
            }
            if (numericChars.none { it.isDigit() }) return null

            val normalized = when {
                numericChars.contains(',') && numericChars.contains('.') -> {
                    if (numericChars.lastIndexOf(',') > numericChars.lastIndexOf('.')) {
                        numericChars.replace(".", "").replace(',', '.')
                    } else {
                        numericChars.replace(",", "")
                    }
                }
                numericChars.contains(',') -> {
                    val afterComma = numericChars.substringAfterLast(',')
                    if (afterComma.length in 1..2 && afterComma.all { it.isDigit() }) {
                        numericChars.replace(',', '.')
                    } else {
                        numericChars.replace(",", "")
                    }
                }
                else -> numericChars
            }

            val amount = normalized.toDoubleOrNull() ?: return null
            return trimmed.takeIf { amount > 0.0 }
        }
    }
}
