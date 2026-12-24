package com.example.keyboard

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import com.example.ime.KeyboardVisualHelpers

/**
 * مصدر الحقيقة الموحد لحساب ورسم مظهر المفاتيح والشريط العلوي
 * بين الكيبورد الفعلي (SecureKeyboardService) والمعاينة الحية (LiveStudioPreview)
 * لضمان تطابق بصري كامل في الأشكال والخامات والشفافية والتدرجات والهوامش.
 */
object KeyStyleRenderer {

    fun applyAlpha(argb: Int, alpha: Int): Int {
        val clamped = alpha.coerceIn(0, 255)
        return Color.argb(clamped, Color.red(argb), Color.green(argb), Color.blue(argb))
    }

    fun resolveCornerRadiusDp(shape: KeyShapeStyle, customCornerRadiusDp: Int): Int {
        if (customCornerRadiusDp >= 0) return customCornerRadiusDp.coerceIn(0, 22)
        return when (shape) {
            KeyShapeStyle.CLASSIC -> 7
            KeyShapeStyle.SHARP_SQUARE -> 2
            KeyShapeStyle.ROUNDED -> 14
            KeyShapeStyle.SOFT_PILL -> 22
            KeyShapeStyle.BORDERLESS -> 10
            KeyShapeStyle.GLASS -> 12
            KeyShapeStyle.NEON_OUTLINE -> 10
            KeyShapeStyle.SCULPTED_CUBE_3D -> 8
            KeyShapeStyle.TACTILE_3D -> 8
            KeyShapeStyle.CIRCLE,
            KeyShapeStyle.HEXAGON,
            KeyShapeStyle.CHAMFERED -> 12
        }
    }

    fun resolveEffectiveFillArgb(
        fillArgb: Int,
        isPressed: Boolean,
        isAccent: Boolean,
        opacityPercent: Int,
        hasCustomBg: Boolean,
        isIlluminated: Boolean,
        isDark: Boolean
    ): Int {
        val userAlpha = ((opacityPercent.coerceIn(0, 100) / 100f) * 255f).toInt().coerceIn(0, 255)
        return when {
            isPressed -> fillArgb
            opacityPercent < 100 -> applyAlpha(fillArgb, userAlpha)
            isAccent -> fillArgb
            hasCustomBg -> applyAlpha(fillArgb, if (isDark) 178 else 208)
            isIlluminated && isDark -> applyAlpha(fillArgb, 215)
            else -> fillArgb
        }
    }

    fun resolveGradientEndArgb(
        rawGradEndArgb: Int?,
        isPressed: Boolean,
        isAccent: Boolean,
        opacityPercent: Int,
        hasCustomBg: Boolean,
        isIlluminated: Boolean,
        isDark: Boolean,
        stealthPrivacyMode: Boolean
    ): Int? {
        if (rawGradEndArgb == null || isPressed || stealthPrivacyMode) return null
        return resolveEffectiveFillArgb(
            fillArgb = rawGradEndArgb,
            isPressed = false,
            isAccent = isAccent,
            opacityPercent = opacityPercent,
            hasCustomBg = hasCustomBg,
            isIlluminated = isIlluminated,
            isDark = isDark
        )
    }

    fun resolveToolbarBgArgb(
        toolbarBgArgb: Int,
        customToolbarBgArgb: Int?,
        isPlushBoard: Boolean,
        hasCustomBg: Boolean,
        stealthPrivacyMode: Boolean
    ): Int {
        if (!stealthPrivacyMode && customToolbarBgArgb != null) return customToolbarBgArgb
        if (!stealthPrivacyMode && isPlushBoard) return Color.TRANSPARENT
        if (!stealthPrivacyMode && hasCustomBg) return applyAlpha(toolbarBgArgb, 155)
        return toolbarBgArgb
    }

    fun resolveCornerHintMarginsDp(
        shape: KeyShapeStyle,
        customCornerRadiusDp: Int
    ): Pair<Int, Int> {
        val effectiveRad = resolveCornerRadiusDp(shape, customCornerRadiusDp)
        return when {
            shape == KeyShapeStyle.CIRCLE -> 4 to 7
            shape == KeyShapeStyle.HEXAGON -> 3 to 7
            shape == KeyShapeStyle.CHAMFERED -> 3 to 6
            shape == KeyShapeStyle.SOFT_PILL || effectiveRad >= 18 -> 3 to 7
            effectiveRad >= 12 -> 3 to 5
            else -> 2 to 4
        }
    }

    fun buildKeyDrawable(
        fillArgb: Int,
        isPressed: Boolean,
        isAccent: Boolean,
        shape: KeyShapeStyle,
        finish: KeyMaterialFinish,
        opacityPercent: Int,
        hasCustomBg: Boolean,
        isIlluminated: Boolean,
        stealthPrivacyMode: Boolean,
        activeTheme: KeyboardThemeSpec,
        customCornerRadiusDp: Int,
        keyBorderWidthDp: Int,
        rawGradientEndArgb: Int?,
        density: Float,
        radiusScale: Float = 1f,
        piecePhotoBitmap: Bitmap? = null,
        onSculptedCubeCreated: ((SculptedCube3DDrawable) -> Unit)? = null
    ): Drawable {
        val effFill = resolveEffectiveFillArgb(
            fillArgb = fillArgb,
            isPressed = isPressed,
            isAccent = isAccent,
            opacityPercent = opacityPercent,
            hasCustomBg = hasCustomBg,
            isIlluminated = isIlluminated,
            isDark = activeTheme.isDark
        )
        val gradEndArgb = resolveGradientEndArgb(
            rawGradEndArgb = rawGradientEndArgb,
            isPressed = isPressed,
            isAccent = isAccent,
            opacityPercent = opacityPercent,
            hasCustomBg = hasCustomBg,
            isIlluminated = isIlluminated,
            isDark = activeTheme.isDark,
            stealthPrivacyMode = stealthPrivacyMode
        )
        val strokeArgb = when {
            isPressed -> activeTheme.accentArgb
            isIlluminated -> applyAlpha(activeTheme.accentArgb, if (isAccent) 245 else 210)
            else -> activeTheme.keyBorderArgb
        }
        val borderDp = if (isIlluminated) keyBorderWidthDp.coerceIn(1, 3) else keyBorderWidthDp.coerceIn(0, 3)
        val borderPx = (borderDp * density).toInt()
        val resolvedRadDp = resolveCornerRadiusDp(shape, customCornerRadiusDp)
        val cornerRadiusPx = (resolvedRadDp * radiusScale) * density
        val userAlpha = ((opacityPercent.coerceIn(0, 100) / 100f) * 255f).toInt().coerceIn(0, 255)

        fun styledRect(fill: Int, stroke: Int, forceBorderPx: Int = borderPx): GradientDrawable {
            return GradientDrawable().apply {
                this.shape = GradientDrawable.RECTANGLE
                cornerRadius = cornerRadiusPx
                if (gradEndArgb != null && fill != Color.TRANSPARENT) {
                    orientation = GradientDrawable.Orientation.TL_BR
                    colors = intArrayOf(fill, gradEndArgb)
                } else {
                    setColor(fill)
                }
                if (forceBorderPx > 0 && stroke != Color.TRANSPARENT) {
                    setStroke(forceBorderPx, stroke)
                }
            }
        }

        val shapeDrawable: Drawable = when (shape) {
            KeyShapeStyle.CLASSIC,
            KeyShapeStyle.SHARP_SQUARE,
            KeyShapeStyle.ROUNDED,
            KeyShapeStyle.SOFT_PILL -> styledRect(effFill, strokeArgb)

            KeyShapeStyle.BORDERLESS -> {
                val fill = if (isPressed || isAccent) effFill else Color.TRANSPARENT
                val border = if (isPressed || isAccent) strokeArgb else Color.TRANSPARENT
                styledRect(fill, border)
            }

            KeyShapeStyle.GLASS -> {
                val alphaFill = if (isPressed || isAccent) {
                    effFill
                } else {
                    applyAlpha(fillArgb, if (activeTheme.isDark) 130 else 175)
                }
                val glassBorder = if (isPressed) {
                    activeTheme.accentArgb
                } else {
                    Color.argb(if (activeTheme.isDark) 95 else 130, 255, 255, 255)
                }
                styledRect(alphaFill, glassBorder, forceBorderPx = borderPx.coerceAtLeast((1f * density).toInt().coerceAtLeast(1)))
            }

            KeyShapeStyle.NEON_OUTLINE -> {
                val neonFill = if (isPressed || isAccent) {
                    effFill
                } else {
                    applyAlpha(activeTheme.accentArgb, 45)
                }
                val neonStroke = if (isPressed || isAccent) {
                    activeTheme.accentArgb
                } else {
                    applyAlpha(activeTheme.accentArgb, 175)
                }
                styledRect(neonFill, neonStroke, forceBorderPx = borderPx.coerceAtLeast((1f * density).toInt().coerceAtLeast(1)))
            }

            KeyShapeStyle.SCULPTED_CUBE_3D -> {
                SculptedCube3DDrawable(
                    fillArgb = effFill,
                    accentArgb = activeTheme.accentArgb,
                    isPressed = isPressed,
                    isAccent = isAccent,
                    isDark = activeTheme.isDark,
                    themeId = activeTheme.id,
                    cornerRadiusPx = cornerRadiusPx,
                    density = density,
                    customBorderPx = borderPx.toFloat()
                ).also { onSculptedCubeCreated?.invoke(it) }
            }

            KeyShapeStyle.TACTILE_3D -> {
                val shadowColor = if (activeTheme.isDark) Color.argb(170, 0, 0, 0) else Color.argb(65, 0, 0, 0)
                val baseShadow = GradientDrawable().apply {
                    this.shape = GradientDrawable.RECTANGLE
                    cornerRadius = cornerRadiusPx
                    setColor(shadowColor)
                }
                val topFace = styledRect(effFill, strokeArgb)
                LayerDrawable(arrayOf(baseShadow, topFace)).apply {
                    val bottomInset = ((if (isPressed) 1f else 3f) * density).toInt().coerceAtLeast(1)
                    setLayerInset(1, 0, 0, 0, bottomInset)
                }
            }

            KeyShapeStyle.CIRCLE,
            KeyShapeStyle.HEXAGON,
            KeyShapeStyle.CHAMFERED -> {
                CustomShapeKeyDrawable(
                    shapeStyle = shape,
                    fillArgb = effFill,
                    gradientEndArgb = gradEndArgb,
                    strokeArgb = strokeArgb,
                    borderPx = borderPx.toFloat(),
                    density = density
                )
            }
        }

        val baseDrawable = if (!isPressed && piecePhotoBitmap != null && !stealthPrivacyMode) {
            KeyboardVisualHelpers.createPiecePhotoDrawable(
                bmp = piecePhotoBitmap,
                cornerRadiusPx = cornerRadiusPx,
                alphaInt = userAlpha.coerceAtLeast(185),
                strokeArgb = strokeArgb,
                borderPx = borderPx
            )
        } else {
            shapeDrawable
        }

        if (finish == KeyMaterialFinish.STANDARD || stealthPrivacyMode) {
            return baseDrawable
        }
        if (finish == KeyMaterialFinish.PLUSH_FUR) {
            val plushRad = if (customCornerRadiusDp >= 0) cornerRadiusPx else (14f * radiusScale * density)
            return PlushFurKeyDrawable(
                fillArgb = effFill,
                isPressed = isPressed,
                cornerRadiusPx = plushRad,
                density = density,
                photoBitmap = piecePhotoBitmap
            )
        }
        return MaterialSurfaceDrawable(
            baseDrawable = baseDrawable,
            finish = finish,
            isDark = activeTheme.isDark,
            cornerRadiusPx = cornerRadiusPx,
            density = density,
            shapeStyle = shape
        )
    }
}
