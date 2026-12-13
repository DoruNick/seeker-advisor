package com.seeker_advisor.feature.guard

import com.google.zxing.*
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.seeker_advisor.core.validMint
import java.nio.ByteBuffer

internal sealed interface ScanResult {
    data object Searching : ScanResult
    data object Invalid : ScanResult
    data class Mint(val address: String) : ScanResult
}

private fun decode(image: LuminanceSource): ScanResult {
    val hints = mapOf(DecodeHintType.TRY_HARDER to true)
    for (source in listOf(image, image.invert())) {
        for (binarizer in listOf(HybridBinarizer(source), GlobalHistogramBinarizer(source))) {
            try {
                val text = QRCodeReader().decode(BinaryBitmap(binarizer), hints).text.trim()
                return if (validMint(text)) ScanResult.Mint(text) else ScanResult.Invalid
            } catch (_: ReaderException) {
                // Retry uneven lighting and light-on-dark QR codes locally.
            }
        }
    }
    return ScanResult.Searching
}

fun decodeMint(width: Int, height: Int, pixels: IntArray): String? =
    (decode(RGBLuminanceSource(width, height, pixels)) as? ScanResult.Mint)?.address

// One instance per serial analyzer. Only luminance is needed for QR recognition.
// QRCodeReader uses finder patterns, so the sensor can be at any rotation.
internal class FrameDecoder {
    private var luma = ByteArray(0)

    fun read(buffer: ByteBuffer, rowStride: Int, pixelStride: Int,
             left: Int, top: Int, width: Int, height: Int): ScanResult {
        if (width <= 0 || height <= 0 || left < 0 || top < 0 || pixelStride <= 0 ||
            (left.toLong() + width - 1) * pixelStride >= rowStride) return ScanResult.Searching
        val last = (top.toLong() + height - 1) * rowStride + (left.toLong() + width - 1) * pixelStride
        if (last >= buffer.remaining()) return ScanResult.Searching
        val plane = buffer.slice()
        if (luma.size != width * height) luma = ByteArray(width * height)
        for (y in 0 until height) {
            val offset = (top + y) * rowStride + left * pixelStride
            if (pixelStride == 1) {
                plane.position(offset)
                plane.get(luma, y * width, width)
            } else {
                for (x in 0 until width) luma[y * width + x] = plane.get(offset + x * pixelStride)
            }
        }
        return decode(PlanarYUVLuminanceSource(luma, width, height, 0, 0, width, height, false))
    }
}
