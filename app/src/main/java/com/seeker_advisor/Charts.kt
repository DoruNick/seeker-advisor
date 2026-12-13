package com.seeker_advisor

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import java.math.BigDecimal
import java.time.Instant

internal data class Tick(val at: Long, val value: BigDecimal)

internal fun series(rows: JSONArray?, candles: Boolean): List<Tick> {
    rows ?: return emptyList()
    return (0 until rows.length()).mapNotNull { index ->
        val row = rows.optJSONArray(index) ?: return@mapNotNull null
        val time = row.optLong(0)
        val value = row.optString(if (candles) 4 else 1).toBigDecimalOrNull()
        if (time > 0 && value != null && value.signum() >= 0)
            Tick(if (candles) time * 1000 else time, value) else null
    }.sortedBy { it.at }
}

@Composable internal fun Graph(values: List<Tick>, mini: Boolean = false) {
    if (values.size < 2) { Text(tr("Not available","Indisponibil")); return }
    val s = LocalSession.current
    var pointer by androidx.compose.runtime.saveable.rememberSaveable(values) { mutableFloatStateOf(1f) }
    val selected = values[(pointer * values.lastIndex).toInt()]
    val low = values.minOf { it.value }
    val range = (values.maxOf { it.value } - low).takeIf { it.signum() > 0 } ?: BigDecimal.ONE
    val color = direction(values.last().value - values.first().value)
    val grid = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.20f)
    if(!mini) Text("↑ "+s.compact(values.maxOf { it.value }),style=MaterialTheme.typography.labelSmall)
    Canvas(Modifier.fillMaxWidth().height(if (mini) 46.dp else 132.dp).padding(vertical=6.dp)) {
        if(!mini) for(i in 0..2) {
            val y=size.height*i/2
            drawLine(grid,Offset(0f,y),Offset(size.width,y),1.dp.toPx())
            val x=size.width*i/2
            drawLine(grid,Offset(x,0f),Offset(x,size.height),1.dp.toPx())
        }
        val path = Path()
        val duration = (values.last().at - values.first().at).coerceAtLeast(1)
        values.forEachIndexed { i, t ->
            val x = size.width * ((t.at - values.first().at).toFloat() / duration)
            val y = size.height * (1f - (t.value-low).divide(range, java.math.MathContext.DECIMAL64).toFloat())
            if (i == 0) path.moveTo(x,y) else path.lineTo(x,y)
            if (!mini && t == selected) {
                drawLine(color.copy(alpha=.45f), Offset(x,0f), Offset(x,size.height))
                drawCircle(color,4.dp.toPx(),Offset(x,y))
            }
        }
        drawPath(path,color,style=Stroke(2.dp.toPx()))
    }
    if (!mini) {
        Text("↓ "+s.compact(low),style=MaterialTheme.typography.labelSmall)
        val format = java.time.format.DateTimeFormatter.ofPattern(
            if(values.last().at-values.first().at<=86400000L) "HH:mm" else "dd MMM",
            if(s.ro) java.util.Locale.forLanguageTag("ro") else java.util.Locale.ENGLISH
        ).withZone(java.time.ZoneId.systemDefault())
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            val start=values.first().at
            for(i in 0..2) Text(format.format(Instant.ofEpochMilli(start+(values.last().at-start)*i/2)),
                style=MaterialTheme.typography.labelSmall)
        }
        Slider(pointer, { pointer = it })
        Text(s.money(selected.value))
        Text(Instant.ofEpochMilli(selected.at).localTime(),style = MaterialTheme.typography.bodySmall)
    }
}

@Composable internal fun History(mint: String?, refresh: Int) {
    val candles = mint != null
    val labels = if (candles) listOf("1H","24H","7D","30D") else listOf("24H","7D","30D","90D","1Y")
    var index by rememberSaveable { mutableIntStateOf(0) }
    Block(if (candles) tr("Price · candle close","Preț · închidere") else tr("Market cap","Capitalizare")) {
        Chips(labels,index) { index = it }
        val route = if (candles) "history/$mint/"+labels[index].lowercase() else "cap/"+listOf(1,7,30,90,365)[index]
        Data(route, refresh) { json ->
            val rows = if (candles) json.attrs().optJSONArray("ohlcv_list")
                else json.optJSONObject("data")?.optJSONObject("market_cap_chart")?.optJSONArray("market_cap")
            Graph(series(rows,candles))
        }
    }
}
