package com.seeker_advisor

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import com.seeker_advisor.core.validMint
import java.math.BigDecimal
import org.json.JSONObject

internal fun batchPath(mints: Collection<String>) =
    "batch/" + mints.filter(::validMint).distinct().sorted().joinToString(",")

internal fun batchTokens(root: JSONObject) = root.optJSONArray("data")?.objects().orEmpty()
    .mapNotNull { it.optJSONObject("attributes") }.filter { validMint(it.optString("address")) }
    .associateBy { it.optString("address") }

@Composable internal fun Watchlist(full: Boolean, refresh: Int = 0) {
    val s = LocalSession.current
    val items = s.list("favorites")
    if (!full && items.isEmpty()) return
    Block(if (full) "Watchlist" else tr("Favorites","Favorite")) {
        if (full) {
            var input by rememberSaveable { mutableStateOf("") }
            OutlinedTextField(input,{input=it.trim().take(50)},singleLine=true,label={Text("Solana mint")})
            OutlinedButton(enabled=validMint(input) && input !in items,onClick={
                s.put("favorites",(items+input).joinToString(","))
                input=""
            }) { Text(tr("Add to watchlist","Adaugă la favorite")) }
        }
        if (items.isEmpty()) Text(tr("No saved mints","Niciun token salvat"))
        if (!full) {
            Chips(items.map { s.get("label:$it",it.short()) },items.indexOf(s.selections[1])) { s.go(1,items[it]) }
        } else items.chunked(20).forEach { batch ->
            // Keep removal available even when prices cannot be loaded.
            var prices by remember(batch) { mutableStateOf<JSONObject?>(null) }
            Data(batchPath(batch).replace("batch/","watch/"),refresh) { result ->
                LaunchedEffect(result) { prices = result.attrs() }
            }
            batch.forEach { mint ->
                HorizontalDivider()
                Text((s.get("label:$mint","Solana"))+" · "+mint.short())
                Line(tr("Price","Preț"),s.money(prices?.optJSONObject("token_prices")?.num(mint)))
                val change = prices?.optJSONObject("h24_price_change_percentage")?.num(mint)
                Line("24h",change.show("%"),direction(change))
                Favorite(mint)
                OpenToken(mint)
            }
        }
    }
}

internal fun dominance(stats: JSONObject): List<BigDecimal>? {
    val parts = listOf("btc","eth","sol").map { stats.num(it) ?: return null }
    val rest = 100.toBigDecimal() - parts.sumOf { it }
    return (parts + rest).takeIf { values -> values.all { it.signum() >= 0 } }
}

internal fun movers(rows: List<JSONObject>, gain: Boolean, field: String) = rows
    .filter { it.num(field)?.signum() == (if (gain) 1 else -1) }
    .sortedByDescending { it.num(field)?.abs() }.take(5)

@Composable private fun CoinLink(id: String) {
    if (id == "solana") {
        Text("Wrapped SOL · " + WSOL.short())
        OpenToken(WSOL)
        Favorite(WSOL)
    } else if (id.matches(Regex("[a-z0-9][a-z0-9-]{0,80}"))) {
        var check by rememberSaveable(id) { mutableStateOf(false) }
        TextButton(onClick={check=!check}) { Text(tr("Solana compatibility","Compatibilitate Solana")) }
        if (check) Data("contract/$id") { root ->
            val mint = root.optJSONObject("data")?.str("mint")
            if (mint != null && validMint(mint)) {
                Text(mint)
                OpenToken(mint)
                Favorite(mint)
            } else Text(tr("No verified Solana mint available","Mint Solana indisponibil"))
        }
    }
}

@Composable private fun Ranking(rows: List<JSONObject>, field: String, gain: Boolean) {
    Text(if (gain) tr("Top gainers","Creșteri") else tr("Top losers","Scăderi"),style=MaterialTheme.typography.titleMedium)
    val ranked = movers(rows,gain,field)
    if (ranked.isEmpty()) Text(tr("Not available","Indisponibil"))
    ranked.forEach { coin ->
        key(coin.optString("id")) {
            val delta = coin.num(field)
            Line(coin.optString("name")+" · "+coin.optString("symbol").uppercase(),delta.show("%"),direction(delta))
            CoinLink(coin.optString("id"))
        }
    }
}

@Composable internal fun PulseScreen(refresh: Int, update: () -> Unit) {
    val s = LocalSession.current
    var scope by rememberSaveable { mutableIntStateOf(0) }
    Button(onClick=update) { Text(tr("Refresh","Actualizează")) }
    Block(tr("Global overview","Piața globală")) {
        Data("global",refresh) { root ->
            val stats = root.getJSONObject("data").getJSONObject("data")
            val delta = stats.num("market_cap_change_percentage_24h_usd")
            Line(tr("Global cap","Capitalizare"), s.money(stats.optJSONObject("total_market_cap")?.num("usd")))
            Line("24h",delta.show("%"),direction(delta))
            Line(tr("Volume 24h","Volum 24h"),s.money(stats.optJSONObject("total_volume")?.num("usd")))
            Text(tr("Market dominance","Dominanța pieței"))
            val values = stats.optJSONObject("market_cap_percentage")
            val shares = values?.let(::dominance)
            if (shares == null) Line("BTC",values?.num("btc").show("%"))
            else {
                val colors = listOf(Color(0xFFF7C577),Color(0xFFBCA5FF),Color(0xFF63E8C4),Color(0xFF536176))
                Segments(colors.zip(shares),false)
                listOf("BTC","ETH","SOL",tr("Others","Altele")).forEachIndexed { i,name -> Line(name,shares[i].show("%")) }
            }
        }
    }
    History(null,refresh)
    Data("markets",refresh) { root ->
        for (coin in root.getJSONArray("data").objects()) {
            val id = coin.optString("id")
            key(id) {
                val symbol = coin.optString("symbol").uppercase()
                Block(coin.optString("name")+" · "+symbol) {
                    Logo(coin.str("image"),symbol)
                    Text(s.money(coin.num("current_price")),style=MaterialTheme.typography.titleLarge)
                    listOf("24h","7d").forEach {
                        val change = coin.num("price_change_percentage_${it}_in_currency")
                        Line(it,change.show("%"),direction(change))
                    }
                    val prices = coin.optJSONObject("sparkline_in_7d")?.optJSONArray("price")
                    Graph((0 until (prices?.length() ?: 0)).mapNotNull { i ->
                        prices?.optString(i)?.toBigDecimalOrNull()?.let { Tick(i.toLong(),it) }
                    },true)
                    CoinLink(id)
                }
            }
        }
    }
    Text(tr("Movers & trending","Evoluții și tendințe"),style=MaterialTheme.typography.titleLarge)
    Chips(listOf("Global Market","Solana Ecosystem"),scope) { scope=it }
    Block(if (scope==0) "24h · CoinGecko top 300" else "24h · Solana ecosystem · top 100 by market cap") {
        Data(if(scope==0) "movers" else "ecosystem",refresh) { root ->
            for (gain in listOf(true,false)) {
                if(scope==0) Ranking(root.getJSONObject("data").optJSONArray(if(gain) "top_gainers" else "top_losers")
                    ?.objects().orEmpty(),"usd_24h_change",gain)
                else Ranking(root.getJSONArray("data").objects(),"price_change_percentage_24h",gain)
            }
        }
    }
    Block(if (scope==0) tr("Trending searches","Căutări populare") else "Trending pools · Solana") {
        Text(tr("Popularity is not a return ranking.","Popularitatea nu măsoară randamentul."))
        Data(if (scope==0) "trending" else "hot-pools",refresh) { json ->
            if (scope==0) json.getJSONObject("data").getJSONArray("coins").objects().take(7).forEach {
                val coin = it.getJSONObject("item")
                Text(coin.optString("name")+" · "+coin.optString("symbol"))
                CoinLink(coin.optString("id"))
            } else {
                val base = json.getJSONObject("data").getJSONArray("data").objects().mapNotNull {
                    it.optJSONObject("relationships")?.optJSONObject("base_token")?.optJSONObject("data")
                        ?.str("id")?.removePrefix("solana_")
                }
                val all = tokens(json).associateBy { it.optString("address") }
                base.distinct().mapNotNull { all[it] }.take(7).forEach { token ->
                    TokenRow(token) { s.go(1,it) }
                    OpenToken(token.optString("address"))
                }
            }
        }
    }
    Watchlist(true,refresh)
}
