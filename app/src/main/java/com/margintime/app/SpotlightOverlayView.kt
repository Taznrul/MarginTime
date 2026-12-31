package com.margintime.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * Interactive Spotlight Walkthrough Overlay (First-Time Onboarding v2.1):
 * - Meredupkan seluruh layar kecuali 1 lubang sorotan terang di atas elemen target asli
 * - Sentuhan di dalam lubang sorotan tembus (return false) sehingga user langsung klik/isi widget asli
 * - Animasi membesar dari titik origin target (220ms ease-out)
 * - Tombol "Lewati" di sudut kanan atas & tombol "Lanjut" opsional di kartu tooltip
 */
class SpotlightOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onSkipClicked: (() -> Unit)? = null
    var onNextClicked: (() -> Unit)? = null

    private var targetRect = RectF()
    private var stepBadge = "Langkah 1/4"
    private var instructionText = ""
    private var showNextAction = true
    private var revealProgress = 1f
    private var revealAnim: ValueAnimator? = null

    private val skipBtnRect = RectF()
    private val nextBtnRect = RectF()
    private val tooltipRect = RectF()
    private val holePath = Path()

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private fun sp(v: Float) = v * resources.displayMetrics.scaledDensity

    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CC04070E")
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.2f)
        color = Color.parseColor("#F5B841")
    }
    private val ringHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(7f)
        color = Color.argb(65, 245, 184, 65)
    }
    private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#13203A")
    }
    private val cardStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
        color = Color.argb(38, 239, 244, 255)
    }
    private val chipBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#F5B841")
    }
    private val skipBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#E613203A")
    }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F5B841")
        textSize = sp(11f)
        isFakeBoldText = true
        fontFeatureSettings = "tnum"
    }
    private val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EFF4FF")
        textSize = sp(13f)
    }
    private val btnTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = sp(12f)
        isFakeBoldText = true
    }

    fun showStep(
        screenRect: RectF,
        stepNumber: Int,
        totalSteps: Int,
        instruction: String,
        allowManualNext: Boolean
    ) {
        val loc = IntArray(2)
        getLocationInWindow(loc)

        val pad = dp(6f)
        targetRect.set(
            (screenRect.left - loc[0] - pad).coerceAtLeast(dp(4f)),
            (screenRect.top - loc[1] - pad).coerceAtLeast(dp(4f)),
            (screenRect.right - loc[0] + pad).coerceAtMost((width - dp(4f)).coerceAtLeast(dp(40f))),
            (screenRect.bottom - loc[1] + pad).coerceAtMost((height - dp(4f)).coerceAtLeast(dp(40f)))
        )

        stepBadge = "Langkah $stepNumber/$totalSteps"
        instructionText = instruction
        showNextAction = allowManualNext
        visibility = View.VISIBLE

        revealAnim?.cancel()
        if (MotionUtils.isReducedMotion(context)) {
            revealProgress = 1f
            invalidate()
        } else {
            revealProgress = 0.08f
            revealAnim = ValueAnimator.ofFloat(0.08f, 1f).apply {
                duration = 230L
                interpolator = MotionUtils.EASE_OUT
                addUpdateListener {
                    revealProgress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }
    }

    fun dismiss() {
        revealAnim?.cancel()
        if (visibility != View.VISIBLE) return
        if (MotionUtils.isReducedMotion(context)) {
            visibility = View.GONE
            return
        }
        animate()
            .alpha(0f)
            .setDuration(160L)
            .setInterpolator(MotionUtils.EASE_IN)
            .withEndAction {
                visibility = View.GONE
                alpha = 1f
            }
            .start()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f || targetRect.isEmpty) return

        // Animate spotlight opening from target center (Aturan Motion #5 Origin)
        val halfW = (targetRect.width() * 0.5f) * (0.78f + 0.22f * revealProgress)
        val halfH = (targetRect.height() * 0.5f) * (0.78f + 0.22f * revealProgress)
        val animHole = RectF(
            targetRect.centerX() - halfW,
            targetRect.centerY() - halfH,
            targetRect.centerX() + halfW,
            targetRect.centerY() + halfH
        )
        val corner = dp(14f)

        holePath.reset()
        holePath.addRoundRect(animHole, corner, corner, Path.Direction.CW)

        // Draw dimmed scrim everywhere EXCEPT the punched-out spotlight hole!
        canvas.save()
        canvas.clipOutPath(holePath)
        scrimPaint.alpha = (206 * revealProgress).toInt().coerceIn(0, 215)
        canvas.drawRect(0f, 0f, w, h, scrimPaint)
        canvas.restore()

        // Glowing Amber Gold spotlight ring
        canvas.drawRoundRect(animHole, corner, corner, ringHaloPaint)
        canvas.drawRoundRect(animHole, corner, corner, ringPaint)

        // Top-right "Lewati" button
        val skipW = dp(78f)
        val skipH = dp(34f)
        skipBtnRect.set(w - dp(16f) - skipW, dp(16f), w - dp(16f), dp(16f) + skipH)
        canvas.drawRoundRect(skipBtnRect, dp(99f), dp(99f), skipBgPaint)
        canvas.drawRoundRect(skipBtnRect, dp(99f), dp(99f), cardStrokePaint)
        btnTextPaint.color = Color.parseColor("#8A9EC0")
        val skipY = skipBtnRect.centerY() - (btnTextPaint.descent() + btnTextPaint.ascent()) / 2f
        canvas.drawText("Lewati", skipBtnRect.centerX(), skipY, btnTextPaint)

        // Instruction tooltip card (auto-positions below or above target hole!)
        val tipMargin = dp(18f)
        val tipW = (w - tipMargin * 2f).coerceAtLeast(dp(180f))
        val textMaxW = (tipW - dp(32f)).toInt().coerceAtLeast(dp(120f).toInt())
        val textLayout = StaticLayout.Builder
            .obtain(instructionText, 0, instructionText.length, bodyPaint, textMaxW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(dp(3f), 1f)
            .setMaxLines(3)
            .build()

        val footerH = if (showNextAction) dp(42f) else dp(8f)
        val tipH = dp(36f) + textLayout.height + footerH

        val showAbove = targetRect.centerY() > h * 0.56f
        val tipTop = if (showAbove) {
            (targetRect.top - dp(14f) - tipH).coerceAtLeast(dp(64f))
        } else {
            (targetRect.bottom + dp(14f)).coerceAtMost(h - tipH - dp(18f))
        }

        tooltipRect.set(tipMargin, tipTop, tipMargin + tipW, tipTop + tipH)

        canvas.save()
        val tipScale = 0.92f + 0.08f * revealProgress
        canvas.scale(tipScale, tipScale, targetRect.centerX().coerceIn(tooltipRect.left, tooltipRect.right), if (showAbove) tooltipRect.bottom else tooltipRect.top)

        canvas.drawRoundRect(tooltipRect, dp(16f), dp(16f), cardPaint)
        canvas.drawRoundRect(tooltipRect, dp(16f), dp(16f), cardStrokePaint)

        canvas.drawText(stepBadge, tooltipRect.left + dp(16f), tooltipRect.top + dp(24f), badgeTextPaint)

        canvas.save()
        canvas.translate(tooltipRect.left + dp(16f), tooltipRect.top + dp(34f))
        textLayout.draw(canvas)
        canvas.restore()

        if (showNextAction) {
            val nextW = dp(92f)
            val nextH = dp(32f)
            nextBtnRect.set(
                tooltipRect.right - dp(14f) - nextW,
                tooltipRect.bottom - dp(12f) - nextH,
                tooltipRect.right - dp(14f),
                tooltipRect.bottom - dp(12f)
            )
            canvas.drawRoundRect(nextBtnRect, dp(10f), dp(10f), chipBgPaint)
            btnTextPaint.color = Color.parseColor("#0B111E")
            val ny = nextBtnRect.centerY() - (btnTextPaint.descent() + btnTextPaint.ascent()) / 2f
            canvas.drawText("Lanjut →", nextBtnRect.centerX(), ny, btnTextPaint)
        } else {
            nextBtnRect.setEmpty()
        }

        canvas.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (visibility != View.VISIBLE) return false
        val x = event.x
        val y = event.y

        // Pass touches inside the spotlight target directly to the real widget underneath!
        val expandedTarget = RectF(
            targetRect.left - dp(4f),
            targetRect.top - dp(4f),
            targetRect.right + dp(4f),
            targetRect.bottom + dp(4f)
        )
        if (expandedTarget.contains(x, y)) {
            return false
        }

        if (event.action == MotionEvent.ACTION_UP) {
            if (skipBtnRect.contains(x, y)) {
                onSkipClicked?.invoke()
                performClick()
                return true
            }
            if (showNextAction && nextBtnRect.contains(x, y)) {
                onNextClicked?.invoke()
                performClick()
                return true
            }
        }
        // Consume stray clicks outside target & buttons so user stays focused on the highlighted step
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
