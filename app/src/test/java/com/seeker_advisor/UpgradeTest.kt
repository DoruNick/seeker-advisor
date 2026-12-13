package com.seeker_advisor

import com.seeker_advisor.core.*
import com.seeker_advisor.feature.radar.*
import java.time.Instant
import java.math.BigDecimal
import kotlinx.coroutines.*
import org.json.*
import org.junit.Assert.*
import org.junit.Test

class UpgradeTest {
    private val one = BigDecimal.ONE
    private val ten = BigDecimal.TEN

    @Test fun singleFlightAndExpiry() = runBlocking {
        var time = 0L
        val cache = MarketCache<Int> { time }
        var calls = 0
        suspend fun read() = cache.get("markets",60000) { delay(10); ++calls }
        assertEquals(List(12){1},List(12){ async { read() } }.awaitAll())
        time=59999
        assertEquals(1,read())
        time++
        assertEquals(2,read())
        cache.clear()
        assertNull(cache.peek("markets"))
    }

    @Test fun tokenSearchSeparatesMints() {
        assertNull(queryKey("a"))
        assertNull(queryKey(WSOL))
        assertEquals("736f6c",queryKey("SOL"))
        val matches = listOf(WSOL,USDC,WSOL).map {
            JSONObject("""{"type":"token","id":"solana_$it","attributes":{"symbol":"Same","address":"$it","name":"Example"}}""")
        }
        val root = JSONObject().put("data",JSONObject().put("included",JSONArray(matches)))
        for (q in listOf("same","EXAMPLE")) assertEquals(listOf(WSOL,USDC),tokens(root,q).map { it.str("address") })
        assertEquals(batchPath(listOf(USDC,WSOL)),batchPath(listOf(WSOL,USDC,WSOL,"invalid")))
    }

    @Test fun realSeriesFormats() {
        assertEquals(listOf(Tick(1000,one),Tick(2000,ten)),series(JSONArray("[[2,0,0,0,10],[1,0,0,0,1],null]"),true))
        assertEquals(listOf(Tick(1000,ten)),series(JSONArray("[[1000,10]]"),false))
        assertTrue(series(null,false).isEmpty())
    }

    @Test fun allSixConditions() {
        val quote = Quote(ten,Instant.EPOCH,one,null,one)
        val states = smartRules(quote,List(6){5.toBigDecimal()}).map { it.state }
        assertEquals(listOf(AlertState.TRIGGERED,AlertState.WAITING,AlertState.WAITING,
            AlertState.TRIGGERED,AlertState.UNKNOWN,AlertState.UNKNOWN),states)
    }

    @Test fun historyAndUnavailableSignals() {
        assertEquals("Unknown",flag(JSONObject(),"is_honeypot"))
        assertEquals("No",flag(JSONObject().put("freeze_authority",false),"freeze_authority"))
        val recent = recentList(WSOL, listOf(USDC,WSOL)+(1..10).map { it.toString() })
        assertEquals(10,recent.size)
        assertEquals(WSOL,recent.first())
        assertEquals(1,recent.count { it==WSOL })
    }

    @Test fun simulation() {
        val result = average(one,ten,ten,ten)
        assertEquals(ten,result.price)
        assertEquals(2.toBigDecimal(),result.quantity)
        assertThrows(IllegalArgumentException::class.java) { average(one,ten,ten,BigDecimal.ZERO) }
    }

    @Test fun portfolioIsolation() {
        val old = Holding("id",WSOL,one,ten,"a",target=one)
        assertEquals(old,Holding.from(JSONObject(old.json().toString())))
        val other = old.copy(id="other",owner="b")
        val merged = mergeBalances(listOf(old,other),"a",listOf(Balance(WSOL,ten,estimate=one),Balance(WSOL,one,true)))
        assertTrue(other in merged)
        assertTrue(old.copy(quantity=ten) in merged)
        assertNull(merged.single { it.native }.cost)
        assertEquals(BigDecimal.ZERO,mergeBalances(merged,"a",emptyList()).single { it.owner=="a" }.quantity)
    }

    @Test fun accountAggregationChecksOwner() {
        val row = JSONObject("""{"account":{"data":{"parsed":{"info":{"owner":"a","mint":"$WSOL","tokenAmount":{"amount":"100","decimals":2}}}}}}""")
        assertEquals("2.00",parsedAccounts("a",listOf(row,row)).single().quantity.toPlainString())
        assertThrows(IllegalArgumentException::class.java) { parsedAccounts("b",listOf(row)) }
    }

    @Test fun onlyEstimateUnambiguousAcquisition() {
        val tx = JSONObject("""{"transaction":{"message":{"instructions":[{"programId":"$JUPITER"}],"accountKeys":[{"pubkey":"a","signer":true}]}},
          "meta":{"err":null,"preTokenBalances":[{"owner":"a","mint":"$USDC","uiTokenAmount":{"amount":"10","decimals":0}}],
          "postTokenBalances":[{"owner":"a","mint":"$WSOL","uiTokenAmount":{"amount":"1","decimals":0}}]}}""")
        assertEquals(ten,estimatedCost("a",Balance(WSOL,one),tx))
        assertNull(estimatedCost("a",Balance(WSOL,ten),tx))
        assertNull(estimatedCost("b",Balance(WSOL,one),tx))
        assertNull(estimatedCost("a",Balance(WSOL,one,true),tx))
    }

    @Test fun marketBreakdown() {
        val stats = JSONObject("""{"btc":50,"eth":20,"sol":5}""")
        assertEquals(25.toBigDecimal(),dominance(stats)?.last())
        assertNull(dominance(stats.put("btc",90)))
        val rows = listOf(-1,-5,2,9,0).map { JSONObject().put("change",it) }
        assertEquals(9,movers(rows,true,"change").first().getInt("change"))
        assertEquals(-5,movers(rows,false,"change").first().getInt("change"))
    }
}
