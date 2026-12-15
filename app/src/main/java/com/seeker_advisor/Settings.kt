package com.seeker_advisor

import android.app.NotificationManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.AnnotatedString
import com.seeker_advisor.core.SecureGateway
import com.solanamobile.seekerconnect.compose.SeekerConnectButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable internal fun ExchangeRate(s: Session) {
    LaunchedEffect(s.eur, SecureGateway.access.value, s.reset) {
        if (s.eur && SecureGateway.access.value != false) {
            try {
                val rates = SecureGateway.read("fx").getJSONObject("data").getJSONObject("rates")
                val eur = requireNotNull(rates.getJSONObject("eur").num("value"))
                val usd = requireNotNull(rates.getJSONObject("usd").num("value"))
                require(eur.signum()>0 && usd.signum()>0)
                s.rate = eur.over(usd)
                s.put("fxRate",eur.over(usd).toPlainString())
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { s.rate = null }
        }
    }
}

@Composable
internal fun Settings(state: WalletUiState, connect: () -> Unit, sign: () -> Unit, disconnect: () -> Unit, daily:DailyAccess) {
    val s = LocalSession.current
    val links = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val notifications = context.getSystemService(NotificationManager::class.java)
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { SecureGateway.health() }
    Text(tr("Wallet & Settings","Portofel și setări"), style = MaterialTheme.typography.headlineSmall)
    Block(tr("Wallet","Portofel")) {
        Help(Topic.WALLET)
        Line(tr("Signing","Semnare"),"Devnet")
        Line(tr("Portfolio","Portofoliu"),tr("Mainnet · Read-only","Mainnet · Doar citire"))
        if (state.address == null) {
            Text(tr("Wallet disconnected","Portofel deconectat"))
            SeekerConnectButton(onClick = connect, enabled = !state.isLoading)
        } else {
            Line(tr("Connected","Conectat"),state.address.short())
            TextButton(onClick={clipboard.setText(AnnotatedString(state.address))}) {
                Text(tr("Copy wallet address","Copiază adresa portofelului"))
            }
            TextButton(onClick={links.openUri("https://explorer.solana.com/address/"+state.address+"?cluster=devnet")}) {
                Text(tr("Open in Explorer","Deschide în Explorer")+" · Devnet")
            }
            Text(when(state.message) {
                "Signature verified" -> tr("Signature verified","Semnătură verificată")
                "Signature verification failed." -> tr("Verification failed","Verificare eșuată")
                else -> tr("Signature not verified","Semnătură neverificată")
            })
            Button(onClick = sign, enabled = !state.isLoading) { Text(tr("Sign message","Semnează mesajul")) }
            TextButton(onClick = disconnect, enabled = !state.isLoading) { Text(tr("Disconnect","Deconectare")) }
            if(daily.active) SyncButton()
        }
        state.message?.takeUnless { it.startsWith("Signature") }?.let { Text(tr(it,"Operațiunea portofelului a eșuat.")) }
    }
    Block(tr("Market access","Acces piață")) {
        Line("CoinGecko",accessLabel())
        Line("Backend",when(SecureGateway.online.value) { true -> "Online"; false -> "Offline"; null -> "…" })

    }
    Block(tr("Preferences","Preferințe")) {
        Text(tr("Language","Limba"))
        Chips(listOf("English","Română"),if(s.ro) 1 else 0) { s.put("language",if(it==1)"ro" else "en") }
        Text(tr("Currency","Monedă"))
        Chips(listOf("USD","EUR"),if(s.eur) 1 else 0) { s.put("currency",if(it==1)"EUR" else "USD") }
        if(s.eur && s.rate==null) Text(tr("Conversion unavailable · use USD","Conversie indisponibilă · folosește USD"))
        Text(tr("Appearance","Aspect"))
        Chips(listOf(tr("Dark","Întunecat"),tr("Light","Luminos")),if(s.light) 1 else 0) {
            s.put("theme",if(it==1)"light" else "dark")
        }
        Text(tr("Radar refresh","Actualizare Radar"))
        val options = listOf(60L,120L,300L)
        Chips(options.map { "$it s" },options.indexOf(s.seconds)) { s.put("seconds",options[it].toString()) }
        if(daily.active) MonitoringControls()
    }
    Guide()
    Block(tr("Privacy & security","Confidențialitate și securitate")) {
        Text(tr("Background checks send public token mints to the market gateway. Thresholds stay on this device.",
            "În fundal se trimit adresele mint publice către serverul pieței. Pragurile rămân pe dispozitiv."))
        Text(tr("Daily Check-in sends your public wallet and proof to the access server. Check-in references, confirmed signatures and access periods are stored there. Clearing local data does not delete blockchain records.",
            "Check-in trimite adresa publică și dovada controlului către server. Referințele, semnăturile confirmate și perioadele de acces sunt păstrate pe server. Ștergerea locală nu elimină tranzacțiile din blockchain."))
        Text(tr("Read-only portfolio. Private keys never accessed. Investment costs stored locally. Sync sends public addresses and transaction IDs to Solana RPC. Market requests never include your costs.",
            "Portofoliu doar pentru citire. Cheile private nu sunt accesate. Costurile investițiilor rămân local. Sincronizarea transmite adrese publice și identificatori de tranzacții către Solana RPC. Costurile nu ajung la server."))
        TextButton(onClick={confirm=true},enabled=!state.isLoading) { Text(tr("Clear local data","Șterge datele locale")) }
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false},
        title={Text(tr("Clear local data?","Ștergi datele locale?"))},
        text={Text(tr("Delete saved portfolios, alerts, history, favorites and preferences. Disconnect wallet. Device authorization and external funds are unaffected.",
            "Șterge portofoliile salvate, alertele, istoricul, favoritele și preferințele. Deconectează portofelul. Autorizarea dispozitivului și fondurile externe rămân intacte."))},
        confirmButton={TextButton(onClick={
            confirm=false
            RadarMonitor.schedule(context,false)
            notifications.cancelAll()
            disconnect()
            daily.reset()
            s.clear()
        }) { Text(tr("Delete","Șterge")) }},
        dismissButton={TextButton(onClick={confirm=false}) { Text(tr("Cancel","Anulează")) }})
    Block(tr("About","Despre")) {
        Image(painterResource(R.drawable.seeker_advisor_official_logo), null,
            Modifier.align(Alignment.CenterHorizontally).size(208.dp).testTag("about-logo"),
            contentScale = androidx.compose.ui.layout.ContentScale.Fit)
        Text("SEEKER ADVISOR · "+BuildConfig.VERSION_NAME+" ("+BuildConfig.VERSION_CODE+")")
        Text("Monitor. Analyze. Protect.")
        Text(tr("Developed by Deceneus","Dezvoltat de Deceneus"))
        Text("Powered by Solana Mobile & CoinGecko · GeckoTerminal")
        TextButton(onClick={links.openUri("https://github.com/DoruNick/seeker-advisor")}) { Text("GitHub · DoruNick") }
    }
}

@Composable internal fun MonitoringControls() {
    val context=LocalContext.current
    val notifications=context.getSystemService(NotificationManager::class.java)
    val s=LocalSession.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        s.put("notify", if (it) "1" else "0")
        if (!it) { s.put("background","0"); RadarMonitor.schedule(context,false) }
    }
    Help(Topic.BACKGROUND)
        Text(tr("Radar notifications","Notificări Radar"))
        val allowed = s.get("notify")=="1" && notifications.areNotificationsEnabled()
        Switch(allowed, {
            if(it && Build.VERSION.SDK_INT>=33) permission.launch("android.permission.POST_NOTIFICATIONS")
            else s.put("notify",if(it)"1" else "0")
            if(!it) {
                s.put("background","0")
                RadarMonitor.schedule(context,false)
            }
        })
        val background = s.get("background")=="1"
        Text(tr("Background monitoring","Monitorizare în fundal"))
        Switch(background, { active ->
            s.put("background",if(active)"1" else "0")
            RadarMonitor.schedule(context,active)
        }, enabled=allowed || background)
        Text(tr("Android checks about every 15 minutes or later, even after restart. Force stop suspends checks until reopening.",
            "Android verifică la aproximativ 15 minute sau mai târziu, inclusiv după repornire. Oprirea forțată suspendă verificările până la redeschidere."))
        if(background && allowed) {
            var failed by remember { mutableStateOf(false) }
            val fast = RadarMonitor.fast.value
            OutlinedButton(onClick={
                val intent = android.content.Intent(context,RadarService::class.java)
                failed = runCatching {
                    if(fast) context.stopService(intent) else context.startForegroundService(intent)
                }.isFailure
            }) {
                Text(if(fast) tr("Stop fast mode","Oprește modul rapid") else tr("Start fast mode","Pornește modul rapid"))
            }
            if(failed) Text(tr("Android blocked fast mode.","Android a blocat modul rapid."))
            Text(tr("Fast mode checks after ${s.seconds}s from start or saving a rule. The ongoing notification shows service status. Battery restrictions, sleep and quotas may delay checks. Restart fast mode manually after reboot or timeout.",
                "Prima verificare rapidă vizează ${s.seconds}s de la pornire sau salvarea regulii. Notificarea permanentă indică starea serviciului. Bateria, repausul și cotele pot întârzia verificările. Reactivează manual după repornire sau expirare."))
        }
        TextButton(onClick={context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,context.packageName))}) {
            Text(tr("Android notification settings","Setări notificări Android"))
        }
    Text(when {
        RadarMonitor.fast.value -> tr("Fast monitoring active","Monitorizare rapidă activă")
        background && allowed && RadarMonitor.scheduled(context) -> tr("Background monitoring active","Monitorizare în fundal activă")
        else -> tr("Monitoring stopped · open Radar still checks","Monitorizare oprită · Radar deschis continuă verificările")
    })
}
