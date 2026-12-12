package com.seeker_advisor.feature.recovery

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.seeker_advisor.Amount
import com.seeker_advisor.core.position
import com.seeker_advisor.show
import java.math.BigDecimal

@Composable
internal fun Calculator(price: BigDecimal) {
    val quantity = Amount("Quantity held")
    val paid = Amount("Total cost including fees (USD)")
    val scenario = Amount("Optional target price (USD)")
    if (quantity != null && paid != null) {
        val current = position(quantity, paid, price)
        Text("Cost basis   " + current.cost.show())
        Text("Unrealized P&L   " + current.pnl.show())
        Text("Break-even per token   " + current.breakEven.show())
        if (scenario != null) Text("Target P&L   " + position(quantity, paid, scenario).pnl.show())
        Text("Excludes future fees and slippage.")
    }
}
