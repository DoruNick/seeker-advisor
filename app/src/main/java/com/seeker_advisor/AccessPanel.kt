package com.seeker_advisor

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.seeker_advisor.core.AccessError
import com.seeker_advisor.core.SecureGateway
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun limitMessage(e: AccessError, ro:Boolean):String {
    val (en,local)=when(e.reason) {
        "enrollment" -> "Tester device limit reached. Contact the organizer." to "Limita de dispozitive pentru juriu a fost atinsă. Contactează organizatorul."
        "provider" -> "CoinGecko rate limit. Retry later." to "Limită temporară CoinGecko. Reîncearcă mai târziu."
        "day","device_day","traffic_day" -> "Daily request limit reached." to "Limita zilnică de cereri a fost atinsă."
        "month","budget" -> "Shared API budget exhausted." to "Cota API comună este epuizată."
        else -> "Temporary request limit. Retry in ${e.retrySeconds}s." to "Limită temporară. Reîncearcă în ${e.retrySeconds}s."
    }
    return if(ro) local else en
}

internal fun accessMessage(e: Exception, ro: Boolean = false) = if(ro) when((e as? AccessError)?.status) {
    401,403,409 -> "Verifică portofelul sau invitația și ora automată a telefonului."
    429 -> limitMessage(e,true)
    502 -> "Furnizorul de date este indisponibil."
    503 -> "Serviciul de date este indisponibil sau neconfigurat."
    else -> "Date indisponibile. Verifică internetul și adresa mint, apoi reîncearcă."
} else when ((e as? AccessError)?.status) {
    401, 403, 409 -> "Verify your wallet or tester invitation and check automatic date and time."
    429 -> limitMessage(e,false)
    502 -> "Market data provider unavailable."
    503 -> "Market gateway unavailable or not configured."
    else -> "Data unavailable. Check your connection and mint, then retry."
}

@Composable
internal fun AccessPanel(daily:DailyAccess) {
    val s = LocalSession.current
    var open by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    TextButton(enabled = !busy && !daily.busy, onClick = { open = !open; code = "" }) {
        Text(tr("Submission Tester Access","Acces pentru evaluatori"))
    }
    if (open) {
        Text(tr("Activate once per device. Use only your private invitation, never a wallet seed.","Activează o dată pe dispozitiv. Folosește doar invitația, niciodată fraza de recuperare."))
        OutlinedTextField(code, { code = it.trim().take(65) }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), label = { Text(tr("Invitation code","Cod de invitație")) })
        Button(enabled = !busy && code.matches(Regex("[A-Za-z0-9_-]{32,64}")), onClick = {
            val invitation = code
            code = ""
            busy = true
            message = ""
            scope.launch {
                try {
                    val wallet=s.wallet.orEmpty()
                    daily.request(wallet) { SecureGateway.daily("enroll",wallet,code=invitation) }
                    daily.accessFailure?.let { throw it }
                    check(!daily.error && daily.pass?.jury==true)
                    message = s.tr("Market access activated","Acces activat")
                    open = false
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = accessMessage(e,s.ro)
                } finally {
                    busy = false
                }
            }
        }) { Text(tr("Activate","Activează")) }
    }
    if (busy) LinearProgressIndicator()
    if (message.isNotEmpty()) Text(message)
}
