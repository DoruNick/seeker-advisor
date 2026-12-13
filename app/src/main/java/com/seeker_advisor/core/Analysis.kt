package com.seeker_advisor.core

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext

fun validMint(value: String): Boolean {
    if (value.length !in 32..44) return false
    var number = BigInteger.ZERO
    for (c in value) {
        val digit = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz".indexOf(c)
        if (digit < 0) return false
        number = number * BigInteger.valueOf(58) + BigInteger.valueOf(digit.toLong())
    }
    return value.takeWhile { it == '1' }.length + (number.bitLength() + 7) / 8 == 32
}

// A single dot/comma remains a decimal separator, as in v1.1.
private val grouped = Regex("""[0-9]{1,3}([., \u00a0\u202f])[0-9]{3}(?:\1[0-9]{3})*(?:[.,][0-9]+)?""")
private val decimal = Regex("""[0-9]+([.,][0-9]+)?""")

fun positive(input: String): BigDecimal? {
    val text = input.trim()
    if (text.length !in 1..40) return null
    val normalized = if (decimal.matches(text)) text else {
        val separator = grouped.matchEntire(text)?.groupValues?.get(1) ?: return null
        val parts = text.split(separator)
        if (!parts.drop(1).all { it.length == 3 || it.matches(Regex("""[0-9]{3}[.,][0-9]+""")) })
            return null
        parts.joinToString("")
    }
    return normalized.replace(',', '.').toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
}

data class Position(val cost: BigDecimal, val pnl: BigDecimal, val breakEven: BigDecimal) {
    val value = cost + pnl
    val returnPercent = pnl.movePointRight(2).divide(cost, MathContext.DECIMAL128)
    val riseNeeded = if (pnl.signum() >= 0) BigDecimal.ZERO else
        pnl.negate().movePointRight(2).divide(value, MathContext.DECIMAL128)
}

fun position(quantity: BigDecimal, totalPaid: BigDecimal, price: BigDecimal): Position {
    require(quantity.signum() > 0 && totalPaid.signum() > 0 && price.signum() > 0)
    return Position(totalPaid, quantity * price - totalPaid,
        totalPaid.divide(quantity, MathContext.DECIMAL128))
}
