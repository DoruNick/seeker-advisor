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
