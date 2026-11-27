package com.recall.app.core.ai

import com.recall.app.core.model.IndexedPhoto
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Prompts {

    fun photoIndexPrompt(ocrText: String, isScreenshot: Boolean): String = buildString {
        appendLine("Analyze this photo and its extracted OCR text. Return ONLY a valid JSON object (no markdown fences).")
        appendLine("Schema:")
        appendLine("{")
        appendLine("""  "category": "PRESCRIPTION | ORDER_SCREENSHOT | PRODUCT_PRICE | WARDROBE | RECEIPT | GENERAL",""")
        appendLine("""  "summary": "1 concise sentence describing what matters in this photo",""")
        appendLine("""  "tags": ["3 to 6 short lowercase keywords"],""")
        appendLine("""  "merchant": "store/brand/pharmacy name or null",""")
        appendLine("""  "orderNumber": "order or tracking ID or null",""")
        appendLine("""  "extractedPrice": "real non-zero price with currency symbol, or null if no real non-zero price is visible (never '0.00' or '$0.00')",""")
        appendLine("""  "garmentType": "if clothing: shirt/top/jacket/dress/pants/shoes/etc else null",""")
        appendLine("""  "garmentColor": "if clothing: primary color else null",""")
        appendLine("""  "garmentStyle": "if clothing: brief style/fabric else null"""")
        appendLine("}")
        appendLine("isScreenshot: $isScreenshot")
        appendLine("OCR text (may be empty):")
        appendLine(ocrText.take(1500))
    }

    fun memoryQaPrompt(query: String, candidates: List<IndexedPhoto>): String {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return buildString {
            appendLine("You are Recall, a private personal photo-memory assistant.")
            appendLine("Answer the user's question concisely using ONLY the indexed photo memories below.")
            appendLine("Cite exact numbers, dosages, prices, merchants, or dates when present. If not found, say so clearly.")
            appendLine()
            appendLine("Indexed memories:")
            candidates.take(10).forEachIndexed { idx, photo ->
                appendLine("[${idx + 1}] (${photo.category.label}, ${dateFmt.format(Date(photo.dateTakenMillis))}) ${photo.displayName}")
                appendLine("  Summary: ${photo.summary}")
                photo.merchant?.let { appendLine("  Merchant: $it") }
                photo.orderNumber?.let { appendLine("  Order#: $it") }
                photo.extractedPrice?.let { appendLine("  Price: $it") }
                photo.garmentType?.let {
                    appendLine("  Garment: ${listOfNotNull(photo.garmentColor, photo.garmentStyle, it).joinToString(" ")}")
                }
                if (photo.ocrText.isNotBlank()) {
                    appendLine("  OCR: ${photo.ocrText.replace("\n", " ").take(450)}")
                }
            }
            appendLine()
            appendLine("User question: $query")
        }
    }

    fun garmentAnalysisPrompt(): String = buildString {
        appendLine("Inspect the main clothing item in this photo. Return ONLY a valid JSON object (no markdown fences):")
        appendLine("{")
        appendLine("""  "type": "garment type (e.g. top, shirt, jacket, dress, jeans, sweater, sneakers)",""")
        appendLine("""  "color": "primary color (e.g. olive green, navy blue, cream)",""")
        appendLine("""  "pattern": "pattern (e.g. solid, striped, floral, plaid)",""")
        appendLine("""  "style": "concise style/cut/material (e.g. sleeveless linen casual)",""")
        appendLine("""  "description": "1 concise sentence describing this garment"""")
        appendLine("}")
    }

    fun compareGarmentPrompt(snapped: GarmentAttributes, matches: List<IndexedPhoto>): String = buildString {
        appendLine("You are a practical wardrobe assistant helping the user decide if they already own a similar piece.")
        appendLine("Snapped item in store: ${snapped.color} ${snapped.pattern} ${snapped.style} ${snapped.type} — ${snapped.description}")
        appendLine("Existing wardrobe matches:")
        matches.take(5).forEachIndexed { idx, item ->
            appendLine("- Match ${idx + 1}: ${item.summary} (${listOfNotNull(item.garmentColor, item.garmentStyle, item.garmentType).joinToString(" ")})")
        }
        appendLine("Give a concise 2-3 sentence comparison: highlight overlap vs differences, and a friendly buy-or-skip tip.")
    }

    fun virtualTryOnPrompt(garmentDescription: String): String = buildString {
        appendLine("Create a realistic, natural virtual try-on studio photo.")
        appendLine("Image 1 is the person. Image 2 is the garment to try on ($garmentDescription).")
        appendLine("Keep the person's face, hair, body proportions, pose, and lighting faithful to Image 1,")
        appendLine("and naturally dress them in the exact garment from Image 2 with realistic fabric drape and shadows.")
    }
}
