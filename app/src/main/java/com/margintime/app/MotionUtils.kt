package com.margintime.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog

/**
 * 5 Aturan Motion Premium MarginTime v2.2 + utilitas Fade Scroll & Popover Origin:
 * 1. Easing: cubic-bezier(0.22,1,0.36,1) masuk, cubic-bezier(0.4,0,1,1) keluar (tanpa linear)
 * 2. Stagger: 50ms antar item, fade + slide up 10dp
 * 3. Press: scale 0.96 saat ditekan, spring back 1.0 saat dilepas
 * 4. Duration: 200-300ms masuk, 150-200ms keluar (seluruh animasi <= 400ms)
 * 5. Origin: popover/dropdown/info ⓘ membesar dari titik pemicu + hormati Remove Animations sistem
 */
object MotionUtils {

    val EASE_OUT = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    val EASE_IN = PathInterpolator(0.4f, 0f, 1f, 1f)
    val SPRING_BACK = OvershootInterpolator(1.35f)

    fun isReducedMotion(context: Context): Boolean {
        return try {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale == 0f
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun attachPressSpring(view: View) {
        view.setOnTouchListener { v, event ->
            if (isReducedMotion(v.context)) return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().cancel()
                    v.animate()
                        .scaleX(0.96f)
                        .scaleY(0.96f)
                        .setDuration(105L)
                        .setInterpolator(EASE_OUT)
                        .start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().cancel()
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(200L)
                        .setInterpolator(SPRING_BACK)
                        .start()
                }
            }
            false
        }
    }

    fun animateStaggerIn(
        views: List<View>,
        stepMs: Long = 50L,
        slideDp: Float = 10f
    ) {
        if (views.isEmpty()) return
        val ctx = views.first().context
        val reduced = isReducedMotion(ctx)
        val density = ctx.resources.displayMetrics.density
        val slidePx = slideDp * density

        views.forEachIndexed { idx, v ->
            v.animate().cancel()
            v.alpha = 0f
            if (reduced) {
                v.translationY = 0f
                v.animate()
                    .alpha(1f)
                    .setStartDelay((idx * 20L).coerceAtMost(120L))
                    .setDuration(150L)
                    .setInterpolator(EASE_OUT)
                    .start()
            } else {
                v.translationY = slidePx
                v.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay((idx * stepMs).coerceAtMost(260L))
                    .setDuration(240L)
                    .setInterpolator(EASE_OUT)
                    .start()
            }
        }
    }

    fun applyFocusBorder(
        editText: EditText,
        restingBg: Int = Color.parseColor("#0D1526"),
        focusedBorderColor: Int = Color.parseColor("#2B59C3"),
        cornerDp: Int = 12
    ) {
        val density = editText.resources.displayMetrics.density
        fun makeBg(focused: Boolean) = GradientDrawable().apply {
            setColor(if (focused) Color.parseColor("#13203A") else restingBg)
            cornerRadius = cornerDp * density
            if (focused) {
                setStroke((1.5f * density).toInt().coerceAtLeast(1), focusedBorderColor)
            } else {
                setStroke((1f * density).toInt().coerceAtLeast(1), Color.argb(18, 239, 244, 255))
            }
        }
        editText.background = makeBg(editText.hasFocus())
        editText.setOnFocusChangeListener { v, hasFocus ->
            v.background = makeBg(hasFocus)
        }
    }

    /**
     * Membungkus ScrollView dalam wadah batas scroll mutlak + efek memudar atas halus (fade out/in)
     * agar panel scroll TIDAK PERNAH naik menutupi tombol Save atau area preview.
     */
    fun wrapScrollWithTopFade(
        context: Context,
        scrollView: ScrollView,
        fadeHeightDp: Int = 24
    ): FrameLayout {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        scrollView.isVerticalScrollBarEnabled = true
        scrollView.isScrollbarFadingEnabled = true
        scrollView.scrollBarFadeDuration = 400
        scrollView.isVerticalFadingEdgeEnabled = true
        scrollView.setFadingEdgeLength(dp(fadeHeightDp))
        scrollView.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )

        val wrapper = FrameLayout(context).apply {
            clipChildren = true
            clipToPadding = true
        }
        wrapper.addView(scrollView)

        val fadeMask = View(context).apply {
            setBackgroundResource(R.drawable.bg_scroll_top_fade)
            isClickable = false
            isFocusable = false
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(fadeHeightDp),
                Gravity.TOP
            )
        }
        wrapper.addView(fadeMask)
        return wrapper
    }

    fun showOriginDropdown(
        anchor: View,
        items: List<String>,
        selectedIndex: Int,
        onPick: (Int) -> Unit
    ) {
        val ctx = anchor.context
        val density = ctx.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val menuContainer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#13203A"))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.argb(28, 239, 244, 255))
            }
            setPadding(dp(6), dp(6), dp(6), dp(6))
            elevation = dp(12).toFloat()
        }

        val popupWidth = anchor.width.coerceAtLeast(dp(220))
        val popup = PopupWindow(
            menuContainer,
            popupWidth,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            isOutsideTouchable = true
            elevation = dp(14).toFloat()
        }

        items.forEachIndexed { idx, label ->
            val active = idx == selectedIndex
            val row = TextView(ctx).apply {
                text = label
                fontFeatureSettings = "tnum"
                setTextColor(if (active) Color.parseColor("#F5B841") else Color.parseColor("#EFF4FF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                gravity = Gravity.CENTER_VERTICAL
                if (active) {
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#1C3461"))
                        cornerRadius = dp(10).toFloat()
                    }
                }
                setOnClickListener {
                    if (isReducedMotion(ctx)) {
                        popup.dismiss()
                        onPick(idx)
                    } else {
                        menuContainer.animate()
                            .alpha(0f)
                            .scaleX(0.94f)
                            .scaleY(0.92f)
                            .setDuration(150L)
                            .setInterpolator(EASE_IN)
                            .withEndAction {
                                popup.dismiss()
                                onPick(idx)
                            }
                            .start()
                    }
                }
            }
            attachPressSpring(row)
            menuContainer.addView(row)
        }

        popup.showAsDropDown(anchor, 0, dp(6))

        menuContainer.post {
            menuContainer.pivotX = menuContainer.width * 0.5f
            menuContainer.pivotY = 0f
            if (isReducedMotion(ctx)) {
                menuContainer.alpha = 0f
                menuContainer.animate().alpha(1f).setDuration(140L).start()
            } else {
                menuContainer.alpha = 0f
                menuContainer.scaleX = 0.94f
                menuContainer.scaleY = 0.88f
                menuContainer.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(220L)
                    .setInterpolator(EASE_OUT)
                    .start()
            }
        }
    }

    /**
     * Popover info (untuk ikon lingkaran ⓘ Alarm Replay) yang membesar dari origin tombol
     * dan langsung tertutup begitu user mengetuk area layar mana saja.
     */
    fun showOriginInfoPopover(
        anchor: View,
        title: String,
        message: String
    ) {
        val ctx = anchor.context
        val density = ctx.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#13203A"))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.argb(56, 79, 140, 255))
            }
            setPadding(dp(14), dp(12), dp(14), dp(12))
            elevation = dp(14).toFloat()
        }

        card.addView(TextView(ctx).apply {
            text = title
            setTextColor(Color.parseColor("#F5B841"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(null, Typeface.BOLD)
        })
        card.addView(TextView(ctx).apply {
            text = message
            setTextColor(Color.parseColor("#EFF4FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, dp(6), 0, 0)
        })

        val maxW = (ctx.resources.displayMetrics.widthPixels - dp(40)).coerceAtMost(dp(292))
        val popup = PopupWindow(
            card,
            maxW,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            isOutsideTouchable = true
            isFocusable = true
            elevation = dp(16).toFloat()
        }

        card.setOnClickListener { popup.dismiss() }
        popup.showAsDropDown(anchor, -dp(12), dp(6))

        card.post {
            card.pivotX = dp(24).toFloat().coerceAtMost(card.width * 0.5f)
            card.pivotY = 0f
            if (!isReducedMotion(ctx)) {
                card.alpha = 0f
                card.scaleX = 0.88f
                card.scaleY = 0.88f
                card.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(210L)
                    .setInterpolator(EASE_OUT)
                    .start()
            }
        }
    }

    /**
     * Pop-up input Menit & Detik (ketik angka langsung atau tekan panah ▲ / ▼),
     * digunakan bersama oleh Durasi Alarm Custom & + Add Alarm Replay.
     */
    fun showMinuteSecondPickerDialog(
        context: Context,
        title: String,
        subtitle: String,
        initialTotalSeconds: Int,
        minTotalSeconds: Int = 5,
        onConfirm: (totalSeconds: Int) -> Unit
    ) {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        var mins = (initialTotalSeconds.coerceAtLeast(minTotalSeconds)) / 60
        var secs = (initialTotalSeconds.coerceAtLeast(minTotalSeconds)) % 60

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(8))
        }

        if (subtitle.isNotBlank()) {
            root.addView(TextView(context).apply {
                text = subtitle
                setTextColor(Color.parseColor("#8A9EC0"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setPadding(0, 0, 0, dp(14))
            })
        }

        val colsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        lateinit var etMin: EditText
        lateinit var etSec: EditText

        fun buildStepperColumn(
            label: String,
            initialVal: Int,
            maxVal: Int,
            onCreated: (EditText) -> Unit
        ): LinearLayout {
            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(6)
                    marginEnd = dp(6)
                }
            }

            col.addView(TextView(context).apply {
                text = label
                setTextColor(Color.parseColor("#8A9EC0"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTypeface(null, Typeface.BOLD)
                setPadding(0, 0, 0, dp(6))
            })

            val edit = EditText(context).apply {
                setText(initialVal.toString())
                fontFeatureSettings = "tnum"
                gravity = Gravity.CENTER
                inputType = InputType.TYPE_CLASS_NUMBER
                setTextColor(Color.parseColor("#EFF4FF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(10), dp(10), dp(10), dp(10))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(6)
                    bottomMargin = dp(6)
                }
            }
            applyFocusBorder(edit, restingBg = Color.parseColor("#13203A"), focusedBorderColor = Color.parseColor("#F5B841"))
            onCreated(edit)

            fun makeArrow(symbol: String, delta: Int): TextView {
                val b = TextView(context).apply {
                    text = symbol
                    gravity = Gravity.CENTER
                    setTextColor(Color.parseColor("#F5B841"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    setTypeface(null, Typeface.BOLD)
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#13203A"))
                        cornerRadius = dp(10).toFloat()
                        setStroke(dp(1), Color.argb(24, 239, 244, 255))
                    }
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36))
                    setOnClickListener {
                        val cur = edit.text.toString().toIntOrNull() ?: 0
                        val next = (cur + delta).coerceIn(0, maxVal)
                        edit.setText(next.toString())
                        edit.setSelection(edit.text.length)
                    }
                }
                attachPressSpring(b)
                return b
            }

            col.addView(makeArrow("▲", 1))
            col.addView(edit)
            col.addView(makeArrow("▼", -1))
            return col
        }

        colsRow.addView(buildStepperColumn("Menit (Minute)", mins, 60) { etMin = it })
        colsRow.addView(buildStepperColumn("Detik (Second)", secs, 59) { etSec = it })
        root.addView(colsRow)

        AlertDialog.Builder(context)
            .setTitle(title)
            .setView(root)
            .setPositiveButton("Simpan") { _, _ ->
                mins = (etMin.text.toString().toIntOrNull() ?: 0).coerceIn(0, 60)
                secs = (etSec.text.toString().toIntOrNull() ?: 0).coerceIn(0, 59)
                val total = (mins * 60 + secs).coerceAtLeast(minTotalSeconds)
                onConfirm(total)
            }
            .setNegativeButton("Batal", null)
            .show()
    }
}
