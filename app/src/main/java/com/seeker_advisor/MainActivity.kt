package com.seeker_advisor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import com.seeker_advisor.core.Destinations
import com.seeker_advisor.ui.theme.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.solanamobile.seekerconnect.compose.SeekerConnectButton
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogs

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import com.seeker_advisor.core.SecureGateway
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_SeekerAdvisor)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()


        setContent {
            val vm: MainViewModel = viewModel()
            val state by vm.uiState.collectAsStateWithLifecycle()
            val s = vm.session
            val light = s.light
            SideEffect {
                androidx.core.view.WindowCompat.getInsetsController(window,window.decorView)
                    .isAppearanceLightStatusBars = light
            }
            CompositionLocalProvider(LocalSession provides s) {
                SeekerAdvisorTheme(s.light) {
                    key(s.reset) {
                        Dashboard(vm,state, { vm.connect(this) },
                            { vm.signMessage(this, "Seeker Advisor Devnet wallet test") },
                            { vm.disconnect() })
                    }
                    SeekerConnectDialogs(vm.dialogs)
                }
            }
        }
    }
}

private val icons = listOf(Icons.Rounded.Home, Icons.Rounded.Radar, Icons.Rounded.Shield,
    Icons.Rounded.ShowChart, Icons.Rounded.MonitorHeart)
private val modules = Destinations.modules

@Composable internal fun accent(index: Int): Color {
    val tint = if (index in 1..4) Color(modules[index - 1].accent) else Mint
    return if (LocalSession.current.light) androidx.compose.ui.graphics.lerp(tint, Ink, .55f) else tint
}

@Composable
internal fun Block(title: String = "", modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title.isNotEmpty()) Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
internal fun Line(name: String, value: String, color: Color = LocalContentColor.current) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(name, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1.25f), color, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
internal fun Logo(url: String?, symbol: String) {
    val safe = url?.takeIf { it.startsWith("https://") && android.net.Uri.parse(it).host in
        setOf("assets.geckoterminal.com","assets.coingecko.com","coin-images.coingecko.com","s2.coinmarketcap.com") }
    Box(Modifier.size(36.dp).clip(androidx.compose.foundation.shape.CircleShape)
        .background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        if (safe == null) Text(symbol.take(2), fontSize = 11.sp)
        else coil.compose.SubcomposeAsyncImage(model=safe,contentDescription=symbol,modifier=Modifier.fillMaxSize(),
            error={ Box(contentAlignment=Alignment.Center) { Text(symbol.take(2).ifBlank { "?" },fontSize=11.sp) } })
    }
}

@Composable
private fun Dashboard(vm:MainViewModel,state: WalletUiState, connect: () -> Unit, sign: () -> Unit, disconnect: () -> Unit) {
    val s = LocalSession.current
    val daily=vm.daily
    val host=androidx.compose.ui.platform.LocalContext.current as ComponentActivity
    LaunchedEffect(s.wallet,s.reset) {
        while(daily.busy) kotlinx.coroutines.delay(100)
        val address=s.wallet.orEmpty()
        daily.request(address) { SecureGateway.daily("status",address) }
    }
    androidx.lifecycle.compose.LifecycleResumeEffect(daily.pass) {
        daily.tick=android.os.SystemClock.elapsedRealtime()
        onPauseOrDispose { }
    }
    LaunchedEffect(daily.pass) {
        while(daily.pass!=null) {
            daily.tick=android.os.SystemClock.elapsedRealtime()
            if(!daily.active) {
                RadarMonitor.schedule(host,false)
                SecureGateway.cache.clear()
                if(s.page in 1..4) s.go(0)
                break
            }
            kotlinx.coroutines.delay(1000)
        }
    }
    if(daily.active) ExchangeRate(s)
    val page = s.page
    val holder = rememberSaveableStateHolder()
    BackHandler(page != 0) { s.go(if (page == 5) s.origin else 0) }
    val names = listOf(tr("Home","Acasă"), "Radar", "Guard", "Recovery", "Pulse")
    val links = LocalUriHandler.current
    Scaffold(bottomBar = {
        if(daily.active) NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
            names.forEachIndexed { index, name ->
                val color = accent(index)
                NavigationBarItem(modifier = Modifier.testTag("tab-$index"), selected = page == index, onClick = { s.go(index) },
                    icon = { Icon(icons[index], null) }, label = { Text(name, fontSize = 11.sp, maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = color, selectedTextColor = color,
                        indicatorColor = color.copy(alpha = .14f)))
            }
        }
    }) { padding ->
        holder.SaveableStateProvider(if(!daily.active && page!=5) "checkin" else if (page == 3) "portfolio-"+s.wallet else page) {
            Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState())
                .padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if(page==5) {
                    Settings(state,connect,sign,disconnect,daily)
                    CheckInPanel(vm,host,connect,false)
                } else if(!daily.active) {
                    Brand()
                    CheckInPanel(vm,host,connect,true)
                } else if(page==0) Home(state,daily)

                else MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(
                    primary = accent(page),
                    onPrimary = if(s.light) Color.White else Ink,
                    secondaryContainer = accent(page).copy(alpha=.20f),
                    onSecondaryContainer = accent(page),
                    secondary = accent(page), onSecondary = if(s.light) Color.White else Ink
                )) {
                    val module = modules[page-1]
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(icons[page], null, Modifier.size(30.dp), tint = accent(page))
                        Text(module.title, Modifier.testTag("heading"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                            color = accent(page))
                    }
                    Text(when(page) {
                        2 -> tr("Scan. Verify. Protect.", "Scanează. Verifică. Protejează.")
                        3 -> tr("Track. Calculate. Simulate.", "Urmărește. Calculează. Simulează.")
                        4 -> tr("Monitor. Understand. Anticipate.", "Monitorizează. Înțelege. Anticipează.")
                        else -> tr(module.summary, "Monitorizează prețul, volumul și lichiditatea.")
                    }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MarketPanel(module)
                }
                HorizontalDivider()
                TextButton(onClick = { links.openUri("https://www.coingecko.com/en/api") }) {
                    Text(tr("Powered by CoinGecko API","Cu sprijinul CoinGecko API"))
                }
            }
        }
    }
}

@Composable internal fun accessLabel() = when (SecureGateway.access.value) {
    true -> tr("Active","Activ")
    false -> tr("Inactive","Inactiv")
    null -> tr("Unknown","Necunoscut")
}

@Composable
private fun Brand() {
    val s = LocalSession.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(androidx.compose.ui.res.painterResource(R.drawable.seeker_emblem), null,
            Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).testTag("home-logo"),
            contentScale = androidx.compose.ui.layout.ContentScale.Fit)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text("SEEKER ADVISOR", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, letterSpacing = 1.sp)
            Text("Monitor. Analyze. Protect.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = { s.go(5) }) { Icon(Icons.Rounded.Settings, tr("Settings","Setări")) }
    }
}
@Composable private fun Home(state:WalletUiState,daily:DailyAccess) {
    val s=LocalSession.current
    Brand()
    DailySummary(daily)
    Surface(onClick = { s.go(5) }, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Line(if (state.address == null) tr("Wallet disconnected","Portofel deconectat") else
                tr("Wallet connected","Portofel conectat"), listOfNotNull(state.address?.short(), "Devnet").joinToString(" · "))
            Line(tr("Market access","Acces piață"), accessLabel(), accent(1))
        }
    }
    Text(tr("Explore","Explorează"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    val descriptions = listOf("Monitorizează prețul, volumul și lichiditatea.", "Scanează și analizează riscurile.",
        "Urmărește investițiile și simulează recuperarea.", "Înțelege piața cripto.")
    for (row in 0..1) Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for (index in (row*2+1)..(row*2+2)) {
            val item = modules[index-1]
            val tone = accent(index)
            Surface(onClick = { s.go(index) }, modifier = Modifier.testTag("module-$index").weight(1f).fillMaxHeight(),
                shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, tone.copy(alpha = .18f))) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(icons[index], null, Modifier.size(36.dp).background(tone.copy(alpha=.12f),
                            RoundedCornerShape(12.dp)).padding(6.dp), tint = tone)
                        Spacer(Modifier.weight(1f))
                        Icon(Icons.Rounded.NorthEast, null, Modifier.size(17.dp), tint = tone)
                    }
                    Text(item.title, fontWeight = FontWeight.Bold, color = tone)
                    Text(tr(item.summary, descriptions[index-1]), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    Block(tr("Market overview","Piața pe scurt")) {
        Data("markets") { root ->
            root.optJSONArray("data")?.objects()?.forEach { coin ->
                val change = coin.num("price_change_percentage_24h")
                val symbol = coin.optString("symbol").uppercase()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Logo(coin.str("image"),symbol)
                    Text(symbol, fontWeight = FontWeight.Bold)
                    Text(s.money(coin.num("current_price")),Modifier.weight(1f), fontSize = 13.sp)
                    Text(change.percent(), color = direction(change))
                }
            }
        }
        if (SecureGateway.access.value == false) TextButton(onClick = { s.go(5) }) {
            Text(tr("Activate market access","Activează accesul"))
        }
    }
}

