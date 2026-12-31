package com.margintime.app

import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import com.google.android.material.button.MaterialButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Mengelola seluruh halaman SETTINGS (3 Sub-Menu):
 * 1. PIL & MarginBar (Sticky Segmented Toggle + Haptic Squish Switch + Lightning Divider ⚡ + Opsi)
 * 2. ALARM (Getar, Durasi, Replay, Nada Dering Lokal, Fade-In, Bypass DND, Test Alarm, Sneak Peek)
 * 3. DATA (First-Time Onboarding, Input Link iCal + Save, Pusat 6 Izin, Interval Sinkronisasi,
 *          Cek Update APK, Backup/Restore JSON, Zona Bahaya Merah Kontras)
 */
class SettingsPageController(
    private val activity: AppCompatActivity,
    private val container: FrameLayout,
    private val callbacks: SettingsCallbacks
) {

    interface SettingsCallbacks {
        fun onRequestCalendarAndNotificationPermissions()
        fun onOpenOverlayPermission()
        fun onOpenFullScreenIntentPermission()
        fun onOpenBatteryOptimizationPermission()
        fun onOpenUsageStatsPermission()
        fun onOpenInstallUnknownAppsPermission()
        fun onPickLocalRingtone()
        fun onExportJsonBackup()
        fun onImportJsonBackup()
        fun onDataChanged()
        fun onOnboardingCompleted()
    }

    private var currentSubTab = AuroraNavView.SettingsSubTab.PIL_MARGINBAR
    private var currentPilOrBar = 0 // 0 = PIL, 1 = MarginBar

    private val density = activity.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    fun showSubTab(subTab: AuroraNavView.SettingsSubTab) {
        currentSubTab = subTab
        renderCurrentSubTab()
    }

    fun refresh() {
        renderCurrentSubTab()
    }

    private fun renderCurrentSubTab() {
        container.removeAllViews()
        val view = when (currentSubTab) {
            AuroraNavView.SettingsSubTab.PIL_MARGINBAR -> buildPilMarginBarSettings()
            AuroraNavView.SettingsSubTab.ALARM -> buildAlarmSettings()
            AuroraNavView.SettingsSubTab.DATA -> buildDataSettings()
        }
        container.addView(view)
    }

    // =========================================================================
    // 1. SETTINGS -> PIL & MarginBar
    // =========================================================================
    private fun buildPilMarginBarSettings(): View {
        val settings = MarginPrefs.getSettings(activity)

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setPadding(0, dp(14), 0, 0)
        }

        // STICKY AREA ATAS: Segmented Toggle + Giant Haptic Squish Switch + ON/OFF + Lightning Divider
        root.addView(buildSegmentedToggle(currentPilOrBar) { idx ->
            currentPilOrBar = idx
            renderCurrentSubTab()
        })

        val isOn = if (currentPilOrBar == 0) settings.pilEnabled else settings.marginBarEnabled

        val bigSwitch = HapticSquishSwitchView(activity).apply {
            setCheckedImmediate(isOn)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(104)).apply {
                topMargin = dp(8)
            }
        }
        root.addView(bigSwitch)

        val tvStateLabel = TextView(activity).apply {
            text = if (isOn) "ON" else "OFF"
            gravity = Gravity.CENTER
            setTextColor(if (isOn) Color.parseColor("#00E676") else Color.parseColor("#FF1744"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(null, Typeface.BOLD)
            letterSpacing = 0.14f
        }
        root.addView(tvStateLabel)

        // Commit state ONLY when thumb arrives at the opposite side!
        bigSwitch.onStateCommitted = { committedOn ->
            tvStateLabel.text = if (committedOn) "ON" else "OFF"
            tvStateLabel.setTextColor(if (committedOn) Color.parseColor("#00E676") else Color.parseColor("#FF1744"))

            val latest = MarginPrefs.getSettings(activity)
            val updated = if (currentPilOrBar == 0) {
                latest.copy(pilEnabled = committedOn)
            } else {
                latest.copy(marginBarEnabled = committedOn)
            }
            MarginPrefs.saveSettings(activity, updated)
            OverlayService.start(activity)
            val targetName = if (currentPilOrBar == 0) "PIL" else "MarginBar"
            Toast.makeText(activity, "$targetName ${if (committedOn) "Aktif (ON)" else "Dimatikan (OFF)"}", Toast.LENGTH_SHORT).show()
        }

        // Animated Lightning Bolt Divider ⚡
        root.addView(LightningDividerView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(24)).apply {
                topMargin = dp(6)
                bottomMargin = dp(4)
            }
        })

        // SCROLLABLE OPTIONS BELOW (Normal toggles/checkboxes + Auto-Hide Scrollbar)
        val scroll = ScrollView(activity).apply {
            configureAutoHideScrollbar(this)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(6), dp(16), dp(26))
        }
        scroll.addView(list)
        root.addView(scroll)

        if (currentPilOrBar == 0) {
            // #PIL Locked Blueprint Defaults
            list.addView(makeSwitchRow(
                "Auto-Hide Saat Layar Penuh (Per-App)",
                "Default OFF — tetap nyala walau fullscreen; aktifkan untuk per-app",
                settings.pilAutoHideFullscreen
            ) { checked ->
                MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(pilAutoHideFullscreen = checked))
                OverlayService.requestRefresh(activity)
                renderCurrentSubTab()
            })

            if (settings.pilAutoHideFullscreen) {
                list.addView(buildAppFullscreenCard(isForPil = true, apps = settings.pilFullscreenApps))
            }

            list.addView(makeSwitchRow(
                "Sembunyikan Saat Keyboard Terbuka",
                "Default OFF — Pil tetap tampil saat mengetik",
                settings.pilHideOnKeyboard
            ) { checked ->
                MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(pilHideOnKeyboard = checked))
                OverlayService.requestRefresh(activity)
            })

            list.addView(makeSwitchRow(
                "Tampilkan di Lock Screen (Layar Kunci)",
                "Default ON — tampil saat layar terkunci",
                settings.pilShowOnLockScreen
            ) { checked ->
                MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(pilShowOnLockScreen = checked))
                OverlayService.requestRefresh(activity)
            })

            list.addView(makeSwitchRow(
                "Ketuk Pil untuk Buka MarginTime",
                "Default OFF — tembus sentuhan (click-through)",
                settings.pilTapOpensApp
            ) { checked ->
                MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(pilTapOpensApp = checked))
                OverlayService.requestRefresh(activity)
            })

            list.addView(makeSwitchRow(
                "Tampilkan Saat Jam Kosong",
                "Default OFF — sembunyi otomatis saat tidak ada jadwal aktif",
                settings.pilShowWhenEmpty
            ) { checked ->
                MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(pilShowWhenEmpty = checked))
                OverlayService.requestRefresh(activity)
            })
        } else {
            // #MARGINBAR Options
            list.addView(makeSwitchRow(
                "Sembunyikan Saat Keyboard Terbuka",
                "Otomatis sembunyi saat mengetik (OFF = tetap tampil)",
                settings.marginBarHideOnKeyboard
            ) { checked ->
                MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(marginBarHideOnKeyboard = checked))
                OverlayService.requestRefresh(activity)
            })

            list.addView(buildAppFullscreenCard(isForPil = false, apps = settings.marginBarFullscreenApps))
        }

        return root
    }

    private fun buildAppFullscreenCard(isForPil: Boolean, apps: List<FullscreenAppRule>): View {
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
                bottomMargin = dp(8)
            }
        }
        card.addView(TextView(activity).apply {
            text = "Deteksi Fullscreen Per-App"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTypeface(null, Typeface.BOLD)
        })
        card.addView(TextView(activity).apply {
            text = "Hanya sembunyi saat aplikasi di bawah benar-benar mode Fullscreen (tetap muncul saat scroll biasa)."
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, dp(2), 0, dp(8))
        })

        apps.forEachIndexed { idx, app ->
            val cb = CheckBox(activity).apply {
                text = app.appName
                setTextColor(Color.WHITE)
                isChecked = app.enabled
                setOnCheckedChangeListener { _, checked ->
                    val latest = MarginPrefs.getSettings(activity)
                    val listCopy = (if (isForPil) latest.pilFullscreenApps else latest.marginBarFullscreenApps).toMutableList()
                    if (idx in listCopy.indices) {
                        listCopy[idx] = listCopy[idx].copy(enabled = checked)
                        val updated = if (isForPil) {
                            latest.copy(pilFullscreenApps = listCopy)
                        } else {
                            latest.copy(marginBarFullscreenApps = listCopy)
                        }
                        MarginPrefs.saveSettings(activity, updated)
                        OverlayService.requestRefresh(activity)
                    }
                }
            }
            card.addView(cb)
        }

        card.addView(MaterialButton(activity).apply {
            text = "+ Add Your App"
            isAllCaps = false
            setTextColor(Color.parseColor("#00E676"))
            setBackgroundColor(Color.parseColor("#18222D"))
            cornerRadius = dp(10)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)).apply {
                topMargin = dp(8)
            }
            setOnClickListener { showInstalledAppsPicker(isForPil) }
        })

        return card
    }

    private fun showInstalledAppsPicker(isForPil: Boolean) {
        val pm = activity.packageManager
        val installed = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 || pm.getLaunchIntentForPackage(it.packageName) != null }
            .sortedBy { pm.getApplicationLabel(it).toString().lowercase(Locale.getDefault()) }

        val labels = installed.map { "${pm.getApplicationLabel(it)} (${it.packageName})" }.toTypedArray()
        if (labels.isEmpty()) {
            Toast.makeText(activity, "Tidak ada aplikasi ditemukan.", Toast.LENGTH_SHORT).show()
            return
        }

        AlertDialog.Builder(activity)
            .setTitle("+ Add Your App")
            .setItems(labels) { _, which ->
                val chosen = installed[which]
                val name = pm.getApplicationLabel(chosen).toString()
                val latest = MarginPrefs.getSettings(activity)
                val listCopy = (if (isForPil) latest.pilFullscreenApps else latest.marginBarFullscreenApps).toMutableList()
                if (listCopy.none { it.packageName == chosen.packageName }) {
                    listCopy.add(FullscreenAppRule(chosen.packageName, name, true))
                    val updated = if (isForPil) {
                        latest.copy(pilFullscreenApps = listCopy)
                    } else {
                        latest.copy(marginBarFullscreenApps = listCopy)
                    }
                    MarginPrefs.saveSettings(activity, updated)
                    renderCurrentSubTab()
                    Toast.makeText(activity, "$name ditambahkan ke daftar fullscreen.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // =========================================================================
    // 2. SETTINGS -> ALARM
    // =========================================================================
    private fun buildAlarmSettings(): View {
        val s = MarginPrefs.getSettings(activity)

        val scroll = ScrollView(activity).apply {
            configureAutoHideScrollbar(this)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(28))
        }
        scroll.addView(list)

        list.addView(TextView(activity).apply {
            text = "Pengaturan Alarm"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(46), 0, 0, dp(14))
        })

        list.addView(makeSwitchRow("Getar Saat Alarm Berbunyi", "Aktifkan getaran perangkat saat alarm muncul", s.vibrateOnAlarm) { c ->
            MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(vibrateOnAlarm = c))
        })
        list.addView(makeSwitchRow("Getar Saat Finish Trek Tunda", "Bergetar saat lingkaran mencapai ujung trek tunda", s.vibrateOnSnoozeFinish) { c ->
            MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(vibrateOnSnoozeFinish = c))
        })

        // Durasi Alarm Berbunyi (30s / 1m / 2m / 5m)
        list.addView(makeSectionTitle("Durasi Alarm Berbunyi (Tanpa Respon)"))
        val durRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(30 to "30 detik", 60 to "1 menit", 120 to "2 menit", 300 to "5 menit").forEach { (sec, lbl) ->
            durRow.addView(makeChip(lbl, s.alarmDurationSec == sec) {
                MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(alarmDurationSec = sec))
                renderCurrentSubTab()
            })
        }
        list.addView(durRow)

        // + Add Alarm Replay
        list.addView(makeSectionTitle("Alarm Replay (Ulangi Jika Tanpa Respon)"))
        val replayCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        replayCard.addView(TextView(activity).apply {
            text = if (s.replayEnabled) {
                "Aktif: Ulangi tiap ${s.replayIntervalMin} menit (maks ${s.replayMaxCount}x)"
            } else {
                "Nonaktif — alarm tidak mengulang otomatis"
            }
            setTextColor(if (s.replayEnabled) Color.parseColor("#00E676") else Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        })
        replayCard.addView(MaterialButton(activity).apply {
            text = "+ Add Alarm Replay"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1E293B"))
            cornerRadius = dp(10)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)).apply { topMargin = dp(8) }
            setOnClickListener { showReplayDialog() }
        })
        list.addView(replayCard)

        // Nada Dering Alarm (Default perangkat + lokal audio)
        list.addView(makeSectionTitle("Nada Dering Alarm"))
        val toneCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        toneCard.addView(TextView(activity).apply {
            text = "Saat ini: ${s.ringtoneLabel}"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        })
        val toneBtns = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
        }
        toneBtns.addView(MaterialButton(activity).apply {
            text = "Default HP"
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#242424"))
            setTextColor(Color.WHITE)
            cornerRadius = dp(10)
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(6) }
            setOnClickListener {
                MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(ringtoneUri = "", ringtoneLabel = "Default Perangkat"))
                renderCurrentSubTab()
            }
        })
        toneBtns.addView(MaterialButton(activity).apply {
            text = "Pilih Audio Lokal"
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#1D4ED8"))
            setTextColor(Color.WHITE)
            cornerRadius = dp(10)
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f)
            setOnClickListener { callbacks.onPickLocalRingtone() }
        })
        toneCard.addView(toneBtns)
        list.addView(toneCard)

        // Volume Fade-In (Default ON) & Bypass DND (Default OFF)
        list.addView(makeSwitchRow(
            "Volume Naik Bertahap (Fade-In)",
            "Default ON — volume perlahan naik agar tidak mengagetkan",
            s.volumeFadeIn
        ) { c ->
            MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(volumeFadeIn = c))
        })

        list.addView(makeSwitchRow(
            "Tembus Mode Hening / DND",
            "Default OFF — menghormati mode hening/Jangan Ganggu perangkat",
            s.bypassDnd
        ) { c ->
            MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(bypassDnd = c))
            NotificationHelper.ensureChannels(activity)
        })

        // Uji Alarm Sekarang (Test Alarm)
        list.addView(MaterialButton(activity).apply {
            text = "Uji Alarm Sekarang (Test Alarm)"
            isAllCaps = false
            setTextColor(Color.parseColor("#051B0E"))
            setBackgroundColor(Color.parseColor("#FFB300"))
            cornerRadius = dp(14)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)).apply { topMargin = dp(14) }
            setOnClickListener {
                val now = System.currentTimeMillis()
                val intent = Intent(activity, AlarmActivity::class.java).apply {
                    putExtra(AlarmScheduler.EXTRA_EVENT_TITLE, "Uji Alarm MarginTime v2.0")
                    putExtra(
                        AlarmScheduler.EXTRA_EVENT_DESC,
                        "Ini adalah uji alarm layar penuh. Coba tekan panah ▼ untuk baca penuh, tombol Mulai, atau geser lingkaran pada Trek Menantang Tunda!"
                    )
                    putExtra(AlarmScheduler.EXTRA_EVENT_START, now)
                    putExtra(AlarmScheduler.EXTRA_EVENT_END, now + 45 * 60_000L)
                    putExtra(AlarmScheduler.EXTRA_IS_TEST, true)
                }
                activity.startActivity(intent)
            }
        })

        // Kartu Sneak Peek Paling Bawah (EXACT BLUEPRINT TEXT)
        list.addView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_sneak_peek)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(18)
            }
            addView(TextView(activity).apply {
                text = "✨ SNEAK PEEK"
                setTextColor(Color.parseColor("#A5B4FC"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTypeface(null, Typeface.BOLD)
                letterSpacing = 0.1f
            })
            addView(TextView(activity).apply {
                text = activity.getString(R.string.sneak_peek_alarm)
                setTextColor(Color.parseColor("#E0E7FF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(0, dp(6), 0, 0)
            })
        })

        return scroll
    }

    private fun showReplayDialog() {
        val s = MarginPrefs.getSettings(activity)
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(4))
        }
        val cbEnable = CheckBox(activity).apply {
            text = "Aktifkan Alarm Replay"
            isChecked = s.replayEnabled
        }
        val etMin = EditText(activity).apply {
            hint = "Jeda ulang (menit)"
            setText(s.replayIntervalMin.toString())
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        val etMax = EditText(activity).apply {
            hint = "Maksimal pengulangan"
            setText(s.replayMaxCount.toString())
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        box.addView(cbEnable)
        box.addView(TextView(activity).apply { text = "Jeda ulang (menit):" })
        box.addView(etMin)
        box.addView(TextView(activity).apply { text = "Maksimal pengulangan (kali):" })
        box.addView(etMax)

        AlertDialog.Builder(activity)
            .setTitle("Pengaturan Alarm Replay")
            .setView(box)
            .setPositiveButton("Simpan") { _, _ ->
                val interval = (etMin.text.toString().toIntOrNull() ?: 3).coerceIn(1, 30)
                val maxC = (etMax.text.toString().toIntOrNull() ?: 2).coerceIn(1, 10)
                MarginPrefs.saveSettings(
                    activity,
                    MarginPrefs.getSettings(activity).copy(
                        replayEnabled = cbEnable.isChecked,
                        replayIntervalMin = interval,
                        replayMaxCount = maxC
                    )
                )
                renderCurrentSubTab()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // =========================================================================
    // 3. SETTINGS -> DATA (First-Time Onboarding + iCal + 6 Izin + Update + Danger Zone)
    // =========================================================================
    private fun buildDataSettings(): View {
        val s = MarginPrefs.getSettings(activity)

        val scroll = ScrollView(activity).apply {
            configureAutoHideScrollbar(this)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(30))
        }
        scroll.addView(list)

        list.addView(TextView(activity).apply {
            text = "Data, Izin & Sistem"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(46), 0, 0, dp(12))
        })

        // First-Time Onboarding Tutorial Banner (One-Time Guide)
        if (!s.onboardingDone) {
            list.addView(LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#0F2D24"))
                    cornerRadius = dp(16).toFloat()
                    setStroke(dp(1.5f.toInt()), Color.parseColor("#00E676"))
                }
                setPadding(dp(14), dp(14), dp(14), dp(14))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(12)
                }
                addView(TextView(activity).apply {
                    text = "👋 Selamat Datang di MarginTime v2.0"
                    setTextColor(Color.parseColor("#00E676"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    setTypeface(null, Typeface.BOLD)
                })
                addView(TextView(activity).apply {
                    text = "Langkah cepat memulai:\n1. Tempel link Google Calendar iCal (.ics) di bawah lalu tekan Save.\n2. Aktifkan 6 izin penting agar Pil, MarginBar & Alarm bekerja penuh.\n3. Buka kartu HOME di bawah untuk melihat tumpukan jadwal 3 minggu Anda!"
                    setTextColor(Color.parseColor("#E2E8F0"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setPadding(0, dp(6), 0, dp(10))
                })
                addView(MaterialButton(activity).apply {
                    text = "Mengerti, Tutup Panduan"
                    isAllCaps = false
                    setTextColor(Color.parseColor("#051B0E"))
                    setBackgroundColor(Color.parseColor("#00E676"))
                    cornerRadius = dp(10)
                    setOnClickListener {
                        MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(onboardingDone = true))
                        callbacks.onOnboardingCompleted()
                        renderCurrentSubTab()
                    }
                })
            })
        }

        // 1. Koneksi Google Calendar iCal (.ics) + Save
        list.addView(makeSectionTitle("1. Koneksi Google Calendar (iCal / .ics)"))
        val icalCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        val icalRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val etIcal = EditText(activity).apply {
            setText(s.icalUrl)
            hint = "https://calendar.google.com/calendar/ical/.../basic.ics"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxLines = 2
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvIcalStatus = TextView(activity).apply {
            val cachedCount = MarginPrefs.getCachedIcalEvents(activity).size
            text = if (cachedCount > 0) {
                "✓ Berhasil! $cachedCount jadwal terbaca dari Google Calendar"
            } else {
                "Masukkan link Secret iCal (.ics) Google Calendar Anda lalu tekan Save."
            }
            setTextColor(if (cachedCount > 0) Color.parseColor("#00E676") else Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(8), 0, 0)
        }
        val btnSaveIcal = MaterialButton(activity).apply {
            text = "Save"
            isAllCaps = false
            setTextColor(Color.parseColor("#051B0E"))
            setBackgroundColor(Color.parseColor("#00E676"))
            cornerRadius = dp(10)
            layoutParams = LinearLayout.LayoutParams(dp(74), dp(42)).apply { marginStart = dp(8) }
            setOnClickListener {
                val url = etIcal.text.toString().trim()
                if (url.isBlank() || !url.startsWith("http")) {
                    Toast.makeText(activity, "Link iCal harus diawali http:// atau https://", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                tvIcalStatus.text = "Mengunduh & mem-parsing jadwal 3 minggu…"
                tvIcalStatus.setTextColor(Color.parseColor("#38BDF8"))
                CalendarRepo.syncIcalAsync(activity, url) { ok, count, _, err ->
                    if (ok) {
                        tvIcalStatus.text = "✓ Berhasil! $count jadwal terbaca dari Google Calendar"
                        tvIcalStatus.setTextColor(Color.parseColor("#00E676"))
                        OverlayService.start(activity)
                        callbacks.onDataChanged()
                        renderCurrentSubTab()
                    } else {
                        tvIcalStatus.text = "✕ Gagal membaca iCal: $err"
                        tvIcalStatus.setTextColor(Color.parseColor("#FF5252"))
                    }
                }
            }
        }
        icalRow.addView(etIcal)
        icalRow.addView(btnSaveIcal)
        icalCard.addView(icalRow)
        icalCard.addView(tvIcalStatus)
        list.addView(icalCard)

        // 2. Pusat 6 Izin Aplikasi (Toggle Ceklist Normal)
        list.addView(makeSectionTitle("2. Pusat 6 Izin Aplikasi"))
        val hasOverlay = Settings.canDrawOverlays(activity)
        val hasFsi = isFullScreenIntentAllowed()
        val hasNotifAndCal = NotificationHelper.hasPostNotificationPermission(activity) && CalendarRepo.hasCalendarPermission(activity)
        val hasBattery = isIgnoringBatteryOptimizations()
        val hasUsage = hasUsageStatsPermission()
        val hasInstall = activity.packageManager.canRequestPackageInstalls()

        list.addView(makePermissionCheckRow("1. Izin Overlay (Pil & MarginBar)", hasOverlay) { callbacks.onOpenOverlayPermission() })
        list.addView(makePermissionCheckRow("2. Izin Alarm Layar Penuh (Android 14+)", hasFsi) { callbacks.onOpenFullScreenIntentPermission() })
        list.addView(makePermissionCheckRow("3. Notifikasi, Kalender & Alarm Tepat Waktu", hasNotifAndCal) { callbacks.onRequestCalendarAndNotificationPermissions() })
        list.addView(makePermissionCheckRow("4. Baterai Unrestricted (Bebas Optimasi)", hasBattery) { callbacks.onOpenBatteryOptimizationPermission() })
        list.addView(makePermissionCheckRow("5. Akses Penggunaan / Deteksi Fullscreen", hasUsage) { callbacks.onOpenUsageStatsPermission() })
        list.addView(makePermissionCheckRow("6. Pasang Aplikasi (Auto-Update APK)", hasInstall) { callbacks.onOpenInstallUnknownAppsPermission() })

        // 3. Interval Sinkronisasi Otomatis + Terakhir Disinkronkan
        list.addView(makeSectionTitle("3. Interval Sinkronisasi Otomatis"))
        val syncRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(15 to "15m", 30 to "30m", 60 to "1 jam", 0 to "Manual").forEach { (min, lbl) ->
            syncRow.addView(makeChip(lbl, s.syncIntervalMin == min) {
                MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(syncIntervalMin = min))
                renderCurrentSubTab()
            })
        }
        list.addView(syncRow)
        val lastSyncText = if (s.lastSyncMillis > 0L) {
            SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID")).format(Date(s.lastSyncMillis))
        } else {
            "Belum pernah disinkronkan"
        }
        list.addView(TextView(activity).apply {
            text = "Terakhir disinkronkan: $lastSyncText"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(6), 0, 0)
        })

        // 4. Auto-Update APK
        list.addView(makeSectionTitle("4. Auto-Update APK (GitHub Releases)"))
        val updateCard = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        updateCard.addView(TextView(activity).apply {
            text = "Versi saat ini: v${BuildConfig.VERSION_NAME}"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        updateCard.addView(MaterialButton(activity).apply {
            text = "Cek Update APK"
            isAllCaps = false
            setTextColor(Color.parseColor("#051B0E"))
            setBackgroundColor(Color.parseColor("#00E676"))
            cornerRadius = dp(10)
            setOnClickListener { UpdateChecker.checkForUpdate(activity) }
        })
        list.addView(updateCard)

        // 5. Backup & Restore Pengaturan Customize (JSON)
        list.addView(makeSectionTitle("5. Backup & Restore Pengaturan (JSON)"))
        val backupRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        backupRow.addView(MaterialButton(activity).apply {
            text = "Export JSON"
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#1E293B"))
            setTextColor(Color.WHITE)
            cornerRadius = dp(10)
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(6) }
            setOnClickListener { callbacks.onExportJsonBackup() }
        })
        backupRow.addView(MaterialButton(activity).apply {
            text = "Import JSON"
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#1E293B"))
            setTextColor(Color.WHITE)
            cornerRadius = dp(10)
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f)
            setOnClickListener { callbacks.onImportJsonBackup() }
        })
        list.addView(backupRow)

        // 6. ZONA BERBAHAYA (MERAH KONTRAS MENCENGKAM #D50000 / #FF1744 + ⚠️)
        val dangerCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_danger_zone)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(20)
            }
        }
        dangerCard.addView(TextView(activity).apply {
            text = "⚠️ ZONA BERBAHAYA"
            setTextColor(Color.parseColor("#FF1744"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(null, Typeface.BOLD)
            letterSpacing = 0.08f
        })
        dangerCard.addView(TextView(activity).apply {
            text = "Aksi di bawah bersifat permanen dan akan menghapus cache jadwal atau seluruh pengaturan kustomisasi Anda."
            setTextColor(Color.parseColor("#FCA5A5"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(4), 0, dp(10))
        })
        dangerCard.addView(MaterialButton(activity).apply {
            text = "⚠️ Reset Data / Hapus Cache Jadwal"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#D50000"))
            cornerRadius = dp(12)
            setTypeface(null, Typeface.BOLD)
            setOnClickListener { showDangerResetConfirmation() }
        })
        list.addView(dangerCard)

        return scroll
    }

    private fun showDangerResetConfirmation() {
        AlertDialog.Builder(activity)
            .setTitle("⚠️ Pilih Aksi Reset")
            .setMessage("Pilih apakah Anda ingin menghapus cache jadwal saja atau mereset seluruh data & kustomisasi MarginTime.")
            .setPositiveButton("Hapus Cache Jadwal") { _, _ ->
                AlertDialog.Builder(activity)
                    .setTitle("⚠️ Konfirmasi Hapus Cache")
                    .setMessage("Cache jadwal iCal akan dihapus sampai Anda menyinkronkan ulang. Lanjutkan?")
                    .setPositiveButton("Ya, Hapus Cache") { _, _ ->
                        MarginPrefs.clearScheduleCache(activity)
                        callbacks.onDataChanged()
                        renderCurrentSubTab()
                        Toast.makeText(activity, "Cache jadwal berhasil dihapus.", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
            .setNeutralButton("Reset Semua Data") { _, _ ->
                AlertDialog.Builder(activity)
                    .setTitle("⚠️ Konfirmasi Reset Total")
                    .setMessage("PERINGATAN: Seluruh warna kartu, posisi Pil/MarginBar, link iCal, dan pengaturan alarm akan hilang permanen. Yakin?")
                    .setPositiveButton("YA, RESET TOTAL") { _, _ ->
                        MarginPrefs.resetAllData(activity)
                        OverlayService.stop(activity)
                        callbacks.onDataChanged()
                        renderCurrentSubTab()
                        Toast.makeText(activity, "Seluruh data MarginTime telah direset.", Toast.LENGTH_LONG).show()
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // =========================================================================
    // HELPERS
    // =========================================================================
    private fun buildSegmentedToggle(activeIdx: Int, onSelect: (Int) -> Unit): View {
        val wrapper = FrameLayout(activity).apply {
            setBackgroundResource(R.drawable.bg_segmented_track)
            setPadding(dp(4), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply {
                setMargins(dp(56), 0, dp(16), 0)
            }
        }
        val pill = View(activity).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#00C853"))
                cornerRadius = dp(999).toFloat()
            }
            layoutParams = FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        wrapper.addView(pill)

        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        listOf("PIL", "MarginBar").forEachIndexed { idx, txt ->
            row.addView(TextView(activity).apply {
                text = txt
                gravity = Gravity.CENTER
                setTextColor(if (activeIdx == idx) Color.parseColor("#051B0E") else Color.parseColor("#94A3B8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(null, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                setOnClickListener { onSelect(idx) }
            })
        }
        wrapper.addView(row)
        wrapper.post {
            val halfW = (wrapper.width - dp(8)) / 2
            pill.layoutParams = FrameLayout.LayoutParams(halfW, ViewGroup.LayoutParams.MATCH_PARENT)
            pill.translationX = if (activeIdx == 0) 0f else halfW.toFloat()
        }
        return wrapper
    }

    private fun makeSwitchRow(
        title: String,
        subtitle: String,
        checked: Boolean,
        onToggle: (Boolean) -> Unit
    ): View {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
        }
        val textCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10) }
        }
        textCol.addView(TextView(activity).apply {
            text = title
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTypeface(null, Typeface.BOLD)
        })
        textCol.addView(TextView(activity).apply {
            text = subtitle
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        })
        row.addView(textCol)
        row.addView(SwitchCompat(activity).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
        })
        return row
    }

    private fun makePermissionCheckRow(label: String, granted: Boolean, onClick: () -> Unit): View {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
            setOnClickListener { onClick() }
        }
        row.addView(TextView(activity).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(TextView(activity).apply {
            text = if (granted) "✓ Aktif" else "Aktifkan →"
            setTextColor(if (granted) Color.parseColor("#00E676") else Color.parseColor("#FFB300"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(null, Typeface.BOLD)
        })
        return row
    }

    private fun makeChip(label: String, active: Boolean, onClick: () -> Unit): View {
        return TextView(activity).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(if (active) Color.parseColor("#051B0E") else Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                setColor(if (active) Color.parseColor("#00E676") else Color.parseColor("#242424"))
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            setOnClickListener { onClick() }
        }
    }

    private fun makeSectionTitle(title: String): TextView = TextView(activity).apply {
        text = title.uppercase(Locale.getDefault())
        setTextColor(Color.parseColor("#00E676"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        setTypeface(null, Typeface.BOLD)
        letterSpacing = 0.08f
        setPadding(0, dp(14), 0, dp(6))
    }

    private fun configureAutoHideScrollbar(scrollView: ScrollView) {
        scrollView.isVerticalScrollBarEnabled = true
        scrollView.isScrollbarFadingEnabled = true
        scrollView.scrollBarFadeDuration = 400
    }

    private fun isFullScreenIntentAllowed(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        return activity.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() ?: false
    }

    private fun isIgnoringBatteryOptimizations(): Boolean {
        return activity.getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(activity.packageName) ?: false
    }

    private fun hasUsageStatsPermission(): Boolean {
        val appOps = activity.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), activity.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), activity.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }
}
