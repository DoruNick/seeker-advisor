package com.seeker_advisor

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.seeker_advisor.feature.guard.decodeMint
import org.junit.Assert.*
import org.junit.Test

class MintQrTest {
    @Test fun acceptsPlainMintOnly() {
        val mint = "So11111111111111111111111111111111111111112"
        fun scan(payload: String): String? {
            val qr = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 192, 192)
            val pixels = IntArray(192 * 192) { if (qr[it % 192, it / 192]) 0 else 0xffffff }
            return decodeMint(192, 192, pixels)
        }
        assertEquals(mint, scan(mint))
        assertNull(scan("solana:$mint"))
        assertNull(scan("https://solana.com"))
    }
}
