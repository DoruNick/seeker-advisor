package com.seeker_advisor

import com.seeker_advisor.feature.guard.FrameDecoder
import com.seeker_advisor.feature.guard.ScanResult
import java.nio.ByteBuffer
import javax.imageio.ImageIO
import org.junit.Assert.*
import org.junit.Test

class CameraFrameTest {
    // PNG symbols encoded independently of ZXing by node-qrcode 1.5.4 (ECC Q).
    private val decoder = FrameDecoder()
    private val wrapped = "So11111111111111111111111111111111111111112"

    private fun scan(name: String, rotation: Int, stride: Int = 1, invert: Boolean = false): ScanResult {
        val image = ImageIO.read(requireNotNull(javaClass.getResource("/qr/$name.png")))
        val w = 1280
        val h = 960
        val row = w * stride + 32
        val offset = 11
        val plane = ByteBuffer.allocateDirect(offset + row*h)
        for (i in offset until plane.capacity()) plane.put(i, if (invert) 20 else 230.toByte())
        val size = image.width
        for (y in 0 until size) for (x in 0 until size) {
            val (u,v) = when (rotation) {
                90 -> size-1-y to x
                180 -> size-1-x to size-1-y
                270 -> y to size-1-x
                else -> x to y
            }
            val dark = (image.getRGB(x,y) and 255) < 128
            val luma = if (dark xor invert) 20 else 230
            plane.put(offset + (v+220)*row + (u+380)*stride, luma.toByte())
        }
        plane.position(offset)
        val result = decoder.read(plane.asReadOnlyBuffer(),row,stride,200,100,900,760)
        assertEquals(offset, plane.position())
        return result
    }

    @Test fun wrappedSolInAllCameraOrientations() {
        for (rotation in listOf(0,90,180,270))
            assertEquals(ScanResult.Mint(wrapped), scan("wrapped",rotation))
    }

    @Test fun invalidFramesDoNotStopFollowingValidScan() {
        assertEquals(ScanResult.Searching, decoder.read(ByteBuffer.allocate(10),640,1,0,0,640,480))
        assertEquals(ScanResult.Searching, decoder.read(ByteBuffer.allocate(640*480),640,1,0,0,640,480))
        assertEquals(ScanResult.Invalid, scan("payment",0))
        assertEquals(ScanResult.Invalid, scan("invalid",90))
        assertEquals(ScanResult.Mint(wrapped), scan("wrapped",270,2,true))
    }

    @Test fun separateSolanaMintFromPaddedFrame() {
        assertEquals(ScanResult.Mint("EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"), scan("usdc",180,2))
    }
}
