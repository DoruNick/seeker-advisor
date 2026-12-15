package com.seeker_advisor.core

import java.math.BigDecimal
import java.net.HttpURLConnection
import com.seeker_advisor.BuildConfig
import java.net.URL
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import androidx.compose.runtime.mutableStateOf
import java.io.IOException
import kotlinx.coroutines.withContext
import org.json.JSONObject

interface MarketGateway {
    suspend fun quoteBySolanaMint(mint: String): Quote
    suspend fun risk(mint: String): Risk
    suspend fun pulse(): Pulse
}

data class Quote(
    val priceUsd: BigDecimal, val observedAt: Instant,
    val volume: BigDecimal?, val reserve: BigDecimal?, val change: BigDecimal?, val cached: Boolean = false
)
data class Risk(val score: BigDecimal?, val mintAuthority: String, val freeze: String,
                val honeypot: String, val largest: BigDecimal?, val fetchedAt: Instant)
data class Trend(val id: String, val price: BigDecimal?, val day: BigDecimal?, val week: BigDecimal?)
data class Pulse(val cap: BigDecimal?, val dominance: BigDecimal?, val trends: List<Trend>,
                 val fetchedAt: Instant)

private fun JSONObject.number(key: String) = optString(key).toBigDecimalOrNull()
private fun JSONObject.attributes() = getJSONObject("data").getJSONObject("data").getJSONObject("attributes")
private fun JSONObject.time() = Instant.parse(getString("fetchedAt"))

class AccessError(val status: Int, val reason:String="", val retrySeconds:Long=60) : Exception()

object SecureGateway : MarketGateway {
    @Volatile internal var wallet=""
    internal suspend fun daily(op:String, address:String, proof:String="", code:String?=null) =
        remote(op,code,address,proof,true)

    val access = mutableStateOf<Boolean?>(null)
    val online = mutableStateOf<Boolean?>(null)
    val cache = MarketCache<JSONObject>()
    private val slots = Semaphore(3)
    @Volatile private var cooldown: Pair<Long,AccessError>? = null

    suspend fun health() {
        online.value = withContext(Dispatchers.IO) {
            val c = URL("https://${BuildConfig.MARKET_HOST}/health").openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 5000
                c.readTimeout = 5000
                c.instanceFollowRedirects = false
                c.responseCode == 200 && c.inputStream.bufferedReader().use {
                    JSONObject(it.readText()).optString("status") == "up"
                }
            } catch (_: Exception) { false } finally { c.disconnect() }
        }
    }

    suspend fun read(path: String, code: String? = null): JSONObject {
        if (code == null && access.value == false) throw AccessError(403)
        if (code != null) return remote(path, code).also {
            if (it.optBoolean("authorized")) { cache.clear(); access.value = true }
        }
        val ttl = when {
            path == "fx" || path.startsWith("contract/") -> 300_000L
            path.startsWith("search/") || path.endsWith("/info") -> 300_000L
            path.startsWith("chart/") || path.startsWith("cap/") || path.startsWith("history/") -> 300_000L
            else -> 60_000L
        }
        return cache.get(path, ttl) {
            slots.withPermit {
                cooldown?.let { if (android.os.SystemClock.elapsedRealtime() < it.first) throw it.second }
                try { remote(path, null) } catch (_: IOException) {
                    delay(1500)
                    remote(path, null)
                }
            }
        }
    }

    private suspend fun remote(path: String, code: String?, address:String=wallet, proof:String="", control:Boolean=false) = withContext(Dispatchers.IO) {
        val host = BuildConfig.MARKET_HOST
        val endpoint = "/v2/$path"
        val connection = URL("https://$host$endpoint").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = if (code == null) "GET" else "POST"
            signedHeaders(deviceKeys(), host, endpoint, code,address,proof).forEach { (name, value) ->
                connection.setRequestProperty(name, value)
            }
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 4000
            connection.readTimeout = 11000
            val status = connection.responseCode
            online.value = true
            if (status == 429) {
                val detail = runCatching { connection.errorStream?.bufferedReader()?.use { JSONObject(it.readText()) } }.getOrNull()
                val reason = detail?.optString("reason").orEmpty()
                val failure = AccessError(429,reason,detail?.optLong("retryAfter",60)?.coerceIn(5,3600) ?: 60)
                if (!control && reason in setOf("provider","device_minute","device_day","traffic","traffic_day"))
                    cooldown = (android.os.SystemClock.elapsedRealtime()+failure.retrySeconds*1000) to failure
                throw failure
            }
            if (status == 403 && code == null) { access.value = false; cache.clear() }
            if (status != 200) throw AccessError(status)
            if (!control && code == null) access.value = true
            connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
        } catch (e: IOException) {
            online.value = false
            throw e
        } finally {
            connection.disconnect()
        }
    }

    override suspend fun quoteBySolanaMint(mint: String): Quote {
        if(mint==com.seeker_advisor.NATIVE_SOL) {
            val previous=cache.peek("markets")
            val response=read("markets")
            val rows=response.getJSONArray("data")
            val coin=(0 until rows.length()).mapNotNull { rows.optJSONObject(it) }.first { it.optString("id")=="solana" }
            val price=requireNotNull(coin.number("current_price")).also { require(it.signum()>0) }
            return Quote(price,response.time(),coin.number("total_volume"),null,coin.number("price_change_percentage_24h"),response===previous || response.optBoolean("cached"))
        }
        require(validMint(mint))
        val previous = cache.peek("solana/$mint/quote")
        val response = read("solana/$mint/quote")
        return quoteFrom(response,mint,response===previous)
    }

    suspend fun quotes(mints:List<String>):Map<String,Quote> {
        require(mints.isNotEmpty() && mints.size<=20 && mints.all(::validMint))
        if(mints.size==1) return mapOf(mints.single() to quoteBySolanaMint(mints.single()))
        val path="quotes/"+mints.distinct().sorted().joinToString(",")
        val previous=cache.peek(path)
        val result=read(path)
        return mints.mapNotNull { m -> runCatching { m to quoteFrom(result,m,result===previous) }.getOrNull() }.toMap()
    }

    private fun quoteFrom(response:JSONObject,mint:String,previous:Boolean):Quote {
        val data = response.attributes()
        fun metric(name: String) = data.optJSONObject(name)?.number(mint)
        return Quote(requireNotNull(metric("token_prices")).also { require(it.signum() > 0) },
            response.time(), metric("h24_volume_usd"), metric("total_reserve_in_usd"),
            metric("h24_price_change_percentage"), previous || response.optBoolean("cached"))
    }

    override suspend fun risk(mint: String): Risk {
        require(validMint(mint))
        val info = read("solana/$mint/info")
        val data = info.attributes()
        require(data.getString("address") == mint)
        fun flag(name: String) = when (data.optString(name)) {
            "yes", "true" -> "yes"
            "no", "false" -> "no"
            else -> "unknown"
        }
        val largest = try {
            read("solana/$mint/holders").attributes().optJSONArray("holders")
                ?.optJSONObject(0)?.number("percentage")
        } catch (_: java.io.IOException) { null }
          catch (_: AccessError) { null }
          catch (_: org.json.JSONException) { null }
        return Risk(data.number("gt_score"), flag("mint_authority"), flag("freeze_authority"),
            flag("is_honeypot"), largest, info.time())
    }

    override suspend fun pulse(): Pulse {
        val global = read("global")
        val stats = global.getJSONObject("data").getJSONObject("data")
        val markets = read("markets")
        val rows = markets.getJSONArray("data")
        val trends = List(rows.length()) {
            val row = rows.getJSONObject(it)
            Trend(row.getString("id"), row.number("current_price"),
                row.number("price_change_percentage_24h_in_currency"),
                row.number("price_change_percentage_7d_in_currency"))
        }
        return Pulse(stats.optJSONObject("total_market_cap")?.number("usd"),
            stats.optJSONObject("market_cap_percentage")?.number("btc"), trends,
            minOf(global.time(), markets.time()))
    }
}
