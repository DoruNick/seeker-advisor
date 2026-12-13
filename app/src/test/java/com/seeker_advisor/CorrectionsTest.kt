package com.seeker_advisor

import com.seeker_advisor.core.*
import com.seeker_advisor.feature.radar.*
import java.math.BigDecimal
import java.util.Locale
import org.json.*
import org.junit.Assert.*
import org.junit.Test

class CorrectionsTest {
    @Test fun exactSymbolFirstWithStableTies() {
        val included = JSONArray()
        listOf("JupUSD","JUP","jup").zip(listOf(USDC,WSOL,JUPITER)).forEach { (symbol,mint) ->
            included.put(JSONObject("""{"id":"solana_$mint","type":"token","attributes":{"symbol":"$symbol","address":"$mint"}}"""))
        }
        assertEquals(listOf(WSOL,JUPITER,USDC),tokens(JSONObject().put("data",JSONObject().put("included",included)),"jup").map{it.str("address")})
    }

    @Test fun nativeSolRequiresCanonicalId() {
        val root = JSONObject("""{"data":[{"symbol":"SOL","id":"other","current_price":1},{"id":"solana","current_price":57.32}]}""")
        assertEquals(BigDecimal("57.32"),nativePrice(root))
        assertEquals(BigDecimal("114.64"),nativePrice(root)!!*2.toBigDecimal())
        root.getJSONArray("data").remove(1)
        assertNull(nativePrice(root))
    }

    @Test fun mintMustBelongToRequestedCoin() {
        val root=JSONObject("""{"data":{"id":"usd-coin","mint":"$USDC"}}""")
        assertEquals(USDC,contractMint("usd-coin",root))
        assertNull(contractMint("usdc",root))
        root.getJSONObject("data").put("mint","0x1234")
        assertNull(contractMint("usd-coin",root))
    }

    @Test fun triggerPersistsUntilConditionClears() {
        val rule=Rule("Price",3.toBigDecimal(),"2.00".toBigDecimal(),true)
        val first=nextHit("",rule)
        assertEquals("2",first)
        assertEquals(first,nextHit(first,rule))
        assertEquals(first,nextHit(first,rule.copy(actual=null)))
        assertEquals("",nextHit(first,rule.copy(actual=BigDecimal.ONE)))
        assertEquals("",nextHit(first,rule.copy(limit=null)))
        assertEquals("1",nextHit(first,rule.copy(limit=BigDecimal.ONE)))
    }

    @Test fun convertDraftThresholdAndPortfolio() {
        val fx=BigDecimal("0.92")
        assertEquals("2760",convertInput("3000",BigDecimal.ONE,fx))
        assertEquals("3000",convertInput("2760",fx,BigDecimal.ONE))
        assertEquals("0.46",convertInput("0,50",BigDecimal.ONE,fx))
        val saved=Holding("investment",USDC,1000.toBigDecimal(),3000.toBigDecimal())
        val copy=Holding.from(JSONObject(saved.json().toString()))
        assertEquals(saved,copy)
        assertEquals("2760.00",copy.cost!!.times(fx).toPlainString())
    }

    @Test fun jupRegression() {
        val q=1000.toBigDecimal()
        val cost=3000.toBigDecimal()
        val pos=position(q,cost,BigDecimal("0.20283619"))
        assertEquals("202.84 USD",pos.value.show(locale=Locale.US))
        assertEquals("-93.24%",pos.returnPercent.show("%",Locale.US))
        assertEquals("-2,500.00 USD",position(q,cost,BigDecimal("0.50")).pnl.show(locale=Locale.US))
        val sim=average(q,cost,200.toBigDecimal(),BigDecimal("0.20"))
        assertEquals("1.60 USD",sim.price.show(locale=Locale.US))
    }

    @Test fun threeSlicesDoNotDoubleCountTopTen() {
        val parts=holderParts(listOf(20.toBigDecimal())+List(9){BigDecimal.ONE})!!
        assertEquals(listOf(20,9,71).map{it.toBigDecimal()},parts)
        assertNull(holderParts(listOf(BigDecimal.ONE,null)))
        assertNull(holderParts(listOf(101.toBigDecimal())))
    }

    @Test fun compactAmountsKeepTinyPrices() {
        assertEquals("1.94M USD",BigDecimal("1940000").compact("USD",Locale.US))
        assertEquals("2.93B EUR",BigDecimal("2930000000").compact("EUR",Locale.US))
        assertEquals("1.42T USD",BigDecimal("1420000000000").compact("USD",Locale.US))
        assertEquals("0.000000012345 USD",BigDecimal("0.000000012345").compact("USD",Locale.US))
    }
}
