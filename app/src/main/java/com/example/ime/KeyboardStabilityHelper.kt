package com.example.ime

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * وحدة حماية واستقرار مركزية للكيبورد (UKEY v1.0.113):
 * 1) منع التهنيج عند النسخ/اللصق/التحديد للنصوص الطويلة جداً (بدون أي اقتطاع للنص المحفوظ أو الملصوق).
 * 2) تقطيع آمن للنصوص الضخمة دون كسر أزواج الـ Surrogate (الإيموجي والرموز المركبة).
 * 3) حساب هوامش شريط التنقل وسقف الارتفاع الذكي لمنع اختفاء الجزء السفلي من الكيبورد.
 */
object KeyboardStabilityHelper {

    const val DEFAULT_PASTE_CHUNK_SIZE = 4096
    const val MAX_TRANSLATION_SELECTION_CHARS = 60
    const val MAX_INLINE_EDITOR_CHARS = 12_000

    data class ClampedKeyboardHeights(
        val keyHeightPx: Int,
        val numRowHeightPx: Int,
        val bottomRowHeightPx: Int,
        val maxInlinePanelHeightPx: Int,
        val scaleFactor: Float
    )

    /**
     * بناء معاينة سريعة لشريط الأدوات بدون تشغيل Regex على كامل النص الطويل.
     * يقتطع نافذة صغيرة أولاً ثم ينظف المسافات عليها فقط.
     */
    fun buildQuickPreview(raw: String, maxChars: Int = 24): String {
        if (raw.isEmpty() || maxChars <= 0) return ""
        val windowLimit = (maxChars * 4 + 32).coerceAtLeast(80)
        val slice = if (raw.length > windowLimit) raw.substring(0, windowLimit) else raw
        val sb = StringBuilder(min(slice.length, maxChars + 2))
        var prevSpace = true
        for (i in 0 until slice.length) {
            val ch = slice[i]
            val isWs = ch.isWhitespace()
            if (isWs) {
                if (!prevSpace && sb.length < maxChars) {
                    sb.append(' ')
                    prevSpace = true
                }
            } else {
                if (sb.length < maxChars) {
                    sb.append(ch)
                    prevSpace = false
                } else {
                    return sb.toString().trimEnd() + "…"
                }
            }
        }
        val cleaned = sb.toString().trim()
        val hasMoreContent = raw.length > windowLimit
        return if (hasMoreContent && cleaned.isNotEmpty()) "$cleaned…" else cleaned
    }

    /**
     * تقسيم نص بأي طول إلى دفعات آمنة للـ Binder IPC دون كسر أزواج UTF-16 (مثل الإيموجي).
     */
    fun splitIntoPasteChunks(text: String, chunkSize: Int = DEFAULT_PASTE_CHUNK_SIZE): List<String> {
        if (text.isEmpty()) return emptyList()
        val safeChunk = chunkSize.coerceAtLeast(256)
        if (text.length <= safeChunk) return listOf(text)
        val result = ArrayList<String>((text.length / safeChunk) + 1)
        var offset = 0
        val total = text.length
        while (offset < total) {
            var end = min(offset + safeChunk, total)
            if (end < total && end > offset + 1 && Character.isHighSurrogate(text[end - 1])) {
                end -= 1
            }
            result.add(text.substring(offset, end))
            offset = end
        }
        return result
    }

    /**
     * يمنع استدعاء getSelectedText(0) عبر IPC عند التحديد الكلي (Select All) أو تحديد نص طويل.
     */
    fun shouldFetchSelectedTextForTranslation(
        selStart: Int,
        selEnd: Int,
        maxLen: Int = MAX_TRANSLATION_SELECTION_CHARS
    ): Boolean {
        if (selStart < 0 || selEnd < 0) return false
        val span = abs(selEnd - selStart)
        return span in 1..maxLen
    }

    /**
     * حساب هامش شريط التنقل السفلي بدقة دون مضاعفة الهامش.
     */
    fun resolveSafeBottomNavInsetPx(
        windowNavBottomPx: Int,
        mandatoryGestureBottomPx: Int,
        fallbackNavBarHeightPx: Int,
        hasVisibleNavBar: Boolean
    ): Int {
        val reported = max(windowNavBottomPx.coerceAtLeast(0), mandatoryGestureBottomPx.coerceAtLeast(0))
        if (reported > 0) return reported
        return if (hasVisibleNavBar) fallbackNavBarHeightPx.coerceAtLeast(0) else 0
    }

    /**
     * الميزانية الآمنة القصوى لارتفاع الكيبورد بالنسبة لارتفاع الشاشة الفعلي.
     */
    fun computeSafeKeyboardHeightBudgetPx(
        screenHeightPx: Int,
        isLandscape: Boolean,
        navBottomPx: Int
    ): Int {
        val safeScreen = screenHeightPx.coerceAtLeast(480)
        val ratio = if (isLandscape) 0.56f else 0.46f
        val rawBudget = (safeScreen * ratio).roundToInt() - (navBottomPx.coerceAtLeast(0) / 3)
        val minBudget = (safeScreen * 0.28f).roundToInt().coerceAtLeast(220)
        return rawBudget.coerceAtLeast(minBudget)
    }

    /**
     * ضبط ارتفاعات صفوف المفاتيح واللوحة الداخلية حتى لا يندفع الصف السفلي خارج الشاشة أبداً.
     */
    fun computeClampedRowHeights(
        baseKeyHeightDp: Int,
        showNumberRow: Boolean,
        isNumpad: Boolean,
        hasInlinePanelAboveKeys: Boolean,
        toolbarHeightPx: Int,
        screenHeightPx: Int,
        density: Float,
        isLandscape: Boolean,
        navBottomPx: Int
    ): ClampedKeyboardHeights {
        val d = density.coerceAtLeast(1f)
        fun dpPx(v: Int): Int = (v * d).roundToInt()

        val rawKeyPx = dpPx(baseKeyHeightDp + 4)
        val rawNumPx = dpPx((baseKeyHeightDp * 0.78f).toInt() + 3)
        val rawBottomPx = dpPx((baseKeyHeightDp * 0.86f).toInt().coerceAtLeast(37) + 3)

        val budgetPx = computeSafeKeyboardHeightBudgetPx(screenHeightPx, isLandscape, navBottomPx)
        val chromePx = toolbarHeightPx.coerceAtLeast(dpPx(42)) + dpPx(10)
        val inlineReservePx = if (hasInlinePanelAboveKeys) {
            (budgetPx * 0.34f).roundToInt().coerceIn(dpPx(96), dpPx(180))
        } else {
            0
        }
        val availableForKeysPx = (budgetPx - chromePx - inlineReservePx).coerceAtLeast(dpPx(148))

        val desiredKeysPx = if (isNumpad) {
            rawKeyPx * 4
        } else {
            val numContribution = if (showNumberRow) rawNumPx else 0
            numContribution + rawKeyPx * 3 + rawBottomPx
        }

        val scale = if (desiredKeysPx > availableForKeysPx && desiredKeysPx > 0) {
            (availableForKeysPx.toFloat() / desiredKeysPx.toFloat()).coerceIn(0.68f, 1f)
        } else {
            1f
        }

        val clampedKeyPx = (rawKeyPx * scale).roundToInt().coerceAtLeast(dpPx(30))
        val clampedNumPx = (rawNumPx * scale).roundToInt().coerceAtLeast(dpPx(24))
        val clampedBottomPx = (rawBottomPx * scale).roundToInt().coerceAtLeast(dpPx(30))
        val maxInlinePanelPx = if (hasInlinePanelAboveKeys) {
            inlineReservePx
        } else {
            (budgetPx - chromePx).coerceAtLeast(dpPx(180))
        }

        return ClampedKeyboardHeights(
            keyHeightPx = clampedKeyPx,
            numRowHeightPx = clampedNumPx,
            bottomRowHeightPx = clampedBottomPx,
            maxInlinePanelHeightPx = maxInlinePanelPx,
            scaleFactor = scale
        )
    }

    /**
     * تنسيق شارة طول النص للعرض داخل بطاقات الحافظة للنصوص الطويلة.
     */
    fun canOpenInInlineEditor(fullLength: Int): Boolean =
        fullLength in 1..MAX_INLINE_EDITOR_CHARS

    /**
     * بصمة سريعة للنص المنسوخ تفحص الطول والبداية والمنتصف والنهاية لتفادي التصادم في النصوص الطويلة.
     */
    fun buildFastClipSignature(text: String): String {
        val len = text.length
        if (len <= 192) return "$len:${text.hashCode()}"
        val headHash = text.substring(0, 64).hashCode()
        val midStart = (len / 2 - 32).coerceAtLeast(0)
        val midHash = text.substring(midStart, (midStart + 64).coerceAtMost(len)).hashCode()
        val tailHash = text.substring((len - 64).coerceAtLeast(0), len).hashCode()
        return "$len:$headHash:$midHash:$tailHash"
    }

    fun formatCharCountBadge(charCount: Int): String {
        if (charCount <= 0) return ""
        return when {
            charCount >= 1_000_000 -> String.format("%.1fM حرف", charCount / 1_000_000.0)
            charCount >= 10_000 -> String.format("%,d حرف", charCount)
            else -> "$charCount حرف"
        }
    }
}
