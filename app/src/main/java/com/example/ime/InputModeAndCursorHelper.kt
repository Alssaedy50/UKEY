package com.example.ime

/**
 * مساعد نقي ومختبر لثلاث وظائف أساسية في الكيبورد:
 * 1) اكتشاف حقول الأرقام النصية الصريحة (OTP / PIN / الهاتف / المبلغ)
 * 2) استخراج بادئة وسياق الكلمات للاقتراحات مع تنظيف علامات الترقيم الملتصقة
 * 3) حساب موضع المؤشر الدقيق (setSelection) مع دعم الاتجاه العربي RTL والإنجليزي LTR
 */
object InputModeAndCursorHelper {

    data class SuggestionContext(
        val prefix: String,
        val prevWord: String?,
        val prevWord2: String?
    )

    private val EDGE_PUNCTUATION = setOf(
        '(', ')', '[', ']', '{', '}', '"', '\'', '«', '»',
        '،', ',', '.', ':', ';', '؛', '؟', '?', '!', '-', '—', '–', '/', '\\', '*', '#', '@'
    )

    private val NUMERIC_PRIVATE_OPTION_TOKENS = setOf(
        "nm", "numeric", "number", "phone", "pin", "otp", "digits"
    )

    private val NUMERIC_HINT_PHRASES = listOf(
        "otp", "pin", "cvv", "cvc",
        "verification code", "security code", "phone number", "mobile number", "card number",
        "رقم الهاتف", "رقم الجوال", "رقم الموبايل", "رمز التحقق", "كود التحقق", "رمز التأكيد",
        "الرمز السري", "رقم البطاقة", "المبلغ"
    )

    fun isNumericHintField(privateImeOptions: String?, hintText: CharSequence?): Boolean {
        if (!privateImeOptions.isNullOrBlank()) {
            val tokens = privateImeOptions.lowercase()
                .split(',', ';', '=', ' ', '.')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (tokens.any { it in NUMERIC_PRIVATE_OPTION_TOKENS }) return true
        }
        val hint = hintText?.toString()?.trim()?.lowercase().orEmpty()
        if (hint.isNotEmpty() && hint.length <= 42) {
            if (NUMERIC_HINT_PHRASES.any { hint.contains(it) }) return true
        }
        return false
    }

    fun stripEdgePunctuation(token: String): String {
        var s = 0
        var e = token.length
        while (s < e && token[s] in EDGE_PUNCTUATION) s++
        while (e > s && token[e - 1] in EDGE_PUNCTUATION) e--
        return if (s < e) token.substring(s, e) else ""
    }

    fun extractSuggestionContext(beforeCursor: String): SuggestionContext {
        if (beforeCursor.isEmpty()) return SuggestionContext("", null, null)
        val lastChar = beforeCursor.last()
        val endsWithBoundary = lastChar.isWhitespace() || lastChar in setOf('.', '،', ',', '؟', '?', '!', '؛', ';', '\n')
        val rawTokens = beforeCursor.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val cleanWords = rawTokens.mapNotNull { stripEdgePunctuation(it).takeIf { w -> w.isNotEmpty() } }

        return if (endsWithBoundary) {
            val prev1 = cleanWords.lastOrNull()
            val prev2 = if (cleanWords.size >= 2) cleanWords[cleanWords.size - 2] else null
            SuggestionContext("", prev1, prev2)
        } else {
            // ننظف بداية الكلمة الجارية فقط حتى نحتفظ بحروفها الفعلية للاستبدال الدقيق
            val lastRaw = rawTokens.lastOrNull().orEmpty()
            var lead = 0
            while (lead < lastRaw.length && lastRaw[lead] in EDGE_PUNCTUATION) lead++
            val activePrefix = lastRaw.substring(lead)
            val prev1 = if (cleanWords.size >= 2) cleanWords[cleanWords.size - 2] else null
            val prev2 = if (cleanWords.size >= 3) cleanWords[cleanWords.size - 3] else null
            SuggestionContext(activePrefix, prev1, prev2)
        }
    }

    fun isRtlChar(c: Char): Boolean {
        val dir = Character.getDirectionality(c)
        return dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT ||
            dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC ||
            dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_EMBEDDING ||
            dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_OVERRIDE
    }

    fun isLtrChar(c: Char): Boolean {
        val dir = Character.getDirectionality(c)
        return dir == Character.DIRECTIONALITY_LEFT_TO_RIGHT
    }

    fun detectLocalRtl(beforeCursor: String, afterCursor: String, defaultRtl: Boolean): Boolean {
        for (i in beforeCursor.length - 1 downTo 0) {
            val c = beforeCursor[i]
            if (isRtlChar(c)) return true
            if (isLtrChar(c)) return false
        }
        for (i in afterCursor.indices) {
            val c = afterCursor[i]
            if (isRtlChar(c)) return true
            if (isLtrChar(c)) return false
        }
        return defaultRtl
    }

    /**
     * يحسب موضع المؤشر المستهدف بناءً على خطوات السحب البصرية (موجب = سحب لليمين، سالب = سحب لليسار).
     * يعيد null إذا لم يتوفر موضع مؤشر صالح من النظام (عندها نلجأ إلى DPAD الاحتياطي).
     */
    fun computeTargetCursorIndex(
        currentSelStart: Int,
        visualSteps: Int,
        beforeCursor: String,
        afterCursor: String,
        defaultRtl: Boolean
    ): Int? {
        if (currentSelStart < 0 || visualSteps == 0) return null
        val isRtl = detectLocalRtl(beforeCursor, afterCursor, defaultRtl)
        val logicalDelta = if (isRtl) -visualSteps else visualSteps
        val minIndex = (currentSelStart - beforeCursor.length).coerceAtLeast(0)
        val maxIndex = currentSelStart + afterCursor.length
        return (currentSelStart + logicalDelta).coerceIn(minIndex, maxIndex)
    }
}
