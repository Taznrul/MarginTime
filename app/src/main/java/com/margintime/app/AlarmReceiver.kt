package com.margintime.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return

        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                AlarmScheduler.scheduleNextEventAlarm(context)
            }

            AlarmScheduler.ACTION_TRIGGER_ALARM -> {
                val eventId = intent.getLongExtra(AlarmScheduler.EXTRA_EVENT_ID, -1L)
                val eventUid = intent.getStringExtra(AlarmScheduler.EXTRA_EVENT_UID).orEmpty()
                val title = intent.getStringExtra(AlarmScheduler.EXTRA_EVENT_TITLE)
                    ?.takeIf { it.isNotBlank() }
                    ?: "Jadwal MarginTime"
                val desc = intent.getStringExtra(AlarmScheduler.EXTRA_EVENT_DESC).orEmpty()
                val startMillis = intent.getLongExtra(AlarmScheduler.EXTRA_EVENT_START, 0L)
                val endMillis = intent.getLongExtra(AlarmScheduler.EXTRA_EVENT_END, 0L)
                val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
                val originalAlarmMillis = intent.getLongExtra(
                    AlarmScheduler.EXTRA_ORIGINAL_ALARM_MILLIS,
                    System.currentTimeMillis()
                )
                val replayIndex = intent.getIntExtra(AlarmScheduler.EXTRA_REPLAY_INDEX, 0)

                val fullScreenIntent = Intent(context, AlarmActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_NO_USER_ACTION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                    putExtra(AlarmScheduler.EXTRA_EVENT_ID, eventId)
                    putExtra(AlarmScheduler.EXTRA_EVENT_UID, eventUid)
                    putExtra(AlarmScheduler.EXTRA_EVENT_TITLE, title)
                    putExtra(AlarmScheduler.EXTRA_EVENT_DESC, desc)
                    putExtra(AlarmScheduler.EXTRA_EVENT_START, startMillis)
                    putExtra(AlarmScheduler.EXTRA_EVENT_END, endMillis)
                    putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
                    putExtra(AlarmScheduler.EXTRA_ORIGINAL_ALARM_MILLIS, originalAlarmMillis)
                    putExtra(AlarmScheduler.EXTRA_REPLAY_INDEX, replayIndex)
                }

                NotificationHelper.showAlarmNotification(
                    context = context,
                    title = title,
                    startMillis = startMillis,
                    endMillis = endMillis,
                    isSnooze = isSnooze,
                    fullScreenIntent = fullScreenIntent
                )

                if (Settings.canDrawOverlays(context)) {
                    try {
                        context.startActivity(fullScreenIntent)
                    } catch (_: Exception) {
                        // Fallback otomatis tetap ditangani oleh Full-Screen Intent notification.
                    }
                }

                // Jadwalkan event berikutnya secara berantai agar tidak terputus.
                AlarmScheduler.scheduleNextEventAlarm(
                    context = context,
                    fromMillis = System.currentTimeMillis() + 1_000L
                )

                if (OverlayService.isRunning) {
                    OverlayService.requestRefresh(context)
                }
            }
        }
    }
}
