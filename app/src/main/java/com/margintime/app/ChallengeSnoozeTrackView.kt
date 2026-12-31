package com.margintime.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Bar Tunda dengan Mekanisme Trek Menantang Acak (8 variasi pola) v2.1:
 * - Lingkaran geser di kanan sangat kontras berwarna MERAH MENYALA (#FF2E4C) + halo lembut
 *   dan panah arah kiri halus agar langsung terlihat jelas untuk ditarik kanan -> kiri.
 * - Saat ditekan & digeser: teks hilang, muncul 1 trek acak; separuh layar atas memunculkan
 *   gradasi merah peringatan + teks peringatan.
 * - Saat finish ujung kiri: getar & panggil onSnoozeCompleted().
 */
class ChallengeSnoozeTrackView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onDragStateChanged: ((isDragging: Boolean, progress: Float) -> Unit)? = null
    var onSnoozeCompleted: (() -> Unit)? = null

    private var snoozeMinutes: Int = 5
    private var patternIndex: Int = Random.nextInt(PATTERN_COUNT)
    private var isDragging = false
    private var isOffTrack = false
    private var currentProgress = 0f // 0f (right start) -> 1f (left finish)
    private var handlePoint = PointF()

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val trackBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val trackActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val chevronPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
        fontFeatureSettings = "tnum"
    }

    private val barRect = RectF()
    private val fullPath = Path()
    private val progressPath = Path()
    private val sampledPoints = mutableListOf<PointF>()

    fun configure(minutes: Int, randomizePattern: Boolean = true) {
        snoozeMinutes = minutes.coerceIn(1, 60)
        if (randomizePattern) {
            patternIndex = Random.nextInt(PATTERN_COUNT)
        }
        resetDrag()
    }

    fun resetDrag() {
        isDragging = false
        isOffTrack = false
        currentProgress = 0f
        rebuildTrackPoints()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildTrackPoints()
    }

    private fun rebuildTrackPoints() {
        sampledPoints.clear()
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val padX = (h * 0.5f).coerceIn(dp(18f), dp(28f))
        val startX = w - padX
        val endX = padX
        val midY = h / 2f
        val amp = (h * 0.27f).coerceAtLeast(dp(6f))

        val steps = 80
        for (i in 0..steps) {
            val t = i.toFloat() / steps // 0 = right, 1 = left
            val x = startX + (endX - startX) * t
            val yOffset = evaluatePattern(patternIndex, t) * amp
            sampledPoints.add(PointF(x, midY + yOffset))
        }

        if (sampledPoints.isNotEmpty()) {
            val idx = (currentProgress * (sampledPoints.size - 1)).toInt().coerceIn(0, sampledPoints.lastIndex)
            handlePoint.set(sampledPoints[idx])
        }
    }

    private fun evaluatePattern(pattern: Int, t: Float): Float {
        val env = when {
            t < 0.08f -> t / 0.08f
            t > 0.92f -> (1f - t) / 0.08f
            else -> 1f
        }
        val raw = when (pattern % PATTERN_COUNT) {
            0 -> {
                val seg = (t * 7f) % 2f
                if (seg < 1f) (seg * 2f - 1f) else (1f - (seg - 1f) * 2f)
            }
            1 -> sin(t * PI * 4.0).toFloat()
            2 -> when {
                t < 0.22f -> 0f
                t < 0.42f -> -0.95f
                t < 0.62f -> 0.85f
                t < 0.80f -> -0.75f
                else -> 0f
            }
            3 -> sin(t * PI * 3.0).toFloat() * 0.95f + sin(t * PI * 6.0).toFloat() * 0.25f
            4 -> if (((t * 5f).toInt() % 2) == 0) -0.85f else 0.85f
            5 -> {
                val p1 = -1f + abs(t - 0.32f) * 5.2f
                val p2 = -1f + abs(t - 0.68f) * 5.2f
                minOf(p1, p2).coerceIn(-1f, 0.9f)
            }
            6 -> ((t * 5f) % 1f) * 2f - 1f
            else -> if (t < 0.5f) sin(t * PI * 6.0).toFloat() else if (t < 0.75f) -0.9f else 0.9f
        }
        return (raw * env).coerceIn(-1f, 1f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val inset = dp(1.5f)
        barRect.set(inset, inset, w - inset, h - inset)
        val radius = h / 2f

        bgPaint.shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(
                if (isDragging) Color.parseColor("#280D14") else Color.parseColor("#0D1526"),
                if (isDragging) Color.parseColor("#16080D") else Color.parseColor("#09101E")
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(barRect, radius, radius, bgPaint)
        bgPaint.shader = null

        borderPaint.strokeWidth = dp(1.4f)
        borderPaint.color = when {
            isOffTrack -> Color.parseColor("#FF2E4C")
            isDragging -> Color.parseColor("#F5B841")
            else -> Color.argb(65, 255, 46, 76)
        }
        canvas.drawRoundRect(barRect, radius, radius, borderPaint)

        val handleR = (h * 0.34f).coerceIn(dp(11f), dp(18f))

        if (!isDragging) {
            // Idle state: "Tunda [X] menit" on left + BLAZING RED high-contrast handle on right!
            textPaint.textSize = (h * 0.25f).coerceIn(dp(10.5f), dp(14.5f))
            textPaint.color = Color.parseColor("#EFF4FF")
            val textX = (w - handleR * 2.6f) / 2f
            val textY = h / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText("Tunda $snoozeMinutes menit", textX, textY, textPaint)

            val hx = w - (h * 0.5f).coerceIn(dp(18f), dp(28f))
            val hy = h / 2f
            drawHandle(canvas, hx, hy, handleR, showLeftChevron = true)
        } else if (sampledPoints.size >= 2) {
            fullPath.reset()
            fullPath.moveTo(sampledPoints[0].x, sampledPoints[0].y)
            for (i in 1 until sampledPoints.size) {
                fullPath.lineTo(sampledPoints[i].x, sampledPoints[i].y)
            }

            trackBgPaint.strokeWidth = dp(3.8f)
            trackBgPaint.color = Color.argb(95, 138, 158, 192)
            canvas.drawPath(fullPath, trackBgPaint)

            val activeIdx = (currentProgress * (sampledPoints.size - 1)).toInt().coerceIn(0, sampledPoints.lastIndex)
            progressPath.reset()
            progressPath.moveTo(sampledPoints[0].x, sampledPoints[0].y)
            for (i in 1..activeIdx) {
                progressPath.lineTo(sampledPoints[i].x, sampledPoints[i].y)
            }

            trackActivePaint.strokeWidth = dp(4.2f)
            trackActivePaint.color = if (isOffTrack) Color.parseColor("#FF2E4C") else Color.parseColor("#F5B841")
            canvas.drawPath(progressPath, trackActivePaint)

            // Finish dot on far left
            val endPt = sampledPoints.last()
            handlePaint.color = Color.parseColor("#22C55E")
            canvas.drawCircle(endPt.x, endPt.y, dp(5.5f), handlePaint)

            // Active handle following track
            drawHandle(canvas, handlePoint.x, handlePoint.y, handleR, showLeftChevron = false)
        }
    }

    private fun drawHandle(canvas: Canvas, cx: Float, cy: Float, r: Float, showLeftChevron: Boolean) {
        val coreColor = when {
            isOffTrack -> Color.parseColor("#FF1744")
            isDragging -> Color.parseColor("#FF2E4C")
            else -> Color.parseColor("#FF2E4C") // High-contrast blazing red in idle too!
        }

        // Soft glowing red halo around handle
        glowPaint.shader = RadialGradient(
            cx, cy, r * 1.65f,
            intArrayOf(
                Color.argb(145, Color.red(coreColor), Color.green(coreColor), Color.blue(coreColor)),
                Color.TRANSPARENT
            ),
            floatArrayOf(0.35f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r * 1.65f, glowPaint)
        glowPaint.shader = null

        // Bright blazing red sphere
        handlePaint.shader = RadialGradient(
            cx - r * 0.25f, cy - r * 0.25f, r * 1.25f,
            intArrayOf(Color.parseColor("#FF6B81"), coreColor, Color.parseColor("#B91C1C")),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, handlePaint)
        handlePaint.shader = null

        // Crisp white highlight ring
        borderPaint.strokeWidth = dp(1.5f)
        borderPaint.color = Color.argb(215, 255, 255, 255)
        canvas.drawCircle(cx, cy, r - dp(1f), borderPaint)

        // Subtle left-drag chevron inside red handle so pull direction is effortless
        if (showLeftChevron) {
            chevronPaint.color = Color.WHITE
            chevronPaint.strokeWidth = dp(1.8f)
            val cw = r * 0.30f
            val ch = r * 0.34f
            val p = Path().apply {
                moveTo(cx + cw * 0.45f, cy - ch)
                lineTo(cx - cw * 0.65f, cy)
                lineTo(cx + cw * 0.45f, cy + ch)
            }
            canvas.drawPath(p, chevronPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (sampledPoints.isEmpty()) rebuildTrackPoints()
        if (sampledPoints.isEmpty()) return false

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                val startPt = sampledPoints.first()
                val dist = hypot(event.x - startPt.x, event.y - startPt.y)
                if (dist <= dp(44f)) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    isDragging = true
                    isOffTrack = false
                    currentProgress = 0f
                    handlePoint.set(startPt)
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onDragStateChanged?.invoke(true, 0f)
                    invalidate()
                    return true
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (!isDragging) return false

                val curIdx = (currentProgress * (sampledPoints.size - 1)).toInt()
                val searchStart = (curIdx - 6).coerceAtLeast(0)
                val searchEnd = (curIdx + 12).coerceAtMost(sampledPoints.lastIndex)

                var bestIdx = curIdx
                var bestDist = Float.MAX_VALUE
                for (i in searchStart..searchEnd) {
                    val pt = sampledPoints[i]
                    val d = hypot(event.x - pt.x, event.y - pt.y)
                    if (d < bestDist) {
                        bestDist = d
                        bestIdx = i
                    }
                }

                val tolerance = dp(34f)
                if (bestDist <= tolerance) {
                    isOffTrack = false
                    currentProgress = bestIdx.toFloat() / (sampledPoints.size - 1)
                    handlePoint.set(sampledPoints[bestIdx])
                    onDragStateChanged?.invoke(true, currentProgress)

                    if (currentProgress >= 0.96f) {
                        isDragging = false
                        isOffTrack = false
                        onDragStateChanged?.invoke(false, 1f)
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        onSnoozeCompleted?.invoke()
                    }
                } else {
                    isOffTrack = true
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isDragging) {
                    parent?.requestDisallowInterceptTouchEvent(false)
                    isDragging = false
                    isOffTrack = false
                    currentProgress = 0f
                    if (sampledPoints.isNotEmpty()) {
                        handlePoint.set(sampledPoints.first())
                    }
                    onDragStateChanged?.invoke(false, 0f)
                    invalidate()
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    companion object {
        const val PATTERN_COUNT = 8
    }
}
