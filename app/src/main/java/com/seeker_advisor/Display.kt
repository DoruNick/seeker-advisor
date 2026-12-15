package com.seeker_advisor

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun BigDecimal?.show(unit: String = " USD", locale: Locale = Locale.getDefault()): String {
    val value = this ?: return "Unknown"
    val digits = if (unit in listOf(" USD"," EUR") && value.signum() != 0 && value.abs() < BigDecimal.ONE)
        maxOf(2, value.scale() - value.precision() + 8) else 2
    return NumberFormat.getNumberInstance(locale).apply {
        isGroupingUsed = true
        minimumFractionDigits = 2
        maximumFractionDigits = digits
        roundingMode = RoundingMode.HALF_UP
    }.format(value) + unit
}

internal fun Instant.localTime(zone: ZoneId = ZoneId.systemDefault()): String =
    DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm:ss z").withZone(zone).format(this)

@Composable
internal fun direction(value: BigDecimal?) = when (value?.signum()) {
    1 -> if(LocalSession.current.light) Color(0xFF006440) else Color(0xFF63E8A0)
    -1 -> if(LocalSession.current.light) Color(0xFFAC2334) else Color(0xFFFF8585)
    else -> LocalContentColor.current
}

internal fun BigDecimal.compact(unit: String, locale: Locale = Locale.getDefault()): String {
    val scale = when {
        abs() >= BigDecimal("999995000000") -> 12
        abs() >= BigDecimal("999995000") -> 9
        abs() >= BigDecimal("1000000") -> 6
        else -> 0
    }
    if (scale==0) return show(" $unit",locale)
    val suffix = when(scale) { 12 -> "T"; 9 -> "B"; else -> "M" }
    return movePointLeft(scale).show("$suffix $unit",locale)
}

internal fun convertInput(text: String, from: BigDecimal, to: BigDecimal): String {
    if (from.compareTo(to)==0) return text
    val amount = com.seeker_advisor.core.positive(text) ?: return ""
    return amount.over(from).multiply(to).round(java.math.MathContext(18)).stripTrailingZeros().toPlainString()
}

@Composable internal fun BigDecimal?.percent() = this?.show("%") ?: tr("Unknown","Necunoscut")
