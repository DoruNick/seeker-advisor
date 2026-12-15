package com.seeker_advisor

import com.seeker_advisor.core.validMint
import kotlinx.coroutines.*
import org.json.*
import java.math.BigDecimal
import java.net.HttpURLConnection
import java.net.URL

internal const val USDC = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"
internal const val JUPITER = "JUP6LkbZbjS1jKKwapdHNy74zcZ3tLUZoi5QNyVTaV4"
private val programs = listOf("TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA",
    "TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb")

internal data class Balance(val mint: String, val quantity: BigDecimal, val native: Boolean = false,
                            val estimate: BigDecimal? = null)
internal data class Snapshot(val items: List<Balance>, val excluded: Int, val historyAvailable: Boolean)

private fun tokenAmount(value: JSONObject) =
    value.getString("amount").toBigDecimal().movePointLeft(value.getInt("decimals"))

internal fun parsedAccounts(wallet: String, accounts: List<JSONObject>): List<Balance> {
    val amounts = mutableMapOf<String, BigDecimal>()
    for (row in accounts) {
        val info = row.getJSONObject("account").getJSONObject("data").getJSONObject("parsed").getJSONObject("info")
        val mint = info.getString("mint")
        require(validMint(mint) && info.getString("owner") == wallet)
        val quantity = tokenAmount(info.getJSONObject("tokenAmount"))
        if (quantity.signum() > 0) amounts[mint] = (amounts[mint] ?: BigDecimal.ZERO) + quantity
    }
    return amounts.map { Balance(it.key,it.value) }
}

// Accept only a successful Jupiter trade from a zero token balance covering
// the entire current holding. USD is an approximation using the USDC peg.
internal fun estimatedCost(wallet: String, holding: Balance, tx: JSONObject): BigDecimal? {
    if (holding.native || holding.mint == USDC) return null
    val meta = tx.optJSONObject("meta") ?: return null
    if (!meta.has("err") || !meta.isNull("err")) return null
    val message = tx.optJSONObject("transaction")?.optJSONObject("message") ?: return null
    if (message.optJSONArray("instructions")?.objects()?.none { it.str("programId")==JUPITER } != false) return null
    if (message.optJSONArray("accountKeys")?.objects()?.none { it.str("pubkey")==wallet && it.optBoolean("signer") } != false) return null
    fun amounts(key: String) = meta.getJSONArray(key).objects().filter { it.str("owner")==wallet }
        .groupBy { it.getString("mint") }.mapValues { (_, rows) -> rows.sumOf { tokenAmount(it.getJSONObject("uiTokenAmount")) } }
    val before = amounts("preTokenBalances")
    val after = amounts("postTokenBalances")
    if ((before[holding.mint] ?: BigDecimal.ZERO).signum()!=0 ||
        after[holding.mint]?.compareTo(holding.quantity)!=0) return null
    val changes = (before.keys + after.keys).filter {
        (before[it] ?: BigDecimal.ZERO).compareTo(after[it] ?: BigDecimal.ZERO)!=0
    }
    if (changes.toSet()!=setOf(USDC,holding.mint)) return null
    return ((before[USDC] ?: return null) - (after[USDC] ?: BigDecimal.ZERO)).takeIf { it.signum()>0 }
}

internal class RpcLimit : Exception()
internal object Mainnet {
    private enum class Method { getBalance, getTokenAccountsByOwner, getSignaturesForAddress, getTransaction, getTokenSupply }
    private suspend fun call(method: Method, vararg args: Any): Any = withContext(Dispatchers.IO) {
        val body = JSONObject().put("jsonrpc","2.0").put("id",1).put("method",method.name)
            .put("params", JSONArray(args.toList())).toString().toByteArray()
        val connection = URL("https://api.mainnet-beta.solana.com").openConnection() as HttpURLConnection
        try {
            connection.requestMethod="POST"
            connection.instanceFollowRedirects=false
            connection.connectTimeout=5000
            connection.readTimeout=10000
            connection.setRequestProperty("Content-Type","application/json")
            connection.doOutput=true
            connection.outputStream.use { it.write(body) }
            if (connection.responseCode == 429) throw RpcLimit()
            check(connection.responseCode == 200)
            val root = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            check(!root.has("error"))
            root.get("result")
        } finally { connection.disconnect() }
    }

    suspend fun sync(wallet: String): Snapshot {
        require(validMint(wallet))
        val config = JSONObject().put("commitment","finalized")
        val sol = (call(Method.getBalance,wallet,config) as JSONObject).getLong("value").toBigDecimal().movePointLeft(9)
        val rows = programs.flatMap { program ->
            val filter = JSONObject().put("programId",program)
            (call(Method.getTokenAccountsByOwner,wallet,filter,config.put("encoding","jsonParsed")) as JSONObject)
                .getJSONArray("value").objects()
        }
        val candidates = parsedAccounts(wallet,rows)
        val whole = rows.map { it.getJSONObject("account").getJSONObject("data").getJSONObject("parsed").getJSONObject("info") }
            .filter { it.getJSONObject("tokenAmount").getInt("decimals")==0 }.map { it.getString("mint") }.toSet()
        var checked = 0
        val tokens = candidates.filter { token ->
            if (token.mint !in whole || token.quantity > BigDecimal.ONE) true
            else if (++checked > 4) false
            else try {
                (call(Method.getTokenSupply,token.mint) as JSONObject).getJSONObject("value").getString("amount").toBigDecimal() > BigDecimal.ONE
            } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
        }
        val estimates = mutableMapOf<String,BigDecimal>()
        var available = false
        try {
            val seen = mutableSetOf<String>()
            val signatures = call(Method.getSignaturesForAddress,wallet,JSONObject().put("limit",4)) as JSONArray
            for (record in signatures.objects().filter { it.isNull("err") }) {
                delay(400)
                val tx = call(Method.getTransaction,record.getString("signature"),
                    JSONObject().put("encoding","jsonParsed").put("maxSupportedTransactionVersion",0)) as? JSONObject ?: break
                val meta = tx.getJSONObject("meta")
                val touched = listOf("preTokenBalances","postTokenBalances").flatMap { meta.getJSONArray(it).objects() }
                    .filter { it.str("owner")==wallet }.map { it.getString("mint") }.toSet()
                tokens.filter { it.mint in touched && seen.add(it.mint) }.forEach { token ->
                    estimatedCost(wallet,token,tx)?.let { estimates.putIfAbsent(token.mint,it) }
                }
            }
            available = true
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { /* A missing archive must not erase a successful balance read. */ }
        return Snapshot(listOf(Balance(WSOL,sol,true)) + tokens.map { it.copy(estimate=estimates[it.mint]) },
            candidates.size-tokens.size,available)
    }
}
