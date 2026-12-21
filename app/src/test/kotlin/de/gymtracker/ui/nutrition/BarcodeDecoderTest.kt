package de.gymtracker.ui.nutrition

import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BarcodeDecoderTest {
    private val w = 640
    private val h = 360
    private val stride = 704 // Kamerazeilen sind oft breiter als das Bild

    /** Graues Bild mit einem Code in der Mitte, optional um 90° gedreht wie im Hochformat. */
    private fun frame(code: String, format: BarcodeFormat, sideways: Boolean): ByteArray {
        val m = MultiFormatWriter().encode(code, format, 240, 100)
        val out = ByteArray(stride * h) { 200.toByte() }
        for (y in 0 until m.height) for (x in 0 until m.width) {
            val v = (if (m.get(x, y)) 30 else 230).toByte()
            if (sideways) out[(50 + x) * stride + 200 + y] = v else out[(100 + y) * stride + 200 + x] = v
        }
        return out
    }

    @Test
    fun readsCodesInBothOrientations() {
        val decoder = BarcodeDecoder()
        listOf("4001724819806" to BarcodeFormat.EAN_13, "96385074" to BarcodeFormat.EAN_8).forEach { (code, format) ->
            assertEquals(code, decoder.decode(frame(code, format, false), stride, w, h, sideways = false))
            assertEquals(code, decoder.decode(frame(code, format, true), stride, w, h, sideways = true))
        }
    }

    @Test
    fun emptyFrameHasNoCode() = assertNull(BarcodeDecoder().decode(ByteArray(stride * h) { 120 }, stride, w, h, sideways = true))
}
