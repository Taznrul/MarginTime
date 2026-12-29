package com.margintime.app

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.util.Calendar
import java.util.concurrent.Executors

object CalendarRepo {

    private val syncExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun hasCalendarPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Rentang 3 minggu: Minggu kemarin (Senin 00:00), Minggu ini, dan Minggu depan (Minggu 23:59:59).
     */
    fun getThreeWeekRangeMillis(): Pair<Long, Long> {
        val startCal = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            add(Calendar.WEEK_OF_YEAR, -1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = Calendar.getInstance().apply {
            timeInMillis = startCal.timeInMillis
            add(Calendar.DAY_OF_YEAR, 20)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return startCal.timeInMillis to endCal.timeInMillis
    }

    fun getThreeWeekEvents(context: Context): List<CalendarEvent> {
        val (rangeStart, rangeEnd) = getThreeWeekRangeMillis()
        val cachedIcal = MarginPrefs.getCachedIcalEvents(context)
            .filter { it.endMillis >= rangeStart && it.startMillis <= rangeEnd }
        if (cachedIcal.isNotEmpty()) {
            return cachedIcal.sortedBy { it.startMillis }
        }
        if (hasCalendarPermission(context)) {
            return queryDeviceInstances(context, rangeStart, rangeEnd)
        }
        return emptyList()
    }

    fun getTodayEvents(context: Context): List<CalendarEvent> {
        val (startOfDay, endOfDay) = getDayRangeMillis(0)
        val cached = MarginPrefs.getCachedIcalEvents(context)
            .filter { it.endMillis >= startOfDay && it.startMillis <= endOfDay }
        if (cached.isNotEmpty()) {
            return cached.sortedBy { it.startMillis }
        }
        return queryDeviceInstances(context, startOfDay, endOfDay)
    }

    fun getCurrentEvent(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): CalendarEvent? {
        return getThreeWeekEvents(context).firstOrNull { event ->
            event.startMillis <= nowMillis && nowMillis < event.endMillis
        }
    }

    fun getNextUpcomingEvent(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): CalendarEvent? {
        return getThreeWeekEvents(context).firstOrNull { event ->
            event.startMillis > nowMillis
        }
    }

    fun getNextSchedulableEvent(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): CalendarEvent? {
        return getNextUpcomingEvent(context, nowMillis)
    }

    fun syncIcalAsync(
        context: Context,
        icalUrl: String,
        onComplete: (success: Boolean, count: Int, changed: Boolean, error: String?) -> Unit
    ) {
        val appContext = context.applicationContext
        syncExecutor.execute {
            try {
                val (start, end) = getThreeWeekRangeMillis()
                val parsed = IcalParser.downloadAndParse(icalUrl, start, end)
                val changed = MarginPrefs.saveCachedIcalEvents(appContext, parsed)
                val updatedSettings = MarginPrefs.getSettings(appContext).copy(
                    icalUrl = icalUrl.trim(),
                    lastSyncMillis = System.currentTimeMillis()
                )
                MarginPrefs.saveSettings(appContext, updatedSettings)
                AlarmScheduler.scheduleNextEventAlarm(appContext)
                if (OverlayService.isRunning) {
                    OverlayService.requestRefresh(appContext)
                }
                mainHandler.post { onComplete(true, parsed.size, changed, null) }
            } catch (e: Exception) {
                mainHandler.post {
                    onComplete(false, 0, false, e.message ?: "Gagal membaca link iCal")
                }
            }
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

    private fun queryDeviceInstances(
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
            CalendarContract.Instances.DESCRIPTION,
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
                val idxDesc = cursor.getColumnIndex(CalendarContract.Instances.DESCRIPTION)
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
                    val desc = if (idxDesc >= 0) cursor.getString(idxDesc)?.trim().orEmpty() else ""
                    val begin = if (idxBegin >= 0) cursor.getLong(idxBegin) else 0L
                    val end = if (idxEnd >= 0) cursor.getLong(idxEnd) else 0L

                    if (begin > 0L && end > begin) {
                        events.add(
                            CalendarEvent(
                                id = eventId,
                                title = title,
                                description = desc,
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
