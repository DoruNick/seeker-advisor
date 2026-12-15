package com.seeker_advisor

import com.seeker_advisor.core.*
import java.util.Locale
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class Preview11Test {
    @Test fun providerEnvelopeAndExactMint() {
        val mint="SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3"
        val body=JSONObject("""{"data":{"data":[{"attributes":{"address":"$mint","symbol":"SKR","price_usd":"0.0084101436"}}]}}""")
        val prices=batchTokens(body)
        assertEquals(setOf(mint),prices.keys)
        val price=prices.getValue(mint).num("price_usd")!!
        val result=position(10000.toBigDecimal(),80.toBigDecimal(),price)
        assertEquals("84.10 USD",result.value.amountText("USD",Locale.US))
        assertEquals("4.10 USD",result.pnl.amountText("USD",Locale.US))
        assertEquals("5.13%",result.returnPercent.show("%",Locale.US))
        assertEquals("0.00841 USD",price.show(locale=Locale.US))
        assertEquals("0.18061 USD","0.18061137246688744".toBigDecimal().show(locale=Locale.US))
        assertEquals("0.0084101436",price.toPlainString())
    }
    @Test fun limitsDiffer() {
        for(ro in listOf(false,true)) assertEquals(4,listOf("provider","enrollment","day","busy")
            .map { accessMessage(AccessError(429,it),ro) }.distinct().size)
        assertFalse(BuildConfig.MAINNET_PAYMENTS)
    }
}
