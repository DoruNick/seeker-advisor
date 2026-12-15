package com.seeker_advisor

import com.funkatronics.encoders.Base58
import com.seeker_advisor.core.validWalletSignature
import org.junit.Assert.*
import org.junit.Test

class WalletSignatureTest {
    // RFC 8032 section 7.1, TEST 2
    private val address = Base58.encodeToString("3d4017c3e843895a92b70aa74d1b7ebc9c982ccf2ec4968cc0cd55f12af4660c".hexToByteArray())
    private val message = byteArrayOf(0x72)
    private val signature = ("92a009a9f0d4cab8720e820b5f642540a2b27b5416503f8fb3762223ebdb69da" +
        "085ac1e43e15996e458f3613d0f11d8c387b2eaeb4302aeeb00d291612bb0c00").hexToByteArray()

    @Test fun acceptsStandardVector() = assertTrue(validWalletSignature(address, message, signature))

    @Test fun rejectsTampering() {
        assertFalse(validWalletSignature(address, byteArrayOf(0x73), signature))
        assertFalse(validWalletSignature(address, message, signature.copyOf().apply { this[0] = 0 }))
        assertFalse(validWalletSignature(address, message, signature.copyOf(63)))
        assertFalse(validWalletSignature("1".repeat(32), message, signature))
        assertFalse(validWalletSignature("0".repeat(44), message, signature))
    }
}
