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
 * Mengelola seluruh halaman SETTINGS v2.1 (3 Sub-Menu) dengan 60-30-10 Midnight Royal Blue,
 * 7 Aturan "Garis Dikit, Panel Lega", dan 5 Aturan Motion Premium:
 * 1. PIL & MarginBar: Tab Pill Glide + Saklar Haptic Squish Neon (<= 360ms) + ruang lega bersih
 *    + subtitle ringkas tanpa label status bawaan + Divider Inset pada daftar aplikasi
 * 2. ALARM: Panel lega + Origin dropdown durasi + Replay + Audio Lokal + Test Alarm terisolasi + Sneak Peek
 * 3. DATA: Interactive Spotlight Walkthrough (target view asli), tombol "Save" utuh (tidak terpotong),
 *    6 Izin dengan Divider Inset, Origin dropdown Sync, Auto-Update APK, Backup JSON,
 *    dan tombol Reset Data tenang bergaya native modern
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
        fun onIcalInputInteracted()
        fun onIcalSavedSuccess()
        fun onRequestReplayOnboarding()
        fun onDataViewsReady(icalInput: View, saveButton: View, permissionsGroup: View, scrollView: ScrollView)
    }

    private var currentSubTab = AuroraNavView.SettingsSubTab.PIL_MARGINBAR
    private var currentPilOrBar = 0 // 0 = PIL, 1 = MarginBar

    private val density = activity.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    // 60-30-10 Midnight Royal Blue tokens
    private val colSurface = Color.parseColor("#0D1526")
    private val colElevated = Color.parseColor("#13203A")
    private val colSteel = Color.parseColor("#1C3461")
    private val colRoyal = Color.parseColor("#2B59C3")
    private val colBlueAccent = Color.parseColor("#4F8CFF")
    private val colGold = Color.parseColor("#F5B841")
    private val colOnAccent = Color.parseColor("#0B111E")
    private val colGreen = Color.parseColor("#22C55E")
    private val colRedCalm = Color.parseColor("#F87171")
    private val colRedOff = Color.parseColor("#FF2E4C")
    private val colTextPrimary = Color.parseColor("#EFF4FF")
    private val colTextSecondary = Color.parseColor("#8A9EC0")
    private val colTextMuted = Color.parseColor("#5C7196")
    private val colHairline = Color.argb(18, 239, 244, 255) // ~7% opacity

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
    // 1. SETTINGS -> PIL & MarginBar (Tab Pill Glide + Haptic Squish, TANPA Petir)
    // =========================================================================
    private fun buildPilMarginBarSettings(): View {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setPadding(0, dp(14), 0, 0)
        }

        // STICKY TOP: Tab Pill Glide Segmented Toggle (PIL | MarginBar)
        val tabToggle = TabPillGlideView(activity).apply {
            configure(listOf("PIL", "MarginBar"), currentPilOrBar, TabPillGlideView.ThemeStyle.EMERALD)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply {
                setMargins(dp(64), 0, dp(16), 0)
            }
        }
        root.addView(tabToggle)

        val bigSwitch = HapticSquishSwitchView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(116)).apply {
                topMargin = dp(8)
            }
        }
        root.addView(bigSwitch)

        val tvStateLabel = TextView(activity).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            setTypeface(null, Typeface.BOLD)
            letterSpacing = 0.14f
            // Ruang lega bersih di bawah ON/OFF (ikon petir DIHAPUS pada v2.1!)
            setPadding(0, 0, 0, dp(20))
        }
        root.addView(tvStateLabel)

        val scroll = ScrollView(activity).apply {
            configureAutoHideScrollbar(this)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(36))
        }
        scroll.addView(list)
        root.addView(scroll)

        fun populateOptions() {
            val settings = MarginPrefs.getSettings(activity)
            val isOn = if (currentPilOrBar == 0) settings.pilEnabled else settings.marginBarEnabled
            bigSwitch.setCheckedImmediate(isOn)
            tvStateLabel.text = if (isOn) "ON" else "OFF"
            tvStateLabel.setTextColor(if (isOn) colGreen else colRedOff)

            list.removeAllViews()
            val groups = mutableListOf<View>()

            if (currentPilOrBar == 0) {
                // #PIL (Nilai bawaan sistem tetap terkunci di MarginPrefs, subtitle langsung ringkas)
                val pilGroup = makeOptionGroup(topMarginDp = 0)
                pilGroup.addView(makeSwitchRowInGroup(
                    "Auto-Hide Saat Layar Penuh (Per-App)",
                    "Tetap tampil walau layar penuh; aktifkan untuk atur per aplikasi.",
                    settings.pilAutoHideFullscreen
                ) { checked ->
                    MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(pilAutoHideFullscreen = checked))
                    OverlayService.requestRefresh(activity)
                    populateOptions()
                })
                pilGroup.addView(makeGroupDivider())
                pilGroup.addView(makeSwitchRowInGroup(
                    "Sembunyikan Saat Keyboard Terbuka",
                    "Pil tetap tampil saat mengetik.",
                    settings.pilHideOnKeyboard
                ) { checked ->
                    MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(pilHideOnKeyboard = checked))
                    OverlayService.requestRefresh(activity)
                })
                pilGroup.addView(makeGroupDivider())
                pilGroup.addView(makeSwitchRowInGroup(
                    "Tampilkan di Lock Screen",
                    "Tampil saat layar terkunci.",
                    settings.pilShowOnLockScreen
                ) { checked ->
                    MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(pilShowOnLockScreen = checked))
                    OverlayService.requestRefresh(activity)
                })
                pilGroup.addView(makeGroupDivider())
                pilGroup.addView(makeSwitchRowInGroup(
                    "Ketuk Pil untuk Buka MarginTime",
                    "Tembus sentuhan agar tidak mengganggu layar.",
                    settings.pilTapOpensApp
                ) { checked ->
                    MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(pilTapOpensApp = checked))
                    OverlayService.requestRefresh(activity)
                })
                pilGroup.addView(makeGroupDivider())
                pilGroup.addView(makeSwitchRowInGroup(
                    "Tampilkan Saat Jam Kosong",
                    "Sembunyi otomatis saat tidak ada jadwal aktif.",
                    settings.pilShowWhenEmpty
                ) { checked ->
                    MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(pilShowWhenEmpty = checked))
                    OverlayService.requestRefresh(activity)
                })
                list.addView(pilGroup)
                groups.add(pilGroup)

                if (settings.pilAutoHideFullscreen) {
                    val appCard = buildAppFullscreenCard(isForPil = true, apps = settings.pilFullscreenApps)
                    list.addView(appCard)
                    groups.add(appCard)
                }
            } else {
                // #MARGINBAR
                val barGroup = makeOptionGroup(topMarginDp = 0)
                barGroup.addView(makeSwitchRowInGroup(
                    "Sembunyikan Saat Keyboard Terbuka",
                    "Sembunyikan otomatis saat mengetik; nonaktifkan agar tetap tampil.",
                    settings.marginBarHideOnKeyboard
                ) { checked ->
                    MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(marginBarHideOnKeyboard = checked))
                    OverlayService.requestRefresh(activity)
                })
                list.addView(barGroup)
                groups.add(barGroup)

                val appCard = buildAppFullscreenCard(isForPil = false, apps = settings.marginBarFullscreenApps)
                list.addView(appCard)
                groups.add(appCard)
            }

            MotionUtils.animateStaggerIn(groups)
        }

        bigSwitch.onStateCommitted = { committedOn ->
            tvStateLabel.text = if (committedOn) "ON" else "OFF"
            tvStateLabel.setTextColor(if (committedOn) colGreen else colRedOff)

            val latest = MarginPrefs.getSettings(activity)
            val updated = if (currentPilOrBar == 0) {
                latest.copy(pilEnabled = committedOn)
            } else {
                latest.copy(marginBarEnabled = committedOn)
            }
            MarginPrefs.saveSettings(activity, updated)
            OverlayService.start(activity)
            val targetName = if (currentPilOrBar == 0) "PIL" else "MarginBar"
            Toast.makeText(activity, "$targetName ${if (committedOn) "aktif" else "dimatikan"}", Toast.LENGTH_SHORT).show()
        }

        tabToggle.onTabSelected = { idx ->
            currentPilOrBar = idx
            populateOptions()
        }

        populateOptions()
        return root
    }

    private fun buildAppFullscreenCard(isForPil: Boolean, apps: List<FullscreenAppRule>): View {
        val card = makeOptionGroup(topMarginDp = 24)
        card.addView(makeGroupTitle("Deteksi Fullscreen Per-App"))
        card.addView(TextView(activity).apply {
            text = "Hanya sembunyi saat aplikasi di bawah benar-benar dalam mode layar penuh."
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(2), 0, dp(10))
        })

        apps.forEachIndexed { idx, app ->
            if (idx > 0) {
                // Aturan #5: Divider Inset dimulai sejajar awal teks, melewati kolom ikon kiri!
                card.addView(makeInsetDivider(dp(44)))
            }
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, dp(8))
            }
            // Leading initial badge icon
            val initial = app.appName.firstOrNull()?.uppercaseChar()?.toString() ?: "A"
            row.addView(TextView(activity).apply {
                text = initial
                gravity = Gravity.CENTER
                setTextColor(colBlueAccent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTypeface(null, Typeface.BOLD)
                background = GradientDrawable().apply {
                    setColor(colElevated)
                    cornerRadius = dp(8).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(14) }
            })
            row.addView(TextView(activity).apply {
                text = app.appName
                setTextColor(colTextPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(SwitchCompat(activity).apply {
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
            })
            card.addView(row)
        }

        val btnAdd = MaterialButton(activity).apply {
            text = "+ Add Your App"
            isAllCaps = false
            insetTop = 0
            insetBottom = 0
            setTextColor(colBlueAccent)
            setBackgroundColor(colElevated)
            cornerRadius = dp(12)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)).apply {
                topMargin = dp(12)
            }
            setOnClickListener { showInstalledAppsPicker(isForPil) }
        }
        MotionUtils.attachPressSpring(btnAdd)
        card.addView(btnAdd)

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
    // 2. SETTINGS -> ALARM (Panel Lega, Origin Dropdown, Subtitle Ringkas)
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
            setPadding(dp(16), dp(20), dp(16), dp(36))
        }
        scroll.addView(list)

        list.addView(TextView(activity).apply {
            text = "Pengaturan Alarm"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(48), 0, 0, dp(16))
        })

        val groups = mutableListOf<View>()

        // Group 1: Getaran (Divider Inset)
        val vibGroup = makeOptionGroup(topMarginDp = 4)
        vibGroup.addView(makeSwitchRowInGroup(
            "Getar Saat Alarm Berbunyi",
            "Aktifkan getaran perangkat saat alarm muncul.",
            s.vibrateOnAlarm
        ) { c ->
            MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(vibrateOnAlarm = c))
        })
        vibGroup.addView(makeGroupDivider())
        vibGroup.addView(makeSwitchRowInGroup(
            "Getar Saat Trigger Tunda Selesai",
            "Bergetar saat lingkaran mencapai ujung trek tunda.",
            s.vibrateOnSnoozeFinish
        ) { c ->
            MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(vibrateOnSnoozeFinish = c))
        })
        list.addView(vibGroup)
        groups.add(vibGroup)

        // Group 2: Durasi (Origin Dropdown) & Alarm Replay
        val durReplayGroup = makeOptionGroup(topMarginDp = 24)
        durReplayGroup.addView(makeGroupTitle("Durasi & Pengulangan"))

        val durItems = listOf(30 to "30 detik", 60 to "1 menit", 120 to "2 menit", 300 to "5 menit")
        val curDurIdx = durItems.indexOfFirst { it.first == s.alarmDurationSec }.coerceAtLeast(1)
        val durDropBtn = makeOriginDropdownButton("Durasi bunyi tanpa respon", durItems[curDurIdx].second) { anchor ->
            MotionUtils.showOriginDropdown(anchor, durItems.map { it.second }, curDurIdx) { picked ->
                MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(alarmDurationSec = durItems[picked].first))
                renderCurrentSubTab()
            }
        }
        durReplayGroup.addView(durDropBtn)

        durReplayGroup.addView(makeGroupDivider())
        durReplayGroup.addView(TextView(activity).apply {
            text = if (s.replayEnabled) {
                "Alarm Replay aktif — ulangi tiap ${s.replayIntervalMin} menit (maks ${s.replayMaxCount}x)"
            } else {
                "Alarm Replay nonaktif — tidak mengulang otomatis"
            }
            fontFeatureSettings = "tnum"
            setTextColor(if (s.replayEnabled) colGreen else colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, dp(4), 0, dp(10))
        })
        val btnReplay = MaterialButton(activity).apply {
            text = "+ Add Alarm Replay"
            isAllCaps = false
            insetTop = 0
            insetBottom = 0
            setTextColor(colTextPrimary)
            setBackgroundColor(colElevated)
            cornerRadius = dp(12)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42))
            setOnClickListener { showReplayDialog() }
        }
        MotionUtils.attachPressSpring(btnReplay)
        durReplayGroup.addView(btnReplay)
        list.addView(durReplayGroup)
        groups.add(durReplayGroup)

        // Group 3: Nada Dering, Fade-In & Bypass DND (subtitle ringkas)
        val audioGroup = makeOptionGroup(topMarginDp = 24)
        audioGroup.addView(makeGroupTitle("Nada Dering & Audio"))
        audioGroup.addView(TextView(activity).apply {
            text = "Saat ini: ${s.ringtoneLabel}"
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, dp(2), 0, dp(10))
        })
        val toneBtns = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
        val btnDefTone = MaterialButton(activity).apply {
            text = "Default HP"
            isAllCaps = false
            insetTop = 0
            insetBottom = 0
            setBackgroundColor(colElevated)
            setTextColor(colTextPrimary)
            cornerRadius = dp(10)
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(8) }
            setOnClickListener {
                MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(ringtoneUri = "", ringtoneLabel = "Default Perangkat"))
                renderCurrentSubTab()
            }
        }
        val btnLocalTone = MaterialButton(activity).apply {
            text = "Pilih Audio Lokal"
            isAllCaps = false
            insetTop = 0
            insetBottom = 0
            setBackgroundColor(colRoyal)
            setTextColor(colTextPrimary)
            cornerRadius = dp(10)
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f)
            setOnClickListener { callbacks.onPickLocalRingtone() }
        }
        MotionUtils.attachPressSpring(btnDefTone)
        MotionUtils.attachPressSpring(btnLocalTone)
        toneBtns.addView(btnDefTone)
        toneBtns.addView(btnLocalTone)
        audioGroup.addView(toneBtns)

        audioGroup.addView(makeGroupDivider())
        audioGroup.addView(makeSwitchRowInGroup(
            "Volume Naik Bertahap (Fade-In)",
            "Volume perlahan naik agar tidak mengagetkan.",
            s.volumeFadeIn
        ) { c ->
            MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(volumeFadeIn = c))
        })
        audioGroup.addView(makeGroupDivider())
        audioGroup.addView(makeSwitchRowInGroup(
            "Tembus Mode Hening / DND",
            "Tetap berbunyi walau mode hening atau Jangan Ganggu aktif.",
            s.bypassDnd
        ) { c ->
            MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(bypassDnd = c))
            NotificationHelper.ensureChannels(activity)
        })
        list.addView(audioGroup)
        groups.add(audioGroup)

        // Uji Alarm Sekarang (Isolated Task Flags!)
        val btnTestAlarm = MaterialButton(activity).apply {
            text = "Uji Alarm Sekarang (Test Alarm)"
            isAllCaps = false
            insetTop = 0
            insetBottom = 0
            setTextColor(colOnAccent)
            setBackgroundColor(colGold)
            cornerRadius = dp(14)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)).apply {
                topMargin = dp(24)
            }
            setOnClickListener {
                val now = System.currentTimeMillis()
                val intent = Intent(activity, AlarmActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                    )
                    putExtra(AlarmScheduler.EXTRA_EVENT_TITLE, "Uji Alarm MarginTime v2.1")
                    putExtra(
                        AlarmScheduler.EXTRA_EVENT_DESC,
                        "Uji layar alarm terisolasi. Tahan tombol Mulai 2 detik untuk gradasi hijau, atau tarik lingkaran merah Tunda di kanan untuk trek acak."
                    )
                    putExtra(AlarmScheduler.EXTRA_EVENT_START, now)
                    putExtra(AlarmScheduler.EXTRA_EVENT_END, now + 45 * 60_000L)
                    putExtra(AlarmScheduler.EXTRA_IS_TEST, true)
                }
                activity.startActivity(intent)
            }
        }
        MotionUtils.attachPressSpring(btnTestAlarm)
        list.addView(btnTestAlarm)
        groups.add(btnTestAlarm)

        // Kartu Sneak Peek Paling Bawah (EXACT BLUEPRINT QUOTE)
        val sneakPeek = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_sneak_peek)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(24)
            }
            addView(TextView(activity).apply {
                text = "Rencana pembaruan"
                setTextColor(colBlueAccent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTypeface(null, Typeface.BOLD)
            })
            addView(TextView(activity).apply {
                text = activity.getString(R.string.sneak_peek_alarm)
                setTextColor(colTextSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(0, dp(6), 0, 0)
            })
        }
        list.addView(sneakPeek)
        groups.add(sneakPeek)

        MotionUtils.animateStaggerIn(groups)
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
    // 3. SETTINGS -> DATA (Spotlight Targets + Utuh "Save" + Clean Reset Data)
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
            setPadding(dp(16), dp(20), dp(16), dp(36))
        }
        scroll.addView(list)

        list.addView(TextView(activity).apply {
            text = "Data, Izin & Sistem"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(48), 0, 0, dp(16))
        })

        val groups = mutableListOf<View>()

        // Group 1: Koneksi Google Calendar (iCal / .ics) — Tombol "Save" utuh tidak terpotong!
        val icalGroup = makeOptionGroup(topMarginDp = 4)
        icalGroup.addView(makeGroupTitle("Koneksi Google Calendar (iCal)"))
        val icalRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
        }
        val etIcal = EditText(activity).apply {
            setText(s.icalUrl)
            hint = "https://calendar.google.com/.../basic.ics"
            setTextColor(colTextPrimary)
            setHintTextColor(colTextMuted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxLines = 2
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { callbacks.onIcalInputInteracted() }
        }
        MotionUtils.applyFocusBorder(etIcal, restingBg = colElevated, focusedBorderColor = colGold)

        val tvIcalStatus = TextView(activity).apply {
            val cachedCount = MarginPrefs.getCachedIcalEvents(activity).size
            text = if (cachedCount > 0) {
                "✓ Berhasil! $cachedCount jadwal terbaca dari Google Calendar"
            } else {
                "Masukkan link Secret iCal (.ics) Google Calendar lalu tekan Save."
            }
            fontFeatureSettings = "tnum"
            setTextColor(if (cachedCount > 0) colGreen else colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(10), 0, 0)
        }

        // PERBAIKAN BUG v2.1: minWidth & padding memadai + WRAP_CONTENT agar "Save" 100% utuh!
        val btnSaveIcal = MaterialButton(activity).apply {
            text = "Save"
            isAllCaps = false
            maxLines = 1
            insetTop = 0
            insetBottom = 0
            minWidth = dp(84)
            minimumWidth = dp(84)
            setPadding(dp(18), 0, dp(18), 0)
            setTextColor(colOnAccent)
            setBackgroundColor(colGold)
            cornerRadius = dp(12)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)).apply {
                marginStart = dp(10)
            }
            setOnClickListener {
                val url = etIcal.text.toString().trim()
                if (url.isBlank() || !url.startsWith("http")) {
                    Toast.makeText(activity, "Link iCal harus diawali http:// atau https://", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                tvIcalStatus.text = "Mengunduh & mem-parsing jadwal 3 minggu…"
                tvIcalStatus.setTextColor(colBlueAccent)
                CalendarRepo.syncIcalAsync(activity, url) { ok, count, _, err ->
                    if (ok) {
                        tvIcalStatus.text = "✓ Berhasil! $count jadwal terbaca dari Google Calendar"
                        tvIcalStatus.setTextColor(colGreen)
                        OverlayService.start(activity)
                        callbacks.onDataChanged()
                        callbacks.onIcalSavedSuccess()
                    } else {
                        tvIcalStatus.text = "✕ Gagal membaca iCal: $err"
                        tvIcalStatus.setTextColor(colRedCalm)
                    }
                }
            }
        }
        MotionUtils.attachPressSpring(btnSaveIcal)

        icalRow.addView(etIcal)
        icalRow.addView(btnSaveIcal)
        icalGroup.addView(icalRow)
        icalGroup.addView(tvIcalStatus)
        list.addView(icalGroup)
        groups.add(icalGroup)

        // Group 2: Pusat 6 Izin Aplikasi (Divider Inset sejajar teks, 0 garis vertikal)
        val permGroup = makeOptionGroup(topMarginDp = 24)
        permGroup.addView(makeGroupTitle("Pusat 6 Izin Aplikasi"))
        val hasOverlay = Settings.canDrawOverlays(activity)
        val hasFsi = isFullScreenIntentAllowed()
        val hasNotifAndCal = NotificationHelper.hasPostNotificationPermission(activity) && CalendarRepo.hasCalendarPermission(activity)
        val hasBattery = isIgnoringBatteryOptimizations()
        val hasUsage = hasUsageStatsPermission()
        val hasInstall = activity.packageManager.canRequestPackageInstalls()

        val permEntries = listOf(
            Triple("OV", "Izin Overlay (Pil & MarginBar)", hasOverlay to { callbacks.onOpenOverlayPermission() }),
            Triple("AL", "Izin Alarm Layar Penuh (Android 14+)", hasFsi to { callbacks.onOpenFullScreenIntentPermission() }),
            Triple("NF", "Notifikasi, Kalender & Alarm Tepat Waktu", hasNotifAndCal to { callbacks.onRequestCalendarAndNotificationPermissions() }),
            Triple("BT", "Baterai Unrestricted (Bebas Optimasi)", hasBattery to { callbacks.onOpenBatteryOptimizationPermission() }),
            Triple("FS", "Akses Penggunaan (Deteksi Fullscreen)", hasUsage to { callbacks.onOpenUsageStatsPermission() }),
            Triple("UP", "Pasang Aplikasi (Auto-Update APK)", hasInstall to { callbacks.onOpenInstallUnknownAppsPermission() })
        )
        permEntries.forEachIndexed { idx, (code, label, pair) ->
            if (idx > 0) permGroup.addView(makeInsetDivider(dp(44)))
            permGroup.addView(makePermissionRow(code, label, pair.first, pair.second))
        }
        list.addView(permGroup)
        groups.add(permGroup)

        // Group 3: Interval Sinkronisasi Otomatis (Origin Dropdown) + Auto-Update + Backup
        val syncUpdateGroup = makeOptionGroup(topMarginDp = 24)
        syncUpdateGroup.addView(makeGroupTitle("Sinkronisasi & Pembaruan"))

        val syncOptions = listOf(15 to "Setiap 15 menit", 30 to "Setiap 30 menit", 60 to "Setiap 1 jam", 0 to "Manual")
        val curSyncIdx = syncOptions.indexOfFirst { it.first == s.syncIntervalMin }.coerceAtLeast(1)
        syncUpdateGroup.addView(makeOriginDropdownButton("Interval sinkronisasi otomatis", syncOptions[curSyncIdx].second) { anchor ->
            MotionUtils.showOriginDropdown(anchor, syncOptions.map { it.second }, curSyncIdx) { picked ->
                MarginPrefs.saveSettings(activity, MarginPrefs.getSettings(activity).copy(syncIntervalMin = syncOptions[picked].first))
                renderCurrentSubTab()
            }
        })

        val lastSyncText = if (s.lastSyncMillis > 0L) {
            SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID")).format(Date(s.lastSyncMillis))
        } else {
            "Belum pernah disinkronkan"
        }
        syncUpdateGroup.addView(TextView(activity).apply {
            text = "Terakhir disinkronkan: $lastSyncText"
            fontFeatureSettings = "tnum"
            setTextColor(colTextMuted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, dp(6), 0, dp(10))
        })

        syncUpdateGroup.addView(makeGroupDivider())

        val updateRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(4))
        }
        updateRow.addView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(activity).apply {
                text = "Auto-Update APK"
                setTextColor(colTextPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setTypeface(null, Typeface.BOLD)
            })
            addView(TextView(activity).apply {
                text = "Versi saat ini: v${BuildConfig.VERSION_NAME}"
                fontFeatureSettings = "tnum"
                setTextColor(colTextSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            })
        })
        val btnUpdate = MaterialButton(activity).apply {
            text = "Cek Update APK"
            isAllCaps = false
            insetTop = 0
            insetBottom = 0
            setTextColor(colOnAccent)
            setBackgroundColor(colGold)
            cornerRadius = dp(10)
            setTypeface(null, Typeface.BOLD)
            setOnClickListener { UpdateChecker.checkForUpdate(activity) }
        }
        MotionUtils.attachPressSpring(btnUpdate)
        updateRow.addView(btnUpdate)
        syncUpdateGroup.addView(updateRow)

        syncUpdateGroup.addView(makeGroupDivider())
        syncUpdateGroup.addView(TextView(activity).apply {
            text = "Backup & Restore Pengaturan Customize (JSON)"
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(2), 0, dp(8))
        })
        val backupRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        val btnExport = MaterialButton(activity).apply {
            text = "Export JSON"
            isAllCaps = false
            insetTop = 0
            insetBottom = 0
            setBackgroundColor(colElevated)
            setTextColor(colTextPrimary)
            cornerRadius = dp(10)
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(8) }
            setOnClickListener { callbacks.onExportJsonBackup() }
        }
        val btnImport = MaterialButton(activity).apply {
            text = "Import JSON"
            isAllCaps = false
            insetTop = 0
            insetBottom = 0
            setBackgroundColor(colElevated)
            setTextColor(colTextPrimary)
            cornerRadius = dp(10)
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f)
            setOnClickListener { callbacks.onImportJsonBackup() }
        }
        MotionUtils.attachPressSpring(btnExport)
        MotionUtils.attachPressSpring(btnImport)
        backupRow.addView(btnExport)
        backupRow.addView(btnImport)
        syncUpdateGroup.addView(backupRow)

        list.addView(syncUpdateGroup)
        groups.add(syncUpdateGroup)

        // Group 4: Tutorial & Reset Data Bersih (gaya native modern, merah tenang #F87171)
        val maintenanceGroup = makeOptionGroup(topMarginDp = 24)

        val replayRow = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(6))
            setOnClickListener { callbacks.onRequestReplayOnboarding() }
        }
        MotionUtils.attachPressSpring(replayRow)
        replayRow.addView(TextView(activity).apply {
            text = "Ulangi Tutorial Onboarding"
            setTextColor(colBlueAccent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTypeface(null, Typeface.BOLD)
        })
        replayRow.addView(TextView(activity).apply {
            text = "Jalankan kembali panduan sorotan langkah demi langkah."
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(2), 0, 0)
        })
        maintenanceGroup.addView(replayRow)

        maintenanceGroup.addView(makeGroupDivider())

        val resetRow = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, dp(4))
            setOnClickListener { showCleanResetConfirmation() }
        }
        MotionUtils.attachPressSpring(resetRow)
        resetRow.addView(TextView(activity).apply {
            text = "Reset Data / Hapus Cache Jadwal"
            setTextColor(colRedCalm) // Merah tenang/terukur #F87171 di atas permukaan gelap
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(null, Typeface.BOLD)
        })
        resetRow.addView(TextView(activity).apply {
            text = "Hapus cache jadwal iCal atau kembalikan seluruh pengaturan ke awal."
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(2), 0, 0)
        })
        maintenanceGroup.addView(resetRow)

        list.addView(maintenanceGroup)
        groups.add(maintenanceGroup)

        MotionUtils.animateStaggerIn(groups)

        // Notify MainActivity once layout is measured so Spotlight Walkthrough can target exact real widgets!
        scroll.post {
            callbacks.onDataViewsReady(etIcal, btnSaveIcal, permGroup, scroll)
        }

        return scroll
    }

    private fun showCleanResetConfirmation() {
        AlertDialog.Builder(activity)
            .setTitle("Reset Data MarginTime")
            .setMessage("Pilih apakah Anda ingin menghapus cache jadwal iCal saja atau mengatur ulang seluruh data dan kustomisasi MarginTime.")
            .setPositiveButton("Hapus Cache Jadwal") { _, _ ->
                AlertDialog.Builder(activity)
                    .setTitle("Konfirmasi Hapus Cache")
                    .setMessage("Cache jadwal iCal akan dihapus sampai Anda menyinkronkan ulang. Lanjutkan?")
                    .setPositiveButton("Hapus Cache") { _, _ ->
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
                    .setTitle("Konfirmasi Reset Total")
                    .setMessage("Seluruh warna kartu, posisi Pil/MarginBar, link iCal, dan pengaturan alarm akan dikembalikan ke awal. Yakin ingin melanjutkan?")
                    .setPositiveButton("Reset Semua") { _, _ ->
                        MarginPrefs.resetAllData(activity)
                        OverlayService.stop(activity)
                        callbacks.onDataChanged()
                        renderCurrentSubTab()
                        Toast.makeText(activity, "Seluruh data MarginTime telah diatur ulang.", Toast.LENGTH_LONG).show()
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // =========================================================================
    // HELPERS (7 Aturan "Garis Dikit, Panel Lega" + 5 Aturan Motion)
    // =========================================================================
    private fun makeOptionGroup(topMarginDp: Int): LinearLayout = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(colSurface)
            cornerRadius = dp(16).toFloat()
        }
        setPadding(dp(16), dp(14), dp(16), dp(14))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(topMarginDp)
        }
    }

    private fun makeGroupTitle(title: String): TextView = TextView(activity).apply {
        text = title
        setTextColor(colTextPrimary)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setTypeface(null, Typeface.BOLD)
        setPadding(0, 0, 0, dp(4))
    }

    private fun makeGroupDivider(): View = View(activity).apply {
        setBackgroundColor(colHairline)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
            topMargin = dp(8)
            bottomMargin = dp(8)
        }
    }

    private fun makeInsetDivider(insetStartPx: Int): View = View(activity).apply {
        setBackgroundColor(colHairline)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
            marginStart = insetStartPx
            topMargin = dp(4)
            bottomMargin = dp(4)
        }
    }

    private fun makeSwitchRowInGroup(
        title: String,
        subtitle: String,
        checked: Boolean,
        onToggle: (Boolean) -> Unit
    ): View {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }
        val textCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(12) }
        }
        textCol.addView(TextView(activity).apply {
            text = title
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTypeface(null, Typeface.BOLD)
        })
        textCol.addView(TextView(activity).apply {
            text = subtitle
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(2), 0, 0)
        })
        row.addView(textCol)
        row.addView(SwitchCompat(activity).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
        })
        return row
    }

    private fun makePermissionRow(code: String, label: String, granted: Boolean, onClick: () -> Unit): View {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(9), 0, dp(9))
            setOnClickListener { onClick() }
        }
        MotionUtils.attachPressSpring(row)
        row.addView(TextView(activity).apply {
            text = code
            gravity = Gravity.CENTER
            setTextColor(if (granted) colGreen else colGold)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply {
                setColor(colElevated)
                cornerRadius = dp(8).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(14) }
        })
        row.addView(TextView(activity).apply {
            text = label
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
        })
        row.addView(TextView(activity).apply {
            text = if (granted) "✓ Aktif" else "Atur →"
            setTextColor(if (granted) colGreen else colGold)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(null, Typeface.BOLD)
        })
        return row
    }

    private fun makeOriginDropdownButton(
        label: String,
        currentValue: String,
        onOpen: (View) -> Unit
    ): View {
        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, dp(4))
        }
        col.addView(TextView(activity).apply {
            text = label
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, 0, 0, dp(6))
        })
        val btn = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(colElevated)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), colHairline)
            }
            setPadding(dp(14), dp(11), dp(14), dp(11))
        }
        btn.addView(TextView(activity).apply {
            text = currentValue
            fontFeatureSettings = "tnum"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        btn.addView(TextView(activity).apply {
            text = "▾"
            setTextColor(colGold)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        })
        MotionUtils.attachPressSpring(btn)
        btn.setOnClickListener { onOpen(btn) }
        col.addView(btn)
        return col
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
