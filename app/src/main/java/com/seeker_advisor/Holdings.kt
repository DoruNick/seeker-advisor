package com.seeker_advisor

import java.math.BigDecimal
import java.math.MathContext
import java.util.UUID
import org.json.JSONObject
import org.json.JSONArray

internal val precision = MathContext.DECIMAL128
internal fun BigDecimal.over(n: BigDecimal) = divide(n,precision)
internal data class Holding(
    val id: String, val mint: String, val quantity: BigDecimal, val cost: BigDecimal?,
    val owner: String = "", val native: Boolean = false, val estimated: Boolean = false,
    val target: BigDecimal? = null
) {
    fun json() = JSONObject().put("id",id).put("mint",mint).put("quantity",quantity.toPlainString())
        .put("cost",cost?.toPlainString()).put("owner",owner).put("native",native)
        .put("estimated",estimated).put("target",target?.toPlainString())
    companion object {
        fun from(row: JSONObject) = Holding(row.getString("id"),row.getString("mint"),
            row.getString("quantity").toBigDecimal(),row.num("cost"),row.optString("owner"),
            row.optBoolean("native"),row.optBoolean("estimated"),row.num("target"))
    }
}
internal fun mergeBalances(all: List<Holding>, owner: String, balances: List<Balance>): List<Holding> {
    require(owner.isNotBlank())
    val updated = balances.map { b ->
        val old = all.firstOrNull { it.owner==owner && it.mint==b.mint && it.native==b.native }
        val manual = old?.cost?.takeUnless { old.estimated }
        Holding(old?.id ?: UUID.randomUUID().toString(),b.mint,b.quantity,manual ?: b.estimate,
            owner,b.native,manual==null && b.estimate!=null,old?.target)
    }
    // Preserve user-entered costs for a sold or temporarily unavailable asset.
    return all.filter { it.owner!=owner } + updated + all.filter { it.owner==owner &&
        it.cost != null && !it.estimated && updated.none { item -> item.id == it.id } }
        .map { it.copy(quantity=BigDecimal.ZERO) }
}

internal fun Session.holdings() = JSONArray(get("holdings","[]")).objects().map(Holding::from)
internal fun Session.save(rows: List<Holding>) = put("holdings",JSONArray(rows.map { it.json() }).toString())
internal fun Session.visible() = holdings().filter { (it.owner.isEmpty() || it.owner==wallet) && it.quantity.signum()>0 }

internal data class Average(val extra: BigDecimal, val quantity: BigDecimal, val total: BigDecimal, val price: BigDecimal)
internal fun average(quantity: BigDecimal,cost: BigDecimal,extra: BigDecimal,price: BigDecimal): Average {
    require(listOf(quantity,cost,extra,price).all { it.signum()>0 })
    val tokens = extra.over(price)
    return Average(tokens,quantity+tokens,cost+extra,(cost+extra).over(quantity+tokens))
}
