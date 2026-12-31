package com.margintime.app

import android.animation.AnimatorSet
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * Segmented Toggle 2 Pilihan (PIL | MarginBar) dengan animasi "Tab Pill Glide":
 * - Ujung depan pil aktif melesat lebih dulu menuju tab tujuan
 * - Ujung belakang pil menyusul secara elastis (stretch-and-catch-up, <= 285ms)
 * - Press scale 0.96 & mendukung prefers-reduced-motion
 */
class TabPillGlideView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class ThemeStyle { ROYAL_BLUE, EMERALD }

    var onTabSelected: ((Int) -> Unit)? = null

    private var labels = listOf("PIL", "MarginBar")
    private var selectedIndex = 0
    private var themeStyle = ThemeStyle.ROYAL_BLUE

    // Normalized [0f..1f] horizontal bounds of active gliding pill
    private var pillLeftNorm = 0f
    private var pillRightNorm = 0.5f
    private var pressScale = 1f
    private var glideAnimator: AnimatorSet? = null

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private fun sp(v: Float) = v * resources.displayMetrics.scaledDensity

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val trackRect = RectF()
    private val pillRect = RectF()

    fun configure(
        options: List<String> = listOf("PIL", "MarginBar"),
        initialIndex: Int = 0,
        style: ThemeStyle = ThemeStyle.ROYAL_BLUE
    ) {
        labels = options
        themeStyle = style
        setSelectedIndex(initialIndex, animate = false)
    }

    fun setSelectedIndex(index: Int, animate: Boolean = true) {
        val clamped = index.coerceIn(0, (labels.size - 1).coerceAtLeast(0))
        val prev = selectedIndex
        selectedIndex = clamped

        val count = labels.size.coerceAtLeast(1).toFloat()
        val targetL = clamped / count
        val targetR = (clamped + 1) / count

        glideAnimator?.cancel()
        if (!animate || prev == clamped || MotionUtils.isReducedMotion(context)) {
            pillLeftNorm = targetL
            pillRightNorm = targetR
            invalidate()
            return
        }

        val movingRight = clamped > prev
        val leadDuration = 165L
        val trailDuration = 215L
        val trailDelay = 60L

        val leftAnim = ValueAnimator.ofFloat(pillLeftNorm, targetL).apply {
            duration = if (movingRight) trailDuration else leadDuration
            startDelay = if (movingRight) trailDelay else 0L
            interpolator = MotionUtils.EASE_OUT
            addUpdateListener {
                pillLeftNorm = it.animatedValue as Float
                invalidate()
            }
        }
        val rightAnim = ValueAnimator.ofFloat(pillRightNorm, targetR).apply {
            duration = if (movingRight) leadDuration else trailDuration
            startDelay = if (movingRight) 0L else trailDelay
            interpolator = MotionUtils.EASE_OUT
            addUpdateListener {
                pillRightNorm = it.animatedValue as Float
                invalidate()
            }
        }

        glideAnimator = AnimatorSet().apply {
            playTogether(leftAnim, rightAnim)
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.save()
        canvas.scale(pressScale, pressScale, w / 2f, h / 2f)

        val pad = dp(4f)
        trackRect.set(dp(1f), dp(1f), w - dp(1f), h - dp(1f))
        val outerR = h / 2f

        // Surface #0D1526 + 7% subtle hairline
        trackPaint.color = Color.parseColor("#0D1526")
        canvas.drawRoundRect(trackRect, outerR, outerR, trackPaint)

        strokePaint.strokeWidth = dp(1f)
        strokePaint.color = Color.argb(18, 239, 244, 255)
        canvas.drawRoundRect(trackRect, outerR, outerR, strokePaint)

        // Gliding Pill
        val innerW = (w - pad * 2f).coerceAtLeast(1f)
        val pLeft = pad + innerW * pillLeftNorm
        val pRight = pad + innerW * pillRightNorm
        pillRect.set(pLeft, pad, maxOf(pLeft + dp(12f), pRight), h - pad)
        val innerR = (h - pad * 2f) / 2f

        val (c1, c2, rim) = if (themeStyle == ThemeStyle.ROYAL_BLUE) {
            Triple(Color.parseColor("#2B59C3"), Color.parseColor("#1C3461"), Color.parseColor("#4F8CFF"))
        } else {
            Triple(Color.parseColor("#22C55E"), Color.parseColor("#16A34A"), Color.parseColor("#86EFAC"))
        }

        pillPaint.shader = LinearGradient(
            pillRect.left, pillRect.top, pillRect.right, pillRect.bottom,
            intArrayOf(c1, c2),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(pillRect, innerR, innerR, pillPaint)
        pillPaint.shader = null

        strokePaint.strokeWidth = dp(1f)
        strokePaint.color = Color.argb(115, Color.red(rim), Color.green(rim), Color.blue(rim))
        canvas.drawRoundRect(pillRect, innerR, innerR, strokePaint)

        // Labels
        val count = labels.size.coerceAtLeast(1)
        val cellW = innerW / count
        textPaint.textSize = sp(13f)
        val textY = h / 2f - (textPaint.descent() + textPaint.ascent()) / 2f

        labels.forEachIndexed { idx, label ->
            val cx = pad + cellW * (idx + 0.5f)
            val isSel = idx == selectedIndex
            textPaint.color = when {
                isSel && themeStyle == ThemeStyle.EMERALD -> Color.parseColor("#06130C")
                isSel -> Color.parseColor("#EFF4FF")
                else -> Color.parseColor("#8A9EC0")
            }
            canvas.drawText(label, cx, textY, textPaint)
        }

        canvas.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                if (!MotionUtils.isReducedMotion(context)) {
                    pressScale = 0.97f
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                pressScale = 1f
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> {
                pressScale = 1f
                invalidate()
                val count = labels.size.coerceAtLeast(1)
                val idx = ((event.x / width.coerceAtLeast(1)) * count).toInt().coerceIn(0, count - 1)
                if (idx != selectedIndex) {
                    setSelectedIndex(idx, animate = true)
                    onTabSelected?.invoke(idx)
                }
                performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
