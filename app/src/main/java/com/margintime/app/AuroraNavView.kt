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

class AuroraNavView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class MainTab { CUSTOMIZE, HOME, SETTINGS }
    enum class CustomizeSubTab { CARD, PIL_MARGINBAR, ALARM }
    enum class SettingsSubTab { PIL_MARGINBAR, ALARM, DATA }

    var onNavigateListener: ((MainTab, CustomizeSubTab, SettingsSubTab) -> Unit)? = null

    private var activeMainTab = MainTab.HOME
    private var activeCustSub = CustomizeSubTab.CARD
    private var activeSetSub = SettingsSubTab.PIL_MARGINBAR

    // Animation progress: 0f = Home, -1f = Customize, +1f = Settings
    private var animPos = 0f
    private var animator: ValueAnimator? = null

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    private val paintFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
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

        // 1. Curved downward Aurora LED silhouette (left & right ends higher than center)
        drawCurvedAurora(canvas, w, h)

        val custFactor = (-animPos).coerceIn(0f, 1f)
        val setFactor = animPos.coerceIn(0f, 1f)
        val homeFactor = (1f - abs(animPos)).coerceIn(0f, 1f)

        val cardBottom = h - dp(4f)

        when {
            custFactor >= 0.5f -> {
                // CUSTOMIZE ACTIVE: Settings peeking far right, Home tilted right (white-gray silhouette),
                // 3 Blue sub-menu cards to left of Customize (ALARM | PIL & MarginBar | CARD), Customize upright on top.
                val setRect = RectF(w * 0.86f, cardBottom - dp(62f), w * 1.03f, cardBottom + dp(8f))
                drawMainCard(
                    canvas, setRect, 14f, "SETTINGS", "⚙",
                    isActive = false, isHome = false,
                    baseColor = Color.parseColor("#2A2E35"),
                    borderColor = Color.parseColor("#475569"),
                    iconColor = Color.parseColor("#5C6672"),
                    glowColor = null,
                    frameVariant = 2
                )
                hitTargets.add(HitTarget(setRect, MainTab.SETTINGS))

                // Home tilted right with SPECIAL white-to-gray silhouette
                val homeRect = RectF(w * 0.72f, cardBottom - dp(76f), w * 0.91f, cardBottom + dp(6f))
                drawMainCard(
                    canvas, homeRect, 8f, "HOME", "⌂",
                    isActive = false, isHome = true,
                    baseColor = Color.parseColor("#353942"),
                    borderColor = Color.parseColor("#9CA3AF"),
                    iconColor = Color.parseColor("#9CA3AF"),
                    glowColor = Color.parseColor("#CBD5E1"),
                    frameVariant = 1
                )
                hitTargets.add(HitTarget(homeRect, MainTab.HOME))

                // 3 Blue-harmonized sub-menu cards sliding out right -> left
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
                    drawSubCard(
                        canvas, r, label,
                        icon = when (tab) {
                            CustomizeSubTab.CARD -> "▣"
                            CustomizeSubTab.PIL_MARGINBAR -> "▭"
                            CustomizeSubTab.ALARM -> "⏰"
                        },
                        fillColor = shade,
                        isActive = isSubActive,
                        glowColor = Color.parseColor("#38BDF8")
                    )
                    hitTargets.add(HitTarget(r, MainTab.CUSTOMIZE, custSub = tab))
                }

                // Customize upright at top layer
                val custRect = RectF(w * 0.56f, cardBottom - dp(88f), w * 0.77f, cardBottom + dp(2f))
                drawMainCard(
                    canvas, custRect, 0f, "CUSTOMIZE", "🎨",
                    isActive = true, isHome = false,
                    baseColor = Color.parseColor("#0F2A4A"),
                    borderColor = Color.parseColor("#38BDF8"),
                    iconColor = Color.parseColor("#60A5FA"),
                    glowColor = Color.parseColor("#38BDF8"),
                    frameVariant = 0
                )
                hitTargets.add(HitTarget(custRect, MainTab.CUSTOMIZE))
            }

            setFactor >= 0.5f -> {
                // SETTINGS ACTIVE: Customize tilted far left & lower (no white glow),
                // Home tilted left (SPECIAL white-to-gray silhouette),
                // 3 sub-menu cards sliding out left -> right (PIL & MarginBar | ALARM | DATA),
                // Settings tallest & upright at top front layer.
                val custRect = RectF(-w * 0.03f, cardBottom - dp(60f), w * 0.14f, cardBottom + dp(8f))
                drawMainCard(
                    canvas, custRect, -14f, "CUST", "🎨",
                    isActive = false, isHome = false,
                    baseColor = Color.parseColor("#2A2E35"),
                    borderColor = Color.parseColor("#475569"),
                    iconColor = Color.parseColor("#5C6672"),
                    glowColor = null,
                    frameVariant = 0
                )
                hitTargets.add(HitTarget(custRect, MainTab.CUSTOMIZE))

                // Home tilted left with SPECIAL white-to-gray silhouette
                val homeRect = RectF(w * 0.09f, cardBottom - dp(76f), w * 0.28f, cardBottom + dp(6f))
                drawMainCard(
                    canvas, homeRect, -8f, "HOME", "⌂",
                    isActive = false, isHome = true,
                    baseColor = Color.parseColor("#353942"),
                    borderColor = Color.parseColor("#9CA3AF"),
                    iconColor = Color.parseColor("#9CA3AF"),
                    glowColor = Color.parseColor("#CBD5E1"),
                    frameVariant = 1
                )
                hitTargets.add(HitTarget(homeRect, MainTab.HOME))

                // 3 Settings sub-menu cards sliding out left -> right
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
                    drawSubCard(
                        canvas, r, label,
                        icon = when (tab) {
                            SettingsSubTab.PIL_MARGINBAR -> "▭"
                            SettingsSubTab.ALARM -> "⏰"
                            SettingsSubTab.DATA -> "⊞"
                        },
                        fillColor = shade,
                        isActive = isSubActive,
                        glowColor = Color.parseColor("#00E676")
                    )
                    hitTargets.add(HitTarget(r, MainTab.SETTINGS, setSub = tab))
                }

                // Settings upright tallest at front
                val setRect = RectF(w * 0.23f, cardBottom - dp(90f), w * 0.44f, cardBottom + dp(2f))
                drawMainCard(
                    canvas, setRect, 0f, "SETTINGS", "⚙",
                    isActive = true, isHome = false,
                    baseColor = Color.parseColor("#0D2F27"),
                    borderColor = Color.parseColor("#00E676"),
                    iconColor = Color.parseColor("#00E676"),
                    glowColor = Color.parseColor("#00E676"),
                    frameVariant = 2
                )
                hitTargets.add(HitTarget(setRect, MainTab.SETTINGS))
            }

            else -> {
                // HOME ACTIVE: Customize (left tilted, gray base, darker colored icon),
                // Settings (right tilted, gray base, darker colored icon),
                // Home popped forward, bigger, upright, colorful Rank Legend + YELLOW Aurora!
                val centerX = w / 2f
                val sideW = dp(82f)
                val sideH = dp(74f)
                val custRect = RectF(
                    centerX - dp(112f),
                    cardBottom - sideH + dp(4f),
                    centerX - dp(112f) + sideW,
                    cardBottom + dp(4f)
                )
                val setRect = RectF(
                    centerX + dp(30f),
                    cardBottom - sideH + dp(4f),
                    centerX + dp(30f) + sideW,
                    cardBottom + dp(4f)
                )

                drawMainCard(
                    canvas, custRect, -13f, "CUSTOMIZE", "🎨",
                    isActive = false, isHome = false,
                    baseColor = Color.parseColor("#2E3138"),
                    borderColor = Color.parseColor("#525866"),
                    iconColor = Color.parseColor("#3B82F6"), // darker colored icon
                    glowColor = null,
                    frameVariant = 0
                )
                hitTargets.add(HitTarget(custRect, MainTab.CUSTOMIZE))

                drawMainCard(
                    canvas, setRect, 13f, "SETTINGS", "⚙",
                    isActive = false, isHome = false,
                    baseColor = Color.parseColor("#2E3138"),
                    borderColor = Color.parseColor("#525866"),
                    iconColor = Color.parseColor("#10B981"), // darker colored icon
                    glowColor = null,
                    frameVariant = 2
                )
                hitTargets.add(HitTarget(setRect, MainTab.SETTINGS))

                val homeW = dp(98f) * (0.94f + 0.06f * homeFactor)
                val homeH = dp(92f) * (0.94f + 0.06f * homeFactor)
                val homeRect = RectF(
                    centerX - homeW / 2f,
                    cardBottom - homeH,
                    centerX + homeW / 2f,
                    cardBottom
                )
                drawMainCard(
                    canvas, homeRect, 0f, "HOME", "⌂",
                    isActive = true, isHome = true,
                    baseColor = Color.parseColor("#241B07"),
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
            MainTab.HOME -> Color.parseColor("#FACC15")     // Yellow Aurora LED on Home
            MainTab.CUSTOMIZE -> Color.parseColor("#38BDF8") // Blue Aurora LED on Customize
            MainTab.SETTINGS -> Color.parseColor("#00E676")  // Green/Cyan Aurora LED on Settings
        }

        // Curved downward arc: left & right edges higher (y = h*0.04) than center (y = h*0.36)
        auroraPath.reset()
        auroraPath.moveTo(0f, h * 0.04f)
        auroraPath.quadTo(w * 0.5f, h * 0.42f, w, h * 0.04f)
        auroraPath.lineTo(w, h)
        auroraPath.lineTo(0f, h)
        auroraPath.close()

        paintGlow.shader = LinearGradient(
            0f, h * 0.04f, 0f, h,
            intArrayOf(
                Color.argb(12, Color.red(auroraColor), Color.green(auroraColor), Color.blue(auroraColor)),
                Color.argb(72, Color.red(auroraColor), Color.green(auroraColor), Color.blue(auroraColor)),
                Color.argb(115, Color.red(auroraColor), Color.green(auroraColor), Color.blue(auroraColor))
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(auroraPath, paintGlow)

        // Bright curved top rim fade
        val rimPath = Path().apply {
            moveTo(0f, h * 0.05f)
            quadTo(w * 0.5f, h * 0.43f, w, h * 0.05f)
        }
        paintStroke.shader = null
        paintStroke.strokeWidth = dp(2.2f)
        paintStroke.color = Color.argb(145, Color.red(auroraColor), Color.green(auroraColor), Color.blue(auroraColor))
        canvas.drawPath(rimPath, paintStroke)
    }

    private fun drawMainCard(
        canvas: Canvas,
        rect: RectF,
        rotationDeg: Float,
        label: String,
        icon: String,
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
            val radius = maxOf(rect.width(), rect.height()) * 0.85f
            paintGlow.shader = RadialGradient(
                rect.centerX(), rect.centerY(), radius,
                intArrayOf(
                    Color.argb(if (isActive) 150 else 95, Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor)),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0.25f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(rect.centerX(), rect.centerY(), radius, paintGlow)
            paintGlow.shader = null
        }

        val cornerR = when (frameVariant) {
            1 -> dp(14f) // Home: Rank Legend ornate beveled
            0 -> dp(12f) // Customize: sleek rounded palette card
            else -> dp(16f) // Settings: gear-badge card
        }

        // Fill gradient
        paintFill.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(
                if (isActive) blendColor(baseColor, borderColor, 0.28f) else baseColor,
                Color.parseColor("#14171D")
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, cornerR, cornerR, paintFill)
        paintFill.shader = null

        // Distinct frame accents per card
        paintStroke.color = borderColor
        paintStroke.strokeWidth = if (isActive) dp(2.2f) else dp(1.2f)
        canvas.drawRoundRect(rect, cornerR, cornerR, paintStroke)

        if (isHome) {
            // Card Rank Legend ornate inner double border & top crown diamond
            val inner = RectF(rect.left + dp(4f), rect.top + dp(4f), rect.right - dp(4f), rect.bottom - dp(4f))
            paintStroke.strokeWidth = dp(1f)
            paintStroke.color = Color.argb(if (isActive) 200 else 110, Color.red(borderColor), Color.green(borderColor), Color.blue(borderColor))
            canvas.drawRoundRect(inner, dp(10f), dp(10f), paintStroke)

            val cx = rect.centerX()
            val cy = rect.top + dp(2f)
            val crownPath = Path().apply {
                moveTo(cx, cy - dp(5f))
                lineTo(cx + dp(7f), cy + dp(2f))
                lineTo(cx, cy + dp(6f))
                lineTo(cx - dp(7f), cy + dp(2f))
                close()
            }
            paintFill.color = if (isActive) Color.parseColor("#FDE047") else Color.parseColor("#9CA3AF")
            canvas.drawPath(crownPath, paintFill)
        } else if (frameVariant == 0) {
            // Customize top accent notch bar
            paintFill.color = if (isActive) Color.parseColor("#38BDF8") else Color.parseColor("#4B5563")
            canvas.drawRoundRect(
                RectF(rect.centerX() - dp(12f), rect.top + dp(4f), rect.centerX() + dp(12f), rect.top + dp(7f)),
                dp(3f), dp(3f), paintFill
            )
        } else {
            // Settings twin corner bolts
            paintFill.color = if (isActive) Color.parseColor("#00E676") else Color.parseColor("#4B5563")
            canvas.drawCircle(rect.left + dp(8f), rect.top + dp(8f), dp(2f), paintFill)
            canvas.drawCircle(rect.right - dp(8f), rect.top + dp(8f), dp(2f), paintFill)
        }

        // Icon
        paintText.textSize = if (isActive) dp(24f) else dp(19f)
        paintText.color = iconColor
        canvas.drawText(icon, rect.centerX(), rect.centerY() + dp(4f), paintText)

        // Label
        paintText.textSize = if (isActive) dp(10.5f) else dp(8.5f)
        paintText.color = if (isActive) Color.WHITE else Color.parseColor("#9CA3AF")
        canvas.drawText(label, rect.centerX(), rect.bottom - dp(10f), paintText)

        canvas.restore()
    }

    private fun drawSubCard(
        canvas: Canvas,
        rect: RectF,
        label: String,
        icon: String,
        fillColor: Int,
        isActive: Boolean,
        glowColor: Int
    ) {
        if (isActive) {
            val radius = maxOf(rect.width(), rect.height()) * 0.78f
            paintGlow.shader = RadialGradient(
                rect.centerX(), rect.centerY(), radius,
                intArrayOf(
                    Color.argb(145, Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor)),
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
                if (isActive) fillColor else Color.argb(180, Color.red(fillColor), Color.green(fillColor), Color.blue(fillColor)),
                Color.parseColor("#111827")
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(r, dp(10f), dp(10f), paintFill)
        paintFill.shader = null

        paintStroke.strokeWidth = if (isActive) dp(1.8f) else dp(1f)
        paintStroke.color = if (isActive) glowColor else Color.argb(120, 148, 163, 184)
        canvas.drawRoundRect(r, dp(10f), dp(10f), paintStroke)

        paintText.textSize = dp(15f)
        paintText.color = if (isActive) Color.WHITE else Color.parseColor("#CBD5E1")
        canvas.drawText(icon, r.centerX(), r.top + dp(25f), paintText)

        paintText.textSize = dp(8.5f)
        val lines = label.split("\n")
        lines.forEachIndexed { i, line ->
            canvas.drawText(line, r.centerX(), r.bottom - dp(16f) + i * dp(10f), paintText)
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
            // Iterate in reverse draw order (topmost layer wins)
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
