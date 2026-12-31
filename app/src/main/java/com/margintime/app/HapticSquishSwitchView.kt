package com.margintime.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import kotlin.math.cos
import kotlin.math.sin

/**
 * Saklar Utama Besar Haptic Squish Neon v2.1:
 * - Total durasi animasi dipadatkan menjadi 360 ms (<= 380 ms sesuai Aturan Motion #4)
 * - Radial glow memudar mulus ke 0% alpha tanpa terpotong tepi wadah
 * - Status benar-benar berubah HANYA setelah lingkaran sampai seberang
 */
class HapticSquishSwitchView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onStateCommitted: ((Boolean) -> Unit)? = null

    private var isCheckedState = true
    private var isAnimating = false

    private var thumbProgress = 1f // 0f = OFF (left), 1f = ON (right)
    private var jitterOffsetPx = 0f
    private var squishScaleX = 1f
    private var squishScaleY = 1f
    private var shockwaveProgress = 0f

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val trackRect = RectF()

    fun setCheckedImmediate(checked: Boolean) {
        isCheckedState = checked
        thumbProgress = if (checked) 1f else 0f
        jitterOffsetPx = 0f
        squishScaleX = 1f
        squishScaleY = 1f
        shockwaveProgress = 0f
        isAnimating = false
        invalidate()
    }

    fun isChecked(): Boolean = isCheckedState

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP && !isAnimating) {
            toggleAnimated()
            performClick()
            return true
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun toggleAnimated() {
        val targetChecked = !isCheckedState
        if (MotionUtils.isReducedMotion(context)) {
            setCheckedImmediate(targetChecked)
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onStateCommitted?.invoke(targetChecked)
            return
        }

        val startP = thumbProgress
        val endP = if (targetChecked) 1f else 0f
        isAnimating = true

        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

        // Phase 1: Quick tactile jitter (90ms)
        val jitterAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 90L
            interpolator = MotionUtils.EASE_OUT
            addUpdateListener {
                val f = it.animatedValue as Float
                jitterOffsetPx = sin(f * Math.PI * 5.0).toFloat() * dp(4f)
                squishScaleX = 0.94f
                squishScaleY = 1.06f
                invalidate()
            }
        }

        // Phase 2: Rocket across (120ms)
        val shootAnim = ValueAnimator.ofFloat(startP, endP).apply {
            duration = 120L
            interpolator = MotionUtils.EASE_IN
            addUpdateListener {
                jitterOffsetPx = 0f
                thumbProgress = it.animatedValue as Float
                squishScaleX = 1.18f
                squishScaleY = 0.86f
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    isCheckedState = targetChecked
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    onStateCommitted?.invoke(targetChecked)
                }
            })
        }

        // Phase 3: Haptic squish impact + outward sparks (150ms) -> TOTAL 360ms <= 380ms!
        val squishAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 150L
            interpolator = OvershootInterpolator(2.0f)
            addUpdateListener {
                val f = (it.animatedValue as Float).coerceIn(0f, 1.3f)
                val decay = (1f - it.animatedFraction).coerceAtLeast(0f)
                squishScaleX = 1f + 0.20f * decay * cos(f * Math.PI * 1.5).toFloat()
                squishScaleY = 1f - 0.16f * decay * cos(f * Math.PI * 1.5).toFloat()
                shockwaveProgress = it.animatedFraction
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    squishScaleX = 1f
                    squishScaleY = 1f
                    shockwaveProgress = 0f
                    isAnimating = false
                    invalidate()
                }
            })
        }

        AnimatorSet().apply {
            playSequentially(jitterAnim, shootAnim, squishAnim)
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val neonColor = lerpColor(
            Color.parseColor("#FF2E4C"), // Semantic Red OFF
            Color.parseColor("#22C55E"), // Semantic Green ON
            thumbProgress
        )

        val cx = w / 2f
        val cy = h / 2f
        // Keep radial aura strictly inside view bounds so it fades cleanly to 0% alpha (anti-clip!)
        val glowR = (minOf(w, h) * 0.49f).coerceAtLeast(dp(40f))

        glowPaint.shader = RadialGradient(
            cx, cy, glowR,
            intArrayOf(
                Color.argb(112, Color.red(neonColor), Color.green(neonColor), Color.blue(neonColor)),
                Color.argb(32, Color.red(neonColor), Color.green(neonColor), Color.blue(neonColor)),
                Color.TRANSPARENT
            ),
            floatArrayOf(0.18f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, glowR, glowPaint)
        glowPaint.shader = null

        val trackW = dp(138f).coerceAtMost(w - dp(44f))
        val trackH = dp(60f).coerceAtMost(h - dp(32f))
        trackRect.set(
            cx - trackW / 2f,
            cy - trackH / 2f,
            cx + trackW / 2f,
            cy + trackH / 2f
        )

        val corner = trackH / 2f
        trackPaint.color = Color.argb(245, 13, 21, 38) // #0D1526 Midnight Surface
        canvas.drawRoundRect(trackRect, corner, corner, trackPaint)

        trackPaint.color = Color.argb(52, Color.red(neonColor), Color.green(neonColor), Color.blue(neonColor))
        canvas.drawRoundRect(trackRect, corner, corner, trackPaint)

        borderPaint.strokeWidth = dp(2.2f)
        borderPaint.color = neonColor
        canvas.drawRoundRect(trackRect, corner, corner, borderPaint)

        val pad = dp(6f)
        val thumbR = (trackH - pad * 2f) / 2f
        val minX = trackRect.left + pad + thumbR
        val maxX = trackRect.right - pad - thumbR
        val thumbCx = minX + (maxX - minX) * thumbProgress + jitterOffsetPx
        val thumbCy = trackRect.centerY()

        if (shockwaveProgress > 0f && shockwaveProgress < 1f) {
            val alpha = ((1f - shockwaveProgress) * 195).toInt().coerceIn(0, 255)
            sparkPaint.color = Color.argb(alpha, Color.red(neonColor), Color.green(neonColor), Color.blue(neonColor))
            sparkPaint.strokeWidth = dp(2f)
            val expand = dp(20f) * shockwaveProgress
            val ringRect = RectF(
                trackRect.left - expand,
                trackRect.top - expand * 0.55f,
                trackRect.right + expand,
                trackRect.bottom + expand * 0.55f
            )
            canvas.drawRoundRect(ringRect, corner + expand, corner + expand, sparkPaint)

            val burstSide = if (thumbProgress >= 0.5f) 1f else -1f
            val originX = if (burstSide > 0) trackRect.right + dp(4f) else trackRect.left - dp(4f)
            for (angleDeg in listOf(-30f, 0f, 30f)) {
                val rad = Math.toRadians(angleDeg.toDouble())
                val innerD = dp(4f) + dp(10f) * shockwaveProgress
                val outerD = innerD + dp(8f) * (1f - shockwaveProgress * 0.5f)
                canvas.drawLine(
                    originX + burstSide * cos(rad).toFloat() * innerD,
                    thumbCy + sin(rad).toFloat() * innerD,
                    originX + burstSide * cos(rad).toFloat() * outerD,
                    thumbCy + sin(rad).toFloat() * outerD,
                    sparkPaint
                )
            }
        }

        canvas.save()
        canvas.scale(squishScaleX, squishScaleY, thumbCx, thumbCy)
        thumbPaint.shader = RadialGradient(
            thumbCx - thumbR * 0.25f, thumbCy - thumbR * 0.25f, thumbR * 1.25f,
            intArrayOf(Color.WHITE, neonColor),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(thumbCx, thumbCy, thumbR, thumbPaint)
        thumbPaint.shader = null
        canvas.restore()
    }

    private fun lerpColor(c1: Int, c2: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * f).toInt(),
            (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * f).toInt(),
            (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * f).toInt()
        )
    }
}
