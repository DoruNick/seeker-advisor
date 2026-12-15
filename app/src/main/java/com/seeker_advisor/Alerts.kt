package com.seeker_advisor

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import com.seeker_advisor.core.*
import com.seeker_advisor.feature.radar.*
import java.math.BigDecimal
import java.math.MathContext

internal fun notifyRadar(context: Context, mint: String, text: String) {
    if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
        != PackageManager.PERMISSION_GRANTED) return
    val manager = context.getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(NotificationChannel("radar","Crypto Radar",NotificationManager.IMPORTANCE_DEFAULT))
    val s=Session(context)
    val label=if(mint==NATIVE_SOL) "Solana · SOL" else s.get("label:$mint",mint.short())
    val note = NotificationCompat.Builder(context,"radar").setSmallIcon(android.R.drawable.ic_dialog_info)
        .setVisibility(android.app.Notification.VISIBILITY_PRIVATE).setContentIntent(radarIntent(context))
        .setContentTitle(label+" · Crypto Radar").setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setAutoCancel(true).build()
    manager.notify(mint, 15, note)
}

@Composable
internal fun Alerts(mint: String, quote: Quote, fresh: Boolean, poll: Int, manual:Boolean, check:()->Unit) {
    val s = LocalSession.current
    val context = LocalContext.current
    val keys = List(6) { "alert:$mint:$it" }
    val limits = keys.map { s.get(it).toBigDecimalOrNull()?.takeIf { n -> n.signum() > 0 } }
    val rules = smartRules(quote, keys.mapIndexed { i,k -> limits[i].takeUnless { s.get("$k:off")=="1" } })
    var checked by remember { mutableStateOf("") }
    var lastManual by remember { mutableIntStateOf(-1) }
    val hits = rules.filter { it.state == AlertState.TRIGGERED }
    val message = hits.joinToString("\n") { ruleName(rules.indexOf(it),s.ro) + " " + s.money(it.limit) + " · " + s.money(it.actual) }
    var popup by remember { mutableStateOf(false) }
    var edit by rememberSaveable { mutableIntStateOf(-1) }
    var draft by rememberSaveable { mutableStateOf("") }
    var oldRate by rememberSaveable { mutableStateOf(s.factor?.toPlainString()) }
    s.factor?.let { rate ->
        if (oldRate != rate.toPlainString()) {
            draft = oldRate?.let { convertInput(draft,it.toBigDecimal(),rate) }.orEmpty()
            oldRate = rate.toPlainString()
        }
    }
    LaunchedEffect(poll,fresh,limits,rules.map { it.limit }) {
        if (fresh) {
            val explicit=manual && lastManual!=poll
            val crossed=RadarMonitor.evaluate(context,mint,quote,explicit)
            checked=s.get("lastCheck:$mint")
            if(crossed || (manual && lastManual!=poll)) popup=true
            lastManual=poll
        }
        if (!fresh) popup = false
    }
    Block(tr("Smart Alerts","Alerte inteligente")) {
        Help(Topic.ALERT)
        MonitoringControls()
        val stamp=checked.ifBlank { s.get("lastCheck:$mint") }
        if(stamp.isNotBlank()) Text(tr("Last checked · ","Ultima verificare · ")+stamp)
        Text(tr("Target interval · ${s.seconds}s","Interval vizat · ${s.seconds}s"))
        Text(tr("Last quote · ","Ultima cotație · ") + quote.observedAt.localTime())
        rules.forEachIndexed { i, rule ->
            val limit = limits[i] ?: return@forEachIndexed
            val key = keys[i]
            val enabled = s.get("$key:off") != "1"
            val status = when {
                !enabled -> tr("Inactive","Inactivă")
                RadarMonitor.fast.value && RadarMonitor.timing.waiting(key) -> tr("Waiting for first check","Se așteaptă prima verificare")
                !fresh || rule.actual == null -> tr("Waiting","În așteptare")
                rule.state == AlertState.TRIGGERED -> tr("Active · Alert triggered","Activă · Alertă declanșată")
                else -> tr("Active · Waiting for threshold","Activă · Se așteaptă pragul")
            }
            HorizontalDivider()
            Text(ruleName(i,s.ro) + " " + s.money(limit))
            Line(status, s.money(rule.actual), if (fresh && rule.state == AlertState.TRIGGERED) accent(1) else LocalContentColor.current)
            androidx.compose.foundation.layout.Row {
                Switch(enabled,{ RadarMonitor.changed(key,s.seconds,it); s.put("$key:off", if (it) "" else "1") })
                TextButton(onClick = { edit = i; draft = s.factor?.multiply(limit)?.stripTrailingZeros()?.toPlainString().orEmpty() }) { Text(tr("Edit","Editează")) }
                TextButton(onClick = { RadarMonitor.changed(key,s.seconds,false); s.put(key,""); s.put("$key:hit",""); edit = -1 }) { Text(tr("Delete","Șterge")) }
            }
        }
        if (edit < 0) OutlinedButton(enabled=limits.any { it==null },onClick = { edit = limits.indexOfFirst { it == null }.coerceAtLeast(0); draft = "" }) {
            Text(tr("Add alert","Adaugă alertă"))
        } else {
            androidx.compose.foundation.layout.FlowRow { rules.indices.forEach { i -> FilterChip(edit==i,{ edit=i; draft="" },{ Text(ruleName(i,s.ro)) }) } }
            OutlinedTextField(draft,{ draft=it },label={ Text(tr("Threshold ","Prag ")+s.unit) })
            val amount = positive(draft)
            Hints(rules[edit].actual,s.factor?.let { amount?.over(it) }) { draft=it }
            Button(enabled=amount!=null && s.factor != null, onClick={
                val key = keys[edit]
                RadarMonitor.changed(key,s.seconds,true)
                s.put(key, amount!!.divide(s.factor!!,MathContext.DECIMAL128).toPlainString())
                s.put("$key:off","")
                edit = -1
            }) { Text(if (limits[edit] == null) tr("Save Alert","Salvează alerta") else tr("Replace threshold","Înlocuiește pragul")) }
            TextButton(onClick = { edit = -1 }) { Text(tr("Cancel","Anulează")) }
        }
        Button(enabled=rules.any { it.limit != null },onClick=check) {
            Text(tr("Check alerts now","Verifică alertele acum"))
        }
    }
    if (popup && fresh) AlertDialog(onDismissRequest={popup=false},
        title={Text("Crypto Radar · " + hits.size + tr(" triggered"," declanșate"))},
        text={Text(message.ifEmpty { tr("No threshold met","Niciun prag atins") })},
        confirmButton={TextButton(onClick={popup=false}) { Text("OK") }})
}
