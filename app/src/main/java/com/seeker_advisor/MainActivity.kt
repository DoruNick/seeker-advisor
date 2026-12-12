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
import com.seeker_advisor.feature.radar.radar
import com.seeker_advisor.feature.guard.guard
import com.seeker_advisor.feature.recovery.recovery
import com.seeker_advisor.feature.pulse.pulse
import com.seeker_advisor.ui.theme.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.solanamobile.seekerconnect.compose.SeekerConnectButton
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogs

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            SeekerAdvisorTheme {
                val viewModel: MainViewModel = viewModel()
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    WalletScreen(
                        state = state,
                        onConnect = { viewModel.connect(this) },
                        onSignMessage = { viewModel.signMessage(this, "Seeker Advisor Devnet wallet test") },
                        onDisconnect = { viewModel.disconnect() },
                        modifier = Modifier.padding(innerPadding),
                    )
                }
                SeekerConnectDialogs(viewModel.dialogs)
            }
        }
    }
}

private val modules = listOf(radar, guard, recovery, pulse)

@Composable
fun WalletScreen(
    state: WalletUiState,
    onConnect: () -> Unit,
    onSignMessage: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var route by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = modules.find { it.title == route }
    BackHandler(selected != null) { route = null }
    val links = LocalUriHandler.current
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Seeker Advisor", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text("Monitor. Analyze. Protect.", color = Mint)
        if (selected == null) {
            Surface(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SOLANA   /   DEVNET", color = Mint, style = MaterialTheme.typography.labelMedium)
                    if (state.address == null) {
                        SeekerConnectButton(onClick = onConnect, enabled = !state.isLoading)
                    } else {
                        Text("Wallet   ${state.address.take(6)}…${state.address.takeLast(6)}")
                        Text("Message: Seeker Advisor Devnet wallet test", color = Muted)
                        Button(onClick = onSignMessage, enabled = !state.isLoading) { Text("Sign message") }
                        TextButton(onClick = onDisconnect, enabled = !state.isLoading) { Text("Disconnect") }
                    }
                    if (state.isLoading) LinearProgressIndicator()
                    state.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
            Text("Explore", style = MaterialTheme.typography.titleLarge)
            modules.forEachIndexed { index, module ->
                Surface(
                    onClick = { route = module.title },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("0${index + 1}", color = Color(module.accent), fontWeight = FontWeight.Bold)
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(module.title, style = MaterialTheme.typography.titleMedium)
                            Text(module.summary, color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        Text("›", color = Color(module.accent), style = MaterialTheme.typography.headlineSmall)
                    }
                }
            }
            Text("Notifications & alerts", style = MaterialTheme.typography.titleMedium)
            Text("Alerts and module tools are not available in this build.", color = Muted)
        } else {
            TextButton(onClick = { route = null }) { Text("Back to home") }
            Text(selected.title, color = Color(selected.accent), style = MaterialTheme.typography.headlineMedium)
            Text(selected.summary)
            Text("In development. No live data or analysis is available.", color = Muted)
        }
        HorizontalDivider()
        Text("Planned data source", color = Muted, style = MaterialTheme.typography.labelMedium)
        TextButton(onClick = { links.openUri("https://www.coingecko.com/en/api") }) {
            Text("Data by CoinGecko API")
        }
    }
}
