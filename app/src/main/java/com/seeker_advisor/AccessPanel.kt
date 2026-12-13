package com.seeker_advisor

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.seeker_advisor.core.AccessError
import com.seeker_advisor.core.SecureGateway
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun accessMessage(e: Exception) = when ((e as? AccessError)?.status) {
    401, 403, 409 -> "Check the phone clock and enter your invitation under Market access in Settings."
    429 -> "Usage or enrollment limit reached. Try later or contact the organizer."
    503 -> "Market gateway unavailable or not configured."
    else -> "Data unavailable. Check your connection and mint, then retry."
}

@Composable
internal fun AccessPanel() {
    var open by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    OutlinedButton(enabled = !busy, onClick = { open = !open; code = "" }) {
        Text("Market access")
    }
    if (open) {
        Text("Activate once per device. Use only your private invitation, never a wallet seed.")
        OutlinedTextField(code, { code = it.trim().take(65) }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), label = { Text("Invitation code") })
        Button(enabled = !busy && code.matches(Regex("[A-Za-z0-9_-]{32,64}")), onClick = {
            val invitation = code
            code = ""
            busy = true
            message = ""
            scope.launch {
                try {
                    check(SecureGateway.enroll(invitation))
                    message = "Market access activated"
                    open = false
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = accessMessage(e)
                } finally {
                    busy = false
                }
            }
        }) { Text("Activate") }
    }
    if (busy) LinearProgressIndicator()
    if (message.isNotEmpty()) Text(message)
}
