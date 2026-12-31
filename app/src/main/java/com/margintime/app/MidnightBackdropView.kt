package com.margintime.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * Canvas 60% Midnight Royal Blue berdimensi:
 * - Dasar #060A13 dengan vignette gelap #04070E
 * - Ambient radial depth #0E182E yang mendukung geser parallax halus
 * - Lapisan tekstur micro-grain tipis (~2%) deterministik berbiaya memori super ringan
 */
class MidnightBackdropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var parallaxOffsetPx: Float = 0f
    private var ambientTint: Int = Color.parseColor("#0E182E")

    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val depthPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val grainPaint = Paint().apply {
        isFilterBitmap = false
        shader = BitmapShader(getOrCreateGrainTile(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    fun setParallaxOffset(offsetPx: Float) {
        if (parallaxOffsetPx != offsetPx) {
            parallaxOffsetPx = offsetPx
            invalidate()
        }
    }

    fun setAmbientAccent(color: Int) {
        if (ambientTint != color) {
            ambientTint = color
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // Base Deep Midnight Navy
        basePaint.color = Color.parseColor("#060A13")
        canvas.drawRect(0f, 0f, w, h, basePaint)

        // Ambient Radial Depth (#0E182E -> 0% alpha) shifting gently with parallax
        val cx = w * 0.5f + parallaxOffsetPx
        val cy = h * 0.28f
        val r = maxOf(w, h) * 0.78f
        depthPaint.shader = RadialGradient(
            cx, cy, r,
            intArrayOf(
                Color.argb(235, Color.red(ambientTint), Color.green(ambientTint), Color.blue(ambientTint)),
                Color.argb(95, 14, 24, 46),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, depthPaint)
        depthPaint.shader = null

        // Subtle outer vignette darkening to #04070E
        vignettePaint.shader = RadialGradient(
            w * 0.5f, h * 0.45f, maxOf(w, h) * 0.78f,
            intArrayOf(Color.TRANSPARENT, Color.argb(145, 4, 7, 14)),
            floatArrayOf(0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, vignettePaint)
        vignettePaint.shader = null

        // Subtle ~2% micro-grain texture for dimensional depth
        canvas.drawRect(0f, 0f, w, h, grainPaint)
    }

    companion object {
        private var cachedGrain: Bitmap? = null

        private fun getOrCreateGrainTile(): Bitmap {
            cachedGrain?.let { if (!it.isRecycled) return it }
            val size = 64
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            var seed = 0x5A17C3E1
            for (y in 0 until size) {
                for (x in 0 until size) {
                    seed = seed * 1664525 + 1013904223
                    val v = (seed ushr 24) and 0xFF
                    // Ultra-subtle ~2% grain (alpha max 6 of 255)
                    val lum = if (v > 128) 239 else 12
                    val alpha = (v % 6)
                    bmp.setPixel(x, y, Color.argb(alpha, lum, lum, (lum + 12).coerceAtMost(255)))
                }
            }
            cachedGrain = bmp
            return bmp
        }
    }
}
