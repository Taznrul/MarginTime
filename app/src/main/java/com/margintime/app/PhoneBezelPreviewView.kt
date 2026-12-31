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
 * dan Customize MarginBar (bezel bawah + gradasi halus ke atas) dengan palet Midnight Royal Blue
 * serta proteksi penuh agar semua perhitungan posisi aman pada seluruh ukuran layar.
 */
class PhoneBezelPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class Mode { PIL_TOP, MARGINBAR_BOTTOM }

    private var mode = Mode.PIL_TOP
    private var pillConfig = PillStyleConfig()
    private var barConfig = MarginBarStyleConfig()
    private var sampleCardColor = Color.parseColor("#2B59C3")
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
        fontFeatureSettings = "tnum"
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

    private fun safeCoerce(value: Float, minVal: Float, maxVal: Float): Float {
        val hi = maxOf(minVal, maxVal)
        return value.coerceIn(minVal, hi)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= dp(40f) || h <= dp(40f)) return

        val phoneW = (w * 0.74f).coerceIn(dp(120f), dp(256f))
        val left = (w - phoneW) / 2f
        val right = left + phoneW
        val cornerR = dp(28f)

        if (mode == Mode.PIL_TOP) {
            phoneRect.set(left, dp(8f), right, h + dp(40f))
            drawPhoneShell(canvas, phoneRect, cornerR, isTop = true)

            val notchW = dp(52f)
            val notchH = dp(14f)
            val notchRect = RectF(
                phoneRect.centerX() - notchW / 2f,
                phoneRect.top + dp(6f),
                phoneRect.centerX() + notchW / 2f,
                phoneRect.top + dp(6f) + notchH
            )
            paintFill.color = Color.parseColor("#04070E")
            canvas.drawRoundRect(notchRect, dp(8f), dp(8f), paintFill)
            paintFill.color = Color.parseColor("#13203A")
            canvas.drawCircle(notchRect.centerX() + dp(12f), notchRect.centerY(), dp(3.5f), paintFill)

            val innerLeft = phoneRect.left + dp(12f)
            val innerRight = phoneRect.right - dp(12f)
            val innerW = (innerRight - innerLeft).coerceAtLeast(dp(60f))

            val pillW = safeCoerce(
                innerW * (0.28f + (pillConfig.lengthValue / 100f) * 0.62f),
                dp(52f),
                innerW
            )
            val pillH = dp(18f + (pillConfig.widthValue / 100f) * 20f)

            val baseX = when (pillConfig.position) {
                PillStyleConfig.POS_LEFT -> innerLeft
                PillStyleConfig.POS_CENTER -> phoneRect.centerX() - pillW / 2f
                else -> innerRight - pillW
            }
            val px = safeCoerce(baseX + dp(pillConfig.offsetX * 0.5f), innerLeft, innerRight - pillW)
            val py = safeCoerce(
                phoneRect.top + dp(28f) + dp(pillConfig.offsetY * 0.5f),
                phoneRect.top + dp(12f),
                h - dp(44f)
            )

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
                PillStyleConfig.CONTENT_DURATION -> sampleDuration
                PillStyleConfig.CONTENT_REMAINING -> "-$sampleRemaining"
                PillStyleConfig.CONTENT_BOTH -> "$sampleDuration · -$sampleRemaining"
                else -> "$sampleTitle · $sampleRemaining"
            }
            paintText.color = pillConfig.textColor
            paintText.textSize = sp(pillConfig.fontSizeSp.toFloat().coerceIn(8f, 13f))
            val clippedText = ellipsizeToWidth(text, paintText, (overlayRect.width() - dp(12f)).coerceAtLeast(dp(20f)))
            val ty = overlayRect.centerY() - (paintText.descent() + paintText.ascent()) / 2f
            canvas.drawText(clippedText, overlayRect.centerX(), ty, paintText)

            // Smooth bottom Aurora fade to 0% alpha (ZERO hard cut-off!)
            paintFill.shader = LinearGradient(
                0f, h * 0.50f, 0f, h,
                intArrayOf(Color.TRANSPARENT, Color.parseColor("#B00D1832"), Color.parseColor("#FF060A13")),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, h * 0.50f, w, h, paintFill)
            paintFill.shader = null
        } else {
            phoneRect.set(left, -dp(40f), right, h - dp(10f))
            drawPhoneShell(canvas, phoneRect, cornerR, isTop = false)

            // Smooth upward fade to 0% alpha at top of bottom bezel
            paintFill.shader = LinearGradient(
                0f, 0f, 0f, h * 0.46f,
                intArrayOf(Color.parseColor("#FF060A13"), Color.parseColor("#A8060A13"), Color.TRANSPARENT),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h * 0.46f, paintFill)
            paintFill.shader = null

            val innerLeft = phoneRect.left + dp(8f)
            val innerRight = phoneRect.right - dp(8f)
            val innerW = (innerRight - innerLeft).coerceAtLeast(dp(80f))

            val isFloating = barConfig.model == MarginBarStyleConfig.MODEL_FLOATING
            val barW = if (isFloating) {
                safeCoerce(
                    innerW * (0.45f + (barConfig.lengthValue / 100f) * 0.50f),
                    dp(76f),
                    (innerW - dp(8f)).coerceAtLeast(dp(76f))
                )
            } else {
                innerW
            }
            val barH = dp(20f + (barConfig.widthValue / 100f) * 16f)
            val bx = safeCoerce(
                phoneRect.centerX() - barW / 2f + dp(barConfig.offsetX * 0.4f),
                innerLeft,
                innerRight - barW
            )
            val by = safeCoerce(
                phoneRect.bottom - dp(18f) - barH - dp(barConfig.offsetY * 0.4f),
                dp(18f),
                phoneRect.bottom - barH - dp(8f)
            )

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
            paintText.color = Color.parseColor("#EFF4FF")
            paintText.textSize = sp(11f)
            val clippedText = ellipsizeToWidth(text, paintText, (overlayRect.width() - dp(16f)).coerceAtLeast(dp(24f)))
            val ty = overlayRect.centerY() - (paintText.descent() + paintText.ascent()) / 2f
            canvas.drawText(clippedText, overlayRect.centerX(), ty, paintText)

            paintFill.color = Color.argb(95, 239, 244, 255)
            canvas.drawRoundRect(
                RectF(phoneRect.centerX() - dp(32f), phoneRect.bottom - dp(8f), phoneRect.centerX() + dp(32f), phoneRect.bottom - dp(5f)),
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
            intArrayOf(Color.parseColor("#0D1526"), Color.parseColor("#04070E")),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(rect, paintFill)
        paintFill.shader = null

        paintFill.color = Color.argb(18, 239, 244, 255)
        val mockTop = if (isTop) rect.top + dp(58f) else rect.bottom - dp(92f)
        canvas.drawRoundRect(RectF(rect.left + dp(16f), mockTop, rect.right - dp(16f), mockTop + dp(22f)), dp(8f), dp(8f), paintFill)
        canvas.drawRoundRect(RectF(rect.left + dp(16f), mockTop + dp(30f), rect.right - dp(48f), mockTop + dp(44f)), dp(6f), dp(6f), paintFill)

        canvas.restore()

        paintStroke.strokeWidth = dp(2f)
        paintStroke.color = Color.parseColor("#1C3461")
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
            paintStroke.strokeWidth = dp(3f)
            paintStroke.color = Color.argb(72, Color.red(resolved1), Color.green(resolved1), Color.blue(resolved1))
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

        paintStroke.strokeWidth = dp(1f)
        paintStroke.color = Color.argb(if (glow) 180 else 75, 239, 244, 255)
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
