package com.example.stickers

import android.graphics.Bitmap
import android.os.Build
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * مشفّر ومجمّع WebP ثابت ومتحرك (Animated WebP: VP8X + ANIM + ANMF) أوفلاين بالكامل بكود Kotlin نقي.
 * يلتزم بمعايير ملصقات واتساب وتيليجرام (512×512 شفاف، أقل من 100KB للثابت وأقل من 500KB للمتحرك).
 */
object AnimatedWebpMuxer {

    private const val MAX_STATIC_BYTES = 95_000
    private const val MAX_ANIMATED_BYTES = 480_000

    fun encodeStaticWebp(bitmap: Bitmap, outputFile: File): Boolean {
        return runCatching {
            var bytes = compressSingleWebp(bitmap, 88)
            if (bytes.size > MAX_STATIC_BYTES) bytes = compressSingleWebp(bitmap, 72)
            if (bytes.size > MAX_STATIC_BYTES) bytes = compressSingleWebp(bitmap, 56)
            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { it.write(bytes) }
            true
        }.getOrDefault(false)
    }

    fun encodeAnimatedWebp(
        frames: List<Bitmap>,
        frameDurationMs: Int = 85,
        outputFile: File
    ): Boolean {
        if (frames.isEmpty()) return false
        if (frames.size == 1) return encodeStaticWebp(frames.first(), outputFile)

        return runCatching {
            val width = frames.first().width
            val height = frames.first().height
            var result: ByteArray? = null
            for (quality in intArrayOf(78, 62, 48, 36)) {
                val candidate = muxFrames(frames, width, height, frameDurationMs, quality)
                result = candidate
                if (candidate.size <= MAX_ANIMATED_BYTES) break
            }
            val finalBytes = result ?: return false
            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { it.write(finalBytes) }
            true
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    private fun compressSingleWebp(bitmap: Bitmap, quality: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        bitmap.compress(fmt, quality.coerceIn(10, 100), baos)
        return baos.toByteArray()
    }

    private fun muxFrames(
        frames: List<Bitmap>,
        width: Int,
        height: Int,
        frameDurationMs: Int,
        quality: Int
    ): ByteArray {
        val payload = ByteArrayOutputStream()

        // 1. VP8X chunk (10 bytes): Flags = 0x12 (Alpha bit 4 | Animation bit 1)
        val vp8x = ByteArray(10)
        vp8x[0] = 0x12.toByte()
        writeUInt24LE(vp8x, 4, (width - 1).coerceAtLeast(0))
        writeUInt24LE(vp8x, 7, (height - 1).coerceAtLeast(0))
        writeChunk(payload, "VP8X", vp8x)

        // 2. ANIM chunk (6 bytes): transparent background (BGRA=0) + infinite loop (0)
        val anim = ByteArray(6)
        writeChunk(payload, "ANIM", anim)

        // 3. ANMF chunk per frame
        val dur = frameDurationMs.coerceIn(20, 2000)
        for (bmp in frames) {
            val rawWebp = compressSingleWebp(bmp, quality)
            val frameBitstream = extractFrameChunks(rawWebp)
            val anmfData = ByteArrayOutputStream(16 + frameBitstream.size)
            val header = ByteArray(16)
            // frameX/2 = 0, frameY/2 = 0
            writeUInt24LE(header, 0, 0)
            writeUInt24LE(header, 3, 0)
            writeUInt24LE(header, 6, (width - 1).coerceAtLeast(0))
            writeUInt24LE(header, 9, (height - 1).coerceAtLeast(0))
            writeUInt24LE(header, 12, dur)
            // Bit 0 = 1 (Dispose to background), Bit 1 = 1 (Do NOT blend -> clean transparent frames)
            header[15] = 0x03.toByte()
            anmfData.write(header)
            anmfData.write(frameBitstream)
            writeChunk(payload, "ANMF", anmfData.toByteArray())
        }

        val bodyBytes = payload.toByteArray()
        val riff = ByteArrayOutputStream(12 + bodyBytes.size)
        riff.write("RIFF".toByteArray(Charsets.US_ASCII))
        writeUInt32LE(riff, 4 + bodyBytes.size)
        riff.write("WEBP".toByteArray(Charsets.US_ASCII))
        riff.write(bodyBytes)
        return riff.toByteArray()
    }

    /**
     * يستخرج مقاطع ALPH و VP8/VP8L الخام من ملف WebP مفرد لإدراجها داخل مقطع ANMF.
     */
    private fun extractFrameChunks(webpBytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        if (webpBytes.size < 12) return out.toByteArray()
        var pos = 12 // Skip "RIFF" + size + "WEBP"
        while (pos + 8 <= webpBytes.size) {
            val tag = String(webpBytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = readUInt32LE(webpBytes, pos + 4)
            val dataStart = pos + 8
            val dataEnd = (dataStart + chunkSize).coerceAtMost(webpBytes.size)
            if (tag == "ALPH" || tag == "VP8 " || tag == "VP8L") {
                out.write(webpBytes, pos, 8)
                out.write(webpBytes, dataStart, dataEnd - dataStart)
                if (chunkSize % 2 != 0) out.write(0)
            }
            pos = dataStart + chunkSize + (chunkSize and 1)
        }
        return out.toByteArray()
    }

    private fun writeChunk(out: ByteArrayOutputStream, fourCC: String, data: ByteArray) {
        out.write(fourCC.toByteArray(Charsets.US_ASCII))
        writeUInt32LE(out, data.size)
        out.write(data)
        if (data.size % 2 != 0) out.write(0)
    }

    private fun writeUInt24LE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value shr 8) and 0xFF).toByte()
        buf[offset + 2] = ((value shr 16) and 0xFF).toByte()
    }

    private fun writeUInt32LE(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value shr 8) and 0xFF)
        out.write((value shr 16) and 0xFF)
        out.write((value shr 24) and 0xFF)
    }

    private fun readUInt32LE(buf: ByteArray, offset: Int): Int {
        return (buf[offset].toInt() and 0xFF) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            ((buf[offset + 2].toInt() and 0xFF) shl 16) or
            ((buf[offset + 3].toInt() and 0xFF) shl 24)
    }
}
