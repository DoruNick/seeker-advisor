package com.seeker_advisor

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.unit.sp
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

internal val periods = listOf("1H","24H","7D","30D","90D","1Y")
internal val days = listOf(1,1,7,30,90,365)
internal fun nearestTick(values: List<Tick>, fraction: Float): Int {
    val start=values.first().at
    val target=start+((values.last().at-start)*fraction.coerceIn(0f,1f).toDouble()).toLong()
    return values.indices.minBy { kotlin.math.abs(values[it].at-target) }
}

internal fun windowChange(rows: List<Tick>, duration: Long): BigDecimal? {
    if(rows.size<2 || rows.last().at-rows.first().at < duration*0.99) return null
    val first=rows.first().value
    if(first.signum()<=0) return null
    return (rows.last().value-first).movePointRight(2).over(first)
}

@Composable internal fun Graph(values: List<Tick>) {
    if(values.size<2 || values.last().at<=values.first().at) {
        Text(tr("History unavailable","Istoric indisponibil"))
        return
    }
    val s=LocalSession.current
    val factor=s.factor
    if(factor==null) { Text(tr("Conversion unavailable","Conversie indisponibilă")); return }
    val start=values.first().at
    val duration=values.last().at-start
    val minimum=values.minOf { it.value }
    val maximum=values.maxOf { it.value }
    val pad=if(minimum==maximum) maximum.abs().movePointLeft(2).max(BigDecimal("0.00000001")) else BigDecimal.ZERO
    val low=(minimum-pad).max(BigDecimal.ZERO)
    val high=maximum+pad
    val range=high-low
    val grid=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.22f)
    val color=direction(values.last().value-values.first().value)
    var pointer by rememberSaveable(start,duration) { mutableFloatStateOf(1f) }
    val index=nearestTick(values,pointer)
    val selected=values[index]
    val points=remember(values) { values.map {
        Offset((it.at-start).toFloat()/duration, 1f-(it.value-low).over(range).toFloat())
    } }
    val locale=if(s.ro) java.util.Locale.forLanguageTag("ro") else java.util.Locale.ENGLISH
    val fmt=java.time.format.DateTimeFormatter.ofPattern(if(duration<=86400000L) "HH:mm" else "dd MMM",locale)
        .withZone(java.time.ZoneId.systemDefault())
    val unit=when {
        high*factor>=BigDecimal("1E12") -> 12
        high*factor>=BigDecimal("1E9") -> 9
        high*factor>=BigDecimal("1E6") -> 6
        else -> 0
    }
    val step=(range*factor).movePointLeft(unit).over(4.toBigDecimal())
    val digits=(step.scale()-step.precision()+2).coerceIn(2,18)
    val formatter=java.text.NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits=digits }
    Text(listOf("", "M", "B", "T")[if(unit==0) 0 else unit/3-1]+" "+s.unit,style=MaterialTheme.typography.labelSmall)
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.widthIn(max=104.dp).height(190.dp).padding(end=6.dp),verticalArrangement=Arrangement.SpaceBetween) {
            for(i in 0..4) Text(formatter.format((high*factor).movePointLeft(unit)-step*i.toBigDecimal()),
                fontSize=10.sp,lineHeight=12.sp,maxLines=2)
        }
        Column(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(190.dp).padding(vertical=7.dp)
                .pointerInput(Unit) { detectTapGestures { pointer=(it.x/size.width).coerceIn(0f,1f) } }
                .pointerInput(Unit) { detectHorizontalDragGestures { change,_ ->
                    change.consume()
                    pointer=(change.position.x/size.width).coerceIn(0f,1f)
                } }) {
                for(i in 0..4) {
                    val y=size.height*i/4
                    val x=size.width*i/4
                    drawLine(grid,Offset(0f,y),Offset(size.width,y))
                    drawLine(grid,Offset(x,0f),Offset(x,size.height))
                }
                val path=Path()
                points.forEachIndexed { i,p ->
                    val x=p.x*size.width
                    val y=p.y*size.height
                    if(i==0) path.moveTo(x,y) else path.lineTo(x,y)
                }
                drawPath(path,color,style=Stroke(2.dp.toPx()))
                val x=points[index].x*size.width
                val y=points[index].y*size.height
                drawLine(color,Offset(x,0f),Offset(x,size.height))
                drawLine(color,Offset(0f,y),Offset(size.width,y))
                drawCircle(color,4.dp.toPx(),Offset(x,y))
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                for(i in 0..2) Text(fmt.format(Instant.ofEpochMilli(start+duration*i/2)),fontSize=10.sp)
            }
        }
    }
    Slider(pointer,{pointer=it})
    Text((selected.value*factor).stripTrailingZeros().toPlainString()+" "+s.unit,color=color)
    Text(Instant.ofEpochMilli(selected.at).localTime(),style=MaterialTheme.typography.bodySmall)
    Line(tr("Low / high","Minim / maxim"),s.money(minimum)+" / "+s.money(maximum))
}

@Composable internal fun CoinChart(id:String, refresh:Int, initial:Int=1,target:BigDecimal?=null) {
    var interval by rememberSaveable(id) { mutableIntStateOf(initial) }
    Chips(periods,interval) { interval=it }
    Data("chart/$id/"+days[interval],refresh,showStamp=false) { root ->
        val rows=remember(root,interval) {
            val all=series(root.optJSONObject("data")?.optJSONArray("prices"),false)
            if(interval==0 && all.isNotEmpty()) all.filter { it.at>=all.last().at-3600000L } else all
        }
        Graph(rows)
        CompareHistory(rows,target)
    }
}

@Composable internal fun History(mint: String?, refresh: Int, target: BigDecimal? = null) {
    val candles=mint!=null
    val labels=if(candles) periods else periods.drop(1)
    var index by rememberSaveable(mint) { mutableIntStateOf(0) }
    Block(if(candles) tr("Price · candle close","Preț · închidere") else tr("Market cap","Capitalizare")) {
        Help(Topic.CHART)
        Chips(labels,index) { index=it }
        val route=if(candles) "history/$mint/"+labels[index].lowercase() else "cap/"+days[index+1]
        Data(route,refresh) { json ->
            val span=if(labels[index]=="1H") 3600000L else days[periods.indexOf(labels[index])]*86400000L
            val rows=remember(json,span) {
                val data=json.optJSONObject("data")
                val raw=if(candles) data?.optJSONObject("data")?.optJSONObject("attributes")?.optJSONArray("ohlcv_list")
                    else data?.optJSONObject("market_cap_chart")?.optJSONArray("market_cap")
                val end=Instant.parse(json.getString("fetchedAt")).toEpochMilli()
                series(raw,candles).filter { !candles || it.at in (end-span)..end }
            }
            if(rows.size>=2 && rows.last().at-rows.first().at < span*.9)
                Text(tr("Partial history · available dates only","Istoric parțial · doar date disponibile"))
            Graph(rows)
            CompareHistory(rows,target)
        }
    }
}

@Composable internal fun CompareHistory(rows:List<Tick>,target:BigDecimal?) {
    if(target==null || rows.size<2) return
    Text(when {
        target>rows.maxOf { it.value } -> tr("Target above observed high","Țintă peste maximul observat")
        target<rows.minOf { it.value } -> tr("Target below observed low","Țintă sub minimul observat")
        else -> tr("Target inside the observed range","Țintă în intervalul observat")
    })
}
