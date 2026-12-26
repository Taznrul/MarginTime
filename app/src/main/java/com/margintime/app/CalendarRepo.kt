package com.margintime.app

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.util.Calendar

data class CalendarEvent(
    val id: Long,
    val title: String,
    val startMillis: Long,
    val endMillis: Long
)

object CalendarRepo {

    fun hasCalendarPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun getTodayEvents(context: Context): List<CalendarEvent> {
        val (startOfDay, endOfDay) = getDayRangeMillis(dayOffset = 0)
        return queryInstances(context, startOfDay, endOfDay)
    }

    fun getCurrentEvent(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): CalendarEvent? {
        return getTodayEvents(context).firstOrNull { event ->
            event.startMillis <= nowMillis && nowMillis < event.endMillis
        }
    }

    fun getNextUpcomingEvent(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): CalendarEvent? {
        return getTodayEvents(context).firstOrNull { event ->
            event.startMillis > nowMillis
        }
    }

    fun getNextSchedulableEvent(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): CalendarEvent? {
        val todayNext = getNextUpcomingEvent(context, nowMillis)
        if (todayNext != null) {
            return todayNext
        }
        val (tomorrowStart, tomorrowEnd) = getDayRangeMillis(dayOffset = 1)
        return queryInstances(context, tomorrowStart, tomorrowEnd).firstOrNull { event ->
            event.startMillis > nowMillis
        }
    }

    private fun getDayRangeMillis(dayOffset: Int): Pair<Long, Long> {
        val startCal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = Calendar.getInstance().apply {
            timeInMillis = startCal.timeInMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return startCal.timeInMillis to endCal.timeInMillis
    }

    private fun queryInstances(
        context: Context,
        rangeStartMillis: Long,
        rangeEndMillis: Long
    ): List<CalendarEvent> {
        if (!hasCalendarPermission(context)) {
            return emptyList()
        }

        val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(uriBuilder, rangeStartMillis)
        ContentUris.appendId(uriBuilder, rangeEndMillis)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.SELF_ATTENDEE_STATUS
        )

        val selection =
            "${CalendarContract.Instances.ALL_DAY} = 0 AND ${CalendarContract.Instances.VISIBLE} = 1"
        val sortOrder = "${CalendarContract.Instances.BEGIN} ASC"

        val events = mutableListOf<CalendarEvent>()
        try {
            context.contentResolver.query(
                uriBuilder.build(),
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idxId = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val idxTitle = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val idxBegin = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val idxEnd = cursor.getColumnIndex(CalendarContract.Instances.END)
                val idxAllDay = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
                val idxStatus = cursor.getColumnIndex(CalendarContract.Instances.SELF_ATTENDEE_STATUS)

                while (cursor.moveToNext()) {
                    val isAllDay = if (idxAllDay >= 0) cursor.getInt(idxAllDay) != 0 else false
                    if (isAllDay) continue

                    val attendeeStatus = if (idxStatus >= 0 && !cursor.isNull(idxStatus)) {
                        cursor.getInt(idxStatus)
                    } else {
                        CalendarContract.Attendees.ATTENDEE_STATUS_NONE
                    }
                    if (attendeeStatus == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) {
                        continue
                    }

                    val eventId = if (idxId >= 0) cursor.getLong(idxId) else 0L
                    val rawTitle = if (idxTitle >= 0) cursor.getString(idxTitle) else null
                    val title = rawTitle?.trim().takeUnless { it.isNullOrEmpty() } ?: "Tanpa Judul"
                    val begin = if (idxBegin >= 0) cursor.getLong(idxBegin) else 0L
                    val end = if (idxEnd >= 0) cursor.getLong(idxEnd) else 0L

                    if (begin > 0L && end > begin) {
                        events.add(
                            CalendarEvent(
                                id = eventId,
                                title = title,
                                startMillis = begin,
                                endMillis = end
                            )
                        )
                    }
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: Exception) {
            return emptyList()
        }

        return events
    }
}
