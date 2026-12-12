package com.example.crypto

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Arrays
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class CipherArmorMode(val id: String, val labelAr: String, val descAr: String) {
    STANDARD(
        id = "standard",
        labelAr = "حزمة درع قياسية",
        descAr = "تنسيق مضغوط وواضح جاهز للصق في أي تطبيق محادثة"
    ),
    STEALTH(
        id = "stealth",
        labelAr = "تمويه نصي خفي",
        descAr = "إخفاء النص المشفر داخل عبارة عربية طبيعية بأحرف غير مرئية"
    )
}

enum class ExpiryOption(val minutes: Long, val labelAr: String) {
    NONE(0L, "بلا انتهاء"),
    FIVE_MIN(5L, "5 دقائق"),
    ONE_HOUR(60L, "ساعة واحدة"),
    ONE_DAY(1440L, "24 ساعة")
}

sealed interface CryptoResult {
    data class Success(
        val output: String,
        val wasCompressed: Boolean = false,
        val expiresAtMillis: Long = 0L,
        val detectedMode: CipherArmorMode = CipherArmorMode.STANDARD
    ) : CryptoResult

    data class Failure(val reasonAr: String) : CryptoResult
}

/**
 * وحدة تشفير محلية بالكامل تعتمد على:
 * - AES-256-GCM (تشفير مصادق مقاوم للتلاعب)
 * - PBKDF2-HMAC-SHA256 بعدد 120,000 دورة مع Salt عشوائي 128-بت
 * - IV عشوائي 96-بت لكل عملية تشفير
 * - صفر تخزين على القرص مع تصفير فوري للمفاتيح والمصفوفات الحساسة في الذاكرة
 */
object LocalCryptoEngine {

    private const val PROTOCOL_VERSION: Byte = 2
    private const val FLAG_COMPRESSED: Byte = 1
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 120_000

    private const val ARMOR_PREFIX = "DR2:"
    private const val LEGACY_ARMOR_PREFIX = "🛡️[SHD2:"
    private const val LEGACY_ARMOR_SUFFIX = "]"

    // أحرف العرض الصفري للتمويه الخفي (2 بت لكل حرف)
    private const val ZW_00 = '\u200B' // Zero Width Space
    private const val ZW_01 = '\u200C' // Zero Width Non-Joiner
    private const val ZW_10 = '\u200D' // Zero Width Joiner
    private const val ZW_11 = '\uFEFF' // Zero Width No-Break Space
    private const val ZW_SENTINEL_START = '\u2060' // Word Joiner
    private const val ZW_SENTINEL_END = '\u2063'   // Invisible Separator

    private val secureRandom = SecureRandom()

    fun isEncryptedPayload(text: String): Boolean {
        if (text.isBlank()) return false
        return extractStandardPayload(text) != null || extractStealthPayload(text) != null
    }

    fun generateStrongPassphrase(length: Int = 16): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789@#%&*!?"
        val chars = CharArray(length)
        for (i in 0 until length) {
            chars[i] = alphabet[secureRandom.nextInt(alphabet.length)]
        }
        val result = String(chars)
        Arrays.fill(chars, '\u0000')
        return result
    }

    fun evaluatePassphraseStrength(passphrase: CharArray): Pair<Float, String> {
        if (passphrase.isEmpty()) return 0f to "أدخل مفتاح التشفير"
        var score = 0
        if (passphrase.size >= 8) score += 25
        if (passphrase.size >= 12) score += 20
        if (passphrase.any { it.isUpperCase() }) score += 15
        if (passphrase.any { it.isLowerCase() }) score += 10
        if (passphrase.any { it.isDigit() }) score += 15
        if (passphrase.any { !it.isLetterOrDigit() }) score += 15

        val fraction = (score.coerceAtMost(100)) / 100f
        val label = when {
            score >= 85 -> "قوي جداً (حماية قصوى)"
            score >= 60 -> "قوي"
            score >= 35 -> "متوسط — يُنصح بإطالته"
            else -> "ضعيف — أضف أرقاماً ورموزاً"
        }
        return fraction to label
    }

    fun encrypt(
        plainText: String,
        passphraseChars: CharArray,
        armorMode: CipherArmorMode = CipherArmorMode.STANDARD,
        expiryOption: ExpiryOption = ExpiryOption.NONE,
        stealthCoverText: String = "السلام عليكم، أرجو أن تكون بخير"
    ): CryptoResult {
        if (plainText.isEmpty()) {
            Arrays.fill(passphraseChars, '\u0000')
            return CryptoResult.Failure("لا يوجد نص لتشفيره")
        }
        if (passphraseChars.size < 4) {
            Arrays.fill(passphraseChars, '\u0000')
            return CryptoResult.Failure("مفتاح التشفير قصير جداً (4 أحرف على الأقل)")
        }

        val salt = ByteArray(SALT_BYTES)
        val iv = ByteArray(IV_BYTES)
        var derivedKeyBytes: ByteArray? = null
        var rawPlainBytes: ByteArray? = null
        var payloadBytes: ByteArray? = null

        try {
            secureRandom.nextBytes(salt)
            secureRandom.nextBytes(iv)

            rawPlainBytes = plainText.toByteArray(StandardCharsets.UTF_8)
            val compressed = compressBytes(rawPlainBytes)
            val useCompression = compressed.size < rawPlainBytes.size
            payloadBytes = if (useCompression) compressed else rawPlainBytes

            val expiresAtMillis = if (expiryOption == ExpiryOption.NONE) {
                0L
            } else {
                System.currentTimeMillis() + expiryOption.minutes * 60_000L
            }

            // Header (AAD): version (1) + flags (1) + expiryMillis (8) = 10 bytes
            val header = ByteBuffer.allocate(10)
                .put(PROTOCOL_VERSION)
                .put(if (useCompression) FLAG_COMPRESSED else 0.toByte())
                .putLong(expiresAtMillis)
                .array()

            derivedKeyBytes = deriveAesKey(passphraseChars, salt)
            val keySpec = SecretKeySpec(derivedKeyBytes, "AES")

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val gcmSpec = GCMParameterSpec(GCM_TAG_BITS, iv)
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, gcmSpec)
            cipher.updateAAD(header)
            val cipherText = cipher.doFinal(payloadBytes)

            val packet = ByteBuffer.allocate(header.size + salt.size + iv.size + cipherText.size)
                .put(header)
                .put(salt)
                .put(iv)
                .put(cipherText)
                .array()

            val encodedOutput = when (armorMode) {
                CipherArmorMode.STANDARD -> {
                    val b64 = base64UrlEncodeNoPad(packet)
                    "$ARMOR_PREFIX$b64"
                }

                CipherArmorMode.STEALTH -> {
                    val cover = stealthCoverText.trim().ifEmpty { "السلام عليكم" }
                    encodeZeroWidth(cover, packet)
                }
            }

            Arrays.fill(packet, 0.toByte())
            return CryptoResult.Success(
                output = encodedOutput,
                wasCompressed = useCompression,
                expiresAtMillis = expiresAtMillis,
                detectedMode = armorMode
            )
        } catch (_: Exception) {
            return CryptoResult.Failure("تعذر إتمام التشفير المحلي، تحقق من المدخلات")
        } finally {
            Arrays.fill(passphraseChars, '\u0000')
            Arrays.fill(salt, 0.toByte())
            Arrays.fill(iv, 0.toByte())
            derivedKeyBytes?.let { Arrays.fill(it, 0.toByte()) }
            rawPlainBytes?.let { Arrays.fill(it, 0.toByte()) }
            if (payloadBytes != null && payloadBytes !== rawPlainBytes) {
                Arrays.fill(payloadBytes, 0.toByte())
            }
        }
    }

    fun decrypt(
        inputText: String,
        passphraseChars: CharArray
    ): CryptoResult {
        if (inputText.isBlank()) {
            Arrays.fill(passphraseChars, '\u0000')
            return CryptoResult.Failure("لا يوجد نص مشفر لفك تشفيره")
        }
        if (passphraseChars.isEmpty()) {
            return CryptoResult.Failure("يرجى إدخال مفتاح التشفير أولاً")
        }

        var packet: ByteArray? = null
        var derivedKeyBytes: ByteArray? = null
        var decryptedPayload: ByteArray? = null

        try {
            val standardRaw = extractStandardPayload(inputText)
            val stealthBytes = if (standardRaw == null) extractStealthPayload(inputText) else null

            val detectedMode: CipherArmorMode
            packet = when {
                standardRaw != null -> {
                    detectedMode = CipherArmorMode.STANDARD
                    base64UrlDecodeNoPad(standardRaw)
                }

                stealthBytes != null -> {
                    detectedMode = CipherArmorMode.STEALTH
                    stealthBytes
                }

                else -> {
                    return CryptoResult.Failure("النص لا يحتوي على حزمة تشفير صالحة من درع المفاتيح")
                }
            }

            // الحد الأدنى: 10 (header) + 16 (salt) + 12 (iv) + 16 (GCM tag) = 54 بايت
            if (packet.size < 54) {
                return CryptoResult.Failure("حزمة التشفير تالفة أو ناقصة")
            }

            val buffer = ByteBuffer.wrap(packet)
            val header = ByteArray(10)
            buffer.get(header)

            val headerBuf = ByteBuffer.wrap(header)
            val version = headerBuf.get()
            val flags = headerBuf.get()
            val expiresAtMillis = headerBuf.long

            if (version != PROTOCOL_VERSION) {
                return CryptoResult.Failure("إصدار حزمة التشفير غير مدعوم")
            }

            val salt = ByteArray(SALT_BYTES)
            val iv = ByteArray(IV_BYTES)
            buffer.get(salt)
            buffer.get(iv)

            val cipherText = ByteArray(buffer.remaining())
            buffer.get(cipherText)

            derivedKeyBytes = deriveAesKey(passphraseChars, salt)
            val keySpec = SecretKeySpec(derivedKeyBytes, "AES")

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(header)
            decryptedPayload = cipher.doFinal(cipherText)

            // التحقق من انتهاء الصلاحية بعد المصادقة على سلامة الرأس عبر GCM AAD
            if (expiresAtMillis > 0L && System.currentTimeMillis() > expiresAtMillis) {
                return CryptoResult.Failure("انتهت صلاحية هذه الرسالة المشفرة ولم يعد بالإمكان فتحها")
            }

            val isCompressed = (flags.toInt() and FLAG_COMPRESSED.toInt()) != 0
            val finalBytes = if (isCompressed) decompressBytes(decryptedPayload) else decryptedPayload
            val plainText = String(finalBytes, StandardCharsets.UTF_8)
            Arrays.fill(finalBytes, 0.toByte())

            return CryptoResult.Success(
                output = plainText,
                wasCompressed = isCompressed,
                expiresAtMillis = expiresAtMillis,
                detectedMode = detectedMode
            )
        } catch (_: javax.crypto.AEADBadTagException) {
            return CryptoResult.Failure("مفتاح التشفير غير صحيح أو تم التلاعب بالنص المشفر")
        } catch (_: Exception) {
            return CryptoResult.Failure("فشل فك التشفير — تأكد من صحة المفتاح واكتمال النص")
        } finally {
            Arrays.fill(passphraseChars, '\u0000')
            packet?.let { Arrays.fill(it, 0.toByte()) }
            derivedKeyBytes?.let { Arrays.fill(it, 0.toByte()) }
            decryptedPayload?.let { Arrays.fill(it, 0.toByte()) }
        }
    }

    private fun deriveAesKey(passphrase: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, PBKDF2_ITERATIONS, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun compressBytes(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream(input.size)
        val buffer = ByteArray(512)
        while (!deflater.finished()) {
            val count = deflater.deflate(buffer)
            if (count <= 0) break
            out.write(buffer, 0, count)
        }
        deflater.end()
        return out.toByteArray()
    }

    private fun decompressBytes(input: ByteArray): ByteArray {
        val inflater = Inflater()
        inflater.setInput(input)
        val out = ByteArrayOutputStream(input.size * 2)
        val buffer = ByteArray(512)
        while (!inflater.finished()) {
            val count = inflater.inflate(buffer)
            if (count <= 0) break
            out.write(buffer, 0, count)
        }
        inflater.end()
        return out.toByteArray()
    }

    private fun extractStandardPayload(text: String): String? {
        val dr2Idx = text.indexOf(ARMOR_PREFIX)
        if (dr2Idx != -1) {
            val start = dr2Idx + ARMOR_PREFIX.length
            var end = start
            while (end < text.length && isBase64UrlChar(text[end])) {
                end++
            }
            if (end > start) {
                return text.substring(start, end)
            }
        }
        val legacyStart = text.indexOf(LEGACY_ARMOR_PREFIX)
        if (legacyStart != -1) {
            val contentStart = legacyStart + LEGACY_ARMOR_PREFIX.length
            val endIdx = text.indexOf(LEGACY_ARMOR_SUFFIX, contentStart)
            if (endIdx != -1 && endIdx > contentStart) {
                return text.substring(contentStart, endIdx).trim()
            }
        }
        return null
    }

    private fun isBase64UrlChar(ch: Char): Boolean {
        return (ch in 'A'..'Z') || (ch in 'a'..'z') || (ch in '0'..'9') || ch == '-' || ch == '_'
    }

    private fun encodeZeroWidth(cover: String, bytes: ByteArray): String {
        val sb = StringBuilder(cover.length + bytes.size * 4 + 2)
        sb.append(cover)
        sb.append(ZW_SENTINEL_START)
        for (b in bytes) {
            val unsigned = b.toInt() and 0xFF
            sb.append(twoBitsToZw((unsigned shr 6) and 0x03))
            sb.append(twoBitsToZw((unsigned shr 4) and 0x03))
            sb.append(twoBitsToZw((unsigned shr 2) and 0x03))
            sb.append(twoBitsToZw(unsigned and 0x03))
        }
        sb.append(ZW_SENTINEL_END)
        return sb.toString()
    }

    private fun extractStealthPayload(text: String): ByteArray? {
        val start = text.indexOf(ZW_SENTINEL_START)
        val end = text.indexOf(ZW_SENTINEL_END, start + 1)
        if (start == -1 || end == -1 || end <= start + 1) return null
        val zwSlice = text.substring(start + 1, end)
        val bits = zwSlice.filter { it == ZW_00 || it == ZW_01 || it == ZW_10 || it == ZW_11 }
        if (bits.isEmpty() || bits.length % 4 != 0) return null
        val out = ByteArray(bits.length / 4)
        for (i in out.indices) {
            val b0 = zwToTwoBits(bits[i * 4])
            val b1 = zwToTwoBits(bits[i * 4 + 1])
            val b2 = zwToTwoBits(bits[i * 4 + 2])
            val b3 = zwToTwoBits(bits[i * 4 + 3])
            out[i] = ((b0 shl 6) or (b1 shl 4) or (b2 shl 2) or b3).toByte()
        }
        return out
    }

    private fun twoBitsToZw(value: Int): Char = when (value) {
        0 -> ZW_00
        1 -> ZW_01
        2 -> ZW_10
        else -> ZW_11
    }

    private fun zwToTwoBits(ch: Char): Int = when (ch) {
        ZW_00 -> 0
        ZW_01 -> 1
        ZW_10 -> 2
        else -> 3
    }

    private const val B64_URL_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    private fun base64UrlEncodeNoPad(data: ByteArray): String {
        val out = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xFF else 0
            val remaining = data.size - i

            out.append(B64_URL_ALPHABET[b0 shr 2])
            out.append(B64_URL_ALPHABET[((b0 and 0x03) shl 4) or (b1 shr 4)])
            if (remaining > 1) {
                out.append(B64_URL_ALPHABET[((b1 and 0x0F) shl 2) or (b2 shr 6)])
            }
            if (remaining > 2) {
                out.append(B64_URL_ALPHABET[b2 and 0x3F])
            }
            i += 3
        }
        return out.toString()
    }

    private fun base64UrlDecodeNoPad(input: String): ByteArray {
        val clean = input.trimEnd('=')
        val out = ByteArrayOutputStream((clean.length * 3) / 4)
        var acc = 0
        var bits = 0
        for (ch in clean) {
            val idx = B64_URL_ALPHABET.indexOf(ch)
            if (idx < 0) throw IllegalArgumentException("Invalid Base64URL char")
            acc = (acc shl 6) or idx
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((acc shr bits) and 0xFF)
            }
        }
        return out.toByteArray()
    }
}
