package com.margintime.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.AttributeSet
import android.view.View

/**
 * Payment-style Schedule Card rendered via Canvas so Home stack & Customize Live Preview
 * match 100%: 5 gradient templates, transparency, Efek Glass 3D (inner shadow + white glass reflection
 * keeping dominant color), Corner Radius, Border/Glow, Box Time, and Past/Current/Upcoming color rules.
 */
class ScheduleCardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class CardStatus { PAST, CURRENT, UPCOMING }

    private var eventTitle: String = "Deep Work Kotlin"
    private var eventDescription: String = "Menyelesaikan arsitektur inti MarginTime v2.0"
    private var durationLabel: String = "1j"
    private var subTimeLabel: String = "next: -28m"
    private var styleConfig: CardStyleConfig = CardStyleConfig()
    private var status: CardStatus = CardStatus.CURRENT

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private fun sp(v: Float) = v * resources.displayMetrics.scaledDensity

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { isFakeBoldText = true }
    private val descPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val boxTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val cardRect = RectF()
    private val boxRect = RectF()
    private val clipPath = Path()
    private val sheenPath = Path()

    fun bind(
        title: String,
        description: String,
        duration: String,
        subTime: String,
        style: CardStyleConfig,
        cardStatus: CardStatus
    ) {
        eventTitle = title
        eventDescription = description
        durationLabel = duration
        subTimeLabel = subTime
        styleConfig = style
        status = cardStatus
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val pad = dp(4f)
        cardRect.set(pad, pad, w - pad, h - pad)
        val corner = dp(styleConfig.cornerRadiusDp.toFloat())

        // Resolve status-adjusted base colors:
        // - PAST: smooth monochrome grayscale (gray/white/black harmony)
        // - CURRENT: 100% original vibrant custom color
        // - UPCOMING: NOT gray, original color dimmed by ~62% with 100% alpha!
        val effectiveAlpha = if (status == CardStatus.UPCOMING) {
            255
        } else {
            (styleConfig.transparencyPercent * 255 / 100).coerceIn(50, 255)
        }

        val c1 = applyStatusColor(
            if (styleConfig.colorMode == CardStyleConfig.MODE_GRADIENT) styleConfig.gradColor1 else styleConfig.flatColor,
            status
        )
        val c2 = applyStatusColor(
            if (styleConfig.colorMode == CardStyleConfig.MODE_GRADIENT) styleConfig.gradColor2 else styleConfig.flatColor,
            status
        )

        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(cardRect, corner, corner, Path.Direction.CW)
        canvas.clipPath(clipPath)

        // 1. Background Fill (Flat or 5 Gradient Templates)
        if (styleConfig.colorMode == CardStyleConfig.MODE_GRADIENT) {
            val a1 = withAlpha(c1, effectiveAlpha)
            val a2 = withAlpha(c2, effectiveAlpha)
            fillPaint.shader = when (styleConfig.gradStyle) {
                0 -> LinearGradient(cardRect.left, cardRect.centerY(), cardRect.right, cardRect.centerY(), a1, a2, Shader.TileMode.CLAMP)
                1 -> LinearGradient(cardRect.centerX(), cardRect.top, cardRect.centerX(), cardRect.bottom, a1, a2, Shader.TileMode.CLAMP)
                2 -> LinearGradient(cardRect.left, cardRect.top, cardRect.right, cardRect.bottom, a1, a2, Shader.TileMode.CLAMP)
                3 -> LinearGradient(cardRect.right, cardRect.top, cardRect.left, cardRect.bottom, a1, a2, Shader.TileMode.CLAMP)
                else -> RadialGradient(
                    cardRect.centerX(), cardRect.centerY(),
                    maxOf(cardRect.width(), cardRect.height()) * 0.72f,
                    a1, a2, Shader.TileMode.CLAMP
                )
            }
        } else {
            fillPaint.shader = null
            fillPaint.color = withAlpha(c1, effectiveAlpha)
        }
        canvas.drawRect(cardRect, fillPaint)
        fillPaint.shader = null

        // 2. Efek Glass 3D (inner depth shadow + crisp diagonal glossy white glass reflection
        //    WITHOUT removing dominant color)
        if (styleConfig.glass3d) {
            // Subtle bottom-right depth inner shadow
            glassPaint.shader = LinearGradient(
                cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                intArrayOf(
                    Color.argb(36, 255, 255, 255),
                    Color.TRANSPARENT,
                    Color.argb(72, 0, 0, 0)
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(cardRect, glassPaint)

            // Diagonal white specular glass sheen ribbon
            sheenPath.reset()
            sheenPath.moveTo(cardRect.left - dp(10f), cardRect.top)
            sheenPath.lineTo(cardRect.left + cardRect.width() * 0.52f, cardRect.top)
            sheenPath.lineTo(cardRect.left + cardRect.width() * 0.18f, cardRect.bottom)
            sheenPath.lineTo(cardRect.left - dp(10f), cardRect.bottom)
            sheenPath.close()

            glassPaint.shader = LinearGradient(
                cardRect.left, cardRect.top,
                cardRect.left + cardRect.width() * 0.45f, cardRect.bottom,
                intArrayOf(
                    Color.argb(66, 255, 255, 255),
                    Color.argb(18, 255, 255, 255),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(sheenPath, glassPaint)
            glassPaint.shader = null

            // Top thin specular white highlight line
            strokePaint.strokeWidth = dp(1.5f)
            strokePaint.color = Color.argb(105, 255, 255, 255)
            canvas.drawLine(cardRect.left + corner * 0.5f, cardRect.top + dp(1.2f), cardRect.right - corner * 0.5f, cardRect.top + dp(1.2f), strokePaint)
        }

        // 3. Top-Right Box Time
        val showBox = styleConfig.showDuration || styleConfig.showNextCountdown
        val boxW = dp(82f)
        val boxH = dp(48f)
        if (showBox) {
            boxRect.set(
                cardRect.right - dp(14f) - boxW,
                cardRect.top + dp(14f),
                cardRect.right - dp(14f),
                cardRect.top + dp(14f) + boxH
            )
            boxPaint.color = if (status == CardStatus.PAST) {
                Color.argb(115, 24, 24, 27)
            } else {
                Color.argb(115, 0, 0, 0)
            }
            canvas.drawRoundRect(boxRect, dp(12f), dp(12f), boxPaint)

            strokePaint.strokeWidth = dp(1f)
            strokePaint.color = Color.argb(75, 255, 255, 255)
            canvas.drawRoundRect(boxRect, dp(12f), dp(12f), strokePaint)

            val boxFontColor = if (status == CardStatus.PAST) {
                Color.parseColor("#D4D4D8")
            } else {
                styleConfig.boxTimeTextColor
            }
            boxTextPaint.color = boxFontColor

            if (styleConfig.showDuration) {
                boxTextPaint.textSize = sp(12f)
                val row1 = if (styleConfig.showClockIcon) "⏱ $durationLabel" else durationLabel
                canvas.drawText(row1, boxRect.centerX(), boxRect.top + dp(20f), boxTextPaint)
            }
            if (styleConfig.showNextCountdown) {
                boxTextPaint.textSize = sp(10.5f)
                boxTextPaint.color = withAlpha(boxFontColor, 215)
                canvas.drawText(subTimeLabel, boxRect.centerX(), boxRect.bottom - dp(10f), boxTextPaint)
            }
        }

        // 4. Typography (Title & optional Description)
        val primaryTextColor = resolveTextColor(c1)
        val secondaryTextColor = withAlpha(primaryTextColor, 200)

        val (titleSp, descSp) = when (styleConfig.fontSizeMode) {
            CardStyleConfig.FONT_SMALL -> 17f to 11.5f
            CardStyleConfig.FONT_LARGE -> 24f to 14.5f
            else -> 20f to 13f
        }

        val textLeft = cardRect.left + dp(16f)
        val titleMaxW = (cardRect.width() - dp(32f) - if (showBox) (boxW + dp(10f)) else 0f)
            .toInt().coerceAtLeast(dp(80f).toInt())

        titlePaint.color = primaryTextColor
        titlePaint.textSize = sp(titleSp)

        val titleLayout = StaticLayout.Builder
            .obtain(eventTitle, 0, eventTitle.length, titlePaint, titleMaxW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .build()

        canvas.save()
        canvas.translate(textLeft, cardRect.top + dp(16f))
        titleLayout.draw(canvas)
        canvas.restore()

        if (styleConfig.showDescription && eventDescription.isNotBlank()) {
            val descMaxW = (cardRect.width() - dp(32f)).toInt().coerceAtLeast(dp(80f).toInt())
            descPaint.color = secondaryTextColor
            descPaint.textSize = sp(descSp)

            val descTop = maxOf(
                cardRect.top + dp(22f) + titleLayout.height,
                cardRect.top + dp(68f)
            )
            if (descTop < cardRect.bottom - dp(16f)) {
                val descLayout = StaticLayout.Builder
                    .obtain(eventDescription, 0, eventDescription.length, descPaint, descMaxW)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setMaxLines(3)
                    .build()
                canvas.save()
                canvas.translate(textLeft, descTop)
                descLayout.draw(canvas)
                canvas.restore()
            }
        }

        canvas.restore()

        // 5. Outer Card Border & Glow
        if (styleConfig.borderWidthDp > 0) {
            strokePaint.strokeWidth = dp(styleConfig.borderWidthDp.toFloat())
            strokePaint.color = when (status) {
                CardStatus.PAST -> Color.parseColor("#52525B")
                CardStatus.UPCOMING -> dimColor(styleConfig.borderColor, 0.45f)
                CardStatus.CURRENT -> styleConfig.borderColor
            }
            canvas.drawRoundRect(cardRect, corner, corner, strokePaint)
        }
    }

    private fun applyStatusColor(color: Int, cardStatus: CardStatus): Int {
        return when (cardStatus) {
            CardStatus.PAST -> {
                // Smooth monochrome gray harmony
                val lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)).toInt()
                val g = (48 + lum * 0.24).toInt().coerceIn(48, 108)
                Color.rgb(g, g, g + 3)
            }
            CardStatus.CURRENT -> color
            CardStatus.UPCOMING -> dimColor(color, 0.38f) // ~62% dimmer (within 50-80% dimmed rule), 100% opaque
        }
    }

    private fun dimColor(color: Int, brightnessScale: Float): Int {
        return Color.rgb(
            (Color.red(color) * brightnessScale).toInt().coerceIn(0, 255),
            (Color.green(color) * brightnessScale).toInt().coerceIn(0, 255),
            (Color.blue(color) * brightnessScale).toInt().coerceIn(0, 255)
        )
    }

    private fun resolveTextColor(bgColor: Int): Int {
        if (status == CardStatus.PAST) return Color.parseColor("#E4E4E7")
        return when (styleConfig.textColorMode) {
            CardStyleConfig.TEXT_WHITE -> Color.WHITE
            CardStyleConfig.TEXT_BLACK -> Color.parseColor("#0F172A")
            else -> {
                val lum = (0.299 * Color.red(bgColor) + 0.587 * Color.green(bgColor) + 0.114 * Color.blue(bgColor))
                if (lum > 165) Color.parseColor("#0F172A") else Color.WHITE
            }
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
