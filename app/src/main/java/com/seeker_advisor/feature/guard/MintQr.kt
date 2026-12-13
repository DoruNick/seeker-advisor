package com.seeker_advisor.feature.guard

import com.google.zxing.*
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.seeker_advisor.core.validMint

fun decodeMint(width: Int, height: Int, pixels: IntArray): String? {
    val image = RGBLuminanceSource(width, height, pixels)
    val hints = mapOf(DecodeHintType.TRY_HARDER to true)
    for (source in listOf(image, image.invert())) {
        for (binarizer in listOf(HybridBinarizer(source), GlobalHistogramBinarizer(source))) {
            try {
                val result = QRCodeReader().decode(BinaryBitmap(binarizer), hints)
                return result.text.trim().takeIf(::validMint)
            } catch (_: ReaderException) {
                // Retry uneven lighting and light-on-dark QR codes locally.
            }
        }
    }
    return null
}
