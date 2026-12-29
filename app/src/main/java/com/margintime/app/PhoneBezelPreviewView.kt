package com.margintime.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * Preview mockup bezel HP (< 1/2 tinggi HP) untuk Customize PIL (bezel atas + notch)
 * dan Customize MarginBar (bezel bawah + gradasi halus ke atas).
 */
class PhoneBezelPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class Mode { PIL_TOP, MARGINBAR_BOTTOM }

    private var mode = Mode.PIL_TOP
    private var pillConfig = PillStyleConfig()
    private var barConfig = MarginBarStyleConfig()
    private var sampleCardColor = Color.parseColor("#2563EB")
    private var sampleTitle = "Deep Work Kotlin"
    private var sampleDuration = "1j"
    private var sampleRemaining = "28m"

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private fun sp(v: Float) = v * resources.displayMetrics.scaledDensity

    private val paintFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val paintText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val phoneRect = RectF()
    private val overlayRect = RectF()
    private val clipPath = Path()

    fun setPillPreview(config: PillStyleConfig, cardColor: Int, title: String) {
        mode = Mode.PIL_TOP
        pillConfig = config
        sampleCardColor = cardColor
        sampleTitle = title
        invalidate()
    }

    fun setMarginBarPreview(config: MarginBarStyleConfig, cardColor: Int, title: String) {
        mode = Mode.MARGINBAR_BOTTOM
        barConfig = config
        sampleCardColor = cardColor
        sampleTitle = title
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val phoneW = (w * 0.72f).coerceAtMost(dp(250f))
        val left = (w - phoneW) / 2f
        val right = left + phoneW
        val cornerR = dp(28f)

        if (mode == Mode.PIL_TOP) {
            // Top < 1/2 phone frame
            phoneRect.set(left, dp(8f), right, h + dp(40f))
            drawPhoneShell(canvas, phoneRect, cornerR, isTop = true)

            // Camera notch / lens at top center
            val notchW = dp(52f)
            val notchH = dp(14f)
            val notchRect = RectF(
                phoneRect.centerX() - notchW / 2f,
                phoneRect.top + dp(6f),
                phoneRect.centerX() + notchW / 2f,
                phoneRect.top + dp(6f) + notchH
            )
            paintFill.color = Color.parseColor("#05070A")
            canvas.drawRoundRect(notchRect, dp(8f), dp(8f), paintFill)
            paintFill.color = Color.parseColor("#1E293B")
            canvas.drawCircle(notchRect.centerX() + dp(12f), notchRect.centerY(), dp(3.5f), paintFill)

            // Draw customized PIL inside phone
            val innerLeft = phoneRect.left + dp(12f)
            val innerRight = phoneRect.right - dp(12f)
            val innerW = innerRight - innerLeft

            val pillW = (innerW * (0.28f + (pillConfig.lengthValue / 100f) * 0.62f))
                .coerceIn(dp(56f), innerW)
            val pillH = dp(18f + (pillConfig.widthValue / 100f) * 20f)

            val baseX = when (pillConfig.position) {
                PillStyleConfig.POS_LEFT -> innerLeft
                PillStyleConfig.POS_CENTER -> phoneRect.centerX() - pillW / 2f
                else -> innerRight - pillW
            }
            val px = (baseX + dp(pillConfig.offsetX * 0.5f)).coerceIn(innerLeft, innerRight - pillW)
            val py = (phoneRect.top + dp(28f) + dp(pillConfig.offsetY * 0.5f))
                .coerceIn(phoneRect.top + dp(12f), h - dp(44f))

            overlayRect.set(px, py, px + pillW, py + pillH)
            drawOverlayShape(
                canvas = canvas,
                rect = overlayRect,
                colorMode = pillConfig.colorMode,
                c1 = pillConfig.color1,
                c2 = pillConfig.color2,
                transparency = pillConfig.transparencyPercent,
                cornerDp = pillConfig.cornerRadiusDp.toFloat(),
                glow = pillConfig.neonBorder
            )

            val text = when (pillConfig.contentMode) {
                PillStyleConfig.CONTENT_DURATION -> "⏱ $sampleDuration"
                PillStyleConfig.CONTENT_REMAINING -> "-$sampleRemaining"
                PillStyleConfig.CONTENT_BOTH -> "$sampleDuration · -$sampleRemaining"
                else -> "$sampleTitle · $sampleRemaining"
            }
            paintText.color = pillConfig.textColor
            paintText.textSize = sp(pillConfig.fontSizeSp.toFloat().coerceIn(8f, 13f))
            val clippedText = ellipsizeToWidth(text, paintText, overlayRect.width() - dp(12f))
            val ty = overlayRect.centerY() - (paintText.descent() + paintText.ascent()) / 2f
            canvas.drawText(clippedText, overlayRect.centerX(), ty, paintText)

            // Bottom Aurora fade mask covering lower edge
            paintFill.shader = LinearGradient(
                0f, h * 0.56f, 0f, h,
                intArrayOf(Color.TRANSPARENT, Color.parseColor("#CC0F1D32"), Color.parseColor("#FF121212")),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, h * 0.56f, w, h, paintFill)
            paintFill.shader = null
        } else {
            // Bottom < 1/2 phone frame with smooth upward fade
            phoneRect.set(left, -dp(40f), right, h - dp(12f))
            drawPhoneShell(canvas, phoneRect, cornerR, isTop = false)

            // Smooth upward fade at top of bezel preview
            paintFill.shader = LinearGradient(
                0f, 0f, 0f, h * 0.42f,
                intArrayOf(Color.parseColor("#FF121212"), Color.parseColor("#B0121212"), Color.TRANSPARENT),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h * 0.42f, paintFill)
            paintFill.shader = null

            val innerLeft = phoneRect.left + dp(8f)
            val innerRight = phoneRect.right - dp(8f)
            val innerW = innerRight - innerLeft

            val isFloating = barConfig.model == MarginBarStyleConfig.MODEL_FLOATING
            val barW = if (isFloating) {
                (innerW * (0.45f + (barConfig.lengthValue / 100f) * 0.50f)).coerceIn(dp(90f), innerW - dp(8f))
            } else {
                innerW
            }
            val barH = dp(20f + (barConfig.widthValue / 100f) * 18f)
            val bx = (phoneRect.centerX() - barW / 2f + dp(barConfig.offsetX * 0.4f))
                .coerceIn(innerLeft, innerRight - barW)
            val by = (phoneRect.bottom - dp(18f) - barH - dp(barConfig.offsetY * 0.4f))
                .coerceIn(dp(18f), phoneRect.bottom - barH - dp(8f))

            overlayRect.set(bx, by, bx + barW, by + barH)
            drawOverlayShape(
                canvas = canvas,
                rect = overlayRect,
                colorMode = barConfig.colorMode,
                c1 = barConfig.color1,
                c2 = barConfig.color2,
                transparency = barConfig.transparencyPercent,
                cornerDp = if (isFloating) barConfig.cornerRadiusDp.toFloat() else 6f,
                glow = barConfig.glowShadow
            )

            val text = if (barConfig.contentMode == MarginBarStyleConfig.CONTENT_TITLE_ONLY) {
                sampleTitle
            } else {
                "$sampleTitle · -$sampleRemaining"
            }
            paintText.color = Color.WHITE
            paintText.textSize = sp(11f)
            val clippedText = ellipsizeToWidth(text, paintText, overlayRect.width() - dp(16f))
            val ty = overlayRect.centerY() - (paintText.descent() + paintText.ascent()) / 2f
            canvas.drawText(clippedText, overlayRect.centerX(), ty, paintText)

            // Gesture nav pill bar at very bottom of phone bezel
            paintFill.color = Color.argb(120, 255, 255, 255)
            canvas.drawRoundRect(
                RectF(phoneRect.centerX() - dp(34f), phoneRect.bottom - dp(8f), phoneRect.centerX() + dp(34f), phoneRect.bottom - dp(5f)),
                dp(2f), dp(2f), paintFill
            )
        }
    }

    private fun drawPhoneShell(canvas: Canvas, rect: RectF, cornerR: Float, isTop: Boolean) {
        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(rect, cornerR, cornerR, Path.Direction.CW)
        canvas.clipPath(clipPath)

        paintFill.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(Color.parseColor("#181F2C"), Color.parseColor("#0D1117")),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(rect, paintFill)
        paintFill.shader = null

        // Subtle wallpaper mock lines
        paintFill.color = Color.argb(26, 255, 255, 255)
        val mockTop = if (isTop) rect.top + dp(62f) else rect.bottom - dp(95f)
        canvas.drawRoundRect(RectF(rect.left + dp(18f), mockTop, rect.right - dp(18f), mockTop + dp(24f)), dp(8f), dp(8f), paintFill)
        canvas.drawRoundRect(RectF(rect.left + dp(18f), mockTop + dp(32f), rect.right - dp(50f), mockTop + dp(46f)), dp(6f), dp(6f), paintFill)

        canvas.restore()

        paintStroke.strokeWidth = dp(2.4f)
        paintStroke.color = Color.parseColor("#475569")
        canvas.drawRoundRect(rect, cornerR, cornerR, paintStroke)
    }

    private fun drawOverlayShape(
        canvas: Canvas,
        rect: RectF,
        colorMode: String,
        c1: Int,
        c2: Int,
        transparency: Int,
        cornerDp: Float,
        glow: Boolean
    ) {
        val alpha = (transparency * 255 / 100).coerceIn(60, 255)
        val r = dp(cornerDp).coerceAtMost(rect.height() / 2f)

        val resolved1 = if (colorMode == PillStyleConfig.COLOR_CARD) sampleCardColor else c1
        val resolved2 = if (colorMode == PillStyleConfig.COLOR_CARD) sampleCardColor else c2

        if (glow) {
            paintStroke.strokeWidth = dp(3.5f)
            paintStroke.color = Color.argb(85, Color.red(resolved1), Color.green(resolved1), Color.blue(resolved1))
            canvas.drawRoundRect(
                RectF(rect.left - dp(1.5f), rect.top - dp(1.5f), rect.right + dp(1.5f), rect.bottom + dp(1.5f)),
                r + dp(1.5f), r + dp(1.5f), paintStroke
            )
        }

        if (colorMode == PillStyleConfig.COLOR_GRADIENT) {
            paintFill.shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                Color.argb(alpha, Color.red(resolved1), Color.green(resolved1), Color.blue(resolved1)),
                Color.argb(alpha, Color.red(resolved2), Color.green(resolved2), Color.blue(resolved2)),
                Shader.TileMode.CLAMP
            )
        } else {
            paintFill.shader = null
            paintFill.color = Color.argb(alpha, Color.red(resolved1), Color.green(resolved1), Color.blue(resolved1))
        }
        canvas.drawRoundRect(rect, r, r, paintFill)
        paintFill.shader = null

        paintStroke.strokeWidth = dp(1.2f)
        paintStroke.color = Color.argb(if (glow) 210 else 110, 255, 255, 255)
        canvas.drawRoundRect(rect, r, r, paintStroke)
    }

    private fun ellipsizeToWidth(text: String, paint: Paint, maxW: Float): String {
        if (paint.measureText(text) <= maxW) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxW) {
            end--
        }
        return text.substring(0, end) + "…"
    }
}
