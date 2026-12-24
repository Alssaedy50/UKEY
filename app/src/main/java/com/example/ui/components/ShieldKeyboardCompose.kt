package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.KeyboardReturn
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.example.keyboard.SculptedCube3DDrawable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import com.example.data.KeyboardSettings
import com.example.keyboard.ArabicLayoutPreset
import com.example.keyboard.ImeActionType
import com.example.keyboard.InputFieldMode
import com.example.keyboard.KeyAction
import com.example.keyboard.KeyShapeStyle
import com.example.keyboard.KeySpec
import com.example.keyboard.KeyboardLanguage
import com.example.keyboard.KeyboardLayer
import com.example.keyboard.KeyboardLayouts
import com.example.keyboard.KeyboardThemeSpec
import com.example.ui.theme.CairoFontFamily
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * لوحة مفاتيح تفاعلية حية مطابقة للوحة النظام الرسمية:
 * - شريط علوي مختصر: الحافظة، كلمات المرور، تشفير/فك تشفير AES-256، والمظهر.
 * - تدعم جميع أوضاع الإدخال (نص، أرقام، بريد، روابط، كلمة مرور) والحذف المستمر والهمزات والتشكيل بالضغط المطول.
 */
@Composable
fun InteractiveShieldKeyboard(
    theme: KeyboardThemeSpec,
    settings: KeyboardSettings,
    language: KeyboardLanguage,
    inputFieldMode: InputFieldMode,
    imeAction: ImeActionType = ImeActionType.ENTER,
    inlineDecryptPreview: String?,
    inlineDecryptSecondsLeft: Int,
    onLanguageChange: (KeyboardLanguage) -> Unit,
    onCommitText: (String) -> Unit,
    onBackspace: () -> Unit,
    onOpenClipboard: () -> Unit,
    onOpenPasswordVault: () -> Unit,
    onQuickEncryptOrDecrypt: () -> Unit,
    onWipeInlineDecrypt: () -> Unit,
    onOpenThemes: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var layer by remember(inputFieldMode) {
        mutableStateOf(
            if (inputFieldMode == InputFieldMode.NUMBER || inputFieldMode == InputFieldMode.PHONE) {
                KeyboardLayer.NUMPAD
            } else {
                KeyboardLayer.LETTERS
            }
        )
    }
    var isShifted by remember { mutableStateOf(false) }
    var numpadArabicDigits by remember { mutableStateOf(false) }

    val isPasswordField = inputFieldMode == InputFieldMode.PASSWORD

    val rows = remember(
        language, layer, isShifted, settings.showNumberRow, settings.arabicLayoutId,
        settings.cornerHintMode, settings.showArabicDiacriticsKey, inputFieldMode, imeAction, numpadArabicDigits
    ) {
        KeyboardLayouts.getRows(
            language = language,
            layer = layer,
            shifted = isShifted,
            showNumberRow = settings.showNumberRow,
            inputFieldMode = inputFieldMode,
            imeAction = imeAction,
            arabicLayoutPreset = ArabicLayoutPreset.fromId(settings.arabicLayoutId),
            cornerHintMode = settings.cornerHintMode,
            showArabicDiacriticsKey = settings.showArabicDiacriticsKey,
            numpadArabicDigits = numpadArabicDigits
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_keyboard_surface"),
        color = theme.boardBg,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
        border = BorderStroke(0.5.dp, theme.keyBorderColor),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy((settings.keyVerticalGapDp.coerceIn(0, 6) * 2).dp)
        ) {
            // الشريط العلوي المختصر (الحافظة • كلمات المرور • تشفير • المظهر)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(theme.toolbarBg)
                        .border(1.dp, theme.keyBorderColor, RoundedCornerShape(12.dp))
                        .padding(horizontal = 5.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    var showSecurityMenu by remember { mutableStateOf(false) }
                    KeyboardToolbarPill(
                        label = "الحافظة",
                        icon = Icons.Rounded.ContentPaste,
                        theme = theme,
                        isAccent = false,
                        testTag = "kb_toolbar_clipboard",
                        onClick = onOpenClipboard
                    )
                    KeyboardToolbarPill(
                        label = "المظهر",
                        icon = Icons.Rounded.Palette,
                        theme = theme,
                        isAccent = false,
                        testTag = "kb_toolbar_theme",
                        onClick = onOpenThemes
                    )
                    Spacer(Modifier.weight(1f))
                    Box {
                        KeyboardToolbarPill(
                            label = if (inlineDecryptSecondsLeft > 0) "فك (${inlineDecryptSecondsLeft}ث)" else "الأمان ▾",
                            icon = Icons.Rounded.EnhancedEncryption,
                            theme = theme,
                            isAccent = true,
                            testTag = "kb_toolbar_security_menu",
                            onClick = { showSecurityMenu = true }
                        )
                        DropdownMenu(
                            expanded = showSecurityMenu,
                            onDismissRequest = { showSecurityMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("خزنة كلمات المرور", fontFamily = CairoFontFamily) },
                                leadingIcon = { Icon(Icons.Rounded.VpnKey, contentDescription = null) },
                                onClick = {
                                    showSecurityMenu = false
                                    onOpenPasswordVault()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("التشفير السريع", fontFamily = CairoFontFamily) },
                                leadingIcon = { Icon(Icons.Rounded.EnhancedEncryption, contentDescription = null) },
                                onClick = {
                                    showSecurityMenu = false
                                    onQuickEncryptOrDecrypt()
                                }
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = inlineDecryptPreview != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("kb_decrypt_preview_card"),
                        color = theme.popupBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, theme.accentColor)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "معاينة مؤقتة (تختفي خلال ${inlineDecryptSecondsLeft} ثانية)",
                                    color = theme.popupTextColor,
                                    fontFamily = CairoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.5.sp
                                )
                                Text(
                                    text = inlineDecryptPreview.orEmpty(),
                                    color = theme.keyTextColor,
                                    fontFamily = CairoFontFamily,
                                    fontSize = 13.5.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                onClick = onWipeInlineDecrypt,
                                modifier = Modifier.testTag("kb_decrypt_instant_wipe_btn"),
                                color = theme.accentColor,
                                contentColor = theme.onAccentColor,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "مسح فوري",
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "مسح فوري",
                                        fontFamily = CairoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // صفوف المفاتيح
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                val baseH = if (settings.customKeyHeightDp in 34..58) settings.customKeyHeightDp else settings.keyHeightPreset.keyHeightDp
                val baseHeight = baseH.dp
                val numRowHeight = (baseH * 0.76f).toInt().dp
                val bottomRowHeight = (baseH * 0.84f).toInt().coerceAtLeast(36).dp

                rows.forEachIndexed { rowIdx, row ->
                    val isNumberRow = rowIdx == 0 && (
                        (settings.showNumberRow && layer == KeyboardLayer.LETTERS) ||
                        layer == KeyboardLayer.SYMBOLS_1 ||
                        layer == KeyboardLayer.SYMBOLS_2
                    )
                    val isBottomRow = layer != KeyboardLayer.NUMPAD && rowIdx == rows.lastIndex
                    val isEnglishHomeRow = layer == KeyboardLayer.LETTERS &&
                        language == KeyboardLanguage.ENGLISH &&
                        row.size == 9 &&
                        row.firstOrNull()?.action == KeyAction.CHAR
                    val rowHeight = when {
                        isNumberRow -> numRowHeight
                        isBottomRow -> bottomRowHeight
                        else -> baseHeight
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowHeight),
                        horizontalArrangement = Arrangement.spacedBy((settings.keyHorizontalGapDp.coerceIn(0, 6) * 2).dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isEnglishHomeRow) {
                            Spacer(Modifier.weight(0.32f))
                        }
                        row.forEach { key ->
                            InteractiveKeyCap(
                                key = key,
                                theme = theme,
                                keyShapeStyle = KeyShapeStyle.fromId(settings.keyShapeId),
                                customCornerRadiusDp = settings.keyCornerRadiusDp,
                                borderWidthDp = settings.keyBorderWidthDp,
                                letterFontSizeSp = settings.keyFontSizeSp,
                                isNumberRow = isNumberRow,
                                showPreviewPopup = !isPasswordField && settings.keyPopupPreview,
                                allowVariantPopup = !isPasswordField,
                                modifier = Modifier.weight(key.weight),
                                onTap = {
                                    if (settings.hapticFeedback) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    when (key.action) {
                                        KeyAction.CHAR, KeyAction.SPACE, KeyAction.ENTER -> {
                                            onCommitText(key.output)
                                            if (isShifted && language == KeyboardLanguage.ENGLISH) {
                                                isShifted = false
                                            }
                                        }

                                        KeyAction.BACKSPACE -> onBackspace()
                                        KeyAction.SHIFT -> isShifted = !isShifted
                                        KeyAction.SWITCH_LANG, KeyAction.EMOJI_TOGGLE -> {
                                            onLanguageChange(language.toggle())
                                            layer = KeyboardLayer.LETTERS
                                            isShifted = false
                                        }

                                        KeyAction.SYMBOLS_TOGGLE -> {
                                            layer = if (layer == KeyboardLayer.LETTERS) {
                                                KeyboardLayer.SYMBOLS_1
                                            } else {
                                                KeyboardLayer.LETTERS
                                            }
                                            isShifted = false
                                        }

                                        KeyAction.SYMBOLS_MORE -> {
                                            layer = if (layer == KeyboardLayer.SYMBOLS_1) {
                                                KeyboardLayer.SYMBOLS_2
                                            } else {
                                                KeyboardLayer.SYMBOLS_1
                                            }
                                        }

                                        KeyAction.NUMPAD_TOGGLE -> {
                                            layer = if (layer == KeyboardLayer.NUMPAD) {
                                                KeyboardLayer.LETTERS
                                            } else {
                                                KeyboardLayer.NUMPAD
                                            }
                                            isShifted = false
                                        }

                                        KeyAction.NUMPAD_DIGITS_TOGGLE -> {
                                            numpadArabicDigits = !numpadArabicDigits
                                        }
                                    }
                                },
                                onRepeatBackspace = { onBackspace() },
                                onSelectVariant = { variant ->
                                    if (settings.hapticFeedback) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    onCommitText(variant)
                                }
                            )
                        }
                        if (isEnglishHomeRow) {
                            Spacer(Modifier.weight(0.32f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyboardToolbarPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    theme: KeyboardThemeSpec,
    isAccent: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.testTag(testTag),
        color = if (isAccent) theme.accentColor else theme.keyBg,
        contentColor = if (isAccent) theme.onAccentColor else theme.keyTextColor,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (isAccent) theme.accentColor else theme.keyBorderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                fontFamily = CairoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InteractiveKeyCap(
    key: KeySpec,
    theme: KeyboardThemeSpec,
    keyShapeStyle: KeyShapeStyle = KeyShapeStyle.CLASSIC,
    customCornerRadiusDp: Int = -1,
    borderWidthDp: Int = 1,
    letterFontSizeSp: Int = 19,
    isNumberRow: Boolean,
    showPreviewPopup: Boolean,
    allowVariantPopup: Boolean,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
    onRepeatBackspace: () -> Unit,
    onSelectVariant: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var isPressed by remember { mutableStateOf(false) }
    var showVariants by remember { mutableStateOf(false) }

    val bgColor = when {
        isPressed -> theme.keyPressedBg
        key.isAccent -> theme.accentColor
        key.isActionStyle -> theme.actionKeyBg
        else -> theme.keyBg
    }
    val fgColor = when {
        isPressed || key.isAccent -> theme.onAccentColor
        else -> theme.keyTextColor
    }

    val defaultRadius = when (keyShapeStyle) {
        KeyShapeStyle.SCULPTED_CUBE_3D -> 8.dp
        KeyShapeStyle.CLASSIC -> 7.dp
        KeyShapeStyle.SHARP_SQUARE -> 2.dp
        KeyShapeStyle.ROUNDED -> 14.dp
        KeyShapeStyle.SOFT_PILL -> 22.dp
        KeyShapeStyle.TACTILE_3D -> 8.dp
        KeyShapeStyle.GLASS -> 12.dp
        KeyShapeStyle.NEON_OUTLINE -> 10.dp
        KeyShapeStyle.BORDERLESS -> 10.dp
        KeyShapeStyle.CIRCLE -> 24.dp
        KeyShapeStyle.HEXAGON -> 6.dp
        KeyShapeStyle.CHAMFERED -> 4.dp
    }
    val cornerRadius = if (customCornerRadiusDp >= 0) customCornerRadiusDp.coerceIn(0, 22).dp else defaultRadius
    val effectiveBg = when {
        keyShapeStyle == KeyShapeStyle.BORDERLESS && !isPressed && !key.isAccent -> androidx.compose.ui.graphics.Color.Transparent
        keyShapeStyle == KeyShapeStyle.GLASS && !isPressed && !key.isAccent -> bgColor.copy(alpha = if (theme.isDark) 0.55f else 0.72f)
        keyShapeStyle == KeyShapeStyle.NEON_OUTLINE && !isPressed && !key.isAccent -> theme.accentColor.copy(alpha = 0.16f)
        else -> bgColor
    }
    val effectiveBorder = when {
        keyShapeStyle == KeyShapeStyle.BORDERLESS && !isPressed && !key.isAccent -> androidx.compose.ui.graphics.Color.Transparent
        keyShapeStyle == KeyShapeStyle.GLASS -> if (isPressed) theme.accentColor else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.45f)
        keyShapeStyle == KeyShapeStyle.NEON_OUTLINE -> theme.accentColor.copy(alpha = 0.75f)
        keyShapeStyle == KeyShapeStyle.SCULPTED_CUBE_3D && theme.id == "cube_carbon_emerald" -> theme.accentColor.copy(alpha = 0.85f)
        keyShapeStyle == KeyShapeStyle.SCULPTED_CUBE_3D && theme.id == "cube_frosted_crystal" -> androidx.compose.ui.graphics.Color.White.copy(alpha = 0.65f)
        else -> theme.keyBorderColor
    }
    val effectiveBorderWidth = when {
        keyShapeStyle == KeyShapeStyle.GLASS || keyShapeStyle == KeyShapeStyle.NEON_OUTLINE -> borderWidthDp.coerceAtLeast(1).dp
        borderWidthDp <= 0 -> 0.dp
        else -> borderWidthDp.dp
    }

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "key_scale"
    )
    val pressOffsetY by animateDpAsState(
        targetValue = if (isPressed) 2.5.dp else 0.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "key_offset"
    )
    val cubeElevation = if (keyShapeStyle == KeyShapeStyle.SCULPTED_CUBE_3D || keyShapeStyle == KeyShapeStyle.TACTILE_3D) {
        if (isPressed) 1.dp else 4.dp
    } else 0.dp
    val topGrad = Brush.verticalGradient(
        colors = if (keyShapeStyle == KeyShapeStyle.SCULPTED_CUBE_3D) {
            listOf(effectiveBg.copy(alpha = 1f), effectiveBg.copy(alpha = 0.84f))
        } else {
            listOf(effectiveBg, effectiveBg)
        }
    )

    val isSculpted3D = keyShapeStyle == KeyShapeStyle.SCULPTED_CUBE_3D
    val baseModifier = if (isSculpted3D) {
        modifier
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                translationY = pressOffsetY.toPx()
            }
            .drawBehind {
                val drawable = SculptedCube3DDrawable(
                    fillArgb = bgColor.toArgb(),
                    accentArgb = theme.accentColor.toArgb(),
                    isPressed = isPressed,
                    isAccent = key.isAccent,
                    isDark = theme.isDark,
                    themeId = theme.id,
                    cornerRadiusPx = cornerRadius.toPx(),
                    density = density,
                    customBorderPx = effectiveBorderWidth.toPx()
                )
                drawable.setBounds(0, 0, size.width.toInt(), size.height.toInt())
                drawable.draw(drawContext.canvas.nativeCanvas)
            }
    } else {
        modifier
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                translationY = pressOffsetY.toPx()
            }
            .shadow(cubeElevation, RoundedCornerShape(cornerRadius), clip = false)
            .clip(RoundedCornerShape(cornerRadius))
            .background(topGrad)
            .border(effectiveBorderWidth, effectiveBorder, RoundedCornerShape(cornerRadius))
    }

    Box(
        modifier = baseModifier
            .pointerInput(key, allowVariantPopup) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        var repeatJob: Job? = null
                        if (key.action == KeyAction.BACKSPACE) {
                            repeatJob = scope.launch {
                                delay(320L)
                                while (isActive) {
                                    onRepeatBackspace()
                                    delay(55L)
                                }
                            }
                        }
                        tryAwaitRelease()
                        repeatJob?.cancel()
                        isPressed = false
                    },
                    onTap = { onTap() },
                    onLongPress = {
                        if (allowVariantPopup && key.showCornerHint && key.popupVariants.isNotEmpty()) {
                            showVariants = true
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        when (key.action) {
            KeyAction.EMOJI_TOGGLE -> Icon(
                imageVector = Icons.Rounded.EmojiEmotions,
                contentDescription = "إيموجي",
                tint = fgColor,
                modifier = Modifier.size(18.dp)
            )

            KeyAction.BACKSPACE -> Icon(
                imageVector = Icons.Rounded.Backspace,
                contentDescription = "حذف",
                tint = fgColor,
                modifier = Modifier.size(18.dp)
            )

            KeyAction.ENTER -> {
                if (key.label == "⏎") {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardReturn,
                        contentDescription = "إدخال",
                        tint = fgColor,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Text(
                        text = key.label,
                        color = fgColor,
                        fontFamily = CairoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        maxLines = 1
                    )
                }
            }

            KeyAction.SWITCH_LANG -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Language,
                    contentDescription = "تبديل اللغة",
                    tint = fgColor,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = key.label,
                    color = fgColor,
                    fontFamily = CairoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            }

            else -> Text(
                text = key.label,
                color = fgColor,
                fontFamily = CairoFontFamily,
                fontWeight = if (key.action == KeyAction.SPACE) FontWeight.Medium else FontWeight.SemiBold,
                fontSize = when {
                    key.action == KeyAction.SPACE -> 11.sp
                    key.label.length > 2 -> 11.sp
                    isNumberRow -> 13.sp
                    else -> (letterFontSizeSp - 3).coerceIn(12, 21).sp
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (allowVariantPopup && key.popupVariants.isNotEmpty()) {
            Text(
                text = key.popupVariants.first(),
                color = theme.secondaryTextColor,
                fontSize = 8.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 2.dp, top = 1.dp)
            )
        }

        if (showPreviewPopup && isPressed && key.action == KeyAction.CHAR && !showVariants) {
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, -135)
            ) {
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut()
                ) {
                    Surface(
                        color = theme.popupBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.2.dp, theme.accentColor),
                        shadowElevation = 8.dp
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = key.label,
                                color = theme.popupTextColor,
                                fontFamily = CairoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp
                            )
                        }
                    }
                }
            }
        }

        if (allowVariantPopup && showVariants && key.popupVariants.isNotEmpty()) {
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, -140),
                onDismissRequest = { showVariants = false }
            ) {
                Surface(
                    color = theme.popupBg,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.2.dp, theme.accentColor),
                    shadowElevation = 10.dp
                ) {
                    Row(
                        modifier = Modifier.padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        key.popupVariants.forEach { variant ->
                            Surface(
                                onClick = {
                                    onSelectVariant(variant)
                                    showVariants = false
                                },
                                color = theme.keyBg,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, theme.keyBorderColor)
                            ) {
                                Box(
                                    modifier = Modifier.size(38.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = variant,
                                        color = theme.popupTextColor,
                                        fontFamily = CairoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
