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
                val title = intent.getStringExtra(AlarmScheduler.EXTRA_EVENT_TITLE)
                    ?.takeIf { it.isNotBlank() }
                    ?: "Jadwal MarginTime"
                val startMillis = intent.getLongExtra(AlarmScheduler.EXTRA_EVENT_START, 0L)
                val endMillis = intent.getLongExtra(AlarmScheduler.EXTRA_EVENT_END, 0L)
                val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)

                val fullScreenIntent = Intent(context, AlarmActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(AlarmScheduler.EXTRA_EVENT_TITLE, title)
                    putExtra(AlarmScheduler.EXTRA_EVENT_START, startMillis)
                    putExtra(AlarmScheduler.EXTRA_EVENT_END, endMillis)
                    putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
                }

                NotificationHelper.showAlarmNotification(
                    context = context,
                    title = title,
                    startMillis = startMillis,
                    endMillis = endMillis,
                    isSnooze = isSnooze,
                    fullScreenIntent = fullScreenIntent
                )

                // Saat layar sedang terbuka dan izin overlay aktif, tampilkan langsung ala panggilan masuk.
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

                // Perbarui pill overlay jika layanan sedang berjalan.
                if (OverlayService.isRunning) {
                    OverlayService.requestRefresh(context)
                }
            }
        }
    }
}
