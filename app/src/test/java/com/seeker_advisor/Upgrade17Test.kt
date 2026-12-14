package com.seeker_advisor

import com.seeker_advisor.core.*
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class Upgrade17Test {
    @Test fun crosshairUsesTimeAndRejectsShortReturns() {
        val duration=90*86400000L
        val rows=listOf(Tick(0,10.toBigDecimal()),Tick(100,9.toBigDecimal()),Tick(duration,12.toBigDecimal()))
        assertEquals(2,nearestTick(rows,.6f))
        assertEquals(0,nearestTick(rows,-1f))
        assertEquals(0,windowChange(rows,duration)!!.compareTo(20.toBigDecimal()))
        assertNull(windowChange(rows,duration*2))
        assertNull(windowChange(rows.dropLast(2),duration))
        assertNull(windowChange(listOf(Tick(0,0.toBigDecimal()),rows.last()),duration))
    }

    @Test fun tinyTargetsAndLargeInputs() {
        val price="0.000000000123".toBigDecimal()
        for(i in listOf(-20,-10,-5,0,5,10,20)) {
            val result=scenario(price,100+i)
            assertEquals(0,i.toBigDecimal().compareTo(difference(price,result)))
        }
        assertEquals(0,scenario(100.toBigDecimal()*"0.92".toBigDecimal(),105).compareTo("96.60".toBigDecimal()))
        assertNotNull(positive("1"+"0".repeat(45)))
    }

    @Test fun assetIdentityIsNotAMintAlias() {
        assertTrue(assetKey(NATIVE_SOL))
        assertFalse(validMint(NATIVE_SOL))
        assertEquals("batch/"+WSOL,batchPath(listOf(NATIVE_SOL,WSOL,WSOL)))
        assertFalse(assetKey("SOL"))
    }

    @Test fun interruptionResumesOnNextInterval() = runBlocking {
        var attempts=0
        var errors=0
        var result=0
        try {
            pollMarket(true,{
                if(++attempts==1) throw IOException()
                42
            },{result=it},{errors++}) {
                assertEquals(60000L,it)
                if(attempts==2) throw kotlinx.coroutines.CancellationException()
            }
        } catch (_:kotlinx.coroutines.CancellationException) { }
        assertEquals(1,errors)
        assertEquals(42,result)
    }
}
