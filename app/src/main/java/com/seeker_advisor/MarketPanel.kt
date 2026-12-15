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
    Help(when(module) { radar -> Topic.RADAR; guard -> Topic.GUARD; else -> Topic.RECOVERY })
    Search(page) { refresh++ }
    if (module == guard) Recent()
    if (module == radar) Watchlist(false)
    val mint = s.selections[page] ?: return
    key(mint) {
        val native = mint==NATIVE_SOL
        if (native) Block("Solana · SOL") {
            Text(tr("Native SOL has no SPL mint. Its price and balance remain separate from WSOL.",
                "SOL nativ nu are mint SPL. Prețul și soldul sunt separate de WSOL."))
            if(module==guard) {
                Text(tr("This analysis covers the Wrapped SOL mint (WSOL), not native SOL.",
                    "Analiza se referă la mintul Wrapped SOL (WSOL), nu la SOL nativ."),color=accent(3))
                Text(WSOL)
            }
            Favorite(NATIVE_SOL)
            OpenToken(NATIVE_SOL)
        } else Identity(mint, refresh)
        if (module == guard) GuardReport(if(native) WSOL else mint, refresh)
        else if (module == recovery) {
            var price by remember(native) { mutableStateOf<BigDecimal?>(null) }
            Data(if (native) "markets" else "solana/$mint/quote", refresh, showStamp=s.editing==null, compactStamp=s.editing!=null) { response ->
                LaunchedEffect(response,native,refresh) {
                    price = if (native) nativePrice(response) else response.attrs().optJSONObject("token_prices")?.num(mint)?.takeIf { it.signum()>0 }
                }
            }
            Investment(mint, price)
        }
        else {
            Results(refresh,module == radar, { gateway.quoteBySolanaMint(mint) }) { quote, fresh, poll, manual, check ->
                Block(tr("Market price","Preț de piață")) {
                    Text(s.compact(quote.priceUsd), style = MaterialTheme.typography.headlineSmall, color = accent(page))
                    Text((if (!fresh) tr("Stale","Date vechi") else if (quote.cached) tr("Cached","Din cache") else tr("Updated","Actualizat")), style = MaterialTheme.typography.bodySmall)
                    Line("24h",quote.change.percent(),direction(quote.change))
                    if (module == radar) {
                        Line(tr("24h volume","Volum 24h"),s.compact(quote.volume))
                        Line(tr("Total reserves","Rezerve totale"),s.compact(quote.reserve))
                    }
                }
                if (module == radar) {
                    if(native) CoinChart("solana",refresh) else History(mint, refresh)
                    Alerts(mint, quote, fresh, poll,manual,check)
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
            if (!monitor || (e is AccessError && e.status !in 500..599 && !(e.status==429 && e.reason in setOf("busy","minute","device_minute","traffic","provider")))) return
        }
        if (monitor) waitForNext(60_000L)
    } while (monitor)
}

@Composable
private fun <T : Any> Results(
    refresh: Int, monitor: Boolean = false, load: suspend () -> T, render: @Composable (T, Boolean, Int, Boolean, () -> Unit) -> Unit
) {
    var requested by remember { mutableIntStateOf(0) }
    var completed by remember { mutableIntStateOf(0) }
    var manual by remember { mutableStateOf(false) }
    var poll by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<T?>(null) }
    val romanian = LocalSession.current.ro
    var failure by remember { mutableStateOf<String?>(null) }
    val interval = LocalSession.current.seconds
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, refresh, interval,requested) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            pollMarket(monitor, load, onSuccess = {
                result = it
                manual=completed!=requested
                completed=requested
                poll++
                failure = null
            }, onFailure = { completed=requested; failure = accessMessage(it,romanian) }, waitForNext = { delay(interval * 1000) })
        }
    }
    failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (result == null && failure == null) LinearProgressIndicator()
    if (failure == null || monitor) result?.let { render(it, failure == null, poll,manual) { if(completed==requested) requested++ } }
}

@Composable
internal fun Amount(label: String, reference: BigDecimal?=null, extra:Boolean=false): BigDecimal? {
    var value by rememberSaveable { mutableStateOf("") }
    val rate = LocalSession.current.factor ?: return null
    var previous by rememberSaveable { mutableStateOf(rate.toPlainString()) }
    if (previous.toBigDecimal().compareTo(rate)!=0) {
        value = convertInput(value,previous.toBigDecimal(),rate)
        previous = rate.toPlainString()
    }
    val number = positive(value)
    OutlinedTextField(value, { value = it }, singleLine = true,
        label = { Text(label) }, isError = value.isNotEmpty() && number == null)
    Hints(reference,number?.over(rate),extra) { value=it }
    return number
}
