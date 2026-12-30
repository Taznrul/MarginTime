package com.margintime.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Bottom Navigation 3 Kartu Permanen dengan:
 * - Siluet LED Aurora melengkung ke bawah (ujung kiri & kanan lebih tinggi dari tengah)
 * - Ikon garis seragam 1.6dp (tanpa emoji)
 * - Card Home Rank Legend, siluet putih-abu spesial saat Home tidak aktif
 * - Deck animasi 3 sub-menu kiri (Customize) & kanan (Settings)
 */
class AuroraNavView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class MainTab { CUSTOMIZE, HOME, SETTINGS }
    enum class CustomizeSubTab { CARD, PIL_MARGINBAR, ALARM }
    enum class SettingsSubTab { PIL_MARGINBAR, ALARM, DATA }

    private enum class IconKind { HOME, CUSTOMIZE, SETTINGS, CARD, PIL_BAR, ALARM, DATA }

    var onNavigateListener: ((MainTab, CustomizeSubTab, SettingsSubTab) -> Unit)? = null

    private var activeMainTab = MainTab.HOME
    private var activeCustSub = CustomizeSubTab.CARD
    private var activeSetSub = SettingsSubTab.PIL_MARGINBAR

    private var animPos = 0f
    private var animator: ValueAnimator? = null

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    private val paintFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val paintIcon = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val paintText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val paintGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val auroraPath = Path()

    private data class HitTarget(
        val rect: RectF,
        val mainTab: MainTab,
        val custSub: CustomizeSubTab? = null,
        val setSub: SettingsSubTab? = null
    )

    private val hitTargets = mutableListOf<HitTarget>()

    fun setSelection(
        mainTab: MainTab,
        custSub: CustomizeSubTab = activeCustSub,
        setSub: SettingsSubTab = activeSetSub,
        animate: Boolean = true
    ) {
        activeMainTab = mainTab
        activeCustSub = custSub
        activeSetSub = setSub

        val target = when (mainTab) {
            MainTab.CUSTOMIZE -> -1f
            MainTab.HOME -> 0f
            MainTab.SETTINGS -> 1f
        }

        animator?.cancel()
        if (!animate) {
            animPos = target
            invalidate()
            return
        }

        animator = ValueAnimator.ofFloat(animPos, target).apply {
            duration = 320L
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener {
                animPos = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        hitTargets.clear()

        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        drawCurvedAurora(canvas, w, h)

        val custFactor = (-animPos).coerceIn(0f, 1f)
        val setFactor = animPos.coerceIn(0f, 1f)
        val homeFactor = (1f - abs(animPos)).coerceIn(0f, 1f)

        val cardBottom = h - dp(4f)

        when {
            custFactor >= 0.5f -> {
                val setRect = RectF(w * 0.86f, cardBottom - dp(62f), w * 1.03f, cardBottom + dp(8f))
                drawMainCard(
                    canvas, setRect, 14f, "Settings", IconKind.SETTINGS,
                    isActive = false, isHome = false,
                    baseColor = Color.parseColor("#1D1F24"),
                    borderColor = Color.parseColor("#353942"),
                    iconColor = Color.parseColor("#5C606B"),
                    glowColor = null,
                    frameVariant = 2
                )
                hitTargets.add(HitTarget(setRect, MainTab.SETTINGS))

                // Home tilted right — SPECIAL white-to-gray silhouette retained
                val homeRect = RectF(w * 0.72f, cardBottom - dp(76f), w * 0.91f, cardBottom + dp(6f))
                drawMainCard(
                    canvas, homeRect, 8f, "Home", IconKind.HOME,
                    isActive = false, isHome = true,
                    baseColor = Color.parseColor("#25282F"),
                    borderColor = Color.parseColor("#9C9EA6"),
                    iconColor = Color.parseColor("#9C9EA6"),
                    glowColor = Color.parseColor("#CBD5E1"),
                    frameVariant = 1
                )
                hitTargets.add(HitTarget(homeRect, MainTab.HOME))

                val subY = cardBottom - dp(72f)
                val subH = dp(70f)
                val subW = w * 0.175f
                val gap = dp(4f)
                val anchorLeft = w * 0.56f
                val slide = custFactor

                val subConfigs = listOf(
                    Triple(CustomizeSubTab.CARD, "CARD", Color.parseColor("#1D4ED8")),
                    Triple(CustomizeSubTab.PIL_MARGINBAR, "PIL &\nMarginBar", Color.parseColor("#0284C7")),
                    Triple(CustomizeSubTab.ALARM, "ALARM", Color.parseColor("#1E3A8A"))
                )

                subConfigs.forEachIndexed { idx, (tab, label, shade) ->
                    val targetLeft = anchorLeft - (idx + 1) * (subW + gap)
                    val curLeft = anchorLeft + (targetLeft - anchorLeft) * slide
                    val r = RectF(curLeft, subY + idx * dp(2f), curLeft + subW, subY + subH)
                    val isSubActive = (tab == activeCustSub)
                    val iconKind = when (tab) {
                        CustomizeSubTab.CARD -> IconKind.CARD
                        CustomizeSubTab.PIL_MARGINBAR -> IconKind.PIL_BAR
                        CustomizeSubTab.ALARM -> IconKind.ALARM
                    }
                    drawSubCard(
                        canvas, r, label, iconKind,
                        fillColor = shade,
                        isActive = isSubActive,
                        glowColor = Color.parseColor("#38BDF8")
                    )
                    hitTargets.add(HitTarget(r, MainTab.CUSTOMIZE, custSub = tab))
                }

                val custRect = RectF(w * 0.56f, cardBottom - dp(88f), w * 0.77f, cardBottom + dp(2f))
                drawMainCard(
                    canvas, custRect, 0f, "Customize", IconKind.CUSTOMIZE,
                    isActive = true, isHome = false,
                    baseColor = Color.parseColor("#13233A"),
                    borderColor = Color.parseColor("#38BDF8"),
                    iconColor = Color.parseColor("#7DD3FC"),
                    glowColor = Color.parseColor("#38BDF8"),
                    frameVariant = 0
                )
                hitTargets.add(HitTarget(custRect, MainTab.CUSTOMIZE))
            }

            setFactor >= 0.5f -> {
                val custRect = RectF(-w * 0.03f, cardBottom - dp(60f), w * 0.14f, cardBottom + dp(8f))
                drawMainCard(
                    canvas, custRect, -14f, "Cust", IconKind.CUSTOMIZE,
                    isActive = false, isHome = false,
                    baseColor = Color.parseColor("#1D1F24"),
                    borderColor = Color.parseColor("#353942"),
                    iconColor = Color.parseColor("#5C606B"),
                    glowColor = null,
                    frameVariant = 0
                )
                hitTargets.add(HitTarget(custRect, MainTab.CUSTOMIZE))

                // Home tilted left — SPECIAL white-to-gray silhouette retained
                val homeRect = RectF(w * 0.09f, cardBottom - dp(76f), w * 0.28f, cardBottom + dp(6f))
                drawMainCard(
                    canvas, homeRect, -8f, "Home", IconKind.HOME,
                    isActive = false, isHome = true,
                    baseColor = Color.parseColor("#25282F"),
                    borderColor = Color.parseColor("#9C9EA6"),
                    iconColor = Color.parseColor("#9C9EA6"),
                    glowColor = Color.parseColor("#CBD5E1"),
                    frameVariant = 1
                )
                hitTargets.add(HitTarget(homeRect, MainTab.HOME))

                val subY = cardBottom - dp(72f)
                val subH = dp(70f)
                val subW = w * 0.175f
                val gap = dp(4f)
                val anchorRight = w * 0.44f
                val slide = setFactor

                val setSubs = listOf(
                    Triple(SettingsSubTab.PIL_MARGINBAR, "PIL &\nMarginBar", Color.parseColor("#065F46")),
                    Triple(SettingsSubTab.ALARM, "ALARM", Color.parseColor("#0F766E")),
                    Triple(SettingsSubTab.DATA, "DATA", Color.parseColor("#115E59"))
                )

                setSubs.forEachIndexed { idx, (tab, label, shade) ->
                    val targetLeft = anchorRight + idx * (subW + gap)
                    val curLeft = anchorRight - subW * 0.4f + (targetLeft - (anchorRight - subW * 0.4f)) * slide
                    val r = RectF(curLeft, subY + idx * dp(2f), curLeft + subW, subY + subH)
                    val isSubActive = (tab == activeSetSub)
                    val iconKind = when (tab) {
                        SettingsSubTab.PIL_MARGINBAR -> IconKind.PIL_BAR
                        SettingsSubTab.ALARM -> IconKind.ALARM
                        SettingsSubTab.DATA -> IconKind.DATA
                    }
                    drawSubCard(
                        canvas, r, label, iconKind,
                        fillColor = shade,
                        isActive = isSubActive,
                        glowColor = Color.parseColor("#00E676")
                    )
                    hitTargets.add(HitTarget(r, MainTab.SETTINGS, setSub = tab))
                }

                val setRect = RectF(w * 0.23f, cardBottom - dp(90f), w * 0.44f, cardBottom + dp(2f))
                drawMainCard(
                    canvas, setRect, 0f, "Settings", IconKind.SETTINGS,
                    isActive = true, isHome = false,
                    baseColor = Color.parseColor("#0F2720"),
                    borderColor = Color.parseColor("#00E676"),
                    iconColor = Color.parseColor("#4CC38A"),
                    glowColor = Color.parseColor("#00E676"),
                    frameVariant = 2
                )
                hitTargets.add(HitTarget(setRect, MainTab.SETTINGS))
            }

            else -> {
                val centerX = w / 2f
                val sideW = dp(84f)
                val sideH = dp(74f)
                val custRect = RectF(
                    centerX - dp(114f),
                    cardBottom - sideH + dp(4f),
                    centerX - dp(114f) + sideW,
                    cardBottom + dp(4f)
                )
                val setRect = RectF(
                    centerX + dp(30f),
                    cardBottom - sideH + dp(4f),
                    centerX + dp(30f) + sideW,
                    cardBottom + dp(4f)
                )

                drawMainCard(
                    canvas, custRect, -12f, "Customize", IconKind.CUSTOMIZE,
                    isActive = false, isHome = false,
                    baseColor = Color.parseColor("#21242B"),
                    borderColor = Color.parseColor("#3B3F4A"),
                    iconColor = Color.parseColor("#2F6BB2"), // darker colored icon
                    glowColor = null,
                    frameVariant = 0
                )
                hitTargets.add(HitTarget(custRect, MainTab.CUSTOMIZE))

                drawMainCard(
                    canvas, setRect, 12f, "Settings", IconKind.SETTINGS,
                    isActive = false, isHome = false,
                    baseColor = Color.parseColor("#21242B"),
                    borderColor = Color.parseColor("#3B3F4A"),
                    iconColor = Color.parseColor("#1D8A5A"), // darker colored icon
                    glowColor = null,
                    frameVariant = 2
                )
                hitTargets.add(HitTarget(setRect, MainTab.SETTINGS))

                val homeW = dp(100f) * (0.94f + 0.06f * homeFactor)
                val homeH = dp(92f) * (0.94f + 0.06f * homeFactor)
                val homeRect = RectF(
                    centerX - homeW / 2f,
                    cardBottom - homeH,
                    centerX + homeW / 2f,
                    cardBottom
                )
                drawMainCard(
                    canvas, homeRect, 0f, "Home", IconKind.HOME,
                    isActive = true, isHome = true,
                    baseColor = Color.parseColor("#261E0A"),
                    borderColor = Color.parseColor("#FACC15"),
                    iconColor = Color.parseColor("#FDE047"),
                    glowColor = Color.parseColor("#FACC15"),
                    frameVariant = 1
                )
                hitTargets.add(HitTarget(homeRect, MainTab.HOME))
            }
        }
    }

    private fun drawCurvedAurora(canvas: Canvas, w: Float, h: Float) {
        val auroraColor = when (activeMainTab) {
            MainTab.HOME -> Color.parseColor("#FACC15")
            MainTab.CUSTOMIZE -> Color.parseColor("#38BDF8")
            MainTab.SETTINGS -> Color.parseColor("#00E676")
        }

        auroraPath.reset()
        auroraPath.moveTo(0f, h * 0.04f)
        auroraPath.quadTo(w * 0.5f, h * 0.42f, w, h * 0.04f)
        auroraPath.lineTo(w, h)
        auroraPath.lineTo(0f, h)
        auroraPath.close()

        paintGlow.shader = LinearGradient(
            0f, h * 0.04f, 0f, h,
            intArrayOf(
                Color.argb(10, Color.red(auroraColor), Color.green(auroraColor), Color.blue(auroraColor)),
                Color.argb(56, Color.red(auroraColor), Color.green(auroraColor), Color.blue(auroraColor)),
                Color.argb(98, Color.red(auroraColor), Color.green(auroraColor), Color.blue(auroraColor))
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(auroraPath, paintGlow)

        val rimPath = Path().apply {
            moveTo(0f, h * 0.05f)
            quadTo(w * 0.5f, h * 0.43f, w, h * 0.05f)
        }
        paintStroke.shader = null
        paintStroke.strokeWidth = dp(1.8f)
        paintStroke.color = Color.argb(128, Color.red(auroraColor), Color.green(auroraColor), Color.blue(auroraColor))
        canvas.drawPath(rimPath, paintStroke)
    }

    private fun drawMainCard(
        canvas: Canvas,
        rect: RectF,
        rotationDeg: Float,
        label: String,
        icon: IconKind,
        isActive: Boolean,
        isHome: Boolean,
        baseColor: Int,
        borderColor: Int,
        iconColor: Int,
        glowColor: Int?,
        frameVariant: Int
    ) {
        canvas.save()
        canvas.rotate(rotationDeg, rect.centerX(), rect.bottom)

        if (glowColor != null) {
            val radius = maxOf(rect.width(), rect.height()) * 0.82f
            paintGlow.shader = RadialGradient(
                rect.centerX(), rect.centerY(), radius,
                intArrayOf(
                    Color.argb(if (isActive) 132 else 88, Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor)),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0.24f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(rect.centerX(), rect.centerY(), radius, paintGlow)
            paintGlow.shader = null
        }

        val cornerR = when (frameVariant) {
            1 -> dp(14f)
            0 -> dp(12f)
            else -> dp(16f)
        }

        paintFill.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(
                if (isActive) blendColor(baseColor, borderColor, 0.20f) else baseColor,
                Color.parseColor("#111318")
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, cornerR, cornerR, paintFill)
        paintFill.shader = null

        paintStroke.color = borderColor
        paintStroke.strokeWidth = if (isActive) dp(1.8f) else dp(1f)
        canvas.drawRoundRect(rect, cornerR, cornerR, paintStroke)

        if (isHome) {
            // Card Rank Legend ornate inner double border & diamond emblem
            val inner = RectF(rect.left + dp(4f), rect.top + dp(4f), rect.right - dp(4f), rect.bottom - dp(4f))
            paintStroke.strokeWidth = dp(1f)
            paintStroke.color = Color.argb(if (isActive) 180 else 96, Color.red(borderColor), Color.green(borderColor), Color.blue(borderColor))
            canvas.drawRoundRect(inner, dp(10f), dp(10f), paintStroke)

            val cx = rect.centerX()
            val cy = rect.top + dp(2f)
            val crownPath = Path().apply {
                moveTo(cx, cy - dp(4.5f))
                lineTo(cx + dp(6.5f), cy + dp(2f))
                lineTo(cx, cy + dp(5.5f))
                lineTo(cx - dp(6.5f), cy + dp(2f))
                close()
            }
            paintFill.color = if (isActive) Color.parseColor("#FDE047") else Color.parseColor("#9C9EA6")
            canvas.drawPath(crownPath, paintFill)
        } else if (frameVariant == 0) {
            paintFill.color = if (isActive) Color.parseColor("#38BDF8") else Color.parseColor("#4B505C")
            canvas.drawRoundRect(
                RectF(rect.centerX() - dp(12f), rect.top + dp(4f), rect.centerX() + dp(12f), rect.top + dp(6.5f)),
                dp(3f), dp(3f), paintFill
            )
        } else {
            paintFill.color = if (isActive) Color.parseColor("#00E676") else Color.parseColor("#4B505C")
            canvas.drawCircle(rect.left + dp(8f), rect.top + dp(8f), dp(2f), paintFill)
            canvas.drawCircle(rect.right - dp(8f), rect.top + dp(8f), dp(2f), paintFill)
        }

        // Crisp uniform-stroke geometric line icon
        val iconSize = if (isActive) dp(11.5f) else dp(9.5f)
        drawLineIcon(canvas, icon, rect.centerX(), rect.centerY() - dp(5f), iconSize, iconColor)

        paintText.textSize = if (isActive) dp(10.5f) else dp(9f)
        paintText.color = if (isActive) Color.parseColor("#EDEDEF") else Color.parseColor("#9C9EA6")
        canvas.drawText(label, rect.centerX(), rect.bottom - dp(10f), paintText)

        canvas.restore()
    }

    private fun drawSubCard(
        canvas: Canvas,
        rect: RectF,
        label: String,
        icon: IconKind,
        fillColor: Int,
        isActive: Boolean,
        glowColor: Int
    ) {
        if (isActive) {
            val radius = maxOf(rect.width(), rect.height()) * 0.76f
            paintGlow.shader = RadialGradient(
                rect.centerX(), rect.centerY(), radius,
                intArrayOf(
                    Color.argb(132, Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor)),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0.2f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(rect.centerX(), rect.centerY(), radius, paintGlow)
            paintGlow.shader = null
        }

        val r = RectF(rect.left, if (isActive) rect.top - dp(4f) else rect.top, rect.right, rect.bottom)
        paintFill.shader = LinearGradient(
            r.left, r.top, r.left, r.bottom,
            intArrayOf(
                if (isActive) fillColor else Color.argb(165, Color.red(fillColor), Color.green(fillColor), Color.blue(fillColor)),
                Color.parseColor("#111318")
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(r, dp(10f), dp(10f), paintFill)
        paintFill.shader = null

        paintStroke.strokeWidth = if (isActive) dp(1.6f) else dp(1f)
        paintStroke.color = if (isActive) glowColor else Color.argb(80, 237, 237, 239)
        canvas.drawRoundRect(r, dp(10f), dp(10f), paintStroke)

        drawLineIcon(
            canvas, icon, r.centerX(), r.top + dp(21f), dp(8.5f),
            if (isActive) Color.parseColor("#EDEDEF") else Color.parseColor("#B5B8C2")
        )

        paintText.textSize = dp(8.5f)
        paintText.color = if (isActive) Color.parseColor("#EDEDEF") else Color.parseColor("#B5B8C2")
        val lines = label.split("\n")
        lines.forEachIndexed { i, line ->
            canvas.drawText(line, r.centerX(), r.bottom - dp(16f) + i * dp(10f), paintText)
        }
    }

    private fun drawLineIcon(canvas: Canvas, kind: IconKind, cx: Float, cy: Float, r: Float, color: Int) {
        paintIcon.color = color
        paintIcon.strokeWidth = dp(1.6f)
        when (kind) {
            IconKind.HOME -> {
                val p = Path().apply {
                    moveTo(cx - r, cy - r * 0.05f)
                    lineTo(cx, cy - r * 0.95f)
                    lineTo(cx + r, cy - r * 0.05f)
                    moveTo(cx - r * 0.68f, cy - r * 0.25f)
                    lineTo(cx - r * 0.68f, cy + r * 0.85f)
                    lineTo(cx + r * 0.68f, cy + r * 0.85f)
                    lineTo(cx + r * 0.68f, cy - r * 0.25f)
                }
                canvas.drawPath(p, paintIcon)
            }
            IconKind.CUSTOMIZE -> {
                // Clean 3-slider horology customize icon
                for (i in -1..1) {
                    val y = cy + i * r * 0.56f
                    canvas.drawLine(cx - r * 0.9f, y, cx + r * 0.9f, y, paintIcon)
                    val kx = cx + when (i) { -1 -> -r * 0.35f; 0 -> r * 0.35f; else -> -r * 0.1f }
                    paintFill.color = color
                    canvas.drawCircle(kx, y, dp(2.1f), paintFill)
                }
            }
            IconKind.SETTINGS -> {
                canvas.drawCircle(cx, cy, r * 0.42f, paintIcon)
                for (deg in 0 until 360 step 45) {
                    val rad = Math.toRadians(deg.toDouble())
                    val x1 = cx + cos(rad).toFloat() * r * 0.62f
                    val y1 = cy + sin(rad).toFloat() * r * 0.62f
                    val x2 = cx + cos(rad).toFloat() * r * 0.92f
                    val y2 = cy + sin(rad).toFloat() * r * 0.92f
                    canvas.drawLine(x1, y1, x2, y2, paintIcon)
                }
            }
            IconKind.CARD -> {
                canvas.drawRoundRect(RectF(cx - r, cy - r * 0.68f, cx + r, cy + r * 0.68f), dp(2.5f), dp(2.5f), paintIcon)
                canvas.drawLine(cx - r, cy - r * 0.18f, cx + r, cy - r * 0.18f, paintIcon)
            }
            IconKind.PIL_BAR -> {
                canvas.drawRoundRect(RectF(cx - r * 0.85f, cy - r * 0.72f, cx + r * 0.25f, cy - r * 0.18f), dp(4f), dp(4f), paintIcon)
                canvas.drawRoundRect(RectF(cx - r * 0.95f, cy + r * 0.22f, cx + r * 0.95f, cy + r * 0.72f), dp(2.5f), dp(2.5f), paintIcon)
            }
            IconKind.ALARM -> {
                canvas.drawCircle(cx, cy + r * 0.08f, r * 0.72f, paintIcon)
                canvas.drawLine(cx, cy + r * 0.08f, cx, cy - r * 0.34f, paintIcon)
                canvas.drawLine(cx, cy + r * 0.08f, cx + r * 0.34f, cy + r * 0.22f, paintIcon)
                canvas.drawLine(cx - r * 0.82f, cy - r * 0.62f, cx - r * 0.45f, cy - r * 0.92f, paintIcon)
                canvas.drawLine(cx + r * 0.82f, cy - r * 0.62f, cx + r * 0.45f, cy - r * 0.92f, paintIcon)
            }
            IconKind.DATA -> {
                canvas.drawOval(RectF(cx - r * 0.82f, cy - r * 0.75f, cx + r * 0.82f, cy - r * 0.25f), paintIcon)
                canvas.drawLine(cx - r * 0.82f, cy - r * 0.5f, cx - r * 0.82f, cy + r * 0.5f, paintIcon)
                canvas.drawLine(cx + r * 0.82f, cy - r * 0.5f, cx + r * 0.82f, cy + r * 0.5f, paintIcon)
                canvas.drawArc(RectF(cx - r * 0.82f, cy + r * 0.22f, cx + r * 0.82f, cy + r * 0.75f), 0f, 180f, false, paintIcon)
            }
        }
    }

    private fun blendColor(c1: Int, c2: Int, ratio: Float): Int {
        val inv = 1f - ratio
        return Color.rgb(
            (Color.red(c1) * inv + Color.red(c2) * ratio).toInt(),
            (Color.green(c1) * inv + Color.green(c2) * ratio).toInt(),
            (Color.blue(c1) * inv + Color.blue(c2) * ratio).toInt()
        )
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val x = event.x
            val y = event.y
            for (i in hitTargets.indices.reversed()) {
                val t = hitTargets[i]
                if (t.rect.contains(x, y)) {
                    val nextCust = t.custSub ?: activeCustSub
                    val nextSet = t.setSub ?: activeSetSub
                    onNavigateListener?.invoke(t.mainTab, nextCust, nextSet)
                    performClick()
                    return true
                }
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
