package com.seeker_advisor.feature.guard

import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.seeker_advisor.core.validMint

fun decodeMint(width: Int, height: Int, pixels: IntArray): String? {
    val source = RGBLuminanceSource(width, height, pixels)
    return try {
        QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text.trim().takeIf(::validMint)
    } catch (_: ReaderException) {
        null
    }
}
