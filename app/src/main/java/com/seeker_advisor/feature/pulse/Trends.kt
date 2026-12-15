package com.seeker_advisor.feature.pulse

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.seeker_advisor.show
import com.seeker_advisor.direction
import com.seeker_advisor.localTime
import com.seeker_advisor.core.Pulse

@Composable
internal fun Trends(result: Pulse) {
    Text("Global market cap   " + result.cap.show())
    Text("BTC dominance   " + result.dominance.show("%"))
    for (id in listOf("bitcoin", "ethereum", "solana")) {
        val trend = result.trends.singleOrNull { it.id == id }
        HorizontalDivider()
        Text(id.uppercase() + "   " + (trend?.price).show(), color = Color(pulse.accent))
        Text("24h   " + (trend?.day).show("%"), color = direction(trend?.day))
        Text("7d   " + (trend?.week).show("%"), color = direction(trend?.week))
    }
    Text("Oldest fetch   " + result.fetchedAt.localTime())
}
