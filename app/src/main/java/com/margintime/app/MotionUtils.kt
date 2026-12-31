package com.margintime.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView

/**
 * 5 Aturan Motion Premium MarginTime v2.1:
 * 1. Easing: cubic-bezier(0.22,1,0.36,1) masuk, cubic-bezier(0.4,0,1,1) keluar (tanpa linear)
 * 2. Stagger: 50ms antar item, fade + slide up 10dp
 * 3. Press: scale 0.96 saat ditekan, spring back 1.0 saat dilepas
 * 4. Duration: 200-300ms masuk, 150-200ms keluar (seluruh animasi <= 400ms)
 * 5. Origin: popover/dropdown membesar dari titik pemicu + hormati Remove Animations sistem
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
            false // Never consume normal click/scroll events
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

    /**
     * Border tegas hanya muncul saat fokus diketik (Aturan #7 Panel Lega).
     */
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
     * Dropdown kustom yang membesar dari titik tombol pemicunya (Aturan #5 Origin).
     */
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
}
