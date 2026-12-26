package com.margintime.app

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class OverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var tvPillText: TextView? = null
    private var viewPillDot: View? = null

    private var isForegroundStarted = false
    private var lastNotificationText: String = ""

    private val mainHandler = Handler(Looper.getMainLooper())
    private val workerExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private val refreshRunnable = object : Runnable {
        override fun run() {
            updatePillContent()
            mainHandler.postDelayed(this, REFRESH_INTERVAL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        // Wajib Android 15+: tampilkan view overlay ke WindowManager TERLEBIH DAHULU
        // sebelum memanggil startForeground() bertipe specialUse agar tidak terkena
        // ForegroundServiceStartNotAllowedException.
        attachOverlayIfNeeded()
        promoteToForegroundIfNeeded()

        isRunning = true
        mainHandler.removeCallbacks(refreshRunnable)
        mainHandler.post(refreshRunnable)

        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        mainHandler.removeCallbacksAndMessages(null)
        workerExecutor.shutdownNow()
        removeOverlayView()
        super.onDestroy()
    }

    private fun attachOverlayIfNeeded() {
        if (overlayView != null) return

        val wm = getSystemService(WindowManager::class.java) ?: return
        windowManager = wm

        val view = LayoutInflater.from(this).inflate(R.layout.overlay_pill, null)
        tvPillText = view.findViewById(R.id.tvPillText)
        viewPillDot = view.findViewById(R.id.viewPillDot)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dpToPx(8)
            y = dpToPx(40)
        }

        try {
            wm.addView(view, params)
            overlayView = view
        } catch (_: Exception) {
            overlayView = null
        }
    }

    private fun promoteToForegroundIfNeeded() {
        if (isForegroundStarted) return

        val initialText = getString(R.string.pill_loading)
        val notification = NotificationHelper.buildOverlayNotification(this, initialText)
        lastNotificationText = initialText

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    NotificationHelper.OVERLAY_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NotificationHelper.OVERLAY_NOTIFICATION_ID, notification)
            }
            isForegroundStarted = true
        } catch (_: Exception) {
            isForegroundStarted = false
        }
    }

    private fun updatePillContent() {
        if (workerExecutor.isShutdown) return

        workerExecutor.execute {
            val now = System.currentTimeMillis()
            val currentEvent = CalendarRepo.getCurrentEvent(this, now)
            val nextEvent = if (currentEvent == null) {
                CalendarRepo.getNextUpcomingEvent(this, now)
            } else {
                null
            }

            val (pillText, dotColorRes) = when {
                currentEvent != null -> {
                    val remainingMs = (currentEvent.endMillis - now).coerceAtLeast(0L)
                    val remainingMinutes = ((remainingMs + 59_999L) / 60_000L).coerceAtLeast(1L)
                    "${currentEvent.title} · ${remainingMinutes}m" to R.color.status_ok
                }

                nextEvent != null -> {
                    "Next: ${nextEvent.title}" to R.color.dot_next
                }

                else -> {
                    getString(R.string.pill_empty) to R.color.dot_idle
                }
            }

            mainHandler.post {
                if (overlayView == null) return@post
                tvPillText?.text = pillText
                val dotDrawable = viewPillDot?.background?.mutate() as? GradientDrawable
                dotDrawable?.setColor(ContextCompat.getColor(this, dotColorRes))

                if (isForegroundStarted && pillText != lastNotificationText) {
                    lastNotificationText = pillText
                    NotificationHelper.updateOverlayNotification(this, pillText)
                }
            }
        }
    }

    private fun removeOverlayView() {
        val view = overlayView ?: return
        try {
            windowManager?.removeViewImmediate(view)
        } catch (_: Exception) {
            // Abaikan jika view sudah dilepas oleh WindowManager.
        } finally {
            overlayView = null
            tvPillText = null
            viewPillDot = null
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    companion object {
        const val ACTION_START = "com.margintime.app.ACTION_OVERLAY_START"
        const val ACTION_REFRESH = "com.margintime.app.ACTION_OVERLAY_REFRESH"
        const val ACTION_STOP = "com.margintime.app.ACTION_OVERLAY_STOP"

        private const val REFRESH_INTERVAL_MS = 15_000L

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, OverlayService::class.java).apply {
                action = ACTION_START
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                // Abaikan jika layanan tidak dapat dimulai dari konteks saat ini.
            }
        }

        fun requestRefresh(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, OverlayService::class.java).apply {
                action = ACTION_REFRESH
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                // Abaikan jika latar belakang membatasi startService.
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, OverlayService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                context.stopService(Intent(context, OverlayService::class.java))
            }
        }
    }
}
