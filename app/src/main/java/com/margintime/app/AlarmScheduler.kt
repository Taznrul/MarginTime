package com.margintime.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object AlarmScheduler {

    const val ACTION_TRIGGER_ALARM = "com.margintime.app.ACTION_TRIGGER_ALARM"

    const val EXTRA_EVENT_ID = "extra_event_id"
    const val EXTRA_EVENT_TITLE = "extra_event_title"
    const val EXTRA_EVENT_DESC = "extra_event_desc"
    const val EXTRA_EVENT_START = "extra_event_start"
    const val EXTRA_EVENT_END = "extra_event_end"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    const val EXTRA_REPLAY_REMAINING = "extra_replay_remaining"
    const val EXTRA_IS_TEST = "extra_is_test"

    private const val REQUEST_CODE_EVENT_ALARM = 1001
    private const val REQUEST_CODE_SNOOZE_ALARM = 1002
    private const val REQUEST_CODE_SHOW_INTENT = 1003
    private const val REQUEST_CODE_REPLAY_ALARM = 1004

    fun scheduleNextEventAlarm(
        context: Context,
        fromMillis: Long = System.currentTimeMillis()
    ): CalendarEvent? {
        val nextEvent = CalendarRepo.getNextSchedulableEvent(context, fromMillis)
        if (nextEvent == null) {
            cancelEventAlarm(context)
            return null
        }

        val settings = MarginPrefs.getSettings(context)
        val replayCount = if (settings.replayEnabled) settings.replayMaxCount else 0

        scheduleExactAlarmClock(
            context = context,
            triggerAtMillis = nextEvent.startMillis,
            requestCode = REQUEST_CODE_EVENT_ALARM,
            eventId = nextEvent.id,
            title = nextEvent.title,
            description = nextEvent.description,
            startMillis = nextEvent.startMillis,
            endMillis = nextEvent.endMillis,
            isSnooze = false,
            replayRemaining = replayCount
        )
        return nextEvent
    }

    fun scheduleSnooze(
        context: Context,
        title: String,
        description: String,
        eventStartMillis: Long,
        eventEndMillis: Long,
        minutes: Int = MarginPrefs.getAlarmCustom(context).snoozeMinutes
    ): Long {
        val triggerAtMillis = System.currentTimeMillis() + minutes.coerceIn(1, 60) * 60_000L
        scheduleExactAlarmClock(
            context = context,
            triggerAtMillis = triggerAtMillis,
            requestCode = REQUEST_CODE_SNOOZE_ALARM,
            eventId = -1L,
            title = title,
            description = description,
            startMillis = eventStartMillis,
            endMillis = eventEndMillis,
            isSnooze = true,
            replayRemaining = 0
        )
        return triggerAtMillis
    }

    fun scheduleReplay(
        context: Context,
        title: String,
        description: String,
        eventStartMillis: Long,
        eventEndMillis: Long,
        intervalMinutes: Int,
        remainingCount: Int
    ) {
        if (remainingCount <= 0) return
        val triggerAtMillis = System.currentTimeMillis() + intervalMinutes.coerceIn(1, 30) * 60_000L
        scheduleExactAlarmClock(
            context = context,
            triggerAtMillis = triggerAtMillis,
            requestCode = REQUEST_CODE_REPLAY_ALARM,
            eventId = -2L,
            title = title,
            description = description,
            startMillis = eventStartMillis,
            endMillis = eventEndMillis,
            isSnooze = false,
            replayRemaining = remainingCount
        )
    }

    fun cancelEventAlarm(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_ALARM
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_EVENT_ALARM,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun scheduleExactAlarmClock(
        context: Context,
        triggerAtMillis: Long,
        requestCode: Int,
        eventId: Long,
        title: String,
        description: String,
        startMillis: Long,
        endMillis: Long,
        isSnooze: Boolean,
        replayRemaining: Int
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return

        val showIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_SHOW_INTENT,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_ALARM
            putExtra(EXTRA_EVENT_ID, eventId)
            putExtra(EXTRA_EVENT_TITLE, title)
            putExtra(EXTRA_EVENT_DESC, description)
            putExtra(EXTRA_EVENT_START, startMillis)
            putExtra(EXTRA_EVENT_END, endMillis)
            putExtra(EXTRA_IS_SNOOZE, isSnooze)
            putExtra(EXTRA_REPLAY_REMAINING, replayRemaining)
        }

        val operationIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val clockInfo = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
        try {
            alarmManager.setAlarmClock(clockInfo, operationIntent)
        } catch (_: SecurityException) {
            // Diabaikan dengan aman jika izin exact alarm dicabut oleh sistem.
        }
    }
}
