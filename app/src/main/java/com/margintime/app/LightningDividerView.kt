package com.margintime.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.sin

class LightningDividerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.4f)
    }
    private val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#38BDF8")
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val boltPath = Path()

    private var phase = 0f
    private var animator: ValueAnimator? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2200L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                phase = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cy = h / 2f
        val cx = w / 2f
        val sway = sin(phase * Math.PI * 2.0).toFloat() * dp(18f)
        val boltX = cx + sway

        linePaint.shader = LinearGradient(
            0f, cy, w, cy,
            intArrayOf(
                Color.TRANSPARENT,
                Color.parseColor("#334155"),
                Color.parseColor("#38BDF8"),
                Color.parseColor("#334155"),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawLine(dp(8f), cy, boltX - dp(12f), cy, linePaint)
        canvas.drawLine(boltX + dp(12f), cy, w - dp(8f), cy, linePaint)

        // Subtle pulse glow around lightning icon
        val pulseAlpha = (85 + 65 * sin(phase * Math.PI * 4.0)).toInt().coerceIn(40, 160)
        glowPaint.color = Color.argb(pulseAlpha, 56, 189, 248)
        canvas.drawCircle(boltX, cy, dp(9f), glowPaint)

        // Crisp lightning bolt polygon
        boltPath.reset()
        boltPath.moveTo(boltX + dp(1.5f), cy - dp(8f))
        boltPath.lineTo(boltX - dp(5f), cy + dp(0.5f))
        boltPath.lineTo(boltX - dp(0.2f), cy + dp(0.5f))
        boltPath.lineTo(boltX - dp(2f), cy + dp(8f))
        boltPath.lineTo(boltX + dp(5f), cy - dp(0.8f))
        boltPath.lineTo(boltX + dp(0.2f), cy - dp(0.8f))
        boltPath.close()

        boltPaint.color = Color.parseColor("#FDE047")
        canvas.drawPath(boltPath, boltPaint)
    }
}
