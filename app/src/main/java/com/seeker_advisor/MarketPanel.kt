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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
fun MarketPanel(module: Module, gateway: MarketGateway = SecureGateway) {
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
            pulse -> Results(refresh, load = { gateway.pulse() }) { result, _, _ ->
                Trends(result)
            }
            guard -> Results(refresh, load = { gateway.risk(target) }) { risk, _, _ ->
                Flags(risk)
            }
            radar, recovery -> Results(refresh, module == radar, { gateway.quoteBySolanaMint(target) }) { quote, fresh, poll ->
                Text("Price   " + quote.priceUsd.show(), color = androidx.compose.ui.graphics.Color(module.accent))
                Text("Fetched   " + quote.observedAt.localTime())
                if (module == radar) Monitor(quote, fresh, poll) else Calculator(quote.priceUsd)
            }
        }
    }
}

internal suspend fun <T> pollMarket(
    monitor: Boolean,
    load: suspend () -> T,
    onSuccess: (T) -> Unit,
    onFailure: (Exception) -> Unit,
    waitForNext: suspend (Long) -> Unit = { delay(it) }
) {
    do {
        try {
            onSuccess(load())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onFailure(e)
            if (!monitor || (e is AccessError && e.status !in 500..599)) return
        }
        if (monitor) waitForNext(60_000L)
    } while (monitor)
}

@Composable
private fun <T : Any> Results(
    refresh: Int, monitor: Boolean = false, load: suspend () -> T, render: @Composable (T, Boolean, Int) -> Unit
) {
    var poll by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<T?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, refresh) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            pollMarket(monitor, load, onSuccess = {
                result = it
                poll++
                failure = null
            }, onFailure = { failure = accessMessage(it) })
        }
    }
    failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (result == null && failure == null) LinearProgressIndicator()
    if (failure == null || monitor) result?.let { render(it, failure == null, poll) }
}

@Composable
internal fun Amount(label: String): BigDecimal? {
    var value by rememberSaveable { mutableStateOf("") }
    val number = positive(value)
    OutlinedTextField(value, { value = it.take(41) }, singleLine = true,
        label = { Text(label) }, isError = value.isNotEmpty() && number == null)
    return number
}
