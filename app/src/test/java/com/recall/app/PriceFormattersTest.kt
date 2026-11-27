package com.recall.app

import com.recall.app.core.ui.components.toNonZeroPriceOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PriceFormattersTest {

    @Test
    fun zeroPricesReturnNull() {
        assertNull("$0.00".toNonZeroPriceOrNull())
        assertNull("0".toNonZeroPriceOrNull())
        assertNull("0.00".toNonZeroPriceOrNull())
        assertNull("₹0.00".toNonZeroPriceOrNull())
        assertNull("€0,00".toNonZeroPriceOrNull())
    }

    @Test
    fun blankNullAndInvalidStringsReturnNull() {
        val nullString: String? = null
        assertNull(nullString.toNonZeroPriceOrNull())
        assertNull("".toNonZeroPriceOrNull())
        assertNull("   \t\n ".toNonZeroPriceOrNull())
        assertNull("null".toNonZeroPriceOrNull())
        assertNull("NULL".toNonZeroPriceOrNull())
        assertNull("Free".toNonZeroPriceOrNull())
        assertNull("-$12.50".toNonZeroPriceOrNull())
    }

    @Test
    fun validPositivePricesReturnTrimmedString() {
        assertEquals("$129.99", "$129.99".toNonZeroPriceOrNull())
        assertEquals("$129.99", "  $129.99  ".toNonZeroPriceOrNull())
        assertEquals("€42.50", "€42.50".toNonZeroPriceOrNull())
        assertEquals("€42,50", "€42,50".toNonZeroPriceOrNull())
        assertEquals("$38", "$38".toNonZeroPriceOrNull())
        assertEquals("$1,299.00", "$1,299.00".toNonZeroPriceOrNull())
    }
}
