package com.seeker_advisor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.seeker_advisor.core.*
import java.math.BigDecimal
import java.math.MathContext
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

@Composable internal fun SyncButton() {
    val s = LocalSession.current
    Button(enabled = s.wallet != null, onClick = { s.go(3); s.sync++ }) {
        Text(if(s.wallet == null) tr("Connect wallet in Settings","Conectează portofelul în setări")
            else if (s.page == 5) tr("Sync portfolio","Sincronizează portofoliul")
            else if (s.get("sync:"+s.wallet).isEmpty()) tr("Import from wallet","Importă din portofel")
            else tr("Sync wallet","Sincronizează soldurile"))
    }
}

@Composable internal fun Portfolio() {
    val s = LocalSession.current
    val owner = s.wallet
    var syncing by remember(owner) { mutableStateOf(false) }
    var message by rememberSaveable(owner) { mutableStateOf("") }
    var refresh by rememberSaveable { mutableIntStateOf(0) }
    var remove by remember { mutableStateOf<Holding?>(null) }
    val rows = s.visible()
    val key = "sync:$owner"
    LaunchedEffect(s.sync,owner) {
        if (s.sync == s.consumedSync || owner == null) return@LaunchedEffect
        s.consumedSync = s.sync
        syncing = true
        try {
            val snapshot = Mainnet.sync(owner)
            if (owner == s.wallet) {
                s.save(mergeBalances(s.holdings(), owner,snapshot.items))
                s.put(key,Instant.now().toString())
                refresh++
                message = "Mainnet · " + snapshot.items.size + s.tr(" balances · "," solduri · ") + snapshot.excluded +
                    s.tr(" unclassified / NFT skipped. "," neclasificate / NFT omise. ") + if (snapshot.historyAvailable) s.tr("Up to 4 signatures checked.","Maximum 4 semnături verificate.") else s.tr("History unavailable.","Istoric indisponibil.")
            }
        } catch(e: CancellationException) { throw e }
        catch (_: RpcLimit) { message = s.tr("RPC rate limit reached. Retry later.","Limită RPC atinsă. Reîncearcă mai târziu.") }
        catch (_: Exception) { message = s.tr("Unable to retrieve Mainnet balances. Previous balances retained.","Citirea Mainnet a eșuat. Soldurile anterioare au fost păstrate.") }
        finally { syncing = false }
    }
    Block(tr("Portfolio","Portofoliu")) {
        Text("Mainnet · " + tr("Read-only","Doar citire"))
        Text(tr("Sync sends the public address to Solana RPC. No signature or transfer.",
            "Sincronizarea trimite adresa publică la Solana RPC. Fără semnături sau transferuri."))
        if (syncing) LinearProgressIndicator() else SyncButton()
        if (s.get(key).isNotBlank()) Text(Instant.parse(s.get(key)).localTime())
        if (message.isNotBlank()) Text(message)
        OutlinedButton(onClick = { s.editing=null; s.selections.remove(3) }) { Text(tr("Add manually","Adaugă manual")) }
        if (rows.isEmpty()) Text(tr("No investments yet. Search for a token below.","Caută un token mai jos."))
    }
    if (rows.isEmpty()) return
    val mints = rows.filterNot { it.native }.map { it.mint }.distinct().sorted()
    val prices = remember(mints) { mutableStateMapOf<String,JSONObject>() }
    val hasSol=rows.any { it.native }
    var solPrice by remember { mutableStateOf<BigDecimal?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failure by remember { mutableStateOf<String?>(null) }
    var stamp by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(mints,hasSol,refresh) {
        loading=true
        failure=null
        var oldest:Instant?=null
        var cached=false
        var stale=false
        suspend fun load(path:String):JSONObject? {
            val old=SecureGateway.cache.peek(path)
            val data=try { SecureGateway.read(path) }
            catch(e:CancellationException) { throw e }
            catch(e:Exception) {
                failure=accessMessage(e,s.ro)
                old ?: return null
                stale=true
                old
            }
            val instant=Instant.parse(data.getString("fetchedAt"))
            oldest=oldest?.let { minOf(it,instant) } ?: instant
            cached=cached || old===data || data.optBoolean("cached")
            return data
        }
        try {
            if(hasSol) solPrice=load("markets")?.let(::nativePrice)
            for(batch in mints.chunked(20)) {
                val result=load(batchPath(batch))
                val current=result?.let(::batchTokens).orEmpty().filterKeys { it in batch }
                val missing=batch.filter { current[it]?.num("price_usd")?.signum()!=1 }
                val fallback=if(missing.isNotEmpty() && failure==null)
                    load(batchPath(missing).replace("batch/","watch/"))?.optJSONObject("data")
                        ?.optJSONObject("data")?.optJSONObject("attributes")?.optJSONObject("token_prices")
                    else null
                for(m in batch) {
                    val token=current[m]?.let { JSONObject(it.toString()) } ?: JSONObject()
                    if(m in missing) {
                        val price=fallback?.num(m)?.takeIf { it.signum()>0 }
                        token.put("price_usd",price?.toPlainString() ?: JSONObject.NULL)
                    }
                    prices[m]=token
                    val name=token.str("name")
                    val symbol=token.str("symbol")
                    if(!name.isNullOrBlank() && !symbol.isNullOrBlank()) s.put("label:$m","$name · $symbol")
                }
            }
        } finally {
            stamp=oldest?.let {
                val label=when {
                    stale -> s.tr("Stale","Date vechi")
                    cached -> s.tr("Cached","Din cache")
                    else -> s.tr("Updated","Actualizat")
                }
                label+s.tr(" · Oldest quote · "," · Cea mai veche cotație · ")+it.localTime()
            }
            loading=false
        }
    }
    fun unitPrice(h: Holding) = if (h.native) solPrice else prices[h.mint]?.num("price_usd")?.takeIf { it.signum()>0 }
    fun value(h: Holding) = unitPrice(h)?.times(h.quantity)
    Block(tr("Portfolio overview","Sumar portofoliu")) {
        if(loading) LinearProgressIndicator()
        else stamp?.let { Text(it,style=MaterialTheme.typography.labelSmall) }
        failure?.let { Text(it,color=MaterialTheme.colorScheme.error) }
        val known = rows.filter { it.cost != null && value(it)!=null }
        val total = rows.mapNotNull { value(it) }
        val cost = known.sumOf { it.cost!! }
        val pnl = known.sumOf { value(it)!! - it.cost!! }
        Line(tr("Current value","Valoare curentă"),s.amount(total.takeIf { it.isNotEmpty() }?.sumOf { it }))
        if (!loading && total.size < rows.size) Text(tr("Partial valuation · missing prices","Evaluare parțială · lipsesc prețuri"))
        if (known.size < rows.size) Text(tr("Incomplete P&L · only priced holdings with a known cost",
            "Rezultat incomplet · doar poziții cu preț și cost cunoscut"),color=accent(3))
        if (rows.any { it.estimated }) Text(tr("Includes estimates","Include estimări"))
        Line(tr("Investment cost","Costul investiției"),s.amount(rows.mapNotNull { it.cost }.takeIf { it.isNotEmpty() }?.sumOf { it }))
        if (cost.signum()>0) {
            Line(s.tr("P&L","Profit / pierdere"),s.amount(pnl),direction(pnl))
            Line(tr("Return","Randament"),pnl.movePointRight(2).over(cost).show("%"),direction(pnl))
        }
        TextButton(enabled=!loading,onClick={refresh++}) { Text(tr("Refresh prices","Actualizează prețuri")) }
    }
    for (row in rows) {
        val token = prices[row.mint]
        val name = if (row.native) "Solana · SOL" else
            token?.takeIf { !it.str("name").isNullOrBlank() }?.let { it.optString("name")+" · "+it.optString("symbol") } ?: s.get("label:"+row.mint,row.mint.short())
        val analyze = {
            s.go(3,if(row.native) NATIVE_SOL else row.mint)
            s.editing=row.id
            s.investmentRequest=row.id
        }
        Block(name,Modifier.testTag("holding-"+row.id).clickable(onClick=analyze)) {
            Text((if(row.owner.isBlank()) tr("Manual","Manual") else tr("Imported","Importată")+" · "+row.owner.short()) + " · " +
                if(row.native) s.tr("Native SOL","SOL nativ") else row.mint.short())
            Line(tr("Quantity","Cantitate"),row.quantity.stripTrailingZeros().toPlainString())
            Line(tr("Price","Preț"),s.money(unitPrice(row)))
            if(!loading && unitPrice(row)==null) Text(if(failure!=null)
                tr("Quote retrieval incomplete","Preluarea cotațiilor este incompletă")
                else tr("No market quote for this mint","Nu există cotație pentru acest mint"))
            Line(tr("Value","Valoare"),s.amount(value(row)))
            val basis = row.cost
            if (basis==null) Text(tr("Unknown cost basis","Cost de achiziție necunoscut"))
            else {
                Line(if(row.estimated) tr("Estimated cost","Cost estimat") else tr("Confirmed cost","Cost confirmat"),s.amount(basis))
                val pnl = value(row)?.minus(basis)
                Line(s.tr("P&L","Profit / pierdere"),s.amount(pnl),direction(pnl))
                if (row.estimated) Text(s.tr("Jupiter · USDC outflow ≈ USD. Check transfers, fees and the USDC peg.","Jupiter · USDC cheltuit ≈ USD. Verifică transferurile, taxele și paritatea."))
            }
            Row {
                TextButton(onClick=analyze) { Text(tr("Analyze / Edit","Analiză / Editare")) }
                TextButton(onClick={remove=row}) { Text(tr("Delete","Șterge")) }
            }
        }
    }
    remove?.let { row ->
        AlertDialog(onDismissRequest={remove=null},title={Text(tr("Delete local entry?","Ștergi poziția locală?"))},
            text={Text(tr("Wallet assets are unaffected.","Activele din portofel nu sunt afectate."))},
            confirmButton={TextButton(onClick={
                s.save(s.holdings().filterNot { it.id==row.id })
                if(s.editing==row.id) { s.editing=null; s.selections.remove(3) }
                remove=null
            }) { Text(tr("Delete","Șterge")) }},
            dismissButton={TextButton(onClick={remove=null}) { Text(tr("Cancel","Anulează")) }})
    }
}

private fun BigDecimal.entry() = stripTrailingZeros().toPlainString()

@Composable internal fun Investment(mint: String, price: BigDecimal?) {
    val s = LocalSession.current
    val record = s.visible().find { it.id==s.editing && (if(it.native) NATIVE_SOL else it.mint)==mint }
    if (s.editing!=null && record==null) { Text(s.tr("Select a holding from the active wallet.","Alege o poziție din portofelul activ.")); return }
    val rate = s.factor ?: return
    key(record?.id,record?.quantity,record?.cost) {
        var qty by rememberSaveable { mutableStateOf(record?.quantity?.entry().orEmpty()) }
        var cost by rememberSaveable { mutableStateOf(record?.cost?.times(rate)?.round(MathContext(18))?.entry().orEmpty()) }
        var useAverage by rememberSaveable { mutableStateOf(false) }
        var changed by rememberSaveable { mutableStateOf(false) }
        var target by rememberSaveable { mutableStateOf(record?.target?.times(rate)?.round(MathContext(18))?.entry().orEmpty()) }
        var oldRate by rememberSaveable { mutableStateOf(rate.toPlainString()) }
        if (rate.compareTo(oldRate.toBigDecimal())!=0) {
            cost = convertInput(cost,oldRate.toBigDecimal(),rate)
            target = convertInput(target,oldRate.toBigDecimal(),rate)
            oldRate = rate.toPlainString()
        }
        val quantity = positive(qty)
        val entered = positive(cost)?.over(rate)
        val paid = if (!changed && record != null && !useAverage) record.cost else if (useAverage) quantity?.let { entered?.times(it) } else entered
        val goal = positive(target)?.over(rate)
        val requester=remember { BringIntoViewRequester() }
        val visibleHeight=with(LocalDensity.current) { 280.dp.toPx() }
        LaunchedEffect(s.investmentRequest,record?.id) {
            if(record!=null && s.investmentRequest==record.id) {
                withFrameNanos { }
                requester.bringIntoView(Rect(0f,0f,1f,visibleHeight))
                s.investmentRequest=null
            }
        }
        Block(tr("Investment","Investiție"),Modifier.bringIntoViewRequester(requester)) {
            OutlinedTextField(qty,{qty=it},readOnly=record?.owner?.isNotEmpty()==true,
                label={ Text(tr("Quantity held","Cantitate deținută")) }, isError=qty.isNotBlank() && quantity==null)
            val labels = listOf(tr("Total cost","Cost total"),tr("Average price","Preț mediu"))
            Chips(labels,if(useAverage) 1 else 0) { i ->
                if ((i==1)!=useAverage) {
                    cost = if (quantity!=null && paid!=null) (if(i==1) paid.over(quantity) else paid).times(rate).round(MathContext(18)).entry() else ""
                    useAverage=i==1
                }
            }
            OutlinedTextField(cost,{cost=it;changed=true},label={Text(labels[if(useAverage) 1 else 0]+" · "+s.unit)},
                isError=cost.isNotBlank() && entered==null)
            if (paid == null) Text(tr("Unknown cost basis","Cost necunoscut"))
            else if(quantity!=null) {
                Line(labels[0],s.amount(paid))
                Line(labels[1],s.money(paid.over(quantity)))
            }
            if (record?.estimated==true && !changed) Text(s.tr("Estimated · USDC ≈ USD","Estimare · USDC ≈ USD"))
            Line(tr("Current price","Preț curent"),s.money(price))
            if (quantity!=null && price!=null) {
                Line(tr("Current value","Valoare curentă"),s.amount(price*quantity))
                if (paid!=null) {
                    val pos = position(quantity,paid,price)
                    Line(s.tr("P&L","Profit / pierdere"),s.amount(pos.pnl),direction(pos.pnl))
                    Line(tr("Return","Randament"),pos.returnPercent.show("%"),direction(pos.pnl))
                    val ratio = pos.value.over(paid)
                    Line(tr("Capital recovery","Capital recuperat"),ratio.movePointRight(2).show("%"))
                    LinearProgressIndicator(progress={ratio.toFloat().coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth(),color=accent(3))
                    Line(s.tr("Break-even","Prag de rentabilitate"),s.money(pos.breakEven))
                    Line(tr("Growth required","Creștere necesară"),pos.riseNeeded.show("%"))
                }
            }
        }
        Block(tr("Price simulator","Simulator de preț")) {
            OutlinedTextField(target,{ target=it },label={Text(tr("Target price","Preț țintă")+" · "+s.unit)},
                isError=target.isNotBlank() && goal==null)
            Hints(price,goal) { target=it }
            if(quantity!=null && paid!=null) TextButton(onClick={target=(paid.over(quantity)*rate).entry()}) {
                Text(tr("Use break-even","Folosește pragul de recuperare")+" · "+s.money(paid.over(quantity)))
            }
            var compare by rememberSaveable { mutableStateOf(false) }
            TextButton(onClick={compare=!compare}) { Text(tr("Compare with history","Compară cu istoricul")+if(compare) " −" else " +") }
            if(compare) {
                if(mint==NATIVE_SOL) CoinChart("solana",0,target=goal) else History(mint,0,goal)
            }
            if (price!=null) {
                val ratio = goal?.over(price)?.toFloat() ?: 1f
                Slider(ratio.coerceIn(.01f,5f),{ target=(price*rate*it.toString().toBigDecimal()).round(MathContext(12)).entry() },valueRange=.01f..5f)
            }
            if (goal!=null && quantity!=null) {
                val future = quantity*goal
                Line(tr("Future value","Valoare viitoare"),s.amount(future))
                if (paid!=null) {
                    val pnl=future-paid
                    Line(s.tr("P&L","Profit / pierdere"),s.amount(pnl),direction(pnl))
                    Line(tr("Potential return","Randament potențial"),pnl.movePointRight(2).over(paid).show("%"),direction(pnl))
                }
            }
            Button(enabled=quantity!=null && (cost.isBlank() || paid!=null) && (target.isBlank() || goal!=null),
                onClick={
                    val id = record?.id ?: UUID.randomUUID().toString()
                    val item = Holding(id,if(mint==NATIVE_SOL) WSOL else mint,quantity!!,paid,record?.owner.orEmpty(),mint==NATIVE_SOL,
                        record?.estimated==true && !changed,goal)
                    s.save(s.holdings().filterNot { it.id==id }+item)
                    s.editing=id
                }) { Text(tr("Save investment","Salvează investiția")) }
        }
        Block(tr("Average cost simulator","Simulator de cost mediu")) {
            Help(Topic.SIM)
            val extra = Amount(tr("Additional investment","Investiție suplimentară")+" · "+s.unit,paid,true)?.over(rate)
            val buy = Amount(tr("Simulated purchase price","Preț ipotetic")+" · "+s.unit,price)?.over(rate)
            if (quantity!=null && paid!=null && extra!=null && buy!=null) {
                val a = average(quantity,paid,extra,buy)
                Line(tr("Additional tokens","Tokenuri suplimentare"),a.extra.entry())
                Line(tr("New quantity","Cantitate nouă"),a.quantity.entry())
                Line(tr("New total cost","Cost total nou"),s.amount(a.total))
                Line(tr("Previous break-even","Prag anterior"),s.money(paid.over(quantity)))
                Line(tr("New break-even","Prag nou"),s.money(a.price))
            }
            Text(tr("Simulation only. No transaction is executed.","Doar simulare. Nu se execută nicio tranzacție."))
            Text(tr("Excludes fees and slippage.","Nu include comisioane sau derapaj de preț."))
        }
    }
}


internal fun nativePrice(result: JSONObject) = result.optJSONArray("data")?.objects()
    ?.firstOrNull { it.str("id") == "solana" }?.num("current_price")?.takeIf { it.signum()>0 }
