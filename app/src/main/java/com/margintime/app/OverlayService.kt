package com.margintime.app

import android.app.KeyguardManager
import android.app.Service
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.widget.TextViewCompat
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Mengelola DUA overlay independen:
 * 1) Pil Atas (overlay_pill.xml)
 * 2) MarginBar Bawah (overlay_marginbar.xml) — 1 baris auto-resize, adaptif nav bar,
 *    otomatis sembunyi saat AlarmActivity aktif & deteksi fullscreen per-app.
 *
 * Kompatibel Android 15+: memasang view overlay ke WindowManager TERLEBIH DAHULU
 * sebelum memanggil startForeground() bertipe specialUse.
 */
class OverlayService : Service() {

    private var windowManager: WindowManager? = null

    private var pillView: View? = null
    private var pillParams: WindowManager.LayoutParams? = null
    private var tvPillText: TextView? = null
    private var viewPillDot: View? = null

    private var marginBarView: View? = null
    private var marginBarParams: WindowManager.LayoutParams? = null
    private var tvMarginBarText: TextView? = null
    private var viewBarDot: View? = null

    private var isForegroundStarted = false
    private var lastNotificationText: String = ""

    private val mainHandler = Handler(Looper.getMainLooper())
    private val workerExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private val refreshRunnable = object : Runnable {
        override fun run() {
            updateOverlaysContent()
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

        val settings = MarginPrefs.getSettings(this)
        if (!settings.pilEnabled && !settings.marginBarEnabled) {
            stopSelf()
            return START_NOT_STICKY
        }

        // Wajib Android 15+: pasang overlay view ke WindowManager TERLEBIH DAHULU
        // sebelum startForeground(specialUse).
        syncOverlayAttachments(settings)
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
        removePillView()
        removeMarginBarView()
        super.onDestroy()
    }

    private fun syncOverlayAttachments(settings: SettingsConfig) {
        val wm = getSystemService(WindowManager::class.java) ?: return
        windowManager = wm

        if (settings.pilEnabled) {
            attachOrUpdatePill(wm, settings, MarginPrefs.getPillStyle(this))
        } else {
            removePillView()
        }

        if (settings.marginBarEnabled) {
            attachOrUpdateMarginBar(wm, MarginPrefs.getMarginBarStyle(this))
        } else {
            removeMarginBarView()
        }
    }

    private fun attachOrUpdatePill(
        wm: WindowManager,
        settings: SettingsConfig,
        style: PillStyleConfig
    ) {
        val screenW = resources.displayMetrics.widthPixels
        val targetW = (screenW * (0.24f + (style.lengthValue / 100f) * 0.45f)).toInt()
        val targetH = dpToPx(22 + (style.widthValue * 22 / 100))

        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (!settings.pilTapOpensApp) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }

        val gravity = when (style.position) {
            PillStyleConfig.POS_LEFT -> Gravity.TOP or Gravity.START
            PillStyleConfig.POS_CENTER -> Gravity.TOP or Gravity.CENTER_HORIZONTAL
            else -> Gravity.TOP or Gravity.END
        }

        val params = WindowManager.LayoutParams(
            targetW,
            targetH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            this.gravity = gravity
            x = dpToPx(8) + dpToPx(style.offsetX)
            y = dpToPx(38) + dpToPx(style.offsetY)
        }

        if (pillView == null) {
            val view = LayoutInflater.from(this).inflate(R.layout.overlay_pill, null)
            tvPillText = view.findViewById(R.id.tvPillText)
            viewPillDot = view.findViewById(R.id.viewPillDot)
            view.setOnClickListener {
                if (MarginPrefs.getSettings(this).pilTapOpensApp) {
                    val launch = Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    try {
                        startActivity(launch)
                    } catch (_: Exception) {
                    }
                }
            }
            try {
                wm.addView(view, params)
                pillView = view
                pillParams = params
            } catch (_: Exception) {
                pillView = null
            }
        } else {
            pillParams = params
            try {
                wm.updateViewLayout(pillView, params)
            } catch (_: Exception) {
            }
        }
    }

    private fun attachOrUpdateMarginBar(
        wm: WindowManager,
        style: MarginBarStyleConfig
    ) {
        val screenW = resources.displayMetrics.widthPixels
        val isFloating = style.model == MarginBarStyleConfig.MODEL_FLOATING
        val barW = if (isFloating) {
            (screenW * (0.48f + (style.lengthValue / 100f) * 0.44f)).toInt()
        } else {
            WindowManager.LayoutParams.MATCH_PARENT
        }
        val barH = dpToPx(24 + (style.widthValue * 20 / 100))
        val navBottomInset = resolveAdaptiveNavBarBottomInset(wm)

        val params = WindowManager.LayoutParams(
            barW,
            barH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            x = dpToPx(style.offsetX)
            y = navBottomInset + dpToPx(if (isFloating) 8 else 0) + dpToPx(style.offsetY).coerceAtLeast(0)
        }

        if (marginBarView == null) {
            val view = LayoutInflater.from(this).inflate(R.layout.overlay_marginbar, null)
            tvMarginBarText = view.findViewById(R.id.tvMarginBarText)
            viewBarDot = view.findViewById(R.id.viewBarDot)
            tvMarginBarText?.let { tv ->
                TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                    tv, 9, 14, 1, TypedValue.COMPLEX_UNIT_SP
                )
            }
            try {
                wm.addView(view, params)
                marginBarView = view
                marginBarParams = params
            } catch (_: Exception) {
                marginBarView = null
            }
        } else {
            marginBarParams = params
            try {
                wm.updateViewLayout(marginBarView, params)
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Membaca tinggi navigation bar lewat WindowInsets.Type.navigationBars():
     * - Navigasi 3 tombol -> terangkat tepat di atas bilah navigasi
     * - Navigasi gestur -> menempel rapi di bawah layar
     */
    private fun resolveAdaptiveNavBarBottomInset(wm: WindowManager): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val inset = wm.currentWindowMetrics.windowInsets
                .getInsets(WindowInsets.Type.navigationBars()).bottom
            // Gesture bar biasanya <= 24dp; 3-button nav biasanya >= 40dp
            return if (inset > dpToPx(28)) inset else dpToPx(4)
        }
        val resId = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        val h = if (resId > 0) resources.getDimensionPixelSize(resId) else 0
        return if (h > dpToPx(28)) h else dpToPx(4)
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

    private fun updateOverlaysContent() {
        if (workerExecutor.isShutdown) return

        workerExecutor.execute {
            val now = System.currentTimeMillis()
            val settings = MarginPrefs.getSettings(this)
            val pillStyle = MarginPrefs.getPillStyle(this)
            val barStyle = MarginPrefs.getMarginBarStyle(this)

            val currentEvent = CalendarRepo.getCurrentEvent(this, now)
            val nextEvent = if (currentEvent == null) {
                CalendarRepo.getNextUpcomingEvent(this, now)
            } else {
                null
            }
            val cardColor = currentEvent?.let {
                val cs = MarginPrefs.getCardStyleForEvent(this, it)
                if (cs.colorMode == CardStyleConfig.MODE_GRADIENT) cs.gradColor1 else cs.flatColor
            } ?: Color.parseColor("#1D4ED8")

            val remainingStr = currentEvent?.let {
                val remMs = (it.endMillis - now).coerceAtLeast(0L)
                val remMin = ((remMs + 59_999L) / 60_000L).coerceAtLeast(1L)
                "${remMin}m"
            } ?: ""

            val durationStr = currentEvent?.let {
                NotificationHelper.formatDurationShort(it.startMillis, it.endMillis)
            } ?: ""

            val pillText = when {
                currentEvent != null -> when (pillStyle.contentMode) {
                    PillStyleConfig.CONTENT_DURATION -> "⏱ $durationStr"
                    PillStyleConfig.CONTENT_REMAINING -> "-$remainingStr"
                    PillStyleConfig.CONTENT_BOTH -> "$durationStr · -$remainingStr"
                    else -> "${currentEvent.title} · $remainingStr"
                }

                nextEvent != null -> "Next: ${nextEvent.title}"
                else -> getString(R.string.pill_empty)
            }

            val barText = when {
                currentEvent != null -> if (barStyle.contentMode == MarginBarStyleConfig.CONTENT_TITLE_ONLY) {
                    currentEvent.title
                } else {
                    "${currentEvent.title} · -$remainingStr"
                }

                nextEvent != null -> "Next: ${nextEvent.title} (${NotificationHelper.formatTime(nextEvent.startMillis)})"
                else -> getString(R.string.pill_empty)
            }

            val dotColor = when {
                currentEvent != null -> ContextCompat.getColor(this, R.color.status_ok)
                nextEvent != null -> ContextCompat.getColor(this, R.color.dot_next)
                else -> ContextCompat.getColor(this, R.color.dot_idle)
            }

            val isLocked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
            val foregroundPkg = detectForegroundPackage()
            val isLandscapeFullscreen = resources.configuration.orientation ==
                android.content.res.Configuration.ORIENTATION_LANDSCAPE

            val hideBarForFullscreen = isLandscapeFullscreen &&
                foregroundPkg != null &&
                settings.marginBarFullscreenApps.any { it.enabled && it.packageName == foregroundPkg }

            val hidePillForFullscreen = settings.pilAutoHideFullscreen &&
                isLandscapeFullscreen &&
                foregroundPkg != null &&
                settings.pilFullscreenApps.any { it.enabled && it.packageName == foregroundPkg }

            val hidePillEmpty = currentEvent == null && !settings.pilShowWhenEmpty
            val hidePillLocked = isLocked && !settings.pilShowOnLockScreen

            mainHandler.post {
                syncOverlayAttachments(settings)

                // Update PIL
                pillView?.let { pv ->
                    val shouldShowPill = settings.pilEnabled &&
                        !hidePillEmpty &&
                        !hidePillLocked &&
                        !hidePillForFullscreen
                    pv.visibility = if (shouldShowPill) View.VISIBLE else View.GONE
                    applyOverlayBackground(
                        view = pv,
                        colorMode = pillStyle.colorMode,
                        c1 = pillStyle.color1,
                        c2 = pillStyle.color2,
                        cardColor = cardColor,
                        transparency = pillStyle.transparencyPercent,
                        cornerDp = pillStyle.cornerRadiusDp,
                        borderGlow = pillStyle.neonBorder
                    )
                    tvPillText?.apply {
                        text = pillText
                        setTextColor(pillStyle.textColor)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, pillStyle.fontSizeSp.toFloat())
                    }
                    (viewPillDot?.background?.mutate() as? GradientDrawable)?.setColor(dotColor)
                }

                // Update MarginBar (always hidden while AlarmActivity is active!)
                marginBarView?.let { bv ->
                    val shouldShowBar = settings.marginBarEnabled &&
                        !AlarmActivity.isActive &&
                        !hideBarForFullscreen
                    bv.visibility = if (shouldShowBar) View.VISIBLE else View.GONE
                    applyOverlayBackground(
                        view = bv,
                        colorMode = barStyle.colorMode,
                        c1 = barStyle.color1,
                        c2 = barStyle.color2,
                        cardColor = cardColor,
                        transparency = barStyle.transparencyPercent,
                        cornerDp = if (barStyle.model == MarginBarStyleConfig.MODEL_FLOATING) barStyle.cornerRadiusDp else 0,
                        borderGlow = barStyle.glowShadow
                    )
                    tvMarginBarText?.text = barText
                    (viewBarDot?.background?.mutate() as? GradientDrawable)?.setColor(dotColor)
                }

                if (isForegroundStarted && pillText != lastNotificationText) {
                    lastNotificationText = pillText
                    NotificationHelper.updateOverlayNotification(this, pillText)
                }
            }
        }
    }

    private fun applyOverlayBackground(
        view: View,
        colorMode: String,
        c1: Int,
        c2: Int,
        cardColor: Int,
        transparency: Int,
        cornerDp: Int,
        borderGlow: Boolean
    ) {
        val alpha = (transparency * 255 / 100).coerceIn(70, 255)
        val col1 = if (colorMode == PillStyleConfig.COLOR_CARD) cardColor else c1
        val col2 = if (colorMode == PillStyleConfig.COLOR_CARD) cardColor else c2

        val drawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpToPx(cornerDp).toFloat()
            if (colorMode == PillStyleConfig.COLOR_GRADIENT) {
                orientation = GradientDrawable.Orientation.LEFT_RIGHT
                colors = intArrayOf(
                    Color.argb(alpha, Color.red(col1), Color.green(col1), Color.blue(col1)),
                    Color.argb(alpha, Color.red(col2), Color.green(col2), Color.blue(col2))
                )
            } else {
                setColor(Color.argb(alpha, Color.red(col1), Color.green(col1), Color.blue(col1)))
            }
            if (borderGlow) {
                setStroke(dpToPx(1), Color.argb(180, 255, 255, 255))
            }
        }
        view.background = drawable
    }

    private fun detectForegroundPackage(): String? {
        return try {
            val usm = getSystemService(UsageStatsManager::class.java) ?: return null
            val now = System.currentTimeMillis()
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_BEST, now - 15_000L, now)
            stats?.maxByOrNull { it.lastTimeUsed }?.packageName
        } catch (_: Exception) {
            null
        }
    }

    private fun removePillView() {
        val view = pillView ?: return
        try {
            windowManager?.removeViewImmediate(view)
        } catch (_: Exception) {
        } finally {
            pillView = null
            pillParams = null
            tvPillText = null
            viewPillDot = null
        }
    }

    private fun removeMarginBarView() {
        val view = marginBarView ?: return
        try {
            windowManager?.removeViewImmediate(view)
        } catch (_: Exception) {
        } finally {
            marginBarView = null
            marginBarParams = null
            tvMarginBarText = null
            viewBarDot = null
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
            val s = MarginPrefs.getSettings(context)
            if (!s.pilEnabled && !s.marginBarEnabled) {
                stop(context)
                return
            }
            val intent = Intent(context, OverlayService::class.java).apply {
                action = ACTION_START
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        fun requestRefresh(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val s = MarginPrefs.getSettings(context)
            if (!s.pilEnabled && !s.marginBarEnabled) {
                stop(context)
                return
            }
            val intent = Intent(context, OverlayService::class.java).apply {
                action = ACTION_REFRESH
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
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
