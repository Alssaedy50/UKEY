package com.example

import com.example.crypto.CipherArmorMode
import com.example.crypto.CryptoResult
import com.example.crypto.ExpiryOption
import com.example.crypto.LocalCryptoEngine
import com.example.keyboard.KeyboardLanguage
import com.example.keyboard.KeyboardLayer
import com.example.keyboard.KeyboardLayouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalCryptoEngineTest {

    @Test
    fun encryptAndDecrypt_shortPrefixDr2_randomSaltAndIv_roundTripSucceeds() {
        val original = "رسالة سرية مشفرة محلياً 100% — Secret AES-256-GCM test!"
        val pass1 = "Strong#Key2026".toCharArray()
        val pass2 = "Strong#Key2026".toCharArray()

        val encrypted1 = LocalCryptoEngine.encrypt(
            plainText = original,
            passphraseChars = pass1,
            armorMode = CipherArmorMode.STANDARD,
            expiryOption = ExpiryOption.ONE_HOUR
        ) as CryptoResult.Success

        val encrypted2 = LocalCryptoEngine.encrypt(
            plainText = original,
            passphraseChars = pass2,
            armorMode = CipherArmorMode.STANDARD,
            expiryOption = ExpiryOption.ONE_HOUR
        ) as CryptoResult.Success

        // التحقق من تصفير مصفوفة كلمة المرور في الذاكرة
        assertTrue(pass1.all { it == '\u0000' })
        // التحقق من البادئة القصيرة المميزة DR2:
        assertTrue(encrypted1.output.startsWith("DR2:"))
        assertTrue(LocalCryptoEngine.isEncryptedPayload(encrypted1.output))
        assertFalse(encrypted1.output.contains("رسالة سرية"))
        // التحقق من عشوائية Salt و IV لكل رسالة
        assertNotEquals(encrypted1.output, encrypted2.output)

        // التحقق من التعرف التلقائي على البادئة حتى لو كان النص محاطاً بنص عادي
        val embedded = "مرحباً ${encrypted1.output} شكراً"
        assertTrue(LocalCryptoEngine.isEncryptedPayload(embedded))
        val decrypted = LocalCryptoEngine.decrypt(embedded, "Strong#Key2026".toCharArray())
        assertTrue(decrypted is CryptoResult.Success)
        assertEquals(original, (decrypted as CryptoResult.Success).output)
    }

    @Test
    fun encryptAndDecrypt_stealthZeroWidth_roundTripSucceeds() {
        val original = "معلومات حساسة مخفية داخل عبارة طبيعية"
        val encrypted = LocalCryptoEngine.encrypt(
            plainText = original,
            passphraseChars = "MyStealthPass99".toCharArray(),
            armorMode = CipherArmorMode.STEALTH,
            stealthCoverText = "السلام عليكم"
        ) as CryptoResult.Success

        assertTrue(encrypted.output.startsWith("السلام عليكم"))
        assertTrue(LocalCryptoEngine.isEncryptedPayload(encrypted.output))

        val decrypted = LocalCryptoEngine.decrypt(encrypted.output, "MyStealthPass99".toCharArray())
        assertTrue(decrypted is CryptoResult.Success)
        assertEquals(original, (decrypted as CryptoResult.Success).output)
        assertEquals(CipherArmorMode.STEALTH, decrypted.detectedMode)
    }

    @Test
    fun decrypt_withWrongKey_failsAuthentication() {
        val encrypted = LocalCryptoEngine.encrypt(
            plainText = "بيانات سرية",
            passphraseChars = "CorrectKey123".toCharArray()
        ) as CryptoResult.Success

        val wrong = LocalCryptoEngine.decrypt(encrypted.output, "WrongKey123".toCharArray())
        assertTrue(wrong is CryptoResult.Failure)
    }

    @Test
    fun arabicKeyboardLayout_containsAll28LettersAndLongPressHamzasAndTashkeel() {
        val rows = KeyboardLayouts.getRows(
            language = KeyboardLanguage.ARABIC,
            layer = KeyboardLayer.LETTERS,
            shifted = false,
            showNumberRow = false
        )
        val keys = rows.flatten()
        val labels = keys.map { it.output }.toSet()
        val all28 = listOf(
            "ا", "ب", "ت", "ث", "ج", "ح", "خ", "د", "ذ", "ر", "ز", "س", "ش", "ص",
            "ض", "ط", "ظ", "ع", "غ", "ف", "ق", "ك", "ل", "م", "ن", "ه", "و", "ي"
        )
        all28.forEach { letter ->
            assertTrue("Missing Arabic letter: $letter", labels.contains(letter))
        }

        val allVariants = keys.flatMap { it.popupVariants }.toSet()
        listOf("أ", "إ", "آ", "ء", "ؤ", "ئ", "َ", "ً", "ُ", "ٌ", "ِ", "ٍ", "ّ", "ْ").forEach { v ->
            assertTrue("Missing Arabic variant or direct key: $v", allVariants.contains(v) || labels.contains(v))
        }
    }

    @Test
    fun specializedInputModes_numpadEmailUrlAndImeActions_renderProperKeys() {
        val numpadKeys = KeyboardLayouts.getRows(
            language = KeyboardLanguage.ARABIC,
            layer = KeyboardLayer.NUMPAD,
            shifted = false,
            showNumberRow = false,
            inputFieldMode = com.example.keyboard.InputFieldMode.NUMBER,
            imeAction = com.example.keyboard.ImeActionType.DONE
        ).flatten().map { it.label }.toSet()
        assertTrue(numpadKeys.containsAll(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "تم")))

        val emailKeys = KeyboardLayouts.getRows(
            language = KeyboardLanguage.ENGLISH,
            layer = KeyboardLayer.LETTERS,
            shifted = false,
            showNumberRow = false,
            inputFieldMode = com.example.keyboard.InputFieldMode.EMAIL,
            imeAction = com.example.keyboard.ImeActionType.NEXT
        ).flatten().map { it.label }.toSet()
        assertTrue(emailKeys.contains("@"))
        assertTrue(emailKeys.contains(".com"))
        assertTrue(emailKeys.contains("التالي"))

        val urlKeys = KeyboardLayouts.getRows(
            language = KeyboardLanguage.ENGLISH,
            layer = KeyboardLayer.LETTERS,
            shifted = false,
            showNumberRow = false,
            inputFieldMode = com.example.keyboard.InputFieldMode.URI,
            imeAction = com.example.keyboard.ImeActionType.SEARCH
        ).flatten().map { it.label }.toSet()
        assertTrue(urlKeys.contains("/"))
        assertTrue(urlKeys.contains(".com"))
        assertTrue(urlKeys.contains("بحث"))
    }
}
