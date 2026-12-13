package com.seeker_advisor

import androidx.compose.material3.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.seeker_advisor.core.*
import com.seeker_advisor.core.Module
import com.seeker_advisor.feature.guard.guard
import com.seeker_advisor.feature.pulse.pulse
import com.seeker_advisor.feature.radar.radar
import com.seeker_advisor.feature.recovery.recovery
import java.math.BigDecimal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
fun MarketPanel(module: Module, gateway: MarketGateway = SecureGateway) {
    val s = LocalSession.current
    val page = Destinations.modules.indexOf(module)+1
    var refresh by rememberSaveable { mutableIntStateOf(0) }
    if (module == pulse) {
        PulseScreen(refresh) { refresh++ }
        return
    }
    if (module == recovery) Portfolio()
    Search(page) { refresh++ }
    if (module == guard) Recent()
    if (module == radar) Watchlist(false)
    val mint = s.selections[page] ?: return
    key(mint) {
        val native = module == recovery && s.editing != null && s.visible().any { it.id==s.editing && it.native }
        if (native) Block("Solana · SOL") {
            Text(tr("Native SOL · open Wrapped SOL in other modules","SOL nativ · deschide Wrapped SOL în alte module"))
            OpenToken(WSOL)
        } else Identity(mint, refresh)
        if (module == guard) GuardReport(mint, refresh)
        else if (module == recovery) {
            var price by remember(native) { mutableStateOf<BigDecimal?>(null) }
            Data(if (native) "markets" else "solana/$mint/quote", refresh) { response ->
                LaunchedEffect(response,native,refresh) {
                    price = if (native) nativePrice(response) else response.attrs().optJSONObject("token_prices")?.num(mint)?.takeIf { it.signum()>0 }
                }
            }
            Investment(mint, price)
        }
        else {
            Results(refresh,module == radar, { gateway.quoteBySolanaMint(mint) }) { quote, fresh, poll ->
                Block(tr("Market price","Preț de piață")) {
                    Text(s.compact(quote.priceUsd), style = MaterialTheme.typography.headlineSmall, color = accent(page))
                    Text((if (!fresh) tr("Stale","Date vechi") else if (quote.cached) tr("Cached","Din cache") else tr("Updated","Actualizat")) + " · " + quote.observedAt.localTime(), style = MaterialTheme.typography.bodySmall)
                    Line("24h",quote.change.percent(),direction(quote.change))
                    if (module == radar) {
                        Line(tr("24h volume","Volum 24h"),s.compact(quote.volume))
                        Line(tr("Total reserves","Rezerve totale"),s.compact(quote.reserve))
                    }
                }
                if (module == radar) {
                    History(mint, refresh)
                    Alerts(mint, quote, fresh, poll)
                }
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
    val romanian = LocalSession.current.ro
    var failure by remember { mutableStateOf<String?>(null) }
    val interval = LocalSession.current.seconds
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, refresh, interval) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            pollMarket(monitor, load, onSuccess = {
                result = it
                poll++
                failure = null
            }, onFailure = { failure = accessMessage(it,romanian) }, waitForNext = { delay(interval * 1000) })
        }
    }
    failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (result == null && failure == null) LinearProgressIndicator()
    if (failure == null || monitor) result?.let { render(it, failure == null, poll) }
}

@Composable
internal fun Amount(label: String): BigDecimal? {
    var value by rememberSaveable { mutableStateOf("") }
    val rate = LocalSession.current.factor ?: return null
    var previous by rememberSaveable { mutableStateOf(rate.toPlainString()) }
    if (previous.toBigDecimal().compareTo(rate)!=0) {
        value = convertInput(value,previous.toBigDecimal(),rate)
        previous = rate.toPlainString()
    }
    val number = positive(value)
    OutlinedTextField(value, { value = it.take(41) }, singleLine = true,
        label = { Text(label) }, isError = value.isNotEmpty() && number == null)
    return number
}
