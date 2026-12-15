package com.seeker_advisor

import org.junit.Assert.*
import org.junit.Test

class Final12Test {
    @Test fun firstFastCheckWaitsForStartAndSaveWithoutBlockingOtherRules() {
        for(seconds in listOf(60L,120L,300L)) {
            var now=100L
            val timing=FastTiming { now }
            val interval=seconds*1000
            assertFalse(timing.waiting("price"))
            timing.start(seconds)
            assertEquals(interval,timing.delayMillis(seconds))
            now+=7000
            timing.defer("volume",seconds)
            now=100+interval-1
            assertTrue(timing.waiting("price"))
            assertTrue(timing.waiting("volume"))
            now++
            assertFalse(timing.waiting("price"))
            assertTrue(timing.waiting("volume"))
            assertEquals(7000L,timing.delayMillis(seconds))
            now+=7000
            assertTrue(timing.newlyDue("volume"))
            timing.forget("volume")
            assertFalse(timing.newlyDue("volume"))
            timing.defer("liquidity",seconds)
            timing.clear()
            assertFalse(timing.waiting("liquidity"))
        }
    }

    @Test fun editingOneRuleRestartsOnlyItsOwnDelay() {
        var time=0L
        val timing=FastTiming { time }
        timing.start(60)
        time=55000
        timing.defer("price",60)
        time=60000
        assertTrue(timing.waiting("price"))
        assertFalse(timing.waiting("reserve"))
        time=115000
        assertTrue(timing.newlyDue("price"))
    }
}
