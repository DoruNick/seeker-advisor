package com.seeker_advisor

import android.app.Application
import com.funkatronics.encoders.Base58
import com.seeker_advisor.core.SecureGateway
import com.solanamobile.seekerconnect.AuthorizationCache
import com.solanamobile.seekerconnect.StoredAuthorization
import com.seeker_advisor.core.validWalletSignature
import androidx.activity.ComponentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.solanamobile.seekerconnect.DappIdentity
import com.solanamobile.seekerconnect.SeekerConnect
import com.solanamobile.seekerconnect.SeekerConnectConfig
import com.solanamobile.seekerconnect.SeekerConnectException
import com.solanamobile.seekerconnect.android.MwaSeekerLink
import com.solanamobile.seekerconnect.android.SharedPreferencesAuthorizationCache
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WalletUiState(
    val address: String? = null,
    val isLoading: Boolean = false,
    val message: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    internal val session = Session(application)

    internal val daily=DailyAccess(application)
    private var generation = 0
    val dialogs = SeekerConnectDialogState()

    // Replace with your app's own domain and host a Digital Asset Links file there so
    // wallets can verify your app identity: https://docs.solanamobile.com/android-native/using_mobile_wallet_adapter
    private val seekerConnect = SeekerConnect(
        SeekerConnectConfig(
            identity = DappIdentity("Seeker Advisor", "https://github.com/DoruNick/seeker-advisor", "favicon.ico"),
            chain = "solana:devnet",
        ),
        MwaSeekerLink(application),
        SharedPreferencesAuthorizationCache(application),
        dialogs,
    )

    private val _uiState = MutableStateFlow(WalletUiState())
    val uiState: StateFlow<WalletUiState> = _uiState.asStateFlow()

    init {
        seekerConnect.authorization
            .onEach { authorization ->
                val next = authorization?.accounts?.firstOrNull()?.address
                if (session.wallet != next) {
                    generation++
                    daily.reset()
                    session.editing = null
                    session.wallet = next
                    _uiState.update { it.copy(address = next, message = null) }
                }
            }
            .launchIn(viewModelScope)
        viewModelScope.launch { seekerConnect.restore() }
    }

    // A Mainnet authorization must never replace the restored Devnet authorization.
    private val payments by lazy {
        SeekerConnect(
            SeekerConnectConfig(identity=DappIdentity("Seeker Advisor","https://github.com/DoruNick/seeker-advisor","favicon.ico"),
                chain="solana:mainnet"),
            MwaSeekerLink(getApplication<Application>()),
            object:AuthorizationCache {
                private var auth:StoredAuthorization?=null
                override suspend fun get()=auth
                override suspend fun set(authorization:StoredAuthorization) { auth=authorization }
                override suspend fun clear() { auth=null }
            }, dialogs)
    }

    internal fun authenticate(host:ComponentActivity)=viewModelScope.launch {
        val wallet=session.wallet ?: return@launch
        val version=generation
        daily.request(wallet) {
            val text=SecureGateway.daily("challenge",wallet).getString("message")
            require(text.startsWith("Seeker Advisor | Daily Check-in\nWallet ownership only. No transaction.\n$wallet\n"))
            val bytes=text.encodeToByteArray()
            val sig=seekerConnect.signMessages(host,listOf(wallet),listOf(bytes)).single()
            check(version==generation && session.wallet==wallet && validWalletSignature(wallet,bytes,sig))
            SecureGateway.daily("prove",wallet,Base58.encodeToString(sig))
        }
    }

    internal fun confirm(host:ComponentActivity)=viewModelScope.launch {
        val wallet=session.wallet ?: return@launch
        val order=daily.order ?: return@launch
        daily.order=null
        val version=generation
        daily.request(wallet) {
            check(BuildConfig.MAINNET_PAYMENTS && daily.pass?.enabled==true && !daily.active)
            val tx=transfer(order,wallet)
            val account=payments.connect(host).accounts.first().address
            check(account==wallet && version==generation)
            val status=SecureGateway.daily("status",wallet)
            check(status.getBoolean("pending") && !status.getBoolean("authorized") &&
                status.optBoolean("enabled") && session.wallet==wallet && version==generation)
            payments.signAndSendTransactions(host,listOf(tx)).single()
            var result=SecureGateway.daily("recover",wallet)
            repeat(4) {
                if(result.optBoolean("pending")) {
                    kotlinx.coroutines.delay(6000)
                    result=SecureGateway.daily("recover",wallet)
                }
            }
            result
        }
    }

    fun connect(host: ComponentActivity) = host.lifecycleScope.launch {
        perform { seekerConnect.connect(host); null }
    }

    fun signMessage(host: ComponentActivity, message: String) = host.lifecycleScope.launch {
        perform {
            val address = _uiState.value.address ?: return@perform "Connect your wallet first."
            val signingSession = generation
            val bytes = message.encodeToByteArray()
            val signature = seekerConnect.signMessages(host, listOf(address), listOf(bytes.copyOf())).singleOrNull()
            if (signingSession != generation || signature == null || _uiState.value.address != address ||
                !validWalletSignature(address, bytes, signature)
            ) {
                "Signature verification failed."
            } else {
                "Signature verified"
            }
        }
    }

    fun disconnect() = viewModelScope.launch {
        daily.reset()
        runCatching { SecureGateway.daily("logout","") }
        perform { seekerConnect.disconnect(); null }
    }

    private suspend fun perform(action: suspend () -> String?) {
        _uiState.update { it.copy(isLoading = true, message = null) }
        try {
            val message = action()
            _uiState.update { it.copy(message = message) }
        } catch (e: SeekerConnectException) {
            _uiState.update { it.copy(message = "Failed: ${e.code}") }
        } finally {
            _uiState.update { it.copy(isLoading = false) }
        }
    }
}
