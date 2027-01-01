package com.margintime.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object NotificationHelper {

    const val CHANNEL_OVERLAY_ID = "margintime_overlay_channel"
    const val CHANNEL_ALARM_ID = "margintime_alarm_channel"

    const val OVERLAY_NOTIFICATION_ID = 101
    const val ALARM_NOTIFICATION_ID = 202

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val settings = MarginPrefs.getSettings(context)

        val overlayChannel = NotificationChannel(
            CHANNEL_OVERLAY_ID,
            context.getString(R.string.channel_overlay_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_overlay_desc)
            setShowBadge(false)
        }

        val alarmChannel = NotificationChannel(
            CHANNEL_ALARM_ID,
            context.getString(R.string.channel_alarm_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_alarm_desc)
            setBypassDnd(settings.bypassDnd)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(settings.vibrateOnAlarm)
            setSound(null, null)
        }

        manager.createNotificationChannel(overlayChannel)
        manager.createNotificationChannel(alarmChannel)
    }

    fun hasPostNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true
        }
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun buildOverlayNotification(context: Context, statusText: String): Notification {
        ensureChannels(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            OVERLAY_NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_OVERLAY_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPendingIntent)
            .build()
    }

    fun updateOverlayNotification(context: Context, statusText: String) {
        if (!hasPostNotificationPermission(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.notify(OVERLAY_NOTIFICATION_ID, buildOverlayNotification(context, statusText))
    }

    fun showAlarmNotification(
        context: Context,
        title: String,
        startMillis: Long,
        endMillis: Long,
        isSnooze: Boolean,
        fullScreenIntent: Intent
    ) {
        ensureChannels(context)

        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            ALARM_NOTIFICATION_ID,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentTitle = if (isSnooze) "Tunda Alarm: $title" else title
        val contentText = formatTimeRange(startMillis, endMillis)

        val notification = NotificationCompat.Builder(context, CHANNEL_ALARM_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(contentTitle)
            .setContentText(contentText)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .build()

        if (!hasPostNotificationPermission(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.notify(ALARM_NOTIFICATION_ID, notification)
    }

    fun cancelAlarmNotification(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.cancel(ALARM_NOTIFICATION_ID)
    }

    fun formatTime(millis: Long): String {
        val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
        return formatter.format(Date(millis))
    }

    fun formatTimeRange(startMillis: Long, endMillis: Long): String {
        if (startMillis <= 0L || endMillis <= 0L) {
            return "Waktunya mulai sekarang"
        }
        return "${formatTime(startMillis)} - ${formatTime(endMillis)}"
    }

    fun formatCompactTimeRange(startMillis: Long, endMillis: Long): String {
        if (startMillis <= 0L || endMillis <= 0L) return ""
        return "${formatTime(startMillis)}-${formatTime(endMillis)}"
    }

    fun formatSecondsVerbose(totalSeconds: Int): String {
        val sec = totalSeconds.coerceAtLeast(1)
        val m = sec / 60
        val s = sec % 60
        return when {
            m > 0 && s > 0 -> "$m menit $s detik"
            m > 0 -> "$m menit"
            else -> "$s detik"
        }
    }

    fun formatDurationShort(startMillis: Long, endMillis: Long): String {
        val mins = ((endMillis - startMillis).coerceAtLeast(60_000L) / 60_000L).toInt()
        val h = mins / 60
        val m = mins % 60
        return when {
            h > 0 && m > 0 -> "${h}j ${m}m"
            h > 0 -> "${h}j"
            else -> "${m}m"
        }
    }

    fun formatCountdownShort(diffMillis: Long): String {
        val totalMins = ((diffMillis.coerceAtLeast(0L) + 59_999L) / 60_000L).toInt()
        val h = totalMins / 60
        val m = totalMins % 60
        return when {
            h >= 24 -> "-${h / 24}h"
            h > 0 && m > 0 -> "-${h}j ${m}m"
            h > 0 -> "-${h}j"
            else -> "-${m}m"
        }
    }
}
