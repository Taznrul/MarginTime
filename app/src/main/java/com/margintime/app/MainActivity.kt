package com.margintime.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton

class MainActivity : AppCompatActivity() {

    private lateinit var tvAppVersion: TextView
    private lateinit var tvTodayCount: TextView
    private lateinit var tvNextEvent: TextView
    private lateinit var tvServiceStatus: TextView
    private lateinit var tvStatusCalendarNotif: TextView
    private lateinit var tvStatusOverlay: TextView
    private lateinit var tvStatusFullScreen: TextView
    private lateinit var tvStatusBattery: TextView

    private lateinit var btnPermCalendarNotif: MaterialButton
    private lateinit var btnPermOverlay: MaterialButton
    private lateinit var btnPermFullScreen: MaterialButton
    private lateinit var btnPermBattery: MaterialButton
    private lateinit var btnSyncActivate: MaterialButton
    private lateinit var btnCheckUpdate: MaterialButton

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshDashboard()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        NotificationHelper.ensureChannels(this)

        tvAppVersion = findViewById(R.id.tvAppVersion)
        tvTodayCount = findViewById(R.id.tvTodayCount)
        tvNextEvent = findViewById(R.id.tvNextEvent)
        tvServiceStatus = findViewById(R.id.tvServiceStatus)
        tvStatusCalendarNotif = findViewById(R.id.tvStatusCalendarNotif)
        tvStatusOverlay = findViewById(R.id.tvStatusOverlay)
        tvStatusFullScreen = findViewById(R.id.tvStatusFullScreen)
        tvStatusBattery = findViewById(R.id.tvStatusBattery)

        btnPermCalendarNotif = findViewById(R.id.btnPermCalendarNotif)
        btnPermOverlay = findViewById(R.id.btnPermOverlay)
        btnPermFullScreen = findViewById(R.id.btnPermFullScreen)
        btnPermBattery = findViewById(R.id.btnPermBattery)
        btnSyncActivate = findViewById(R.id.btnSyncActivate)
        btnCheckUpdate = findViewById(R.id.btnCheckUpdate)

        tvAppVersion.text = "v${BuildConfig.VERSION_NAME}"

        setupButtons()
    }

    override fun onResume() {
        super.onResume()
        refreshDashboard()
    }

    private fun setupButtons() {
        // 1. Izin READ_CALENDAR & POST_NOTIFICATIONS (Android 13+)
        btnPermCalendarNotif.setOnClickListener {
            val permissions = mutableListOf(Manifest.permission.READ_CALENDAR)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            permissionLauncher.launch(permissions.toTypedArray())
        }

        // 2. Shortcut ke Settings.ACTION_MANAGE_OVERLAY_PERMISSION
        btnPermOverlay.setOnClickListener {
            openSettingsSafely(
                primaryIntent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                ),
                fallbackIntent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
            )
        }

        // 3. Shortcut ke Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT (Android 14+)
        btnPermFullScreen.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                openSettingsSafely(
                    primaryIntent = Intent(
                        Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:$packageName")
                    ),
                    fallbackIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    }
                )
            } else {
                Toast.makeText(
                    this,
                    getString(R.string.toast_fsi_auto_enabled),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        // 4. Shortcut ke Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
        btnPermBattery.setOnClickListener {
            requestIgnoreBatteryOptimization()
        }

        // Tombol Utama: Sinkronisasi & Aktifkan MarginTime
        btnSyncActivate.setOnClickListener {
            if (!CalendarRepo.hasCalendarPermission(this)) {
                Toast.makeText(
                    this,
                    "Berikan izin Kalender terlebih dahulu (tombol 1).",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(
                    this,
                    "Aktifkan izin Overlay terlebih dahulu (tombol 2).",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val nextScheduled = AlarmScheduler.scheduleNextEventAlarm(this)
            OverlayService.start(this)

            val message = if (nextScheduled != null) {
                "MarginTime aktif! Alarm berikutnya: ${nextScheduled.title} (${NotificationHelper.formatTime(nextScheduled.startMillis)})"
            } else {
                "MarginTime aktif! Pill overlay menyala (belum ada jadwal berikutnya)."
            }
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()

            // Refresh singkat setelah service mulai berjalan
            tvServiceStatus.postDelayed({ refreshDashboard() }, 250L)
        }

        // Tombol Cek Update dari GitHub Releases
        btnCheckUpdate.setOnClickListener {
            UpdateChecker.checkForUpdate(this)
        }
    }

    @SuppressLint("BatteryLife")
    private fun requestIgnoreBatteryOptimization() {
        openSettingsSafely(
            primaryIntent = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:$packageName")
            ),
            fallbackIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        )
    }

    private fun openSettingsSafely(primaryIntent: Intent, fallbackIntent: Intent) {
        try {
            startActivity(primaryIntent)
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(fallbackIntent)
            } catch (_: Exception) {
                Toast.makeText(
                    this,
                    "Halaman pengaturan tidak tersedia di perangkat ini.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun refreshDashboard() {
        val hasCalendar = CalendarRepo.hasCalendarPermission(this)
        val hasNotif = NotificationHelper.hasPostNotificationPermission(this)
        val hasOverlay = Settings.canDrawOverlays(this)
        val hasFullScreen = isFullScreenIntentAllowed()
        val isUnrestrictedBattery = isIgnoringBatteryOptimizations()

        setStatusRow(
            textView = tvStatusCalendarNotif,
            ok = hasCalendar && hasNotif,
            label = "Kalender & Notifikasi",
            detailOk = "Aktif",
            detailMissing = when {
                !hasCalendar && !hasNotif -> "Belum diizinkan"
                !hasCalendar -> "Izin Kalender belum aktif"
                else -> "Izin Notifikasi belum aktif"
            }
        )

        setStatusRow(
            textView = tvStatusOverlay,
            ok = hasOverlay,
            label = "Overlay Pill",
            detailOk = "Aktif",
            detailMissing = "Belum diizinkan"
        )

        setStatusRow(
            textView = tvStatusFullScreen,
            ok = hasFullScreen,
            label = "Alarm Layar Penuh",
            detailOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                "Aktif"
            } else {
                "Otomatis Aktif (Android <= 13)"
            },
            detailMissing = "Belum diizinkan (Android 14+)"
        )

        setStatusRow(
            textView = tvStatusBattery,
            ok = isUnrestrictedBattery,
            label = "Baterai Unrestricted",
            detailOk = "Aktif",
            detailMissing = "Masih dioptimasi sistem"
        )

        if (hasCalendar) {
            val todayEvents = CalendarRepo.getTodayEvents(this)
            val currentEvent = CalendarRepo.getCurrentEvent(this)
            val nextEvent = CalendarRepo.getNextUpcomingEvent(this)

            tvTodayCount.text = "Jadwal hari ini: ${todayEvents.size} acara"
            tvNextEvent.text = when {
                currentEvent != null -> {
                    "Sedang berlangsung: ${currentEvent.title} (${NotificationHelper.formatTimeRange(currentEvent.startMillis, currentEvent.endMillis)})"
                }

                nextEvent != null -> {
                    "Berikutnya: ${nextEvent.title} (${NotificationHelper.formatTime(nextEvent.startMillis)})"
                }

                else -> {
                    "Tidak ada jadwal tersisa hari ini."
                }
            }
        } else {
            tvTodayCount.text = "Jadwal hari ini: -"
            tvNextEvent.text = "Izinkan akses Kalender untuk menyinkronkan Google Calendar."
        }

        tvServiceStatus.text = if (OverlayService.isRunning) {
            "Status Pill Mengambang: Aktif"
        } else {
            "Status Pill Mengambang: Belum aktif"
        }
        tvServiceStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (OverlayService.isRunning) R.color.status_ok else R.color.text_secondary
            )
        )
    }

    private fun setStatusRow(
        textView: TextView,
        ok: Boolean,
        label: String,
        detailOk: String,
        detailMissing: String
    ) {
        val symbol = if (ok) "●" else "○"
        val statusText = if (ok) detailOk else detailMissing
        textView.text = "$symbol $label: $statusText"
        textView.setTextColor(
            ContextCompat.getColor(
                this,
                if (ok) R.color.status_ok else R.color.status_error
            )
        )
    }

    private fun isFullScreenIntentAllowed(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return true
        }
        val manager = getSystemService(NotificationManager::class.java) ?: return false
        return manager.canUseFullScreenIntent()
    }

    private fun isIgnoringBatteryOptimizations(): Boolean {
        val powerManager = getSystemService(PowerManager::class.java) ?: return false
        return powerManager.isIgnoringBatteryOptimizations(packageName)
    }
}
