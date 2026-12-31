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
 * Kartu Jadwal Gaya Payment v2.1:
 * - Tinggi otomatis memanjang mengikuti panjang teks deskripsi (tidak pernah terpotong!),
 *   namun tetap tinggi minimum normal (178dp) bila deskripsi pendek.
 * - Smooth Ambient Glow sesuai warna kartu untuk kartu aktif tengah (memudar ke 0% alpha tanpa potong).
 * - 3 status warna:
 *   1. PAST (atas) = abu-abu smooth harmonis
 *   2. CURRENT (tengah) = 100% warna penuh + ambient glow
 *   3. UPCOMING (bawah) = tetap warna asli, saturasi dikurangi 32% (20%-40%), transparansi 100%
 * - Efek Glass 3D, 5 template gradient, Box Time dengan ikon jam vektor & angka tabular (tnum).
 */
class ScheduleCardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class CardStatus { PAST, CURRENT, UPCOMING }

    private var eventTitle: String = "Deep Work Kotlin"
    private var eventDescription: String = "Menyelesaikan arsitektur inti MarginTime v2.1"
    private var durationLabel: String = "1j"
    private var subTimeLabel: String = "next: -28m"
    private var styleConfig: CardStyleConfig = CardStyleConfig()
    private var status: CardStatus = CardStatus.CURRENT
    private var showAmbientGlow: Boolean = true

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private fun sp(v: Float) = v * resources.displayMetrics.scaledDensity

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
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

    private val haloInsetPx: Float get() = dp(12f)
    private val minCardBodyHeightPx: Float get() = dp(164f)

    fun bind(
        title: String,
        description: String,
        duration: String,
        subTime: String,
        style: CardStyleConfig,
        cardStatus: CardStatus,
        ambientGlow: Boolean = (cardStatus == CardStatus.CURRENT)
    ) {
        eventTitle = title
        eventDescription = description
        durationLabel = duration
        subTimeLabel = subTime
        styleConfig = style
        status = cardStatus
        showAmbientGlow = ambientGlow
        requestLayout()
        invalidate()
    }

    fun setCenterAmbientGlow(enabled: Boolean) {
        if (showAmbientGlow != enabled) {
            showAmbientGlow = enabled
            invalidate()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val widthMode = MeasureSpec.getMode(widthMeasureSpec)
        val widthSize = MeasureSpec.getSize(widthMeasureSpec)
        val measuredW = if (widthMode == MeasureSpec.UNSPECIFIED) {
            (320 * density).toInt()
        } else {
            widthSize
        }

        val innerCardW = (measuredW - haloInsetPx * 2f).coerceAtLeast(dp(160f))
        val showBox = styleConfig.showDuration || styleConfig.showNextCountdown
        val boxW = dp(86f)

        val (titleSp, descSp) = resolveFontSizes()
        titlePaint.textSize = sp(titleSp)
        descPaint.textSize = sp(descSp)

        val titleMaxW = (innerCardW - dp(36f) - if (showBox) (boxW + dp(12f)) else 0f)
            .toInt().coerceAtLeast(dp(80f).toInt())

        val titleLayout = StaticLayout.Builder
            .obtain(eventTitle, 0, eventTitle.length, titlePaint, titleMaxW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .build()

        var contentBottomY = maxOf(dp(18f) + titleLayout.height, dp(72f))

        if (styleConfig.showDescription && eventDescription.isNotBlank()) {
            val descMaxW = (innerCardW - dp(36f)).toInt().coerceAtLeast(dp(80f).toInt())
            val descLayout = StaticLayout.Builder
                .obtain(eventDescription, 0, eventDescription.length, descPaint, descMaxW)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(dp(3f), 1f)
                .setMaxLines(14)
                .build()
            contentBottomY += dp(10f) + descLayout.height
        }

        val desiredCardBodyH = maxOf(minCardBodyHeightPx, contentBottomY + dp(22f))
        val desiredTotalH = (desiredCardBodyH + haloInsetPx * 2f).toInt()

        val finalH = resolveSize(desiredTotalH, heightMeasureSpec)
        setMeasuredDimension(measuredW, finalH)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val pad = haloInsetPx
        cardRect.set(pad, pad, w - pad, h - pad)
        val corner = dp(styleConfig.cornerRadiusDp.toFloat())

        val effectiveAlpha = if (status == CardStatus.UPCOMING) {
            255
        } else {
            (styleConfig.transparencyPercent * 255 / 100).coerceIn(55, 255)
        }

        val rawC1 = if (styleConfig.colorMode == CardStyleConfig.MODE_GRADIENT) styleConfig.gradColor1 else styleConfig.flatColor
        val rawC2 = if (styleConfig.colorMode == CardStyleConfig.MODE_GRADIENT) styleConfig.gradColor2 else styleConfig.flatColor
        val c1 = applyStatusColor(rawC1, status)
        val c2 = applyStatusColor(rawC2, status)

        // 0. Smooth Ambient Glow matching card color (ONLY on center active card, fades to 0% alpha!)
        if (showAmbientGlow && status == CardStatus.CURRENT) {
            val glowColor = rawC1
            val r = Color.red(glowColor)
            val g = Color.green(glowColor)
            val b = Color.blue(glowColor)
            val cx = cardRect.centerX()
            val cy = cardRect.centerY()
            val radX = w * 0.52f
            val radY = h * 0.52f
            canvas.save()
            canvas.scale(1f, (radY / radX.coerceAtLeast(1f)), cx, cy)
            glowPaint.shader = RadialGradient(
                cx, cy, radX.coerceAtLeast(1f),
                intArrayOf(
                    Color.argb(92, r, g, b),
                    Color.argb(38, r, g, b),
                    Color.argb(0, r, g, b)
                ),
                floatArrayOf(0.45f, 0.78f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, radX, glowPaint)
            glowPaint.shader = null
            canvas.restore()
        }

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

        // 2. Efek Glass 3D (inner shadow + diagonal white specular sheen keeping dominant color)
        if (styleConfig.glass3d) {
            glassPaint.shader = LinearGradient(
                cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                intArrayOf(
                    Color.argb(34, 255, 255, 255),
                    Color.TRANSPARENT,
                    Color.argb(68, 0, 0, 0)
                ),
                floatArrayOf(0f, 0.46f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(cardRect, glassPaint)

            sheenPath.reset()
            sheenPath.moveTo(cardRect.left - dp(10f), cardRect.top)
            sheenPath.lineTo(cardRect.left + cardRect.width() * 0.48f, cardRect.top)
            sheenPath.lineTo(cardRect.left + cardRect.width() * 0.16f, cardRect.bottom)
            sheenPath.lineTo(cardRect.left - dp(10f), cardRect.bottom)
            sheenPath.close()

            glassPaint.shader = LinearGradient(
                cardRect.left, cardRect.top,
                cardRect.left + cardRect.width() * 0.42f, cardRect.bottom,
                intArrayOf(
                    Color.argb(56, 255, 255, 255),
                    Color.argb(14, 255, 255, 255),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(sheenPath, glassPaint)
            glassPaint.shader = null

            strokePaint.strokeWidth = dp(1.3f)
            strokePaint.color = Color.argb(98, 255, 255, 255)
            canvas.drawLine(
                cardRect.left + corner * 0.5f,
                cardRect.top + dp(1f),
                cardRect.right - corner * 0.5f,
                cardRect.top + dp(1f),
                strokePaint
            )
        }

        // 3. Top-Right Box Time (crisp geometric clock icon + tabular numerals)
        val showBox = styleConfig.showDuration || styleConfig.showNextCountdown
        val boxW = dp(86f)
        val boxH = dp(48f)
        if (showBox) {
            boxRect.set(
                cardRect.right - dp(16f) - boxW,
                cardRect.top + dp(16f),
                cardRect.right - dp(16f),
                cardRect.top + dp(16f) + boxH
            )
            val nestedR = (corner - dp(8f)).coerceIn(dp(8f), dp(12f))
            boxPaint.color = if (status == CardStatus.PAST) {
                Color.argb(122, 14, 18, 28)
            } else {
                Color.argb(120, 6, 10, 19)
            }
            canvas.drawRoundRect(boxRect, nestedR, nestedR, boxPaint)

            strokePaint.strokeWidth = dp(1f)
            strokePaint.color = Color.argb(46, 239, 244, 255)
            canvas.drawRoundRect(boxRect, nestedR, nestedR, strokePaint)

            val boxFontColor = if (status == CardStatus.PAST) {
                Color.parseColor("#CBD5E1")
            } else {
                styleConfig.boxTimeTextColor
            }
            boxTextPaint.color = boxFontColor

            if (styleConfig.showDuration) {
                boxTextPaint.textSize = sp(12f)
                val row1Y = boxRect.top + dp(20f)
                if (styleConfig.showClockIcon) {
                    val textW = boxTextPaint.measureText(durationLabel)
                    val iconR = dp(4.6f)
                    val totalW = iconR * 2f + dp(5f) + textW
                    val startX = boxRect.centerX() - totalW / 2f
                    val iconCx = startX + iconR
                    val iconCy = row1Y - dp(4f)
                    clockPaint.color = boxFontColor
                    clockPaint.strokeWidth = dp(1.4f)
                    canvas.drawCircle(iconCx, iconCy, iconR, clockPaint)
                    canvas.drawLine(iconCx, iconCy, iconCx, iconCy - iconR * 0.55f, clockPaint)
                    canvas.drawLine(iconCx, iconCy, iconCx + iconR * 0.48f, iconCy + iconR * 0.16f, clockPaint)

                    boxTextPaint.textAlign = Paint.Align.LEFT
                    canvas.drawText(durationLabel, startX + iconR * 2f + dp(5f), row1Y, boxTextPaint)
                    boxTextPaint.textAlign = Paint.Align.CENTER
                } else {
                    canvas.drawText(durationLabel, boxRect.centerX(), row1Y, boxTextPaint)
                }
            }
            if (styleConfig.showNextCountdown) {
                boxTextPaint.textSize = sp(10.5f)
                boxTextPaint.color = withAlpha(boxFontColor, 212)
                canvas.drawText(subTimeLabel, boxRect.centerX(), boxRect.bottom - dp(10f), boxTextPaint)
            }
        }

        // 4. Typography (Title & Full Unclipped Description)
        val primaryTextColor = resolveTextColor(c1)
        val secondaryTextColor = withAlpha(primaryTextColor, 204)

        val (titleSp, descSp) = resolveFontSizes()
        val textLeft = cardRect.left + dp(18f)
        val titleMaxW = (cardRect.width() - dp(36f) - if (showBox) (boxW + dp(12f)) else 0f)
            .toInt().coerceAtLeast(dp(80f).toInt())

        titlePaint.color = primaryTextColor
        titlePaint.textSize = sp(titleSp)

        val titleLayout = StaticLayout.Builder
            .obtain(eventTitle, 0, eventTitle.length, titlePaint, titleMaxW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .build()

        canvas.save()
        canvas.translate(textLeft, cardRect.top + dp(18f))
        titleLayout.draw(canvas)
        canvas.restore()

        if (styleConfig.showDescription && eventDescription.isNotBlank()) {
            val descMaxW = (cardRect.width() - dp(36f)).toInt().coerceAtLeast(dp(80f).toInt())
            descPaint.color = secondaryTextColor
            descPaint.textSize = sp(descSp)

            val descTop = maxOf(
                cardRect.top + dp(28f) + titleLayout.height,
                cardRect.top + dp(74f)
            )
            if (descTop < cardRect.bottom - dp(14f)) {
                val descLayout = StaticLayout.Builder
                    .obtain(eventDescription, 0, eventDescription.length, descPaint, descMaxW)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(dp(3f), 1f)
                    .setMaxLines(14)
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
                CardStatus.PAST -> Color.argb(65, 160, 174, 192)
                CardStatus.UPCOMING -> desaturateColor(styleConfig.borderColor, 0.68f, 0.72f)
                CardStatus.CURRENT -> styleConfig.borderColor
            }
            canvas.drawRoundRect(cardRect, corner, corner, strokePaint)
        }
    }

    private fun resolveFontSizes(): Pair<Float, Float> = when (styleConfig.fontSizeMode) {
        CardStyleConfig.FONT_SMALL -> 17f to 12f
        CardStyleConfig.FONT_LARGE -> 23f to 14.5f
        else -> 20f to 13f
    }

    private fun applyStatusColor(color: Int, cardStatus: CardStatus): Int {
        return when (cardStatus) {
            CardStatus.PAST -> {
                // Smooth monochrome grayscale harmony
                val lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)).toInt()
                val g = (42 + lum * 0.22).toInt().coerceIn(42, 98)
                Color.rgb(g, g + 2, g + 6)
            }
            CardStatus.CURRENT -> color
            CardStatus.UPCOMING -> {
                // v2.1 Rule: NOT gray — keep original hue, reduce saturation 32% (within 20%-40%), 100% opaque
                desaturateColor(color, satScale = 0.68f, valScale = 0.88f)
            }
        }
    }

    private fun desaturateColor(color: Int, satScale: Float, valScale: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[1] = (hsv[1] * satScale).coerceIn(0f, 1f)
        hsv[2] = (hsv[2] * valScale).coerceIn(0f, 1f)
        return Color.HSVToColor(255, hsv)
    }

    private fun resolveTextColor(bgColor: Int): Int {
        if (status == CardStatus.PAST) return Color.parseColor("#E2E8F0")
        return when (styleConfig.textColorMode) {
            CardStyleConfig.TEXT_WHITE -> Color.parseColor("#EFF4FF")
            CardStyleConfig.TEXT_BLACK -> Color.parseColor("#0B111E")
            else -> {
                val lum = (0.299 * Color.red(bgColor) + 0.587 * Color.green(bgColor) + 0.114 * Color.blue(bgColor))
                if (lum > 165) Color.parseColor("#0B111E") else Color.parseColor("#EFF4FF")
            }
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
