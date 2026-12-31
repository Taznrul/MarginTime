package com.margintime.app

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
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
import com.google.android.material.button.MaterialButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Mengelola seluruh halaman CUSTOMIZE v2.1 (3 Sub-Menu) dengan 60-30-10 Midnight Royal Blue,
 * 7 Aturan "Garis Dikit, Panel Lega", dan 5 Aturan Motion Premium:
 * 1. CARD: Top sticky lebih lega + preview tinggi dinamis + Auto Hide/Show COLOUR vs GRADIENT
 * 2. PIL & MarginBar: Tab Pill Glide + D-Pad Manual 3x3 ala stik PS (anti-terpotong)
 * 3. ALARM: Preview HP vertikal 9:16 + Hold Mulai 2 detik (gradasi hijau + teks kustom) + Tunda merah kontras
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

    private var draftCard = CardStyleConfig()
    private var draftPill = PillStyleConfig()
    private var draftBar = MarginBarStyleConfig()
    private var draftAlarm = AlarmCustomizeConfig()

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
    private val colHairline = Color.argb(18, 239, 244, 255) // ~7% opacity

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

    fun showSubTab(subTab: AuroraNavView.CustomizeSubTab, events: List<CalendarEvent>) {
        currentSubTab = subTab
        scheduleList = events.ifEmpty { defaultPreviewEvents() }
        if (selectedEventIdx !in scheduleList.indices) {
            selectedEventIdx = 0
        }
        reloadDraftsFromPrefs()
        renderCurrentSubTab()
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
        onSaved()
        Toast.makeText(context, "Perubahan disimpan. Logo ↻ muncul di Home.", Toast.LENGTH_SHORT).show()
    }

    fun discardCurrentDraft() {
        reloadDraftsFromPrefs()
        renderCurrentSubTab()
    }

    private fun renderCurrentSubTab() {
        container.removeAllViews()
        val view = when (currentSubTab) {
            AuroraNavView.CustomizeSubTab.CARD -> buildCardPage()
            AuroraNavView.CustomizeSubTab.PIL_MARGINBAR -> buildPilMarginBarPage()
            AuroraNavView.CustomizeSubTab.ALARM -> buildAlarmPage()
        }
        container.addView(view)
    }

    // =========================================================================
    // 1. SUB-MENU: CARD (Sticky Atas Lebih Lega + Tinggi Dinamis + Hide/Show Mode Warna)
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

        val currentEv = scheduleList[selectedEventIdx]

        // Header Aurora Royal Blue (fades to 0% alpha) + Dynamic Date
        val header = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64))
            setBackgroundResource(R.drawable.bg_aurora_blue_top)
        }
        val tvDate = TextView(context).apply {
            text = formatIndonesianDate(currentEv.startMillis)
            fontFeatureSettings = "tnum"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(null, Typeface.BOLD)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
            ).apply { bottomMargin = dp(8) }
        }
        header.addView(tvDate)
        root.addView(header)

        // Sticky Compact Schedule Picker (0 garis vertikal, border hanya untuk terpilih)
        val pickerCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = surfaceGroupBg()
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(104)).apply {
                setMargins(dp(16), dp(6), dp(16), dp(10))
            }
        }
        val pickerScroll = ScrollView(context).apply {
            configureAutoHideScrollbar(this)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val pickerList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        pickerScroll.addView(pickerList)
        pickerCard.addView(pickerScroll)
        root.addView(pickerCard)

        // Sticky Live Preview Card (Dynamic Height mengikuti aturan kartu tengah Home, scrollable bila deskripsi super panjang)
        val previewScrollWrap = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(200)).apply {
                setMargins(dp(8), 0, dp(8), dp(10))
            }
        }
        val previewCard = ScheduleCardView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        previewScrollWrap.addView(previewCard)
        root.addView(previewScrollWrap)

        // Gold Save Button (ruang lega sebelum panel setting bawah!)
        val btnSave = createGoldSaveButton { saveCurrentDraft() }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply {
                setMargins(dp(16), 0, dp(16), dp(16))
            }
        }
        root.addView(btnSave)

        fun updateCardPreview() {
            val ev = scheduleList[selectedEventIdx]
            tvDate.text = formatIndonesianDate(ev.startMillis)
            previewCard.bind(
                title = ev.title,
                description = ev.description,
                duration = NotificationHelper.formatDurationShort(ev.startMillis, ev.endMillis),
                subTime = "next: -28m",
                style = draftCard,
                cardStatus = ScheduleCardView.CardStatus.CURRENT,
                ambientGlow = true
            )
        }

        fun renderPickerRows() {
            pickerList.removeAllViews()
            scheduleList.forEachIndexed { idx, ev ->
                val isSelected = idx == selectedEventIdx
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(10), dp(7), dp(10), dp(7))
                    if (isSelected) {
                        background = GradientDrawable().apply {
                            setColor(colElevated)
                            cornerRadius = dp(10).toFloat()
                            setStroke(dp(1), colBlueAccent) // Border tegas HANYA untuk terpilih
                        }
                    }
                    setOnClickListener {
                        if (idx == selectedEventIdx) return@setOnClickListener
                        onRequestSubTabSwitchGuard {
                            selectedEventIdx = idx
                            draftCard = MarginPrefs.getCardStyleForEvent(context, scheduleList[idx])
                            hasUnsavedChanges = false
                            renderCurrentSubTab()
                        }
                    }
                }
                MotionUtils.attachPressSpring(row)
                row.addView(TextView(context).apply {
                    text = if (isSelected) "▷" else " "
                    setTextColor(colGold)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTypeface(null, Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(dp(18), ViewGroup.LayoutParams.WRAP_CONTENT)
                })
                row.addView(TextView(context).apply {
                    text = ev.title
                    setTextColor(if (isSelected) colTextPrimary else colTextSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setTypeface(null, if (isSelected) Typeface.BOLD else Typeface.NORMAL)
                    maxLines = 1
                })
                pickerList.addView(row)
            }
        }

        renderPickerRows()
        updateCardPreview()

        // Scrollable Options Panel (7 Rules: 24dp group gap, surface stepping, 0 hard borders)
        val optionsScroll = ScrollView(context).apply {
            configureAutoHideScrollbar(this)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val opts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(36))
        }
        optionsScroll.addView(opts)
        root.addView(optionsScroll)

        val staggerGroups = mutableListOf<View>()

        // Group 1: Mode Warna (Auto Hide/Show COLOUR vs GRADIENT!)
        val colorGroup = makeOptionGroup(topMarginDp = 4)
        val modeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val cbFlat = CheckBox(context).apply {
            text = "COLOUR (1 Warna)"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            isChecked = draftCard.colorMode == CardStyleConfig.MODE_FLAT
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val cbGrad = CheckBox(context).apply {
            text = "GRADIENT (2 Warna)"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            isChecked = draftCard.colorMode == CardStyleConfig.MODE_GRADIENT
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
        flatBox.addView(buildColorSwatches(draftCard.flatColor) { picked ->
            draftCard = draftCard.copy(flatColor = picked, colorMode = CardStyleConfig.MODE_FLAT)
            hasUnsavedChanges = true
            updateCardPreview()
        })
        flatBox.addView(createSecondaryButton("Auto-Color (Ikuti Emoji / Grup)") {
            val ev = scheduleList[selectedEventIdx]
            draftCard = draftCard.copy(
                colorMode = CardStyleConfig.MODE_FLAT,
                flatColor = MarginPrefs.autoFlatColorForTitle(ev.title)
            )
            hasUnsavedChanges = true
            renderCurrentSubTab()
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
        val gradNames = listOf("0° Horiz", "90° Vert", "45° Diag", "135° Diag", "Radial")
        val gradTemplateRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, dp(4))
        }
        gradNames.forEachIndexed { i, label ->
            gradTemplateRow.addView(makeMiniChip(label, draftCard.gradStyle == i) {
                draftCard = draftCard.copy(gradStyle = i, colorMode = CardStyleConfig.MODE_GRADIENT)
                hasUnsavedChanges = true
                renderCurrentSubTab()
            })
        }
        gradBox.addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(gradTemplateRow)
        })
        gradBox.addView(makeSmallLabel("Color 1").apply { setPadding(0, dp(10), 0, 0) })
        gradBox.addView(buildColorSwatches(draftCard.gradColor1) { picked ->
            draftCard = draftCard.copy(gradColor1 = picked, colorMode = CardStyleConfig.MODE_GRADIENT)
            hasUnsavedChanges = true
            updateCardPreview()
        })
        gradBox.addView(makeSmallLabel("Color 2").apply { setPadding(0, dp(10), 0, 0) })
        gradBox.addView(buildColorSwatches(draftCard.gradColor2) { picked ->
            draftCard = draftCard.copy(gradColor2 = picked, colorMode = CardStyleConfig.MODE_GRADIENT)
            hasUnsavedChanges = true
            updateCardPreview()
        })
        colorGroup.addView(gradBox)

        // v2.1 Auto Hide/Show COLOUR vs GRADIENT (hemat ruang dengan transisi halus!)
        fun applyExclusiveModeVisibility(animate: Boolean) {
            val isFlat = draftCard.colorMode == CardStyleConfig.MODE_FLAT
            cbFlat.isChecked = isFlat
            cbGrad.isChecked = !isFlat
            val showView = if (isFlat) flatBox else gradBox
            val hideView = if (isFlat) gradBox else flatBox

            if (!animate || MotionUtils.isReducedMotion(context)) {
                hideView.visibility = View.GONE
                hideView.alpha = 1f
                showView.visibility = View.VISIBLE
                showView.alpha = 1f
                showView.translationY = 0f
                return
            }

            if (hideView.visibility == View.VISIBLE) {
                hideView.animate()
                    .alpha(0f)
                    .setDuration(150L)
                    .setInterpolator(MotionUtils.EASE_IN)
                    .withEndAction { hideView.visibility = View.GONE }
                    .start()
            } else {
                hideView.visibility = View.GONE
            }

            showView.visibility = View.VISIBLE
            showView.alpha = 0f
            showView.translationY = dp(8).toFloat()
            showView.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(220L)
                .setInterpolator(MotionUtils.EASE_OUT)
                .start()
        }
        applyExclusiveModeVisibility(animate = false)

        cbFlat.setOnClickListener {
            draftCard = draftCard.copy(colorMode = CardStyleConfig.MODE_FLAT)
            hasUnsavedChanges = true
            applyExclusiveModeVisibility(animate = true)
            updateCardPreview()
        }
        cbGrad.setOnClickListener {
            draftCard = draftCard.copy(colorMode = CardStyleConfig.MODE_GRADIENT)
            hasUnsavedChanges = true
            applyExclusiveModeVisibility(animate = true)
            updateCardPreview()
        }

        opts.addView(colorGroup)
        staggerGroups.add(colorGroup)

        // Group 2: Transparansi & Efek Glass 3D
        val surfaceGroup = makeOptionGroup(topMarginDp = 24)
        surfaceGroup.addView(buildSliderRow("Transparency", draftCard.transparencyPercent, 20, 100, "%") { v ->
            draftCard = draftCard.copy(transparencyPercent = v)
            hasUnsavedChanges = true
            updateCardPreview()
        })
        surfaceGroup.addView(makeSubtleHairline())
        surfaceGroup.addView(CheckBox(context).apply {
            text = "Efek Glass 3D (Bayangan dalam + Pantulan Kaca)"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isChecked = draftCard.glass3d
            setOnCheckedChangeListener { _, checked ->
                draftCard = draftCard.copy(glass3d = checked)
                hasUnsavedChanges = true
                updateCardPreview()
            }
        })
        opts.addView(surfaceGroup)
        staggerGroups.add(surfaceGroup)

        // Group 3: Pengaturan Box Time
        val boxGroup = makeOptionGroup(topMarginDp = 24)
        boxGroup.addView(makeGroupTitle("Pengaturan Box Time"))
        boxGroup.addView(CheckBox(context).apply {
            text = "Tampilkan durasi jadwal (menit/jam)"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isChecked = draftCard.showDuration
            setOnCheckedChangeListener { _, c ->
                draftCard = draftCard.copy(showDuration = c)
                hasUnsavedChanges = true
                updateCardPreview()
            }
        })
        boxGroup.addView(CheckBox(context).apply {
            text = "Tampilkan ikon jam"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isChecked = draftCard.showClockIcon
            setOnCheckedChangeListener { _, c ->
                draftCard = draftCard.copy(showClockIcon = c)
                hasUnsavedChanges = true
                updateCardPreview()
            }
        })
        boxGroup.addView(CheckBox(context).apply {
            text = "Tampilkan hitung mundur jadwal (baris bawah)"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isChecked = draftCard.showNextCountdown
            setOnCheckedChangeListener { _, c ->
                draftCard = draftCard.copy(showNextCountdown = c)
                hasUnsavedChanges = true
                updateCardPreview()
            }
        })
        boxGroup.addView(makeSmallLabel("Warna Font Box Time").apply { setPadding(0, dp(10), 0, 0) })
        boxGroup.addView(buildColorSwatches(draftCard.boxTimeTextColor, intArrayOf(
            Color.parseColor("#EFF4FF"), Color.parseColor("#FFD166"), Color.parseColor("#4F8CFF"),
            Color.parseColor("#22C55E"), Color.parseColor("#F87171")
        )) { c ->
            draftCard = draftCard.copy(boxTimeTextColor = c)
            hasUnsavedChanges = true
            updateCardPreview()
        })
        opts.addView(boxGroup)
        staggerGroups.add(boxGroup)

        // Group 4: Bentuk, Border & Tipografi
        val styleGroup = makeOptionGroup(topMarginDp = 24)
        styleGroup.addView(makeGroupTitle("Bentuk, Border & Tipografi"))
        styleGroup.addView(buildSliderRow("Corner Radius", draftCard.cornerRadiusDp, 4, 32, "dp") { v ->
            draftCard = draftCard.copy(cornerRadiusDp = v)
            hasUnsavedChanges = true
            updateCardPreview()
        })
        styleGroup.addView(buildSliderRow("Ketebalan Border", draftCard.borderWidthDp, 0, 4, "dp") { v ->
            draftCard = draftCard.copy(borderWidthDp = v)
            hasUnsavedChanges = true
            updateCardPreview()
        })
        styleGroup.addView(makeSmallLabel("Warna Border / Glow").apply { setPadding(0, dp(10), 0, 0) })
        styleGroup.addView(buildColorSwatches(draftCard.borderColor) { c ->
            draftCard = draftCard.copy(borderColor = c)
            hasUnsavedChanges = true
            updateCardPreview()
        })
        styleGroup.addView(makeSmallLabel("Warna Teks Kartu").apply { setPadding(0, dp(12), 0, dp(6)) })
        val textModeRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            CardStyleConfig.TEXT_AUTO to "Auto-Kontras",
            CardStyleConfig.TEXT_WHITE to "Putih",
            CardStyleConfig.TEXT_BLACK to "Hitam"
        ).forEach { (mode, lbl) ->
            textModeRow.addView(makeMiniChip(lbl, draftCard.textColorMode == mode) {
                draftCard = draftCard.copy(textColorMode = mode)
                hasUnsavedChanges = true
                renderCurrentSubTab()
            })
        }
        styleGroup.addView(textModeRow)

        styleGroup.addView(makeSmallLabel("Ukuran Font").apply { setPadding(0, dp(12), 0, dp(6)) })
        val fontRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            CardStyleConfig.FONT_SMALL to "Kecil",
            CardStyleConfig.FONT_NORMAL to "Normal",
            CardStyleConfig.FONT_LARGE to "Besar"
        ).forEach { (mode, lbl) ->
            fontRow.addView(makeMiniChip(lbl, draftCard.fontSizeMode == mode) {
                draftCard = draftCard.copy(fontSizeMode = mode)
                hasUnsavedChanges = true
                renderCurrentSubTab()
            })
        }
        styleGroup.addView(fontRow)

        styleGroup.addView(makeSubtleHairline())
        styleGroup.addView(CheckBox(context).apply {
            text = "Tampilkan Deskripsi di Kartu Home"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isChecked = draftCard.showDescription
            setOnCheckedChangeListener { _, c ->
                draftCard = draftCard.copy(showDescription = c)
                hasUnsavedChanges = true
                updateCardPreview()
            }
        })
        opts.addView(styleGroup)
        staggerGroups.add(styleGroup)

        // Group 5: Aksi Cepat
        val actionsGroup = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(24)
            }
        }
        actionsGroup.addView(createSecondaryButton("Terapkan ke Semua Jadwal dengan Judul Ini") {
            val ev = scheduleList[selectedEventIdx]
            MarginPrefs.saveCardStyleForEvent(context, ev, draftCard, applyToSimilarTitles = true)
            hasUnsavedChanges = false
            onSaved()
            Toast.makeText(context, "Gaya diterapkan ke semua jadwal \"${ev.title}\".", Toast.LENGTH_SHORT).show()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44))
        })
        actionsGroup.addView(createSecondaryButton("Reset Kartu ke Default") {
            val ev = scheduleList[selectedEventIdx]
            MarginPrefs.resetCardStyleForEvent(context, ev)
            draftCard = MarginPrefs.getCardStyleForEvent(context, ev)
            hasUnsavedChanges = false
            onSaved()
            renderCurrentSubTab()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply {
                topMargin = dp(10)
            }
        })
        opts.addView(actionsGroup)
        staggerGroups.add(actionsGroup)

        MotionUtils.animateStaggerIn(staggerGroups)
        return root
    }

    // =========================================================================
    // 2. SUB-MENU: PIL & MarginBar (Tab Pill Glide + D-Pad 3x3 ala Stik PS)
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

        // Tab Pill Glide Segmented Toggle (PIL | MarginBar)
        val tabToggle = TabPillGlideView(context).apply {
            configure(listOf("PIL", "MarginBar"), currentPilOrBar, TabPillGlideView.ThemeStyle.ROYAL_BLUE)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply {
                setMargins(dp(64), 0, dp(16), 0)
            }
        }
        root.addView(tabToggle)

        val previewLabel = TextView(context).apply {
            text = if (currentPilOrBar == 0) "Preview PIL" else "Preview MarginBar"
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(10)
            }
        }
        root.addView(previewLabel)

        val previewBox = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(192))
        }
        val bezelView = PhoneBezelPreviewView(context).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        previewBox.addView(bezelView)

        val btnSave = createGoldSaveButton { saveCurrentDraft() }.apply {
            layoutParams = FrameLayout.LayoutParams(dp(124), dp(40), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = dp(6)
            }
        }
        previewBox.addView(btnSave)
        root.addView(previewBox)

        val sampleEv = scheduleList.firstOrNull() ?: defaultPreviewEvents().first()
        val cardColor = MarginPrefs.getCardStyleForEvent(context, sampleEv).flatColor

        fun updateBezel() {
            if (currentPilOrBar == 0) {
                bezelView.setPillPreview(draftPill, cardColor, sampleEv.title)
            } else {
                bezelView.setMarginBarPreview(draftBar, cardColor, sampleEv.title)
            }
        }

        val scroll = ScrollView(context).apply {
            configureAutoHideScrollbar(this)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val opts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(36))
        }
        scroll.addView(opts)
        root.addView(scroll)

        fun populatePilOrBarOptions() {
            opts.removeAllViews()
            previewLabel.text = if (currentPilOrBar == 0) "Preview PIL" else "Preview MarginBar"
            updateBezel()

            val groups = mutableListOf<View>()

            if (currentPilOrBar == 0) {
                // #PIL Group 1: Position + PS-Style 3x3 D-Pad Manual
                val posGroup = makeOptionGroup(topMarginDp = 4)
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

                // 3x3 PlayStation-Style D-Pad (fixed safe width, never clips "Manual" or ▷!)
                posAndManual.addView(buildPsStyleDpad(
                    onUp = { draftPill = draftPill.copy(offsetY = (draftPill.offsetY - 4).coerceAtLeast(-40)); hasUnsavedChanges = true; updateBezel() },
                    onDown = { draftPill = draftPill.copy(offsetY = (draftPill.offsetY + 4).coerceAtMost(120)); hasUnsavedChanges = true; updateBezel() },
                    onLeft = { draftPill = draftPill.copy(offsetX = (draftPill.offsetX - 6).coerceAtLeast(-100)); hasUnsavedChanges = true; updateBezel() },
                    onRight = { draftPill = draftPill.copy(offsetX = (draftPill.offsetX + 6).coerceAtMost(100)); hasUnsavedChanges = true; updateBezel() }
                ))
                posGroup.addView(posAndManual)
                opts.addView(posGroup)
                groups.add(posGroup)

                // Group 2: Width & Length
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

                // Group 3: Warna PIL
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

                // Group 4: Konten & Gaya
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
                detailGroup.addView(buildSliderRow("Transparansi PIL", draftPill.transparencyPercent, 30, 100, "%") { v ->
                    draftPill = draftPill.copy(transparencyPercent = v); hasUnsavedChanges = true; updateBezel()
                })
                detailGroup.addView(buildSliderRow("Corner Radius", draftPill.cornerRadiusDp, 4, 36, "dp") { v ->
                    draftPill = draftPill.copy(cornerRadiusDp = v); hasUnsavedChanges = true; updateBezel()
                })
                detailGroup.addView(buildSliderRow("Ukuran Font", draftPill.fontSizeSp, 9, 15, "sp") { v ->
                    draftPill = draftPill.copy(fontSizeSp = v); hasUnsavedChanges = true; updateBezel()
                })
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
                // #MARGINBAR Group 1: Model + PS-Style 3x3 D-Pad Manual
                val modelGroup = makeOptionGroup(topMarginDp = 4)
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

                // Exact same 3x3 PlayStation-Style D-Pad Manual
                modelAndManual.addView(buildPsStyleDpad(
                    onUp = { draftBar = draftBar.copy(offsetY = (draftBar.offsetY + 4).coerceAtMost(100)); hasUnsavedChanges = true; updateBezel() },
                    onDown = { draftBar = draftBar.copy(offsetY = (draftBar.offsetY - 4).coerceAtLeast(-20)); hasUnsavedChanges = true; updateBezel() },
                    onLeft = { draftBar = draftBar.copy(offsetX = (draftBar.offsetX - 6).coerceAtLeast(-100)); hasUnsavedChanges = true; updateBezel() },
                    onRight = { draftBar = draftBar.copy(offsetX = (draftBar.offsetX + 6).coerceAtMost(100)); hasUnsavedChanges = true; updateBezel() }
                ))
                modelGroup.addView(modelAndManual)
                opts.addView(modelGroup)
                groups.add(modelGroup)

                // Group 2: Width & Length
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

                // Group 3: Warna MarginBar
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

                // Group 4: Konten Teks & Gaya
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
                detailGroup.addView(buildSliderRow("Transparansi (88% AMOLED / 100% Solid)", draftBar.transparencyPercent, 40, 100, "%") { v ->
                    draftBar = draftBar.copy(transparencyPercent = v); hasUnsavedChanges = true; updateBezel()
                })
                detailGroup.addView(buildSliderRow("Corner Radius (Mode Floating)", draftBar.cornerRadiusDp, 0, 30, "dp") { v ->
                    draftBar = draftBar.copy(cornerRadiusDp = v); hasUnsavedChanges = true; updateBezel()
                })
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

        // Keep TabPillGlideView alive across tab switches so its elastic glide animation completes smoothly!
        tabToggle.onTabSelected = { newIdx ->
            if (newIdx != currentPilOrBar) {
                if (hasUnsavedChanges) {
                    // Revert pill visually until user resolves unsaved guard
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

        populatePilOrBarOptions()
        return root
    }

    // =========================================================================
    // 3. SUB-MENU: ALARM (Bingkai HP Vertikal 9:16 + Hold 2d Hijau + Tunda Merah)
    // =========================================================================
    private fun buildAlarmPage(): View {
        val outerScroll = ScrollView(context).apply {
            configureAutoHideScrollbar(this)
            clipChildren = false
            clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(16), dp(14), dp(16), dp(36))
        }
        outerScroll.addView(root)

        val badge = TextView(context).apply {
            text = "ALARM"
            gravity = Gravity.CENTER
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTypeface(null, Typeface.BOLD)
            letterSpacing = 0.08f
            setPadding(dp(22), dp(6), dp(22), dp(6))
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
            text = "Preview Alarm — Tahan Mulai (2 detik) atau geser lingkaran merah Tunda"
            gravity = Gravity.CENTER
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
                bottomMargin = dp(12)
            }
        })

        // Realistic Vertical 9:16 Phone Mockup (198dp x 352dp = exact 9:16!)
        val mockupFrame = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#050810"))
                cornerRadius = dp(26).toFloat()
                setStroke(dp(3), colSteel)
            }
            layoutParams = LinearLayout.LayoutParams(dp(198), dp(352)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
            clipToOutline = true
            elevation = dp(8).toFloat()
        }

        val mockInner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(12), dp(18), dp(12), dp(14))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        // Top notch pill inside 9:16 frame
        mockInner.addView(View(context).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#13203A"))
                cornerRadius = dp(99).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(6)).apply { bottomMargin = dp(12) }
        })

        val mockTopGroup = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        mockTopGroup.addView(ImageView(context).apply {
            setImageResource(android.R.drawable.ic_lock_idle_alarm)
            setColorFilter(colGold)
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26))
        })
        mockTopGroup.addView(TextView(context).apply {
            text = "09:00 - 10:30"
            fontFeatureSettings = "tnum"
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(4), 0, 0)
        })
        val tvMockMotivation = TextView(context).apply {
            setTextColor(Color.parseColor("#4ADE80"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            gravity = Gravity.CENTER
            maxLines = 2
            setPadding(0, dp(3), 0, 0)
        }
        mockTopGroup.addView(tvMockMotivation)
        mockInner.addView(mockTopGroup)

        mockInner.addView(TextView(context).apply {
            text = "Deep Work Kotlin"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            maxLines = 2
            setPadding(0, dp(10), 0, dp(8))
        })

        val mockDescBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_alarm_desc_box)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val tvMockDesc = TextView(context).apply {
            text = "Menyelesaikan implementasi MarginTime v2.1, cek performa overlay, dan uji alarm layar penuh tanpa distraksi."
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            maxLines = 2
        }
        var mockExpanded = false
        val tvMockExpand = TextView(context).apply {
            text = "▼"
            setTextColor(colGold)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            gravity = Gravity.END
            setPadding(dp(8), dp(4), dp(2), dp(2))
            setOnClickListener {
                mockExpanded = !mockExpanded
                tvMockDesc.maxLines = if (mockExpanded) 6 else 2
                text = if (mockExpanded) "▲" else "▼"
                if (!MotionUtils.isReducedMotion(context)) {
                    mockDescBox.pivotX = mockDescBox.width.toFloat()
                    mockDescBox.pivotY = mockDescBox.height.toFloat()
                    mockDescBox.scaleY = 0.94f
                    mockDescBox.animate().scaleY(1f).setDuration(200L).setInterpolator(MotionUtils.EASE_OUT).start()
                }
            }
        }
        mockDescBox.addView(tvMockDesc)
        mockDescBox.addView(tvMockExpand)
        mockInner.addView(mockDescBox)

        mockInner.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        })

        // Interactive Hold-to-Confirm 2s Mulai Button inside 9:16 Preview!
        val mockHoldStart = HoldToConfirmButtonView(context).apply {
            compactMode = true
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36))
        }
        mockInner.addView(mockHoldStart)

        // Interactive Blazing-Red Tunda Track inside 9:16 Preview!
        val mockSnoozeTrack = ChallengeSnoozeTrackView(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)).apply {
                topMargin = dp(8)
            }
        }
        mockInner.addView(mockSnoozeTrack)
        mockupFrame.addView(mockInner)

        // Top-Half Deep Red Warning Overlay inside 9:16 Preview (Tunda)
        val mockWarningOverlay = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundResource(R.drawable.bg_alarm_warning_red)
            setPadding(dp(12), dp(26), dp(12), dp(12))
            alpha = 0f
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(176), Gravity.TOP)
        }
        val tvMockWarning = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        mockWarningOverlay.addView(tvMockWarning)
        mockupFrame.addView(mockWarningOverlay)

        // Top-Half Vibrant Green Hold Overlay inside 9:16 Preview (Hold Mulai 2s)
        val mockHoldGreenOverlay = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundResource(R.drawable.bg_alarm_hold_green)
            setPadding(dp(12), dp(26), dp(12), dp(12))
            alpha = 0f
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(176), Gravity.TOP)
        }
        val tvMockHoldText = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        mockHoldGreenOverlay.addView(tvMockHoldText)
        mockupFrame.addView(mockHoldGreenOverlay)

        mockHoldStart.onHoldStateChanged = { holding, _ ->
            if (holding) {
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

        mockSnoozeTrack.onDragStateChanged = { dragging, _ ->
            if (dragging) {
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
        mockSnoozeTrack.onSnoozeCompleted = {
            Toast.makeText(context, "Trek tunda selesai (+${draftAlarm.snoozeMinutes} menit).", Toast.LENGTH_SHORT).show()
            mockSnoozeTrack.configure(draftAlarm.snoozeMinutes, randomizePattern = true)
        }

        fun updateAlarmMockup() {
            tvMockMotivation.text = draftAlarm.motivationText
            tvMockMotivation.visibility = if (draftAlarm.motivationText.isBlank()) View.GONE else View.VISIBLE
            tvMockWarning.text = draftAlarm.warningText.ifBlank { AlarmCustomizeConfig.DEFAULT_WARNING }
            tvMockHoldText.text = draftAlarm.holdStartText
            tvMockHoldText.visibility = if (draftAlarm.holdStartText.isBlank()) View.GONE else View.VISIBLE
            mockSnoozeTrack.configure(draftAlarm.snoozeMinutes, randomizePattern = false)

            when (draftAlarm.descriptionMode) {
                AlarmCustomizeConfig.DESC_NONE -> mockDescBox.visibility = View.GONE
                AlarmCustomizeConfig.DESC_HALF -> {
                    mockDescBox.visibility = View.VISIBLE
                    tvMockDesc.maxLines = 2
                    tvMockExpand.visibility = View.VISIBLE
                }
                else -> {
                    mockDescBox.visibility = View.VISIBLE
                    tvMockDesc.maxLines = 6
                    tvMockExpand.visibility = View.GONE
                }
            }
        }
        updateAlarmMockup()

        root.addView(mockupFrame)

        root.addView(createGoldSaveButton { saveCurrentDraft() }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(148), dp(42)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(14)
                bottomMargin = dp(20)
            }
        })

        // Options Group (7 Rules: Panel Lega + Origin Dropdown + Focus Border Inputs)
        val alarmOptGroup = makeOptionGroup(topMarginDp = 4)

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
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
        }
        val tvDescSelected = TextView(context).apply {
            text = descOptions[currentDescIdx()]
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
                    updateAlarmMockup()
                }
            }
        }
        alarmOptGroup.addView(descDropdownBtn)

        alarmOptGroup.addView(makeSmallLabel("Durasi tunda dalam menit (default 5)").apply { setPadding(0, dp(16), 0, dp(6)) })
        val etSnooze = EditText(context).apply {
            setText(draftAlarm.snoozeMinutes.toString())
            fontFeatureSettings = "tnum"
            inputType = InputType.TYPE_CLASS_NUMBER
            setTextColor(colTextPrimary)
            setHintTextColor(colTextMuted)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            addTextChangedListener(simpleTextWatcher { txt ->
                val mins = txt.toIntOrNull()?.coerceIn(1, 60) ?: 5
                if (mins != draftAlarm.snoozeMinutes) {
                    draftAlarm = draftAlarm.copy(snoozeMinutes = mins)
                    hasUnsavedChanges = true
                    updateAlarmMockup()
                }
            })
        }
        MotionUtils.applyFocusBorder(etSnooze, restingBg = colElevated, focusedBorderColor = colBlueAccent)
        alarmOptGroup.addView(etSnooze)

        alarmOptGroup.addView(makeSmallLabel("Isi peringatan tunda (maks 80 karakter)").apply { setPadding(0, dp(16), 0, dp(6)) })
        val etWarning = EditText(context).apply {
            setText(draftAlarm.warningText)
            hint = AlarmCustomizeConfig.DEFAULT_WARNING
            filters = arrayOf(InputFilter.LengthFilter(80))
            setTextColor(colTextPrimary)
            setHintTextColor(colTextMuted)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            addTextChangedListener(simpleTextWatcher { txt ->
                if (txt != draftAlarm.warningText) {
                    draftAlarm = draftAlarm.copy(warningText = txt)
                    hasUnsavedChanges = true
                    updateAlarmMockup()
                }
            })
        }
        MotionUtils.applyFocusBorder(etWarning, restingBg = colElevated, focusedBorderColor = colBlueAccent)
        alarmOptGroup.addView(etWarning)

        // BARU v2.1: Isi Teks Saat Menahan Mulai (maks 80 karakter, default kosong)
        alarmOptGroup.addView(makeSmallLabel("Isi teks saat menahan Mulai (maks 80 karakter, default kosong)").apply {
            setPadding(0, dp(16), 0, dp(6))
        })
        val etHoldText = EditText(context).apply {
            setText(draftAlarm.holdStartText)
            hint = "Kosongkan jika hanya ingin gradasi hijau…"
            filters = arrayOf(InputFilter.LengthFilter(80))
            setTextColor(colTextPrimary)
            setHintTextColor(colTextMuted)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            addTextChangedListener(simpleTextWatcher { txt ->
                if (txt != draftAlarm.holdStartText) {
                    draftAlarm = draftAlarm.copy(holdStartText = txt)
                    hasUnsavedChanges = true
                    updateAlarmMockup()
                }
            })
        }
        MotionUtils.applyFocusBorder(etHoldText, restingBg = colElevated, focusedBorderColor = Color.parseColor("#22C55E"))
        alarmOptGroup.addView(etHoldText)

        alarmOptGroup.addView(makeSmallLabel("Teks motivasi opsional (maks 60 karakter)").apply { setPadding(0, dp(16), 0, dp(6)) })
        val etMotivation = EditText(context).apply {
            setText(draftAlarm.motivationText)
            hint = "Kosongkan jika tidak perlu…"
            filters = arrayOf(InputFilter.LengthFilter(60))
            setTextColor(colTextPrimary)
            setHintTextColor(colTextMuted)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            addTextChangedListener(simpleTextWatcher { txt ->
                if (txt != draftAlarm.motivationText) {
                    draftAlarm = draftAlarm.copy(motivationText = txt)
                    hasUnsavedChanges = true
                    updateAlarmMockup()
                }
            })
        }
        MotionUtils.applyFocusBorder(etMotivation, restingBg = colElevated, focusedBorderColor = colBlueAccent)
        alarmOptGroup.addView(etMotivation)

        root.addView(alarmOptGroup)
        MotionUtils.animateStaggerIn(listOf(mockupFrame, alarmOptGroup))

        return outerScroll
    }

    // =========================================================================
    // D-PAD MANUAL 3x3 ALA STIK PS (100% Simetris, Judul "Manual" & ▷ Utuh!)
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

        // Row 1: [empty] [△] [empty]
        val row1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        row1.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(cellSize, cellSize).apply { marginEnd = cellGap } })
        row1.addView(makeDpadBtn("△", cellSize, onUp).apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = cellGap
        })
        row1.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(cellSize, cellSize) })
        col.addView(row1)

        // Row 2: [◁] [center hub dot] [▷]
        val row2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = cellGap
                bottomMargin = cellGap
            }
        }
        row2.addView(makeDpadBtn("◁", cellSize, onLeft).apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = cellGap
        })
        val centerHub = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(cellSize, cellSize).apply { marginEnd = cellGap }
        }
        centerHub.addView(View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(colSteel)
            }
            layoutParams = FrameLayout.LayoutParams(dp(8), dp(8), Gravity.CENTER)
        })
        row2.addView(centerHub)
        row2.addView(makeDpadBtn("▷", cellSize, onRight))
        col.addView(row2)

        // Row 3: [empty] [▽] [empty]
        val row3 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        row3.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(cellSize, cellSize).apply { marginEnd = cellGap } })
        row3.addView(makeDpadBtn("▽", cellSize, onDown).apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = cellGap
        })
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
    // SHARED HELPERS (7 Aturan "Garis Dikit, Panel Lega" + 5 Aturan Motion)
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
                    if (selected) {
                        setStroke(dp(3), colGold)
                    } else {
                        setStroke(dp(1), colHairline)
                    }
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

    private fun buildSliderRow(
        label: String,
        initial: Int,
        min: Int,
        max: Int,
        suffix: String,
        onChanged: (Int) -> Unit
    ): View {
        val col = LinearLayout(context).apply {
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
        val tvPercent = TextView(context).apply {
            text = "$initial$suffix"
            fontFeatureSettings = "tnum"
            setTextColor(colGold)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(null, Typeface.BOLD)
        }
        topRow.addView(tvPercent)
        col.addView(topRow)

        val seekBar = SeekBar(context).apply {
            this.max = max - min
            progress = (initial - min).coerceIn(0, max - min)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = min + p
                    tvPercent.text = "$v$suffix"
                    if (fromUser) onChanged(v)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        col.addView(seekBar)
        return col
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

    // 10% Aksen Warm Amber Gold untuk tombol Save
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

    private fun configureAutoHideScrollbar(scrollView: ScrollView) {
        scrollView.isVerticalScrollBarEnabled = true
        scrollView.isScrollbarFadingEnabled = true
        scrollView.scrollBarFadeDuration = 400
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

    private fun defaultPreviewEvents(): List<CalendarEvent> {
        val now = System.currentTimeMillis()
        return listOf(
            CalendarEvent(1L, "🟣 Deep Work Kotlin", "Fokus membangun fitur inti MarginTime v2.1 dengan deskripsi panjang untuk menguji tinggi kartu yang otomatis memanjang rapi tanpa ada teks terpotong.", now, now + 60 * 60_000L, "sample_1"),
            CalendarEvent(2L, "🟢 Review & Refactor", "Audit performa overlay dan sinkronisasi iCal 3 minggu.", now + 90 * 60_000L, now + 135 * 60_000L, "sample_2"),
            CalendarEvent(3L, "🔵 Riset Arsitektur", "Persiapan sprint dan dokumentasi rilis.", now + 180 * 60_000L, now + 240 * 60_000L, "sample_3")
        )
    }
}
