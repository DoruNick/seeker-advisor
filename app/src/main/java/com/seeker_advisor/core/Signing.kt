package com.seeker_advisor.core

import java.security.KeyPair
import java.security.Signature
import java.util.Base64
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

// Android ECDSA returns DER. Workers Web Crypto expects fixed-width r || s.
private fun rawSignature(der: ByteArray): ByteArray {
    require(der[0].toInt() == 48 && der[1].toInt() == der.size - 2)
    var offset = 2
    val raw = ByteArray(64)
    for (end in listOf(32, 64)) {
        require(der[offset++].toInt() == 2)
        val length = der[offset++].toInt()
        require(length in 1..33 && (length < 33 || der[offset].toInt() == 0))
        val size = minOf(length, 32)
        offset += length
        der.copyInto(raw, end - size, offset - size, offset)
    }
    require(offset == der.size)
    return raw
}

fun signedHeaders(keys: KeyPair, host: String, path: String, code: String?, wallet:String="", proof:String=""): Map<String, String> {
    val encoder = Base64.getEncoder()
    val key = encoder.encodeToString(keys.public.encoded)
    val nonce = UUID.randomUUID().toString().replace("-", "")
    val time = System.currentTimeMillis().toString()
    val method = if (code == null) "GET" else "POST"
    val fields = listOf("SA1", host, method, path, time, nonce, key)
    val message = (if(path.startsWith("/v2/")) fields+listOf(wallet,proof) else fields).joinToString("\n").toByteArray()
    val signer = Signature.getInstance("SHA256withECDSA")
    signer.initSign(keys.private)
    signer.update(message)
    val headers = mutableMapOf(
        "X-SA-Key" to key, "X-SA-Time" to time, "X-SA-Nonce" to nonce,
        "X-SA-Signature" to encoder.encodeToString(rawSignature(signer.sign()))
    )
    if(wallet.isNotBlank()) headers["X-SA-Wallet"]=wallet
    if(proof.isNotBlank()) headers["X-SA-Wallet-Proof"]=proof
    if (code != null) {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(code.toByteArray(), "HmacSHA256"))
        headers["X-SA-Proof"] = encoder.encodeToString(mac.doFinal(message))
    }
    return headers
}
