package com.margintime.app

import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

/**
 * Home Overlapping Layer Stack Adapter v2.1:
 * - Scroll Reveal 1x anti-kedip (tracked via revealedKeys, tidak mengulang animasi saat scroll tipis)
 * - Overlapping Layer Stack ala kartu payment via negative OverlapItemDecoration + dynamic Z-order
 * - Progressive Blur bertingkat: kartu tengah 0% blur tajam, layer 1 blur ringan, layer 2+ semakin blur
 * - Tinggi kartu dinamis (WRAP_CONTENT) agar teks deskripsi panjang tidak pernah terpotong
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
            ambientGlow = status == ScheduleCardView.CardStatus.CURRENT
        )
        holder.cardView.setOnClickListener { onCardClick(event) }

        // Scroll Reveal 1x Anti-Flicker: only animate first appearance of this stableKey!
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
            holder.cardView.translationY = 0f
        }
    }

    class CardVH(val cardView: ScheduleCardView) : RecyclerView.ViewHolder(cardView)

    /**
     * ItemDecoration dengan margin vertikal negatif agar kartu di atas dan bawah
     * menempel bertumpuk di belakang kartu tengah (Overlapping Layer Stack ala payment card).
     */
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

    companion object {
        /**
         * Overlapping Layer Stack + Zoom In menuju tengah + Dynamic Z-Order + Progressive Blur bertingkat:
         * - Kartu Tengah: 0% blur, scale 1.0, Z paling depan + smooth ambient glow
         * - Layer 1 (tepat atas/bawah): blur ringan (~2.4px), scale ~0.92, sedikit di belakang
         * - Layer 2+ (semakin jauh): semakin blur (~5.5-8.5px), scale ~0.84, di belakang layer 1
         */
        fun applyStackTransforms(recyclerView: RecyclerView) {
            val midY = recyclerView.height / 2f
            if (midY <= 0f) return
            val density = recyclerView.resources.displayMetrics.density

            for (i in 0 until recyclerView.childCount) {
                val child: View = recyclerView.getChildAt(i)
                val childMidY = (child.top + child.bottom) / 2f
                val distPx = abs(midY - childMidY)
                val distRatio = (distPx / midY).coerceIn(0f, 1.5f)

                val scale = (1.0f - distRatio * 0.15f).coerceIn(0.83f, 1.0f)
                val alpha = (1.0f - distRatio * 0.30f).coerceIn(0.62f, 1.0f)

                child.scaleX = scale
                child.scaleY = scale
                child.alpha = alpha

                // Higher Z for card closest to center -> physically sits ON TOP of overlapping siblings!
                val zOrder = (1f - distRatio.coerceAtMost(1f)) * 32f * density
                child.translationZ = zOrder
                child.elevation = 4f * density

                if (child is ScheduleCardView) {
                    child.setCenterAmbientGlow(distRatio < 0.25f)
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val blurRadius = when {
                        distRatio < 0.22f -> 0f // Center card: 0% blur (100% sharp!)
                        distRatio < 0.65f -> ((distRatio - 0.22f) / 0.43f) * 3.0f // Layer 1: light blur
                        else -> 3.0f + ((distRatio - 0.65f) / 0.85f) * 5.8f // Layer 2+: progressively stronger blur
                    }.coerceIn(0f, 9f)

                    if (blurRadius > 0.35f) {
                        child.setRenderEffect(
                            RenderEffect.createBlurEffect(blurRadius, blurRadius, Shader.TileMode.CLAMP)
                        )
                    } else {
                        child.setRenderEffect(null)
                    }
                }
            }
        }
    }
}
