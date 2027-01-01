package com.margintime.app

import android.content.Context
import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

data class CalendarEvent(
    val id: Long,
    val title: String,
    val description: String,
    val startMillis: Long,
    val endMillis: Long,
    val uid: String = ""
) {
    val stableKey: String
        get() = uid.ifBlank { "${id}_${startMillis}" }

    val groupKey: String
        get() = MarginPrefs.normalizeTitleGroup(title)
}

data class CardStyleConfig(
    val colorMode: String = MODE_FLAT, // FLAT | GRADIENT
    val flatColor: Int = Color.parseColor("#1D4ED8"),
    val gradColor1: Int = Color.parseColor("#2563EB"),
    val gradColor2: Int = Color.parseColor("#7C3AED"),
    val gradStyle: Int = 2, // 0:0deg, 1:90deg, 2:45deg, 3:135deg, 4:Radial
    val transparencyPercent: Int = 92,
    val glass3d: Boolean = true,
    val showDuration: Boolean = true,
    val showClockIcon: Boolean = true,
    val boxTimeTextColor: Int = Color.WHITE,
    val showNextCountdown: Boolean = true,
    val cornerRadiusDp: Int = 20,
    val borderWidthDp: Int = 1,
    val borderColor: Int = Color.parseColor("#60A5FA"),
    val textColorMode: String = TEXT_AUTO, // AUTO | WHITE | BLACK
    val fontSizeMode: String = FONT_NORMAL, // SMALL | NORMAL | LARGE
    val showDescription: Boolean = true,
    val showTimeRange: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("colorMode", colorMode)
        put("flatColor", flatColor)
        put("gradColor1", gradColor1)
        put("gradColor2", gradColor2)
        put("gradStyle", gradStyle)
        put("transparencyPercent", transparencyPercent)
        put("glass3d", glass3d)
        put("showDuration", showDuration)
        put("showClockIcon", showClockIcon)
        put("boxTimeTextColor", boxTimeTextColor)
        put("showNextCountdown", showNextCountdown)
        put("cornerRadiusDp", cornerRadiusDp)
        put("borderWidthDp", borderWidthDp)
        put("borderColor", borderColor)
        put("textColorMode", textColorMode)
        put("fontSizeMode", fontSizeMode)
        put("showDescription", showDescription)
        put("showTimeRange", showTimeRange)
    }

    companion object {
        const val MODE_FLAT = "FLAT"
        const val MODE_GRADIENT = "GRADIENT"
        const val TEXT_AUTO = "AUTO"
        const val TEXT_WHITE = "WHITE"
        const val TEXT_BLACK = "BLACK"
        const val FONT_SMALL = "SMALL"
        const val FONT_NORMAL = "NORMAL"
        const val FONT_LARGE = "LARGE"

        fun fromJson(obj: JSONObject?): CardStyleConfig {
            if (obj == null) return CardStyleConfig()
            val def = CardStyleConfig()
            return CardStyleConfig(
                colorMode = obj.optString("colorMode", def.colorMode),
                flatColor = obj.optInt("flatColor", def.flatColor),
                gradColor1 = obj.optInt("gradColor1", def.gradColor1),
                gradColor2 = obj.optInt("gradColor2", def.gradColor2),
                gradStyle = obj.optInt("gradStyle", def.gradStyle).coerceIn(0, 4),
                transparencyPercent = obj.optInt("transparencyPercent", def.transparencyPercent).coerceIn(20, 100),
                glass3d = obj.optBoolean("glass3d", def.glass3d),
                showDuration = obj.optBoolean("showDuration", def.showDuration),
                showClockIcon = obj.optBoolean("showClockIcon", def.showClockIcon),
                boxTimeTextColor = obj.optInt("boxTimeTextColor", def.boxTimeTextColor),
                showNextCountdown = obj.optBoolean("showNextCountdown", def.showNextCountdown),
                cornerRadiusDp = obj.optInt("cornerRadiusDp", def.cornerRadiusDp).coerceIn(4, 34),
                borderWidthDp = obj.optInt("borderWidthDp", def.borderWidthDp).coerceIn(0, 4),
                borderColor = obj.optInt("borderColor", def.borderColor),
                textColorMode = obj.optString("textColorMode", def.textColorMode),
                fontSizeMode = obj.optString("fontSizeMode", def.fontSizeMode),
                showDescription = obj.optBoolean("showDescription", def.showDescription),
                showTimeRange = obj.optBoolean("showTimeRange", def.showTimeRange)
            )
        }
    }
}

data class PillStyleConfig(
    val position: String = POS_RIGHT, // LEFT | CENTER | RIGHT
    val offsetX: Int = 0,
    val offsetY: Int = 0,
    val widthValue: Int = 56,  // 20..100
    val lengthValue: Int = 56, // 20..100
    val colorMode: String = COLOR_CARD, // FLAT | GRADIENT | CARD
    val color1: Int = Color.parseColor("#1D4ED8"),
    val color2: Int = Color.parseColor("#0EA5E9"),
    val contentMode: String = CONTENT_TITLE_REMAINING, // DURATION | REMAINING | BOTH | TITLE_REMAINING
    val transparencyPercent: Int = 90,
    val cornerRadiusDp: Int = 24,
    val fontSizeSp: Int = 11,
    val textColor: Int = Color.WHITE,
    val neonBorder: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("position", position)
        put("offsetX", offsetX)
        put("offsetY", offsetY)
        put("widthValue", widthValue)
        put("lengthValue", lengthValue)
        put("colorMode", colorMode)
        put("color1", color1)
        put("color2", color2)
        put("contentMode", contentMode)
        put("transparencyPercent", transparencyPercent)
        put("cornerRadiusDp", cornerRadiusDp)
        put("fontSizeSp", fontSizeSp)
        put("textColor", textColor)
        put("neonBorder", neonBorder)
    }

    companion object {
        const val POS_LEFT = "LEFT"
        const val POS_CENTER = "CENTER"
        const val POS_RIGHT = "RIGHT"
        const val COLOR_FLAT = "FLAT"
        const val COLOR_GRADIENT = "GRADIENT"
        const val COLOR_CARD = "CARD"
        const val CONTENT_DURATION = "DURATION"
        const val CONTENT_REMAINING = "REMAINING"
        const val CONTENT_BOTH = "BOTH"
        const val CONTENT_TITLE_REMAINING = "TITLE_REMAINING"

        fun fromJson(obj: JSONObject?): PillStyleConfig {
            if (obj == null) return PillStyleConfig()
            val def = PillStyleConfig()
            return PillStyleConfig(
                position = obj.optString("position", def.position),
                offsetX = obj.optInt("offsetX", def.offsetX).coerceIn(-120, 120),
                offsetY = obj.optInt("offsetY", def.offsetY).coerceIn(-60, 160),
                widthValue = obj.optInt("widthValue", def.widthValue).coerceIn(20, 100),
                lengthValue = obj.optInt("lengthValue", def.lengthValue).coerceIn(20, 100),
                colorMode = obj.optString("colorMode", def.colorMode),
                color1 = obj.optInt("color1", def.color1),
                color2 = obj.optInt("color2", def.color2),
                contentMode = obj.optString("contentMode", def.contentMode),
                transparencyPercent = obj.optInt("transparencyPercent", def.transparencyPercent).coerceIn(30, 100),
                cornerRadiusDp = obj.optInt("cornerRadiusDp", def.cornerRadiusDp).coerceIn(4, 40),
                fontSizeSp = obj.optInt("fontSizeSp", def.fontSizeSp).coerceIn(9, 16),
                textColor = obj.optInt("textColor", def.textColor),
                neonBorder = obj.optBoolean("neonBorder", def.neonBorder)
            )
        }
    }
}

data class MarginBarStyleConfig(
    val model: String = MODEL_FULL_WIDTH, // FULL_WIDTH | FLOATING
    val offsetX: Int = 0,
    val offsetY: Int = 0,
    val widthValue: Int = 55,  // height scale 20..100
    val lengthValue: Int = 60, // horizontal length scale 20..100
    val colorMode: String = COLOR_CARD, // FLAT | GRADIENT | CARD
    val color1: Int = Color.parseColor("#111827"),
    val color2: Int = Color.parseColor("#1D4ED8"),
    val contentMode: String = CONTENT_TITLE_REMAINING, // TITLE_ONLY | TITLE_REMAINING
    val transparencyPercent: Int = 88, // 85-90% AMOLED default
    val cornerRadiusDp: Int = 18,
    val glowShadow: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("model", model)
        put("offsetX", offsetX)
        put("offsetY", offsetY)
        put("widthValue", widthValue)
        put("lengthValue", lengthValue)
        put("colorMode", colorMode)
        put("color1", color1)
        put("color2", color2)
        put("contentMode", contentMode)
        put("transparencyPercent", transparencyPercent)
        put("cornerRadiusDp", cornerRadiusDp)
        put("glowShadow", glowShadow)
    }

    companion object {
        const val MODEL_FULL_WIDTH = "FULL_WIDTH"
        const val MODEL_FLOATING = "FLOATING"
        const val COLOR_FLAT = "FLAT"
        const val COLOR_GRADIENT = "GRADIENT"
        const val COLOR_CARD = "CARD"
        const val CONTENT_TITLE_ONLY = "TITLE_ONLY"
        const val CONTENT_TITLE_REMAINING = "TITLE_REMAINING"

        fun fromJson(obj: JSONObject?): MarginBarStyleConfig {
            if (obj == null) return MarginBarStyleConfig()
            val def = MarginBarStyleConfig()
            return MarginBarStyleConfig(
                model = obj.optString("model", def.model),
                offsetX = obj.optInt("offsetX", def.offsetX).coerceIn(-120, 120),
                offsetY = obj.optInt("offsetY", def.offsetY).coerceIn(-40, 140),
                widthValue = obj.optInt("widthValue", def.widthValue).coerceIn(20, 100),
                lengthValue = obj.optInt("lengthValue", def.lengthValue).coerceIn(20, 100),
                colorMode = obj.optString("colorMode", def.colorMode),
                color1 = obj.optInt("color1", def.color1),
                color2 = obj.optInt("color2", def.color2),
                contentMode = obj.optString("contentMode", def.contentMode),
                transparencyPercent = obj.optInt("transparencyPercent", def.transparencyPercent).coerceIn(40, 100),
                cornerRadiusDp = obj.optInt("cornerRadiusDp", def.cornerRadiusDp).coerceIn(0, 32),
                glowShadow = obj.optBoolean("glowShadow", def.glowShadow)
            )
        }
    }
}

data class AlarmCustomizeConfig(
    val descriptionMode: String = DESC_HALF, // NONE | HALF | FULL
    val titleInsideCardOnly: Boolean = true, // Default ON: hide duplicate top heading
    val snoozeMinutes: Int = 5,
    val warningText: String = DEFAULT_WARNING,
    val holdStartText: String = "",
    val motivationText: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("descriptionMode", descriptionMode)
        put("titleInsideCardOnly", titleInsideCardOnly)
        put("snoozeMinutes", snoozeMinutes)
        put("warningText", warningText)
        put("holdStartText", holdStartText)
        put("motivationText", motivationText)
    }

    companion object {
        const val DESC_NONE = "NONE"
        const val DESC_HALF = "HALF"
        const val DESC_FULL = "FULL"
        const val DEFAULT_WARNING =
            "Menunda sekarang hanya memindahkan beban ke nanti. Yakin mau mundur?"

        fun fromJson(obj: JSONObject?): AlarmCustomizeConfig {
            if (obj == null) return AlarmCustomizeConfig()
            val def = AlarmCustomizeConfig()
            return AlarmCustomizeConfig(
                descriptionMode = obj.optString("descriptionMode", def.descriptionMode),
                titleInsideCardOnly = obj.optBoolean("titleInsideCardOnly", def.titleInsideCardOnly),
                snoozeMinutes = obj.optInt("snoozeMinutes", def.snoozeMinutes).coerceIn(1, 60),
                warningText = obj.optString("warningText", def.warningText).take(80),
                holdStartText = obj.optString("holdStartText", def.holdStartText).take(80),
                motivationText = obj.optString("motivationText", def.motivationText).take(60)
            )
        }
    }
}

data class FullscreenAppRule(
    val packageName: String,
    val appName: String,
    val enabled: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("packageName", packageName)
        put("appName", appName)
        put("enabled", enabled)
    }

    companion object {
        fun fromJson(obj: JSONObject): FullscreenAppRule = FullscreenAppRule(
            packageName = obj.optString("packageName", ""),
            appName = obj.optString("appName", ""),
            enabled = obj.optBoolean("enabled", true)
        )
    }
}

data class SettingsConfig(
    val pilEnabled: Boolean = true,
    val marginBarEnabled: Boolean = true,
    // #PIL locked defaults per blueprint
    val pilAutoHideFullscreen: Boolean = false,
    val pilHideOnKeyboard: Boolean = false,
    val pilShowOnLockScreen: Boolean = true,
    val pilTapOpensApp: Boolean = false,
    val pilShowWhenEmpty: Boolean = false,
    val pilFullscreenApps: List<FullscreenAppRule> = defaultFullscreenApps(),
    // #MARGINBAR defaults
    val marginBarHideOnKeyboard: Boolean = true,
    val marginBarFullscreenApps: List<FullscreenAppRule> = defaultFullscreenApps(),
    // #ALARM defaults
    val vibrateOnAlarm: Boolean = true,
    val vibrateOnSnoozeFinish: Boolean = true,
    val alarmDurationSec: Int = 60, // Stored in seconds: 30, 60, 120, 300, or any custom >= 5s
    val replayEnabled: Boolean = false,
    val replayOffsetsSec: List<Int> = listOf(120, 300), // Offsets from initial alarm time in seconds
    val ringtoneUri: String = "",
    val ringtoneLabel: String = "Default Perangkat",
    val volumeFadeIn: Boolean = true,
    val bypassDnd: Boolean = false,
    // #DATA defaults
    val onboardingDone: Boolean = false,
    val icalUrl: String = "",
    val syncIntervalMin: Int = 30, // 15, 30, 60, 0(Manual)
    val lastSyncMillis: Long = 0L
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("pilEnabled", pilEnabled)
        put("marginBarEnabled", marginBarEnabled)
        put("pilAutoHideFullscreen", pilAutoHideFullscreen)
        put("pilHideOnKeyboard", pilHideOnKeyboard)
        put("pilShowOnLockScreen", pilShowOnLockScreen)
        put("pilTapOpensApp", pilTapOpensApp)
        put("pilShowWhenEmpty", pilShowWhenEmpty)
        put("pilFullscreenApps", JSONArray().apply { pilFullscreenApps.forEach { put(it.toJson()) } })
        put("marginBarHideOnKeyboard", marginBarHideOnKeyboard)
        put("marginBarFullscreenApps", JSONArray().apply { marginBarFullscreenApps.forEach { put(it.toJson()) } })
        put("vibrateOnAlarm", vibrateOnAlarm)
        put("vibrateOnSnoozeFinish", vibrateOnSnoozeFinish)
        put("alarmDurationSec", alarmDurationSec)
        put("replayEnabled", replayEnabled)
        put("replayOffsetsSec", JSONArray().apply { replayOffsetsSec.forEach { put(it) } })
        put("ringtoneUri", ringtoneUri)
        put("ringtoneLabel", ringtoneLabel)
        put("volumeFadeIn", volumeFadeIn)
        put("bypassDnd", bypassDnd)
        put("onboardingDone", onboardingDone)
        put("icalUrl", icalUrl)
        put("syncIntervalMin", syncIntervalMin)
        put("lastSyncMillis", lastSyncMillis)
    }

    companion object {
        fun defaultFullscreenApps(): List<FullscreenAppRule> = listOf(
            FullscreenAppRule("com.google.android.youtube", "YouTube", true),
            FullscreenAppRule("com.zhiliaoapp.musically", "TikTok", true),
            FullscreenAppRule("com.instagram.android", "Instagram", true),
            FullscreenAppRule("com.android.chrome", "Chrome / Browser", true),
            FullscreenAppRule("com.netflix.mediaclient", "Netflix", true)
        )

        private fun parseApps(arr: JSONArray?): List<FullscreenAppRule> {
            if (arr == null || arr.length() == 0) return defaultFullscreenApps()
            val list = mutableListOf<FullscreenAppRule>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val rule = FullscreenAppRule.fromJson(obj)
                if (rule.packageName.isNotBlank()) list.add(rule)
            }
            return list.ifEmpty { defaultFullscreenApps() }
        }

        private fun parseReplayOffsets(obj: JSONObject): List<Int> {
            val arr = obj.optJSONArray("replayOffsetsSec")
            if (arr != null) {
                val list = mutableListOf<Int>()
                for (i in 0 until arr.length()) {
                    val v = arr.optInt(i, 0)
                    if (v >= 5) list.add(v.coerceAtMost(3600))
                }
                return list
            }
            // Backward compatibility with legacy v2.1 prefs
            val oldMin = obj.optInt("replayIntervalMin", 0)
            val oldMax = obj.optInt("replayMaxCount", 0)
            if (oldMin > 0 && oldMax > 0) {
                return (1..oldMax.coerceIn(1, 5)).map { it * oldMin * 60 }
            }
            return listOf(120, 300)
        }

        fun fromJson(obj: JSONObject?): SettingsConfig {
            if (obj == null) return SettingsConfig()
            val def = SettingsConfig()
            return SettingsConfig(
                pilEnabled = obj.optBoolean("pilEnabled", def.pilEnabled),
                marginBarEnabled = obj.optBoolean("marginBarEnabled", def.marginBarEnabled),
                pilAutoHideFullscreen = obj.optBoolean("pilAutoHideFullscreen", def.pilAutoHideFullscreen),
                pilHideOnKeyboard = obj.optBoolean("pilHideOnKeyboard", def.pilHideOnKeyboard),
                pilShowOnLockScreen = obj.optBoolean("pilShowOnLockScreen", def.pilShowOnLockScreen),
                pilTapOpensApp = obj.optBoolean("pilTapOpensApp", def.pilTapOpensApp),
                pilShowWhenEmpty = obj.optBoolean("pilShowWhenEmpty", def.pilShowWhenEmpty),
                pilFullscreenApps = parseApps(obj.optJSONArray("pilFullscreenApps")),
                marginBarHideOnKeyboard = obj.optBoolean("marginBarHideOnKeyboard", def.marginBarHideOnKeyboard),
                marginBarFullscreenApps = parseApps(obj.optJSONArray("marginBarFullscreenApps")),
                vibrateOnAlarm = obj.optBoolean("vibrateOnAlarm", def.vibrateOnAlarm),
                vibrateOnSnoozeFinish = obj.optBoolean("vibrateOnSnoozeFinish", def.vibrateOnSnoozeFinish),
                alarmDurationSec = obj.optInt("alarmDurationSec", def.alarmDurationSec).coerceIn(5, 3600),
                replayEnabled = obj.optBoolean("replayEnabled", def.replayEnabled),
                replayOffsetsSec = parseReplayOffsets(obj),
                ringtoneUri = obj.optString("ringtoneUri", def.ringtoneUri),
                ringtoneLabel = obj.optString("ringtoneLabel", def.ringtoneLabel),
                volumeFadeIn = obj.optBoolean("volumeFadeIn", def.volumeFadeIn),
                bypassDnd = obj.optBoolean("bypassDnd", def.bypassDnd),
                onboardingDone = obj.optBoolean("onboardingDone", def.onboardingDone),
                icalUrl = obj.optString("icalUrl", def.icalUrl),
                syncIntervalMin = obj.optInt("syncIntervalMin", def.syncIntervalMin),
                lastSyncMillis = obj.optLong("lastSyncMillis", def.lastSyncMillis)
            )
        }
    }
}

object MarginPrefs {

    private const val PREF_NAME = "margintime_v2_prefs"
    private const val KEY_DEFAULT_CARD = "default_card_style"
    private const val KEY_GROUP_CARD_STYLES = "group_card_styles"
    private const val KEY_EVENT_CARD_OVERRIDES = "event_card_overrides"
    private const val KEY_PILL_STYLE = "pill_style"
    private const val KEY_MARGINBAR_STYLE = "marginbar_style"
    private const val KEY_ALARM_CUSTOM = "alarm_custom"
    private const val KEY_SETTINGS = "settings_config"
    private const val KEY_CACHED_ICAL_EVENTS = "cached_ical_events"
    private const val KEY_ICAL_HASH = "cached_ical_hash"
    private const val KEY_HOME_NEEDS_REFRESH = "home_needs_refresh_badge"

    private val flatAutoPalette = intArrayOf(
        Color.parseColor("#2563EB"),
        Color.parseColor("#00C853"),
        Color.parseColor("#7C3AED"),
        Color.parseColor("#0891B2"),
        Color.parseColor("#EA580C"),
        Color.parseColor("#DB2777"),
        Color.parseColor("#0D9488"),
        Color.parseColor("#4F46E5")
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun normalizeTitleGroup(title: String): String {
        return title.lowercase()
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { "default" }
    }

    fun autoFlatColorForTitle(title: String): Int {
        return when {
            title.contains("🟣") -> Color.parseColor("#9C27B0")
            title.contains("🟢") -> Color.parseColor("#00C853")
            title.contains("🔴") -> Color.parseColor("#E53935")
            title.contains("🔵") -> Color.parseColor("#2979FF")
            title.contains("🟡") -> Color.parseColor("#D4A017")
            title.contains("🟠") -> Color.parseColor("#FB8C00")
            else -> {
                val group = normalizeTitleGroup(title)
                flatAutoPalette[abs(group.hashCode()) % flatAutoPalette.size]
            }
        }
    }

    fun getDefaultCardStyle(context: Context): CardStyleConfig {
        val raw = prefs(context).getString(KEY_DEFAULT_CARD, null) ?: return CardStyleConfig()
        return try {
            CardStyleConfig.fromJson(JSONObject(raw))
        } catch (_: Exception) {
            CardStyleConfig()
        }
    }

    fun getCardStyleForEvent(context: Context, event: CalendarEvent): CardStyleConfig {
        val overrides = readStyleMap(context, KEY_EVENT_CARD_OVERRIDES)
        overrides[event.stableKey]?.let { return it }

        val groupStyles = readStyleMap(context, KEY_GROUP_CARD_STYLES)
        groupStyles[event.groupKey]?.let { return it }

        val base = getDefaultCardStyle(context)
        return base.copy(flatColor = autoFlatColorForTitle(event.title))
    }

    fun saveCardStyleForEvent(
        context: Context,
        event: CalendarEvent,
        style: CardStyleConfig,
        applyToSimilarTitles: Boolean
    ) {
        val overrides = readStyleMap(context, KEY_EVENT_CARD_OVERRIDES).toMutableMap()
        val groups = readStyleMap(context, KEY_GROUP_CARD_STYLES).toMutableMap()

        if (applyToSimilarTitles) {
            groups[event.groupKey] = style
            overrides.remove(event.stableKey)
        } else {
            overrides[event.stableKey] = style
            if (!groups.containsKey(event.groupKey)) {
                groups[event.groupKey] = style
            }
        }

        writeStyleMap(context, KEY_EVENT_CARD_OVERRIDES, overrides)
        writeStyleMap(context, KEY_GROUP_CARD_STYLES, groups)
        setHomeNeedsRefreshBadge(context, true)
    }

    fun resetCardStyleForEvent(context: Context, event: CalendarEvent) {
        val overrides = readStyleMap(context, KEY_EVENT_CARD_OVERRIDES).toMutableMap()
        val groups = readStyleMap(context, KEY_GROUP_CARD_STYLES).toMutableMap()
        overrides.remove(event.stableKey)
        groups.remove(event.groupKey)
        writeStyleMap(context, KEY_EVENT_CARD_OVERRIDES, overrides)
        writeStyleMap(context, KEY_GROUP_CARD_STYLES, groups)
        setHomeNeedsRefreshBadge(context, true)
    }

    private fun readStyleMap(context: Context, key: String): Map<String, CardStyleConfig> {
        val raw = prefs(context).getString(key, null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val result = mutableMapOf<String, CardStyleConfig>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                result[k] = CardStyleConfig.fromJson(obj.optJSONObject(k))
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun writeStyleMap(context: Context, key: String, map: Map<String, CardStyleConfig>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v.toJson()) }
        prefs(context).edit().putString(key, obj.toString()).apply()
    }

    fun getPillStyle(context: Context): PillStyleConfig {
        val raw = prefs(context).getString(KEY_PILL_STYLE, null) ?: return PillStyleConfig()
        return try {
            PillStyleConfig.fromJson(JSONObject(raw))
        } catch (_: Exception) {
            PillStyleConfig()
        }
    }

    fun savePillStyle(context: Context, style: PillStyleConfig) {
        prefs(context).edit().putString(KEY_PILL_STYLE, style.toJson().toString()).apply()
        setHomeNeedsRefreshBadge(context, true)
    }

    fun getMarginBarStyle(context: Context): MarginBarStyleConfig {
        val raw = prefs(context).getString(KEY_MARGINBAR_STYLE, null) ?: return MarginBarStyleConfig()
        return try {
            MarginBarStyleConfig.fromJson(JSONObject(raw))
        } catch (_: Exception) {
            MarginBarStyleConfig()
        }
    }

    fun saveMarginBarStyle(context: Context, style: MarginBarStyleConfig) {
        prefs(context).edit().putString(KEY_MARGINBAR_STYLE, style.toJson().toString()).apply()
        setHomeNeedsRefreshBadge(context, true)
    }

    fun getAlarmCustom(context: Context): AlarmCustomizeConfig {
        val raw = prefs(context).getString(KEY_ALARM_CUSTOM, null) ?: return AlarmCustomizeConfig()
        return try {
            AlarmCustomizeConfig.fromJson(JSONObject(raw))
        } catch (_: Exception) {
            AlarmCustomizeConfig()
        }
    }

    fun saveAlarmCustom(context: Context, config: AlarmCustomizeConfig) {
        prefs(context).edit().putString(KEY_ALARM_CUSTOM, config.toJson().toString()).apply()
        setHomeNeedsRefreshBadge(context, true)
    }

    fun getSettings(context: Context): SettingsConfig {
        val raw = prefs(context).getString(KEY_SETTINGS, null) ?: return SettingsConfig()
        return try {
            SettingsConfig.fromJson(JSONObject(raw))
        } catch (_: Exception) {
            SettingsConfig()
        }
    }

    fun saveSettings(context: Context, config: SettingsConfig) {
        prefs(context).edit().putString(KEY_SETTINGS, config.toJson().toString()).apply()
    }

    fun isHomeNeedsRefreshBadge(context: Context): Boolean {
        return prefs(context).getBoolean(KEY_HOME_NEEDS_REFRESH, false)
    }

    fun setHomeNeedsRefreshBadge(context: Context, needs: Boolean) {
        prefs(context).edit().putBoolean(KEY_HOME_NEEDS_REFRESH, needs).apply()
    }

    fun getCachedIcalEvents(context: Context): List<CalendarEvent> {
        val raw = prefs(context).getString(KEY_CACHED_ICAL_EVENTS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<CalendarEvent>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(
                    CalendarEvent(
                        id = obj.optLong("id", i.toLong()),
                        title = obj.optString("title", "Tanpa Judul"),
                        description = obj.optString("description", ""),
                        startMillis = obj.optLong("startMillis", 0L),
                        endMillis = obj.optLong("endMillis", 0L),
                        uid = obj.optString("uid", "")
                    )
                )
            }
            list.sortedBy { it.startMillis }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCachedIcalEvents(context: Context, events: List<CalendarEvent>): Boolean {
        val arr = JSONArray()
        events.sortedBy { it.startMillis }.forEach { ev ->
            arr.put(
                JSONObject().apply {
                    put("id", ev.id)
                    put("title", ev.title)
                    put("description", ev.description)
                    put("startMillis", ev.startMillis)
                    put("endMillis", ev.endMillis)
                    put("uid", ev.uid)
                }
            )
        }
        val serialized = arr.toString()
        val newHash = serialized.hashCode()
        val oldHash = prefs(context).getInt(KEY_ICAL_HASH, 0)
        val changed = oldHash != 0 && oldHash != newHash

        prefs(context).edit()
            .putString(KEY_CACHED_ICAL_EVENTS, serialized)
            .putInt(KEY_ICAL_HASH, newHash)
            .apply()

        if (changed) {
            setHomeNeedsRefreshBadge(context, true)
        }
        return changed
    }

    fun clearScheduleCache(context: Context) {
        prefs(context).edit()
            .remove(KEY_CACHED_ICAL_EVENTS)
            .remove(KEY_ICAL_HASH)
            .apply()
        val s = getSettings(context).copy(lastSyncMillis = 0L)
        saveSettings(context, s)
        setHomeNeedsRefreshBadge(context, true)
    }

    fun resetAllData(context: Context) {
        prefs(context).edit().clear().apply()
    }

    fun exportAllJson(context: Context): String {
        val root = JSONObject().apply {
            put("app", "MarginTime")
            put("schemaVersion", 2)
            put("defaultCard", getDefaultCardStyle(context).toJson())
            put("groupCardStyles", JSONObject(prefs(context).getString(KEY_GROUP_CARD_STYLES, "{}") ?: "{}"))
            put("eventCardOverrides", JSONObject(prefs(context).getString(KEY_EVENT_CARD_OVERRIDES, "{}") ?: "{}"))
            put("pillStyle", getPillStyle(context).toJson())
            put("marginBarStyle", getMarginBarStyle(context).toJson())
            put("alarmCustom", getAlarmCustom(context).toJson())
            put("settings", getSettings(context).toJson())
        }
        return root.toString(2)
    }

    fun importAllJson(context: Context, rawJson: String): Boolean {
        return try {
            val root = JSONObject(rawJson)
            val editor = prefs(context).edit()
            root.optJSONObject("defaultCard")?.let {
                editor.putString(KEY_DEFAULT_CARD, CardStyleConfig.fromJson(it).toJson().toString())
            }
            root.optJSONObject("groupCardStyles")?.let {
                editor.putString(KEY_GROUP_CARD_STYLES, it.toString())
            }
            root.optJSONObject("eventCardOverrides")?.let {
                editor.putString(KEY_EVENT_CARD_OVERRIDES, it.toString())
            }
            root.optJSONObject("pillStyle")?.let {
                editor.putString(KEY_PILL_STYLE, PillStyleConfig.fromJson(it).toJson().toString())
            }
            root.optJSONObject("marginBarStyle")?.let {
                editor.putString(KEY_MARGINBAR_STYLE, MarginBarStyleConfig.fromJson(it).toJson().toString())
            }
            root.optJSONObject("alarmCustom")?.let {
                editor.putString(KEY_ALARM_CUSTOM, AlarmCustomizeConfig.fromJson(it).toJson().toString())
            }
            root.optJSONObject("settings")?.let {
                editor.putString(KEY_SETTINGS, SettingsConfig.fromJson(it).toJson().toString())
            }
            editor.putBoolean(KEY_HOME_NEEDS_REFRESH, true)
            editor.apply()
            true
        } catch (_: Exception) {
            false
        }
    }
}
