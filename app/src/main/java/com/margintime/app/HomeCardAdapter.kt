package com.margintime.app

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

class HomeCardAdapter(
    private val onCardClick: (CalendarEvent) -> Unit
) : RecyclerView.Adapter<HomeCardAdapter.CardVH>() {

    private var events: List<CalendarEvent> = emptyList()
    private var currentEventIndex: Int = -1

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
        val density = parent.resources.displayMetrics.density
        val cardView = ScheduleCardView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (198 * density).toInt()
            ).apply {
                topMargin = (8 * density).toInt()
                bottomMargin = (8 * density).toInt()
            }
        }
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
            cardStatus = status
        )
        holder.cardView.setOnClickListener { onCardClick(event) }
    }

    class CardVH(val cardView: ScheduleCardView) : RecyclerView.ViewHolder(cardView)

    companion object {
        /**
         * Scroll Reveal + Zoom In menuju tengah + Blur-to-Focus pada ujung atas & bawah layar.
         */
        fun applyStackTransforms(recyclerView: RecyclerView) {
            val midY = recyclerView.height / 2f
            if (midY <= 0f) return

            for (i in 0 until recyclerView.childCount) {
                val child: View = recyclerView.getChildAt(i)
                val childMidY = (child.top + child.bottom) / 2f
                val distRatio = (abs(midY - childMidY) / midY).coerceIn(0f, 1.2f)

                val scale = (1.0f - distRatio * 0.14f).coerceIn(0.84f, 1.0f)
                val alpha = (1.0f - distRatio * 0.36f).coerceIn(0.55f, 1.0f)

                child.scaleX = scale
                child.scaleY = scale
                child.alpha = alpha
                child.elevation = (1f - distRatio.coerceAtMost(1f)) * 18f

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val blurRadius = ((distRatio - 0.38f) * 9f).coerceIn(0f, 7f)
                    if (blurRadius > 0.6f) {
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
