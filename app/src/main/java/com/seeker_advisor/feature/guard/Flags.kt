package com.seeker_advisor.feature.guard

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.seeker_advisor.show
import com.seeker_advisor.localTime
import com.seeker_advisor.core.Risk

@Composable
internal fun Flags(risk: Risk) {
    Text("GeckoTerminal score   " + risk.score.show("/100"), color = Color(guard.accent))
    Text("Mint authority   " + risk.mintAuthority)
    Text("Freeze authority   " + risk.freeze)
    Text("Honeypot flag   " + risk.honeypot)
    if ("yes" in listOf(risk.mintAuthority, risk.freeze, risk.honeypot))
        Text("Warning • risk flag detected", color = MaterialTheme.colorScheme.error)
    Text("Largest reported holder   " + risk.largest.show("%"))
    Text("Top 40 coverage may include pools. Unknown flags do not imply safety.")
    Text("Info fetched   " + risk.fetchedAt.localTime())
}
