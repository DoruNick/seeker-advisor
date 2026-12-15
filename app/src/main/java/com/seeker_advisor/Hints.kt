package com.seeker_advisor

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import java.math.BigDecimal

internal fun scenario(base:BigDecimal, percent:Int) = base.multiply(percent.toBigDecimal()).movePointLeft(2)
internal fun difference(base:BigDecimal, value:BigDecimal) = (value-base).movePointRight(2).over(base)

@Composable internal fun Hints(reference:BigDecimal?, input:BigDecimal?, extra:Boolean=false, choose:(String)->Unit) {
    val s=LocalSession.current
    val rate=s.factor ?: return
    if(reference==null || reference.signum()<=0) return
    var open by rememberSaveable { mutableStateOf(false) }
    if(input!=null) {
        val delta=difference(reference,input)
        Line(if(extra) tr("Compared with cost","Față de cost") else tr("Change from current","Variație față de prezent"),delta.percent())
        if(input>=reference.movePointRight(1) || input<=reference.movePointLeft(1))
            Text(tr("Extreme scenario. This result is speculative.","Scenariu extrem. Rezultatul este speculativ."),color=MaterialTheme.colorScheme.error)
    }
    TextButton(onClick={open=!open}) {
        Text(tr("ⓘ Scenarios · ","ⓘ Scenarii · ")+s.money(reference))
    }
    if(open) {
        Text(if(extra) tr("Share of initial cost","Procent din costul inițial") else tr("Relative to current value","Față de valoarea curentă"))
        Chips(if(extra) listOf("5%","10%","20%") else listOf("−20%","−10%","−5%","0%","+5%","+10%","+20%"),-1) { i ->
            val pct=if(extra) listOf(5,10,20)[i] else listOf(80,90,95,100,105,110,120)[i]
            choose(scenario(reference*rate,pct).stripTrailingZeros().toPlainString())
        }
        Text(tr("Examples only. No forecast or financial advice.","Exemple orientative, fără predicții sau recomandări financiare."))
    }
}
