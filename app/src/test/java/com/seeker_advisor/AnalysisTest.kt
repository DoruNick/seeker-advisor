package com.seeker_advisor

import com.seeker_advisor.core.*
import org.junit.Assert.*
import org.junit.Test

class AnalysisTest {
    @Test fun onlyPlainPublicKeys() {
        val wrapped = "So11111111111111111111111111111111111111112"
        assertTrue(validMint(wrapped))
        assertTrue(validMint("1".repeat(32)))
        assertFalse(validMint("1".repeat(33)))
        assertFalse(validMint("solana:$wrapped"))
        assertFalse(validMint("0".repeat(44)))
    }

    @Test fun decimalInputs() {
        assertEquals("0.001".toBigDecimal(), positive("0,001"))
        listOf("", "0", "-1", "NaN", "1e90", "1,2.3").forEach { assertNull(positive(it)) }
    }

    @Test fun profitAndLossAtBreakEven() {
        val quantity = "0.5".toBigDecimal()
        val cost = "20".toBigDecimal()
        fun at(price: String) = position(quantity, cost, price.toBigDecimal())
        assertEquals(0, at("40").pnl.signum())
        assertEquals(0, at("39").breakEven.compareTo("40".toBigDecimal()))
        assertEquals("-0.5".toBigDecimal(), at("39").pnl)
        assertEquals("0.5".toBigDecimal(), at("41").pnl)
    }
}
