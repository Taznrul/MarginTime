package com.margintime.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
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
 * Bar Tunda dengan Mekanisme Trek Menantang Acak (8 variasi pola).
 * - Awal: teks "Tunda [X] menit" di kiri lingkaran geser (○) di kanan.
 * - Saat ditekan & digeser: teks hilang dan digantikan 1 trek acak; parent menampilkan
 *   gradasi merah peringatan di separuh layar atas.
 * - Saat mencapai ujung kiri (Finish): panggil onSnoozeCompleted().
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

        val padX = dp(26f)
        val startX = w - padX
        val endX = padX
        val midY = h / 2f
        val amp = (h * 0.28f).coerceAtLeast(dp(8f))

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
        // Starts smoothly at 0 near t=0 and finishes at 0 near t=1
        val env = when {
            t < 0.08f -> t / 0.08f
            t > 0.92f -> (1f - t) / 0.08f
            else -> 1f
        }
        val raw = when (pattern % PATTERN_COUNT) {
            0 -> {
                // 1. Sharp Zigzag (zigzag tajam)
                val seg = (t * 7f) % 2f
                if (seg < 1f) (seg * 2f - 1f) else (1f - (seg - 1f) * 2f)
            }
            1 -> {
                // 2. Smooth Wave (gelombang)
                sin(t * PI * 4.0).toFloat()
            }
            2 -> {
                // 3. Broken Stepped (patah-patah)
                when {
                    t < 0.22f -> 0f
                    t < 0.42f -> -0.95f
                    t < 0.62f -> 0.85f
                    t < 0.80f -> -0.75f
                    else -> 0f
                }
            }
            3 -> {
                // 4. Winding S-Curves (berliku)
                sin(t * PI * 3.0).toFloat() * 0.95f + sin(t * PI * 6.0).toFloat() * 0.25f
            }
            4 -> {
                // 5. Staircase (tangga)
                val step = ((t * 5f).toInt() % 2)
                if (step == 0) -0.85f else 0.85f
            }
            5 -> {
                // 6. Double Peak Mountain (puncak ganda)
                val p1 = -1f + abs(t - 0.32f) * 5.2f
                val p2 = -1f + abs(t - 0.68f) * 5.2f
                minOf(p1, p2).coerceIn(-1f, 0.9f)
            }
            6 -> {
                // 7. Sawtooth Lightning (petir gergaji)
                ((t * 5f) % 1f) * 2f - 1f
            }
            else -> {
                // 8. Sine-Step Hybrid (gelombang tangga)
                if (t < 0.5f) sin(t * PI * 6.0).toFloat() else if (t < 0.75f) -0.9f else 0.9f
            }
        }
        return (raw * env).coerceIn(-1f, 1f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val inset = dp(2f)
        barRect.set(inset, inset, w - inset, h - inset)
        val radius = h / 2f

        // Accented dark frame bar
        bgPaint.shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(
                if (isDragging) Color.parseColor("#241114") else Color.parseColor("#181A1F"),
                if (isDragging) Color.parseColor("#160B0D") else Color.parseColor("#121418")
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(barRect, radius, radius, bgPaint)
        bgPaint.shader = null

        borderPaint.strokeWidth = dp(1.5f)
        borderPaint.color = when {
            isOffTrack -> Color.parseColor("#FF1744")
            isDragging -> Color.parseColor("#F59E0B")
            else -> Color.argb(46, 237, 237, 239)
        }
        canvas.drawRoundRect(barRect, radius, radius, borderPaint)

        if (!isDragging) {
            // Idle state: "Tunda [X] menit" on left + circle handle on right
            textPaint.textSize = dp(14f)
            textPaint.color = Color.parseColor("#E2E8F0")
            val textX = (w - dp(44f)) / 2f
            val textY = h / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText("Tunda $snoozeMinutes menit", textX, textY, textPaint)

            val hx = w - dp(26f)
            val hy = h / 2f
            drawHandle(canvas, hx, hy, dp(16f))
        } else if (sampledPoints.size >= 2) {
            // Active drag state: text disappears, random challenging track appears!
            fullPath.reset()
            fullPath.moveTo(sampledPoints[0].x, sampledPoints[0].y)
            for (i in 1 until sampledPoints.size) {
                fullPath.lineTo(sampledPoints[i].x, sampledPoints[i].y)
            }

            trackBgPaint.strokeWidth = dp(4f)
            trackBgPaint.color = Color.argb(120, 148, 163, 184)
            canvas.drawPath(fullPath, trackBgPaint)

            val activeIdx = (currentProgress * (sampledPoints.size - 1)).toInt().coerceIn(0, sampledPoints.lastIndex)
            progressPath.reset()
            progressPath.moveTo(sampledPoints[0].x, sampledPoints[0].y)
            for (i in 1..activeIdx) {
                progressPath.lineTo(sampledPoints[i].x, sampledPoints[i].y)
            }

            trackActivePaint.strokeWidth = dp(4.5f)
            trackActivePaint.color = if (isOffTrack) Color.parseColor("#FF1744") else Color.parseColor("#F59E0B")
            canvas.drawPath(progressPath, trackActivePaint)

            // Finish dot on far left
            val endPt = sampledPoints.last()
            handlePaint.color = Color.parseColor("#00E676")
            canvas.drawCircle(endPt.x, endPt.y, dp(6f), handlePaint)

            // Draggable circle following the track
            drawHandle(canvas, handlePoint.x, handlePoint.y, dp(16f))
        }
    }

    private fun drawHandle(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        handlePaint.color = when {
            isOffTrack -> Color.parseColor("#FF1744")
            isDragging -> Color.parseColor("#F59E0B")
            else -> Color.parseColor("#F8FAFC")
        }
        canvas.drawCircle(cx, cy, r, handlePaint)

        borderPaint.strokeWidth = dp(2.2f)
        borderPaint.color = Color.parseColor("#0F172A")
        canvas.drawCircle(cx, cy, r - dp(3f), borderPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (sampledPoints.isEmpty()) rebuildTrackPoints()
        if (sampledPoints.isEmpty()) return false

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                val startPt = sampledPoints.first()
                val dist = hypot(event.x - startPt.x, event.y - startPt.y)
                if (dist <= dp(42f)) {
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

                // Find nearest point on track ahead of or near current index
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
