package com.seeker_advisor

import com.seeker_advisor.core.*
import com.seeker_advisor.feature.radar.AlertState.*
import com.seeker_advisor.feature.radar.rules
import com.seeker_advisor.feature.radar.AlertHistory
import kotlinx.coroutines.runBlocking
import com.seeker_advisor.feature.guard.decodeMint
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class MarketV12Test {
    private val twoBillion = 2_000_000_000L.toBigDecimal()
    private val quote = Quote(50.toBigDecimal(), Instant.EPOCH, twoBillion, twoBillion, null)
    private fun states(q: Quote) = q.rules(positive("50"), positive("2.000.000.000"),
        positive("2,000,000,000")).map { it.state }

    @Test fun radarChecksAllThreeWithoutCrossing() {
        assertEquals(List(3) { TRIGGERED }, states(quote))
        val next = quote.copy(priceUsd = "50.01".toBigDecimal(),
            volume = twoBillion.dec(), reserve = twoBillion.dec(), observedAt = Instant.EPOCH.plusSeconds(60))
        assertEquals(List(3) { TRIGGERED }, states(next))
    }

    @Test fun pollingRetriesAndAlertsOnceEvenForUnchangedCachedData() = runBlocking {
        val waits = mutableListOf<Long>()
        val errors = mutableListOf<Int>()
        val alerts = mutableListOf<Boolean>()
        val history = AlertHistory()
        var attempt = 0
        pollMarket(true, load = {
            when (++attempt) {
                1 -> throw AccessError(502)
                4 -> quote.copy(priceUsd = 49.toBigDecimal())
                6 -> throw AccessError(429)
                else -> quote
            }
        }, onSuccess = {
            alerts.add(history.update(it.rules(50.toBigDecimal(), twoBillion, twoBillion)))
        }, onFailure = { errors.add((it as AccessError).status) },
            waitForNext = { check(waits.size < 6); waits.add(it) })
        assertEquals(listOf(502, 429), errors)
        assertEquals(List(5) { 60_000L }, waits)
        assertEquals(listOf(true, false, false, true), alerts)
    }

    @Test fun missingMetricsDoNotTrigger() {
        assertEquals(listOf(WAITING, UNKNOWN, WAITING), states(quote.copy(
            priceUsd = "49.999".toBigDecimal(), volume = null, reserve = twoBillion.inc())))
        assertTrue(quote.rules(null, null, null).all { it.state == UNSET })
    }

    @Test fun groupedAndDecimalInput() {
        assertEquals(twoBillion, positive("2 000 000 000"))
        assertEquals(twoBillion, positive("2\u202f000\u202f000\u202f000"))
        assertEquals("1234.56".toBigDecimal(), positive("1.234,56"))
        assertEquals("0.001".toBigDecimal(), positive("0,001"))
        listOf("1,2.3", "2,00,000", "2,000.000,00").forEach { assertNull(positive(it)) }
    }

    @Test fun localDisplayPrecision() {
        assertEquals("2,000,000,000.00 USD", twoBillion.show(locale = Locale.US))
        assertEquals("2.000.000.000,00 USD", twoBillion.show(locale = Locale.GERMANY))
        assertEquals("-0.13%", "-0.125".toBigDecimal().show("%", Locale.US))
        assertEquals("2.00%", 2.toBigDecimal().show("%", Locale.US))
        assertEquals("0.00000000012345678 USD", "0.00000000012345678".toBigDecimal().show(locale = Locale.US))
    }

    @Test fun localTimeHonorsDaylightSaving() {
        val zone = ZoneId.of("Europe/Bucharest")
        assertTrue(Instant.parse("2026-07-01T10:15:00Z").localTime(zone).contains("13:15:00"))
        assertTrue(Instant.parse("2026-12-01T10:15:00Z").localTime(zone).contains("12:15:00"))
    }

    @Test fun recoveryUsesCurrentValueForRiseAndCostForReturns() {
        fun at(price: Int) = position(2.toBigDecimal(), 100.toBigDecimal(), price.toBigDecimal())
        assertEquals(80.toBigDecimal(), at(40).value)
        assertEquals("-20.00%", at(40).returnPercent.show("%", Locale.US))
        assertEquals("25.00%", at(40).riseNeeded.show("%", Locale.US))
        assertEquals("20.00%", at(60).returnPercent.show("%", Locale.US))
        assertEquals(0, at(60).riseNeeded.signum())
        assertEquals(0, at(50).riseNeeded.signum())
    }

    @Test fun wrappedSolSmallRotatedAndInvertedInLargePhoto() {
        val mint = "So11111111111111111111111111111111111111112"
        val qr = QRCodeWriter().encode(mint, BarcodeFormat.QR_CODE, 192, 192)
        val w = 1600
        val h = 1200
        val pixels = IntArray(w*h) { 0xffffff }
        for (x in 0 until 192) for (y in 0 until 192) {
            if (qr[y,191-x]) pixels[(y+360)*w+x+550] = 0
        }
        val preview = IntArray(160*120) { pixels[(it / 160)*10*w + (it % 160)*10] }
        assertNull(decodeMint(160,120,preview))
        assertEquals(mint, decodeMint(w,h,pixels))
        for (i in pixels.indices) pixels[i] = pixels[i] xor 0xffffff
        assertEquals(mint, decodeMint(w,h,pixels))
    }
}
