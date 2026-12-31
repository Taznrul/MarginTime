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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Bottom Navigation 3 Kartu Permanen v2.1:
 * - Tinggi wadah lega (196dp) dengan zona atas transparan memudar 0% alpha agar
 *   efek Aurora & neon TIDAK PERNAH terpotong garis lurus di Home, Customize, maupun Settings.
 * - Area transparan atas pass-through sentuhan (return false) sehingga FAB & konten di atas aman.
 * - Ikon vektor geometris tegas (2.2dp + aksen isi) agar sangat jelas terbaca di layar HP.
 * - Stagger 50ms + slide up 10dp pada 3 kartu sub-menu, press scale 0.96, 60-30-10 Midnight Royal Blue.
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

    // -1f = Customize, 0f = Home, +1f = Settings
    private var animPos = 0f
    private var subDeckElapsedMs = 400L // For 50ms stagger on 3 sub-cards
    private var deckAnimator: ValueAnimator? = null
    private var subStaggerAnimator: ValueAnimator? = null

    // Press feedback (scale 0.96 on tapped card)
    private var pressedHitIndex: Int = -1
    private var lastHomeCardRect = RectF()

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

    fun getHomeCardScreenRect(): RectF {
        val loc = IntArray(2)
        getLocationInWindow(loc)
        return RectF(
            loc[0] + lastHomeCardRect.left,
            loc[1] + lastHomeCardRect.top,
            loc[0] + lastHomeCardRect.right,
            loc[1] + lastHomeCardRect.bottom
        )
    }

    fun setSelection(
        mainTab: MainTab,
        custSub: CustomizeSubTab = activeCustSub,
        setSub: SettingsSubTab = activeSetSub,
        animate: Boolean = true
    ) {
        val mainChanged = activeMainTab != mainTab
        activeMainTab = mainTab
        activeCustSub = custSub
        activeSetSub = setSub

        val target = when (mainTab) {
            MainTab.CUSTOMIZE -> -1f
            MainTab.HOME -> 0f
            MainTab.SETTINGS -> 1f
        }

        deckAnimator?.cancel()
        subStaggerAnimator?.cancel()

        val reduced = MotionUtils.isReducedMotion(context)
        if (!animate || reduced) {
            animPos = target
            subDeckElapsedMs = 400L
            invalidate()
            return
        }

        deckAnimator = ValueAnimator.ofFloat(animPos, target).apply {
            duration = 280L
            interpolator = MotionUtils.EASE_OUT
            addUpdateListener {
                animPos = it.animatedValue as Float
                invalidate()
            }
            start()
        }

        if (mainChanged && mainTab != MainTab.HOME) {
            subDeckElapsedMs = 0L
            subStaggerAnimator = ValueAnimator.ofInt(0, 340).apply {
                duration = 340L
                interpolator = MotionUtils.EASE_OUT
                addUpdateListener {
                    subDeckElapsedMs = (it.animatedValue as Int).toLong()
                    invalidate()
                }
                start()
            }
        } else {
            subDeckElapsedMs = 400L
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        hitTargets.clear()

        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // 1. Curved downward Aurora LED with full fade to 0% alpha well below y=0 (ZERO cut-off!)
        drawCurvedAurora(canvas, w, h)

        val custFactor = (-animPos).coerceIn(0f, 1f)
        val setFactor = animPos.coerceIn(0f, 1f)
        val homeFactor = (1f - abs(animPos)).coerceIn(0f, 1f)

        val cardBottom = h - dp(6f)

        when {
            custFactor >= 0.5f -> {
                // SETTINGS far right tilted, no white glow
                val setRect = RectF(w * 0.87f, cardBottom - dp(60f), w * 1.03f, cardBottom + dp(8f))
                drawMainCard(
                    canvas, setRect, 14f, "SETTINGS", IconKind.SETTINGS,
                    isActive = false, isHome = false,
                    baseColor = Color.parseColor("#131D30"),
                    borderColor = Color.parseColor("#2B3D5E"),
                    iconColor = Color.parseColor("#4F6588"),
                    glowColor = null,
                    frameVariant = 2,
                    hitIndex = hitTargets.size
                )
                hitTargets.add(HitTarget(setRect, MainTab.SETTINGS))

                // HOME tilted right with SPECIAL white-to-gray silhouette
                val homeRect = RectF(w * 0.72f, cardBottom - dp(76f), w * 0.91f, cardBottom + dp(6f))
                lastHomeCardRect.set(homeRect)
                drawMainCard(
                    canvas, homeRect, 8f, "HOME", IconKind.HOME,
                    isActive = false, isHome = true,
                    baseColor = Color.parseColor("#1B2436"),
                    borderColor = Color.parseColor("#A8B4C8"),
                    iconColor = Color.parseColor("#CBD5E1"),
                    glowColor = Color.parseColor("#DCE6F5"),
                    frameVariant = 1,
                    hitIndex = hitTargets.size
                )
                hitTargets.add(HitTarget(homeRect, MainTab.HOME))

                // 3 Royal/Steel Blue Sub-Menu Cards (stagger 50ms + slide up 10dp)
                val subY = cardBottom - dp(72f)
                val subH = dp(70f)
                val subW = w * 0.175f
                val gap = dp(4f)
                val anchorLeft = w * 0.56f

                val subConfigs = listOf(
                    Triple(CustomizeSubTab.CARD, "CARD", Color.parseColor("#2B59C3")),
                    Triple(CustomizeSubTab.PIL_MARGINBAR, "PIL &\nMarginBar", Color.parseColor("#1E469E")),
                    Triple(CustomizeSubTab.ALARM, "ALARM", Color.parseColor("#1C3461"))
                )

                subConfigs.forEachIndexed { idx, (tab, label, shade) ->
                    val staggerT = ((subDeckElapsedMs - idx * 50L).toFloat() / 220f).coerceIn(0f, 1f)
                    val easedT = MotionUtils.EASE_OUT.getInterpolation(staggerT)
                    val targetLeft = anchorLeft - (idx + 1) * (subW + gap)
                    val curLeft = anchorLeft + (targetLeft - anchorLeft) * custFactor
                    val slideUpOffset = (1f - easedT) * dp(10f)
                    val r = RectF(curLeft, subY + idx * dp(2f) + slideUpOffset, curLeft + subW, subY + subH + slideUpOffset)
                    val isSubActive = (tab == activeCustSub)
                    drawSubCard(
                        canvas, r, label,
                        icon = when (tab) {
                            CustomizeSubTab.CARD -> IconKind.CARD
                            CustomizeSubTab.PIL_MARGINBAR -> IconKind.PIL_BAR
                            CustomizeSubTab.ALARM -> IconKind.ALARM
                        },
                        fillColor = shade,
                        isActive = isSubActive,
                        glowColor = Color.parseColor("#4F8CFF"),
                        alphaFactor = easedT.coerceAtLeast(0.15f),
                        hitIndex = hitTargets.size
                    )
                    hitTargets.add(HitTarget(r, MainTab.CUSTOMIZE, custSub = tab))
                }

                // CUSTOMIZE upright at top layer
                val custRect = RectF(w * 0.56f, cardBottom - dp(88f), w * 0.77f, cardBottom + dp(2f))
                drawMainCard(
                    canvas, custRect, 0f, "CUSTOMIZE", IconKind.CUSTOMIZE,
                    isActive = true, isHome = false,
                    baseColor = Color.parseColor("#132854"),
                    borderColor = Color.parseColor("#4F8CFF"),
                    iconColor = Color.parseColor("#93C5FD"),
                    glowColor = Color.parseColor("#2B59C3"),
                    frameVariant = 0,
                    hitIndex = hitTargets.size
                )
                hitTargets.add(HitTarget(custRect, MainTab.CUSTOMIZE))
            }

            setFactor >= 0.5f -> {
                // CUSTOMIZE tilted far left & lower (no white glow)
                val custRect = RectF(-w * 0.03f, cardBottom - dp(58f), w * 0.14f, cardBottom + dp(8f))
                drawMainCard(
                    canvas, custRect, -14f, "CUST", IconKind.CUSTOMIZE,
                    isActive = false, isHome = false,
                    baseColor = Color.parseColor("#131D30"),
                    borderColor = Color.parseColor("#2B3D5E"),
                    iconColor = Color.parseColor("#4F6588"),
                    glowColor = null,
                    frameVariant = 0,
                    hitIndex = hitTargets.size
                )
                hitTargets.add(HitTarget(custRect, MainTab.CUSTOMIZE))

                // HOME tilted left with SPECIAL white-to-gray silhouette
                val homeRect = RectF(w * 0.09f, cardBottom - dp(76f), w * 0.28f, cardBottom + dp(6f))
                lastHomeCardRect.set(homeRect)
                drawMainCard(
                    canvas, homeRect, -8f, "HOME", IconKind.HOME,
                    isActive = false, isHome = true,
                    baseColor = Color.parseColor("#1B2436"),
                    borderColor = Color.parseColor("#A8B4C8"),
                    iconColor = Color.parseColor("#CBD5E1"),
                    glowColor = Color.parseColor("#DCE6F5"),
                    frameVariant = 1,
                    hitIndex = hitTargets.size
                )
                hitTargets.add(HitTarget(homeRect, MainTab.HOME))

                // 3 Settings Sub-Menu Cards (stagger 50ms + slide up 10dp)
                val subY = cardBottom - dp(72f)
                val subH = dp(70f)
                val subW = w * 0.175f
                val gap = dp(4f)
                val anchorRight = w * 0.44f

                val setSubs = listOf(
                    Triple(SettingsSubTab.PIL_MARGINBAR, "PIL &\nMarginBar", Color.parseColor("#0D5242")),
                    Triple(SettingsSubTab.ALARM, "ALARM", Color.parseColor("#0F5F59")),
                    Triple(SettingsSubTab.DATA, "DATA", Color.parseColor("#164E63"))
                )

                setSubs.forEachIndexed { idx, (tab, label, shade) ->
                    val staggerT = ((subDeckElapsedMs - idx * 50L).toFloat() / 220f).coerceIn(0f, 1f)
                    val easedT = MotionUtils.EASE_OUT.getInterpolation(staggerT)
                    val targetLeft = anchorRight + idx * (subW + gap)
                    val curLeft = anchorRight - subW * 0.35f + (targetLeft - (anchorRight - subW * 0.35f)) * setFactor
                    val slideUpOffset = (1f - easedT) * dp(10f)
                    val r = RectF(curLeft, subY + idx * dp(2f) + slideUpOffset, curLeft + subW, subY + subH + slideUpOffset)
                    val isSubActive = (tab == activeSetSub)
                    drawSubCard(
                        canvas, r, label,
                        icon = when (tab) {
                            SettingsSubTab.PIL_MARGINBAR -> IconKind.PIL_BAR
                            SettingsSubTab.ALARM -> IconKind.ALARM
                            SettingsSubTab.DATA -> IconKind.DATA
                        },
                        fillColor = shade,
                        isActive = isSubActive,
                        glowColor = Color.parseColor("#22C55E"),
                        alphaFactor = easedT.coerceAtLeast(0.15f),
                        hitIndex = hitTargets.size
                    )
                    hitTargets.add(HitTarget(r, MainTab.SETTINGS, setSub = tab))
                }

                // SETTINGS upright tallest at front
                val setRect = RectF(w * 0.23f, cardBottom - dp(90f), w * 0.44f, cardBottom + dp(2f))
                drawMainCard(
                    canvas, setRect, 0f, "SETTINGS", IconKind.SETTINGS,
                    isActive = true, isHome = false,
                    baseColor = Color.parseColor("#0B2A24"),
                    borderColor = Color.parseColor("#22C55E"),
                    iconColor = Color.parseColor("#4ADE80"),
                    glowColor = Color.parseColor("#22C55E"),
                    frameVariant = 2,
                    hitIndex = hitTargets.size
                )
                hitTargets.add(HitTarget(setRect, MainTab.SETTINGS))
            }

            else -> {
                // HOME ACTIVE: Customize (left tilted, gray-navy base, darker blue icon),
                // Settings (right tilted, gray-navy base, darker green icon),
                // HOME Rank Legend popped forward + Warm Amber Gold Aurora!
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
                    canvas, custRect, -12f, "CUSTOMIZE", IconKind.CUSTOMIZE,
                    isActive = false, isHome = false,
                    baseColor = Color.parseColor("#182133"),
                    borderColor = Color.parseColor("#2F405F"),
                    iconColor = Color.parseColor("#3B82F6"), // darker colored icon
                    glowColor = null,
                    frameVariant = 0,
                    hitIndex = hitTargets.size
                )
                hitTargets.add(HitTarget(custRect, MainTab.CUSTOMIZE))

                drawMainCard(
                    canvas, setRect, 12f, "SETTINGS", IconKind.SETTINGS,
                    isActive = false, isHome = false,
                    baseColor = Color.parseColor("#182133"),
                    borderColor = Color.parseColor("#2F405F"),
                    iconColor = Color.parseColor("#10B981"), // darker colored icon
                    glowColor = null,
                    frameVariant = 2,
                    hitIndex = hitTargets.size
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
                lastHomeCardRect.set(homeRect)
                drawMainCard(
                    canvas, homeRect, 0f, "HOME", IconKind.HOME,
                    isActive = true, isHome = true,
                    baseColor = Color.parseColor("#251D0B"),
                    borderColor = Color.parseColor("#F5B841"),
                    iconColor = Color.parseColor("#FFD166"),
                    glowColor = Color.parseColor("#F5B841"),
                    frameVariant = 1,
                    hitIndex = hitTargets.size
                )
                hitTargets.add(HitTarget(homeRect, MainTab.HOME))
            }
        }
    }

    /**
     * Siluet cahaya LED Aurora melengkung ke bawah (ujung kiri & kanan lebih tinggi dari tengah),
     * memudar mulus ke 0% alpha JAUH sebelum menyentuh tepi atas kontainer (ANTI-TERPOTONG!).
     */
    private fun drawCurvedAurora(canvas: Canvas, w: Float, h: Float) {
        val auroraColor = when (activeMainTab) {
            MainTab.HOME -> Color.parseColor("#F5B841")     // 10% Warm Amber Gold on Home
            MainTab.CUSTOMIZE -> Color.parseColor("#2B59C3") // 30% Royal Blue on Customize
            MainTab.SETTINGS -> Color.parseColor("#22C55E")  // Semantic Green on Settings
        }

        val r = Color.red(auroraColor)
        val g = Color.green(auroraColor)
        val b = Color.blue(auroraColor)

        // 1. Soft atmospheric ambient plume behind the curve (fades to 0% alpha at y = 0.06*h!)
        val plumeTopY = h * 0.06f
        paintGlow.shader = LinearGradient(
            0f, plumeTopY, 0f, h,
            intArrayOf(
                Color.argb(0, r, g, b),
                Color.argb(14, r, g, b),
                Color.argb(46, r, g, b),
                Color.argb(88, r, g, b)
            ),
            floatArrayOf(0f, 0.36f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        auroraPath.reset()
        auroraPath.moveTo(0f, h * 0.22f)
        auroraPath.quadTo(w * 0.5f, h * 0.56f, w, h * 0.22f)
        auroraPath.lineTo(w, h)
        auroraPath.lineTo(0f, h)
        auroraPath.close()
        canvas.drawPath(auroraPath, paintGlow)

        // 2. Soft upward-bleeding radial halos on left & right wings + bottom center (all fade to 0% before y=0)
        val wingRadius = h * 0.72f
        paintGlow.shader = RadialGradient(
            0f, h * 0.78f, wingRadius,
            intArrayOf(Color.argb(72, r, g, b), Color.argb(20, r, g, b), Color.argb(0, r, g, b)),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, h * 0.78f, wingRadius, paintGlow)

        paintGlow.shader = RadialGradient(
            w, h * 0.78f, wingRadius,
            intArrayOf(Color.argb(72, r, g, b), Color.argb(20, r, g, b), Color.argb(0, r, g, b)),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(w, h * 0.78f, wingRadius, paintGlow)
        paintGlow.shader = null

        // 3. Delicate curved luminous rim fading softly into edges
        val rimPath = Path().apply {
            moveTo(0f, h * 0.34f)
            quadTo(w * 0.5f, h * 0.64f, w, h * 0.34f)
        }
        paintStroke.strokeWidth = dp(1.8f)
        paintStroke.shader = LinearGradient(
            0f, 0f, w, 0f,
            intArrayOf(
                Color.argb(115, r, g, b),
                Color.argb(55, r, g, b),
                Color.argb(115, r, g, b)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(rimPath, paintStroke)
        paintStroke.shader = null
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
        frameVariant: Int,
        hitIndex: Int
    ) {
        canvas.save()
        canvas.rotate(rotationDeg, rect.centerX(), rect.bottom)
        if (pressedHitIndex == hitIndex && !MotionUtils.isReducedMotion(context)) {
            canvas.scale(0.96f, 0.96f, rect.centerX(), rect.centerY())
        }

        if (glowColor != null) {
            val radius = maxOf(rect.width(), rect.height()) * 0.92f
            paintGlow.shader = RadialGradient(
                rect.centerX(), rect.centerY(), radius,
                intArrayOf(
                    Color.argb(if (isActive) 118 else 78, Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor)),
                    Color.argb(if (isActive) 34 else 22, Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor)),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0.18f, 0.58f, 1f),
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
                if (isActive) blendColor(baseColor, borderColor, 0.22f) else baseColor,
                Color.parseColor("#0A101E")
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, cornerR, cornerR, paintFill)
        paintFill.shader = null

        paintStroke.color = borderColor
        paintStroke.strokeWidth = if (isActive) dp(2f) else dp(1.1f)
        canvas.drawRoundRect(rect, cornerR, cornerR, paintStroke)

        if (isHome) {
            // Card Rank Legend ornate inner double border + crown diamond
            val inner = RectF(rect.left + dp(4f), rect.top + dp(4f), rect.right - dp(4f), rect.bottom - dp(4f))
            paintStroke.strokeWidth = dp(1f)
            paintStroke.color = Color.argb(if (isActive) 190 else 105, Color.red(borderColor), Color.green(borderColor), Color.blue(borderColor))
            canvas.drawRoundRect(inner, dp(10f), dp(10f), paintStroke)

            val cx = rect.centerX()
            val cy = rect.top + dp(2f)
            val crownPath = Path().apply {
                moveTo(cx, cy - dp(4.8f))
                lineTo(cx + dp(6.8f), cy + dp(2f))
                lineTo(cx, cy + dp(5.8f))
                lineTo(cx - dp(6.8f), cy + dp(2f))
                close()
            }
            paintFill.color = if (isActive) Color.parseColor("#FFD166") else Color.parseColor("#A8B4C8")
            canvas.drawPath(crownPath, paintFill)
        } else if (frameVariant == 0) {
            paintFill.color = if (isActive) Color.parseColor("#4F8CFF") else Color.parseColor("#3B4D6F")
            canvas.drawRoundRect(
                RectF(rect.centerX() - dp(12f), rect.top + dp(4f), rect.centerX() + dp(12f), rect.top + dp(6.5f)),
                dp(3f), dp(3f), paintFill
            )
        } else {
            paintFill.color = if (isActive) Color.parseColor("#22C55E") else Color.parseColor("#3B4D6F")
            canvas.drawCircle(rect.left + dp(8f), rect.top + dp(8f), dp(2.2f), paintFill)
            canvas.drawCircle(rect.right - dp(8f), rect.top + dp(8f), dp(2.2f), paintFill)
        }

        // Bold, unmistakable vector icon
        val iconSize = if (isActive) dp(14f) else dp(11.5f)
        drawCrispIcon(canvas, icon, rect.centerX(), rect.centerY() - dp(5f), iconSize, iconColor)

        paintText.textSize = if (isActive) dp(10.5f) else dp(8.8f)
        paintText.color = if (isActive) Color.parseColor("#EFF4FF") else Color.parseColor("#8A9EC0")
        canvas.drawText(label, rect.centerX(), rect.bottom - dp(9f), paintText)

        canvas.restore()
    }

    private fun drawSubCard(
        canvas: Canvas,
        rect: RectF,
        label: String,
        icon: IconKind,
        fillColor: Int,
        isActive: Boolean,
        glowColor: Int,
        alphaFactor: Float,
        hitIndex: Int
    ) {
        val alphaInt = (alphaFactor * 255).toInt().coerceIn(0, 255)
        canvas.save()
        if (pressedHitIndex == hitIndex && !MotionUtils.isReducedMotion(context)) {
            canvas.scale(0.96f, 0.96f, rect.centerX(), rect.centerY())
        }

        if (isActive) {
            val radius = maxOf(rect.width(), rect.height()) * 0.85f
            paintGlow.shader = RadialGradient(
                rect.centerX(), rect.centerY(), radius,
                intArrayOf(
                    Color.argb((125 * alphaFactor).toInt(), Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor)),
                    Color.argb((30 * alphaFactor).toInt(), Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor)),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0.18f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(rect.centerX(), rect.centerY(), radius, paintGlow)
            paintGlow.shader = null
        }

        val r = RectF(rect.left, if (isActive) rect.top - dp(4f) else rect.top, rect.right, rect.bottom)
        paintFill.shader = LinearGradient(
            r.left, r.top, r.left, r.bottom,
            intArrayOf(
                Color.argb(if (isActive) alphaInt else (alphaInt * 0.72f).toInt(), Color.red(fillColor), Color.green(fillColor), Color.blue(fillColor)),
                Color.argb(alphaInt, 9, 14, 28)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(r, dp(10f), dp(10f), paintFill)
        paintFill.shader = null

        paintStroke.strokeWidth = if (isActive) dp(1.8f) else dp(1f)
        paintStroke.color = if (isActive) {
            Color.argb(alphaInt, Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor))
        } else {
            Color.argb((alphaInt * 0.35f).toInt(), 239, 244, 255)
        }
        canvas.drawRoundRect(r, dp(10f), dp(10f), paintStroke)

        val fgColor = if (isActive) Color.argb(alphaInt, 239, 244, 255) else Color.argb((alphaInt * 0.85f).toInt(), 186, 204, 232)
        drawCrispIcon(canvas, icon, r.centerX(), r.top + dp(21f), dp(9.8f), fgColor)

        paintText.textSize = dp(8.5f)
        paintText.color = fgColor
        val lines = label.split("\n")
        lines.forEachIndexed { i, line ->
            canvas.drawText(line, r.centerX(), r.bottom - dp(16f) + i * dp(10f), paintText)
        }
        canvas.restore()
    }

    /**
     * Ikon vektor geometris tebal (2.2dp + siluet isi lembut) agar 100% jelas di layar HP.
     */
    private fun drawCrispIcon(canvas: Canvas, kind: IconKind, cx: Float, cy: Float, r: Float, color: Int) {
        paintIcon.color = color
        paintIcon.strokeWidth = dp(2.1f)
        val softFill = Color.argb((Color.alpha(color) * 0.24f).toInt(), Color.red(color), Color.green(color), Color.blue(color))

        when (kind) {
            IconKind.HOME -> {
                val house = Path().apply {
                    moveTo(cx, cy - r * 0.92f)
                    lineTo(cx + r * 0.95f, cy - r * 0.08f)
                    lineTo(cx + r * 0.68f, cy - r * 0.08f)
                    lineTo(cx + r * 0.68f, cy + r * 0.85f)
                    lineTo(cx - r * 0.68f, cy + r * 0.85f)
                    lineTo(cx - r * 0.68f, cy - r * 0.08f)
                    lineTo(cx - r * 0.95f, cy - r * 0.08f)
                    close()
                }
                paintFill.color = softFill
                canvas.drawPath(house, paintFill)
                canvas.drawPath(house, paintIcon)
                // Door accent
                paintFill.color = color
                canvas.drawRoundRect(
                    RectF(cx - r * 0.22f, cy + r * 0.22f, cx + r * 0.22f, cy + r * 0.85f),
                    dp(2f), dp(2f), paintFill
                )
            }
            IconKind.CUSTOMIZE -> {
                // Artist palette silhouette with vivid pigment dots (instantly recognizable!)
                val palRect = RectF(cx - r * 0.92f, cy - r * 0.82f, cx + r * 0.92f, cy + r * 0.82f)
                paintFill.color = softFill
                canvas.drawOval(palRect, paintFill)
                canvas.drawArc(palRect, 35f, 290f, false, paintIcon)
                // Palette thumb cutout curve
                canvas.drawArc(
                    RectF(cx + r * 0.1f, cy + r * 0.05f, cx + r * 0.92f, cy + r * 0.78f),
                    155f, 120f, false, paintIcon
                )
                // Pigment dots
                paintFill.color = color
                canvas.drawCircle(cx - r * 0.36f, cy - r * 0.25f, dp(2.2f), paintFill)
                canvas.drawCircle(cx + r * 0.05f, cy - r * 0.42f, dp(2.2f), paintFill)
                canvas.drawCircle(cx + r * 0.42f, cy - r * 0.18f, dp(2.2f), paintFill)
                canvas.drawCircle(cx - r * 0.28f, cy + r * 0.26f, dp(2.2f), paintFill)
            }
            IconKind.SETTINGS -> {
                // Bold gear with 8 prominent teeth + filled center ring
                paintFill.color = softFill
                canvas.drawCircle(cx, cy, r * 0.62f, paintFill)
                canvas.drawCircle(cx, cy, r * 0.56f, paintIcon)
                canvas.drawCircle(cx, cy, r * 0.22f, paintIcon)
                paintIcon.strokeWidth = dp(2.5f)
                for (deg in 0 until 360 step 45) {
                    val rad = Math.toRadians(deg.toDouble())
                    val x1 = cx + cos(rad).toFloat() * r * 0.62f
                    val y1 = cy + sin(rad).toFloat() * r * 0.62f
                    val x2 = cx + cos(rad).toFloat() * r * 0.95f
                    val y2 = cy + sin(rad).toFloat() * r * 0.95f
                    canvas.drawLine(x1, y1, x2, y2, paintIcon)
                }
            }
            IconKind.CARD -> {
                val rect = RectF(cx - r * 0.95f, cy - r * 0.66f, cx + r * 0.95f, cy + r * 0.66f)
                paintFill.color = softFill
                canvas.drawRoundRect(rect, dp(3f), dp(3f), paintFill)
                canvas.drawRoundRect(rect, dp(3f), dp(3f), paintIcon)
                canvas.drawLine(rect.left, cy - r * 0.15f, rect.right, cy - r * 0.15f, paintIcon)
                paintFill.color = color
                canvas.drawRoundRect(RectF(rect.right - r * 0.52f, rect.top + r * 0.24f, rect.right - r * 0.16f, rect.top + r * 0.56f), dp(1.5f), dp(1.5f), paintFill)
            }
            IconKind.PIL_BAR -> {
                // Top floating pill + bottom full bar
                val pillR = RectF(cx - r * 0.85f, cy - r * 0.78f, cx + r * 0.35f, cy - r * 0.18f)
                val barR = RectF(cx - r * 0.95f, cy + r * 0.22f, cx + r * 0.95f, cy + r * 0.78f)
                paintFill.color = softFill
                canvas.drawRoundRect(pillR, dp(6f), dp(6f), paintFill)
                canvas.drawRoundRect(barR, dp(3f), dp(3f), paintFill)
                canvas.drawRoundRect(pillR, dp(6f), dp(6f), paintIcon)
                canvas.drawRoundRect(barR, dp(3f), dp(3f), paintIcon)
            }
            IconKind.ALARM -> {
                paintFill.color = softFill
                canvas.drawCircle(cx, cy + r * 0.08f, r * 0.72f, paintFill)
                canvas.drawCircle(cx, cy + r * 0.08f, r * 0.72f, paintIcon)
                canvas.drawLine(cx, cy + r * 0.08f, cx, cy - r * 0.34f, paintIcon)
                canvas.drawLine(cx, cy + r * 0.08f, cx + r * 0.36f, cy + r * 0.22f, paintIcon)
                // Alarm bells
                canvas.drawLine(cx - r * 0.88f, cy - r * 0.55f, cx - r * 0.42f, cy - r * 0.92f, paintIcon)
                canvas.drawLine(cx + r * 0.88f, cy - r * 0.55f, cx + r * 0.42f, cy - r * 0.92f, paintIcon)
            }
            IconKind.DATA -> {
                // Clean stacked database cylinder
                val topOval = RectF(cx - r * 0.82f, cy - r * 0.80f, cx + r * 0.82f, cy - r * 0.32f)
                paintFill.color = softFill
                canvas.drawOval(topOval, paintFill)
                canvas.drawOval(topOval, paintIcon)
                canvas.drawLine(cx - r * 0.82f, cy - r * 0.56f, cx - r * 0.82f, cy + r * 0.52f, paintIcon)
                canvas.drawLine(cx + r * 0.82f, cy - r * 0.56f, cx + r * 0.82f, cy + r * 0.52f, paintIcon)
                canvas.drawArc(RectF(cx - r * 0.82f, cy - r * 0.22f, cx + r * 0.82f, cy + r * 0.26f), 0f, 180f, false, paintIcon)
                canvas.drawArc(RectF(cx - r * 0.82f, cy + r * 0.26f, cx + r * 0.82f, cy + r * 0.78f), 0f, 180f, false, paintIcon)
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

    private fun findHitIndex(x: Float, y: Float): Int {
        for (i in hitTargets.indices.reversed()) {
            if (hitTargets[i].rect.contains(x, y)) return i
        }
        return -1
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                val hit = findHitIndex(x, y)
                if (hit >= 0) {
                    pressedHitIndex = hit
                    invalidate()
                    return true
                }
                // Pass-through upper transparent Aurora fade halo!
                return y >= height - dp(96f)
            }
            MotionEvent.ACTION_CANCEL -> {
                if (pressedHitIndex >= 0) {
                    pressedHitIndex = -1
                    invalidate()
                }
                return false
            }
            MotionEvent.ACTION_UP -> {
                val prevPressed = pressedHitIndex
                pressedHitIndex = -1
                invalidate()
                val hit = findHitIndex(x, y)
                if (hit >= 0) {
                    val t = hitTargets[hit]
                    val nextCust = t.custSub ?: activeCustSub
                    val nextSet = t.setSub ?: activeSetSub
                    onNavigateListener?.invoke(t.mainTab, nextCust, nextSet)
                    performClick()
                    return true
                }
                return prevPressed >= 0
            }
        }
        return false
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
