package com.recall.app.feature.snap

import com.recall.app.core.ai.GarmentAttributes
import com.recall.app.core.model.IndexedPhoto
import com.recall.app.core.model.PhotoCategory

object GarmentMatcher {

    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "this", "that", "from", "your",
        "photo", "image", "item", "worn", "wearing", "style", "look"
    )

    fun rankWardrobeMatches(
        target: GarmentAttributes,
        library: List<IndexedPhoto>,
        maxResults: Int = 4
    ): List<IndexedPhoto> {
        if (library.isEmpty() || maxResults <= 0) return emptyList()

        val targetTypeTokens = tokenize(target.type)
        val targetColorTokens = tokenize(target.color)
        val targetStyleTokens = tokenize("${target.style} ${target.pattern}")
        val allTargetTokens = (
            targetTypeTokens +
                targetColorTokens +
                targetStyleTokens +
                tokenize(target.description)
            ).distinct()

        return library
            .mapNotNull { photo ->
                val score = scorePhoto(
                    photo = photo,
                    targetTypeRaw = target.type.trim().lowercase(),
                    targetColorRaw = target.color.trim().lowercase(),
                    targetTypeTokens = targetTypeTokens,
                    targetColorTokens = targetColorTokens,
                    targetStyleTokens = targetStyleTokens,
                    allTargetTokens = allTargetTokens
                )
                if (score > 0) ScoredPhoto(photo, score) else null
            }
            .sortedWith(
                compareByDescending<ScoredPhoto> { it.score }
                    .thenByDescending { it.photo.dateTakenMillis }
            )
            .take(maxResults)
            .map { it.photo }
    }

    private fun scorePhoto(
        photo: IndexedPhoto,
        targetTypeRaw: String,
        targetColorRaw: String,
        targetTypeTokens: List<String>,
        targetColorTokens: List<String>,
        targetStyleTokens: List<String>,
        allTargetTokens: List<String>
    ): Int {
        var matchScore = 0

        // 1. Garment type match (strongest attribute signal)
        val photoType = photo.garmentType?.trim()?.lowercase().orEmpty()
        if (photoType.isNotEmpty() && targetTypeRaw.isNotEmpty()) {
            if (photoType == targetTypeRaw || photoType.contains(targetTypeRaw) || targetTypeRaw.contains(photoType)) {
                matchScore += 30
            } else {
                val overlap = countOverlap(tokenize(photoType), targetTypeTokens)
                matchScore += overlap * 18
            }
        }

        // 2. Garment color match
        val photoColor = photo.garmentColor?.trim()?.lowercase().orEmpty()
        if (photoColor.isNotEmpty() && targetColorRaw.isNotEmpty()) {
            if (photoColor == targetColorRaw || photoColor.contains(targetColorRaw) || targetColorRaw.contains(photoColor)) {
                matchScore += 25
            } else {
                val overlap = countOverlap(tokenize(photoColor), targetColorTokens)
                matchScore += overlap * 15
            }
        }

        // 3. Garment style & pattern match
        val photoStyle = photo.garmentStyle?.trim()?.lowercase().orEmpty()
        if (photoStyle.isNotEmpty() && targetStyleTokens.isNotEmpty()) {
            val overlap = countOverlap(tokenize(photoStyle), targetStyleTokens)
            matchScore += (overlap * 12).coerceAtMost(24)
        }

        // 4. Tags overlap
        if (photo.tags.isNotEmpty() && allTargetTokens.isNotEmpty()) {
            val tagTokens = tokenize(photo.tags.joinToString(" "))
            val overlap = countOverlap(tagTokens, allTargetTokens)
            matchScore += (overlap * 8).coerceAtMost(24)
        }

        // 5. Summary overlap
        if (photo.summary.isNotBlank() && allTargetTokens.isNotEmpty()) {
            val summaryTokens = tokenize(photo.summary)
            val overlap = countOverlap(summaryTokens, allTargetTokens)
            matchScore += (overlap * 5).coerceAtMost(20)
        }

        // 6. Category weighting
        val categoryBonus = when {
            photo.category == PhotoCategory.WARDROBE -> 20
            photo.garmentType != null || photo.garmentColor != null || photo.garmentStyle != null -> 8
            matchScore > 0 && (photo.category == PhotoCategory.PRODUCT_PRICE || photo.category == PhotoCategory.ORDER_SCREENSHOT) -> 4
            else -> 0
        }

        val total = matchScore + categoryBonus
        // Exclude non-wardrobe photos that have zero attribute/token overlap
        if (photo.category != PhotoCategory.WARDROBE && matchScore == 0) {
            return 0
        }
        return total
    }

    private fun tokenize(input: String): List<String> =
        input
            .lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .distinct()

    private fun countOverlap(a: List<String>, b: List<String>): Int {
        if (a.isEmpty() || b.isEmpty()) return 0
        val setB = b.toSet()
        return a.count { token ->
            token in setB || setB.any { other ->
                token.length >= 4 && other.length >= 4 && (token.startsWith(other) || other.startsWith(token))
            }
        }
    }

    private data class ScoredPhoto(
        val photo: IndexedPhoto,
        val score: Int
    )
}
