package de.gymtracker.core.support

import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/** SubjectPublicKeyInfo-Kopf für P-256, davor kommt der Punkt. */
private val SPKI_HEADER = "3059301306072a8648ce3d020106082a8648ce3d030107034200".chunked(2).map { it.toInt(16).toByte() }.toByteArray()

internal actual fun verifyEcdsaP256(publicKeyPoint: ByteArray, message: ByteArray, signatureDer: ByteArray): Boolean {
    val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(SPKI_HEADER + publicKeyPoint))
    return Signature.getInstance("SHA256withECDSA").run {
        initVerify(key)
        update(message)
        verify(signatureDer)
    }
}
