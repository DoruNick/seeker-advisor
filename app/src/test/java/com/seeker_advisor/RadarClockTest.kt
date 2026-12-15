package com.seeker_advisor

import com.seeker_advisor.core.Quote
import com.seeker_advisor.feature.radar.AlertHistory
import com.seeker_advisor.feature.radar.rules
import java.time.Instant
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class RadarClockTest {
    @Test fun automaticAlertAfterRealMinute() = runBlocking {
        val history = AlertHistory()
        val updates = mutableListOf<Boolean>()
        val start = System.nanoTime()
        withTimeout(80_000L) {
            val job = launch {
                pollMarket(true, load = {
                    val price = if (updates.isEmpty()) 49 else 51
                    Quote(price.toBigDecimal(), Instant.now(), null, null, null)
                }, onSuccess = { quote ->
                    updates.add(history.update(quote.rules(50.toBigDecimal(), null, null)))
                    if (updates.size == 2) cancel()
                }, onFailure = { throw it })
            }
            job.join()
        }
        assertEquals(listOf(false, true), updates)
        assertTrue(System.nanoTime() - start >= 60_000_000_000L)
    }
}
