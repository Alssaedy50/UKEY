package com.example.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardStabilityAndClipboardTest {

    @Test
    fun buildQuickPreview_handlesHugeHalfMillionCharTextInstantlyWithoutTruncationCrash() {
        val huge = "   مرحبا\n\n\tبالعالم   في   تطبيق   نون   " + "أ".repeat(500_000)
        val startNs = System.nanoTime()
        val preview = KeyboardStabilityHelper.buildQuickPreview(huge, maxChars = 24)
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L

        assertTrue("Preview must end with ellipsis for long text", preview.endsWith("…"))
        assertTrue("Preview length must stay compact", preview.length <= 25)
        assertFalse("Preview must not contain raw newlines", preview.contains('\n'))
        assertTrue("Preview computation must be instant (<100ms), was ${elapsedMs}ms", elapsedMs < 100L)
    }

    @Test
    fun splitIntoPasteChunks_preservesVerbatimContentAndNeverSplitsSurrogatePairs() {
        // نص طويل جداً يحتوي على عربية وإنجليزية وإيموجي مركبة (UTF-16 surrogate pairs)
        val block = "نص طويل جداً للتجربة 🚀🔥✨ Hello World! "
        val hugeText = block.repeat(7_000) // ~280,000 chars
        val chunks = KeyboardStabilityHelper.splitIntoPasteChunks(hugeText, chunkSize = 4096)

        assertTrue("Huge text must be split into multiple chunks", chunks.size > 50)
        // التحقق من عدم كسر أي زوج surrogate عند حدود الدفعات
        chunks.forEachIndexed { idx, chunk ->
            assertTrue("Chunk $idx must not be empty", chunk.isNotEmpty())
            assertFalse(
                "Chunk $idx must not end with dangling high surrogate",
                Character.isHighSurrogate(chunk.last())
            )
            assertFalse(
                "Chunk $idx must not start with dangling low surrogate",
                Character.isLowSurrogate(chunk.first())
            )
        }
        // التحقق من تطابق النص المعاد تجميعه 100% حرفاً بحرف
        assertEquals(hugeText, chunks.joinToString(""))
    }

    @Test
    fun shouldFetchSelectedTextForTranslation_blocksSelectAllAndHugeSelections() {
        assertFalse(KeyboardStabilityHelper.shouldFetchSelectedTextForTranslation(0, 0))
        assertFalse(KeyboardStabilityHelper.shouldFetchSelectedTextForTranslation(-1, 5))
        assertTrue(KeyboardStabilityHelper.shouldFetchSelectedTextForTranslation(10, 22))
        assertTrue(KeyboardStabilityHelper.shouldFetchSelectedTextForTranslation(22, 10))
        assertTrue(KeyboardStabilityHelper.shouldFetchSelectedTextForTranslation(0, 60))
        assertFalse(KeyboardStabilityHelper.shouldFetchSelectedTextForTranslation(0, 61))
        assertFalse(KeyboardStabilityHelper.shouldFetchSelectedTextForTranslation(0, 250_000))
    }

    @Test
    fun resolveSafeBottomNavInsetPx_neverDoubleCountsAndUsesFallbackOnlyWhenReportedZero() {
        // عندما يبلغ النظام بارتفاع شريط التنقل نستخدمه مباشرة دون مضاعفة
        assertEquals(
            132,
            KeyboardStabilityHelper.resolveSafeBottomNavInsetPx(
                windowNavBottomPx = 132,
                mandatoryGestureBottomPx = 72,
                fallbackNavBarHeightPx = 132,
                hasVisibleNavBar = true
            )
        )
        // عندما يعيد النظام 0 رغم ظهور شريط الأزرار (مثل بعض واجهات MIUI/HyperOS) نستخدم البديل
        assertEquals(
            126,
            KeyboardStabilityHelper.resolveSafeBottomNavInsetPx(
                windowNavBottomPx = 0,
                mandatoryGestureBottomPx = 0,
                fallbackNavBarHeightPx = 126,
                hasVisibleNavBar = true
            )
        )
        // عند إخفاء شريط التنقل تماماً لا نضيف هامشاً زائداً
        assertEquals(
            0,
            KeyboardStabilityHelper.resolveSafeBottomNavInsetPx(
                windowNavBottomPx = 0,
                mandatoryGestureBottomPx = 0,
                fallbackNavBarHeightPx = 126,
                hasVisibleNavBar = false
            )
        )
    }

    @Test
    fun computeClampedRowHeights_preventsBottomRowClippingEvenWithTallKeysAndInlinePanel() {
        val density = 3.0f
        val screenHeightPx = 2200
        val navBottomPx = 132
        val budget = KeyboardStabilityHelper.computeSafeKeyboardHeightBudgetPx(
            screenHeightPx = screenHeightPx,
            isLandscape = false,
            navBottomPx = navBottomPx
        )
        val clamped = KeyboardStabilityHelper.computeClampedRowHeights(
            baseKeyHeightDp = 58, // أقصى ارتفاع مخصص
            showNumberRow = true,
            isNumpad = false,
            hasInlinePanelAboveKeys = true,
            toolbarHeightPx = 132,
            screenHeightPx = screenHeightPx,
            density = density,
            isLandscape = false,
            navBottomPx = navBottomPx
        )
        val totalKeysPx = clamped.numRowHeightPx + clamped.keyHeightPx * 3 + clamped.bottomRowHeightPx
        val totalHeightPx = 132 + clamped.maxInlinePanelHeightPx + totalKeysPx
        assertTrue(
            "Total keyboard height ($totalHeightPx) must stay within safe budget ($budget)",
            totalHeightPx <= budget + 40
        )
        assertTrue("Scale factor should clamp tall config", clamped.scaleFactor < 1.0f)
    }

    @Test
    fun formatCharCountBadge_formatsReadableArabicCounts() {
        assertEquals("500 حرف", KeyboardStabilityHelper.formatCharCountBadge(500))
        assertTrue(KeyboardStabilityHelper.formatCharCountBadge(85_400).contains("حرف"))
        assertEquals("1.5M حرف", KeyboardStabilityHelper.formatCharCountBadge(1_500_000))
    }

    @Test
    fun buildFastClipSignature_distinguishesMiddleDifferenceInHugeTexts() {
        val prefix = "أ".repeat(120)
        val suffix = "ب".repeat(120)
        val t1 = prefix + "1".repeat(1000) + suffix
        val t2 = prefix + "2".repeat(1000) + suffix
        assertFalse(
            "Texts with same length/prefix/suffix but different middle must have distinct signatures",
            KeyboardStabilityHelper.buildFastClipSignature(t1) == KeyboardStabilityHelper.buildFastClipSignature(t2)
        )
    }

    @Test
    fun canOpenInInlineEditor_blocksOversizedTextsToPreventStaticLayoutFreeze() {
        assertTrue(KeyboardStabilityHelper.canOpenInInlineEditor(500))
        assertTrue(KeyboardStabilityHelper.canOpenInInlineEditor(12_000))
        assertFalse(KeyboardStabilityHelper.canOpenInInlineEditor(12_001))
        assertFalse(KeyboardStabilityHelper.canOpenInInlineEditor(250_000))
    }
}
