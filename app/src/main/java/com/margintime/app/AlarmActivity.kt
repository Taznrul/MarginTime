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
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

/**
 * Layar Alarm Terisolasi v2.1:
 * - Di Manifest menggunakan taskAffinity="", launchMode="singleInstance", excludeFromRecents="true"
 *   sehingga selesai Mulai (hold 2 detik) atau Tunda (finish trek) selalu langsung menutup bersih
 *   via finishAndRemoveTask() dan kembali ke aplikasi terakhir yang dipakai user (bukan MainActivity).
 */
class AlarmActivity : AppCompatActivity() {

    private lateinit var alarmTopGroup: LinearLayout
    private lateinit var tvAlarmBadge: TextView
    private lateinit var tvAlarmTime: TextView
    private lateinit var tvAlarmMotivation: TextView
    private lateinit var tvAlarmTitle: TextView
    private lateinit var alarmDescBox: LinearLayout
    private lateinit var tvAlarmDesc: TextView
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

    private var currentTitle: String = "Jadwal MarginTime"
    private var currentDesc: String = ""
    private var currentStartMillis: Long = 0L
    private var currentEndMillis: Long = 0L
    private var replayRemaining: Int = 0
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
            val settings = MarginPrefs.getSettings(this)
            stopAlarmAudioAndVibration()
            NotificationHelper.cancelAlarmNotification(this)
            if (!isTestAlarm && settings.replayEnabled && replayRemaining > 0) {
                AlarmScheduler.scheduleReplay(
                    context = this,
                    title = currentTitle,
                    description = currentDesc,
                    eventStartMillis = currentStartMillis,
                    eventEndMillis = currentEndMillis,
                    intervalMinutes = settings.replayIntervalMin,
                    remainingCount = replayRemaining - 1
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
        alarmDescBox = findViewById(R.id.alarmDescBox)
        tvAlarmDesc = findViewById(R.id.tvAlarmDesc)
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
            tvAlarmDesc.maxLines = if (isDescExpanded) 14 else 2
            btnExpandDesc.text = if (isDescExpanded) "▲" else "▼"
            if (!MotionUtils.isReducedMotion(this)) {
                alarmDescBox.pivotX = alarmDescBox.width.toFloat()
                alarmDescBox.pivotY = alarmDescBox.height.toFloat()
                alarmDescBox.scaleY = 0.94f
                alarmDescBox.animate()
                    .scaleY(1f)
                    .setDuration(220L)
                    .setInterpolator(MotionUtils.EASE_OUT)
                    .start()
            }
        }

        // Tombol Mulai: Hold-to-Confirm 2 Detik + Gradasi Hijau Separuh Layar Atas
        btnStart.onHoldStateChanged = { isHolding, _ ->
            if (isHolding) {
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
            if (isDragging) {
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
        btnStart.reset()
        bindAlarmIntent(intent)
        stopAlarmAudioAndVibration()
        startAlarmMediaAndVibration()
    }

    override fun onDestroy() {
        isActive = false
        stopAlarmAudioAndVibration()
        OverlayService.requestRefresh(this) // Munculkan kembali MarginBar setelah alarm selesai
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

        currentTitle = sourceIntent?.getStringExtra(AlarmScheduler.EXTRA_EVENT_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: "Jadwal MarginTime"
        currentDesc = sourceIntent?.getStringExtra(AlarmScheduler.EXTRA_EVENT_DESC).orEmpty()
        currentStartMillis = sourceIntent?.getLongExtra(AlarmScheduler.EXTRA_EVENT_START, 0L) ?: 0L
        currentEndMillis = sourceIntent?.getLongExtra(AlarmScheduler.EXTRA_EVENT_END, 0L) ?: 0L
        val isSnooze = sourceIntent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false) ?: false
        replayRemaining = sourceIntent?.getIntExtra(AlarmScheduler.EXTRA_REPLAY_REMAINING, 0) ?: 0
        isTestAlarm = sourceIntent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST, false) ?: false

        tvAlarmBadge.setText(
            if (isSnooze) R.string.alarm_badge_snooze else R.string.alarm_badge_default
        )
        tvAlarmTitle.text = currentTitle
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
        when {
            custom.descriptionMode == AlarmCustomizeConfig.DESC_NONE || currentDesc.isBlank() -> {
                alarmDescBox.visibility = View.GONE
            }

            custom.descriptionMode == AlarmCustomizeConfig.DESC_HALF -> {
                alarmDescBox.visibility = View.VISIBLE
                tvAlarmDesc.text = currentDesc
                tvAlarmDesc.maxLines = 2
                btnExpandDesc.visibility = View.VISIBLE
                btnExpandDesc.text = "▼"
            }

            else -> {
                alarmDescBox.visibility = View.VISIBLE
                tvAlarmDesc.text = currentDesc
                tvAlarmDesc.maxLines = 14
                btnExpandDesc.visibility = View.GONE
            }
        }
    }

    private fun startAlarmMediaAndVibration() {
        val settings = MarginPrefs.getSettings(this)

        handler.removeCallbacks(autoStopRunnable)
        handler.postDelayed(autoStopRunnable, settings.alarmDurationSec.coerceIn(15, 600) * 1000L)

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
