package com.margintime.app

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.AttributeSet
import android.view.View

/**
 * Kartu Jadwal Gaya Payment v2.2 (dipakai seragam di Home Stack, Live Preview Customize CARD,
 * dan Alarm Schedule Card di AlarmActivity & Preview Customize ALARM):
 * - Rentang Jam Jadwal (contoh: 09:00-09:45, tnum, lebih besar & tegas dari deskripsi, toggle default ON)
 * - 3 Kondisi Warna + 1 Pengecualian Wajib:
 *   1. PAST (sudah lewat) = selalu abu-abu smooth, termasuk saat di Layer 1 tengah
 *   2. CURRENT (sedang berlangsung) = PENGECUALIAN WAJIB: selalu 100% warna penuh walau di Layer 2+
 *   3. UPCOMING (akan datang) = 100% warna penuh + glow saat di Layer 1 tengah;
 *      diredupkan lebih gelap & tenang (bukan abu, 100% solid) saat di luar Layer 1
 * - Fallback blur nyata (BlurMaskFilter) untuk Android 11 ke bawah (API < 31)
 * - Tinggi otomatis memanjang mengikuti deskripsi tanpa terpotong (min normal 164dp)
 */
class ScheduleCardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class CardStatus { PAST, CURRENT, UPCOMING }

    private var eventTitle: String = "Deep Work Kotlin"
    private var eventTimeRange: String = "09:00-09:45"
    private var eventDescription: String = "Menyelesaikan arsitektur inti MarginTime v2.2"
    private var durationLabel: String = "45m"
    private var subTimeLabel: String = "next: -28m"
    private var styleConfig: CardStyleConfig = CardStyleConfig()
    private var status: CardStatus = CardStatus.CURRENT
    private var isAtCenterLayer: Boolean = true
    private var maxDescriptionLines: Int = 14
    private var forceHideDescription: Boolean = false
    private var compactAlarmCard: Boolean = false
    private var extraBottomPadDp: Float = 0f
    private var fallbackBlurDp: Float = 0f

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
    private val timeRangePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        isFakeBoldText = true
        fontFeatureSettings = "tnum"
    }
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

    private val haloInsetPx: Float get() = dp(if (compactAlarmCard) 4f else 12f)
    private val minCardBodyHeightPx: Float get() = dp(if (compactAlarmCard) 88f else 164f)

    fun bind(
        title: String,
        description: String,
        duration: String,
        subTime: String,
        style: CardStyleConfig,
        cardStatus: CardStatus,
        timeRange: String = "",
        atCenterLayer: Boolean = (cardStatus == CardStatus.CURRENT),
        maxDescLines: Int = 14,
        hideDescriptionOverride: Boolean = false,
        compactAlarm: Boolean = false,
        extraBottomDp: Float = 0f
    ) {
        eventTitle = title
        eventTimeRange = timeRange
        eventDescription = description
        durationLabel = duration
        subTimeLabel = subTime
        styleConfig = style
        status = cardStatus
        isAtCenterLayer = atCenterLayer
        maxDescriptionLines = maxDescLines
        forceHideDescription = hideDescriptionOverride
        compactAlarmCard = compactAlarm
        extraBottomPadDp = extraBottomDp
        requestLayout()
        invalidate()
    }

    /**
     * Dipanggil saat scroll di Home Stack: memperbarui status Layer 1 (tengah)
     * agar kartu Akan Datang yang di-scroll ke tengah langsung memunculkan 100% warna penuh + glow,
     * sementara kartu Saat Ini tetap 100% warna penuh walau digulir menjauh!
     */
    fun setCenterLayerFocus(atCenter: Boolean) {
        if (isAtCenterLayer != atCenter) {
            isAtCenterLayer = atCenter
            invalidate()
        }
    }

    /**
     * Fallback blur nyata untuk perangkat Android 11 ke bawah (API < 31) yang belum memiliki RenderEffect.
     */
    fun setFallbackBlurDp(blurDp: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return
        val clamped = blurDp.coerceIn(0f, 12f)
        if (kotlin.math.abs(fallbackBlurDp - clamped) > 0.25f) {
            fallbackBlurDp = clamped
            val filter = if (clamped > 0.35f) {
                setLayerType(LAYER_TYPE_SOFTWARE, null)
                BlurMaskFilter((clamped * density * 0.72f).coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
            } else {
                setLayerType(LAYER_TYPE_NONE, null)
                null
            }
            titlePaint.maskFilter = filter
            timeRangePaint.maskFilter = filter
            descPaint.maskFilter = filter
            boxTextPaint.maskFilter = filter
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

        val innerCardW = (measuredW - haloInsetPx * 2f).coerceAtLeast(dp(120f))
        val showBox = styleConfig.showDuration || styleConfig.showNextCountdown
        val boxW = dp(if (compactAlarmCard) 54f else 86f)
        val hPad = dp(if (compactAlarmCard) 10f else 18f)

        val (titleSp, timeSp, descSp) = resolveFontSizes()
        titlePaint.textSize = sp(titleSp)
        timeRangePaint.textSize = sp(timeSp)
        descPaint.textSize = sp(descSp)

        val titleMaxW = (innerCardW - hPad * 2f - if (showBox) (boxW + dp(8f)) else 0f)
            .toInt().coerceAtLeast(dp(64f).toInt())

        val titleLayout = StaticLayout.Builder
            .obtain(eventTitle, 0, eventTitle.length, titlePaint, titleMaxW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .build()

        var cursorY = dp(if (compactAlarmCard) 10f else 18f) + titleLayout.height

        val showTime = styleConfig.showTimeRange && eventTimeRange.isNotBlank()
        if (showTime) {
            cursorY += dp(if (compactAlarmCard) 4f else 6f) + (timeRangePaint.descent() - timeRangePaint.ascent())
        }

        val minAfterHeader = dp(if (compactAlarmCard) 42f else 72f)
        var contentBottomY = maxOf(cursorY, minAfterHeader)

        val shouldShowDesc = !forceHideDescription && styleConfig.showDescription && eventDescription.isNotBlank()
        if (shouldShowDesc) {
            val descMaxW = (innerCardW - hPad * 2f).toInt().coerceAtLeast(dp(64f).toInt())
            val descLayout = StaticLayout.Builder
                .obtain(eventDescription, 0, eventDescription.length, descPaint, descMaxW)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(dp(if (compactAlarmCard) 1.5f else 3f), 1f)
                .setMaxLines(maxDescriptionLines)
                .build()
            contentBottomY += dp(if (compactAlarmCard) 5f else 9f) + descLayout.height
        }

        val bottomPad = dp((if (compactAlarmCard) 12f else 22f) + extraBottomPadDp)
        val desiredCardBodyH = maxOf(minCardBodyHeightPx, contentBottomY + bottomPad)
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
        val corner = dp(if (compactAlarmCard) styleConfig.cornerRadiusDp.coerceAtMost(14).toFloat() else styleConfig.cornerRadiusDp.toFloat())

        // Determine visual color state following v2.2 rules:
        // - PAST -> always grayscale (even if scrolled to center!)
        // - CURRENT -> MANDATORY EXCEPTION: ALWAYS 100% full color (even at Layer 2, 3, 4...)
        // - UPCOMING -> 100% full color if at Layer 1 center; darker dimmed solid if outside center!
        val isDimmedUpcoming = (status == CardStatus.UPCOMING && !isAtCenterLayer)
        val isFullVibrant = (status == CardStatus.CURRENT) || (status == CardStatus.UPCOMING && isAtCenterLayer)

        val effectiveAlpha = if (isDimmedUpcoming) {
            255
        } else {
            (styleConfig.transparencyPercent * 255 / 100).coerceIn(55, 255)
        }

        val rawC1 = if (styleConfig.colorMode == CardStyleConfig.MODE_GRADIENT) styleConfig.gradColor1 else styleConfig.flatColor
        val rawC2 = if (styleConfig.colorMode == CardStyleConfig.MODE_GRADIENT) styleConfig.gradColor2 else styleConfig.flatColor
        val c1 = resolveVisualColor(rawC1)
        val c2 = resolveVisualColor(rawC2)

        // 0. Smooth Ambient Glow matching card color (when centered & vibrant, fades to 0% alpha!)
        if (isAtCenterLayer && isFullVibrant && !compactAlarmCard) {
            val r = Color.red(rawC1)
            val g = Color.green(rawC1)
            val b = Color.blue(rawC1)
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
                    Color.argb(36, r, g, b),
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

        // 2. Efek Glass 3D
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

            strokePaint.strokeWidth = dp(1.2f)
            strokePaint.color = Color.argb(96, 255, 255, 255)
            canvas.drawLine(
                cardRect.left + corner * 0.5f,
                cardRect.top + dp(1f),
                cardRect.right - corner * 0.5f,
                cardRect.top + dp(1f),
                strokePaint
            )
        }

        // 3. Top-Right Box Time
        val showBox = styleConfig.showDuration || styleConfig.showNextCountdown
        val boxW = dp(if (compactAlarmCard) 54f else 86f)
        val boxH = dp(if (compactAlarmCard) 32f else 48f)
        val hPad = dp(if (compactAlarmCard) 10f else 18f)
        val topPad = dp(if (compactAlarmCard) 10f else 16f)

        if (showBox) {
            boxRect.set(
                cardRect.right - hPad - boxW,
                cardRect.top + topPad,
                cardRect.right - hPad,
                cardRect.top + topPad + boxH
            )
            val nestedR = (corner - dp(6f)).coerceIn(dp(6f), dp(12f))
            boxPaint.color = if (status == CardStatus.PAST) {
                Color.argb(122, 14, 18, 28)
            } else {
                Color.argb(122, 6, 10, 19)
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
                boxTextPaint.textSize = sp(if (compactAlarmCard) 8.5f else 12f)
                val row1Y = boxRect.top + dp(if (compactAlarmCard) 13f else 20f)
                if (styleConfig.showClockIcon && !compactAlarmCard) {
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
                boxTextPaint.textSize = sp(if (compactAlarmCard) 7.5f else 10.5f)
                boxTextPaint.color = withAlpha(boxFontColor, 212)
                canvas.drawText(subTimeLabel, boxRect.centerX(), boxRect.bottom - dp(if (compactAlarmCard) 6f else 10f), boxTextPaint)
            }
        }

        // 4. Typography: Title + Rentang Jam Jadwal (09:00-09:45, tegas & lebih besar dari deskripsi) + Description
        val primaryTextColor = resolveTextColor(c1)
        val timeTextColor = withAlpha(primaryTextColor, 238)
        val secondaryTextColor = withAlpha(primaryTextColor, 194)

        val (titleSp, timeSp, descSp) = resolveFontSizes()
        val textLeft = cardRect.left + hPad
        val titleMaxW = (cardRect.width() - hPad * 2f - if (showBox) (boxW + dp(8f)) else 0f)
            .toInt().coerceAtLeast(dp(64f).toInt())

        titlePaint.color = primaryTextColor
        titlePaint.textSize = sp(titleSp)

        val titleTop = cardRect.top + dp(if (compactAlarmCard) 10f else 18f)
        val titleLayout = StaticLayout.Builder
            .obtain(eventTitle, 0, eventTitle.length, titlePaint, titleMaxW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .build()

        canvas.save()
        canvas.translate(textLeft, titleTop)
        titleLayout.draw(canvas)
        canvas.restore()

        var cursorY = titleTop + titleLayout.height

        // Rentang Jam Jadwal (09:00-09:45) — lebih besar & lebih tegas daripada teks deskripsi!
        if (styleConfig.showTimeRange && eventTimeRange.isNotBlank()) {
            timeRangePaint.color = timeTextColor
            timeRangePaint.textSize = sp(timeSp)
            cursorY += dp(if (compactAlarmCard) 4f else 6f)
            val baselineY = cursorY - timeRangePaint.ascent()
            canvas.drawText(eventTimeRange, textLeft, baselineY, timeRangePaint)
            cursorY += (timeRangePaint.descent() - timeRangePaint.ascent())
        }

        val shouldShowDesc = !forceHideDescription && styleConfig.showDescription && eventDescription.isNotBlank()
        if (shouldShowDesc) {
            val descMaxW = (cardRect.width() - hPad * 2f).toInt().coerceAtLeast(dp(64f).toInt())
            descPaint.color = secondaryTextColor
            descPaint.textSize = sp(descSp)

            val descTop = maxOf(
                cursorY + dp(if (compactAlarmCard) 5f else 9f),
                cardRect.top + dp(if (compactAlarmCard) 44f else 74f)
            )
            if (descTop < cardRect.bottom - dp(10f)) {
                val descLayout = StaticLayout.Builder
                    .obtain(eventDescription, 0, eventDescription.length, descPaint, descMaxW)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(dp(if (compactAlarmCard) 1.5f else 3f), 1f)
                    .setMaxLines(maxDescriptionLines)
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
            strokePaint.strokeWidth = dp(if (compactAlarmCard) 1f else styleConfig.borderWidthDp.toFloat())
            strokePaint.color = when {
                status == CardStatus.PAST -> Color.argb(62, 160, 174, 192)
                isDimmedUpcoming -> dimAndCalmColor(styleConfig.borderColor, satScale = 0.52f, valScale = 0.48f)
                else -> styleConfig.borderColor
            }
            canvas.drawRoundRect(cardRect, corner, corner, strokePaint)
        }
    }

    private fun resolveFontSizes(): Triple<Float, Float, Float> {
        if (compactAlarmCard) return Triple(12f, 9.5f, 8.5f)
        return when (styleConfig.fontSizeMode) {
            CardStyleConfig.FONT_SMALL -> Triple(17f, 13f, 11.5f)
            CardStyleConfig.FONT_LARGE -> Triple(23f, 15.5f, 14f)
            else -> Triple(20f, 14f, 12.5f)
        }
    }

    private fun resolveVisualColor(color: Int): Int {
        return when {
            status == CardStatus.PAST -> {
                val lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)).toInt()
                val g = (42 + lum * 0.22).toInt().coerceIn(42, 98)
                Color.rgb(g, g + 2, g + 6)
            }
            // MANDATORY EXCEPTION: Current ongoing schedule ALWAYS stays 100% full color!
            status == CardStatus.CURRENT -> color
            // Upcoming scrolled to Layer 1 center -> 100% full vibrant color!
            isAtCenterLayer -> color
            // Upcoming outside Layer 1 -> noticeably darker & calmer (not gray, 100% opaque)
            else -> dimAndCalmColor(color, satScale = 0.56f, valScale = 0.52f)
        }
    }

    private fun dimAndCalmColor(color: Int, satScale: Float, valScale: Float): Int {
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
