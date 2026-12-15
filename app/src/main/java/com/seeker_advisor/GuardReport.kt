package com.seeker_advisor

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.time.Instant
import java.time.Duration
import org.json.JSONObject

internal fun recentList(mint: String, previous: List<String>) = (listOf(mint) + previous).distinct().take(10)

@Composable internal fun Recent() {
    val s = LocalSession.current
    val recent = s.list("recent")
    if (recent.isEmpty()) return
    Block(tr("Recent scans","Analize recente")) {
        Chips(recent.map { s.get("label:$it",it.short()) + " · " + it.takeLast(4) },-1) {
            s.go(2,recent[it])
        }
    }
}

internal fun flag(a: JSONObject, field: String) = when (a.optString(field)) {
    "true","yes" -> "Yes"
    "false","no" -> "No"
    else -> "Unknown"
}

@Composable
private fun Explain(title: String, value: String, description: String) {
    var open by remember { mutableStateOf(false) }
    val color = when (value) {
        "Yes" -> MaterialTheme.colorScheme.error
        "No" -> direction(BigDecimal.ONE)
        else -> accent(3)
    }
    Surface(onClick = { open = !open }) {
        Column(Modifier.fillMaxWidth().padding(vertical=12.dp)) {
            Line("$title ⓘ",when(value) { "Yes" -> tr("Yes","Da"); "No" -> tr("No","Nu"); "Unknown" -> tr("Unknown","Necunoscut"); else -> value },color)
            if (open) Text(description,style=MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable internal fun Segments(parts: List<Pair<Color,BigDecimal>>, ring: Boolean) {
    if (parts.any { it.second.signum()<0 } || parts.sumOf { it.second }.compareTo(100.toBigDecimal())!=0) return
    Canvas(Modifier.fillMaxWidth().height(if (ring) 148.dp else 14.dp)) {
        var offset = 0f
        parts.forEach { (color,p) ->
            val ratio = p.toFloat()/100f
            if (ring) {
                val r = size.minDimension*.41f
                drawArc(color,offset*360-90,ratio*360,false,Offset(center.x-r,center.y-r),Size(r*2,r*2),style=Stroke(16.dp.toPx()))
            } else drawRect(color,Offset(size.width*offset,0f), Size(size.width*ratio,size.height))
            offset += ratio
        }
    }
}

@Composable internal fun GuardReport(mint: String, refresh: Int) {
    val s = LocalSession.current
    val context = LocalContext.current
    var created by remember(mint,refresh) { mutableStateOf<Instant?>(null) }
    var holderSummary by remember(mint,refresh) { mutableStateOf("Unknown") }
    Block(tr("GeckoTerminal Score","Scor GeckoTerminal")) {
        Help(Topic.SCORE)
        Text(tr("Not a guarantee of token safety.","Nu garantează siguranța tokenului."), color=accent(3))
        Data("solana/$mint/info",refresh) { json ->
            val a = json.attrs()
            LaunchedEffect(mint,json) {
                created=if(a.str("address")==mint) a.str("token_created_at")?.let { runCatching { Instant.parse(it) }.getOrNull() } else null
                if (a.str("address") == mint) s.put("recent", recentList(mint,s.list("recent")).joinToString(","))
            }
            val score = a.num("gt_score")?.takeIf { it.toDouble() in 0.0..100.0 }
            if (score != null) {
                val color = when {
                    score.toInt() < 40 -> MaterialTheme.colorScheme.error
                    score.toInt() < 70 -> accent(3)
                    else -> direction(BigDecimal.ONE)
                }
                Canvas(Modifier.fillMaxWidth().height(100.dp)) {
                    val r = minOf(size.width/2,size.height)-12.dp.toPx()
                    val origin = Offset(center.x-r,size.height-r-6.dp.toPx())
                    drawArc(color.copy(alpha=.16f),180f,180f,false,origin,Size(r*2,r*2),style=Stroke(12.dp.toPx()))
                    drawArc(color,180f,score.toFloat()*1.8f,false,origin,Size(r*2,r*2),style=Stroke(12.dp.toPx()))
                }
            }
            Text(score?.show("/100") ?: tr("Unknown","Necunoscut"),Modifier.fillMaxWidth(),textAlign=androidx.compose.ui.text.style.TextAlign.Center,style=MaterialTheme.typography.headlineMedium)
            val fields = listOf(
                Triple(tr("Mint authority","Autoritate de emisiune"),"mint_authority",tr("An active authority can mint more units.","O autoritate activă poate emite unități noi.")),
                Triple(tr("Freeze authority","Autoritate de blocare"),"freeze_authority",tr("An active authority can freeze token accounts.","Poate bloca conturile tokenului.")),
                Triple("Honeypot","is_honeypot",tr("A positive signal indicates possible restrictions on selling.","Un semnal pozitiv indică posibile restricții la vânzare.")))
            Text(tr("Security analysis","Analiza securității"),style=MaterialTheme.typography.titleMedium)
            fields.forEach { (label,field,desc) -> Explain(label,flag(a,field),desc) }
            fun localized(value: String) = when(value) {
                "Yes" -> s.tr("Yes","Da")
                "No" -> s.tr("No","Nu")
                "Unknown" -> s.tr("Unknown","Necunoscut")
                else -> value
            }
            val report = listOf("Seeker Advisor · Token Guard", "Solana $mint",
                "GeckoTerminal " + localized(score.show("/100")), fields.joinToString("\n") { it.first+" "+localized(flag(a,it.second)) },
                tr("Largest reported address","Adresa principală")+" · "+localized(holderSummary.trim()), tr("Not a guarantee of token safety.","Nu garantează siguranța tokenului."),
                tr("Powered by CoinGecko API · fetched ","Date CoinGecko API · preluate la ") + json.stamp(), tr("Analysis · ","Analiză · ")+Instant.now().localTime()).joinToString("\n")
            OutlinedButton(onClick = {
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT,report)
                },null))
            }) { Text(tr("Share report","Distribuie raportul")) }
        }
    }
    Block(tr("Holder distribution","Distribuția deținerilor")) {
        Help(Topic.HOLDERS)
        Data("solana/$mint/holders",refresh) { json ->
            val holders = json.attrs().optJSONArray("holders")?.objects().orEmpty().sortedBy { it.optInt("rank",999) }.take(10)
            val first = holders.firstOrNull()
            val largest = first?.num("percentage")?.takeIf { it.signum()>=0 && it<=100.toBigDecimal() }
            val parts = holderParts(holders.map { it.num("percentage") })
            val top = parts?.let { it[0]+it[1] }
            val label = first?.str("label").orEmpty()
            LaunchedEffect(largest) { holderSummary = largest.show("%")+" "+label }
            val colors = listOf(accent(2),accent(4),if(s.light) Color(0xFF536176) else Color(0xFFAAB4C5))
            if (parts!=null) Segments(colors.zip(parts),true)
            val labels = listOf(tr("Largest address","Adresa principală"),
                tr("Other top addresses","Alte adrese din top"),tr("Other holders","Restul deținătorilor"))
            labels.forEachIndexed { index,name ->
                Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                    Text("●  ",color=colors[index])
                    Line(name,parts?.get(index).percent(),colors[index])
                }
            }
            HorizontalDivider()
            Line("Top " + holders.size, top.percent())
            Explain(tr("Largest address ","Adresa principală ")+label,largest.percent(),
                tr("High concentration warrants review. Accounts may belong to pools or protocols, not individuals.",
                "Concentrarea necesită verificare. Adresele pot aparține pool-urilor sau protocoalelor."))
        }
        Text(tr("Up to 10 addresses, including pools and protocols.","Maximum 10 de adrese, inclusiv pool-uri și protocoale."))
    }
    Block(tr("Market fundamentals","Date de piață")) {
        Help(Topic.LIQUIDITY)
        Data("solana/$mint/quote",refresh) { json ->
            val a = json.attrs()
            Line(tr("Volume · 24h","Volum · 24h"),s.compact(a.optJSONObject("h24_volume_usd")?.num(mint)))
            Line(tr("Total reserves","Rezerve totale"),s.compact(a.optJSONObject("total_reserve_in_usd")?.num(mint)))
        }
        val days=created?.takeUnless { it.isAfter(Instant.now()) }?.let { Duration.between(it,Instant.now()).toDays() }
        Line(tr("Token age","Vârsta tokenului"),days?.let { "$it "+tr("days","zile") }
            ?: tr("Not available from provider","Indisponibilă la furnizor"))
        Data("solana/$mint/pools",refresh) { json ->
            val pool = json.optJSONObject("data")?.optJSONArray("data")?.optJSONObject(0)?.optJSONObject("attributes")
            Text(pool?.str("name") ?: tr("Unknown","Necunoscut"))
            val age = runCatching { Duration.between(Instant.parse(pool?.str("pool_created_at")),Instant.now()).toDays() }.getOrNull()
            Line(tr("Pool age","Vârsta pool-ului"),age?.let { "$it "+tr("days","zile") } ?: tr("Unknown","Necunoscut"))
            Line(tr("Pool liquidity","Lichiditate pool"),s.compact(pool?.num("reserve_in_usd")))
            val tx = pool?.optJSONObject("transactions")?.optJSONObject("h24")
            Line(tr("Buys / sells · 24h","Cumpărări / vânzări · 24h"),(tx?.str("buys") ?: "—")+" / "+(tx?.str("sells") ?: "—"))
        }
    }
}

internal fun holderParts(percentages: List<BigDecimal?>): List<BigDecimal>? {
    if(percentages.isEmpty() || percentages.any { it==null || it.signum()<0 }) return null
    val known = percentages.filterNotNull()
    val total = known.sumOf { it }
    if(total>100.toBigDecimal()) return null
    return listOf(known.first(),total-known.first(),100.toBigDecimal()-total)
}
