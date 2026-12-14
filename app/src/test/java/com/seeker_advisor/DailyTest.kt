package com.seeker_advisor

import org.json.JSONObject
import org.junit.Test
import org.junit.Assert.*
import java.nio.ByteBuffer
import java.nio.ByteOrder

class DailyTest {
    @Test fun noCommercialPaymentsAndNoPhoneClock() {
        val pass=Pass(JSONObject().put("now",100L).put("until",86400100L)
            .put("authorized",true).put("enabled",true),123L)
        assertFalse(pass.enabled)
        assertEquals(86400000L,pass.remaining(123))
        assertEquals(1L,pass.remaining(86400122))
        assertEquals(0L,pass.remaining(86400123))
        assertEquals(0L,pass.remaining(0))
    }
    @Test fun checkedTransferOnly() {
        val order=JSONObject().put("source",WSOL).put("wallet",RECIPIENT)
            .put("ref","11111111111111111111111111111111").put("blockhash",SKR)
        val wire=transfer(order,RECIPIENT)
        assertEquals(312,wire.size)
        assertEquals(12,wire[302].toInt())
        assertEquals(6000000L,ByteBuffer.wrap(wire).order(ByteOrder.LITTLE_ENDIAN).getLong(303))
        assertEquals(6,wire.last().toInt())
        assertThrows(IllegalArgumentException::class.java){transfer(order,WSOL)}
        assertThrows(IllegalArgumentException::class.java){transfer(order.put("source",TOKEN_ACCOUNT),RECIPIENT)}
    }
}
