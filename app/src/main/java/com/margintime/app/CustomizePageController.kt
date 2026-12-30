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
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.button.MaterialButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Mengelola seluruh halaman CUSTOMIZE (3 Sub-Menu):
 * 1. CARD (sticky daftar ramping + panah ▷, live preview, Save, opsi lengkap)
 * 2. PIL & MarginBar (segmented toggle geser, bezel HP < 1/2, Aurora + Save, opsi lengkap)
 * 3. ALARM (preview HP utuh interaktif + trek tunda acak + peringatan merah, opsi lengkap)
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

    // Refined Graphite/Obsidian palette tokens
    private val colCard = Color.parseColor("#181A1F")
    private val colRaised = Color.parseColor("#21242B")
    private val colHairline = Color.argb(24, 237, 237, 239)
    private val colHairlineActive = Color.argb(64, 237, 237, 239)
    private val colTextPrimary = Color.parseColor("#EDEDEF")
    private val colTextSecondary = Color.parseColor("#9C9EA6")
    private val colTextMuted = Color.parseColor("#747781")
    private val colBlue = Color.parseColor("#38BDF8")
    private val colBlueFill = Color.parseColor("#1D4ED8")
    private val colGreen = Color.parseColor("#00E676")
    private val colOnAccent = Color.parseColor("#07160D")

    private val swatchColors = intArrayOf(
        Color.parseColor("#2563EB"),
        Color.parseColor("#00C853"),
        Color.parseColor("#7C3AED"),
        Color.parseColor("#E53935"),
        Color.parseColor("#F59E0B"),
        Color.parseColor("#06B6D4"),
        Color.parseColor("#EC4899"),
        Color.parseColor("#21242B")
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
        Toast.makeText(context, "Perubahan disimpan. Tarik atas di Home untuk refresh", Toast.LENGTH_SHORT).show()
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
    // 1. SUB-MENU: CARD
    // =========================================================================
    private fun buildCardPage(): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val currentEv = scheduleList[selectedEventIdx]

        // Top Aurora Blue Header + Dynamic Date
        val header = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56))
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
            ).apply { bottomMargin = dp(4) }
        }
        header.addView(tvDate)
        root.addView(header)

        // Sticky Compact Schedule Picker (Full Title Only + ▷ arrow indicator)
        val pickerCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(96)).apply {
                setMargins(dp(16), dp(8), dp(16), dp(8))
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

        // Sticky Live Preview Card + Save button
        val previewCard = ScheduleCardView(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(148)).apply {
                setMargins(dp(16), 0, dp(16), dp(8))
            }
        }
        root.addView(previewCard)

        val btnSave = createSaveButton { saveCurrentDraft() }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply {
                setMargins(dp(16), 0, dp(16), dp(8))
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
                cardStatus = ScheduleCardView.CardStatus.CURRENT
            )
        }

        fun renderPickerRows() {
            pickerList.removeAllViews()
            scheduleList.forEachIndexed { idx, ev ->
                val isSelected = idx == selectedEventIdx
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(8), dp(6), dp(8), dp(6))
                    if (isSelected) {
                        background = GradientDrawable().apply {
                            setColor(colRaised)
                            cornerRadius = dp(8).toFloat()
                            setStroke(dp(1), colHairlineActive)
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
                row.addView(TextView(context).apply {
                    text = if (isSelected) "▷" else " "
                    setTextColor(colBlue)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTypeface(null, Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(dp(16), ViewGroup.LayoutParams.WRAP_CONTENT)
                })
                row.addView(TextView(context).apply {
                    text = ev.title
                    setTextColor(if (isSelected) colTextPrimary else colTextSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setTypeface(null, if (isSelected) Typeface.BOLD else Typeface.NORMAL)
                    maxLines = 1
                })
                pickerList.addView(row)
            }
        }

        renderPickerRows()
        updateCardPreview()

        // Scrollable Options Panel (Auto-Hide Scrollbar, 4dp spacing rhythm)
        val optionsScroll = ScrollView(context).apply {
            configureAutoHideScrollbar(this)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val opts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(24))
        }
        optionsScroll.addView(opts)
        root.addView(optionsScroll)

        // 1. Mode Warna: Exclusive COLOUR vs GRADIENT
        val modeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        val cbFlat = CheckBox(context).apply {
            text = "Colour (1 Warna)"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isChecked = draftCard.colorMode == CardStyleConfig.MODE_FLAT
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val cbGrad = CheckBox(context).apply {
            text = "Gradient (2 Warna)"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isChecked = draftCard.colorMode == CardStyleConfig.MODE_GRADIENT
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        modeRow.addView(cbFlat)
        modeRow.addView(cbGrad)
        opts.addView(modeRow)

        val flatBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
        }
        flatBox.addView(makeSmallLabel("Warna flat (1 warna)"))
        flatBox.addView(buildColorSwatches(draftCard.flatColor) { picked ->
            draftCard = draftCard.copy(flatColor = picked, colorMode = CardStyleConfig.MODE_FLAT)
            hasUnsavedChanges = true
            updateCardPreview()
        })
        flatBox.addView(createSecondaryButton("Auto-Color (Flat — Ikuti Emoji & Grup)") {
            val ev = scheduleList[selectedEventIdx]
            draftCard = draftCard.copy(
                colorMode = CardStyleConfig.MODE_FLAT,
                flatColor = MarginPrefs.autoFlatColorForTitle(ev.title)
            )
            hasUnsavedChanges = true
            renderCurrentSubTab()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)).apply {
                topMargin = dp(8)
            }
        })
        opts.addView(flatBox)

        val gradBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
        }
        gradBox.addView(makeSmallLabel("5 Template Gaya Gradient"))
        val gradNames = listOf("0° Horiz", "90° Vert", "45° Diag", "135° Diag", "Radial")
        val gradTemplateRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, dp(4))
        }
        gradNames.forEachIndexed { i, label ->
            val chip = makeMiniChip(label, draftCard.gradStyle == i) {
                draftCard = draftCard.copy(gradStyle = i, colorMode = CardStyleConfig.MODE_GRADIENT)
                hasUnsavedChanges = true
                renderCurrentSubTab()
            }
            gradTemplateRow.addView(chip)
        }
        gradBox.addView(HorizontalScrollView(context).apply { addView(gradTemplateRow) })
        gradBox.addView(makeSmallLabel("Color 1").apply { setPadding(0, dp(8), 0, 0) })
        gradBox.addView(buildColorSwatches(draftCard.gradColor1) { picked ->
            draftCard = draftCard.copy(gradColor1 = picked, colorMode = CardStyleConfig.MODE_GRADIENT)
            hasUnsavedChanges = true
            updateCardPreview()
        })
        gradBox.addView(makeSmallLabel("Color 2").apply { setPadding(0, dp(8), 0, 0) })
        gradBox.addView(buildColorSwatches(draftCard.gradColor2) { picked ->
            draftCard = draftCard.copy(gradColor2 = picked, colorMode = CardStyleConfig.MODE_GRADIENT)
            hasUnsavedChanges = true
            updateCardPreview()
        })
        opts.addView(gradBox)

        fun applyExclusiveModeDimming() {
            val isFlat = draftCard.colorMode == CardStyleConfig.MODE_FLAT
            cbFlat.isChecked = isFlat
            cbGrad.isChecked = !isFlat
            setViewTreeEnabled(flatBox, isFlat)
            flatBox.alpha = if (isFlat) 1f else 0.35f
            setViewTreeEnabled(gradBox, !isFlat)
            gradBox.alpha = if (!isFlat) 1f else 0.35f
        }
        applyExclusiveModeDimming()

        cbFlat.setOnClickListener {
            draftCard = draftCard.copy(colorMode = CardStyleConfig.MODE_FLAT)
            hasUnsavedChanges = true
            applyExclusiveModeDimming()
            updateCardPreview()
        }
        cbGrad.setOnClickListener {
            draftCard = draftCard.copy(colorMode = CardStyleConfig.MODE_GRADIENT)
            hasUnsavedChanges = true
            applyExclusiveModeDimming()
            updateCardPreview()
        }

        // 2. Transparency & Efek Glass 3D
        val surfaceBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
            }
        }
        surfaceBox.addView(buildSliderRow("Transparency", draftCard.transparencyPercent, 20, 100, "%") { v ->
            draftCard = draftCard.copy(transparencyPercent = v)
            hasUnsavedChanges = true
            updateCardPreview()
        })
        surfaceBox.addView(CheckBox(context).apply {
            text = "Efek Glass 3D (Bayangan & Pantulan Kaca)"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isChecked = draftCard.glass3d
            setOnCheckedChangeListener { _, checked ->
                draftCard = draftCard.copy(glass3d = checked)
                hasUnsavedChanges = true
                updateCardPreview()
            }
        })
        opts.addView(surfaceBox)

        // 3. Pengaturan Box Time
        opts.addView(makeSectionHeader("Pengaturan Box Time"))
        val boxTimeCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        boxTimeCard.addView(CheckBox(context).apply {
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
        boxTimeCard.addView(CheckBox(context).apply {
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
        boxTimeCard.addView(CheckBox(context).apply {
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
        boxTimeCard.addView(makeSmallLabel("Warna font Box Time").apply { setPadding(0, dp(8), 0, 0) })
        boxTimeCard.addView(buildColorSwatches(draftCard.boxTimeTextColor, intArrayOf(
            Color.WHITE, Color.parseColor("#FDE047"), Color.parseColor("#38BDF8"),
            Color.parseColor("#00E676"), Color.parseColor("#FB7185")
        )) { c ->
            draftCard = draftCard.copy(boxTimeTextColor = c)
            hasUnsavedChanges = true
            updateCardPreview()
        })
        opts.addView(boxTimeCard)

        // 4. Corner Radius, Border & Glow, Tipografi, Toggle Deskripsi
        opts.addView(makeSectionHeader("Bentuk, border & tipografi"))
        val shapeCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        shapeCard.addView(buildSliderRow("Corner Radius", draftCard.cornerRadiusDp, 4, 32, "dp") { v ->
            draftCard = draftCard.copy(cornerRadiusDp = v)
            hasUnsavedChanges = true
            updateCardPreview()
        })
        shapeCard.addView(buildSliderRow("Ketebalan Border", draftCard.borderWidthDp, 0, 4, "dp") { v ->
            draftCard = draftCard.copy(borderWidthDp = v)
            hasUnsavedChanges = true
            updateCardPreview()
        })
        shapeCard.addView(makeSmallLabel("Warna border").apply { setPadding(0, dp(8), 0, 0) })
        shapeCard.addView(buildColorSwatches(draftCard.borderColor) { c ->
            draftCard = draftCard.copy(borderColor = c)
            hasUnsavedChanges = true
            updateCardPreview()
        })

        shapeCard.addView(makeSmallLabel("Warna teks kartu").apply { setPadding(0, dp(12), 0, dp(4)) })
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
        shapeCard.addView(textModeRow)

        shapeCard.addView(makeSmallLabel("Ukuran font").apply { setPadding(0, dp(12), 0, dp(4)) })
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
        shapeCard.addView(fontRow)

        shapeCard.addView(CheckBox(context).apply {
            text = "Tampilkan deskripsi di kartu Home"
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isChecked = draftCard.showDescription
            setOnCheckedChangeListener { _, c ->
                draftCard = draftCard.copy(showDescription = c)
                hasUnsavedChanges = true
                updateCardPreview()
            }
        })
        opts.addView(shapeCard)

        // Aksi Cepat
        opts.addView(createSecondaryButton("Terapkan ke semua jadwal dengan judul ini") {
            val ev = scheduleList[selectedEventIdx]
            MarginPrefs.saveCardStyleForEvent(context, ev, draftCard, applyToSimilarTitles = true)
            hasUnsavedChanges = false
            onSaved()
            Toast.makeText(context, "Gaya diterapkan ke semua jadwal \"${ev.title}\"", Toast.LENGTH_SHORT).show()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply {
                topMargin = dp(12)
            }
        })

        opts.addView(createSecondaryButton("Reset kartu ke default") {
            val ev = scheduleList[selectedEventIdx]
            MarginPrefs.resetCardStyleForEvent(context, ev)
            draftCard = MarginPrefs.getCardStyleForEvent(context, ev)
            hasUnsavedChanges = false
            onSaved()
            renderCurrentSubTab()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply {
                topMargin = dp(8)
            }
        })

        return root
    }

    // =========================================================================
    // 2. SUB-MENU: PIL & MarginBar
    // =========================================================================
    private fun buildPilMarginBarPage(): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setPadding(0, dp(12), 0, 0)
        }

        root.addView(buildSegmentedToggle(currentPilOrBar) { newIdx ->
            if (newIdx == currentPilOrBar) return@buildSegmentedToggle
            onRequestSubTabSwitchGuard {
                currentPilOrBar = newIdx
                hasUnsavedChanges = false
                renderCurrentSubTab()
            }
        })

        val previewLabel = TextView(context).apply {
            text = if (currentPilOrBar == 0) "Preview PIL" else "Preview MarginBar"
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
        }
        root.addView(previewLabel)

        val previewBox = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(192))
        }
        val bezelView = PhoneBezelPreviewView(context).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        previewBox.addView(bezelView)

        val btnSave = createSaveButton { saveCurrentDraft() }.apply {
            layoutParams = FrameLayout.LayoutParams(dp(120), dp(40), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = dp(4)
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
        updateBezel()

        val scroll = ScrollView(context).apply {
            configureAutoHideScrollbar(this)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val opts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(24))
        }
        scroll.addView(opts)
        root.addView(scroll)

        if (currentPilOrBar == 0) {
            val posCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                setPadding(dp(16), dp(12), dp(16), dp(12))
            }
            val posAndManual = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val posCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.25f)
            }
            posCol.addView(makeSmallLabel("Position").apply { setPadding(0, 0, 0, dp(4)) })
            val posRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            listOf(
                PillStyleConfig.POS_LEFT to "left",
                PillStyleConfig.POS_CENTER to "center",
                PillStyleConfig.POS_RIGHT to "right"
            ).forEach { (pos, lbl) ->
                val isSelected = draftPill.position == pos
                val btn = TextView(context).apply {
                    text = lbl
                    gravity = Gravity.CENTER
                    setTextColor(if (isSelected) colTextPrimary else colTextSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTypeface(null, if (isSelected) Typeface.BOLD else Typeface.NORMAL)
                    setPadding(dp(8), dp(8), dp(8), dp(8))
                    elevation = if (isSelected) dp(4).toFloat() else 0f
                    background = GradientDrawable().apply {
                        setColor(if (isSelected) colBlueFill else colRaised)
                        cornerRadius = dp(8).toFloat()
                        setStroke(dp(1), if (isSelected) colBlue else colHairline)
                    }
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(4)
                    }
                    setOnClickListener {
                        draftPill = draftPill.copy(position = pos, offsetX = 0)
                        hasUnsavedChanges = true
                        renderCurrentSubTab()
                    }
                }
                posRow.addView(btn)
            }
            posCol.addView(posRow)
            posAndManual.addView(posCol)

            posAndManual.addView(buildManualArrowPad(
                onUp = { draftPill = draftPill.copy(offsetY = (draftPill.offsetY - 4).coerceAtLeast(-40)); hasUnsavedChanges = true; updateBezel() },
                onDown = { draftPill = draftPill.copy(offsetY = (draftPill.offsetY + 4).coerceAtMost(120)); hasUnsavedChanges = true; updateBezel() },
                onLeft = { draftPill = draftPill.copy(offsetX = (draftPill.offsetX - 6).coerceAtLeast(-100)); hasUnsavedChanges = true; updateBezel() },
                onRight = { draftPill = draftPill.copy(offsetX = (draftPill.offsetX + 6).coerceAtMost(100)); hasUnsavedChanges = true; updateBezel() }
            ))
            posCard.addView(posAndManual)
            posCard.addView(buildStepStepperRow("Width", draftPill.widthValue, 20, 100) { v ->
                draftPill = draftPill.copy(widthValue = v); hasUnsavedChanges = true; updateBezel()
            })
            posCard.addView(buildStepStepperRow("Length", draftPill.lengthValue, 20, 100) { v ->
                draftPill = draftPill.copy(lengthValue = v); hasUnsavedChanges = true; updateBezel()
            })
            opts.addView(posCard)

            opts.addView(makeSectionHeader("Warna & konten Pil"))
            val styleCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                setPadding(dp(16), dp(12), dp(16), dp(12))
            }
            val colorRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            listOf(
                PillStyleConfig.COLOR_FLAT to "1 Color",
                PillStyleConfig.COLOR_GRADIENT to "Gradient",
                PillStyleConfig.COLOR_CARD to "Ikuti Kartu Home"
            ).forEach { (m, l) ->
                colorRow.addView(makeMiniChip(l, draftPill.colorMode == m) {
                    draftPill = draftPill.copy(colorMode = m); hasUnsavedChanges = true; renderCurrentSubTab()
                })
            }
            styleCard.addView(HorizontalScrollView(context).apply { addView(colorRow) })

            if (draftPill.colorMode != PillStyleConfig.COLOR_CARD) {
                styleCard.addView(makeSmallLabel("Warna 1").apply { setPadding(0, dp(8), 0, 0) })
                styleCard.addView(buildColorSwatches(draftPill.color1) { c ->
                    draftPill = draftPill.copy(color1 = c); hasUnsavedChanges = true; updateBezel()
                })
            }
            if (draftPill.colorMode == PillStyleConfig.COLOR_GRADIENT) {
                styleCard.addView(makeSmallLabel("Warna 2").apply { setPadding(0, dp(8), 0, 0) })
                styleCard.addView(buildColorSwatches(draftPill.color2) { c ->
                    draftPill = draftPill.copy(color2 = c); hasUnsavedChanges = true; updateBezel()
                })
            }

            styleCard.addView(makeSmallLabel("Konten waktu").apply { setPadding(0, dp(12), 0, dp(4)) })
            val contentRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            listOf(
                PillStyleConfig.CONTENT_TITLE_REMAINING to "Judul + Sisa",
                PillStyleConfig.CONTENT_DURATION to "Durasi",
                PillStyleConfig.CONTENT_REMAINING to "Sisa Waktu",
                PillStyleConfig.CONTENT_BOTH to "Keduanya"
            ).forEach { (m, l) ->
                contentRow.addView(makeMiniChip(l, draftPill.contentMode == m) {
                    draftPill = draftPill.copy(contentMode = m); hasUnsavedChanges = true; renderCurrentSubTab()
                })
            }
            styleCard.addView(HorizontalScrollView(context).apply { addView(contentRow) })

            styleCard.addView(buildSliderRow("Transparansi Pil", draftPill.transparencyPercent, 30, 100, "%") { v ->
                draftPill = draftPill.copy(transparencyPercent = v); hasUnsavedChanges = true; updateBezel()
            })
            styleCard.addView(buildSliderRow("Corner Radius", draftPill.cornerRadiusDp, 4, 36, "dp") { v ->
                draftPill = draftPill.copy(cornerRadiusDp = v); hasUnsavedChanges = true; updateBezel()
            })
            styleCard.addView(buildSliderRow("Ukuran Font", draftPill.fontSizeSp, 9, 15, "sp") { v ->
                draftPill = draftPill.copy(fontSizeSp = v); hasUnsavedChanges = true; updateBezel()
            })
            styleCard.addView(CheckBox(context).apply {
                text = "Efek Neon Border / Shadow"
                setTextColor(colTextPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                isChecked = draftPill.neonBorder
                setOnCheckedChangeListener { _, c ->
                    draftPill = draftPill.copy(neonBorder = c); hasUnsavedChanges = true; updateBezel()
                }
            })
            opts.addView(styleCard)

            opts.addView(createSecondaryButton("Reset Pil ke default") {
                draftPill = PillStyleConfig(); hasUnsavedChanges = true; renderCurrentSubTab()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply { topMargin = dp(12) }
            })
        } else {
            val barPosCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                setPadding(dp(16), dp(12), dp(16), dp(12))
            }
            val modelAndManual = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val modelCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f)
            }
            modelCol.addView(makeSmallLabel("Model MarginBar").apply { setPadding(0, 0, 0, dp(4)) })
            val modelRow = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            listOf(
                MarginBarStyleConfig.MODEL_FULL_WIDTH to "Ujung ke Ujung (Full-Width)",
                MarginBarStyleConfig.MODEL_FLOATING to "Pil Panjang Mengambang"
            ).forEach { (m, l) ->
                modelRow.addView(makeMiniChip(l, draftBar.model == m) {
                    draftBar = draftBar.copy(model = m); hasUnsavedChanges = true; renderCurrentSubTab()
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(8)
                    }
                })
            }
            modelCol.addView(modelRow)
            modelAndManual.addView(modelCol)

            modelAndManual.addView(buildManualArrowPad(
                onUp = { draftBar = draftBar.copy(offsetY = (draftBar.offsetY + 4).coerceAtMost(100)); hasUnsavedChanges = true; updateBezel() },
                onDown = { draftBar = draftBar.copy(offsetY = (draftBar.offsetY - 4).coerceAtLeast(-20)); hasUnsavedChanges = true; updateBezel() },
                onLeft = { draftBar = draftBar.copy(offsetX = (draftBar.offsetX - 6).coerceAtLeast(-100)); hasUnsavedChanges = true; updateBezel() },
                onRight = { draftBar = draftBar.copy(offsetX = (draftBar.offsetX + 6).coerceAtMost(100)); hasUnsavedChanges = true; updateBezel() }
            ))
            barPosCard.addView(modelAndManual)

            barPosCard.addView(buildStepStepperRow("Width", draftBar.widthValue, 20, 100) { v ->
                draftBar = draftBar.copy(widthValue = v); hasUnsavedChanges = true; updateBezel()
            })
            barPosCard.addView(buildStepStepperRow("Length", draftBar.lengthValue, 20, 100) { v ->
                draftBar = draftBar.copy(lengthValue = v); hasUnsavedChanges = true; updateBezel()
            })
            opts.addView(barPosCard)

            opts.addView(makeSectionHeader("Warna & konten MarginBar"))
            val barStyleCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                setPadding(dp(16), dp(12), dp(16), dp(12))
            }
            val barColorRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            listOf(
                MarginBarStyleConfig.COLOR_FLAT to "1 Color",
                MarginBarStyleConfig.COLOR_GRADIENT to "Gradient",
                MarginBarStyleConfig.COLOR_CARD to "Ikuti Kartu Home"
            ).forEach { (m, l) ->
                barColorRow.addView(makeMiniChip(l, draftBar.colorMode == m) {
                    draftBar = draftBar.copy(colorMode = m); hasUnsavedChanges = true; renderCurrentSubTab()
                })
            }
            barStyleCard.addView(HorizontalScrollView(context).apply { addView(barColorRow) })

            if (draftBar.colorMode != MarginBarStyleConfig.COLOR_CARD) {
                barStyleCard.addView(makeSmallLabel("Warna 1").apply { setPadding(0, dp(8), 0, 0) })
                barStyleCard.addView(buildColorSwatches(draftBar.color1) { c ->
                    draftBar = draftBar.copy(color1 = c); hasUnsavedChanges = true; updateBezel()
                })
            }
            if (draftBar.colorMode == MarginBarStyleConfig.COLOR_GRADIENT) {
                barStyleCard.addView(makeSmallLabel("Warna 2").apply { setPadding(0, dp(8), 0, 0) })
                barStyleCard.addView(buildColorSwatches(draftBar.color2) { c ->
                    draftBar = draftBar.copy(color2 = c); hasUnsavedChanges = true; updateBezel()
                })
            }

            barStyleCard.addView(makeSmallLabel("Konten teks (1 baris auto-resize)").apply { setPadding(0, dp(12), 0, dp(4)) })
            val contentRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            listOf(
                MarginBarStyleConfig.CONTENT_TITLE_ONLY to "Judul Saja",
                MarginBarStyleConfig.CONTENT_TITLE_REMAINING to "Judul + Sisa Menit"
            ).forEach { (m, l) ->
                contentRow.addView(makeMiniChip(l, draftBar.contentMode == m) {
                    draftBar = draftBar.copy(contentMode = m); hasUnsavedChanges = true; renderCurrentSubTab()
                })
            }
            barStyleCard.addView(contentRow)

            barStyleCard.addView(buildSliderRow("Transparansi (88% AMOLED / 100% Solid)", draftBar.transparencyPercent, 40, 100, "%") { v ->
                draftBar = draftBar.copy(transparencyPercent = v); hasUnsavedChanges = true; updateBezel()
            })
            barStyleCard.addView(buildSliderRow("Corner Radius (Mode Floating)", draftBar.cornerRadiusDp, 0, 30, "dp") { v ->
                draftBar = draftBar.copy(cornerRadiusDp = v); hasUnsavedChanges = true; updateBezel()
            })
            barStyleCard.addView(CheckBox(context).apply {
                text = "Glow / Shadow tipis"
                setTextColor(colTextPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                isChecked = draftBar.glowShadow
                setOnCheckedChangeListener { _, c ->
                    draftBar = draftBar.copy(glowShadow = c); hasUnsavedChanges = true; updateBezel()
                }
            })
            opts.addView(barStyleCard)

            opts.addView(createSecondaryButton("Reset MarginBar ke default") {
                draftBar = MarginBarStyleConfig(); hasUnsavedChanges = true; renderCurrentSubTab()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply { topMargin = dp(12) }
            })
        }

        return root
    }

    // =========================================================================
    // 3. SUB-MENU: ALARM
    // =========================================================================
    private fun buildAlarmPage(): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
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
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(20), dp(6), dp(20), dp(6))
            background = GradientDrawable().apply {
                setColor(colCard)
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), colHairlineActive)
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
        }
        root.addView(badge)

        root.addView(TextView(context).apply {
            text = "Preview Alarm — geser lingkaran untuk uji trek tunda"
            gravity = Gravity.CENTER
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
                bottomMargin = dp(8)
            }
        })

        // Full Phone Mockup Preview (1 full screen mini phone)
        val mockupFrame = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0A0B0E"))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(2), Color.parseColor("#2E313A"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(236), dp(288)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
            clipToOutline = true
        }

        val mockInner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(16), dp(16), dp(12))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        val mockTopGroup = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        mockTopGroup.addView(ImageView(context).apply {
            setImageResource(android.R.drawable.ic_lock_idle_alarm)
            setColorFilter(Color.parseColor("#F59E0B"))
            layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
        })
        mockTopGroup.addView(TextView(context).apply {
            text = "09:00 - 10:30"
            fontFeatureSettings = "tnum"
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, dp(4), 0, 0)
        })
        val tvMockMotivation = TextView(context).apply {
            setTextColor(colGreen)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            gravity = Gravity.CENTER
            maxLines = 2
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
            setPadding(0, dp(8), 0, dp(8))
        })

        val mockDescBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_alarm_desc_box)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val tvMockDesc = TextView(context).apply {
            text = "Menyelesaikan implementasi MarginTime v2.0, cek performa overlay, dan uji alarm layar penuh tanpa distraksi."
            setTextColor(colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            maxLines = 2
        }
        var mockExpanded = false
        val tvMockExpand = TextView(context).apply {
            text = "▼"
            setTextColor(Color.parseColor("#F59E0B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            gravity = Gravity.END
            setOnClickListener {
                mockExpanded = !mockExpanded
                tvMockDesc.maxLines = if (mockExpanded) 6 else 2
                text = if (mockExpanded) "▲" else "▼"
            }
        }
        mockDescBox.addView(tvMockDesc)
        mockDescBox.addView(tvMockExpand)
        mockInner.addView(mockDescBox)

        mockInner.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        })

        mockInner.addView(TextView(context).apply {
            text = "Mulai"
            gravity = Gravity.CENTER
            setTextColor(colOnAccent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply {
                setColor(colGreen)
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.argb(90, 255, 255, 255))
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36))
        })

        val mockSnoozeTrack = ChallengeSnoozeTrackView(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply {
                topMargin = dp(8)
            }
        }
        mockInner.addView(mockSnoozeTrack)
        mockupFrame.addView(mockInner)

        val mockWarningOverlay = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundResource(R.drawable.bg_alarm_warning_red)
            setPadding(dp(12), dp(20), dp(12), dp(12))
            alpha = 0f
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(148), Gravity.TOP)
        }
        val tvMockWarning = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        mockWarningOverlay.addView(tvMockWarning)
        mockupFrame.addView(mockWarningOverlay)

        mockSnoozeTrack.onDragStateChanged = { dragging, _ ->
            if (dragging) {
                mockWarningOverlay.visibility = View.VISIBLE
                mockWarningOverlay.animate().alpha(1f).setDuration(160L).start()
                mockTopGroup.animate().alpha(0.08f).setDuration(160L).start()
            } else {
                mockWarningOverlay.animate().alpha(0f).setDuration(160L).withEndAction {
                    mockWarningOverlay.visibility = View.GONE
                }.start()
                mockTopGroup.animate().alpha(1f).setDuration(160L).start()
            }
        }
        mockSnoozeTrack.onSnoozeCompleted = {
            Toast.makeText(context, "Trek tunda selesai (+${draftAlarm.snoozeMinutes} menit)", Toast.LENGTH_SHORT).show()
            mockSnoozeTrack.configure(draftAlarm.snoozeMinutes, randomizePattern = true)
        }

        fun updateAlarmMockup() {
            tvMockMotivation.text = draftAlarm.motivationText
            tvMockMotivation.visibility = if (draftAlarm.motivationText.isBlank()) View.GONE else View.VISIBLE
            tvMockWarning.text = draftAlarm.warningText.ifBlank { AlarmCustomizeConfig.DEFAULT_WARNING }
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

        root.addView(createSaveButton { saveCurrentDraft() }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(136), dp(40)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(8)
                bottomMargin = dp(4)
            }
        })

        val scroll = ScrollView(context).apply {
            configureAutoHideScrollbar(this)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val opts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(24))
        }
        scroll.addView(opts)
        root.addView(scroll)

        val alarmOptCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(16), dp(12), dp(16), dp(16))
        }

        alarmOptCard.addView(makeSmallLabel("Tampilan deskripsi di layar alarm").apply { setPadding(0, 0, 0, dp(4)) })
        val descOptions = listOf(
            "Tidak menampilkan deskripsi sama sekali",
            "Menampilkan deskripsi separuh (+ panah ▼)",
            "Menampilkan seluruh deskripsi"
        )
        val descSpinner = Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, descOptions)
            background = raisedControlBg()
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setSelection(
                when (draftAlarm.descriptionMode) {
                    AlarmCustomizeConfig.DESC_NONE -> 0
                    AlarmCustomizeConfig.DESC_FULL -> 2
                    else -> 1
                },
                false
            )
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    val newMode = when (pos) {
                        0 -> AlarmCustomizeConfig.DESC_NONE
                        2 -> AlarmCustomizeConfig.DESC_FULL
                        else -> AlarmCustomizeConfig.DESC_HALF
                    }
                    if (newMode != draftAlarm.descriptionMode) {
                        draftAlarm = draftAlarm.copy(descriptionMode = newMode)
                        hasUnsavedChanges = true
                        updateAlarmMockup()
                    }
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        alarmOptCard.addView(descSpinner)

        alarmOptCard.addView(makeSmallLabel("Durasi tunda dalam menit (default 5)").apply { setPadding(0, dp(12), 0, dp(4)) })
        val etSnooze = EditText(context).apply {
            setText(draftAlarm.snoozeMinutes.toString())
            fontFeatureSettings = "tnum"
            inputType = InputType.TYPE_CLASS_NUMBER
            setTextColor(colTextPrimary)
            setHintTextColor(colTextMuted)
            background = raisedControlBg()
            setPadding(dp(12), dp(10), dp(12), dp(10))
            addTextChangedListener(simpleTextWatcher { txt ->
                val mins = txt.toIntOrNull()?.coerceIn(1, 60) ?: 5
                if (mins != draftAlarm.snoozeMinutes) {
                    draftAlarm = draftAlarm.copy(snoozeMinutes = mins)
                    hasUnsavedChanges = true
                    updateAlarmMockup()
                }
            })
        }
        alarmOptCard.addView(etSnooze)

        alarmOptCard.addView(makeSmallLabel("Isi peringatan tunda (maks 80 karakter)").apply { setPadding(0, dp(12), 0, dp(4)) })
        val etWarning = EditText(context).apply {
            setText(draftAlarm.warningText)
            hint = AlarmCustomizeConfig.DEFAULT_WARNING
            filters = arrayOf(InputFilter.LengthFilter(80))
            setTextColor(colTextPrimary)
            setHintTextColor(colTextMuted)
            background = raisedControlBg()
            setPadding(dp(12), dp(10), dp(12), dp(10))
            addTextChangedListener(simpleTextWatcher { txt ->
                if (txt != draftAlarm.warningText) {
                    draftAlarm = draftAlarm.copy(warningText = txt)
                    hasUnsavedChanges = true
                    updateAlarmMockup()
                }
            })
        }
        alarmOptCard.addView(etWarning)

        alarmOptCard.addView(makeSmallLabel("Teks motivasi opsional (maks 60 karakter)").apply { setPadding(0, dp(12), 0, dp(4)) })
        val etMotivation = EditText(context).apply {
            setText(draftAlarm.motivationText)
            hint = "Kosongkan jika tidak perlu"
            filters = arrayOf(InputFilter.LengthFilter(60))
            setTextColor(colTextPrimary)
            setHintTextColor(colTextMuted)
            background = raisedControlBg()
            setPadding(dp(12), dp(10), dp(12), dp(10))
            addTextChangedListener(simpleTextWatcher { txt ->
                if (txt != draftAlarm.motivationText) {
                    draftAlarm = draftAlarm.copy(motivationText = txt)
                    hasUnsavedChanges = true
                    updateAlarmMockup()
                }
            })
        }
        alarmOptCard.addView(etMotivation)
        opts.addView(alarmOptCard)

        return root
    }

    // =========================================================================
    // UI HELPERS (4dp scale, quiet hairlines, graphite neutral ramp)
    // =========================================================================
    private fun raisedControlBg(): GradientDrawable = GradientDrawable().apply {
        setColor(colRaised)
        cornerRadius = dp(10).toFloat()
        setStroke(dp(1), colHairline)
    }

    private fun buildSegmentedToggle(activeIdx: Int, onSelect: (Int) -> Unit): View {
        val wrapper = FrameLayout(context).apply {
            setBackgroundResource(R.drawable.bg_segmented_track)
            setPadding(dp(4), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply {
                setMargins(dp(60), 0, dp(16), 0)
            }
        }

        val pillHighlight = View(context).apply {
            background = GradientDrawable().apply {
                setColor(colBlueFill)
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), colBlue)
            }
            layoutParams = FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        wrapper.addView(pillHighlight)

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        listOf("PIL", "MarginBar").forEachIndexed { idx, txt ->
            row.addView(TextView(context).apply {
                text = txt
                gravity = Gravity.CENTER
                setTextColor(if (activeIdx == idx) colTextPrimary else colTextSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(null, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                setOnClickListener { onSelect(idx) }
            })
        }
        wrapper.addView(row)

        wrapper.post {
            val halfW = (wrapper.width - dp(8)) / 2
            pillHighlight.layoutParams = FrameLayout.LayoutParams(halfW, ViewGroup.LayoutParams.MATCH_PARENT)
            pillHighlight.translationX = if (activeIdx == 0) 0f else halfW.toFloat()
        }

        return wrapper
    }

    private fun buildManualArrowPad(
        onUp: () -> Unit,
        onDown: () -> Unit,
        onLeft: () -> Unit,
        onRight: () -> Unit
    ): View {
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(12), 0, 0, 0)
        }
        col.addView(makeSmallLabel("Manual").apply { gravity = Gravity.CENTER })
        col.addView(makeArrowBtn("△", onUp))
        val mid = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        mid.addView(makeArrowBtn("◁", onLeft))
        mid.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(dp(16), dp(1)) })
        mid.addView(makeArrowBtn("▷", onRight))
        col.addView(mid)
        col.addView(makeArrowBtn("▽", onDown))
        return col
    }

    private fun makeArrowBtn(symbol: String, onClick: () -> Unit): View {
        return TextView(context).apply {
            text = symbol
            gravity = Gravity.CENTER
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            background = GradientDrawable().apply {
                setColor(colRaised)
                cornerRadius = dp(6).toFloat()
                setStroke(dp(1), colHairline)
            }
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(26)).apply {
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }
            setOnClickListener { onClick() }
        }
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
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            layoutParams = LinearLayout.LayoutParams(dp(52), ViewGroup.LayoutParams.WRAP_CONTENT)
        })

        val tvVal = TextView(context).apply {
            text = value.toString()
            fontFeatureSettings = "tnum"
            gravity = Gravity.CENTER
            setTextColor(colBlue)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(dp(32), ViewGroup.LayoutParams.WRAP_CONTENT)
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
        return TextView(context).apply {
            text = txt
            fontFeatureSettings = "tnum"
            gravity = Gravity.CENTER
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(dp(4), dp(6), dp(4), dp(6))
            background = GradientDrawable().apply {
                setColor(colRaised)
                cornerRadius = dp(6).toFloat()
                setStroke(dp(1), colHairline)
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(4)
            }
            setOnClickListener { onClick() }
        }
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
            val dot = View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(col)
                    setStroke(dp(if (col == selectedColor) 2 else 1), if (col == selectedColor) Color.WHITE else colHairlineActive)
                }
                layoutParams = LinearLayout.LayoutParams(dp(28), dp(28)).apply {
                    marginEnd = dp(8)
                }
                setOnClickListener { onPick(col) }
            }
            row.addView(dot)
        }
        return HorizontalScrollView(context).apply { addView(row) }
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
                topMargin = dp(8)
            }
        }
        val topRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        topRow.addView(TextView(context).apply {
            text = label
            setTextColor(colTextPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val tvPercent = TextView(context).apply {
            text = "$initial$suffix"
            fontFeatureSettings = "tnum"
            setTextColor(colBlue)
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
        return TextView(context).apply {
            text = label
            setTextColor(if (active) colTextPrimary else colTextSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                setColor(if (active) colBlueFill else colRaised)
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), if (active) colBlue else colHairline)
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun createSaveButton(onClick: () -> Unit): MaterialButton {
        return MaterialButton(context).apply {
            text = "Save"
            isAllCaps = false
            setTextColor(colOnAccent)
            setBackgroundColor(colGreen)
            cornerRadius = dp(10)
            setTypeface(null, Typeface.BOLD)
            setOnClickListener { onClick() }
        }
    }

    private fun createSecondaryButton(label: String, onClick: () -> Unit): MaterialButton {
        return MaterialButton(context).apply {
            text = label
            isAllCaps = false
            setTextColor(colTextPrimary)
            setBackgroundColor(colRaised)
            cornerRadius = dp(10)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setOnClickListener { onClick() }
        }
    }

    private fun makeSectionHeader(title: String): TextView = TextView(context).apply {
        text = title
        setTextColor(colTextMuted)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        setTypeface(null, Typeface.BOLD)
        setPadding(0, dp(20), 0, dp(8))
    }

    private fun makeSmallLabel(title: String): TextView = TextView(context).apply {
        text = title
        setTextColor(colTextSecondary)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
    }

    private fun setViewTreeEnabled(view: View, enabled: Boolean) {
        view.isEnabled = enabled
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                setViewTreeEnabled(view.getChildAt(i), enabled)
            }
        }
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
            CalendarEvent(1L, "🟣 Deep Work Kotlin", "Fokus membangun fitur inti MarginTime v2.0", now, now + 60 * 60_000L, "sample_1"),
            CalendarEvent(2L, "🟢 Review & Refactor", "Audit performa overlay dan sinkronisasi iCal", now + 90 * 60_000L, now + 135 * 60_000L, "sample_2"),
            CalendarEvent(3L, "🔵 Riset Arsitektur", "Persiapan sprint dan dokumentasi rilis", now + 180 * 60_000L, now + 240 * 60_000L, "sample_3")
        )
    }
}
