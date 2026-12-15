package com.seeker_advisor.feature.radar

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import com.seeker_advisor.Amount
import com.seeker_advisor.core.Quote
import com.seeker_advisor.direction
import com.seeker_advisor.show
import java.math.BigDecimal

internal enum class AlertState { UNSET, UNKNOWN, WAITING, TRIGGERED }

internal data class Rule(
    val label: String, val actual: BigDecimal?, val limit: BigDecimal?, val above: Boolean
) {
    val state = when {
        limit == null -> AlertState.UNSET
        actual == null -> AlertState.UNKNOWN
        if (above) actual >= limit else actual <= limit -> AlertState.TRIGGERED
        else -> AlertState.WAITING
    }
}

internal fun Quote.rules(price: BigDecimal?, volumeLimit: BigDecimal?, reserveLimit: BigDecimal?) =
    listOf(Rule("Price", priceUsd, price, true), Rule("Volume", volume, volumeLimit, false),
        Rule("Reserves", reserve, reserveLimit, false))

internal class AlertHistory {
    private var previous = emptySet<Pair<String, BigDecimal?>>()

    fun update(rules: List<Rule>): Boolean {
        val active = rules.filter { it.state == AlertState.TRIGGERED }
            .map { it.label to it.limit?.stripTrailingZeros() }.toSet()
        val triggered = (active - previous).isNotEmpty()
        previous = active
        return triggered
    }
}

internal fun smartRules(q: Quote, limits: List<BigDecimal?>) = List(6) { i ->
    Rule(listOf("Price", "Volume", "Liquidity")[i / 2] + if (i%2 == 0) " ≥" else " ≤",
        listOf(q.priceUsd,q.volume,q.reserve)[i/2], limits[i], i%2 == 0)
}
