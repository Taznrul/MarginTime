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
 * Kartu jadwal gaya payment dengan 5 template gradient, Transparansi, Efek Glass 3D,
 * Corner Radius, Border/Glow, Box Time (ikon jam garis 1.4dp + tabular numerals),
 * dan aturan 3 status warna (Past abu-abu, Current 100%, Upcoming redup ~62% solid).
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
    private val clockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { isFakeBoldText = true }
    private val descPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val boxTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
        fontFeatureSettings = "tnum"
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

        // 2. Efek Glass 3D (inner depth shadow + crisp diagonal specular glass highlight)
        if (styleConfig.glass3d) {
            glassPaint.shader = LinearGradient(
                cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                intArrayOf(
                    Color.argb(34, 255, 255, 255),
                    Color.TRANSPARENT,
                    Color.argb(70, 0, 0, 0)
                ),
                floatArrayOf(0f, 0.46f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(cardRect, glassPaint)

            sheenPath.reset()
            sheenPath.moveTo(cardRect.left - dp(8f), cardRect.top)
            sheenPath.lineTo(cardRect.left + cardRect.width() * 0.48f, cardRect.top)
            sheenPath.lineTo(cardRect.left + cardRect.width() * 0.16f, cardRect.bottom)
            sheenPath.lineTo(cardRect.left - dp(8f), cardRect.bottom)
            sheenPath.close()

            glassPaint.shader = LinearGradient(
                cardRect.left, cardRect.top,
                cardRect.left + cardRect.width() * 0.42f, cardRect.bottom,
                intArrayOf(
                    Color.argb(58, 255, 255, 255),
                    Color.argb(14, 255, 255, 255),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(sheenPath, glassPaint)
            glassPaint.shader = null

            strokePaint.strokeWidth = dp(1.2f)
            strokePaint.color = Color.argb(96, 255, 255, 255)
            canvas.drawLine(cardRect.left + corner * 0.5f, cardRect.top + dp(1f), cardRect.right - corner * 0.5f, cardRect.top + dp(1f), strokePaint)
        }

        // 3. Top-Right Box Time (nested radius + crisp drawn clock icon + tabular numerals)
        val showBox = styleConfig.showDuration || styleConfig.showNextCountdown
        val boxW = dp(84f)
        val boxH = dp(48f)
        if (showBox) {
            boxRect.set(
                cardRect.right - dp(16f) - boxW,
                cardRect.top + dp(16f),
                cardRect.right - dp(16f),
                cardRect.top + dp(16f) + boxH
            )
            val nestedBoxR = (corner - dp(8f)).coerceIn(dp(8f), dp(12f))
            boxPaint.color = if (status == CardStatus.PAST) {
                Color.argb(120, 18, 19, 22)
            } else {
                Color.argb(118, 8, 10, 14)
            }
            canvas.drawRoundRect(boxRect, nestedBoxR, nestedBoxR, boxPaint)

            strokePaint.strokeWidth = dp(1f)
            strokePaint.color = Color.argb(52, 255, 255, 255)
            canvas.drawRoundRect(boxRect, nestedBoxR, nestedBoxR, strokePaint)

            val boxFontColor = if (status == CardStatus.PAST) {
                Color.parseColor("#D4D4D8")
            } else {
                styleConfig.boxTimeTextColor
            }
            boxTextPaint.color = boxFontColor

            if (styleConfig.showDuration) {
                boxTextPaint.textSize = sp(12f)
                val row1Y = boxRect.top + dp(20f)
                if (styleConfig.showClockIcon) {
                    val textW = boxTextPaint.measureText(durationLabel)
                    val iconR = dp(4.5f)
                    val totalW = iconR * 2f + dp(5f) + textW
                    val startX = boxRect.centerX() - totalW / 2f
                    val iconCx = startX + iconR
                    val iconCy = row1Y - dp(4f)
                    clockPaint.color = boxFontColor
                    clockPaint.strokeWidth = dp(1.3f)
                    canvas.drawCircle(iconCx, iconCy, iconR, clockPaint)
                    canvas.drawLine(iconCx, iconCy, iconCx, iconCy - iconR * 0.55f, clockPaint)
                    canvas.drawLine(iconCx, iconCy, iconCx + iconR * 0.45f, iconCy + iconR * 0.15f, clockPaint)

                    boxTextPaint.textAlign = Paint.Align.LEFT
                    canvas.drawText(durationLabel, startX + iconR * 2f + dp(5f), row1Y, boxTextPaint)
                    boxTextPaint.textAlign = Paint.Align.CENTER
                } else {
                    canvas.drawText(durationLabel, boxRect.centerX(), row1Y, boxTextPaint)
                }
            }
            if (styleConfig.showNextCountdown) {
                boxTextPaint.textSize = sp(10.5f)
                boxTextPaint.color = withAlpha(boxFontColor, 205)
                canvas.drawText(subTimeLabel, boxRect.centerX(), boxRect.bottom - dp(10f), boxTextPaint)
            }
        }

        // 4. Typography (4dp aligned margins & balanced hierarchy)
        val primaryTextColor = resolveTextColor(c1)
        val secondaryTextColor = withAlpha(primaryTextColor, 198)

        val (titleSp, descSp) = when (styleConfig.fontSizeMode) {
            CardStyleConfig.FONT_SMALL -> 16f to 12f
            CardStyleConfig.FONT_LARGE -> 22f to 14f
            else -> 19f to 13f
        }

        val textLeft = cardRect.left + dp(16f)
        val titleMaxW = (cardRect.width() - dp(32f) - if (showBox) (boxW + dp(12f)) else 0f)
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
                cardRect.top + dp(24f) + titleLayout.height,
                cardRect.top + dp(72f)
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

        // 5. Outer Card Border
        if (styleConfig.borderWidthDp > 0) {
            strokePaint.strokeWidth = dp(styleConfig.borderWidthDp.toFloat())
            strokePaint.color = when (status) {
                CardStatus.PAST -> Color.parseColor("#3F424A")
                CardStatus.UPCOMING -> dimColor(styleConfig.borderColor, 0.45f)
                CardStatus.CURRENT -> styleConfig.borderColor
            }
            canvas.drawRoundRect(cardRect, corner, corner, strokePaint)
        }
    }

    private fun applyStatusColor(color: Int, cardStatus: CardStatus): Int {
        return when (cardStatus) {
            CardStatus.PAST -> {
                val lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)).toInt()
                val g = (44 + lum * 0.22).toInt().coerceIn(44, 100)
                Color.rgb(g, g, g + 2)
            }
            CardStatus.CURRENT -> color
            CardStatus.UPCOMING -> dimColor(color, 0.38f)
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
