package com.seeker_advisor

import androidx.compose.foundation.layout.*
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
                message = "Mainnet · " + snapshot.items.size + " balances · " + snapshot.excluded +
                    " unclassified / NFT skipped. " + if (snapshot.historyAvailable) "Last 4 signatures checked." else "History unavailable."
            }
        } catch(e: CancellationException) { throw e }
        catch (_: RpcLimit) { message = "RPC rate limit reached. Retry later." }
        catch (_: Exception) { message = "Unable to retrieve Mainnet balances. Previous balances retained." }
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
    val prices = remember(mints,refresh) { mutableStateMapOf<String,JSONObject>() }
    mints.chunked(20).forEach { batch ->
        Data(batchPath(batch),refresh) { result ->
            LaunchedEffect(result) { prices.putAll(batchTokens(result)) }
        }
    }
    var solPrice by remember(refresh) { mutableStateOf<BigDecimal?>(null) }
    if (rows.any { it.native }) Data("markets",refresh) { result ->
        LaunchedEffect(result) { solPrice = nativePrice(result) }
    }
    fun unitPrice(h: Holding) = if (h.native) solPrice else prices[h.mint]?.num("price_usd")
    fun value(h: Holding) = unitPrice(h)?.times(h.quantity)
    Block(tr("Portfolio overview","Sumar portofoliu")) {
        val known = rows.filter { it.cost != null && value(it)!=null }
        val total = rows.mapNotNull { value(it) }
        val cost = known.sumOf { it.cost!! }
        val pnl = known.sumOf { value(it)!! - it.cost!! }
        Line(tr("Current value","Valoare curentă"),s.money(total.takeIf { it.isNotEmpty() }?.sumOf { it }))
        if (total.size < rows.size) Text(tr("Partial valuation · missing prices","Evaluare parțială · lipsesc prețuri"))
        if (known.size < rows.size) Text(tr("Incomplete P&L · only priced holdings with a known cost",
            "Rezultat incomplet · doar poziții cu preț și cost cunoscut"),color=accent(3))
        if (rows.any { it.estimated }) Text(tr("Includes estimates","Include estimări"))
        Line(tr("Investment cost","Costul investiției"),s.money(rows.mapNotNull { it.cost }.takeIf { it.isNotEmpty() }?.sumOf { it }))
        if (cost.signum()>0) {
            Line("P&L",s.money(pnl),direction(pnl))
            Line(tr("Return","Randament"),pnl.movePointRight(2).over(cost).show("%"),direction(pnl))
        }
        TextButton(onClick={refresh++}) { Text(tr("Refresh prices","Actualizează prețuri")) }
    }
    for (row in rows) {
        val token = prices[row.mint]
        val name = if (row.native) "Solana · SOL" else
            token?.let { it.optString("name")+" · "+it.optString("symbol") } ?: s.get("label:"+row.mint,row.mint.short())
        Block(name) {
            Text((if(row.owner.isBlank()) tr("Manual","Manual") else row.owner.short()) + " · " +
                if(row.native) "Native SOL" else row.mint.short())
            Line(tr("Quantity","Cantitate"),row.quantity.stripTrailingZeros().toPlainString())
            Line(tr("Price","Preț"),s.money(unitPrice(row)))
            Line(tr("Value","Valoare"),s.money(value(row)))
            val basis = row.cost
            if (basis==null) Text(tr("Unknown cost basis","Cost de achiziție necunoscut"))
            else {
                Line(if(row.estimated) tr("Estimated cost","Cost estimat") else tr("Confirmed cost","Cost confirmat"),s.money(basis))
                val pnl = value(row)?.minus(basis)
                Line("P&L",s.money(pnl),direction(pnl))
                if (row.estimated) Text("Jupiter · USDC outflow ≈ USD. Check transfers, fees and the USDC peg.")
            }
            Row {
                TextButton(onClick={s.go(3,row.mint); s.editing=row.id}) { Text(tr("Analyze / Edit","Analiză / Editare")) }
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
    val record = s.visible().find { it.id==s.editing && it.mint==mint }
    if (s.editing!=null && record==null) { Text("Select a holding from the active wallet."); return }
    val rate = s.factor ?: return
    key(record?.id,record?.quantity,s.unit,record?.cost) {
        var qty by rememberSaveable { mutableStateOf(record?.quantity?.entry().orEmpty()) }
        var cost by rememberSaveable { mutableStateOf(record?.cost?.times(rate)?.round(MathContext(18))?.entry().orEmpty()) }
        var useAverage by rememberSaveable { mutableStateOf(false) }
        var changed by rememberSaveable { mutableStateOf(false) }
        var target by rememberSaveable { mutableStateOf(record?.target?.times(rate)?.round(MathContext(18))?.entry().orEmpty()) }
        val quantity = positive(qty)
        val entered = positive(cost)?.over(rate)
        val paid = if (!changed && record != null && !useAverage) record.cost else if (useAverage) quantity?.let { entered?.times(it) } else entered
        val goal = positive(target)?.over(rate)
        Block(tr("Investment","Investiție")) {
            OutlinedTextField(qty,{qty=it.take(40)},readOnly=record?.owner?.isNotEmpty()==true,
                label={ Text(tr("Quantity held","Cantitate deținută")) }, isError=qty.isNotBlank() && quantity==null)
            val labels = listOf(tr("Total cost","Cost total"),tr("Average price","Preț mediu"))
            Chips(labels,if(useAverage) 1 else 0) { i ->
                if ((i==1)!=useAverage) {
                    cost = if (quantity!=null && paid!=null) (if(i==1) paid.over(quantity) else paid).times(rate).entry() else ""
                    useAverage=i==1
                }
            }
            OutlinedTextField(cost,{cost=it.take(40);changed=true},label={Text(labels[if(useAverage) 1 else 0]+" · "+s.unit)},
                isError=cost.isNotBlank() && entered==null)
            if (paid == null) Text(tr("Unknown cost basis","Cost necunoscut"))
            else if(quantity!=null) {
                Line(labels[0],s.money(paid))
                Line(labels[1],s.money(paid.over(quantity)))
            }
            if (record?.estimated==true && !changed) Text("Estimated · USDC ≈ USD")
            Line(tr("Current price","Preț curent"),s.money(price))
            if (quantity!=null && price!=null) {
                Line(tr("Current value","Valoare curentă"),s.money(price*quantity))
                if (paid!=null) {
                    val pos = position(quantity,paid,price)
                    Line("P&L",s.money(pos.pnl),direction(pos.pnl))
                    Line(tr("Return","Randament"),pos.returnPercent.show("%"),direction(pos.pnl))
                    val ratio = pos.value.over(paid)
                    Line(tr("Capital recovery","Capital recuperat"),ratio.movePointRight(2).show("%"))
                    LinearProgressIndicator(progress={ratio.toFloat().coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth(),color=accent(3))
                    Line("Break-even",s.money(pos.breakEven))
                    Line(tr("Growth required","Creștere necesară"),pos.riseNeeded.show("%"))
                }
            }
        }
        Block(tr("Price simulator","Simulator de preț")) {
            OutlinedTextField(target,{ target=it.take(40) },label={Text(tr("Target price","Preț țintă")+" · "+s.unit)},
                isError=target.isNotBlank() && goal==null)
            if (price!=null) {
                val ratio = goal?.over(price)?.toFloat() ?: 1f
                Slider(ratio.coerceIn(.01f,5f),{ target=(price*rate*it.toString().toBigDecimal()).round(MathContext(12)).entry() },valueRange=.01f..5f)
            }
            if (goal!=null && quantity!=null) {
                val future = quantity*goal
                Line(tr("Future value","Valoare viitoare"),s.money(future))
                if (paid!=null) {
                    val pnl=future-paid
                    Line("P&L",s.money(pnl),direction(pnl))
                    Line(tr("Potential return","Randament potențial"),pnl.movePointRight(2).over(paid).show("%"),direction(pnl))
                }
            }
            Button(enabled=quantity!=null && (cost.isBlank() || paid!=null) && (target.isBlank() || goal!=null),
                onClick={
                    val id = record?.id ?: UUID.randomUUID().toString()
                    val item = Holding(id,mint,quantity!!,paid,record?.owner.orEmpty(),record?.native==true,
                        record?.estimated==true && !changed,goal)
                    s.save(s.holdings().filterNot { it.id==id }+item)
                    s.editing=id
                }) { Text(tr("Save investment","Salvează investiția")) }
        }
        Block(tr("Average cost simulator","Simulator de cost mediu")) {
            val extra = Amount(tr("Additional investment","Investiție suplimentară")+" · "+s.unit)?.over(rate)
            val buy = Amount(tr("Simulated purchase price","Preț ipotetic")+" · "+s.unit)?.over(rate)
            if (quantity!=null && paid!=null && extra!=null && buy!=null) {
                val a = average(quantity,paid,extra,buy)
                Line(tr("Additional tokens","Tokenuri suplimentare"),a.extra.entry())
                Line(tr("New quantity","Cantitate nouă"),a.quantity.entry())
                Line(tr("New total cost","Cost total nou"),s.money(a.total))
                Line(tr("Previous break-even","Prag anterior"),s.money(paid.over(quantity)))
                Line(tr("New break-even","Prag nou"),s.money(a.price))
            }
            Text("Simulation only. No transaction is executed.")
            Text(tr("Excludes fees and slippage.","Nu include comisioane sau derapaj de preț."))
        }
    }
}


internal fun nativePrice(result: JSONObject) = result.optJSONArray("data")?.objects()
    ?.firstOrNull { it.str("id") == "solana" }?.num("current_price")?.takeIf { it.signum()>0 }
