package com.seeker_advisor

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.seeker_advisor.core.*
import com.seeker_advisor.feature.guard.Scanner
import kotlinx.coroutines.delay
import org.json.JSONObject

internal fun queryKey(raw: String): String? {
    val q = raw.trim().lowercase()
    if (validMint(raw) || !q.matches(Regex("""[\p{L}\p{N}.$ _-]{2,31}""")) || q.toByteArray().size > 48) return null
    return q.toByteArray().joinToString("") { "%02x".format(it) }
}

internal fun tokens(json: JSONObject, q: String = "") = json.optJSONObject("data")?.optJSONArray("included")
    ?.objects().orEmpty().filter { it.optString("id").startsWith("solana_") && it.optString("type") == "token" }
    .mapNotNull { it.optJSONObject("attributes") }
    .filter { validMint(it.optString("address")) && (it.optString("name").contains(q,true) ||
        it.optString("symbol").contains(q,true)) }.distinctBy { it.optString("address") }
    .sortedByDescending { it.optString("symbol").equals(q,true) }

@Composable internal fun Chips(labels: List<String>, current: Int, select: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i,label -> FilterChip(i == current, { select(i) }, { Text(label) }) }
    }
}

@Composable
internal fun TokenRow(attributes: JSONObject, onSelect: (String) -> Unit) {
    val mint = attributes.optString("address")
    val symbol = attributes.optString("symbol")
    Row(Modifier.fillMaxWidth().clickable { onSelect(mint) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Logo(attributes.str("image_url"), symbol)
        Column {
            Text(attributes.optString("name") + " · " + symbol, maxLines = 2)
            Text("Solana · " + mint.short(),style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable internal fun Search(page: Int, refresh: () -> Unit) {
    val s = LocalSession.current
    val current = s.selections[page].orEmpty()
    var input by rememberSaveable { mutableStateOf("") }
    var seen by rememberSaveable { mutableIntStateOf(0) }
    val transfer = s.transfers[page] ?: 0
    LaunchedEffect(transfer) {
        if (seen != transfer) { input = ""; seen = transfer }
    }
    fun select(mint: String) {
        if (!assetKey(mint)) return
        input = ""
        if (page == 3) s.editing = null
        s.selections[page] = mint
        refresh()
    }
    Block {
        OutlinedTextField(input, { input = it.trimStart().take(100) },
            label = { Text(tr("Name, symbol or mint","Nume, simbol sau mint")) },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        val query = input.trim()
        if (query.equals("sol",true) || query.equals("solana",true)) TextButton(onClick={select(NATIVE_SOL)}) { Text(tr("Solana · Native SOL","Solana · SOL nativ")) }
        Matches(query,::select)
        Scanner(::select)
        Button(onClick = { if (query.isEmpty()) refresh() else select(query) },
            enabled = validMint(query) || (current.isNotEmpty() && query.isEmpty())) {
            Text(tr("Refresh market data","Actualizează piața"))
        }
    }
}

@Composable internal fun OpenToken(mint: String) {
    if (!assetKey(mint)) return
    val s = LocalSession.current
    FlowRow(Modifier.fillMaxWidth()) {
        listOf("Radar","Guard","Recovery").forEachIndexed { i, label ->
            if (s.page != i+1) TextButton(onClick = { s.go(i+1,mint) }) { Text(tr("Open in ","Deschide în ")+label) }
        }
    }
}

@Composable internal fun Identity(mint: String, refresh: Int) {
    val s = LocalSession.current
    val clipboard = LocalClipboardManager.current
    Block {
        Data("solana/$mint/info",refresh) { response ->
            val attr = response.attrs()
            if (attr.optString("address") == mint) {
                val name = attr.optString("name")
                val symbol = attr.optString("symbol")
                LaunchedEffect(mint, symbol) { s.put("label:$mint", "$name · $symbol") }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Logo(attr.str("image_url"),symbol)
                    Text("$name · $symbol", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        Text("Solana · Mainnet", color = accent(s.page))
        Text(mint, style = MaterialTheme.typography.bodySmall)
        Row {
            TextButton(onClick = { clipboard.setText(AnnotatedString(mint)) }) { Text(tr("Copy mint","Copiază mint")) }
            Favorite(mint)
        }
        OpenToken(mint)
    }
}

@Composable internal fun Favorite(mint: String) {
    val s = LocalSession.current
    val favorites = s.list("favorites")
    val saved = mint in favorites
    TextButton(onClick = {
        s.put("favorites", (if (saved) favorites - mint else favorites + mint).joinToString(","))
    }) { Text(if (saved) tr("★ Remove favorite","★ Elimină din favorite") else tr("☆ Favorite","☆ Favorit")) }
}

@Composable internal fun Matches(query: String, select: (String) -> Unit) {
        val key = queryKey(query)
        var ready by remember(query) { mutableStateOf(false) }
        if (key != null) {
            LaunchedEffect(query) { delay(650); ready = true }
            if (ready) Data("search/$key") { root ->
                val found = tokens(root,query)
                if (found.isEmpty()) Text(tr("No Solana matches","Niciun rezultat Solana"))
                found.forEach { TokenRow(it, select) }
            }
        } else if (query.isNotBlank() && !validMint(query)) {
            Text(tr("Use 2–31 characters or a valid mint.", "Introdu 2–31 caractere sau un mint valid."))
        }
}
