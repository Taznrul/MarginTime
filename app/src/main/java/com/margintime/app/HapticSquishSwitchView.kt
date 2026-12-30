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
import android.view.animation.AccelerateInterpolator
import android.view.animation.OvershootInterpolator
import kotlin.math.cos
import kotlin.math.sin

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
    private var shockwaveProgress = 0f // 0f = hidden, 0..1 = expanding sparks/rings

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
        val startP = thumbProgress
        val endP = if (targetChecked) 1f else 0f
        isAnimating = true

        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

        // Phase 1: Vibrate/jitter in place before launching
        val jitterAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 140L
            addUpdateListener {
                val f = it.animatedValue as Float
                jitterOffsetPx = sin(f * Math.PI * 6.0).toFloat() * dp(4.5f)
                squishScaleX = 0.94f
                squishScaleY = 1.06f
                invalidate()
            }
        }

        // Phase 2: Rocket across to opposite side
        val shootAnim = ValueAnimator.ofFloat(startP, endP).apply {
            duration = 170L
            interpolator = AccelerateInterpolator(1.7f)
            addUpdateListener {
                jitterOffsetPx = 0f
                thumbProgress = it.animatedValue as Float
                squishScaleX = 1.18f
                squishScaleY = 0.86f
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    // State ONLY commits once thumb physically reaches the opposite end!
                    isCheckedState = targetChecked
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    onStateCommitted?.invoke(targetChecked)
                }
            })
        }

        // Phase 3: Haptic squish impact + outward vibration shockwaves
        val squishAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 230L
            interpolator = OvershootInterpolator(2.2f)
            addUpdateListener {
                val f = (it.animatedValue as Float).coerceIn(0f, 1.3f)
                val decay = (1f - it.animatedFraction).coerceAtLeast(0f)
                squishScaleX = 1f + 0.22f * decay * cos(f * Math.PI * 1.5).toFloat()
                squishScaleY = 1f - 0.18f * decay * cos(f * Math.PI * 1.5).toFloat()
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
            Color.parseColor("#FF1744"), // Red OFF
            Color.parseColor("#00E676"), // Green ON
            thumbProgress
        )

        val cx = w / 2f
        val cy = h / 2f
        val glowR = minOf(w, h) * 0.92f

        // Radial neon aura behind switch
        glowPaint.shader = RadialGradient(
            cx, cy, glowR,
            intArrayOf(
                Color.argb(125, Color.red(neonColor), Color.green(neonColor), Color.blue(neonColor)),
                Color.argb(35, Color.red(neonColor), Color.green(neonColor), Color.blue(neonColor)),
                Color.TRANSPARENT
            ),
            floatArrayOf(0.15f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, glowR, glowPaint)
        glowPaint.shader = null

        val trackW = dp(136f).coerceAtMost(w - dp(44f))
        val trackH = dp(62f).coerceAtMost(h - dp(28f))
        trackRect.set(
            cx - trackW / 2f,
            cy - trackH / 2f,
            cx + trackW / 2f,
            cy + trackH / 2f
        )

        val corner = trackH / 2f
        trackPaint.color = Color.argb(242, 24, 26, 31)
        canvas.drawRoundRect(trackRect, corner, corner, trackPaint)

        // Inner tinted track sheen
        trackPaint.color = Color.argb(60, Color.red(neonColor), Color.green(neonColor), Color.blue(neonColor))
        canvas.drawRoundRect(trackRect, corner, corner, trackPaint)

        borderPaint.strokeWidth = dp(2.4f)
        borderPaint.color = neonColor
        canvas.drawRoundRect(trackRect, corner, corner, borderPaint)

        // Thumb circle with jitter + squish
        val pad = dp(6f)
        val thumbR = (trackH - pad * 2f) / 2f
        val minX = trackRect.left + pad + thumbR
        val maxX = trackRect.right - pad - thumbR
        val thumbCx = minX + (maxX - minX) * thumbProgress + jitterOffsetPx
        val thumbCy = trackRect.centerY()

        // Shockwave vibration arcs radiating outside on impact
        if (shockwaveProgress > 0f && shockwaveProgress < 1f) {
            val alpha = ((1f - shockwaveProgress) * 210).toInt().coerceIn(0, 255)
            sparkPaint.color = Color.argb(alpha, Color.red(neonColor), Color.green(neonColor), Color.blue(neonColor))
            sparkPaint.strokeWidth = dp(2.2f)
            val expand = dp(24f) * shockwaveProgress
            val ringRect = RectF(
                trackRect.left - expand,
                trackRect.top - expand * 0.6f,
                trackRect.right + expand,
                trackRect.bottom + expand * 0.6f
            )
            canvas.drawRoundRect(ringRect, corner + expand, corner + expand, sparkPaint)

            // Outward vibration burst ticks
            val burstSide = if (thumbProgress >= 0.5f) 1f else -1f
            val originX = if (burstSide > 0) trackRect.right + dp(4f) else trackRect.left - dp(4f)
            for (angleDeg in listOf(-32f, 0f, 32f)) {
                val rad = Math.toRadians(angleDeg.toDouble())
                val innerD = dp(4f) + dp(12f) * shockwaveProgress
                val outerD = innerD + dp(9f) * (1f - shockwaveProgress * 0.5f)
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
