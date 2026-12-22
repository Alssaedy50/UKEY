package com.example.stickers

import android.graphics.Bitmap
import android.graphics.Color
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * مشفّر GIF89a متحرك شفاف نقي بـ Kotlin (بدون أي مكتبات خارجية).
 * يُستخدم كمسار مضمون لإرسال الملصقات المتحركة عبر commitContent في واتساب وكل تطبيقات الدردشة.
 */
object AnimatedGifEncoder {

    fun encodeAnimatedGif(
        frames: List<Bitmap>,
        delayMs: Int = 85,
        outputFile: File
    ): Boolean {
        if (frames.isEmpty()) return false
        return runCatching {
            val scaledFrames = frames.map { bmp ->
                if (bmp.width > 256 || bmp.height > 256) {
                    Bitmap.createScaledBitmap(bmp, 256, 256, true)
                } else {
                    bmp
                }
            }
            try {
                val w = scaledFrames.first().width
                val h = scaledFrames.first().height
                val out = ByteArrayOutputStream()

                // Header
                out.write("GIF89a".toByteArray(Charsets.US_ASCII))
                // Logical Screen Descriptor (Global Color Table: 256 colors -> 0xF7)
                writeShortLE(out, w)
                writeShortLE(out, h)
                out.write(0xF7) // GCT flag=1, color res=7, sort=0, size=7 (256 entries)
                out.write(0)    // Background color index (transparent)
                out.write(0)    // Pixel aspect ratio

                // Global 256-color palette: index 0 = transparent, indices 1..216 = 6x6x6 web cube, 217..255 = grays
                val palette = buildFixedPalette()
                out.write(palette)

                // NETSCAPE2.0 Application Extension for infinite looping
                out.write(0x21)
                out.write(0xFF)
                out.write(11)
                out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
                out.write(3)
                out.write(1)
                writeShortLE(out, 0) // loop forever
                out.write(0)

                val delayCentis = (delayMs / 10).coerceIn(2, 200)
                val pixels = IntArray(w * h)
                val indexed = ByteArray(w * h)

                for (frame in scaledFrames) {
                    frame.getPixels(pixels, 0, w, 0, 0, w, h)
                    for (i in pixels.indices) {
                        val c = pixels[i]
                        if (Color.alpha(c) < 64) {
                            indexed[i] = 0
                        } else {
                            val r = (Color.red(c) * 5 + 127) / 255
                            val g = (Color.green(c) * 5 + 127) / 255
                            val b = (Color.blue(c) * 5 + 127) / 255
                            indexed[i] = (1 + r * 36 + g * 6 + b).toByte()
                        }
                    }

                    // Graphic Control Extension (dispose to background = 2, transparency = 1)
                    out.write(0x21)
                    out.write(0xF9)
                    out.write(4)
                    out.write(0x09) // disposal=2 (0x08) | transparent flag=1 (0x01)
                    writeShortLE(out, delayCentis)
                    out.write(0) // transparent color index = 0
                    out.write(0)

                    // Image Descriptor
                    out.write(0x2C)
                    writeShortLE(out, 0)
                    writeShortLE(out, 0)
                    writeShortLE(out, w)
                    writeShortLE(out, h)
                    out.write(0) // no local color table

                    // LZW compressed image data (min code size = 8)
                    out.write(8)
                    writeLzwData(out, indexed, 8)
                    out.write(0) // block terminator
                }

                // GIF Trailer
                out.write(0x3B)

                outputFile.parentFile?.mkdirs()
                FileOutputStream(outputFile).use { it.write(out.toByteArray()) }
                true
            } finally {
                scaledFrames.forEachIndexed { i, sb ->
                    if (sb !== frames[i]) sb.recycle()
                }
            }
        }.getOrDefault(false)
    }

    private fun buildFixedPalette(): ByteArray {
        val pal = ByteArray(256 * 3)
        // Index 0: black (transparent)
        var idx = 1
        for (r in 0..5) {
            for (g in 0..5) {
                for (b in 0..5) {
                    pal[idx * 3] = (r * 51).toByte()
                    pal[idx * 3 + 1] = (g * 51).toByte()
                    pal[idx * 3 + 2] = (b * 51).toByte()
                    idx++
                }
            }
        }
        while (idx < 256) {
            val v = ((idx - 217) * 255 / 38).coerceIn(0, 255).toByte()
            pal[idx * 3] = v
            pal[idx * 3 + 1] = v
            pal[idx * 3 + 2] = v
            idx++
        }
        return pal
    }

    private fun writeLzwData(out: ByteArrayOutputStream, data: ByteArray, minCodeSize: Int) {
        val clearCode = 1 shl minCodeSize
        val eofCode = clearCode + 1
        var codeSize = minCodeSize + 1
        var nextCode = eofCode + 1

        val table = IntArray(4096) { -1 }
        val keys = IntArray(4096) { -1 }
        fun resetTable() {
            table.fill(-1)
            keys.fill(-1)
            codeSize = minCodeSize + 1
            nextCode = eofCode + 1
        }

        val block = ByteArray(255)
        var blockLen = 0
        var bitBuf = 0
        var bitCount = 0

        fun flushBlock() {
            if (blockLen > 0) {
                out.write(blockLen)
                out.write(block, 0, blockLen)
                blockLen = 0
            }
        }

        fun emitCode(code: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                block[blockLen++] = (bitBuf and 0xFF).toByte()
                if (blockLen == 255) flushBlock()
                bitBuf = bitBuf ushr 8
                bitCount -= 8
            }
        }

        emitCode(clearCode)
        if (data.isEmpty()) {
            emitCode(eofCode)
            if (bitCount > 0) {
                block[blockLen++] = (bitBuf and 0xFF).toByte()
            }
            flushBlock()
            return
        }

        var prefix = data[0].toInt() and 0xFF
        for (i in 1 until data.size) {
            val k = data[i].toInt() and 0xFF
            val combined = (prefix shl 8) or k
            var hash = ((combined * 2654435761L) ushr 20).toInt() and 0xFFF
            var found = -1
            while (keys[hash] != -1) {
                if (keys[hash] == combined) {
                    found = table[hash]
                    break
                }
                hash = (hash + 1) and 0xFFF
            }
            if (found != -1) {
                prefix = found
            } else {
                emitCode(prefix)
                if (nextCode < 4096) {
                    keys[hash] = combined
                    table[hash] = nextCode++
                    if (nextCode > (1 shl codeSize) && codeSize < 12) {
                        codeSize++
                    }
                } else {
                    emitCode(clearCode)
                    resetTable()
                }
                prefix = k
            }
        }
        emitCode(prefix)
        emitCode(eofCode)
        if (bitCount > 0) {
            block[blockLen++] = (bitBuf and 0xFF).toByte()
        }
        flushBlock()
    }

    private fun writeShortLE(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value shr 8) and 0xFF)
    }
}
