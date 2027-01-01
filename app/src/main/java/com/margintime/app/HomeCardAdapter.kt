package com.margintime.app

import android.content.Context
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.util.DisplayMetrics
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs
import kotlin.math.sign

/**
 * Home Progressive Overlapping Layer Stack Adapter v2.2:
 * - Scroll Reveal 1x anti-kedip (revealedKeys)
 * - Progressive Overlapping Stack simetris di atas & bawah kartu tengah:
 *   Layer 2 menjorok masuk alami, Layer 3 makin masuk, Layer 4 makin dalam, dst.
 * - Blur nyata di APK Android (RenderEffect dalam true-dp untuk API 31+ & BlurMaskFilter fallback API < 31):
 *   Layer 1 = 0% (tajam), Layer 2 = sangat tipis, Layer 3-4 = bertahap, Layer 5 = jelas blur, Layer 6+ = pekat
 * - 3 kondisi warna + pengecualian wajib kartu Saat Ini (selalu 100% penuh walau di Layer 2+)
 * - Rentang Jam Jadwal (09:00-09:45) pada setiap kartu
 * - CenterLinearSmoothScroller untuk pendaratan 100% presisi FAB panah balik (↑ / ↓)
 */
class HomeCardAdapter(
    private val onCardClick: (CalendarEvent) -> Unit
) : RecyclerView.Adapter<HomeCardAdapter.CardVH>() {

    private var events: List<CalendarEvent> = emptyList()
    private var currentEventIndex: Int = -1
    private val revealedKeys = HashSet<String>()

    fun submitList(newEvents: List<CalendarEvent>, nowMillis: Long = System.currentTimeMillis()) {
        events = newEvents
        currentEventIndex = findFocusIndex(newEvents, nowMillis)
        notifyDataSetChanged()
    }

    fun getEvents(): List<CalendarEvent> = events

    fun getItemAt(position: Int): CalendarEvent? = events.getOrNull(position)

    fun getFocusIndex(): Int = currentEventIndex

    fun findFocusIndex(list: List<CalendarEvent>, nowMillis: Long): Int {
        if (list.isEmpty()) return -1
        val activeIdx = list.indexOfFirst { it.startMillis <= nowMillis && nowMillis < it.endMillis }
        if (activeIdx >= 0) return activeIdx
        val nextIdx = list.indexOfFirst { it.startMillis > nowMillis }
        return if (nextIdx >= 0) nextIdx else list.lastIndex
    }

    override fun getItemCount(): Int = events.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CardVH {
        val cardView = ScheduleCardView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        MotionUtils.attachPressSpring(cardView)
        return CardVH(cardView)
    }

    override fun onBindViewHolder(holder: CardVH, position: Int) {
        val event = events[position]
        val now = System.currentTimeMillis()
        val ctx = holder.cardView.context

        val status = when {
            event.endMillis <= now -> ScheduleCardView.CardStatus.PAST
            event.startMillis <= now && now < event.endMillis -> ScheduleCardView.CardStatus.CURRENT
            else -> ScheduleCardView.CardStatus.UPCOMING
        }

        val duration = NotificationHelper.formatDurationShort(event.startMillis, event.endMillis)
        val compactRange = NotificationHelper.formatCompactTimeRange(event.startMillis, event.endMillis)
        val nextEv = events.getOrNull(position + 1)
        val subTime = when (status) {
            ScheduleCardView.CardStatus.PAST -> "-"
            ScheduleCardView.CardStatus.CURRENT -> {
                val targetMillis = nextEv?.startMillis ?: event.endMillis
                "next: ${NotificationHelper.formatCountdownShort(targetMillis - now)}"
            }
            ScheduleCardView.CardStatus.UPCOMING -> {
                NotificationHelper.formatCountdownShort(event.startMillis - now)
            }
        }

        val style = MarginPrefs.getCardStyleForEvent(ctx, event)
        holder.cardView.bind(
            title = event.title,
            description = event.description,
            duration = duration,
            subTime = subTime,
            style = style,
            cardStatus = status,
            timeRange = compactRange,
            atCenterLayer = (position == currentEventIndex)
        )
        holder.cardView.setOnClickListener { onCardClick(event) }

        if (revealedKeys.add(event.stableKey) && !MotionUtils.isReducedMotion(ctx)) {
            val slidePx = 12f * ctx.resources.displayMetrics.density
            holder.cardView.alpha = 0f
            holder.cardView.translationY = slidePx
            holder.cardView.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(240L)
                .setInterpolator(MotionUtils.EASE_OUT)
                .start()
        } else {
            holder.cardView.animate().cancel()
        }
    }

    class CardVH(val cardView: ScheduleCardView) : RecyclerView.ViewHolder(cardView)

    class OverlapItemDecoration(private val overlapPx: Int) : RecyclerView.ItemDecoration() {
        override fun getItemOffsets(
            outRect: Rect,
            view: View,
            parent: RecyclerView,
            state: RecyclerView.State
        ) {
            val pos = parent.getChildAdapterPosition(view)
            if (pos > 0) {
                outRect.top = -overlapPx
            }
        }
    }

    /**
     * Custom SmoothScroller yang selalu mendaratkan titik tengah kartu target
     * tepat di titik tengah viewport RecyclerView (100% presisi dari atas maupun bawah).
     */
    class CenterLinearSmoothScroller(context: Context) : LinearSmoothScroller(context) {
        override fun calculateDtToFit(
            viewStart: Int,
            viewEnd: Int,
            boxStart: Int,
            boxEnd: Int,
            snapPreference: Int
        ): Int {
            return (boxStart + (boxEnd - boxStart) / 2) - (viewStart + (viewEnd - viewStart) / 2)
        }

        override fun calculateSpeedPerPixel(displayMetrics: DisplayMetrics): Float {
            return 72f / displayMetrics.densityDpi
        }
    }

    companion object {

        fun smoothScrollToCenter(recyclerView: RecyclerView, position: Int) {
            val lm = recyclerView.layoutManager ?: return
            if (position < 0) return
            val scroller = CenterLinearSmoothScroller(recyclerView.context).apply {
                targetPosition = position
            }
            lm.startSmoothScroll(scroller)
        }

        /**
         * Progressive Overlapping Stack + True 6-Layer Progressive Blur + Symmetrical Inward Tuck:
         * - Layer 1 (tengah): 0% blur, scale 1.00, translationY 0, Z paling depan
         * - Layer 2: blur sangat halus (1.2dp), menjorok alami di belakang Layer 1
         * - Layer 3: blur 2.6dp, menjorok masuk lebih dalam (-30dp ke arah tengah)
         * - Layer 4: blur 4.4dp, menjorok masuk lebih dalam (-74dp)
         * - Layer 5: blur 7.2dp (mulai jelas terlihat blur), menjorok lebih dalam (-128dp)
         * - Layer 6+: blur 11.5-15dp (pekat hingga tak terbaca), hanya menyisakan sedikit intipan
         */
        fun applyStackTransforms(recyclerView: RecyclerView) {
            val midY = recyclerView.height / 2f
            if (midY <= 0f) return
            val density = recyclerView.resources.displayMetrics.density
            val slotStepPx = 136f * density

            for (i in 0 until recyclerView.childCount) {
                val child: View = recyclerView.getChildAt(i)
                val childMidY = (child.top + child.bottom) / 2f
                val signedLayer = (childMidY - midY) / slotStepPx
                val absLayer = abs(signedLayer)

                // Progressive inward tuck symmetrically above (-) and below (+) Layer 1!
                val extraTuckDp = when {
                    absLayer <= 1.0f -> 0f
                    absLayer <= 2.0f -> (absLayer - 1.0f) * 30f
                    absLayer <= 3.0f -> 30f + (absLayer - 2.0f) * 44f
                    absLayer <= 4.0f -> 74f + (absLayer - 3.0f) * 54f
                    else -> 128f + (absLayer - 4.0f) * 62f
                }
                val inwardShiftPx = -sign(signedLayer) * extraTuckDp * density
                child.translationY = inwardShiftPx

                // Smooth progressive scale & subtle opacity taper
                val scale = (1.0f - absLayer * 0.068f).coerceIn(0.68f, 1.0f)
                val alpha = (1.0f - (absLayer - 0.5f).coerceAtLeast(0f) * 0.11f).coerceIn(0.42f, 1.0f)
                child.scaleX = scale
                child.scaleY = scale
                child.alpha = alpha

                // Center card always physically highest Z above overlapping layers
                val zOrder = (6f - absLayer.coerceAtMost(6f)) * 10f * density
                child.translationZ = zOrder
                child.elevation = 3f * density

                // Exact 6-layer progressive blur curve in true DP (scaled to pixels for RenderEffect!)
                val blurDp = when {
                    absLayer < 0.35f -> 0f // Layer 1: 0% blur (100% sharp)
                    absLayer < 1.35f -> ((absLayer - 0.35f) / 1.0f) * 1.25f // Layer 2: very subtle
                    absLayer < 2.35f -> 1.25f + ((absLayer - 1.35f) / 1.0f) * 1.45f // Layer 3: slightly more
                    absLayer < 3.35f -> 2.70f + ((absLayer - 2.35f) / 1.0f) * 1.85f // Layer 4: slightly more
                    absLayer < 4.35f -> 4.55f + ((absLayer - 3.35f) / 1.0f) * 2.85f // Layer 5: clearly blurred
                    else -> (7.40f + ((absLayer - 4.35f) * 4.2f)).coerceAtMost(15f) // Layer 6+: thick blur
                }

                if (child is ScheduleCardView) {
                    child.setCenterLayerFocus(absLayer < 0.42f)
                    child.setFallbackBlurDp(blurDp)
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val blurPx = blurDp * density
                    if (blurPx > 0.6f) {
                        child.setRenderEffect(
                            RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                        )
                    } else {
                        child.setRenderEffect(null)
                    }
                }
            }
        }
    }
}
