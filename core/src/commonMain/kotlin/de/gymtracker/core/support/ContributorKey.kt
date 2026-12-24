package de.gymtracker.core.support

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Mitwirkenden-Schlüssel: `SP1.<Name>.<Signatur>`, beide Teile base64url ohne Auffüllung. Die Signatur ist ECDSA P-256 mit
 * SHA-256 über die Namensbytes, 64 Bytes (r gefolgt von s, wie WebCrypto sie liefert). Die App kennt nur den öffentlichen
 * Schlüssel, ein Schlüssel lässt sich daraus nicht ableiten. Er schaltet nur den Hinweis aus, keine Funktion.
 */
object ContributorKey {
    private const val PREFIX = "SP1"
    private const val MAX_NAME_BYTES = 64
    private const val SIG_SIZE = 64
    private const val POINT_SIZE = 65

    /** Name des Schlüssels (z. B. wer ihn bekommen hat), wenn er mit dem öffentlichen Schlüssel [publicKey] stimmt, sonst null. */
    @OptIn(ExperimentalEncodingApi::class)
    fun verify(token: String, publicKey: String = SupportConfig.CONTRIBUTOR_PUBLIC_KEY): String? {
        if (publicKey.isBlank()) return null
        val parts = token.trim().split('.')
        if (parts.size != 3 || parts[0] != PREFIX) return null
        val b64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
        val name = runCatching { b64.decode(parts[1]) }.getOrNull() ?: return null
        val sig = runCatching { b64.decode(parts[2]) }.getOrNull() ?: return null
        val key = runCatching { b64.decode(publicKey) }.getOrNull() ?: return null
        if (name.isEmpty() || name.size > MAX_NAME_BYTES || sig.size != SIG_SIZE || key.size != POINT_SIZE || key[0] != 4.toByte()) return null
        val ok = runCatching { verifyEcdsaP256(key, name, derSignature(sig)) }.getOrDefault(false)
        return if (ok) name.decodeToString() else null
    }

    /** r und s (je 32 Bytes) als DER-Folge, wie Java und Apple sie erwarten. */
    internal fun derSignature(raw: ByteArray): ByteArray {
        fun int(bytes: ByteArray): ByteArray {
            val stripped = bytes.dropWhile { it == 0.toByte() }.toByteArray()
            val trimmed = if (stripped.isEmpty()) byteArrayOf(0) else stripped
            val body = if (trimmed[0] < 0) byteArrayOf(0) + trimmed else trimmed
            return byteArrayOf(0x02, body.size.toByte()) + body
        }
        val seq = int(raw.copyOfRange(0, 32)) + int(raw.copyOfRange(32, 64))
        return byteArrayOf(0x30, seq.size.toByte()) + seq
    }
}

/** Prüft eine DER-kodierte ECDSA-Signatur (P-256, SHA-256) mit einem unkomprimierten Punkt als öffentlichem Schlüssel. */
internal expect fun verifyEcdsaP256(publicKeyPoint: ByteArray, message: ByteArray, signatureDer: ByteArray): Boolean
