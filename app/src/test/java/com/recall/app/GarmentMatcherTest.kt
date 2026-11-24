package com.recall.app

import com.recall.app.core.ai.GarmentAttributes
import com.recall.app.core.model.IndexedPhoto
import com.recall.app.core.model.InferenceSource
import com.recall.app.core.model.PhotoCategory
import com.recall.app.feature.snap.GarmentMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GarmentMatcherTest {

    private val snappedOliveTop = GarmentAttributes(
        type = "top",
        color = "olive green",
        pattern = "solid",
        style = "sleeveless linen casual",
        description = "Olive green sleeveless linen casual top"
    )

    @Test
    fun wardrobeCategoryOutranksNonWardrobeWithSameAttributes() {
        val wardrobePhoto = samplePhoto(
            id = 1L,
            category = PhotoCategory.WARDROBE,
            garmentType = "top",
            garmentColor = "olive green",
            garmentStyle = "sleeveless casual",
            dateTakenMillis = 1_000L
        )
        val orderPhoto = samplePhoto(
            id = 2L,
            category = PhotoCategory.ORDER_SCREENSHOT,
            garmentType = "top",
            garmentColor = "olive green",
            garmentStyle = "sleeveless casual",
            dateTakenMillis = 2_000L
        )

        val ranked = GarmentMatcher.rankWardrobeMatches(
            target = snappedOliveTop,
            library = listOf(orderPhoto, wardrobePhoto)
        )

        assertEquals(listOf(1L, 2L), ranked.map { it.mediaStoreId })
    }

    @Test
    fun colorAndTypeMatchRanksAbovePartialMatches() {
        val exactMatch = samplePhoto(
            id = 10L,
            category = PhotoCategory.WARDROBE,
            garmentType = "top",
            garmentColor = "olive green",
            garmentStyle = "linen sleeveless",
            tags = listOf("olive", "top", "linen"),
            summary = "Olive green sleeveless linen top"
        )
        val colorOnlyMatch = samplePhoto(
            id = 11L,
            category = PhotoCategory.WARDROBE,
            garmentType = "trousers",
            garmentColor = "olive green",
            garmentStyle = "tailored"
        )
        val typeOnlyMatch = samplePhoto(
            id = 12L,
            category = PhotoCategory.WARDROBE,
            garmentType = "top",
            garmentColor = "navy blue",
            garmentStyle = "cotton"
        )

        val ranked = GarmentMatcher.rankWardrobeMatches(
            target = snappedOliveTop,
            library = listOf(colorOnlyMatch, typeOnlyMatch, exactMatch)
        )

        assertEquals(10L, ranked.first().mediaStoreId)
        assertEquals(listOf(10L, 12L, 11L), ranked.map { it.mediaStoreId })
    }

    @Test
    fun nonMatchingNonWardrobePhotosAreExcluded() {
        val prescription = samplePhoto(
            id = 20L,
            category = PhotoCategory.PRESCRIPTION,
            summary = "Amoxicillin 500mg prescription from clinic",
            tags = listOf("rx", "amoxicillin", "pharmacy")
        )
        val headphonesOrder = samplePhoto(
            id = 21L,
            category = PhotoCategory.ORDER_SCREENSHOT,
            summary = "Order #RCL-98421 wireless headphones confirmation",
            tags = listOf("order", "headphones")
        )
        val matchingWardrobe = samplePhoto(
            id = 22L,
            category = PhotoCategory.WARDROBE,
            garmentType = "top",
            garmentColor = "olive",
            summary = "Olive sleeveless tank top"
        )

        val ranked = GarmentMatcher.rankWardrobeMatches(
            target = snappedOliveTop,
            library = listOf(prescription, headphonesOrder, matchingWardrobe)
        )

        assertEquals(listOf(22L), ranked.map { it.mediaStoreId })
    }

    @Test
    fun equalScoresBreakTiesByMostRecentDateTaken() {
        val older = samplePhoto(
            id = 30L,
            category = PhotoCategory.WARDROBE,
            garmentType = "top",
            garmentColor = "olive green",
            dateTakenMillis = 1_700_000_000_000L
        )
        val newer = samplePhoto(
            id = 31L,
            category = PhotoCategory.WARDROBE,
            garmentType = "top",
            garmentColor = "olive green",
            dateTakenMillis = 1_760_000_000_000L
        )
        val middle = samplePhoto(
            id = 32L,
            category = PhotoCategory.WARDROBE,
            garmentType = "top",
            garmentColor = "olive green",
            dateTakenMillis = 1_730_000_000_000L
        )

        val ranked = GarmentMatcher.rankWardrobeMatches(
            target = snappedOliveTop,
            library = listOf(older, middle, newer)
        )

        assertEquals(listOf(31L, 32L, 30L), ranked.map { it.mediaStoreId })
    }

    @Test
    fun respectsMaxResultsAndHandlesEmptyInput() {
        val items = (1L..6L).map { id ->
            samplePhoto(
                id = id,
                category = PhotoCategory.WARDROBE,
                garmentType = "top",
                garmentColor = "olive green",
                dateTakenMillis = id * 1_000L
            )
        }

        val topTwo = GarmentMatcher.rankWardrobeMatches(snappedOliveTop, items, maxResults = 2)
        assertEquals(listOf(6L, 5L), topTwo.map { it.mediaStoreId })

        assertTrue(GarmentMatcher.rankWardrobeMatches(snappedOliveTop, emptyList()).isEmpty())
        assertTrue(GarmentMatcher.rankWardrobeMatches(snappedOliveTop, items, maxResults = 0).isEmpty())
    }

    private fun samplePhoto(
        id: Long,
        category: PhotoCategory,
        garmentType: String? = null,
        garmentColor: String? = null,
        garmentStyle: String? = null,
        tags: List<String> = emptyList(),
        summary: String = "",
        dateTakenMillis: Long = 1_750_000_000_000L
    ): IndexedPhoto = IndexedPhoto(
        mediaStoreId = id,
        contentUri = "content://media/external/images/media/$id",
        displayName = "photo_$id.png",
        bucketName = "Camera",
        isScreenshot = category == PhotoCategory.ORDER_SCREENSHOT || category == PhotoCategory.PRODUCT_PRICE,
        dateTakenMillis = dateTakenMillis,
        ocrText = "",
        category = category,
        summary = summary,
        tags = tags,
        garmentType = garmentType,
        garmentColor = garmentColor,
        garmentStyle = garmentStyle,
        inferenceSource = InferenceSource.ON_DEVICE_NANO
    )
}
