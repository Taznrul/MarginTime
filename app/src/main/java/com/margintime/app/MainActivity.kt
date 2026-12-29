package com.margintime.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.RenderEffect
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var mainContentRoot: FrameLayout
    private lateinit var parallaxBgLayer: View
    private lateinit var pageHome: LinearLayout
    private lateinit var pageCustomize: FrameLayout
    private lateinit var pageSettings: FrameLayout
    private lateinit var auroraNavView: AuroraNavView

    // Sidebar
    private lateinit var btnSidebar: TextView
    private lateinit var sidebarBackdrop: View
    private lateinit var sidebarPanel: LinearLayout
    private lateinit var tvSidebarVersion: TextView
    private var isSidebarOpen = false

    // Home Views
    private lateinit var homePullRefreshZone: FrameLayout
    private lateinit var tvRefreshIndicator: TextView
    private lateinit var tvHomeDateHeader: TextView
    private lateinit var rvHomeCards: RecyclerView
    private lateinit var tvHomeEmpty: TextView
    private lateinit var tvHomeNextTitle: TextView
    private lateinit var tvHomeNextCountdown: TextView
    private lateinit var fabReturnCurrent: TextView

    // Unsaved Changes Guard Overlay
    private lateinit var unsavedOverlay: FrameLayout
    private lateinit var btnUnsavedSave: MaterialButton
    private lateinit var btnUnsavedDiscard: MaterialButton
    private var pendingNavigationAction: (() -> Unit)? = null

    private lateinit var homeAdapter: HomeCardAdapter
    private lateinit var homeLayoutManager: LinearLayoutManager
    private lateinit var snapHelper: LinearSnapHelper
    private lateinit var customizeController: CustomizePageController
    private lateinit var settingsController: SettingsPageController

    private var currentMainTab = AuroraNavView.MainTab.HOME
    private var currentCustSub = AuroraNavView.CustomizeSubTab.CARD
    private var currentSetSub = AuroraNavView.SettingsSubTab.PIL_MARGINBAR
    private var hasInitializedHomePosition = false
    private var pullStartY = 0f

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        loadHomeData(keepScrollPosition = true)
        settingsController.refresh()
    }

    private val ringtonePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
            val label = uri.lastPathSegment?.substringAfterLast('/') ?: "Audio Lokal"
            val updated = MarginPrefs.getSettings(this).copy(
                ringtoneUri = uri.toString(),
                ringtoneLabel = label
            )
            MarginPrefs.saveSettings(this, updated)
            settingsController.refresh()
            Toast.makeText(this, "Nada dering dipilih: $label", Toast.LENGTH_SHORT).show()
        }
    }

    private val exportJsonLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(MarginPrefs.exportAllJson(this).toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(this, "Backup pengaturan berhasil diekspor!", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(this, "Gagal mengekspor JSON.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val importJsonLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val text = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                if (text != null && MarginPrefs.importAllJson(this, text)) {
                    loadHomeData(keepScrollPosition = true)
                    settingsController.refresh()
                    OverlayService.requestRefresh(this)
                    Toast.makeText(this, "Backup pengaturan berhasil diimpor!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Format file JSON tidak valid.", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                Toast.makeText(this, "Gagal mengimpor file JSON.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        NotificationHelper.ensureChannels(this)
        bindViews()
        setupSidebar()
        setupUnsavedGuard()
        setupHomePage()
        setupControllers()
        setupNavigation()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    unsavedOverlay.visibility == View.VISIBLE -> Unit
                    isSidebarOpen -> closeSidebar()
                    currentMainTab != AuroraNavView.MainTab.HOME -> {
                        requestNavigation(AuroraNavView.MainTab.HOME, currentCustSub, currentSetSub)
                    }
                    else -> finish()
                }
            }
        })

        loadHomeData(keepScrollPosition = false)

        // First-Time Onboarding: pengguna baru otomatis masuk ke Settings -> DATA
        val settings = MarginPrefs.getSettings(this)
        if (!settings.onboardingDone && settings.icalUrl.isBlank()) {
            commitNavigation(
                AuroraNavView.MainTab.SETTINGS,
                currentCustSub,
                AuroraNavView.SettingsSubTab.DATA,
                animate = false
            )
        } else {
            commitNavigation(
                AuroraNavView.MainTab.HOME,
                currentCustSub,
                currentSetSub,
                animate = false
            )
            if (Settings.canDrawOverlays(this)) {
                OverlayService.start(this)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updateHomeRefreshBadge()
        if (currentMainTab == AuroraNavView.MainTab.SETTINGS) {
            settingsController.refresh()
        }
    }

    private fun bindViews() {
        mainContentRoot = findViewById(R.id.mainContentRoot)
        parallaxBgLayer = findViewById(R.id.parallaxBgLayer)
        pageHome = findViewById(R.id.pageHome)
        pageCustomize = findViewById(R.id.pageCustomize)
        pageSettings = findViewById(R.id.pageSettings)
        auroraNavView = findViewById(R.id.auroraNavView)

        btnSidebar = findViewById(R.id.btnSidebar)
        sidebarBackdrop = findViewById(R.id.sidebarBackdrop)
        sidebarPanel = findViewById(R.id.sidebarPanel)
        tvSidebarVersion = findViewById(R.id.tvSidebarVersion)

        homePullRefreshZone = findViewById(R.id.homePullRefreshZone)
        tvRefreshIndicator = findViewById(R.id.tvRefreshIndicator)
        tvHomeDateHeader = findViewById(R.id.tvHomeDateHeader)
        rvHomeCards = findViewById(R.id.rvHomeCards)
        tvHomeEmpty = findViewById(R.id.tvHomeEmpty)
        tvHomeNextTitle = findViewById(R.id.tvHomeNextTitle)
        tvHomeNextCountdown = findViewById(R.id.tvHomeNextCountdown)
        fabReturnCurrent = findViewById(R.id.fabReturnCurrent)

        unsavedOverlay = findViewById(R.id.unsavedOverlay)
        btnUnsavedSave = findViewById(R.id.btnUnsavedSave)
        btnUnsavedDiscard = findViewById(R.id.btnUnsavedDiscard)

        tvSidebarVersion.text = "v${BuildConfig.VERSION_NAME}"
    }

    private fun setupSidebar() {
        // 1/3 lebar layar geser kiri -> kanan + blur halus di belakang
        sidebarPanel.post {
            val oneThird = (resources.displayMetrics.widthPixels / 3).coerceAtLeast((136 * resources.displayMetrics.density).toInt())
            sidebarPanel.layoutParams = sidebarPanel.layoutParams.apply { width = oneThird }
            sidebarPanel.translationX = -oneThird.toFloat()
        }

        btnSidebar.setOnClickListener {
            if (isSidebarOpen) closeSidebar() else openSidebar()
        }
        sidebarBackdrop.setOnClickListener { closeSidebar() }
    }

    private fun openSidebar() {
        isSidebarOpen = true
        val widthPx = (resources.displayMetrics.widthPixels / 3).coerceAtLeast((136 * resources.displayMetrics.density).toInt())
        sidebarPanel.layoutParams = sidebarPanel.layoutParams.apply { width = widthPx }
        sidebarPanel.translationX = -widthPx.toFloat()
        sidebarPanel.visibility = View.VISIBLE
        sidebarBackdrop.visibility = View.VISIBLE

        applyBackgroundBlur(true)
        sidebarBackdrop.animate().alpha(1f).setDuration(220L).start()
        sidebarPanel.animate().translationX(0f).setDuration(240L).start()
    }

    private fun closeSidebar() {
        isSidebarOpen = false
        val widthPx = sidebarPanel.width.toFloat().coerceAtLeast(300f)
        applyBackgroundBlur(false)
        sidebarBackdrop.animate().alpha(0f).setDuration(200L).withEndAction {
            sidebarBackdrop.visibility = View.GONE
        }.start()
        sidebarPanel.animate().translationX(-widthPx).setDuration(220L).withEndAction {
            sidebarPanel.visibility = View.GONE
        }.start()
    }

    private fun applyBackgroundBlur(enabled: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val effect = if (enabled) {
                RenderEffect.createBlurEffect(14f, 14f, Shader.TileMode.CLAMP)
            } else {
                null
            }
            mainContentRoot.setRenderEffect(effect)
            auroraNavView.setRenderEffect(effect)
        }
    }

    private fun setupUnsavedGuard() {
        btnUnsavedSave.setOnClickListener {
            customizeController.saveCurrentDraft()
            hideUnsavedModal()
            pendingNavigationAction?.invoke()
            pendingNavigationAction = null
        }
        btnUnsavedDiscard.setOnClickListener {
            customizeController.discardCurrentDraft()
            hideUnsavedModal()
            pendingNavigationAction?.invoke()
            pendingNavigationAction = null
        }
    }

    private fun showUnsavedModal(onProceed: () -> Unit) {
        pendingNavigationAction = onProceed
        applyBackgroundBlur(true)
        unsavedOverlay.visibility = View.VISIBLE
    }

    private fun hideUnsavedModal() {
        applyBackgroundBlur(false)
        unsavedOverlay.visibility = View.GONE
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupHomePage() {
        homeLayoutManager = LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false)
        rvHomeCards.layoutManager = homeLayoutManager
        snapHelper = LinearSnapHelper()
        snapHelper.attachToRecyclerView(rvHomeCards)

        homeAdapter = HomeCardAdapter { event ->
            Toast.makeText(
                this,
                "${event.title} (${NotificationHelper.formatTimeRange(event.startMillis, event.endMillis)})",
                Toast.LENGTH_SHORT
            ).show()
        }
        rvHomeCards.adapter = homeAdapter

        rvHomeCards.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                HomeCardAdapter.applyStackTransforms(recyclerView)
                updateDynamicHeaderAndFab()
            }

            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    updateDynamicHeaderAndFab()
                }
            }
        })

        // Area Gradasi LED Atas: Pull-to-Refresh tanpa mereset posisi scroll!
        homePullRefreshZone.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    pullStartY = event.y
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val deltaY = event.y - pullStartY
                    if (deltaY > 45f) {
                        performHomePullRefresh()
                    }
                    true
                }
                else -> true
            }
        }
        tvRefreshIndicator.setOnClickListener { performHomePullRefresh() }

        // FAB panah balik ke kartu saat ini
        fabReturnCurrent.setOnClickListener {
            val focusIdx = homeAdapter.getFocusIndex()
            if (focusIdx >= 0) {
                rvHomeCards.smoothScrollToPosition(focusIdx)
            }
        }
    }

    private fun performHomePullRefresh() {
        val s = MarginPrefs.getSettings(this)
        if (s.icalUrl.isNotBlank()) {
            Toast.makeText(this, "Menyegarkan jadwal 3 minggu…", Toast.LENGTH_SHORT).show()
            CalendarRepo.syncIcalAsync(this, s.icalUrl) { ok, count, _, err ->
                MarginPrefs.setHomeNeedsRefreshBadge(this, false)
                loadHomeData(keepScrollPosition = true)
                updateHomeRefreshBadge()
                if (ok) {
                    Toast.makeText(this, "Jadwal diperbarui ($count acara)", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Refresh lokal selesai ($err)", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            MarginPrefs.setHomeNeedsRefreshBadge(this, false)
            loadHomeData(keepScrollPosition = true)
            updateHomeRefreshBadge()
            Toast.makeText(this, "Tampilan kartu diperbarui!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadHomeData(keepScrollPosition: Boolean) {
        val currentCenterPos = findCenterCardPosition()
        val now = System.currentTimeMillis()
        val events = CalendarRepo.getThreeWeekEvents(this)

        homeAdapter.submitList(events, now)
        tvHomeEmpty.visibility = if (events.isEmpty()) View.VISIBLE else View.GONE

        val nextEv = CalendarRepo.getNextUpcomingEvent(this, now)
        if (nextEv != null) {
            tvHomeNextTitle.text = "Selanjutnya : ${nextEv.title}"
            tvHomeNextCountdown.text = "⏱ ${NotificationHelper.formatCountdownShort(nextEv.startMillis - now)}"
        } else {
            tvHomeNextTitle.text = "Selanjutnya : Tidak ada jadwal"
            tvHomeNextCountdown.text = "⏱ -"
        }

        if (events.isNotEmpty()) {
            val targetPos = when {
                keepScrollPosition && hasInitializedHomePosition && currentCenterPos in events.indices -> currentCenterPos
                else -> homeAdapter.getFocusIndex().coerceIn(0, events.lastIndex)
            }
            hasInitializedHomePosition = true
            rvHomeCards.post {
                homeLayoutManager.scrollToPositionWithOffset(targetPos, (rvHomeCards.height / 4))
                rvHomeCards.post {
                    HomeCardAdapter.applyStackTransforms(rvHomeCards)
                    updateDynamicHeaderAndFab()
                }
            }
        } else {
            tvHomeDateHeader.text = formatIndonesianDate(now)
            fabReturnCurrent.visibility = View.GONE
        }

        updateHomeRefreshBadge()
    }

    private fun updateHomeRefreshBadge() {
        val needsRefresh = MarginPrefs.isHomeNeedsRefreshBadge(this)
        tvRefreshIndicator.visibility = if (needsRefresh) View.VISIBLE else View.GONE
    }

    private fun findCenterCardPosition(): Int {
        val snapView = snapHelper.findSnapView(homeLayoutManager) ?: return homeLayoutManager.findFirstVisibleItemPosition()
        return homeLayoutManager.getPosition(snapView)
    }

    private fun updateDynamicHeaderAndFab() {
        val pos = findCenterCardPosition()
        val ev = homeAdapter.getItemAt(pos)
        if (ev != null) {
            tvHomeDateHeader.text = formatIndonesianDate(ev.startMillis)
        }

        val focusIdx = homeAdapter.getFocusIndex()
        if (focusIdx < 0 || pos < 0 || pos == focusIdx) {
            if (fabReturnCurrent.visibility == View.VISIBLE) {
                fabReturnCurrent.animate().alpha(0f).scaleX(0.7f).scaleY(0.7f).setDuration(180L).withEndAction {
                    fabReturnCurrent.visibility = View.GONE
                }.start()
            }
        } else {
            // Scroll ke bawah (pos > focusIdx) -> panah ke atas ↑; Scroll ke atas (pos < focusIdx) -> panah ke bawah ↓
            fabReturnCurrent.text = if (pos > focusIdx) "↑" else "↓"
            if (fabReturnCurrent.visibility != View.VISIBLE) {
                fabReturnCurrent.alpha = 0f
                fabReturnCurrent.scaleX = 0.7f
                fabReturnCurrent.scaleY = 0.7f
                fabReturnCurrent.visibility = View.VISIBLE
                fabReturnCurrent.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180L).start()
            }
        }
    }

    private fun setupControllers() {
        customizeController = CustomizePageController(
            context = this,
            container = pageCustomize,
            onSaved = {
                updateHomeRefreshBadge()
                AlarmScheduler.scheduleNextEventAlarm(this)
            },
            onRequestSubTabSwitchGuard = { proceed ->
                if (customizeController.hasUnsavedChanges) {
                    showUnsavedModal(proceed)
                } else {
                    proceed()
                }
            }
        )

        settingsController = SettingsPageController(
            activity = this,
            container = pageSettings,
            callbacks = object : SettingsPageController.SettingsCallbacks {
                override fun onRequestCalendarAndNotificationPermissions() {
                    val perms = mutableListOf(Manifest.permission.READ_CALENDAR)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        perms.add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    permissionLauncher.launch(perms.toTypedArray())
                }

                override fun onOpenOverlayPermission() {
                    openSettingsSafely(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                    )
                }

                override fun onOpenFullScreenIntentPermission() {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        openSettingsSafely(
                            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")),
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                            }
                        )
                    } else {
                        Toast.makeText(this@MainActivity, getString(R.string.toast_fsi_auto_enabled), Toast.LENGTH_SHORT).show()
                    }
                }

                @SuppressLint("BatteryLife")
                override fun onOpenBatteryOptimizationPermission() {
                    openSettingsSafely(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")),
                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    )
                }

                override fun onOpenUsageStatsPermission() {
                    openSettingsSafely(
                        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                        Intent(Settings.ACTION_SETTINGS)
                    )
                }

                override fun onOpenInstallUnknownAppsPermission() {
                    openSettingsSafely(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")),
                        Intent(Settings.ACTION_SECURITY_SETTINGS)
                    )
                }

                override fun onPickLocalRingtone() {
                    ringtonePickerLauncher.launch(arrayOf("audio/*"))
                }

                override fun onExportJsonBackup() {
                    exportJsonLauncher.launch("MarginTime-backup-v2.json")
                }

                override fun onImportJsonBackup() {
                    importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }

                override fun onDataChanged() {
                    loadHomeData(keepScrollPosition = true)
                }

                override fun onOnboardingCompleted() {
                    Toast.makeText(this@MainActivity, "Siap! Ketuk kartu HOME untuk melihat jadwal Anda.", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    private fun setupNavigation() {
        auroraNavView.onNavigateListener = { targetMain, targetCustSub, targetSetSub ->
            requestNavigation(targetMain, targetCustSub, targetSetSub)
        }
    }

    private fun requestNavigation(
        targetMain: AuroraNavView.MainTab,
        targetCustSub: AuroraNavView.CustomizeSubTab,
        targetSetSub: AuroraNavView.SettingsSubTab
    ) {
        val leavingCustomizeDirty = currentMainTab == AuroraNavView.MainTab.CUSTOMIZE &&
            customizeController.hasUnsavedChanges &&
            (targetMain != AuroraNavView.MainTab.CUSTOMIZE || targetCustSub != currentCustSub)

        if (leavingCustomizeDirty) {
            showUnsavedModal {
                commitNavigation(targetMain, targetCustSub, targetSetSub, animate = true)
            }
        } else {
            commitNavigation(targetMain, targetCustSub, targetSetSub, animate = true)
        }
    }

    private fun commitNavigation(
        targetMain: AuroraNavView.MainTab,
        targetCustSub: AuroraNavView.CustomizeSubTab,
        targetSetSub: AuroraNavView.SettingsSubTab,
        animate: Boolean
    ) {
        val prevOrder = tabOrder(currentMainTab)
        val nextOrder = tabOrder(targetMain)
        val direction = if (nextOrder >= prevOrder) 1f else -1f

        val oldView = pageViewFor(currentMainTab)
        val newView = pageViewFor(targetMain)

        currentMainTab = targetMain
        currentCustSub = targetCustSub
        currentSetSub = targetSetSub

        auroraNavView.setSelection(targetMain, targetCustSub, targetSetSub, animate = animate)

        when (targetMain) {
            AuroraNavView.MainTab.HOME -> updateHomeRefreshBadge()
            AuroraNavView.MainTab.CUSTOMIZE -> {
                customizeController.showSubTab(targetCustSub, CalendarRepo.getThreeWeekEvents(this))
            }
            AuroraNavView.MainTab.SETTINGS -> {
                settingsController.showSubTab(targetSetSub)
            }
        }

        // Ilusi background parallax geser halus
        val targetParallaxX = (nextOrder - 1) * -28f
        parallaxBgLayer.animate().translationX(targetParallaxX).setDuration(if (animate) 300L else 0L).start()

        if (oldView == newView || !animate) {
            pageHome.visibility = if (targetMain == AuroraNavView.MainTab.HOME) View.VISIBLE else View.GONE
            pageCustomize.visibility = if (targetMain == AuroraNavView.MainTab.CUSTOMIZE) View.VISIBLE else View.GONE
            pageSettings.visibility = if (targetMain == AuroraNavView.MainTab.SETTINGS) View.VISIBLE else View.GONE
            newView.translationX = 0f
            newView.alpha = 1f
            return
        }

        val w = mainContentRoot.width.toFloat().coerceAtLeast(resources.displayMetrics.widthPixels.toFloat())
        newView.visibility = View.VISIBLE
        newView.translationX = direction * w
        newView.alpha = 0.85f

        oldView.animate()
            .translationX(-direction * w * 0.45f)
            .alpha(0f)
            .setDuration(260L)
            .withEndAction {
                oldView.visibility = View.GONE
                oldView.translationX = 0f
                oldView.alpha = 1f
            }
            .start()

        newView.animate()
            .translationX(0f)
            .alpha(1f)
            .setDuration(280L)
            .start()
    }

    private fun tabOrder(tab: AuroraNavView.MainTab): Int = when (tab) {
        AuroraNavView.MainTab.CUSTOMIZE -> 0
        AuroraNavView.MainTab.HOME -> 1
        AuroraNavView.MainTab.SETTINGS -> 2
    }

    private fun pageViewFor(tab: AuroraNavView.MainTab): View = when (tab) {
        AuroraNavView.MainTab.CUSTOMIZE -> pageCustomize
        AuroraNavView.MainTab.HOME -> pageHome
        AuroraNavView.MainTab.SETTINGS -> pageSettings
    }

    private fun openSettingsSafely(primaryIntent: Intent, fallbackIntent: Intent) {
        try {
            startActivity(primaryIntent)
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(fallbackIntent)
            } catch (_: Exception) {
                Toast.makeText(this, "Pengaturan tidak tersedia di perangkat ini.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun formatIndonesianDate(millis: Long): String {
        val locale = Locale("id", "ID")
        val day = SimpleDateFormat("EEEE", locale).format(Date(millis))
            .replaceFirstChar { it.uppercase(locale) }
        val rest = SimpleDateFormat("dd MMMM yyyy", locale).format(Date(millis))
            .uppercase(locale)
        return "$day - $rest"
    }
}
