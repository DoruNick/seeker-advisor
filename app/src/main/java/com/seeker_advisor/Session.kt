package com.seeker_advisor

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.material3.*
import com.seeker_advisor.core.*
import java.math.BigDecimal
import java.time.Instant
import org.json.*
import kotlinx.coroutines.CancellationException

const val NATIVE_SOL = "native-sol"
internal fun assetKey(value: String) = value == NATIVE_SOL || validMint(value)
const val WSOL = "So11111111111111111111111111111111111111112"

internal class Session(context: Context) {
    private val prefs = context.getSharedPreferences("advisor", Context.MODE_PRIVATE)
    var page by mutableIntStateOf(0)
    var origin by mutableIntStateOf(0)
    var revision by mutableIntStateOf(0)
    var reset by mutableIntStateOf(0)
    var rate by mutableStateOf<BigDecimal?>(null)
    var wallet by mutableStateOf<String?>(null)
    var sync by mutableIntStateOf(0)
    var consumedSync = 0
    var investmentRequest by mutableStateOf<String?>(null)
    var editing by mutableStateOf<String?>(null)
    val selections = mutableStateMapOf<Int, String>()
    val transfers = mutableStateMapOf<Int, Int>()
    fun go(index: Int, mint: String? = null) {
        if (mint != null && assetKey(mint) && index in 1..3) {
            if (index == 3) { editing = null; investmentRequest = null }
            selections[index] = mint
            transfers[index] = (transfers[index] ?: 0) + 1
        }
        if (index == 5) origin = page
        page = index
    }
    fun get(key: String, fallback: String = ""): String {
        revision
        return prefs.getString(key, fallback) ?: fallback
    }
    fun put(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
        revision++
    }
    fun list(key: String) = get(key).split(",").filter { validMint(it) || (key=="favorites" && it==NATIVE_SOL) }.distinct()
    fun clear() {
        prefs.edit().clear().apply()
        SecureGateway.cache.clear()
        selections.clear()
        transfers.clear()
        sync = 0
        editing = null
        investmentRequest = null
        consumedSync = 0
        rate = null
        revision++
        reset++
        page = 0
    }
    val ro get() = get("language") == "ro"
    val light get() = get("theme") == "light"
    val eur get() = get("currency") == "EUR"
    val seconds get() = get("seconds").toLongOrNull() ?: 60L
    val unit get() = if (eur) "EUR" else "USD"
    val factor get() = if (eur) rate else BigDecimal.ONE
    fun compact(usd: BigDecimal?) = if (usd == null || factor == null) tr("Unknown", "Necunoscut")
        else (usd * requireNotNull(factor)).compact(unit)
    fun amount(usd:BigDecimal?) = if(usd==null || factor==null) tr("Unknown","Necunoscut")
        else (usd * requireNotNull(factor)).amountText(unit)
    fun money(usd: BigDecimal?) = if (usd == null || factor == null) tr("Unknown", "Necunoscut")
        else (usd * requireNotNull(factor)).show(" $unit")
    fun tr(en: String, romanian: String) = if (ro) romanian else en
}

internal val LocalSession = staticCompositionLocalOf<Session> { error("Session missing") }
@Composable internal fun tr(en: String, ro: String) = LocalSession.current.tr(en, ro)
internal fun String.short() = if (length < 15) this else take(6) + "…" + takeLast(5)
internal fun JSONObject.num(name: String) = optString(name).toBigDecimalOrNull()
internal fun JSONObject.str(name: String) = optString(name).takeUnless { it.isBlank() || it == "null" }
internal fun JSONObject.attrs(): JSONObject = getJSONObject("data").getJSONObject("data").getJSONObject("attributes")
internal fun JSONObject.stamp() = Instant.parse(getString("fetchedAt")).localTime()
internal fun JSONArray.objects() = (0 until length()).mapNotNull { optJSONObject(it) }

@Composable
internal fun Data(path: String, refresh: Int = 0, showStamp: Boolean = true, unavailable: String? = null, compactStamp:Boolean=false, content: @Composable (JSONObject) -> Unit) {
    val api = SecureGateway
    var value by remember(path) { mutableStateOf(api.cache.peek(path)) }
    val romanian = LocalSession.current.ro
    var failure by remember(path) { mutableStateOf<String?>(null) }
    var loading by remember(path) { mutableStateOf(true) }
    var cached by remember(path) { mutableStateOf(value != null) }
    LaunchedEffect(path, refresh) {
        loading = true
        try {
            val previous = api.cache.peek(path)
            val result = api.read(path)
            cached = result === previous || result.optBoolean("cached")
            value = result
            failure = null
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { failure = accessMessage(e,romanian) }
        finally { loading = false }
    }
    if (loading) LinearProgressIndicator()
    failure?.let { Text(unavailable ?: it, color = MaterialTheme.colorScheme.error) }
    value?.let {
        val label = when {
            failure != null -> tr("Stale", "Date vechi")
            cached -> tr("Cached", "Din cache")
            else -> tr("Updated", "Actualizat")
        }
        if(!showStamp && (failure!=null || (cached && !compactStamp))) Text(label,style=MaterialTheme.typography.labelSmall)
        if(showStamp) Text("$label · " + it.stamp(), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        content(it)
    }
}
