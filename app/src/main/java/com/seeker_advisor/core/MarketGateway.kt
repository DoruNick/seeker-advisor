package com.seeker_advisor.core

import java.math.BigDecimal
import java.time.Instant

// Implement with a client for our backend only. No provider credentials on device.
interface MarketGateway {
    suspend fun quoteBySolanaMint(mint: String): Quote
}

data class Quote(val priceUsd: BigDecimal, val observedAt: Instant)
