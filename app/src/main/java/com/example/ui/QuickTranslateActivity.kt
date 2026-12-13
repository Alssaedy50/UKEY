package com.example.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.data.OfflineTranslatorEngine

/**
 * بطاقة ترجمة فورية شفافة تعمل عبر Android ACTION_PROCESS_TEXT عند تحديد أي كلمة في أي تطبيق
 * (متصفح، PDF، تلغرام، واتساب...) بدون صلاحية Overlay وبدون إنترنت 100%.
 */
class QuickTranslateActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        val selectedText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            intent?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim().orEmpty()
        } else {
            ""
        }

        if (selectedText.isEmpty()) {
            finish()
            return
        }

        val result = OfflineTranslatorEngine.translate(applicationContext, selectedText)

        val backdrop = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#88000000"))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setOnClickListener { finish() }
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#11181F"))
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), Color.parseColor("#10B981"))
            }
            setPadding(dp(20), dp(18), dp(20), dp(16))
            elevation = dp(12).toFloat()
            isClickable = true
            isFocusable = true
        }

        // الشريط العلوي للبطاقة
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val titleView = TextView(this).apply {
            text = "🌐 ترجمة نُون (أوفلاين)"
            setTextColor(Color.parseColor("#6EE7B7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        headerRow.addView(titleView)

        if (result != null) {
            val badge = TextView(this).apply {
                text = result.direction
                setTextColor(Color.parseColor("#D1FAE5"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(8), dp(3), dp(8), dp(3))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1F3A33"))
                    cornerRadius = dp(10).toFloat()
                }
            }
            headerRow.addView(badge)
        }
        card.addView(headerRow)

        // الكلمة الأصلية
        val sourceView = TextView(this).apply {
            text = result?.source ?: selectedText.take(60)
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        card.addView(sourceView)

        // نتيجة الترجمة
        val targetView = TextView(this).apply {
            text = result?.target ?: "لم يتم العثور على ترجمة في القاموس المدمج"
            setTextColor(if (result != null) Color.WHITE else Color.parseColor("#F59E0B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (result != null) 21f else 15f)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(6)
                bottomMargin = if (result?.definition.isNullOrBlank()) dp(16) else dp(10)
            }
        }
        card.addView(targetView)

        val medDef = result?.definition
        if (!medDef.isNullOrBlank()) {
            val defBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#0B1620"))
                    cornerRadius = dp(14).toFloat()
                    setStroke(dp(1), Color.parseColor("#1E3A4C"))
                }
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(14) }
            }
            val defTitle = TextView(this).apply {
                text = "🩺 التعريف الطبي المفصّل"
                setTextColor(Color.parseColor("#38BDF8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTypeface(null, Typeface.BOLD)
            }
            defBox.addView(defTitle)

            val defScroll = ScrollView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(6) }
            }
            val defText = TextView(this).apply {
                text = medDef
                setTextColor(Color.parseColor("#E2E8F0"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setLineSpacing(dp(3).toFloat(), 1.2f)
            }
            defScroll.addView(defText)
            defBox.addView(defScroll)
            card.addView(defBox)
        }

        // أزرار النسخ والإغلاق
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        if (result != null) {
            val copyBtn = TextView(this).apply {
                text = "نسخ الترجمة"
                setTextColor(Color.parseColor("#04120E"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#10B981"))
                    cornerRadius = dp(12).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
                setOnClickListener {
                    runCatching {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Noon Translation", result.target))
                    }
                    Toast.makeText(this@QuickTranslateActivity, "تم نسخ الترجمة", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
            btnRow.addView(copyBtn)
            if (!medDef.isNullOrBlank()) {
                val copyDefBtn = TextView(this).apply {
                    text = "نسخ الشرح"
                    setTextColor(Color.parseColor("#E0F2FE"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setTypeface(null, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#0369A1"))
                        cornerRadius = dp(12).toFloat()
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(8) }
                    setOnClickListener {
                        runCatching {
                            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val full = "${result.source} — ${result.target}\n$medDef"
                            cm?.setPrimaryClip(ClipData.newPlainText("Noon Medical Definition", full))
                        }
                        Toast.makeText(this@QuickTranslateActivity, "تم نسخ الترجمة والتعريف الطبي", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                }
                btnRow.addView(copyDefBtn)
            }
        }

        val closeBtn = TextView(this).apply {
            text = "إغلاق"
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                if (result != null) ViewGroup.LayoutParams.WRAP_CONTENT else 0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                if (result != null) 0f else 1f
            )
            setOnClickListener { finish() }
        }
        btnRow.addView(closeBtn)
        card.addView(btnRow)

        val cardParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ).apply {
            setMargins(dp(24), dp(24), dp(24), dp(24))
        }
        backdrop.addView(card, cardParams)

        setContentView(backdrop)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()
}
