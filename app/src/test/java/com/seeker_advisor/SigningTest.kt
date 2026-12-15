package com.seeker_advisor

import com.seeker_advisor.core.signedHeaders
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.*
import org.junit.Test

class SigningTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply {
        initialize(ECGenParameterSpec("secp256r1"))
    }.generateKeyPair()

    @Test fun signedEnrollmentAndMarketRequests() {
        val code = java.util.UUID.randomUUID().toString()
        for (invite in listOf(code, null)) {
            val path = if (invite == null) "/v1/global" else "/v1/enroll"
            val method = if (invite == null) "GET" else "POST"
            val h = signedHeaders(keys, "example.org", path, invite)
            val data = listOf("SA1", "example.org", method, path, h["X-SA-Time"],
                h["X-SA-Nonce"], h["X-SA-Key"]).joinToString("\n").toByteArray()
            val verify = Signature.getInstance("SHA256withECDSAinP1363Format")
            verify.initVerify(keys.public)
            verify.update(data)
            assertTrue(verify.verify(Base64.getDecoder().decode(h["X-SA-Signature"])))
            assertFalse(h.containsValue(code))
            if (invite == null) assertNull(h["X-SA-Proof"]) else {
                val mac = Mac.getInstance("HmacSHA256")
                mac.init(SecretKeySpec(code.toByteArray(), "HmacSHA256"))
                assertArrayEquals(mac.doFinal(data), Base64.getDecoder().decode(h["X-SA-Proof"]))
            }
            assertNotEquals(h["X-SA-Nonce"], signedHeaders(keys, "example.org", path, invite)["X-SA-Nonce"])
        }
    }
}
