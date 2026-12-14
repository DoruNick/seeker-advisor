package com.seeker_advisor

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.seeker_advisor.core.AccessError
import com.seeker_advisor.core.SecureGateway
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun accessMessage(e: Exception, ro: Boolean = false) = if(ro) when((e as? AccessError)?.status) {
    401,403,409 -> "Verifică ora telefonului și codul de invitație din Setări → Acces piață."
    429 -> "Limită de utilizare sau activare atinsă. Reîncearcă mai târziu."
    503 -> "Serviciul de date este indisponibil sau neconfigurat."
    else -> "Date indisponibile. Verifică internetul și adresa mint, apoi reîncearcă."
} else when ((e as? AccessError)?.status) {
    401, 403, 409 -> "Check the phone clock and enter your invitation under Market access in Settings."
    429 -> "Usage or enrollment limit reached. Try later or contact the organizer."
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
                    check(daily.pass?.jury==true)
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
