package com.seeker_advisor

import androidx.compose.material3.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.seeker_advisor.core.*
import com.seeker_advisor.core.Module
import com.seeker_advisor.feature.guard.Scanner
import com.seeker_advisor.feature.guard.Flags
import com.seeker_advisor.feature.guard.guard
import com.seeker_advisor.feature.pulse.Trends
import com.seeker_advisor.feature.pulse.pulse
import com.seeker_advisor.feature.radar.Monitor
import com.seeker_advisor.feature.radar.radar
import com.seeker_advisor.feature.recovery.Calculator
import com.seeker_advisor.feature.recovery.recovery
import java.math.BigDecimal
import java.math.MathContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

internal fun BigDecimal?.show(unit: String = " USD") =
    this?.round(MathContext(10))?.stripTrailingZeros()?.toPlainString()?.plus(unit) ?: "Unknown"

@Composable
fun MarketPanel(module: Module, gateway: MarketGateway = LocalGateway) {
    var mint by rememberSaveable { mutableStateOf("") }
    var requested by rememberSaveable { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    fun edit(value: String) {
        requested = null
        mint = value.trim().take(100)
    }
    if (module != pulse) {
        Text("Public Solana mint only • independent of Devnet wallet")
        if (module == guard) Scanner(::edit)
        OutlinedTextField(mint, ::edit, label = { Text("Mint address") },
            isError = mint.isNotEmpty() && !validMint(mint))
    }
    Button(onClick = { requested = mint; refresh++ },
        enabled = module == pulse || validMint(mint)) { Text("Refresh market data") }

    val target = requested ?: return
    key(target) {
        when (module) {
            pulse -> Results(refresh, load = { gateway.pulse() }) { result ->
                Trends(result)
            }
            guard -> Results(refresh, load = { gateway.risk(target) }) { risk ->
                Flags(risk)
            }
            radar, recovery -> Results(refresh, module == radar, { gateway.quoteBySolanaMint(target) }) { quote ->
                Text("Price   " + quote.priceUsd.show(), color = androidx.compose.ui.graphics.Color(module.accent))
                Text("Fetched   " + quote.observedAt)
                if (module == radar) Monitor(quote) else Calculator(quote.priceUsd)
            }
        }
    }
}

@Composable
private fun <T : Any> Results(
    refresh: Int, monitor: Boolean = false, load: suspend () -> T, render: @Composable (T) -> Unit
) {
    var result by remember { mutableStateOf<T?>(null) }
    var failed by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, refresh) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            do {
                try {
                    result = load()
                    failed = false
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failed = true
                    break
                }
                if (monitor) delay(60000)
            } while (monitor)
        }
    }
    when {
        failed -> Text("Data unavailable. Check the mint and USB gateway, then refresh.")
        result == null -> LinearProgressIndicator()
        else -> render(requireNotNull(result))
    }
}

@Composable
internal fun Amount(label: String): BigDecimal? {
    var value by rememberSaveable { mutableStateOf("") }
    val number = positive(value)
    OutlinedTextField(value, { value = it.take(41) }, singleLine = true,
        label = { Text(label) }, isError = value.isNotEmpty() && number == null)
    return number
}
