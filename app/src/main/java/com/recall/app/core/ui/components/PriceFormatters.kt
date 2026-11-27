package com.recall.app.core.ui.components

/**
 * Returns a trimmed price string if it represents a valid positive (> 0) numeric value,
 * or null if blank, "null", unparseable, or <= 0 (e.g., "0", "0.00", "$0.00", "₹0.00").
 */
fun String?.toNonZeroPriceOrNull(): String? {
    val trimmed = this?.trim() ?: return null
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
