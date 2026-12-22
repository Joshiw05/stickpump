@file:OptIn(ExperimentalForeignApi::class)

package de.gymtracker.data.backup

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import platform.zlib.MAX_WBITS
import platform.zlib.ZLIB_VERSION
import platform.zlib.Z_DEFAULT_COMPRESSION
import platform.zlib.Z_DEFAULT_STRATEGY
import platform.zlib.Z_DEFLATED
import platform.zlib.Z_FINISH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.deflate
import platform.zlib.deflateBound
import platform.zlib.deflateEnd
import platform.zlib.deflateInit2_
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2_
import platform.zlib.z_stream

/*
 * Kleines ZIP für Sicherungen. iOS bringt nur zlib mit, kein ZIP. Ohne ZIP64 und Verschlüsselung,
 * die Einträge liegen komplett im Speicher.
 */

private const val LOCAL = 0x04034b50
private const val CENTRAL = 0x02014b50
private const val END = 0x06054b50
private const val END_SIZE = 22
private const val DOS_DATE = 0x21 // 1. Januar 1980, das echte Datum steht im Manifest

internal fun zip(entries: List<Pair<String, ByteArray>>): ByteArray {
    val out = Bytes()
    val directory = Bytes()
    for ((name, data) in entries) {
        val packed = deflate(data)
        val offset = out.size
        // Ab "benötigte Version" sind lokaler und zentraler Kopf gleich aufgebaut.
        fun Bytes.common() {
            u16(20); u16(0); u16(Z_DEFLATED); u16(0); u16(DOS_DATE)
            u32(crc32(data)); u32(packed.size); u32(data.size); u16(name.length); u16(0)
        }
        out.apply { u32(LOCAL); common(); add(name.encodeToByteArray()); add(packed) }
        directory.apply { u32(CENTRAL); u16(20); common(); u16(0); u16(0); u16(0); u32(0); u32(offset); add(name.encodeToByteArray()) }
    }
    val start = out.size
    out.add(directory.toByteArray())
    return out.apply { u32(END); u16(0); u16(0); u16(entries.size); u16(entries.size); u32(directory.size); u32(start); u16(0) }.toByteArray()
}

/** Liest die Einträge. [accept] prüft Namen und liefert die erlaubte Größe. Eine Datei ohne ZIP-Verzeichnis hat keine Einträge. */
internal fun unzip(zip: ByteArray, accept: (name: String) -> Long): Map<String, ByteArray> {
    val end = (zip.size - END_SIZE downTo maxOf(0, zip.size - END_SIZE - 0xFFFF)).firstOrNull { zip.u32(it) == END } ?: return emptyMap()
    val result = mutableMapOf<String, ByteArray>()
    try {
        var at = zip.u32(end + 16)
        repeat(zip.u16(end + 10)) {
            if (zip.u32(at) != CENTRAL) throw damaged()
            val method = zip.u16(at + 10)
            val packed = zip.u32(at + 20)
            val size = zip.u32(at + 24)
            val nameLength = zip.u16(at + 28)
            val name = zip.decodeToString(at + 46, at + 46 + nameLength)
            if (!name.endsWith('/')) {
                val limit = accept(name)
                if (size.toUInt().toLong() > limit) throw BackupException("Die Sicherung ist größer als erlaubt.")
                val header = zip.u32(at + 42)
                if (zip.u32(header) != LOCAL) throw damaged()
                val start = header + 30 + zip.u16(header + 26) + zip.u16(header + 28)
                val raw = zip.copyOfRange(start, start + packed)
                val data = when (method) {
                    0 -> raw
                    Z_DEFLATED -> inflate(raw, size)
                    else -> throw damaged()
                }
                if (data.size != size || crc32(data) != zip.u32(at + 16)) throw damaged()
                result[name] = data
            }
            at += 46 + nameLength + zip.u16(at + 30) + zip.u16(at + 32)
        }
    } catch (e: IndexOutOfBoundsException) {
        throw damaged(e)
    } catch (e: IllegalArgumentException) { // verdrehte Bereiche in copyOfRange
        throw damaged(e)
    }
    return result
}

private fun damaged(cause: Throwable? = null) = BackupException("Die Datei ist keine gültige Sicherung (ZIP beschädigt).", cause)

private fun ByteArray.u16(at: Int): Int = (this[at].toInt() and 0xFF) or ((this[at + 1].toInt() and 0xFF) shl 8)
private fun ByteArray.u32(at: Int): Int = u16(at) or (u16(at + 2) shl 16)

private class Bytes {
    private var data = ByteArray(1024)
    var size = 0
        private set

    fun add(bytes: ByteArray) {
        if (size + bytes.size > data.size) data = data.copyOf(maxOf(data.size * 2, size + bytes.size))
        bytes.copyInto(data, size)
        size += bytes.size
    }

    fun u16(v: Int) = add(byteArrayOf(v.toByte(), (v shr 8).toByte()))
    fun u32(v: Int) { u16(v); u16(v ushr 16) }
    fun toByteArray() = data.copyOf(size)
}

private fun crc32(data: ByteArray): Int =
    if (data.isEmpty()) 0 else data.usePinned { platform.zlib.crc32(0u, it.addressOf(0).reinterpret<UByteVar>(), data.size.toUInt()).toInt() }

/** Negative Fensterbits bedeuten reines Deflate ohne zlib-Kopf, wie ZIP es verlangt. */
private fun deflate(data: ByteArray): ByteArray = memScoped {
    val s = alloc<z_stream>()
    check(deflateInit2_(s.ptr, Z_DEFAULT_COMPRESSION, Z_DEFLATED, -MAX_WBITS, 8, Z_DEFAULT_STRATEGY, ZLIB_VERSION, sizeOf<z_stream>().toInt()) == Z_OK)
    try {
        val out = ByteArray(deflateBound(s.ptr, data.size.toULong()).toInt())
        check(run(s, data, out) { deflate(s.ptr, Z_FINISH) } == Z_STREAM_END)
        out.copyOf(s.total_out.toInt())
    } finally {
        deflateEnd(s.ptr)
    }
}

private fun inflate(data: ByteArray, size: Int): ByteArray = memScoped {
    val s = alloc<z_stream>()
    check(inflateInit2_(s.ptr, -MAX_WBITS, ZLIB_VERSION, sizeOf<z_stream>().toInt()) == Z_OK)
    try {
        val out = ByteArray(size)
        if (run(s, data, out) { inflate(s.ptr, Z_FINISH) } != Z_STREAM_END || s.total_out.toInt() != size) throw damaged()
        out
    } finally {
        inflateEnd(s.ptr)
    }
}

/** Ein Durchgang über den ganzen Puffer. Leere Felder haben keine Adresse, deshalb ein Byte Reserve. */
private fun run(s: z_stream, input: ByteArray, output: ByteArray, step: () -> Int): Int =
    input.ifEmpty { ByteArray(1) }.usePinned { i ->
        output.ifEmpty { ByteArray(1) }.usePinned { o ->
            s.next_in = i.addressOf(0).reinterpret()
            s.avail_in = input.size.toUInt()
            s.next_out = o.addressOf(0).reinterpret()
            s.avail_out = output.size.toUInt()
            step()
        }
    }

private inline fun ByteArray.ifEmpty(other: () -> ByteArray) = if (isEmpty()) other() else this
