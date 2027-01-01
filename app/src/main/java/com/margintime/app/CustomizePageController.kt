package com.margintime.app

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.SwitchCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * CustomizePageController v2.2 — 60 FPS Zero-Rebuild Architecture:
 * - Setiap sub-halaman (CARD, PIL & MarginBar, ALARM) dibangun SEKALI lalu di-cache di memori
 *   (tidak pernah removeAllViews/rebuild saat pindah tab -> transisi Home <-> Customize 60 FPS!).
 * - CARD: Center-Locked 5-Row RecyclerView Wheel Picker (panah ▷ terkunci di Baris 3, padding 2 baris
 *   atas & bawah, scroll-to-select tanpa loncat balik), toggle Tampilkan Jam Jadwal (default ON),
 *   jarak Save konsisten, dan batas scroll mutlak + top fade out/in di bawah tombol Save.
 * - PIL & MarginBar: Tab Pill Glide, tombol Save di luar & tepat di bawah bezel preview (tidak menindih
 *   MarginBar), label Preview MarginBar terang, D-Pad 3x3 stik PS, batas scroll + fade out/in.
 * - ALARM: Preview HP vertikal 9:16 dengan Alarm Schedule Card (warna otomatis dari Customize CARD),
 *   toggle "Judul hanya di dalam kartu" (default ON), Hold Mulai 2 detik + gradasi hijau, Tunda merah
 *   kontras, batas scroll + fade out/in di bawah Save.
 */
class CustomizePageController(
    private val context: Context,
    private val container: FrameLayout,
    private val onSaved: () -> Unit,
    private val onRequestSubTabSwitchGuard: (proceed: () -> Unit) -> Unit
) {

    var hasUnsavedChanges: Boolean = false
        private set

    private var currentSubTab = AuroraNavView.CustomizeSubTab.CARD
    private var currentPilOrBar = 0 // 0 = PIL, 1 = MarginBar

    private var scheduleList: List<CalendarEvent> = emptyList()
    private var selectedEventIdx: Int = 0
    private var eventsDirtyFlag: Boolean = true

    private var draftCard = CardStyleConfig()
    private var draftPill = PillStyleConfig()
    private var draftBar = MarginBarStyleConfig()
    private var draftAlarm = AlarmCustomizeConfig()

    // Cached sub-tab roots (built once, reused forever for 60 FPS transitions!)
    private var cachedCardRoot: View? = null
    private var cachedPilBarRoot: View? = null
    private var cachedAlarmRoot: View? = null

    // Live refresh lambdas for cached views (in-place updates without view teardown)
    private var refreshCardPageBoundData: (() -> Unit)? = null
    private var refreshPilBarPageBoundData: (() -> Unit)? = null
    private var refreshAlarmPageBoundData: (() -> Unit)? = null

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    // 60-30-10 Midnight Royal Blue tokens
    private val colSurface = Color.parseColor("#0D1526")
    private val colElevated = Color.parseColor("#13203A")
    private val colSteel = Color.parseColor("#1C3461")
    private val colRoyal = Color.parseColor("#2B59C3")
    private val colBlueAccent = Color.parseColor("#4F8CFF")
    private val colGold = Color.parseColor("#F5B841")
    private val colOnGold = Color.parseColor("#0B111E")
    private val colTextPrimary = Color.parseColor("#EFF4FF")
    private val colTextSecondary = Color.parseColor("#8A9EC0")
    private val colTextMuted = Color.parseColor("#5C7196")
    private val colHairline = Color.argb(18, 239, 244, 255)

    private val swatchColors = intArrayOf(
        Color.parseColor("#2B59C3"),
        Color.parseColor("#22C55E"),
        Color.parseColor("#7C3AED"),
        Color.parseColor("#EF4444"),
        Color.parseColor("#F5B841"),
        Color.parseColor("#06B6D4"),
        Color.parseColor("#EC4899"),
        Color.parseColor("#1C3461")
    )

    fun markEventsDirty() {
        eventsDirtyFlag = true
    }

    fun showSubTab(subTab: AuroraNavView.CustomizeSubTab, events: List<CalendarEvent>) {
        currentSubTab = subTab
        val incoming = events.ifEmpty { defaultPreviewEvents() }
        if (eventsDirtyFlag || scheduleList.isEmpty() || scheduleList.size != incoming.size) {
            scheduleList = incoming
            if (selectedEventIdx !in scheduleList.indices) {
                selectedEventIdx = findBestInitialIndex(scheduleList)
            }
            eventsDirtyFlag = false
        }
        reloadDraftsFromPrefs()
        ensureSubTabMounted(subTab)

        cachedCardRoot?.visibility = if (subTab == AuroraNavView.CustomizeSubTab.CARD) View.VISIBLE else View.GONE
        cachedPilBarRoot?.visibility = if (subTab == AuroraNavView.CustomizeSubTab.PIL_MARGINBAR) View.VISIBLE else View.GONE
        cachedAlarmRoot?.visibility = if (subTab == AuroraNavView.CustomizeSubTab.ALARM) View.VISIBLE else View.GONE

        // Lightweight in-place bind (post after transition frame starts if heavy)
        when (subTab) {
            AuroraNavView.CustomizeSubTab.CARD -> refreshCardPageBoundData?.invoke()
            AuroraNavView.CustomizeSubTab.PIL_MARGINBAR -> refreshPilBarPageBoundData?.invoke()
            AuroraNavView.CustomizeSubTab.ALARM -> refreshAlarmPageBoundData?.invoke()
        }
    }

    private fun ensureSubTabMounted(subTab: AuroraNavView.CustomizeSubTab) {
        when (subTab) {
            AuroraNavView.CustomizeSubTab.CARD -> {
                if (cachedCardRoot == null) {
                    val v = buildCardPage()
                    cachedCardRoot = v
                    container.addView(v)
                }
            }
            AuroraNavView.CustomizeSubTab.PIL_MARGINBAR -> {
                if (cachedPilBarRoot == null) {
                    val v = buildPilMarginBarPage()
                    cachedPilBarRoot = v
                    container.addView(v)
                }
            }
            AuroraNavView.CustomizeSubTab.ALARM -> {
                if (cachedAlarmRoot == null) {
                    val v = buildAlarmPage()
                    cachedAlarmRoot = v
                    container.addView(v)
                }
            }
        }
    }

    fun reloadDraftsFromPrefs() {
        val selectedEv = scheduleList.getOrNull(selectedEventIdx) ?: defaultPreviewEvents().first()
        draftCard = MarginPrefs.getCardStyleForEvent(context, selectedEv)
        draftPill = MarginPrefs.getPillStyle(context)
        draftBar = MarginPrefs.getMarginBarStyle(context)
        draftAlarm = MarginPrefs.getAlarmCustom(context)
        hasUnsavedChanges = false
    }

    fun saveCurrentDraft() {
        when (currentSubTab) {
            AuroraNavView.CustomizeSubTab.CARD -> {
                val ev = scheduleList.getOrNull(selectedEventIdx) ?: return
                MarginPrefs.saveCardStyleForEvent(context, ev, draftCard, applyToSimilarTitles = false)
            }
            AuroraNavView.CustomizeSubTab.PIL_MARGINBAR -> {
                if (currentPilOrBar == 0) {
                    MarginPrefs.savePillStyle(context, draftPill)
                } else {
                    MarginPrefs.saveMarginBarStyle(context, draftBar)
                }
                OverlayService.requestRefresh(context)
            }
            AuroraNavView.CustomizeSubTab.ALARM -> {
                MarginPrefs.saveAlarmCustom(context, draftAlarm)
            }
        }
        hasUnsavedChanges = false
        eventsDirtyFlag = true
        onSaved()
        Toast.makeText(context, "Perubahan disimpan. Logo ↻ muncul di Home.", Toast.LENGTH_SHORT).show()
    }

    fun discardCurrentDraft() {
        reloadDraftsFromPrefs()
        when (currentSubTab) {
            AuroraNavView.CustomizeSubTab.CARD -> refreshCardPageBoundData?.invoke()
            AuroraNavView.CustomizeSubTab.PIL_MARGINBAR -> refreshPilBarPageBoundData?.invoke()
            AuroraNavView.CustomizeSubTab.ALARM -> refreshAlarmPageBoundData?.invoke()
        }
    }

    // =========================================================================
    // 1. SUB-MENU: CARD (5-Row Center-Locked Wheel Picker + Fade Scroll + 60 FPS Reuse)
    // =========================================================================
    private fun buildCardPage(): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Top Sticky Container (strictly separated from scrollable options below!)
        val stickyTop = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        // Header Aurora Royal Blue + Dynamic Date
        val header = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58))
            setBackgroundResource(R.drawable.bg_aurora_blue_top)
        }
        val tvDate = TextView(context).apply {
            fontFeatureSettings = "tnum"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(null, Typeface.BOLD)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
            ).apply { bottomMargin = dp(6) }
        }
        header.addView(tvDate)
        stickyTop.addView(header)

        // CENTER-LOCKED 5-ROW WHEEL PICKER (RecyclerView ringan + panah ▷ terkunci di Baris 3!)
        val rowHeightPx = dp(30)
        val wheelHeightPx = rowHeightPx * 5 // 150dp = tepat 5 baris!
        val edgePadPx = rowHeightPx * 2     // 60dp = padding 2 baris atas & bawah agar item 1 & akhir pas di Baris 3!

        val wheelFrame = FrameLayout(context).apply {
            background = surfaceGroupBg()
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wheelHeightPx).apply {
                setMargins(dp(16), dp(4), dp(16), dp(8))
            }
            clipToOutline = true
        }

        // Locked Center Row #3 Highlight Bar + Fixed ▷ Arrow
        val centerLockBand = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, dp(10), 0)
            background = GradientDrawable().apply {
                setColor(colElevated)
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), colBlueAccent)
            }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                rowHeightPx,
                Gravity.CENTER_VERTICAL
            ).apply {
                marginStart = dp(6)
                marginEnd = dp(6)
            }
        }
        centerLockBand.addView(TextView(context).apply {
            text = "▷"
            setTextColor(colGold)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(null, Typeface.BOLD)
        })
        wheelFrame.addView(centerLockBand)

        val wheelRv = RecyclerView(context).apply {
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setPadding(0, edgePadPx, 0, edgePadPx)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val wheelLm = LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false)
        wheelRv.layoutManager = wheelLm
        val wheelSnap = LinearSnapHelper()
        wheelSnap.attachToRecyclerView(wheelRv)

        var suppressControlCallbacks = false
        var syncControlsFromDraft: (() -> Unit)? = null
        var updateCardPreviewOnly: (() -> Unit)? = null

        val wheelAdapter = WheelScheduleAdapter(rowHeightPx) { clickedIdx ->
            if (clickedIdx != selectedEventIdx) {
                HomeCardAdapter.smoothScrollToCenter(wheelRv, clickedIdx)
            }
        }
        wheelRv.adapter = wheelAdapter

        fun updateWheelVisualOpacity() {
            val midY = wheelRv.height / 2f
            if (midY <= 0f) return
            for (i in 0 until wheelRv.childCount) {
                val child = wheelRv.getChildAt(i)
                val cMid = (child.top + child.bottom) / 2f
                val distRows = kotlin.math.abs(cMid - midY) / rowHeightPx.toFloat()
                val tv = child as? TextView ?: continue
                val isCenter = distRows < 0.45f
                tv.setTextColor(if (isCenter) colTextPrimary else colTextSecondary)
                tv.setTypeface(null, if (isCenter) Typeface.BOLD else Typeface.NORMAL)
                tv.alpha = (1f - distRows * 0.24f).coerceIn(0.36f, 1f)
            }
        }

        wheelRv.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                updateWheelVisualOpacity()
            }

            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    val snapView = wheelSnap.findSnapView(wheelLm) ?: return
                    val snappedPos = wheelLm.getPosition(snapView)
                    if (snappedPos in scheduleList.indices && snappedPos != selectedEventIdx) {
                        if (hasUnsavedChanges) {
                            onRequestSubTabSwitchGuard {
                                selectedEventIdx = snappedPos
                                draftCard = MarginPrefs.getCardStyleForEvent(context, scheduleList[snappedPos])
                                hasUnsavedChanges = false
                                syncControlsFromDraft?.invoke()
                                updateCardPreviewOnly?.invoke()
                                updateWheelVisualOpacity()
                            }
                        } else {
                            selectedEventIdx = snappedPos
                            draftCard = MarginPrefs.getCardStyleForEvent(context, scheduleList[snappedPos])
                            syncControlsFromDraft?.invoke()
                            updateCardPreviewOnly?.invoke()
                            updateWheelVisualOpacity()
                        }
                    } else {
                        updateWheelVisualOpacity()
                    }
                }
            }
        })

        wheelFrame.addView(wheelRv)
        stickyTop.addView(wheelFrame)

        // Sticky Live Preview Card (max height bounded so Save button NEVER collides & stays spaced evenly!)
        val previewScrollWrap = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(184)).apply {
                setMargins(dp(8), 0, dp(8), dp(8))
            }
        }
        val previewCard = ScheduleCardView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        previewScrollWrap.addView(previewCard)
        stickyTop.addView(previewScrollWrap)

        // Tombol Save dengan jarak konsisten di bawah Live Preview + ruang napas di atas panel scroll!
        val btnSave = createGoldSaveButton { saveCurrentDraft() }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)).apply {
                setMargins(dp(16), dp(2), dp(16), dp(8))
            }
        }
        stickyTop.addView(btnSave)
        root.addView(stickyTop)

        // Scrollable Options Panel STRICTLY BELOW Save with Smooth Top Fade Out / Fade In!
        val optionsScroll = ScrollView(context)
        val opts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(44))
        }
        optionsScroll.addView(opts)
        val fadedScrollWrap = MotionUtils.wrapScrollWithTopFade(context, optionsScroll, fadeHeightDp = 24).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        root.addView(fadedScrollWrap)

        // --- Option Controls (bound in-place so switching schedules never rebuilds Views!) ---
        val colorGroup = makeOptionGroup(topMarginDp = 0)
        val modeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val cbFlat = CheckBox(context).apply {
            text = "COLOUR (1 Warna)"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val cbGrad = CheckBox(context).apply {
            text = "GRADIENT (2 Warna)"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        modeRow.addView(cbFlat)
        modeRow.addView(cbGrad)
        colorGroup.addView(modeRow)

        val flatBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, 0)
        }
        flatBox.addView(makeSmallLabel("Warna Flat (1 Warna)"))
        val flatSwatchHolder = FrameLayout(context)
        flatBox.addView(flatSwatchHolder)
        flatBox.addView(createSecondaryButton("Auto-Color (Ikuti Emoji / Grup)") {
            val ev = scheduleList.getOrNull(selectedEventIdx) ?: return@createSecondaryButton
            draftCard = draftCard.copy(
                colorMode = CardStyleConfig.MODE_FLAT,
                flatColor = MarginPrefs.autoFlatColorForTitle(ev.title)
            )
            hasUnsavedChanges = true
            syncControlsFromDraft?.invoke()
            updateCardPreviewOnly?.invoke()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)).apply {
                topMargin = dp(10)
            }
        })
        colorGroup.addView(flatBox)

        val gradBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, 0)
        }
        gradBox.addView(makeSmallLabel("5 Template Gaya Gradient"))
        val gradTemplateHolder = FrameLayout(context)
        gradBox.addView(gradTemplateHolder)
        gradBox.addView(makeSmallLabel("Color 1").apply { setPadding(0, dp(10), 0, 0) })
        val gradC1Holder = FrameLayout(context)
        gradBox.addView(gradC1Holder)
        gradBox.addView(makeSmallLabel("Color 2").apply { setPadding(0, dp(10), 0, 0) })
        val gradC2Holder = FrameLayout(context)
        gradBox.addView(gradC2Holder)
        colorGroup.addView(gradBox)
        opts.addView(colorGroup)

        fun applyExclusiveColorModeVisibility(animate: Boolean) {
            val isFlat = draftCard.colorMode == CardStyleConfig.MODE_FLAT
            cbFlat.isChecked = isFlat
            cbGrad.isChecked = !isFlat
            val showV = if (isFlat) flatBox else gradBox
            val hideV = if (isFlat) gradBox else flatBox
            if (!animate || MotionUtils.isReducedMotion(context)) {
                hideV.visibility = View.GONE
                showV.visibility = View.VISIBLE
                showV.alpha = 1f
                showV.translationY = 0f
                return
            }
            hideV.visibility = View.GONE
            showV.visibility = View.VISIBLE
            showV.alpha = 0f
            showV.translationY = dp(8).toFloat()
            showV.animate().alpha(1f).translationY(0f).setDuration(200L).setInterpolator(MotionUtils.EASE_OUT).start()
        }

        cbFlat.setOnClickListener {
            draftCard = draftCard.copy(colorMode = CardStyleConfig.MODE_FLAT)
            hasUnsavedChanges = true
            applyExclusiveColorModeVisibility(animate = true)
            updateCardPreviewOnly?.invoke()
        }
        cbGrad.setOnClickListener {
            draftCard = draftCard.copy(colorMode = CardStyleConfig.MODE_GRADIENT)
            hasUnsavedChanges = true
            applyExclusiveColorModeVisibility(animate = true)
            updateCardPreviewOnly?.invoke()
        }

        // Group 2: Transparansi & Glass 3D
        val surfaceGroup = makeOptionGroup(topMarginDp = 24)
        val transSlider = SliderControl("Transparency", 20, 100, "%") { v ->
            if (!suppressControlCallbacks) {
                draftCard = draftCard.copy(transparencyPercent = v)
                hasUnsavedChanges = true
                updateCardPreviewOnly?.invoke()
            }
        }
        surfaceGroup.addView(transSlider.view)
        surfaceGroup.addView(makeSubtleHairline())
        val cbGlass = CheckBox(context).apply {
            text = "Efek Glass 3D (Bayangan dalam + Pantulan Kaca)"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setOnCheckedChangeListener { _, checked ->
                if (!suppressControlCallbacks) {
                    draftCard = draftCard.copy(glass3d = checked)
                    hasUnsavedChanges = true
                    updateCardPreviewOnly?.invoke()
                }
            }
        }
        surfaceGroup.addView(cbGlass)
        opts.addView(surfaceGroup)

        // Group 3: Pengaturan Box Time + Toggle Baru "Tampilkan Jam Jadwal" (Default ON!)
        val boxGroup = makeOptionGroup(topMarginDp = 24)
        boxGroup.addView(makeGroupTitle("Waktu & Box Time"))
        val cbShowTimeRange = CheckBox(context).apply {
            text = "Tampilkan Jam Jadwal (contoh: 09:00-09:45)"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setOnCheckedChangeListener { _, c ->
                if (!suppressControlCallbacks) {
                    draftCard = draftCard.copy(showTimeRange = c)
                    hasUnsavedChanges = true
                    updateCardPreviewOnly?.invoke()
                }
            }
        }
        boxGroup.addView(cbShowTimeRange)
        val cbDur = CheckBox(context).apply {
            text = "Tampilkan durasi jadwal (menit/jam)"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setOnCheckedChangeListener { _, c ->
                if (!suppressControlCallbacks) {
                    draftCard = draftCard.copy(showDuration = c)
                    hasUnsavedChanges = true
                    updateCardPreviewOnly?.invoke()
                }
            }
        }
        boxGroup.addView(cbDur)
        val cbClk = CheckBox(context).apply {
            text = "Tampilkan ikon jam"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setOnCheckedChangeListener { _, c ->
                if (!suppressControlCallbacks) {
                    draftCard = draftCard.copy(showClockIcon = c)
                    hasUnsavedChanges = true
                    updateCardPreviewOnly?.invoke()
                }
            }
        }
        boxGroup.addView(cbClk)
        val cbSub = CheckBox(context).apply {
            text = "Tampilkan hitung mundur jadwal (baris bawah)"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setOnCheckedChangeListener { _, c ->
                if (!suppressControlCallbacks) {
                    draftCard = draftCard.copy(showNextCountdown = c)
                    hasUnsavedChanges = true
                    updateCardPreviewOnly?.invoke()
                }
            }
        }
        boxGroup.addView(cbSub)
        boxGroup.addView(makeSmallLabel("Warna Font Box Time").apply { setPadding(0, dp(10), 0, 0) })
        val boxColorHolder = FrameLayout(context)
        boxGroup.addView(boxColorHolder)
        opts.addView(boxGroup)

        // Group 4: Bentuk, Border & Tipografi
        val styleGroup = makeOptionGroup(topMarginDp = 24)
        styleGroup.addView(makeGroupTitle("Bentuk, Border & Tipografi"))
        val radSlider = SliderControl("Corner Radius", 4, 32, "dp") { v ->
            if (!suppressControlCallbacks) {
                draftCard = draftCard.copy(cornerRadiusDp = v)
                hasUnsavedChanges = true
                updateCardPreviewOnly?.invoke()
            }
        }
        styleGroup.addView(radSlider.view)
        val bwSlider = SliderControl("Ketebalan Border", 0, 4, "dp") { v ->
            if (!suppressControlCallbacks) {
                draftCard = draftCard.copy(borderWidthDp = v)
                hasUnsavedChanges = true
                updateCardPreviewOnly?.invoke()
            }
        }
        styleGroup.addView(bwSlider.view)
        styleGroup.addView(makeSmallLabel("Warna Border / Glow").apply { setPadding(0, dp(10), 0, 0) })
        val borderColorHolder = FrameLayout(context)
        styleGroup.addView(borderColorHolder)

        styleGroup.addView(makeSmallLabel("Warna Teks Kartu").apply { setPadding(0, dp(12), 0, dp(6)) })
        val textModeHolder = FrameLayout(context)
        styleGroup.addView(textModeHolder)

        styleGroup.addView(makeSmallLabel("Ukuran Font").apply { setPadding(0, dp(12), 0, dp(6)) })
        val fontModeHolder = FrameLayout(context)
        styleGroup.addView(fontModeHolder)

        styleGroup.addView(makeSubtleHairline())
        val cbDesc = CheckBox(context).apply {
            text = "Tampilkan Deskripsi di Kartu Home"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setOnCheckedChangeListener { _, c ->
                if (!suppressControlCallbacks) {
                    draftCard = draftCard.copy(showDescription = c)
                    hasUnsavedChanges = true
                    updateCardPreviewOnly?.invoke()
                }
            }
        }
        styleGroup.addView(cbDesc)
        opts.addView(styleGroup)

        // Group 5: Aksi Cepat
        val actionsGroup = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(24)
            }
        }
        actionsGroup.addView(createSecondaryButton("Terapkan ke Semua Jadwal dengan Judul Ini") {
            val ev = scheduleList.getOrNull(selectedEventIdx) ?: return@createSecondaryButton
            MarginPrefs.saveCardStyleForEvent(context, ev, draftCard, applyToSimilarTitles = true)
            hasUnsavedChanges = false
            eventsDirtyFlag = true
            onSaved()
            Toast.makeText(context, "Gaya diterapkan ke semua jadwal \"${ev.title}\".", Toast.LENGTH_SHORT).show()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44))
        })
        actionsGroup.addView(createSecondaryButton("Reset Kartu ke Default") {
            val ev = scheduleList.getOrNull(selectedEventIdx) ?: return@createSecondaryButton
            MarginPrefs.resetCardStyleForEvent(context, ev)
            draftCard = MarginPrefs.getCardStyleForEvent(context, ev)
            hasUnsavedChanges = false
            eventsDirtyFlag = true
            onSaved()
            syncControlsFromDraft?.invoke()
            updateCardPreviewOnly?.invoke()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply {
                topMargin = dp(10)
            }
        })
        opts.addView(actionsGroup)

        // In-place bind closures (ZERO rebuild of root view hierarchy!)
        updateCardPreviewOnly = {
            val ev = scheduleList.getOrNull(selectedEventIdx) ?: defaultPreviewEvents().first()
            tvDate.text = formatIndonesianDate(ev.startMillis)
            previewCard.bind(
                title = ev.title,
                description = ev.description,
                duration = NotificationHelper.formatDurationShort(ev.startMillis, ev.endMillis),
                subTime = "next: -28m",
                style = draftCard,
                cardStatus = ScheduleCardView.CardStatus.CURRENT,
                timeRange = NotificationHelper.formatCompactTimeRange(ev.startMillis, ev.endMillis),
                atCenterLayer = true
            )
        }

        syncControlsFromDraft = {
            suppressControlCallbacks = true
            applyExclusiveColorModeVisibility(animate = false)

            flatSwatchHolder.removeAllViews()
            flatSwatchHolder.addView(buildColorSwatches(draftCard.flatColor) { picked ->
                draftCard = draftCard.copy(flatColor = picked, colorMode = CardStyleConfig.MODE_FLAT)
                hasUnsavedChanges = true
                syncControlsFromDraft?.invoke()
                updateCardPreviewOnly?.invoke()
            })

            gradTemplateHolder.removeAllViews()
            val gradNames = listOf("0° Horiz", "90° Vert", "45° Diag", "135° Diag", "Radial")
            val gradTemplateRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(6), 0, dp(4))
            }
            gradNames.forEachIndexed { i, label ->
                gradTemplateRow.addView(makeMiniChip(label, draftCard.gradStyle == i) {
                    draftCard = draftCard.copy(gradStyle = i, colorMode = CardStyleConfig.MODE_GRADIENT)
                    hasUnsavedChanges = true
                    syncControlsFromDraft?.invoke()
                    updateCardPreviewOnly?.invoke()
                })
            }
            gradTemplateHolder.addView(HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                addView(gradTemplateRow)
            })

            gradC1Holder.removeAllViews()
            gradC1Holder.addView(buildColorSwatches(draftCard.gradColor1) { picked ->
                draftCard = draftCard.copy(gradColor1 = picked, colorMode = CardStyleConfig.MODE_GRADIENT)
                hasUnsavedChanges = true
                syncControlsFromDraft?.invoke()
                updateCardPreviewOnly?.invoke()
            })
            gradC2Holder.removeAllViews()
            gradC2Holder.addView(buildColorSwatches(draftCard.gradColor2) { picked ->
                draftCard = draftCard.copy(gradColor2 = picked, colorMode = CardStyleConfig.MODE_GRADIENT)
                hasUnsavedChanges = true
                syncControlsFromDraft?.invoke()
                updateCardPreviewOnly?.invoke()
            })

            transSlider.setValue(draftCard.transparencyPercent)
            cbGlass.isChecked = draftCard.glass3d
            cbShowTimeRange.isChecked = draftCard.showTimeRange
            cbDur.isChecked = draftCard.showDuration
            cbClk.isChecked = draftCard.showClockIcon
            cbSub.isChecked = draftCard.showNextCountdown

            boxColorHolder.removeAllViews()
            boxColorHolder.addView(buildColorSwatches(draftCard.boxTimeTextColor, intArrayOf(
                Color.parseColor("#EFF4FF"), Color.parseColor("#FFD166"), Color.parseColor("#4F8CFF"),
                Color.parseColor("#22C55E"), Color.parseColor("#F87171")
            )) { c ->
                draftCard = draftCard.copy(boxTimeTextColor = c)
                hasUnsavedChanges = true
                syncControlsFromDraft?.invoke()
                updateCardPreviewOnly?.invoke()
            })

            radSlider.setValue(draftCard.cornerRadiusDp)
            bwSlider.setValue(draftCard.borderWidthDp)

            borderColorHolder.removeAllViews()
            borderColorHolder.addView(buildColorSwatches(draftCard.borderColor) { c ->
                draftCard = draftCard.copy(borderColor = c)
                hasUnsavedChanges = true
                syncControlsFromDraft?.invoke()
                updateCardPreviewOnly?.invoke()
            })

            textModeHolder.removeAllViews()
            val textRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            listOf(
                CardStyleConfig.TEXT_AUTO to "Auto-Kontras",
                CardStyleConfig.TEXT_WHITE to "Putih",
                CardStyleConfig.TEXT_BLACK to "Hitam"
            ).forEach { (mode, lbl) ->
                textRow.addView(makeMiniChip(lbl, draftCard.textColorMode == mode) {
                    draftCard = draftCard.copy(textColorMode = mode)
                    hasUnsavedChanges = true
                    syncControlsFromDraft?.invoke()
                    updateCardPreviewOnly?.invoke()
                })
            }
            textModeHolder.addView(textRow)

            fontModeHolder.removeAllViews()
            val fontRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            listOf(
                CardStyleConfig.FONT_SMALL to "Kecil",
                CardStyleConfig.FONT_NORMAL to "Normal",
                CardStyleConfig.FONT_LARGE to "Besar"
            ).forEach { (mode, lbl) ->
                fontRow.addView(makeMiniChip(lbl, draftCard.fontSizeMode == mode) {
                    draftCard = draftCard.copy(fontSizeMode = mode)
                    hasUnsavedChanges = true
                    syncControlsFromDraft?.invoke()
                    updateCardPreviewOnly?.invoke()
                })
            }
            fontModeHolder.addView(fontRow)

            cbDesc.isChecked = draftCard.showDescription
            suppressControlCallbacks = false
        }

        refreshCardPageBoundData = {
            wheelAdapter.submit(scheduleList)
            wheelRv.post {
                wheelLm.scrollToPositionWithOffset(selectedEventIdx.coerceIn(0, (scheduleList.size - 1).coerceAtLeast(0)), 0)
                wheelRv.post { updateWheelVisualOpacity() }
            }
            syncControlsFromDraft?.invoke()
            updateCardPreviewOnly?.invoke()
        }

        return root
    }

    // =========================================================================
    // 2. SUB-MENU: PIL & MarginBar (Save Di Bawah Bezel + Label Cerah + Fade Scroll)
    // =========================================================================
    private fun buildPilMarginBarPage(): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setPadding(0, dp(14), 0, 0)
        }

        val tabToggle = TabPillGlideView(context).apply {
            configure(listOf("PIL", "MarginBar"), currentPilOrBar, TabPillGlideView.ThemeStyle.ROYAL_BLUE)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply {
                setMargins(dp(64), 0, dp(16), 0)
            }
        }
        root.addView(tabToggle)

        // Kecerahan label Preview MarginBar disetarakan dengan Preview PIL (#EFF4FF!)
        val previewLabel = TextView(context).apply {
            text = if (currentPilOrBar == 0) "Preview PIL" else "Preview MarginBar"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(10)
                bottomMargin = dp(4)
            }
        }
        root.addView(previewLabel)

        val bezelView = PhoneBezelPreviewView(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(172))
        }
        root.addView(bezelView)

        // FIX BUG v2.2: Tombol Save berada DI LUAR & TEPAT DI BAWAH Bingkai Preview HP!
        val btnSave = createGoldSaveButton { saveCurrentDraft() }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(144), dp(42)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(10)
                bottomMargin = dp(8)
            }
        }
        root.addView(btnSave)

        // Strict Scroll Boundary + Smooth Top Fade Out/In below Save!
        val scroll = ScrollView(context)
        val opts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(44))
        }
        scroll.addView(opts)
        val fadedScrollWrap = MotionUtils.wrapScrollWithTopFade(context, scroll, fadeHeightDp = 24).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        root.addView(fadedScrollWrap)

        fun updateBezel() {
            val sampleEv = scheduleList.firstOrNull() ?: defaultPreviewEvents().first()
            val cardColor = MarginPrefs.getCardStyleForEvent(context, sampleEv).flatColor
            if (currentPilOrBar == 0) {
                bezelView.setPillPreview(draftPill, cardColor, sampleEv.title)
            } else {
                bezelView.setMarginBarPreview(draftBar, cardColor, sampleEv.title)
            }
        }

        fun populatePilOrBarOptions() {
            opts.removeAllViews()
            previewLabel.text = if (currentPilOrBar == 0) "Preview PIL" else "Preview MarginBar"
            tabToggle.setSelectedIndex(currentPilOrBar, animate = false)
            updateBezel()

            val groups = mutableListOf<View>()

            if (currentPilOrBar == 0) {
                val posGroup = makeOptionGroup(topMarginDp = 0)
                val posAndManual = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }

                val posCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(12)
                    }
                }
                posCol.addView(makeGroupTitle("Position"))
                val posRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(6), 0, 0)
                }
                listOf(
                    PillStyleConfig.POS_LEFT to "left",
                    PillStyleConfig.POS_CENTER to "center",
                    PillStyleConfig.POS_RIGHT to "right"
                ).forEachIndexed { idx, (pos, lbl) ->
                    val isSelected = draftPill.position == pos
                    val btn = TextView(context).apply {
                        text = lbl
                        gravity = Gravity.CENTER
                        maxLines = 1
                        setTextColor(if (isSelected) colTextPrimary else colTextSecondary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                        setTypeface(null, if (isSelected) Typeface.BOLD else Typeface.NORMAL)
                        setPadding(dp(6), dp(10), dp(6), dp(10))
                        elevation = if (isSelected) dp(6).toFloat() else 0f
                        background = GradientDrawable().apply {
                            setColor(if (isSelected) colRoyal else colElevated)
                            cornerRadius = dp(10).toFloat()
                            if (isSelected) setStroke(dp(1), colBlueAccent)
                        }
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (idx < 2) marginEnd = dp(6)
                        }
                        setOnClickListener {
                            draftPill = draftPill.copy(position = pos, offsetX = 0)
                            hasUnsavedChanges = true
                            populatePilOrBarOptions()
                        }
                    }
                    MotionUtils.attachPressSpring(btn)
                    posRow.addView(btn)
                }
                posCol.addView(posRow)
                posAndManual.addView(posCol)

                posAndManual.addView(buildPsStyleDpad(
                    onUp = { draftPill = draftPill.copy(offsetY = (draftPill.offsetY - 4).coerceAtLeast(-40)); hasUnsavedChanges = true; updateBezel() },
                    onDown = { draftPill = draftPill.copy(offsetY = (draftPill.offsetY + 4).coerceAtMost(120)); hasUnsavedChanges = true; updateBezel() },
                    onLeft = { draftPill = draftPill.copy(offsetX = (draftPill.offsetX - 6).coerceAtLeast(-100)); hasUnsavedChanges = true; updateBezel() },
                    onRight = { draftPill = draftPill.copy(offsetX = (draftPill.offsetX + 6).coerceAtMost(100)); hasUnsavedChanges = true; updateBezel() }
                ))
                posGroup.addView(posAndManual)
                opts.addView(posGroup)
                groups.add(posGroup)

                val sizeGroup = makeOptionGroup(topMarginDp = 24)
                sizeGroup.addView(makeGroupTitle("Dimensi PIL"))
                sizeGroup.addView(buildStepStepperRow("Width", draftPill.widthValue, 20, 100) { v ->
                    draftPill = draftPill.copy(widthValue = v); hasUnsavedChanges = true; updateBezel()
                })
                sizeGroup.addView(buildStepStepperRow("Length", draftPill.lengthValue, 20, 100) { v ->
                    draftPill = draftPill.copy(lengthValue = v); hasUnsavedChanges = true; updateBezel()
                })
                opts.addView(sizeGroup)
                groups.add(sizeGroup)

                val colorGroup = makeOptionGroup(topMarginDp = 24)
                colorGroup.addView(makeGroupTitle("Warna PIL"))
                val colorRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(6), 0, dp(4))
                }
                listOf(
                    PillStyleConfig.COLOR_FLAT to "1 Color",
                    PillStyleConfig.COLOR_GRADIENT to "Gradient",
                    PillStyleConfig.COLOR_CARD to "Ikuti Kartu Home"
                ).forEach { (m, l) ->
                    colorRow.addView(makeMiniChip(l, draftPill.colorMode == m) {
                        draftPill = draftPill.copy(colorMode = m); hasUnsavedChanges = true; populatePilOrBarOptions()
                    })
                }
                colorGroup.addView(HorizontalScrollView(context).apply {
                    isHorizontalScrollBarEnabled = false
                    addView(colorRow)
                })
                if (draftPill.colorMode != PillStyleConfig.COLOR_CARD) {
                    colorGroup.addView(makeSmallLabel("Warna 1").apply { setPadding(0, dp(8), 0, 0) })
                    colorGroup.addView(buildColorSwatches(draftPill.color1) { c ->
                        draftPill = draftPill.copy(color1 = c); hasUnsavedChanges = true; updateBezel()
                    })
                }
                if (draftPill.colorMode == PillStyleConfig.COLOR_GRADIENT) {
                    colorGroup.addView(makeSmallLabel("Warna 2").apply { setPadding(0, dp(8), 0, 0) })
                    colorGroup.addView(buildColorSwatches(draftPill.color2) { c ->
                        draftPill = draftPill.copy(color2 = c); hasUnsavedChanges = true; updateBezel()
                    })
                }
                opts.addView(colorGroup)
                groups.add(colorGroup)

                val detailGroup = makeOptionGroup(topMarginDp = 24)
                detailGroup.addView(makeGroupTitle("Konten & Gaya"))
                val contentRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(6), 0, dp(6))
                }
                listOf(
                    PillStyleConfig.CONTENT_TITLE_REMAINING to "Judul + Sisa",
                    PillStyleConfig.CONTENT_DURATION to "Durasi",
                    PillStyleConfig.CONTENT_REMAINING to "Sisa Waktu",
                    PillStyleConfig.CONTENT_BOTH to "Keduanya"
                ).forEach { (m, l) ->
                    contentRow.addView(makeMiniChip(l, draftPill.contentMode == m) {
                        draftPill = draftPill.copy(contentMode = m); hasUnsavedChanges = true; populatePilOrBarOptions()
                    })
                }
                detailGroup.addView(HorizontalScrollView(context).apply {
                    isHorizontalScrollBarEnabled = false
                    addView(contentRow)
                })
                detailGroup.addView(SliderControl("Transparansi PIL", 30, 100, "%") { v ->
                    draftPill = draftPill.copy(transparencyPercent = v); hasUnsavedChanges = true; updateBezel()
                }.apply { setValue(draftPill.transparencyPercent) }.view)
                detailGroup.addView(SliderControl("Corner Radius", 4, 36, "dp") { v ->
                    draftPill = draftPill.copy(cornerRadiusDp = v); hasUnsavedChanges = true; updateBezel()
                }.apply { setValue(draftPill.cornerRadiusDp) }.view)
                detailGroup.addView(SliderControl("Ukuran Font", 9, 15, "sp") { v ->
                    draftPill = draftPill.copy(fontSizeSp = v); hasUnsavedChanges = true; updateBezel()
                }.apply { setValue(draftPill.fontSizeSp) }.view)
                detailGroup.addView(makeSubtleHairline())
                detailGroup.addView(CheckBox(context).apply {
                    text = "Efek Neon Border / Shadow"
                    setTextColor(colTextPrimary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    isChecked = draftPill.neonBorder
                    setOnCheckedChangeListener { _, c ->
                        draftPill = draftPill.copy(neonBorder = c); hasUnsavedChanges = true; updateBezel()
                    }
                })
                opts.addView(detailGroup)
                groups.add(detailGroup)

                val resetBtn = createSecondaryButton("Reset PIL ke Default") {
                    draftPill = PillStyleConfig(); hasUnsavedChanges = true; populatePilOrBarOptions()
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply {
                        topMargin = dp(24)
                    }
                }
                opts.addView(resetBtn)
                groups.add(resetBtn)
            } else {
                val modelGroup = makeOptionGroup(topMarginDp = 0)
                val modelAndManual = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val modelCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(12)
                    }
                }
                modelCol.addView(makeGroupTitle("Model MarginBar"))
                val modelRow = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, dp(6), 0, 0)
                }
                listOf(
                    MarginBarStyleConfig.MODEL_FULL_WIDTH to "Ujung ke Ujung",
                    MarginBarStyleConfig.MODEL_FLOATING to "Pil Mengambang"
                ).forEachIndexed { idx, (m, l) ->
                    val active = draftBar.model == m
                    val chip = TextView(context).apply {
                        text = l
                        gravity = Gravity.CENTER
                        setTextColor(if (active) colTextPrimary else colTextSecondary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
                        setPadding(dp(10), dp(10), dp(10), dp(10))
                        background = GradientDrawable().apply {
                            setColor(if (active) colRoyal else colElevated)
                            cornerRadius = dp(10).toFloat()
                            if (active) setStroke(dp(1), colBlueAccent)
                        }
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            if (idx == 0) bottomMargin = dp(8)
                        }
                        setOnClickListener {
                            draftBar = draftBar.copy(model = m); hasUnsavedChanges = true; populatePilOrBarOptions()
                        }
                    }
                    MotionUtils.attachPressSpring(chip)
                    modelRow.addView(chip)
                }
                modelCol.addView(modelRow)
                modelAndManual.addView(modelCol)

                modelAndManual.addView(buildPsStyleDpad(
                    onUp = { draftBar = draftBar.copy(offsetY = (draftBar.offsetY + 4).coerceAtMost(100)); hasUnsavedChanges = true; updateBezel() },
                    onDown = { draftBar = draftBar.copy(offsetY = (draftBar.offsetY - 4).coerceAtLeast(-20)); hasUnsavedChanges = true; updateBezel() },
                    onLeft = { draftBar = draftBar.copy(offsetX = (draftBar.offsetX - 6).coerceAtLeast(-100)); hasUnsavedChanges = true; updateBezel() },
                    onRight = { draftBar = draftBar.copy(offsetX = (draftBar.offsetX + 6).coerceAtMost(100)); hasUnsavedChanges = true; updateBezel() }
                ))
                modelGroup.addView(modelAndManual)
                opts.addView(modelGroup)
                groups.add(modelGroup)

                val sizeGroup = makeOptionGroup(topMarginDp = 24)
                sizeGroup.addView(makeGroupTitle("Dimensi MarginBar"))
                sizeGroup.addView(buildStepStepperRow("Width", draftBar.widthValue, 20, 100) { v ->
                    draftBar = draftBar.copy(widthValue = v); hasUnsavedChanges = true; updateBezel()
                })
                sizeGroup.addView(buildStepStepperRow("Length", draftBar.lengthValue, 20, 100) { v ->
                    draftBar = draftBar.copy(lengthValue = v); hasUnsavedChanges = true; updateBezel()
                })
                opts.addView(sizeGroup)
                groups.add(sizeGroup)

                val colorGroup = makeOptionGroup(topMarginDp = 24)
                colorGroup.addView(makeGroupTitle("Warna MarginBar"))
                val barColorRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(6), 0, dp(4))
                }
                listOf(
                    MarginBarStyleConfig.COLOR_FLAT to "1 Color",
                    MarginBarStyleConfig.COLOR_GRADIENT to "Gradient",
                    MarginBarStyleConfig.COLOR_CARD to "Ikuti Kartu Home"
                ).forEach { (m, l) ->
                    barColorRow.addView(makeMiniChip(l, draftBar.colorMode == m) {
                        draftBar = draftBar.copy(colorMode = m); hasUnsavedChanges = true; populatePilOrBarOptions()
                    })
                }
                colorGroup.addView(HorizontalScrollView(context).apply {
                    isHorizontalScrollBarEnabled = false
                    addView(barColorRow)
                })
                if (draftBar.colorMode != MarginBarStyleConfig.COLOR_CARD) {
                    colorGroup.addView(makeSmallLabel("Warna 1").apply { setPadding(0, dp(8), 0, 0) })
                    colorGroup.addView(buildColorSwatches(draftBar.color1) { c ->
                        draftBar = draftBar.copy(color1 = c); hasUnsavedChanges = true; updateBezel()
                    })
                }
                if (draftBar.colorMode == MarginBarStyleConfig.COLOR_GRADIENT) {
                    colorGroup.addView(makeSmallLabel("Warna 2").apply { setPadding(0, dp(8), 0, 0) })
                    colorGroup.addView(buildColorSwatches(draftBar.color2) { c ->
                        draftBar = draftBar.copy(color2 = c); hasUnsavedChanges = true; updateBezel()
                    })
                }
                opts.addView(colorGroup)
                groups.add(colorGroup)

                val detailGroup = makeOptionGroup(topMarginDp = 24)
                detailGroup.addView(makeGroupTitle("Konten Teks (1 Baris Auto-Resize)"))
                val contentRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(6), 0, dp(6))
                }
                listOf(
                    MarginBarStyleConfig.CONTENT_TITLE_ONLY to "Judul Saja",
                    MarginBarStyleConfig.CONTENT_TITLE_REMAINING to "Judul + Sisa Menit"
                ).forEach { (m, l) ->
                    contentRow.addView(makeMiniChip(l, draftBar.contentMode == m) {
                        draftBar = draftBar.copy(contentMode = m); hasUnsavedChanges = true; populatePilOrBarOptions()
                    })
                }
                detailGroup.addView(contentRow)
                detailGroup.addView(SliderControl("Transparansi (88% AMOLED / 100% Solid)", 40, 100, "%") { v ->
                    draftBar = draftBar.copy(transparencyPercent = v); hasUnsavedChanges = true; updateBezel()
                }.apply { setValue(draftBar.transparencyPercent) }.view)
                detailGroup.addView(SliderControl("Corner Radius (Mode Floating)", 0, 30, "dp") { v ->
                    draftBar = draftBar.copy(cornerRadiusDp = v); hasUnsavedChanges = true; updateBezel()
                }.apply { setValue(draftBar.cornerRadiusDp) }.view)
                detailGroup.addView(makeSubtleHairline())
                detailGroup.addView(CheckBox(context).apply {
                    text = "Glow / Shadow Tipis"
                    setTextColor(colTextPrimary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    isChecked = draftBar.glowShadow
                    setOnCheckedChangeListener { _, c ->
                        draftBar = draftBar.copy(glowShadow = c); hasUnsavedChanges = true; updateBezel()
                    }
                })
                opts.addView(detailGroup)
                groups.add(detailGroup)

                val resetBtn = createSecondaryButton("Reset MarginBar ke Default") {
                    draftBar = MarginBarStyleConfig(); hasUnsavedChanges = true; populatePilOrBarOptions()
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply {
                        topMargin = dp(24)
                    }
                }
                opts.addView(resetBtn)
                groups.add(resetBtn)
            }

            MotionUtils.animateStaggerIn(groups)
        }

        tabToggle.onTabSelected = { newIdx ->
            if (newIdx != currentPilOrBar) {
                if (hasUnsavedChanges) {
                    tabToggle.setSelectedIndex(currentPilOrBar, animate = true)
                    onRequestSubTabSwitchGuard {
                        currentPilOrBar = newIdx
                        hasUnsavedChanges = false
                        tabToggle.setSelectedIndex(newIdx, animate = true)
                        populatePilOrBarOptions()
                    }
                } else {
                    currentPilOrBar = newIdx
                    populatePilOrBarOptions()
                }
            }
        }

        refreshPilBarPageBoundData = { populatePilOrBarOptions() }
        return root
    }

    // =========================================================================
    // 3. SUB-MENU: ALARM (Sticky 9:16 + Alarm Schedule Card + Toggle Judul + Fade Scroll)
    // =========================================================================
    private fun buildAlarmPage(): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setPadding(0, dp(12), 0, 0)
        }

        val badge = TextView(context).apply {
            text = "ALARM"
            gravity = Gravity.CENTER
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(null, Typeface.BOLD)
            letterSpacing = 0.08f
            setPadding(dp(20), dp(5), dp(20), dp(5))
            background = GradientDrawable().apply {
                setColor(colSteel)
                cornerRadius = dp(999).toFloat()
                setStroke(dp(1), colBlueAccent)
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
        }
        root.addView(badge)

        root.addView(TextView(context).apply {
            text = "Preview Alarm 9:16 — Tahan Mulai (2d) atau geser merah Tunda"
            gravity = Gravity.CENTER
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
                bottomMargin = dp(8)
            }
        })

        // Sticky Vertical 9:16 Phone Mockup (172dp x 306dp = exact 9:16 ratio!)
        val mockupFrame = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#050810"))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(3), colSteel)
            }
            layoutParams = LinearLayout.LayoutParams(dp(172), dp(306)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
            clipToOutline = true
            elevation = dp(8).toFloat()
        }

        val mockInner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(10), dp(12), dp(10), dp(10))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        mockInner.addView(View(context).apply {
            background = GradientDrawable().apply {
                setColor(colElevated)
                cornerRadius = dp(99).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(5)).apply { bottomMargin = dp(8) }
        })

        val mockTopGroup = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        mockTopGroup.addView(ImageView(context).apply {
            setImageResource(android.R.drawable.ic_lock_idle_alarm)
            setColorFilter(colGold)
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
        })
        mockTopGroup.addView(TextView(context).apply {
            text = "09:00 - 09:45"
            fontFeatureSettings = "tnum"
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(3), 0, 0)
        })
        val tvMockMotivation = TextView(context).apply {
            setTextColor(Color.parseColor("#4ADE80"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            gravity = Gravity.CENTER
            maxLines = 2
            setPadding(0, dp(2), 0, 0)
        }
        mockTopGroup.addView(tvMockMotivation)
        mockInner.addView(mockTopGroup)

        // Optional Duplicate Top Title (controlled by toggle "Judul hanya di dalam kartu", default ON -> GONE!)
        val tvMockTopTitle = TextView(context).apply {
            text = "Deep Work Kotlin"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(0, dp(4), 0, dp(2))
        }
        mockInner.addView(tvMockTopTitle)

        // Alarm Schedule Card inside 9:16 Preview (auto-styled from Customize CARD!)
        val mockCardWrapper = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            }
        }
        val mockAlarmCard = ScheduleCardView(context).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        var mockExpanded = false
        val tvMockExpand = TextView(context).apply {
            text = "▼"
            setTextColor(colGold)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            setPadding(dp(7), dp(2), dp(7), dp(2))
            setBackgroundResource(R.drawable.bg_pill)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.END
            ).apply {
                marginEnd = dp(10)
                bottomMargin = dp(10)
            }
        }
        mockCardWrapper.addView(mockAlarmCard)
        mockCardWrapper.addView(tvMockExpand)
        mockInner.addView(mockCardWrapper)

        mockInner.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        })

        val mockHoldStart = HoldToConfirmButtonView(context).apply {
            compactMode = true
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32))
        }
        mockInner.addView(mockHoldStart)

        val mockSnoozeTrack = ChallengeSnoozeTrackView(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38)).apply {
                topMargin = dp(6)
            }
        }
        mockInner.addView(mockSnoozeTrack)
        mockupFrame.addView(mockInner)

        val mockWarningOverlay = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundResource(R.drawable.bg_alarm_warning_red)
            setPadding(dp(10), dp(22), dp(10), dp(10))
            alpha = 0f
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(152), Gravity.TOP)
        }
        val tvMockWarning = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        mockWarningOverlay.addView(tvMockWarning)
        mockupFrame.addView(mockWarningOverlay)

        val mockHoldGreenOverlay = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundResource(R.drawable.bg_alarm_hold_green)
            setPadding(dp(10), dp(22), dp(10), dp(10))
            alpha = 0f
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(152), Gravity.TOP)
        }
        val tvMockHoldText = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        mockHoldGreenOverlay.addView(tvMockHoldText)
        mockupFrame.addView(mockHoldGreenOverlay)

        mockHoldStart.onHoldStateChanged = { holding, _ ->
            mockHoldGreenOverlay.animate().cancel()
            mockTopGroup.animate().cancel()
            if (holding) {
                mockHoldGreenOverlay.bringToFront()
                mockHoldGreenOverlay.visibility = View.VISIBLE
                mockHoldGreenOverlay.animate().alpha(1f).setDuration(180L).setInterpolator(MotionUtils.EASE_OUT).start()
                mockTopGroup.animate().alpha(0.08f).setDuration(180L).start()
            } else {
                mockHoldGreenOverlay.animate().alpha(0f).setDuration(160L).setInterpolator(MotionUtils.EASE_IN).withEndAction {
                    mockHoldGreenOverlay.visibility = View.GONE
                }.start()
                mockTopGroup.animate().alpha(1f).setDuration(160L).start()
            }
        }
        mockHoldStart.onHoldConfirmed = {
            Toast.makeText(context, "Mulai terkonfirmasi (hold 2 detik berhasil).", Toast.LENGTH_SHORT).show()
            mockHoldStart.reset()
        }

        var lastMockDrag = false
        mockSnoozeTrack.onDragStateChanged = { dragging, _ ->
            if (dragging != lastMockDrag) {
                lastMockDrag = dragging
                mockWarningOverlay.animate().cancel()
                mockTopGroup.animate().cancel()
                if (dragging) {
                    mockWarningOverlay.bringToFront()
                    mockWarningOverlay.visibility = View.VISIBLE
                    mockWarningOverlay.animate().alpha(1f).setDuration(180L).setInterpolator(MotionUtils.EASE_OUT).start()
                    mockTopGroup.animate().alpha(0.08f).setDuration(180L).start()
                } else {
                    mockWarningOverlay.animate().alpha(0f).setDuration(160L).setInterpolator(MotionUtils.EASE_IN).withEndAction {
                        mockWarningOverlay.visibility = View.GONE
                    }.start()
                    mockTopGroup.animate().alpha(1f).setDuration(160L).start()
                }
            }
        }
        mockSnoozeTrack.onSnoozeCompleted = {
            Toast.makeText(context, "Trek tunda selesai (+${draftAlarm.snoozeMinutes} menit).", Toast.LENGTH_SHORT).show()
            mockSnoozeTrack.configure(draftAlarm.snoozeMinutes, randomizePattern = true)
        }

        root.addView(mockupFrame)

        // Sticky Save Button below 9:16 Mockup
        root.addView(createGoldSaveButton { saveCurrentDraft() }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(148), dp(40)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(10)
                bottomMargin = dp(8)
            }
        })

        // Scrollable Alarm Options STRICTLY BELOW Save with Smooth Top Fade Out/In!
        val optsScroll = ScrollView(context)
        val optsInner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(44))
        }
        optsScroll.addView(optsInner)
        val fadedAlarmWrap = MotionUtils.wrapScrollWithTopFade(context, optsScroll, fadeHeightDp = 24).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        root.addView(fadedAlarmWrap)

        val alarmOptGroup = makeOptionGroup(topMarginDp = 0)
        alarmOptGroup.addView(makeSmallLabel("Tampilan deskripsi di layar alarm"))

        val descOptions = listOf(
            "Tidak menampilkan deskripsi sama sekali",
            "Menampilkan deskripsi separuh (+ panah ▼)",
            "Menampilkan seluruh deskripsi"
        )
        fun currentDescIdx() = when (draftAlarm.descriptionMode) {
            AlarmCustomizeConfig.DESC_NONE -> 0
            AlarmCustomizeConfig.DESC_FULL -> 2
            else -> 1
        }
        val descDropdownBtn = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(colElevated)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), colHairline)
            }
            setPadding(dp(14), dp(11), dp(14), dp(11))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
        }
        val tvDescSelected = TextView(context).apply {
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        descDropdownBtn.addView(tvDescSelected)
        descDropdownBtn.addView(TextView(context).apply {
            text = "▾"
            setTextColor(colGold)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        })
        MotionUtils.attachPressSpring(descDropdownBtn)
        alarmOptGroup.addView(descDropdownBtn)

        alarmOptGroup.addView(makeSubtleHairline())

        // NEW v2.2 Toggle: "Judul hanya di dalam kartu" (default ON, tanpa teks "Default ON")
        val titleToggleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(4))
        }
        val titleToggleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(12) }
        }
        titleToggleCol.addView(TextView(context).apply {
            text = "Judul hanya di dalam kartu"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTypeface(null, Typeface.BOLD)
        })
        titleToggleCol.addView(TextView(context).apply {
            text = "Sembunyikan judul utama di atas agar tidak tampil ganda."
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, dp(2), 0, 0)
        })
        val swTitleInCard = SwitchCompat(context)
        titleToggleRow.addView(titleToggleCol)
        titleToggleRow.addView(swTitleInCard)
        alarmOptGroup.addView(titleToggleRow)

        alarmOptGroup.addView(makeSubtleHairline())

        var suppressAlarmText = false

        alarmOptGroup.addView(makeSmallLabel("Durasi tunda dalam menit (default 5)").apply { setPadding(0, dp(4), 0, dp(6)) })
        val etSnooze = EditText(context).apply {
            fontFeatureSettings = "tnum"
            inputType = InputType.TYPE_CLASS_NUMBER
            setTextColor(colTextPrimary)
            setHintTextColor(colTextMuted)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        MotionUtils.applyFocusBorder(etSnooze, restingBg = colElevated, focusedBorderColor = colBlueAccent)
        alarmOptGroup.addView(etSnooze)

        alarmOptGroup.addView(makeSmallLabel("Isi peringatan tunda (maks 80 karakter)").apply { setPadding(0, dp(14), 0, dp(6)) })
        val etWarning = EditText(context).apply {
            hint = AlarmCustomizeConfig.DEFAULT_WARNING
            filters = arrayOf(InputFilter.LengthFilter(80))
            setTextColor(colTextPrimary)
            setHintTextColor(colTextMuted)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        MotionUtils.applyFocusBorder(etWarning, restingBg = colElevated, focusedBorderColor = colBlueAccent)
        alarmOptGroup.addView(etWarning)

        alarmOptGroup.addView(makeSmallLabel("Isi teks saat menahan Mulai (maks 80 karakter, default kosong)").apply {
            setPadding(0, dp(14), 0, dp(6))
        })
        val etHoldText = EditText(context).apply {
            hint = "Kosongkan jika hanya ingin gradasi hijau…"
            filters = arrayOf(InputFilter.LengthFilter(80))
            setTextColor(colTextPrimary)
            setHintTextColor(colTextMuted)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        MotionUtils.applyFocusBorder(etHoldText, restingBg = colElevated, focusedBorderColor = Color.parseColor("#22C55E"))
        alarmOptGroup.addView(etHoldText)

        alarmOptGroup.addView(makeSmallLabel("Teks motivasi opsional (maks 60 karakter)").apply { setPadding(0, dp(14), 0, dp(6)) })
        val etMotivation = EditText(context).apply {
            hint = "Kosongkan jika tidak perlu…"
            filters = arrayOf(InputFilter.LengthFilter(60))
            setTextColor(colTextPrimary)
            setHintTextColor(colTextMuted)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        MotionUtils.applyFocusBorder(etMotivation, restingBg = colElevated, focusedBorderColor = colBlueAccent)
        alarmOptGroup.addView(etMotivation)
        optsInner.addView(alarmOptGroup)

        fun updateAlarmMockup() {
            val sampleEv = scheduleList.getOrNull(selectedEventIdx) ?: defaultPreviewEvents().first()
            val sampleStyle = MarginPrefs.getCardStyleForEvent(context, sampleEv)
            tvMockMotivation.text = draftAlarm.motivationText
            tvMockMotivation.visibility = if (draftAlarm.motivationText.isBlank()) View.GONE else View.VISIBLE
            tvMockTopTitle.text = sampleEv.title
            tvMockTopTitle.visibility = if (draftAlarm.titleInsideCardOnly) View.GONE else View.VISIBLE
            tvMockWarning.text = draftAlarm.warningText.ifBlank { AlarmCustomizeConfig.DEFAULT_WARNING }
            tvMockHoldText.text = draftAlarm.holdStartText
            tvMockHoldText.visibility = if (draftAlarm.holdStartText.isBlank()) View.GONE else View.VISIBLE
            mockSnoozeTrack.configure(draftAlarm.snoozeMinutes, randomizePattern = false)

            val isNone = draftAlarm.descriptionMode == AlarmCustomizeConfig.DESC_NONE
            val isHalf = draftAlarm.descriptionMode == AlarmCustomizeConfig.DESC_HALF
            tvMockExpand.visibility = if (isHalf) View.VISIBLE else View.GONE
            tvMockExpand.text = if (mockExpanded) "▲" else "▼"

            mockAlarmCard.bind(
                title = sampleEv.title,
                description = sampleEv.description.ifBlank { "Menyelesaikan fokus utama hari ini sesuai jadwal." },
                duration = NotificationHelper.formatDurationShort(sampleEv.startMillis, sampleEv.endMillis),
                subTime = "mulai",
                style = sampleStyle,
                cardStatus = ScheduleCardView.CardStatus.CURRENT,
                timeRange = NotificationHelper.formatCompactTimeRange(sampleEv.startMillis, sampleEv.endMillis),
                atCenterLayer = true,
                maxDescLines = if (isHalf && !mockExpanded) 2 else 6,
                hideDescriptionOverride = isNone,
                compactAlarm = true,
                extraBottomDp = if (isHalf) 18f else 0f
            )
        }

        tvMockExpand.setOnClickListener {
            mockExpanded = !mockExpanded
            updateAlarmMockup()
            if (!MotionUtils.isReducedMotion(context)) {
                mockCardWrapper.pivotX = mockCardWrapper.width.toFloat()
                mockCardWrapper.pivotY = mockCardWrapper.height.toFloat()
                mockCardWrapper.scaleY = 0.94f
                mockCardWrapper.animate().scaleY(1f).setDuration(200L).setInterpolator(MotionUtils.EASE_OUT).start()
            }
        }

        descDropdownBtn.setOnClickListener {
            MotionUtils.showOriginDropdown(descDropdownBtn, descOptions, currentDescIdx()) { pos ->
                val newMode = when (pos) {
                    0 -> AlarmCustomizeConfig.DESC_NONE
                    2 -> AlarmCustomizeConfig.DESC_FULL
                    else -> AlarmCustomizeConfig.DESC_HALF
                }
                tvDescSelected.text = descOptions[pos]
                if (newMode != draftAlarm.descriptionMode) {
                    draftAlarm = draftAlarm.copy(descriptionMode = newMode)
                    hasUnsavedChanges = true
                    mockExpanded = false
                    updateAlarmMockup()
                }
            }
        }

        swTitleInCard.setOnCheckedChangeListener { _, checked ->
            if (!suppressAlarmText && checked != draftAlarm.titleInsideCardOnly) {
                draftAlarm = draftAlarm.copy(titleInsideCardOnly = checked)
                hasUnsavedChanges = true
                updateAlarmMockup()
            }
        }

        etSnooze.addTextChangedListener(simpleTextWatcher { txt ->
            if (suppressAlarmText) return@simpleTextWatcher
            val mins = txt.toIntOrNull()?.coerceIn(1, 60) ?: 5
            if (mins != draftAlarm.snoozeMinutes) {
                draftAlarm = draftAlarm.copy(snoozeMinutes = mins)
                hasUnsavedChanges = true
                updateAlarmMockup()
            }
        })
        etWarning.addTextChangedListener(simpleTextWatcher { txt ->
            if (suppressAlarmText) return@simpleTextWatcher
            if (txt != draftAlarm.warningText) {
                draftAlarm = draftAlarm.copy(warningText = txt)
                hasUnsavedChanges = true
                updateAlarmMockup()
            }
        })
        etHoldText.addTextChangedListener(simpleTextWatcher { txt ->
            if (suppressAlarmText) return@simpleTextWatcher
            if (txt != draftAlarm.holdStartText) {
                draftAlarm = draftAlarm.copy(holdStartText = txt)
                hasUnsavedChanges = true
                updateAlarmMockup()
            }
        })
        etMotivation.addTextChangedListener(simpleTextWatcher { txt ->
            if (suppressAlarmText) return@simpleTextWatcher
            if (txt != draftAlarm.motivationText) {
                draftAlarm = draftAlarm.copy(motivationText = txt)
                hasUnsavedChanges = true
                updateAlarmMockup()
            }
        })

        refreshAlarmPageBoundData = {
            suppressAlarmText = true
            tvDescSelected.text = descOptions[currentDescIdx()]
            swTitleInCard.isChecked = draftAlarm.titleInsideCardOnly
            if (etSnooze.text.toString() != draftAlarm.snoozeMinutes.toString()) etSnooze.setText(draftAlarm.snoozeMinutes.toString())
            if (etWarning.text.toString() != draftAlarm.warningText) etWarning.setText(draftAlarm.warningText)
            if (etHoldText.text.toString() != draftAlarm.holdStartText) etHoldText.setText(draftAlarm.holdStartText)
            if (etMotivation.text.toString() != draftAlarm.motivationText) etMotivation.setText(draftAlarm.motivationText)
            suppressAlarmText = false
            mockExpanded = false
            updateAlarmMockup()
        }

        return root
    }

    // =========================================================================
    // LIGHTWEIGHT 5-ROW WHEEL PICKER RECYCLERVIEW ADAPTER (60 FPS!)
    // =========================================================================
    private inner class WheelScheduleAdapter(
        private val rowHeightPx: Int,
        private val onRowTap: (Int) -> Unit
    ) : RecyclerView.Adapter<WheelScheduleAdapter.RowVH>() {

        private var items: List<CalendarEvent> = emptyList()

        fun submit(newItems: List<CalendarEvent>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RowVH {
            val tv = TextView(parent.context).apply {
                gravity = Gravity.CENTER_VERTICAL
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(colTextSecondary)
                setPadding(dp(34), 0, dp(14), 0) // Leaves clean space for locked ▷ arrow on left!
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    rowHeightPx
                )
            }
            return RowVH(tv)
        }

        override fun onBindViewHolder(holder: RowVH, position: Int) {
            val ev = items[position]
            holder.tv.text = ev.title
            holder.tv.setOnClickListener {
                val adapterPos = holder.bindingAdapterPosition
                if (adapterPos != RecyclerView.NO_POSITION) {
                    onRowTap(adapterPos)
                }
            }
        }

        inner class RowVH(val tv: TextView) : RecyclerView.ViewHolder(tv)
    }

    // =========================================================================
    // SLIDER CONTROL WRAPPER (In-Place Reusable without Rebuilding Views)
    // =========================================================================
    private inner class SliderControl(
        label: String,
        private val min: Int,
        private val max: Int,
        private val suffix: String,
        onChanged: (Int) -> Unit
    ) {
        private val tvVal: TextView
        private val seekBar: SeekBar
        val view: LinearLayout

        init {
            view = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(10)
                }
            }
            val topRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            topRow.addView(TextView(context).apply {
                text = label
                setTextColor(colTextPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            tvVal = TextView(context).apply {
                text = "$min$suffix"
                fontFeatureSettings = "tnum"
                setTextColor(colGold)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTypeface(null, Typeface.BOLD)
            }
            topRow.addView(tvVal)
            view.addView(topRow)

            seekBar = SeekBar(context).apply {
                this.max = this@SliderControl.max - this@SliderControl.min
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        val v = this@SliderControl.min + p
                        tvVal.text = "$v$suffix"
                        if (fromUser) onChanged(v)
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            }
            view.addView(seekBar)
        }

        fun setValue(v: Int) {
            val clamped = v.coerceIn(min, max)
            seekBar.progress = clamped - min
            tvVal.text = "$clamped$suffix"
        }
    }

    // =========================================================================
    // D-PAD MANUAL 3x3 ALA STIK PS (100% Simetris, Judul "Manual" & ▷ Utuh)
    // =========================================================================
    private fun buildPsStyleDpad(
        onUp: () -> Unit,
        onDown: () -> Unit,
        onLeft: () -> Unit,
        onRight: () -> Unit
    ): View {
        val cellSize = dp(32)
        val cellGap = dp(4)

        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(dp(112), ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        col.addView(TextView(context).apply {
            text = "Manual"
            gravity = Gravity.CENTER
            maxLines = 1
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
        })

        val row1 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        row1.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(cellSize, cellSize).apply { marginEnd = cellGap } })
        row1.addView(makeDpadBtn("△", cellSize, onUp).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = cellGap })
        row1.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(cellSize, cellSize) })
        col.addView(row1)

        val row2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = cellGap; bottomMargin = cellGap
            }
        }
        row2.addView(makeDpadBtn("◁", cellSize, onLeft).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = cellGap })
        val centerHub = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(cellSize, cellSize).apply { marginEnd = cellGap }
        }
        centerHub.addView(View(context).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(colSteel) }
            layoutParams = FrameLayout.LayoutParams(dp(8), dp(8), Gravity.CENTER)
        })
        row2.addView(centerHub)
        row2.addView(makeDpadBtn("▷", cellSize, onRight))
        col.addView(row2)

        val row3 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        row3.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(cellSize, cellSize).apply { marginEnd = cellGap } })
        row3.addView(makeDpadBtn("▽", cellSize, onDown).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = cellGap })
        row3.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(cellSize, cellSize) })
        col.addView(row3)

        return col
    }

    private fun makeDpadBtn(symbol: String, sizePx: Int, onClick: () -> Unit): TextView {
        val btn = TextView(context).apply {
            text = symbol
            gravity = Gravity.CENTER
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            background = GradientDrawable().apply {
                setColor(colElevated)
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), colHairline)
            }
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
            setOnClickListener { onClick() }
        }
        MotionUtils.attachPressSpring(btn)
        return btn
    }

    // =========================================================================
    // SHARED UI HELPERS
    // =========================================================================
    private fun surfaceGroupBg(): GradientDrawable = GradientDrawable().apply {
        setColor(colSurface)
        cornerRadius = dp(16).toFloat()
    }

    private fun makeOptionGroup(topMarginDp: Int): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = surfaceGroupBg()
        setPadding(dp(16), dp(14), dp(16), dp(16))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(topMarginDp)
        }
    }

    private fun makeSubtleHairline(): View = View(context).apply {
        setBackgroundColor(colHairline)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
            topMargin = dp(12)
            bottomMargin = dp(10)
        }
    }

    private fun makeGroupTitle(title: String): TextView = TextView(context).apply {
        text = title
        setTextColor(colTextPrimary)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        setTypeface(null, Typeface.BOLD)
        setPadding(0, 0, 0, dp(4))
    }

    private fun makeSmallLabel(title: String): TextView = TextView(context).apply {
        text = title
        setTextColor(colTextSecondary)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
    }

    private fun buildStepStepperRow(
        label: String,
        initialVal: Int,
        minVal: Int,
        maxVal: Int,
        onChange: (Int) -> Unit
    ): View {
        var value = initialVal
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
            }
        }
        row.addView(TextView(context).apply {
            text = label
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            layoutParams = LinearLayout.LayoutParams(dp(50), ViewGroup.LayoutParams.WRAP_CONTENT)
        })

        val tvVal = TextView(context).apply {
            text = value.toString()
            fontFeatureSettings = "tnum"
            gravity = Gravity.CENTER
            setTextColor(colGold)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(dp(34), ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        fun applyDelta(delta: Int) {
            val next = (value + delta).coerceIn(minVal, maxVal)
            if (next != value) {
                value = next
                tvVal.text = value.toString()
                onChange(value)
            }
        }

        row.addView(makeStepBtn("-10") { applyDelta(-10) })
        row.addView(makeStepBtn("-5") { applyDelta(-5) })
        row.addView(makeStepBtn("▽") { applyDelta(-1) })
        row.addView(tvVal)
        row.addView(makeStepBtn("△") { applyDelta(1) })
        row.addView(makeStepBtn("+5") { applyDelta(5) })
        row.addView(makeStepBtn("+10") { applyDelta(10) })
        return row
    }

    private fun makeStepBtn(txt: String, onClick: () -> Unit): View {
        val btn = TextView(context).apply {
            text = txt
            fontFeatureSettings = "tnum"
            gravity = Gravity.CENTER
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(dp(4), dp(8), dp(4), dp(8))
            background = GradientDrawable().apply {
                setColor(colElevated)
                cornerRadius = dp(8).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(4)
            }
            setOnClickListener { onClick() }
        }
        MotionUtils.attachPressSpring(btn)
        return btn
    }

    private fun buildColorSwatches(
        selectedColor: Int,
        palette: IntArray = swatchColors,
        onPick: (Int) -> Unit
    ): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, dp(4))
        }
        palette.forEach { col ->
            val selected = col == selectedColor
            val dot = View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(col)
                    if (selected) setStroke(dp(3), colGold) else setStroke(dp(1), colHairline)
                }
                layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply {
                    marginEnd = dp(10)
                }
                setOnClickListener { onPick(col) }
            }
            MotionUtils.attachPressSpring(dot)
            row.addView(dot)
        }
        return HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        }
    }

    private fun makeMiniChip(label: String, active: Boolean, onClick: () -> Unit): View {
        val chip = TextView(context).apply {
            text = label
            setTextColor(if (active) colTextPrimary else colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                setColor(if (active) colRoyal else colElevated)
                cornerRadius = dp(999).toFloat()
                if (active) setStroke(dp(1), colBlueAccent)
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            }
            setOnClickListener { onClick() }
        }
        MotionUtils.attachPressSpring(chip)
        return chip
    }

    private fun createGoldSaveButton(onClick: () -> Unit): MaterialButton {
        val btn = MaterialButton(context).apply {
            text = "Save"
            isAllCaps = false
            insetTop = 0
            insetBottom = 0
            setTextColor(colOnGold)
            setBackgroundColor(colGold)
            cornerRadius = dp(12)
            setTypeface(null, Typeface.BOLD)
            setOnClickListener { onClick() }
        }
        MotionUtils.attachPressSpring(btn)
        return btn
    }

    private fun createSecondaryButton(label: String, onClick: () -> Unit): MaterialButton {
        val btn = MaterialButton(context).apply {
            text = label
            isAllCaps = false
            insetTop = 0
            insetBottom = 0
            setTextColor(colTextPrimary)
            setBackgroundColor(colElevated)
            cornerRadius = dp(12)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setOnClickListener { onClick() }
        }
        MotionUtils.attachPressSpring(btn)
        return btn
    }

    private fun simpleTextWatcher(onText: (String) -> Unit): TextWatcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        override fun afterTextChanged(s: Editable?) { onText(s?.toString().orEmpty()) }
    }

    private fun formatIndonesianDate(millis: Long): String {
        val locale = Locale("id", "ID")
        val day = SimpleDateFormat("EEEE", locale).format(Date(millis))
            .replaceFirstChar { it.uppercase(locale) }
        val rest = SimpleDateFormat("dd MMMM yyyy", locale).format(Date(millis))
            .uppercase(locale)
        return "$day - $rest"
    }

    private fun findBestInitialIndex(list: List<CalendarEvent>): Int {
        val now = System.currentTimeMillis()
        val active = list.indexOfFirst { it.startMillis <= now && now < it.endMillis }
        if (active >= 0) return active
        val next = list.indexOfFirst { it.startMillis > now }
        return if (next >= 0) next else 0
    }

    private fun defaultPreviewEvents(): List<CalendarEvent> {
        val now = System.currentTimeMillis()
        return listOf(
            CalendarEvent(1L, "🟣 Deep Work Kotlin", "Fokus membangun fitur inti MarginTime v2.2 dengan tinggi kartu otomatis dan jam jadwal rapi.", now, now + 45 * 60_000L, "sample_1"),
            CalendarEvent(2L, "🟢 Review & Refactor", "Audit performa 60 FPS dan sinkronisasi iCal 3 minggu.", now + 90 * 60_000L, now + 135 * 60_000L, "sample_2"),
            CalendarEvent(3L, "🔵 Riset Arsitektur", "Persiapan sprint dan dokumentasi rilis v2.2.", now + 180 * 60_000L, now + 240 * 60_000L, "sample_3")
        )
    }
}
