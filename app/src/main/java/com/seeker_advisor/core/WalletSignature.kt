package com.seeker_advisor.core

import com.funkatronics.encoders.Base58
import org.bouncycastle.math.ec.rfc8032.Ed25519

fun validWalletSignature(address: String, message: ByteArray, signature: ByteArray): Boolean {
    if (signature.size != 64 || address.length !in 32..44) return false
    val key = runCatching { Base58.decode(address) }.getOrNull() ?: return false
    return key.size == 32 && Base58.encodeToString(key) == address &&
        Ed25519.validatePublicKeyFull(key, 0) &&
        Ed25519.verify(signature, 0, key, 0, message, 0, message.size)
}
