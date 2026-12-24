package de.gymtracker.core.support

import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Stellt Schlüssel so aus, wie es `scripts/support-key.ps1` und `support_key.py` tun (Signatur als r gefolgt von s, je 32 Bytes),
 * und prüft, dass die App sie annimmt. Viele Durchläufe, damit auch führende Nullen und gesetzte höchste Bits vorkommen.
 */
class ContributorKeyJvmTest {
    private fun b64(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)

    private fun fixed32(v: java.math.BigInteger): ByteArray {
        val raw = v.toByteArray().dropWhile { it == 0.toByte() }.toByteArray()
        return ByteArray(32 - raw.size) + raw
    }

    /** DER-Signatur der JVM in 64 Bytes r||s umwandeln. */
    private fun derToRaw(der: ByteArray): ByteArray {
        var i = 2
        val parts = mutableListOf<ByteArray>()
        repeat(2) {
            val n = der[i + 1].toInt() and 0xFF
            parts += fixed32(java.math.BigInteger(der.copyOfRange(i + 2, i + 2 + n)))
            i += 2 + n
        }
        return parts[0] + parts[1]
    }

    @Test fun acceptsKeysSignedLikeTheScriptsDo() {
        val gen = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
        repeat(150) { n ->
            val pair = gen.generateKeyPair()
            val point = (pair.public as ECPublicKey).w
            val pub = byteArrayOf(4) + fixed32(point.affineX) + fixed32(point.affineY)
            val name = "Müller Äpfel $n".encodeToByteArray()
            val sig = Signature.getInstance("SHA256withECDSA").run {
                initSign(pair.private); update(name); sign()
            }
            val token = "SP1.${b64(name)}.${b64(derToRaw(sig))}"
            assertEquals("Müller Äpfel $n", ContributorKey.verify(token, b64(pub)), "Durchlauf $n")
            assertNull(ContributorKey.verify("SP1.${b64("Mueller".encodeToByteArray())}.${token.substringAfterLast('.')}", b64(pub)))
        }
    }
}
