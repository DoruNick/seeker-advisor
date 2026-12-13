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

@Composable
internal fun Monitor(quote: Quote, fresh: Boolean, poll: Int) {
    Text("24h change   " + quote.change.show("%"), color = direction(quote.change))
    Text("24h volume   " + quote.volume.show())
    Text("Total reserves   " + quote.reserve.show())
    Text(if (fresh) "On-screen alerts • refresh every 60s while open"
        else "Last known quote • alerts paused until the next successful refresh")
    val price = Amount("Price at or above (USD)")
    val volume = Amount("Volume at or below (USD)")
    val reserves = Amount("Reserves at or below (USD)")
    val rules = quote.rules(price, volume, reserves)
    val hits = rules.filter { it.state == AlertState.TRIGGERED }
    var popup by remember { mutableStateOf(false) }
    val history = remember { AlertHistory() }

    // Show immediate inline feedback, but avoid interrupting partially typed amounts.
    // On fresh quotes, announce new matches once until they clear or limits change.
    LaunchedEffect(poll, fresh) {
        if (fresh && history.update(rules)) popup = true
        if (!fresh) popup = false
    }
    if (!fresh) return
    for (rule in rules) {
        when (rule.state) {
            AlertState.UNSET -> Unit
            AlertState.UNKNOWN -> Text(rule.label + " • data unavailable")
            AlertState.WAITING -> Text(rule.label + " • waiting for threshold")
            AlertState.TRIGGERED -> Text("Alert • " + rule.label + "   " + rule.actual.show() +
                (if (rule.above) " ≥ " else " ≤ ") + rule.limit.show(), color = Color(radar.accent))
        }
    }
    Button(enabled = rules.any { it.limit != null }, onClick = {
        popup = true
        history.update(rules)
    }) { Text("Check alerts now") }
    if (popup) {
        AlertDialog(onDismissRequest = { popup = false },
            title = { Text("Crypto Radar • " + hits.size + " triggered", color = Color(radar.accent)) },
            text = { Text(if (hits.isEmpty()) "No active threshold met with available data."
                else hits.joinToString("\n") { it.label + "   " + it.actual.show() }) },
            confirmButton = { TextButton(onClick = { popup = false }) { Text("OK") } })
    }
}
