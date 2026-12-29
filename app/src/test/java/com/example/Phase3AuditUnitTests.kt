package com.example

import com.example.data.NoonThemePackCodec
import com.example.updater.GitHubUpdateManager
import com.example.keyboard.KeyShapeStyle
import com.example.keyboard.KeyStyleRenderer
import android.media.AudioManager
import com.example.ime.InputModeAndCursorHelper
import com.example.ime.KeyboardAudioController
import com.example.keyboard.KeyAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3AuditUnitTests {

    @Test
    fun versionComparison_preventsFalseUpdateAlerts() {
        assertEquals(0, GitHubUpdateManager.compareVersions("v1.0.101", "1.0.101"))
        assertEquals(0, GitHubUpdateManager.compareVersions("1.0.101", "v1.0.101"))
        assertTrue(GitHubUpdateManager.compareVersions("v1.0.102", "1.0.101") > 0)
        assertTrue(GitHubUpdateManager.compareVersions("v1.0.100", "1.0.99") > 0)
        assertTrue(GitHubUpdateManager.compareVersions("v1.0.99", "1.0.100") < 0)
        assertTrue(GitHubUpdateManager.compareVersions("v1.1.0", "1.0.101") > 0)
        assertTrue(GitHubUpdateManager.compareVersions("invalid-tag", "1.0.101") < 0)
        assertTrue(GitHubUpdateManager.compareVersions("", "1.0.101") < 0)
    }

    @Test
    fun zipEntryValidator_blocksZipSlipTraversal() {
        assertTrue(NoonThemePackCodec.isSafeZipEntryName("recipe.json"))
        assertTrue(NoonThemePackCodec.isSafeZipEntryName("images/bg.jpg"))
        assertFalse(NoonThemePackCodec.isSafeZipEntryName("../evil.txt"))
        assertFalse(NoonThemePackCodec.isSafeZipEntryName("a/../../etc/passwd"))
        assertFalse(NoonThemePackCodec.isSafeZipEntryName("/abs/path.json"))
        assertFalse(NoonThemePackCodec.isSafeZipEntryName("win\\path.json"))
        assertFalse(NoonThemePackCodec.isSafeZipEntryName(""))
    }

    @Test
    fun keyStyleRenderer_parityRules_areConsistent() {
        assertEquals(22, KeyStyleRenderer.resolveCornerRadiusDp(KeyShapeStyle.SOFT_PILL, -1))
        assertEquals(14, KeyStyleRenderer.resolveCornerRadiusDp(KeyShapeStyle.ROUNDED, -1))
        assertEquals(2, KeyStyleRenderer.resolveCornerRadiusDp(KeyShapeStyle.SHARP_SQUARE, -1))
        assertEquals(16, KeyStyleRenderer.resolveCornerRadiusDp(KeyShapeStyle.CLASSIC, 16))
        assertEquals(22, KeyStyleRenderer.resolveCornerRadiusDp(KeyShapeStyle.CLASSIC, 99))

        val (circleTop, circleEnd) = KeyStyleRenderer.resolveCornerHintMarginsDp(KeyShapeStyle.CIRCLE, -1)
        val (classicTop, classicEnd) = KeyStyleRenderer.resolveCornerHintMarginsDp(KeyShapeStyle.CLASSIC, -1)
        assertTrue(circleEnd > classicEnd)
        assertTrue(circleTop >= classicTop)
    }

    @Test
    fun audioController_playbackParams_respectSilentVolumeAndPitch() {
        val silent = KeyboardAudioController.computePlaybackParams(
            action = KeyAction.CHAR,
            hasDedicatedSpecialSample = false,
            volumePercent = 80,
            pitchProfile = "balanced",
            dtMs = 250L,
            isRepeat = false,
            masked = false,
            xRatio = 0.5f,
            ringerMode = AudioManager.RINGER_MODE_SILENT,
            respectSilentMode = true
        )
        assertFalse(silent.shouldPlay)

        val deep = KeyboardAudioController.computePlaybackParams(
            action = KeyAction.CHAR,
            hasDedicatedSpecialSample = false,
            volumePercent = 100,
            pitchProfile = "deep",
            dtMs = 300L,
            isRepeat = false,
            masked = false,
            xRatio = 0.5f,
            ringerMode = AudioManager.RINGER_MODE_NORMAL,
            respectSilentMode = true
        )
        val crisp = KeyboardAudioController.computePlaybackParams(
            action = KeyAction.CHAR,
            hasDedicatedSpecialSample = false,
            volumePercent = 100,
            pitchProfile = "crisp",
            dtMs = 300L,
            isRepeat = false,
            masked = false,
            xRatio = 0.5f,
            ringerMode = AudioManager.RINGER_MODE_NORMAL,
            respectSilentMode = true
        )
        assertTrue(deep.shouldPlay && crisp.shouldPlay)
        assertTrue(crisp.pitch > deep.pitch)

        val fastBurst = KeyboardAudioController.computePlaybackParams(
            action = KeyAction.CHAR,
            hasDedicatedSpecialSample = false,
            volumePercent = 100,
            pitchProfile = "balanced",
            dtMs = 45L,
            isRepeat = false,
            masked = false,
            xRatio = 0.5f,
            ringerMode = AudioManager.RINGER_MODE_NORMAL,
            respectSilentMode = true
        )
        assertTrue(fastBurst.leftVolume < deep.leftVolume)
    }

    @Test
    fun inputModeAndCursorHelper_coversAllThreeBugs() {
        // 1. Numeric hint detection
        assertTrue(InputModeAndCursorHelper.isNumericHintField("nm", null))
        assertTrue(InputModeAndCursorHelper.isNumericHintField(null, "أدخل رمز التحقق OTP"))
        assertTrue(InputModeAndCursorHelper.isNumericHintField(null, "رقم الهاتف"))
        assertFalse(InputModeAndCursorHelper.isNumericHintField(null, "اكتب رسالتك هنا"))

        // 2. Punctuation-safe suggestion prefix extraction
        val ctx1 = InputModeAndCursorHelper.extractSuggestionContext("السلام (عليك")
        assertEquals("عليك", ctx1.prefix)
        assertEquals("السلام", ctx1.prevWord)
        val ctx2 = InputModeAndCursorHelper.extractSuggestionContext("مرحبا، ")
        assertEquals("", ctx2.prefix)
        assertEquals("مرحبا", ctx2.prevWord)

        // 3. RTL and LTR cursor navigation
        val rtlRight = InputModeAndCursorHelper.computeTargetCursorIndex(
            currentSelStart = 5,
            visualSteps = 1,
            beforeCursor = "مرحبا",
            afterCursor = " بك",
            defaultRtl = true
        )
        assertEquals(4, rtlRight)

        val ltrRight = InputModeAndCursorHelper.computeTargetCursorIndex(
            currentSelStart = 5,
            visualSteps = 2,
            beforeCursor = "hello",
            afterCursor = " world",
            defaultRtl = false
        )
        assertEquals(7, ltrRight)

        val unknownPos = InputModeAndCursorHelper.computeTargetCursorIndex(
            currentSelStart = -1,
            visualSteps = 1,
            beforeCursor = "abc",
            afterCursor = "",
            defaultRtl = false
        )
        assertNull(unknownPos)
    }
}
