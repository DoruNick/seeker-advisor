package com.seeker_advisor

import androidx.compose.material3.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import com.seeker_advisor.core.validMint
import java.math.BigDecimal
import org.json.JSONObject

internal fun batchPath(mints: Collection<String>) =
    "batch/" + mints.filter(::validMint).distinct().sorted().joinToString(",")

internal fun batchTokens(root: JSONObject) = (root.optJSONObject("data")?.optJSONArray("data") ?: root.optJSONArray("data"))?.objects().orEmpty()
    .mapNotNull { it.optJSONObject("attributes") }.filter { validMint(it.optString("address")) }
    .associateBy { it.optString("address") }

@Composable internal fun Watchlist(full: Boolean, refresh: Int = 0) {
    val s = LocalSession.current
    val items = s.list("favorites")
    if (!full && items.isEmpty()) return
    Block(if (full) tr("Watchlist","Lista de urmărire") else tr("Favorites","Favorite")) {
        if (full) {
            var input by rememberSaveable { mutableStateOf("") }
            OutlinedTextField(input,{input=it.trimStart().take(50)},singleLine=true,label={Text(tr("Name, symbol or mint","Nume, simbol sau mint"))})
            if(input.trim().lowercase() in listOf("sol","solana")) {
                Text("Solana · SOL")
                Favorite(NATIVE_SOL)
            }
            Matches(input.trim()) { input=it }
            val candidate=input.trim()
            if(validMint(candidate)) Data("solana/$candidate/info") { root ->
                val token=root.attrs()
                if(token.str("address")==candidate) {
                    TokenRow(token) { }
                    OutlinedButton(enabled=candidate !in items,onClick={
                        s.put("label:$candidate",token.optString("name")+" · "+token.optString("symbol"))
                        s.put("favorites",(items+candidate).joinToString(","))
                        input=""
                    }) { Text(tr("Add to watchlist","Adaugă la favorite")) }
                } else Text(tr("No Solana mint identified","Niciun mint Solana identificat"))
            }
        }
        if (items.isEmpty()) Text(tr("No saved mints","Niciun token salvat"))
        if (!full) {
            Chips(items.map { if(it==NATIVE_SOL) "SOL" else s.get("label:$it",it.short()) },items.indexOf(s.selections[1])) { s.go(1,items[it]) }
        }
        if(full && NATIVE_SOL in items) {
            Data("markets",refresh) { result ->
                val coin=result.getJSONArray("data").objects().find { it.str("id")=="solana" }
                Column(Modifier.fillMaxWidth().clickable { s.go(1,NATIVE_SOL) }) {
                Logo(coin?.str("image"),"SOL")
                Line("Solana · SOL",s.money(nativePrice(result)))
                val change=coin?.num("price_change_percentage_24h")
                Line("24h",change.percent(),direction(change))
            }
            }
            Favorite(NATIVE_SOL)
            OpenToken(NATIVE_SOL)
            ExpandChart(NATIVE_SOL,refresh)
        }
        if(full) items.filterNot { it==NATIVE_SOL }.chunked(20).forEach { batch ->
            // Keep removal available even when prices cannot be loaded.
            var metadata by remember(batch) { mutableStateOf<Map<String,JSONObject>>(emptyMap()) }
            Data(batchPath(batch),refresh,showStamp=false) { result ->
                LaunchedEffect(result) { metadata = batchTokens(result) }
            }
            var prices by remember(batch) { mutableStateOf<JSONObject?>(null) }
            Data(batchPath(batch).replace("batch/","watch/"),refresh) { result ->
                LaunchedEffect(result) { prices = result.attrs() }
            }
            batch.forEach { mint ->
                HorizontalDivider()
                val token = metadata[mint]
                Column(Modifier.fillMaxWidth().testTag("watch-$mint").clickable { s.go(1,mint) }) {
                if (token!=null) TokenRow(token) { s.go(1,it) }
                else Text(s.get("label:$mint","Solana")+" · "+mint.short())
                Line(tr("Price","Preț"),s.money(prices?.optJSONObject("token_prices")?.num(mint)))
                val change = prices?.optJSONObject("h24_price_change_percentage")?.num(mint)
                Line("24h",change.percent(),direction(change))
                }
                Favorite(mint)
                if(token!=null) { OpenToken(mint); ExpandChart(mint,refresh) }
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

internal fun contractMint(id: String, root: JSONObject): String? {
    val data = root.optJSONObject("data") ?: return null
    if(data.str("id") != id) return null
    return data.str("mint")?.takeIf(::validMint)
}

@Composable private fun CoinLink(id: String) {
    if (id=="solana") {
        Text(tr("Native SOL · Wrapped SOL mint ","SOL nativ · mint Wrapped SOL ")+WSOL.short())
        OpenToken(NATIVE_SOL)
        Favorite(NATIVE_SOL)
    } else if (id.matches(Regex("[a-z0-9][a-z0-9-]{0,80}"))) {
        var check by rememberSaveable(id) { mutableStateOf(false) }
        if(!check) TextButton(onClick={check=true},contentPadding=PaddingValues(horizontal=4.dp)) {
            Text(tr("Check Solana mint","Verifică mintul Solana"))
        } else Data("contract/$id",unavailable=tr("Verification unavailable","Verificare indisponibilă")) { root ->
            val mint = contractMint(id,root)
            if (mint != null) {
                Text(tr("Solana mint identified · ","Mint Solana identificat · ")+mint.short())
                OpenToken(mint)
                Favorite(mint)
            } else if(root.optJSONObject("data")?.str("id")!=id) Text(tr("Verification unavailable","Verificare indisponibilă"))
            else Text(tr("No Solana mint identified","Niciun mint Solana identificat"))
            TextButton(onClick={check=false}) { Text(tr("Close","Închide")) }
        }
    } else Text(tr("No Solana mint identified","Niciun mint Solana identificat"))
}

@Composable private fun MarketEntry(coin: JSONObject, field: String? = null, rank:Int?=null) {
    val s=LocalSession.current
    val details=coin.optJSONObject("data")
    val price=coin.num("usd")?:coin.num("current_price")?:details?.num("price")
    val symbol=coin.optString("symbol").uppercase()
    val id=coin.optString("id")
    var expanded by rememberSaveable(id) { mutableStateOf(false) }
    Surface(onClick={expanded=!expanded}) {
        Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Logo(coin.str("image") ?: coin.str("thumb"),symbol)
            Column(Modifier.weight(1f)) {
                Text((rank?.let { "#$it " }?:"")+symbol,style=MaterialTheme.typography.labelLarge)
                Text(coin.optString("name"),style=MaterialTheme.typography.bodySmall)
            }
            Column(Modifier.weight(1f)) {
                Text(s.compact(price))
                val delta=if(field!=null) coin.num(field) else details?.optJSONObject("price_change_percentage_24h")?.num("usd")
                Text(delta.percent(),color=direction(delta))
            }
            Text(if(expanded) "−" else "+")
        }
    }
    if(expanded) {
        Line(tr("Price","Preț"),s.money(price))
        coin.num("market_cap_rank")?.let { Line(tr("Market rank","Poziție după capitalizare"),"#$it") }
        coin.num("market_cap")?.let { Line(tr("Market cap","Capitalizare"),s.compact(it)) }
        (coin.num("total_volume")?:coin.num("usd_24h_vol"))?.let { Line(tr("Volume 24h","Volum 24h"),s.compact(it)) }
        CoinLink(id)
    }
}

@Composable private fun Ranking(rows: List<JSONObject>, field: String, gain: Boolean) {
    Text(if (gain) tr("Top gainers","Creșteri") else tr("Top losers","Scăderi"),style=MaterialTheme.typography.titleMedium)
    val ranked = movers(rows,gain,field)
    if (ranked.isEmpty()) Text(tr("Not available","Indisponibil"))
    ranked.forEach { coin ->
        key(coin.optString("id")) {
            MarketEntry(coin,field)
        }
    }
}

@Composable internal fun PulseScreen(refresh: Int, update: () -> Unit) {
    val s = LocalSession.current
    var scope by rememberSaveable { mutableIntStateOf(0) }
    Help(Topic.PULSE)
    Button(onClick=update) { Text(tr("Refresh","Actualizează")) }
    Block(tr("Global overview","Piața globală")) {
        Data("global",refresh) { root ->
            val stats = root.getJSONObject("data").getJSONObject("data")
            val delta = stats.num("market_cap_change_percentage_24h_usd")
            Line(tr("Global cap","Capitalizare"), s.compact(stats.optJSONObject("total_market_cap")?.num("usd")))
            Line("24h",delta.percent(),direction(delta))
            Line(tr("Volume 24h","Volum 24h"),s.compact(stats.optJSONObject("total_volume")?.num("usd")))
            Text(tr("Market dominance","Dominanța pieței"))
            val values = stats.optJSONObject("market_cap_percentage")
            val shares = values?.let(::dominance)
            if (shares == null) Line("BTC",values?.num("btc").percent())
            else {
                val colors = listOf(Color(0xFFF7C577),Color(0xFFBCA5FF),Color(0xFF63E8C4),Color(0xFF536176))
                Segments(colors.zip(shares),false)
                listOf("BTC","ETH","SOL",tr("Others","Altele")).forEachIndexed { i,name -> Row { Text("●  ",color=colors[i]); Line(name,shares[i].percent()) } }
            }
        }
    }
    History(null,refresh)
    Data("markets",refresh,showStamp=false) { root ->
        for (coin in root.getJSONArray("data").objects()) {
            val id = coin.optString("id")
            key(id) {
                val symbol = coin.optString("symbol").uppercase()
                Block(coin.optString("name")+" · "+symbol) {
                    Logo(coin.str("image"),symbol)
                    Text(s.money(coin.num("current_price")),style=MaterialTheme.typography.titleLarge)
                    listOf("24h","7d","30d","1y").forEach {
                        val change = coin.num("price_change_percentage_${it}_in_currency")
                        Line(it,change.percent(),direction(change))
                    }
                    Text(tr("Quote · ","Cotație · ")+runCatching { java.time.Instant.parse(coin.str("last_updated")).localTime() }.getOrElse { root.stamp() })
                    var open by rememberSaveable(id) { mutableStateOf(false) }
                    OutlinedButton(onClick={open=!open}) { Text(tr("90D & chart","90 zile și grafic") + if(open) " −" else " +") }
                    if(open) {
                        Data("chart/$id/90",refresh,showStamp=false) { json ->
                            val delta=windowChange(series(json.optJSONObject("data")?.optJSONArray("prices"),false),90*86400000L)
                            Line("90D",delta.percent(),direction(delta))
                        }
                        CoinChart(id,refresh,4)
                    }
                    CoinLink(id)
                }
            }
        }
    }
    Text(tr("Movers & trending","Evoluții și tendințe"),style=MaterialTheme.typography.titleLarge)
    Chips(listOf(tr("Global Market","Piața globală"),tr("Solana Ecosystem","Ecosistemul Solana")),scope) { scope=it }
    val windows=listOf("1h","24h","7d","30d","1y")
    var index by rememberSaveable { mutableIntStateOf(1) }
    val window=windows[index]
    Block(if (scope==0) "CoinGecko · Top 300" else tr("Solana ecosystem · top 100 by market cap","Ecosistem Solana · top 100 după capitalizare")) {
        Chips(windows,index) { index=it }
        Data(if(scope!=0) "ecosystem" else if(index==1) "movers" else "movers/$window",refresh) { root ->
            for (gain in listOf(true,false)) {
                if(scope==0) Ranking(root.getJSONObject("data").optJSONArray(if(gain) "top_gainers" else "top_losers")
                    ?.objects().orEmpty(),"usd_"+window+"_change",gain)
                else Ranking(root.getJSONArray("data").objects(),"price_change_percentage_"+window+"_in_currency",gain)
            }
        }
    }
    Block(if (scope==0) tr("Trending searches","Căutări populare") else tr("Trending pools · Solana","Pool-uri populare · Solana")) {
        Text(tr("Popularity is not a return ranking.","Popularitatea nu măsoară randamentul."))
        Data(if (scope==0) "trending" else "hot-pools",refresh) { json ->
            if (scope==0) json.getJSONObject("data").getJSONArray("coins").objects().take(7).forEachIndexed { i,row ->
                MarketEntry(row.getJSONObject("item"),rank=i+1)
            } else {
                val all=tokens(json).associateBy { it.str("address") }
                json.getJSONObject("data").getJSONArray("data").objects().take(7).forEach { pool ->
                    val attr=pool.optJSONObject("attributes") ?: return@forEach
                    val rel=pool.optJSONObject("relationships")
                    fun relation(k:String)=rel?.optJSONObject(k)?.optJSONObject("data")?.str("id")
                    val address=attr.str("address")
                    val mint=relation("base_token")?.takeIf { it.startsWith("solana_") }?.removePrefix("solana_")
                        ?.takeIf { validMint(it) && it!=address && all.containsKey(it) }
                    var expanded by rememberSaveable(address) { mutableStateOf(false) }
                    TextButton(onClick={expanded=!expanded}) { Text((if(expanded) "− " else "+ ")+(attr.str("name")?:tr("Unknown","Necunoscut"))) }
                    if(expanded) {
                        mint?.let { TokenRow(all.getValue(it)) { selected -> s.go(1,selected) } }
                        Line(tr("Base price","Preț de bază"),s.money(attr.num("base_token_price_usd")))
                        val change=attr.optJSONObject("price_change_percentage")?.num("h24")
                        Line("24h",change.percent(),direction(change))
                        Line(tr("Volume 24h","Volum 24h"),s.compact(attr.optJSONObject("volume_usd")?.num("h24")))
                        Line(tr("Pool liquidity","Lichiditate pool"),s.compact(attr.num("reserve_in_usd")))
                        Line("DEX",relation("dex")?:"—")
                        Text("Pool · "+(address?:"—"))
                        if(mint!=null) {
                            Text("Mint · "+mint)
                            OpenToken(mint)
                            Favorite(mint)
                        } else Text(tr("Mint verification unavailable","Verificare mint indisponibilă"))
                    }
                }
            }
        }
    }
    Watchlist(true,refresh)
}

@Composable private fun ExpandChart(mint:String, refresh:Int) {
    var open by rememberSaveable(mint) { mutableStateOf(false) }
    TextButton(onClick={open=!open}) { Text(tr("Chart","Grafic")+if(open) " −" else " +") }
    if(open) {
        if(mint==NATIVE_SOL) CoinChart("solana",refresh) else History(mint,refresh)
    }
}
