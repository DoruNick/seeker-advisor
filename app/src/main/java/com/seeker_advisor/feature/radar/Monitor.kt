package com.seeker_advisor.feature.radar

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.seeker_advisor.show
import com.seeker_advisor.core.Quote
import com.seeker_advisor.Amount
import java.math.BigDecimal

@Composable
internal fun Monitor(quote: Quote) {
    Text("24h change   " + quote.change.show("%"))
    Text("24h volume   " + quote.volume.show())
    Text("Total reserves   " + quote.reserve.show())
    Text("On-screen alerts • refresh every 60s while open")
    Threshold("Price at or above", quote.priceUsd, true)
    Threshold("Volume at or below", quote.volume, false)
    Threshold("Reserves at or below", quote.reserve, false)
}

@Composable
private fun Threshold(label: String, actual: BigDecimal?, above: Boolean) {
    val threshold = Amount("$label (USD)") ?: return
    if (actual != null && (if (above) actual >= threshold else actual <= threshold))
        Text("Alert • $label " + threshold.show(), color = Color(radar.accent))
}
