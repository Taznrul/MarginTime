package com.margintime.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.RectF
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
import android.widget.ScrollView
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
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var mainContentRoot: FrameLayout
    private lateinit var parallaxBgLayer: MidnightBackdropView
    private lateinit var pageHome: LinearLayout
    private lateinit var pageCustomize: FrameLayout
    private lateinit var pageSettings: FrameLayout
    private lateinit var auroraNavView: AuroraNavView
    private lateinit var spotlightOverlay: SpotlightOverlayView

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
    private lateinit var unsavedDialogCard: LinearLayout
    private lateinit var btnUnsavedSave: MaterialButton
    private lateinit var btnUnsavedDiscard: MaterialButton
    private var pendingNavigationAction: (() -> Unit)? = null

    private lateinit var homeAdapter: HomeCardAdapter
    private lateinit var homeLayoutManager: LinearLayoutManager
    private lateinit var snapHelper: LinearSnapHelper
    private lateinit var customizeController: CustomizePageController
    private lateinit var settingsController: SettingsPageController

    private val bgExecutor = Executors.newSingleThreadExecutor()
    private var cachedEvents: List<CalendarEvent> = emptyList()

    private var currentMainTab = AuroraNavView.MainTab.HOME
    private var currentCustSub = AuroraNavView.CustomizeSubTab.CARD
    private var currentSetSub = AuroraNavView.SettingsSubTab.PIL_MARGINBAR
    private var hasInitializedHomePosition = false
    private var pullStartY = 0f
    private var isPullDragging = false

    // Interactive Spotlight Walkthrough state (0 = inactive, 1..4 = active steps)
    private var spotlightStep: Int = 0
    private var spotIcalInput: View? = null
    private var spotSaveBtn: View? = null
    private var spotPermGroup: View? = null
    private var spotDataScroll: ScrollView? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        loadHomeDataAsync(keepScrollPosition = true)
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
                Toast.makeText(this, "Backup pengaturan berhasil diekspor.", Toast.LENGTH_SHORT).show()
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
                    customizeController.markEventsDirty()
                    loadHomeDataAsync(keepScrollPosition = true)
                    settingsController.refresh()
                    OverlayService.requestRefresh(this)
                    Toast.makeText(this, "Backup pengaturan berhasil diimpor.", Toast.LENGTH_SHORT).show()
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
        setupSpotlightWalkthrough()
        setupHomePage()
        setupControllers()
        setupNavigation()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    unsavedOverlay.visibility == View.VISIBLE -> Unit
                    spotlightStep > 0 -> finishOnboardingWalkthrough(skipped = true)
                    isSidebarOpen -> closeSidebar()
                    currentMainTab != AuroraNavView.MainTab.HOME -> {
                        requestNavigation(AuroraNavView.MainTab.HOME, currentCustSub, currentSetSub)
                    }
                    else -> finish()
                }
            }
        })

        loadHomeDataAsync(keepScrollPosition = false)

        val settings = MarginPrefs.getSettings(this)
        if (!settings.onboardingDone && settings.icalUrl.isBlank()) {
            spotlightStep = 1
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

    override fun onDestroy() {
        bgExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun bindViews() {
        mainContentRoot = findViewById(R.id.mainContentRoot)
        parallaxBgLayer = findViewById(R.id.parallaxBgLayer)
        pageHome = findViewById(R.id.pageHome)
        pageCustomize = findViewById(R.id.pageCustomize)
        pageSettings = findViewById(R.id.pageSettings)
        auroraNavView = findViewById(R.id.auroraNavView)
        spotlightOverlay = findViewById(R.id.spotlightOverlay)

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
        unsavedDialogCard = findViewById(R.id.unsavedDialogCard)
        btnUnsavedSave = findViewById(R.id.btnUnsavedSave)
        btnUnsavedDiscard = findViewById(R.id.btnUnsavedDiscard)

        tvSidebarVersion.text = "v${BuildConfig.VERSION_NAME}"

        MotionUtils.attachPressSpring(btnSidebar)
        MotionUtils.attachPressSpring(tvRefreshIndicator)
        MotionUtils.attachPressSpring(fabReturnCurrent)
        MotionUtils.attachPressSpring(btnUnsavedSave)
        MotionUtils.attachPressSpring(btnUnsavedDiscard)
    }

    private fun setupSidebar() {
        sidebarPanel.post {
            val oneThird = (resources.displayMetrics.widthPixels / 3)
                .coerceAtLeast((140 * resources.displayMetrics.density).toInt())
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
        val widthPx = (resources.displayMetrics.widthPixels / 3)
            .coerceAtLeast((140 * resources.displayMetrics.density).toInt())
        sidebarPanel.layoutParams = sidebarPanel.layoutParams.apply { width = widthPx }
        sidebarPanel.visibility = View.VISIBLE
        sidebarBackdrop.visibility = View.VISIBLE

        applyBackgroundBlur(true)
        if (MotionUtils.isReducedMotion(this)) {
            sidebarBackdrop.alpha = 1f
            sidebarPanel.translationX = 0f
            return
        }
        sidebarPanel.translationX = -widthPx.toFloat()
        sidebarBackdrop.animate().alpha(1f).setDuration(220L).setInterpolator(MotionUtils.EASE_OUT).start()
        sidebarPanel.animate().translationX(0f).setDuration(250L).setInterpolator(MotionUtils.EASE_OUT).withLayer().start()
    }

    private fun closeSidebar() {
        isSidebarOpen = false
        val widthPx = sidebarPanel.width.toFloat().coerceAtLeast(300f)
        applyBackgroundBlur(false)
        if (MotionUtils.isReducedMotion(this)) {
            sidebarBackdrop.alpha = 0f
            sidebarBackdrop.visibility = View.GONE
            sidebarPanel.visibility = View.GONE
            return
        }
        sidebarBackdrop.animate().alpha(0f).setDuration(170L).setInterpolator(MotionUtils.EASE_IN).withEndAction {
            sidebarBackdrop.visibility = View.GONE
        }.start()
        sidebarPanel.animate().translationX(-widthPx).setDuration(180L).setInterpolator(MotionUtils.EASE_IN).withLayer().withEndAction {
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
        if (!MotionUtils.isReducedMotion(this)) {
            unsavedDialogCard.alpha = 0f
            unsavedDialogCard.scaleX = 0.94f
            unsavedDialogCard.scaleY = 0.94f
            unsavedDialogCard.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(220L)
                .setInterpolator(MotionUtils.EASE_OUT)
                .start()
        }
    }

    private fun hideUnsavedModal() {
        applyBackgroundBlur(false)
        unsavedOverlay.visibility = View.GONE
    }

    // =========================================================================
    // INTERACTIVE SPOTLIGHT WALKTHROUGH (First-Time Onboarding)
    // =========================================================================
    private fun setupSpotlightWalkthrough() {
        spotlightOverlay.onSkipClicked = { finishOnboardingWalkthrough(skipped = true) }
        spotlightOverlay.onNextClicked = { advanceSpotlightStep() }
    }

    private fun advanceSpotlightStep() {
        if (spotlightStep in 1..3) {
            spotlightStep += 1
            renderCurrentSpotlightStep()
        } else {
            finishOnboardingWalkthrough(skipped = false)
        }
    }

    private fun renderCurrentSpotlightStep() {
        if (spotlightStep <= 0 || currentMainTab != AuroraNavView.MainTab.SETTINGS || currentSetSub != AuroraNavView.SettingsSubTab.DATA) {
            spotlightOverlay.dismiss()
            return
        }

        when (spotlightStep) {
            1 -> {
                val target = spotIcalInput ?: return
                spotDataScroll?.smoothScrollTo(0, 0)
                target.postDelayed({
                    if (spotlightStep != 1) return@postDelayed
                    spotlightOverlay.showStep(
                        screenRect = getScreenRectOf(target),
                        stepNumber = 1,
                        totalSteps = 4,
                        instruction = "Tempel link Google Calendar iCal (.ics) Anda langsung pada kolom yang disorot.",
                        allowManualNext = true
                    )
                }, 120L)
            }
            2 -> {
                val target = spotSaveBtn ?: return
                target.postDelayed({
                    if (spotlightStep != 2) return@postDelayed
                    spotlightOverlay.showStep(
                        screenRect = getScreenRectOf(target),
                        stepNumber = 2,
                        totalSteps = 4,
                        instruction = "Tekan tombol Save untuk memuat jadwal 3 minggu Anda.",
                        allowManualNext = true
                    )
                }, 80L)
            }
            3 -> {
                val target = spotPermGroup ?: return
                spotDataScroll?.smoothScrollTo(0, (target.top - (24 * resources.displayMetrics.density).toInt()).coerceAtLeast(0))
                target.postDelayed({
                    if (spotlightStep != 3) return@postDelayed
                    spotlightOverlay.showStep(
                        screenRect = getScreenRectOf(target),
                        stepNumber = 3,
                        totalSteps = 4,
                        instruction = "Ketuk izin penting di daftar ini agar Pil, MarginBar & Alarm aktif penuh.",
                        allowManualNext = true
                    )
                }, 220L)
            }
            4 -> {
                auroraNavView.postDelayed({
                    if (spotlightStep != 4) return@postDelayed
                    val homeRect = auroraNavView.getHomeCardScreenRect()
                    if (!homeRect.isEmpty) {
                        spotlightOverlay.showStep(
                            screenRect = homeRect,
                            stepNumber = 4,
                            totalSteps = 4,
                            instruction = "Ketuk kartu HOME di bawah untuk melihat tumpukan jadwal Anda.",
                            allowManualNext = false
                        )
                    } else {
                        finishOnboardingWalkthrough(skipped = false)
                    }
                }, 120L)
            }
        }
    }

    private fun finishOnboardingWalkthrough(skipped: Boolean) {
        spotlightStep = 0
        spotlightOverlay.dismiss()
        val s = MarginPrefs.getSettings(this)
        if (!s.onboardingDone) {
            MarginPrefs.saveSettings(this, s.copy(onboardingDone = true))
        }
        if (!skipped) {
            Toast.makeText(this, "Onboarding selesai. Selamat menggunakan MarginTime.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun getScreenRectOf(view: View): RectF {
        val loc = IntArray(2)
        view.getLocationInWindow(loc)
        return RectF(
            loc[0].toFloat(),
            loc[1].toFloat(),
            (loc[0] + view.width).toFloat(),
            (loc[1] + view.height).toFloat()
        )
    }

    // =========================================================================
    // HOME PAGE (Progressive Overlapping Stack + Interactive Pull-to-Refresh + Exact Center FAB)
    // =========================================================================
    @SuppressLint("ClickableViewAccessibility")
    private fun setupHomePage() {
        homeLayoutManager = LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false)
        rvHomeCards.layoutManager = homeLayoutManager

        val overlapPx = (44 * resources.displayMetrics.density).toInt()
        rvHomeCards.addItemDecoration(HomeCardAdapter.OverlapItemDecoration(overlapPx))

        snapHelper = LinearSnapHelper()
        snapHelper.attachToRecyclerView(rvHomeCards)

        homeAdapter = HomeCardAdapter { event ->
            Toast.makeText(
                this,
                "${event.title} (${NotificationHelper.formatCompactTimeRange(event.startMillis, event.endMillis)})",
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
                    HomeCardAdapter.applyStackTransforms(recyclerView)
                    updateDynamicHeaderAndFab()
                }
            }
        })

        // Pull-to-Refresh Interaktif v2.2: logo ↻ ikut tertarik turun & berputar mengikuti jari!
        val density = resources.displayMetrics.density
        val triggerThresholdPx = 56f * density
        val maxPullVisualPx = 42f * density

        homePullRefreshZone.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    pullStartY = event.y
                    isPullDragging = true
                    tvRefreshIndicator.animate().cancel()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!isPullDragging) return@setOnTouchListener false
                    val deltaY = (event.y - pullStartY).coerceAtLeast(0f)
                    if (deltaY > 6f * density) {
                        val progress = (deltaY / triggerThresholdPx).coerceIn(0f, 1.35f)
                        val clamped = progress.coerceIn(0f, 1f)
                        tvRefreshIndicator.visibility = View.VISIBLE
                        tvRefreshIndicator.alpha = (0.35f + 0.65f * clamped).coerceIn(0f, 1f)
                        tvRefreshIndicator.translationY = clamped * maxPullVisualPx
                        tvRefreshIndicator.scaleX = 0.88f + 0.14f * clamped
                        tvRefreshIndicator.scaleY = 0.88f + 0.14f * clamped
                        tvRefreshIndicator.text = if (deltaY >= triggerThresholdPx) {
                            "↻ Lepas untuk refresh"
                        } else {
                            "↻ Tarik untuk refresh"
                        }
                        // Rotate subtly proportional to drag tension (gives clear tactile feedback)
                        tvRefreshIndicator.rotation = (progress * 18f).coerceAtMost(22f)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val deltaY = (event.y - pullStartY).coerceAtLeast(0f)
                    isPullDragging = false
                    val triggered = (event.action == MotionEvent.ACTION_UP) && (deltaY >= triggerThresholdPx)
                    if (triggered) {
                        tvRefreshIndicator.animate()
                            .translationY(0f)
                            .rotation(0f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(200L)
                            .setInterpolator(MotionUtils.EASE_OUT)
                            .start()
                        performHomePullRefresh()
                    } else {
                        val keepVisible = MarginPrefs.isHomeNeedsRefreshBadge(this)
                        tvRefreshIndicator.text = "↻ Tarik untuk refresh"
                        tvRefreshIndicator.animate()
                            .translationY(0f)
                            .rotation(0f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .alpha(if (keepVisible) 1f else 0f)
                            .setDuration(190L)
                            .setInterpolator(MotionUtils.EASE_OUT)
                            .withEndAction {
                                if (!keepVisible) {
                                    tvRefreshIndicator.visibility = View.GONE
                                    tvRefreshIndicator.alpha = 1f
                                }
                            }
                            .start()
                    }
                    true
                }
                else -> true
            }
        }
        tvRefreshIndicator.setOnClickListener { performHomePullRefresh() }

        // FIX BUG v2.2: Center-aligned smooth scroller agar ↑ maupun ↓ mendarat 100% di tengah kartu saat ini!
        fabReturnCurrent.setOnClickListener {
            val focusIdx = homeAdapter.getFocusIndex()
            if (focusIdx in 0 until homeAdapter.itemCount) {
                HomeCardAdapter.smoothScrollToCenter(rvHomeCards, focusIdx)
            }
        }
    }

    private fun performHomePullRefresh() {
        val s = MarginPrefs.getSettings(this)
        if (s.icalUrl.isNotBlank()) {
            Toast.makeText(this, "Menyegarkan jadwal 3 minggu…", Toast.LENGTH_SHORT).show()
            CalendarRepo.syncIcalAsync(this, s.icalUrl) { ok, count, _, err ->
                MarginPrefs.setHomeNeedsRefreshBadge(this, false)
                customizeController.markEventsDirty()
                loadHomeDataAsync(keepScrollPosition = true)
                updateHomeRefreshBadge()
                if (ok) {
                    Toast.makeText(this, "Jadwal diperbarui ($count acara)", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Refresh lokal selesai ($err)", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            MarginPrefs.setHomeNeedsRefreshBadge(this, false)
            customizeController.markEventsDirty()
            loadHomeDataAsync(keepScrollPosition = true)
            updateHomeRefreshBadge()
            Toast.makeText(this, "Tampilan kartu diperbarui", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadHomeDataAsync(keepScrollPosition: Boolean) {
        val currentCenterPos = findCenterCardPosition()
        bgExecutor.execute {
            val now = System.currentTimeMillis()
            val events = CalendarRepo.getThreeWeekEvents(this)
            val nextEv = CalendarRepo.getNextUpcomingEvent(this, now)

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                cachedEvents = events
                homeAdapter.submitList(events, now)
                tvHomeEmpty.visibility = if (events.isEmpty()) View.VISIBLE else View.GONE

                if (nextEv != null) {
                    tvHomeNextTitle.text = "Selanjutnya : ${nextEv.title}"
                    tvHomeNextCountdown.text = NotificationHelper.formatCountdownShort(nextEv.startMillis - now)
                } else {
                    tvHomeNextTitle.text = "Selanjutnya : Tidak ada jadwal"
                    tvHomeNextCountdown.text = "-"
                }

                if (events.isNotEmpty()) {
                    val targetPos = when {
                        keepScrollPosition && hasInitializedHomePosition && currentCenterPos in events.indices -> currentCenterPos
                        else -> homeAdapter.getFocusIndex().coerceIn(0, events.lastIndex)
                    }
                    hasInitializedHomePosition = true
                    rvHomeCards.post {
                        val centerOffset = ((rvHomeCards.height - (188 * resources.displayMetrics.density).toInt()) / 2)
                            .coerceAtLeast(0)
                        homeLayoutManager.scrollToPositionWithOffset(targetPos, centerOffset)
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
        }
    }

    private fun updateHomeRefreshBadge() {
        val needsRefresh = MarginPrefs.isHomeNeedsRefreshBadge(this)
        tvRefreshIndicator.text = "↻ Tarik untuk refresh"
        tvRefreshIndicator.translationY = 0f
        tvRefreshIndicator.rotation = 0f
        tvRefreshIndicator.alpha = 1f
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
                fabReturnCurrent.animate()
                    .alpha(0f)
                    .scaleX(0.85f)
                    .scaleY(0.85f)
                    .setDuration(160L)
                    .setInterpolator(MotionUtils.EASE_IN)
                    .withEndAction { fabReturnCurrent.visibility = View.GONE }
                    .start()
            }
        } else {
            fabReturnCurrent.text = if (pos > focusIdx) "↑" else "↓"
            if (fabReturnCurrent.visibility != View.VISIBLE) {
                fabReturnCurrent.alpha = 0f
                fabReturnCurrent.scaleX = 0.85f
                fabReturnCurrent.scaleY = 0.85f
                fabReturnCurrent.visibility = View.VISIBLE
                fabReturnCurrent.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(200L)
                    .setInterpolator(MotionUtils.EASE_OUT)
                    .start()
            }
        }
    }

    // =========================================================================
    // CONTROLLERS & 60 FPS HARDWARE-LAYER NAVIGATION
    // =========================================================================
    private fun setupControllers() {
        customizeController = CustomizePageController(
            context = this,
            container = pageCustomize,
            onSaved = {
                updateHomeRefreshBadge()
                loadHomeDataAsync(keepScrollPosition = true)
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
                    exportJsonLauncher.launch("MarginTime-backup-v2.2.json")
                }

                override fun onImportJsonBackup() {
                    importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }

                override fun onDataChanged() {
                    customizeController.markEventsDirty()
                    loadHomeDataAsync(keepScrollPosition = true)
                }

                override fun onIcalInputInteracted() = Unit

                override fun onIcalSavedSuccess() {
                    customizeController.markEventsDirty()
                    if (spotlightStep == 1 || spotlightStep == 2) {
                        spotlightStep = 3
                        renderCurrentSpotlightStep()
                    }
                }

                override fun onRequestReplayOnboarding() {
                    spotlightStep = 1
                    renderCurrentSpotlightStep()
                }

                override fun onDataViewsReady(
                    icalInput: View,
                    saveButton: View,
                    permissionsGroup: View,
                    scrollView: ScrollView
                ) {
                    spotIcalInput = icalInput
                    spotSaveBtn = saveButton
                    spotPermGroup = permissionsGroup
                    spotDataScroll = scrollView
                    if (spotlightStep in 1..4) {
                        renderCurrentSpotlightStep()
                    }
                }
            }
        )
    }

    private fun setupNavigation() {
        auroraNavView.onNavigateListener = { targetMain, targetCustSub, targetSetSub ->
            if (spotlightStep == 4 && targetMain == AuroraNavView.MainTab.HOME) {
                finishOnboardingWalkthrough(skipped = false)
            }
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

        if (targetMain != AuroraNavView.MainTab.SETTINGS || targetSetSub != AuroraNavView.SettingsSubTab.DATA) {
            if (spotlightStep > 0) spotlightOverlay.dismiss()
        }

        auroraNavView.setSelection(targetMain, targetCustSub, targetSetSub, animate = animate)

        val targetParallaxX = (nextOrder - 1) * -32f * resources.displayMetrics.density
        parallaxBgLayer.setParallaxOffset(targetParallaxX)
        parallaxBgLayer.setAmbientAccent(
            when (targetMain) {
                AuroraNavView.MainTab.HOME -> Color.parseColor("#111A30")
                AuroraNavView.MainTab.CUSTOMIZE -> Color.parseColor("#102247")
                AuroraNavView.MainTab.SETTINGS -> Color.parseColor("#0B1F26")
            }
        )

        // PAKET 6 (60 FPS): Bind/show cached views instantaneously (ZERO heavy synchronous rebuild!)
        when (targetMain) {
            AuroraNavView.MainTab.HOME -> {
                updateHomeRefreshBadge()
                rvHomeCards.post { HomeCardAdapter.applyStackTransforms(rvHomeCards) }
            }
            AuroraNavView.MainTab.CUSTOMIZE -> {
                // Uses cached view hierarchy + cachedEvents directly so main thread is 100% free during slide!
                customizeController.showSubTab(targetCustSub, cachedEvents)
            }
            AuroraNavView.MainTab.SETTINGS -> {
                settingsController.showSubTab(targetSetSub)
            }
        }

        if (oldView == newView || !animate || MotionUtils.isReducedMotion(this)) {
            pageHome.visibility = if (targetMain == AuroraNavView.MainTab.HOME) View.VISIBLE else View.GONE
            pageCustomize.visibility = if (targetMain == AuroraNavView.MainTab.CUSTOMIZE) View.VISIBLE else View.GONE
            pageSettings.visibility = if (targetMain == AuroraNavView.MainTab.SETTINGS) View.VISIBLE else View.GONE
            newView.translationX = 0f
            newView.alpha = 1f
            return
        }

        val w = mainContentRoot.width.toFloat().coerceAtLeast(resources.displayMetrics.widthPixels.toFloat())
        oldView.animate().cancel()
        newView.animate().cancel()

        newView.visibility = View.VISIBLE
        newView.translationX = direction * w
        newView.alpha = 0.88f

        // Temporary GPU hardware layer (withLayer) during slide -> locked 60 FPS even with blur/glow/Glass 3D!
        oldView.animate()
            .translationX(-direction * w * 0.42f)
            .alpha(0f)
            .setDuration(190L)
            .setInterpolator(MotionUtils.EASE_IN)
            .withLayer()
            .withEndAction {
                oldView.visibility = View.GONE
                oldView.translationX = 0f
                oldView.alpha = 1f
            }
            .start()

        newView.animate()
            .translationX(0f)
            .alpha(1f)
            .setDuration(260L)
            .setInterpolator(MotionUtils.EASE_OUT)
            .withLayer()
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
