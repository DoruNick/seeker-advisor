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

fun positive(input: String): BigDecimal? = input.takeIf {
    it.length <= 40 && it.matches(Regex("[0-9]+([.,][0-9]+)?"))
}?.replace(',', '.')?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }

data class Position(val cost: BigDecimal, val pnl: BigDecimal, val breakEven: BigDecimal)

fun position(quantity: BigDecimal, totalPaid: BigDecimal, price: BigDecimal): Position {
    require(quantity.signum() > 0 && totalPaid.signum() > 0 && price.signum() > 0)
    return Position(totalPaid, quantity * price - totalPaid,
        totalPaid.divide(quantity, MathContext.DECIMAL128))
}
