package com.margintime.app

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

/**
 * Layar Alarm Terisolasi v2.2:
 * - Memperbaiki 1:1 animasi Hold Mulai 2 detik: gradasi hijau separuh layar atas + teks kustom
 *   (tidak ter-reset 60fps lagi) + dual-pass teks kontras di dalam tombol.
 * - Area deskripsi berubah menjadi Kartu Jadwal Alarm (Alarm Schedule Card) dengan warna/Glass 3D
 *   otomatis dari Customize CARD, Rentang Jam Jadwal, Box Time, dan tombol panah ▼.
 * - Toggle "Judul hanya di dalam kartu" (default ON) mencegah judul tampil ganda.
 * - Pengecualian Alarm: jika deskripsi = NONE, Kartu Jadwal TETAP TAMPIL (Judul + Jam + Box Time).
 * - Replay dijadwalkan dari originalAlarmMillis (waktu alarm jadwal awal), bukan berantai!
 * - Isolasi Task penuh (taskAffinity="", singleInstance, excludeFromRecents="true").
 */
class AlarmActivity : AppCompatActivity() {

    private lateinit var alarmTopGroup: LinearLayout
    private lateinit var tvAlarmBadge: TextView
    private lateinit var tvAlarmTime: TextView
    private lateinit var tvAlarmMotivation: TextView
    private lateinit var tvAlarmTitle: TextView
    private lateinit var alarmCardWrapper: FrameLayout
    private lateinit var alarmScheduleCard: ScheduleCardView
    private lateinit var btnExpandDesc: TextView
    private lateinit var btnStart: HoldToConfirmButtonView
    private lateinit var snoozeTrackView: ChallengeSnoozeTrackView
    private lateinit var alarmHoldGreenOverlay: LinearLayout
    private lateinit var tvAlarmHoldText: TextView
    private lateinit var alarmWarningOverlay: LinearLayout
    private lateinit var tvAlarmWarningText: TextView

    private var mediaPlayer: MediaPlayer? = null
    private var fallbackRingtone: Ringtone? = null
    private var vibrator: Vibrator? = null

    private val handler = Handler(Looper.getMainLooper())
    private var currentVolume = 1f
    private var isDescExpanded = false
    private var userResponded = false
    private var lastSnoozeDragShowing = false

    private var currentEventId: Long = -1L
    private var currentEventUid: String = ""
    private var currentTitle: String = "Jadwal MarginTime"
    private var currentDesc: String = ""
    private var currentStartMillis: Long = 0L
    private var currentEndMillis: Long = 0L
    private var originalAlarmMillis: Long = 0L
    private var replayIndex: Int = 0
    private var isTestAlarm: Boolean = false

    private val fadeInRunnable = object : Runnable {
        override fun run() {
            currentVolume = (currentVolume + 0.08f).coerceAtMost(1.0f)
            try {
                mediaPlayer?.setVolume(currentVolume, currentVolume)
            } catch (_: Exception) {
            }
            if (currentVolume < 1.0f) {
                handler.postDelayed(this, 850L)
            }
        }
    }

    private val autoStopRunnable = Runnable {
        if (!userResponded) {
            stopAlarmAudioAndVibration()
            NotificationHelper.cancelAlarmNotification(this)
            if (!isTestAlarm) {
                AlarmScheduler.scheduleNextReplayFromOriginal(
                    context = this,
                    eventId = currentEventId,
                    eventUid = currentEventUid,
                    title = currentTitle,
                    description = currentDesc,
                    eventStartMillis = currentStartMillis,
                    eventEndMillis = currentEndMillis,
                    originalAlarmMillis = originalAlarmMillis,
                    nextReplayIndex = replayIndex
                )
            }
            finishAndRemoveTask()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isActive = true
        OverlayService.requestRefresh(this) // Sembunyikan MarginBar selama alarm aktif

        configureLockScreenWindow()
        setContentView(R.layout.activity_alarm)

        alarmTopGroup = findViewById(R.id.alarmTopGroup)
        tvAlarmBadge = findViewById(R.id.tvAlarmBadge)
        tvAlarmTime = findViewById(R.id.tvAlarmTime)
        tvAlarmMotivation = findViewById(R.id.tvAlarmMotivation)
        tvAlarmTitle = findViewById(R.id.tvAlarmTitle)
        alarmCardWrapper = findViewById(R.id.alarmCardWrapper)
        alarmScheduleCard = findViewById(R.id.alarmScheduleCard)
        btnExpandDesc = findViewById(R.id.btnExpandDesc)
        btnStart = findViewById(R.id.btnStart)
        snoozeTrackView = findViewById(R.id.snoozeTrackView)
        alarmHoldGreenOverlay = findViewById(R.id.alarmHoldGreenOverlay)
        tvAlarmHoldText = findViewById(R.id.tvAlarmHoldText)
        alarmWarningOverlay = findViewById(R.id.alarmWarningOverlay)
        tvAlarmWarningText = findViewById(R.id.tvAlarmWarningText)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isTestAlarm) {
                    userResponded = true
                    stopAlarmAudioAndNotification()
                    finishAndRemoveTask()
                }
            }
        })

        MotionUtils.attachPressSpring(btnExpandDesc)
        btnExpandDesc.setOnClickListener {
            isDescExpanded = !isDescExpanded
            btnExpandDesc.text = if (isDescExpanded) "▲" else "▼"
            bindAlarmScheduleCard()
            if (!MotionUtils.isReducedMotion(this)) {
                alarmCardWrapper.pivotX = alarmCardWrapper.width.toFloat()
                alarmCardWrapper.pivotY = alarmCardWrapper.height.toFloat()
                alarmCardWrapper.scaleY = 0.94f
                alarmCardWrapper.animate()
                    .scaleY(1f)
                    .setDuration(220L)
                    .setInterpolator(MotionUtils.EASE_OUT)
                    .start()
            }
        }

        // Tombol Mulai: Hold-to-Confirm 2 Detik + Gradasi Hijau + Teks Kustom (FIXED 1:1!)
        btnStart.onHoldStateChanged = { isHolding, _ ->
            alarmHoldGreenOverlay.animate().cancel()
            alarmTopGroup.animate().cancel()
            if (isHolding) {
                alarmHoldGreenOverlay.bringToFront()
                alarmHoldGreenOverlay.visibility = View.VISIBLE
                alarmHoldGreenOverlay.animate()
                    .alpha(1f)
                    .setDuration(200L)
                    .setInterpolator(MotionUtils.EASE_OUT)
                    .start()
                alarmTopGroup.animate()
                    .alpha(0.08f)
                    .setDuration(200L)
                    .setInterpolator(MotionUtils.EASE_OUT)
                    .start()
            } else {
                alarmHoldGreenOverlay.animate()
                    .alpha(0f)
                    .setDuration(160L)
                    .setInterpolator(MotionUtils.EASE_IN)
                    .withEndAction { alarmHoldGreenOverlay.visibility = View.GONE }
                    .start()
                alarmTopGroup.animate()
                    .alpha(1f)
                    .setDuration(180L)
                    .setInterpolator(MotionUtils.EASE_OUT)
                    .start()
            }
        }

        btnStart.onHoldConfirmed = {
            userResponded = true
            stopAlarmAudioAndNotification()
            OverlayService.requestRefresh(this)
            finishAndRemoveTask()
        }

        // Bar Tunda: Lingkaran Merah Kontras + 1 Trek Acak + Gradasi Merah Peringatan
        snoozeTrackView.onDragStateChanged = { isDragging, _ ->
            if (isDragging != lastSnoozeDragShowing) {
                lastSnoozeDragShowing = isDragging
                alarmWarningOverlay.animate().cancel()
                alarmTopGroup.animate().cancel()
                if (isDragging) {
                    alarmWarningOverlay.bringToFront()
                    alarmWarningOverlay.visibility = View.VISIBLE
                    alarmWarningOverlay.animate()
                        .alpha(1f)
                        .setDuration(200L)
                        .setInterpolator(MotionUtils.EASE_OUT)
                        .start()
                    alarmTopGroup.animate()
                        .alpha(0.08f)
                        .setDuration(200L)
                        .setInterpolator(MotionUtils.EASE_OUT)
                        .start()
                } else {
                    alarmWarningOverlay.animate()
                        .alpha(0f)
                        .setDuration(160L)
                        .setInterpolator(MotionUtils.EASE_IN)
                        .withEndAction { alarmWarningOverlay.visibility = View.GONE }
                        .start()
                    alarmTopGroup.animate()
                        .alpha(1f)
                        .setDuration(180L)
                        .setInterpolator(MotionUtils.EASE_OUT)
                        .start()
                }
            }
        }

        snoozeTrackView.onSnoozeCompleted = {
            userResponded = true
            val settings = MarginPrefs.getSettings(this)
            val custom = MarginPrefs.getAlarmCustom(this)
            if (settings.vibrateOnSnoozeFinish) {
                triggerSingleVibration(220L)
            }
            stopAlarmAudioAndNotification()
            if (!isTestAlarm) {
                AlarmScheduler.scheduleSnooze(
                    context = this,
                    eventId = currentEventId,
                    eventUid = currentEventUid,
                    title = currentTitle,
                    description = currentDesc,
                    eventStartMillis = currentStartMillis,
                    eventEndMillis = currentEndMillis,
                    minutes = custom.snoozeMinutes
                )
            }
            Toast.makeText(this, "Alarm ditunda ${custom.snoozeMinutes} menit", Toast.LENGTH_SHORT).show()
            finishAndRemoveTask()
        }

        bindAlarmIntent(intent)
        startAlarmMediaAndVibration()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        userResponded = false
        lastSnoozeDragShowing = false
        btnStart.reset()
        bindAlarmIntent(intent)
        stopAlarmAudioAndVibration()
        startAlarmMediaAndVibration()
    }

    override fun onDestroy() {
        isActive = false
        stopAlarmAudioAndVibration()
        OverlayService.requestRefresh(this)
        super.onDestroy()
    }

    private fun configureLockScreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(this, null)
    }

    private fun bindAlarmIntent(sourceIntent: Intent?) {
        val custom = MarginPrefs.getAlarmCustom(this)

        currentEventId = sourceIntent?.getLongExtra(AlarmScheduler.EXTRA_EVENT_ID, -1L) ?: -1L
        currentEventUid = sourceIntent?.getStringExtra(AlarmScheduler.EXTRA_EVENT_UID).orEmpty()
        currentTitle = sourceIntent?.getStringExtra(AlarmScheduler.EXTRA_EVENT_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: "Jadwal MarginTime"
        currentDesc = sourceIntent?.getStringExtra(AlarmScheduler.EXTRA_EVENT_DESC).orEmpty()
        currentStartMillis = sourceIntent?.getLongExtra(AlarmScheduler.EXTRA_EVENT_START, 0L) ?: 0L
        currentEndMillis = sourceIntent?.getLongExtra(AlarmScheduler.EXTRA_EVENT_END, 0L) ?: 0L
        originalAlarmMillis = sourceIntent?.getLongExtra(
            AlarmScheduler.EXTRA_ORIGINAL_ALARM_MILLIS,
            System.currentTimeMillis()
        ) ?: System.currentTimeMillis()
        val isSnooze = sourceIntent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false) ?: false
        replayIndex = sourceIntent?.getIntExtra(AlarmScheduler.EXTRA_REPLAY_INDEX, 0) ?: 0
        isTestAlarm = sourceIntent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST, false) ?: false

        tvAlarmBadge.setText(
            if (isSnooze) R.string.alarm_badge_snooze else R.string.alarm_badge_default
        )
        tvAlarmTitle.text = currentTitle
        // Toggle baru v2.2: Judul hanya di dalam kartu (default ON -> sembunyikan judul duplikat di atas!)
        tvAlarmTitle.visibility = if (custom.titleInsideCardOnly) View.GONE else View.VISIBLE
        tvAlarmTime.text = NotificationHelper.formatTimeRange(currentStartMillis, currentEndMillis)

        if (custom.motivationText.isNotBlank()) {
            tvAlarmMotivation.text = custom.motivationText
            tvAlarmMotivation.visibility = View.VISIBLE
        } else {
            tvAlarmMotivation.visibility = View.GONE
        }

        if (custom.holdStartText.isNotBlank()) {
            tvAlarmHoldText.text = custom.holdStartText
            tvAlarmHoldText.visibility = View.VISIBLE
        } else {
            tvAlarmHoldText.visibility = View.GONE
        }

        tvAlarmWarningText.text = custom.warningText.ifBlank { AlarmCustomizeConfig.DEFAULT_WARNING }
        snoozeTrackView.configure(custom.snoozeMinutes, randomizePattern = true)
        btnStart.reset()

        isDescExpanded = false
        bindAlarmScheduleCard()
    }

    /**
     * Memasang Kartu Jadwal Alarm dengan warna/gaya otomatis dari Customize CARD:
     * - Pengecualian khusus Alarm: bila mode deskripsi = NONE, kartu TETAP TAMPIL
     *   (Judul + Rentang Jam + Box Time) tanpa teks deskripsi.
     */
    private fun bindAlarmScheduleCard() {
        val custom = MarginPrefs.getAlarmCustom(this)
        val ev = CalendarEvent(
            id = currentEventId,
            title = currentTitle,
            description = currentDesc,
            startMillis = currentStartMillis,
            endMillis = currentEndMillis,
            uid = currentEventUid
        )
        val cardStyle = MarginPrefs.getCardStyleForEvent(this, ev)
        val duration = if (currentStartMillis > 0L && currentEndMillis > currentStartMillis) {
            NotificationHelper.formatDurationShort(currentStartMillis, currentEndMillis)
        } else {
            "45m"
        }
        val compactRange = NotificationHelper.formatCompactTimeRange(currentStartMillis, currentEndMillis)
        val hasDesc = currentDesc.isNotBlank()
        val isNone = custom.descriptionMode == AlarmCustomizeConfig.DESC_NONE || !hasDesc
        val isHalf = custom.descriptionMode == AlarmCustomizeConfig.DESC_HALF && hasDesc

        btnExpandDesc.visibility = if (isHalf) View.VISIBLE else View.GONE
        btnExpandDesc.text = if (isDescExpanded) "▲" else "▼"

        alarmCardWrapper.visibility = View.VISIBLE
        alarmScheduleCard.bind(
            title = currentTitle,
            description = currentDesc,
            duration = duration,
            subTime = "mulai",
            style = cardStyle,
            cardStatus = ScheduleCardView.CardStatus.CURRENT,
            timeRange = compactRange,
            atCenterLayer = true,
            maxDescLines = if (isHalf && !isDescExpanded) 2 else 14,
            hideDescriptionOverride = isNone,
            compactAlarm = false,
            extraBottomDp = if (isHalf) 28f else 0f
        )
    }

    private fun startAlarmMediaAndVibration() {
        val settings = MarginPrefs.getSettings(this)

        handler.removeCallbacks(autoStopRunnable)
        handler.postDelayed(autoStopRunnable, settings.alarmDurationSec.coerceIn(5, 3600) * 1000L)

        if (!settings.bypassDnd && isDeviceSilentOrDnd()) {
            if (settings.vibrateOnAlarm) {
                startAlarmVibration()
            }
            return
        }

        if (settings.vibrateOnAlarm) {
            startAlarmVibration()
        }

        val alarmUri = settings.ringtoneUri.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return

        val alarmAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(alarmAttributes)
                setDataSource(this@AlarmActivity, alarmUri)
                isLooping = true
                prepare()
                if (settings.volumeFadeIn) {
                    currentVolume = 0.1f
                    setVolume(currentVolume, currentVolume)
                    start()
                    handler.removeCallbacks(fadeInRunnable)
                    handler.postDelayed(fadeInRunnable, 850L)
                } else {
                    currentVolume = 1.0f
                    setVolume(1.0f, 1.0f)
                    start()
                }
            }
        } catch (_: Exception) {
            stopAlarmAudioAndVibration()
            try {
                fallbackRingtone = RingtoneManager.getRingtone(this, alarmUri)?.apply {
                    audioAttributes = alarmAttributes
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        isLooping = true
                    }
                    play()
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun isDeviceSilentOrDnd(): Boolean {
        val audioManager = getSystemService(AudioManager::class.java)
        val isSilent = audioManager?.ringerMode == AudioManager.RINGER_MODE_SILENT
        val notifManager = getSystemService(NotificationManager::class.java)
        val filter = notifManager?.currentInterruptionFilter
            ?: NotificationManager.INTERRUPTION_FILTER_ALL
        val isDnd = filter != NotificationManager.INTERRUPTION_FILTER_ALL
        return isSilent || isDnd
    }

    private fun resolveVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }
    }

    private fun startAlarmVibration() {
        try {
            vibrator = resolveVibrator()
            vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 450, 350), 0))
        } catch (_: Exception) {
        }
    }

    private fun triggerSingleVibration(ms: Long) {
        try {
            resolveVibrator()?.vibrate(
                VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        } catch (_: Exception) {
        }
    }

    private fun stopAlarmAudioAndNotification() {
        stopAlarmAudioAndVibration()
        NotificationHelper.cancelAlarmNotification(this)
    }

    private fun stopAlarmAudioAndVibration() {
        handler.removeCallbacks(fadeInRunnable)
        handler.removeCallbacks(autoStopRunnable)

        try {
            mediaPlayer?.let { player ->
                if (player.isPlaying) player.stop()
                player.release()
            }
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
        }

        try {
            fallbackRingtone?.stop()
        } catch (_: Exception) {
        } finally {
            fallbackRingtone = null
        }

        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        } finally {
            vibrator = null
        }
    }

    companion object {
        @Volatile
        var isActive: Boolean = false
            private set
    }
}
