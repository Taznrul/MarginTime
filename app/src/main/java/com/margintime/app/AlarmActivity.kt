package com.margintime.app

import android.app.KeyguardManager
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton

class AlarmActivity : AppCompatActivity() {

    private lateinit var tvAlarmBadge: TextView
    private lateinit var tvAlarmTitle: TextView
    private lateinit var tvAlarmTime: TextView
    private lateinit var btnStart: MaterialButton
    private lateinit var btnSnooze: MaterialButton

    private var mediaPlayer: MediaPlayer? = null
    private var fallbackRingtone: Ringtone? = null

    private var currentTitle: String = "Jadwal MarginTime"
    private var currentStartMillis: Long = 0L
    private var currentEndMillis: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockScreenWindow()
        setContentView(R.layout.activity_alarm)

        tvAlarmBadge = findViewById(R.id.tvAlarmBadge)
        tvAlarmTitle = findViewById(R.id.tvAlarmTitle)
        tvAlarmTime = findViewById(R.id.tvAlarmTime)
        btnStart = findViewById(R.id.btnStart)
        btnSnooze = findViewById(R.id.btnSnooze)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Memerlukan pilihan eksplisit: Mulai atau Tunda 5 menit.
            }
        })

        bindAlarmIntent(intent)
        startAlarmRingtone()

        btnStart.setOnClickListener {
            stopAlarmAudioAndNotification()
            OverlayService.requestRefresh(this)
            finishAndRemoveTask()
        }

        btnSnooze.setOnClickListener {
            stopAlarmAudioAndNotification()
            AlarmScheduler.scheduleSnooze(
                context = this,
                title = currentTitle,
                eventStartMillis = currentStartMillis,
                eventEndMillis = currentEndMillis,
                minutes = 5
            )
            Toast.makeText(this, "Alarm ditunda 5 menit", Toast.LENGTH_SHORT).show()
            finishAndRemoveTask()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        bindAlarmIntent(intent)
        stopAlarmAudio()
        startAlarmRingtone()
    }

    override fun onDestroy() {
        stopAlarmAudio()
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

        val keyguardManager = getSystemService(KeyguardManager::class.java)
        keyguardManager?.requestDismissKeyguard(this, null)
    }

    private fun bindAlarmIntent(sourceIntent: Intent?) {
        currentTitle = sourceIntent?.getStringExtra(AlarmScheduler.EXTRA_EVENT_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: "Jadwal MarginTime"
        currentStartMillis = sourceIntent?.getLongExtra(AlarmScheduler.EXTRA_EVENT_START, 0L) ?: 0L
        currentEndMillis = sourceIntent?.getLongExtra(AlarmScheduler.EXTRA_EVENT_END, 0L) ?: 0L
        val isSnooze = sourceIntent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false) ?: false

        tvAlarmBadge.setText(
            if (isSnooze) R.string.alarm_badge_snooze else R.string.alarm_badge_default
        )
        tvAlarmTitle.text = currentTitle
        tvAlarmTime.text = NotificationHelper.formatTimeRange(currentStartMillis, currentEndMillis)
    }

    private fun startAlarmRingtone() {
        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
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
                start()
            }
        } catch (_: Exception) {
            stopAlarmAudio()
            try {
                fallbackRingtone = RingtoneManager.getRingtone(this, alarmUri)?.apply {
                    audioAttributes = alarmAttributes
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        isLooping = true
                    }
                    play()
                }
            } catch (_: Exception) {
                // Abaikan jika perangkat tidak memiliki ringtone default.
            }
        }
    }

    private fun stopAlarmAudioAndNotification() {
        stopAlarmAudio()
        NotificationHelper.cancelAlarmNotification(this)
    }

    private fun stopAlarmAudio() {
        try {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.stop()
                }
                player.release()
            }
        } catch (_: Exception) {
            // Abaikan error saat pelepasan MediaPlayer.
        } finally {
            mediaPlayer = null
        }

        try {
            fallbackRingtone?.stop()
        } catch (_: Exception) {
            // Abaikan error saat menghentikan Ringtone.
        } finally {
            fallbackRingtone = null
        }
    }
}
