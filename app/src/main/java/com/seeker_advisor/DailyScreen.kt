package com.seeker_advisor

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seeker_advisor.core.SecureGateway
import kotlinx.coroutines.launch
import java.time.Instant

@Composable internal fun DailySummary(daily:DailyAccess) {
    val pass=daily.pass ?: return
    Block {
        Line(tr("Daily Check-in","Check-in zilnic"),tr("Access Active","Acces activ"),accent(1))
        when {
            pass.jury -> Text(tr("Submission Tester Access","Acces pentru evaluatori"))
            pass.developer -> Text(tr("Developer · Full Access","Dezvoltator · Acces complet"))
            else -> {
                val seconds=pass.remaining(daily.tick)/1000
                Line(tr("Time Remaining","Timp rămas"),"%02d:%02d:%02d".format(seconds/3600,seconds/60%60,seconds%60))
                Line(tr("Expires","Expiră"),Instant.ofEpochMilli(pass.paidUntil).localTime())
            }
        }
    }
}

@Composable internal fun CheckInPanel(vm:MainViewModel,host:ComponentActivity,connect:()->Unit,landing:Boolean) {
    val s=LocalSession.current
    val daily=vm.daily
    val scope=rememberCoroutineScope()
    val address=s.wallet.orEmpty()
    val pass=daily.pass
    val links=LocalUriHandler.current
    val verified=address.isNotBlank() && pass?.wallet==address
    fun request(op:String) {
        scope.launch { daily.request(address) { SecureGateway.daily(op,address) } }
    }
    if(daily.active) DailySummary(daily)
    Block(tr("Daily Check-in","Check-in zilnic")) {
        if(!daily.active && pass!=null && pass.paidUntil>0 && pass.paidUntil<=pass.data.optLong("now")+daily.tick-pass.received) {
            Text(tr("Access Expired","Acces expirat"),color=MaterialTheme.colorScheme.error)
            Text(tr("Your access has expired. Check in with 6 SKR whenever you need another 24 hours of access.",
                "Accesul a expirat. Efectuează check-in cu 6 SKR când mai ai nevoie de 24 de ore de acces."))
        }
        Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
            Text("6 SKR",fontSize=38.sp,fontWeight=FontWeight.Bold,color=accent(1))
            Text(tr("Unlock 24 hours of full access.","Deblochează acces complet pentru 24 de ore."))
        }
        if(landing) {
            listOf("Crypto Radar","Token Guard","Recovery","Market Pulse").forEachIndexed { i,name ->
                Text("✓   "+name,color=accent(i+1),fontWeight=FontWeight.Medium)
            }
        }
        Text(tr("Check in whenever you need it.","Fă check-in când ai nevoie."))
        Text(tr("No subscription. No automatic renewal.","Fără abonament. Fără reînnoire automată."),style=MaterialTheme.typography.bodySmall)
        Text(tr("A real check-in transfers 6 SKR to deceneus.skr at your request. Network fees may apply. Transfers are irreversible.",
            "Un check-in real transferă la cererea ta 6 SKR către deceneus.skr. Se pot aplica taxe de rețea. Transferurile sunt ireversibile."),style=MaterialTheme.typography.bodySmall)
        if(!daily.active) {
            Button(onClick={request("order")},modifier=Modifier.fillMaxWidth(),
                enabled=verified && pass.enabled && !daily.busy && !pass.pending && daily.order==null) {
                Text(tr("Check in with 6 SKR","Efectuează check-in cu 6 SKR"))
            }
            if(pass?.enabled!=true) Text(tr("Mainnet check-in currently disabled. No SKR will be spent.",
                "Check-in-ul Mainnet este dezactivat momentan. Nu se cheltuie SKR."),style=MaterialTheme.typography.bodySmall)
            if(address.isBlank()) OutlinedButton(onClick=connect,enabled=!daily.busy) {
                Text(tr("Connect wallet","Conectează portofelul"))
            } else if(!verified) {
                Text(tr("Sign a message to restore access. No transfer.","Semnează un mesaj pentru restabilirea accesului. Fără transfer."))
                OutlinedButton(onClick={vm.authenticate(host)},enabled=!daily.busy) {
                    Text(tr("Verify wallet","Verifică portofelul")+" · "+address.short())
                }
            }
            AccessPanel(daily)
        }
        if(pass?.jury==true && daily.active) Demo()
        if(!verified && daily.active && address.isNotBlank())
            TextButton(onClick={vm.authenticate(host)},enabled=!daily.busy) {
                Text(tr("Verify for check-in history","Verifică pentru istoricul check-in-urilor"))
            }
        if(daily.busy) LinearProgressIndicator()
        if(daily.error) Text(daily.accessFailure?.let { accessMessage(it,s.ro) } ?: tr("Unable to confirm access. Check your connection or wallet approval. Refresh before trying again.",
            "Acces neconfirmat. Verifică internetul sau aprobarea din portofel. Actualizează înainte de a reîncerca."),color=MaterialTheme.colorScheme.error)
        when(daily.notice) {
            "SOL" -> Text(tr("Insufficient SOL for the network fee","SOL insuficient pentru taxa rețelei"))
            "SKR" -> Text(tr("No eligible account with 6 SKR","Niciun cont eligibil cu 6 SKR"))
        }
        if(pass?.pending==true) Text(tr("Check-in pending. Do not send again.","Check-in în curs. Nu retrimite."))
        TextButton(onClick={request(if(pass?.pending==true && pass.enabled) "recover" else "status")},enabled=!daily.busy) {
            Text(tr("Refresh access","Actualizează accesul"))
        }
        if(!landing) {
            Text(tr("Check-in History","Istoricul check-in-urilor"),style=MaterialTheme.typography.titleMedium)
            if(verified) {
                Text(address)
                val history=pass.data.optJSONArray("history")?.objects().orEmpty()
                if(history.isEmpty()) Text(tr("No confirmed check-ins.","Niciun check-in confirmat."))
                history.forEachIndexed { i,row ->
                    if(i==0) Text(tr("Last check-in","Ultimul check-in"))
                    TextButton(onClick={links.openUri("https://explorer.solana.com/tx/"+row.getString("signature"))}) {
                        Text("6 SKR · "+Instant.ofEpochMilli(row.getLong("paid")).localTime()+" ↗")
                    }
                }
            } else Text(tr("Verify your wallet to view your check-in history.","Verifică portofelul pentru a vedea istoricul check-in-urilor."))
        }
    }
    if(landing) Text(tr("Developed by Deceneus","Dezvoltat de Deceneus"))
    daily.order?.let { order ->
        AlertDialog(onDismissRequest={daily.order=null; request("status")},
            title={Text("6 SKR · Solana Mainnet")},
            text={Text("deceneus.skr\n"+RECIPIENT+"\n"+tr("Network fee","Taxă de rețea")+" · "+
                order.getLong("fee").toBigDecimal().movePointLeft(9).toPlainString()+" SOL")},
            confirmButton={TextButton(onClick={vm.confirm(host)},enabled=!daily.busy && !daily.active) {
                Text(tr("Review in wallet","Verifică în portofel")) }},
            dismissButton={TextButton(onClick={daily.order=null; request("status")}) { Text(tr("Cancel","Anulează")) }})
    }
}

@Composable internal fun Demo() {
    var step by remember { mutableIntStateOf(0) }
    OutlinedButton(onClick={step=1}) { Text(tr("Check-in Demo","Demonstrație de check-in")) }
    if(step>0) AlertDialog(onDismissRequest={step=0},
        title={Text(tr("Simulation only","Doar simulare"))},
        text={Text(when(step) {
            1 -> tr("6 SKR · deceneus.skr · 24 hours. No network fee, wallet signature or transfer.",
                "6 SKR · deceneus.skr · 24 de ore. Fără taxă, semnătură sau transfer.")
            2 -> tr("Check-in simulation successful · Full Access for 24 hours. No real access changes.",
                "Simularea check-in-ului a reușit · Acces complet 24 de ore. Accesul real rămâne neschimbat.")
            else -> tr("Simulation declined. No transfer.","Simulare refuzată. Niciun transfer.")
        })},
        confirmButton={TextButton(onClick={step=if(step==1) 2 else 0}) {
            Text(if(step==1) tr("Simulate check-in","Simulează check-in-ul") else "OK") }},
        dismissButton={if(step==1) TextButton(onClick={step=3}) { Text(tr("Decline","Refuză")) }})
}
