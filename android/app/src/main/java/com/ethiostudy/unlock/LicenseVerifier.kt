package com.ethiostudy.unlock

import android.net.Uri
import android.util.Base64
import org.json.JSONObject
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer

object LicenseVerifier {
    fun tokenFrom(uri: Uri): String? =
        if (uri.scheme == "ethiostudy" && uri.host == "unlock") uri.getQueryParameter("token") else null

    fun verify(token: String, publicKeyBase64: String): Boolean = runCatching {
        val parts = token.split(".")
        require(parts.size == 2)
        val payload = parts[0].decodeBase64()
        val signature = parts[1].decodeBase64()
        val keyBytes = Base64.decode(publicKeyBase64, Base64.NO_WRAP)
        val verifier = Ed25519Signer()
        verifier.init(false, Ed25519PublicKeyParameters(keyBytes, 0))
        verifier.update(payload, 0, payload.size)
        verifier.verifySignature(signature)
    }.getOrDefault(false)

    fun verifyForDevice(token: String, publicKeyBase64: String, deviceHash: String): Boolean =
        verify(token, publicKeyBase64) && runCatching {
            val payload = token.substringBefore('.').decodeBase64()
            val claims = JSONObject(String(payload))
            claims.optString("device_hash") == deviceHash &&
                claims.optLong("expires_at") > System.currentTimeMillis() / 1000
        }.getOrDefault(false)

    private fun String.decodeBase64(): ByteArray =
        Base64.decode(this, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
}

