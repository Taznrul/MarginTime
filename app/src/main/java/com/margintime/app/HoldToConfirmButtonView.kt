package com.margintime.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View

/**
 * Tombol "Mulai" Hold-to-Confirm (2 Detik Penuh) v2.1:
 * - Tidak menutup alarm pada 1x tap — wajib ditahan 2.0 detik penuh
 * - Animasi pengisian progres hijau halus dari kiri ke kanan
 * - Dilepas sebelum 2 detik -> batal mulus (180ms ease-in)
 * - Memanggil onHoldStateChanged(isHolding, progress) agar layar atas menampilkan gradasi hijau + teks kustom
 * - Kompak dipakai baik di AlarmActivity asli maupun Preview 9:16 di Customize ALARM
 */
class HoldToConfirmButtonView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onHoldStateChanged: ((isHolding: Boolean, progress: Float) -> Unit)? = null
    var onHoldConfirmed: (() -> Unit)? = null
    var compactMode: Boolean = false

    private var isHolding = false
    private var holdProgress = 0f
    private var pressScale = 1f
    private var holdAnimator: ValueAnimator? = null
    private var cancelAnimator: ValueAnimator? = null

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private fun sp(v: Float) = v * resources.displayMetrics.scaledDensity

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
        fontFeatureSettings = "tnum"
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        fontFeatureSettings = "tnum"
    }

    private val rect = RectF()
    private val clipPath = Path()

    fun reset() {
        holdAnimator?.cancel()
        cancelAnimator?.cancel()
        isHolding = false
        holdProgress = 0f
        pressScale = 1f
        invalidate()
    }

    override fun onDetachedFromWindow() {
        holdAnimator?.cancel()
        cancelAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.save()
        canvas.scale(pressScale, pressScale, w / 2f, h / 2f)

        val inset = dp(1.5f)
        rect.set(inset, inset, w - inset, h - inset)
        val corner = dp(if (compactMode) 10f else 16f)

        // Base resting emerald-tinted Midnight Navy surface
        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(rect, corner, corner, Path.Direction.CW)
        canvas.clipPath(clipPath)

        bgPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(Color.parseColor("#0D2B22"), Color.parseColor("#0A1D19")),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(rect, bgPaint)
        bgPaint.shader = null

        // Smooth liquid green progress fill (0..1 over 2000ms)
        if (holdProgress > 0.001f) {
            val fillRight = rect.left + rect.width() * holdProgress
            fillPaint.shader = LinearGradient(
                rect.left, rect.top, maxOf(rect.left + dp(24f), fillRight), rect.bottom,
                intArrayOf(Color.parseColor("#16A34A"), Color.parseColor("#22C55E"), Color.parseColor("#4ADE80")),
                floatArrayOf(0f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(rect.left, rect.top, fillRight, rect.bottom, fillPaint)
            fillPaint.shader = null
        }
        canvas.restore()

        // Crisp emerald rim
        strokePaint.strokeWidth = dp(if (isHolding) 1.8f else 1.3f)
        strokePaint.color = if (isHolding) Color.parseColor("#4ADE80") else Color.argb(135, 34, 197, 94)
        canvas.drawRoundRect(rect, corner, corner, strokePaint)

        // Text label
        val textColor = if (holdProgress > 0.52f) Color.parseColor("#05190D") else Color.parseColor("#EFF4FF")
        val subColor = if (holdProgress > 0.52f) Color.argb(200, 5, 25, 13) else Color.parseColor("#86EFAC")

        if (compactMode) {
            textPaint.textSize = sp(11f)
            textPaint.color = textColor
            val label = if (isHolding) {
                val remSec = ((1f - holdProgress) * 2.0f).coerceAtLeast(0f)
                String.format("Tahan Mulai… %.1fs", remSec)
            } else {
                "Tahan Mulai (2d)"
            }
            val ty = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(label, rect.centerX(), ty, textPaint)
        } else {
            textPaint.textSize = sp(16f)
            textPaint.color = textColor
            subPaint.textSize = sp(11f)
            subPaint.color = subColor

            val mainLabel = if (isHolding) "Menahan Mulai…" else "Mulai"
            val subLabel = if (isHolding) {
                val remSec = ((1f - holdProgress) * 2.0f).coerceAtLeast(0f)
                String.format("Tahan %.1f detik lagi", remSec)
            } else {
                "Tahan selama 2 detik"
            }
            canvas.drawText(mainLabel, rect.centerX(), rect.centerY() - dp(2f), textPaint)
            canvas.drawText(subLabel, rect.centerX(), rect.centerY() + dp(14f), subPaint)
        }

        canvas.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                startHold()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (isHolding) {
                    val slop = dp(24f)
                    if (event.x < -slop || event.x > width + slop || event.y < -slop || event.y > height + slop) {
                        cancelHoldSmoothly()
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                if (isHolding && holdProgress < 0.99f) {
                    cancelHoldSmoothly()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun startHold() {
        cancelAnimator?.cancel()
        holdAnimator?.cancel()
        isHolding = true
        if (!MotionUtils.isReducedMotion(context)) {
            pressScale = 0.96f
        }
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        onHoldStateChanged?.invoke(true, holdProgress)

        val remainingMs = ((1f - holdProgress) * HOLD_DURATION_MS).toLong().coerceAtLeast(100L)
        holdAnimator = ValueAnimator.ofFloat(holdProgress, 1f).apply {
            duration = remainingMs
            // Deliberate progress fill using subtle smooth curve
            interpolator = android.view.animation.PathInterpolator(0.15f, 0.15f, 0.85f, 0.85f)
            addUpdateListener { anim ->
                holdProgress = anim.animatedValue as Float
                onHoldStateChanged?.invoke(true, holdProgress)
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                private var wasCancelled = false
                override fun onAnimationCancel(animation: Animator) {
                    wasCancelled = true
                }
                override fun onAnimationEnd(animation: Animator) {
                    if (!wasCancelled && isHolding && holdProgress >= 0.99f) {
                        isHolding = false
                        pressScale = 1f
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        onHoldStateChanged?.invoke(false, 1f)
                        onHoldConfirmed?.invoke()
                        invalidate()
                    }
                }
            })
            start()
        }
    }

    private fun cancelHoldSmoothly() {
        holdAnimator?.cancel()
        isHolding = false
        pressScale = 1f
        onHoldStateChanged?.invoke(false, 0f)

        cancelAnimator?.cancel()
        cancelAnimator = ValueAnimator.ofFloat(holdProgress, 0f).apply {
            duration = 180L
            interpolator = MotionUtils.EASE_IN
            addUpdateListener {
                holdProgress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    companion object {
        const val HOLD_DURATION_MS = 2000L
    }
}
