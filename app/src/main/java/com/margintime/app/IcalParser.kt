package com.margintime.app

import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object IcalParser {

    fun downloadAndParse(
        urlString: String,
        windowStartMillis: Long,
        windowEndMillis: Long
    ): List<CalendarEvent> {
        val raw = fetchIcsText(urlString.trim())
        return parseIcs(raw, windowStartMillis, windowEndMillis)
    }

    fun parseIcs(
        icsContent: String,
        windowStartMillis: Long,
        windowEndMillis: Long
    ): List<CalendarEvent> {
        // Unfold RFC 5545 folded lines (CRLF/LF followed by space or tab)
        val normalized = icsContent.replace("\r\n", "\n").replace("\r", "\n")
        val rawLines = normalized.split("\n")
        val lines = mutableListOf<String>()
        for (line in rawLines) {
            if ((line.startsWith(" ") || line.startsWith("\t")) && lines.isNotEmpty()) {
                lines[lines.lastIndex] = lines.last() + line.substring(1)
            } else {
                lines.add(line)
            }
        }

        val results = mutableListOf<CalendarEvent>()
        var inEvent = false
        var uid = ""
        var summary = ""
        var description = ""
        var dtStartRaw = ""
        var dtStartParams = ""
        var dtEndRaw = ""
        var dtEndParams = ""
        var durationRaw = ""
        var rruleRaw = ""

        for (line in lines) {
            when {
                line == "BEGIN:VEVENT" -> {
                    inEvent = true
                    uid = ""
                    summary = ""
                    description = ""
                    dtStartRaw = ""
                    dtStartParams = ""
                    dtEndRaw = ""
                    dtEndParams = ""
                    durationRaw = ""
                    rruleRaw = ""
                }

                line == "END:VEVENT" && inEvent -> {
                    inEvent = false
                    if (!isAllDay(dtStartParams, dtStartRaw) && dtStartRaw.isNotBlank()) {
                        val startMillis = parseDateTimeMillis(dtStartRaw, dtStartParams)
                        if (startMillis > 0L) {
                            val endMillis = when {
                                dtEndRaw.isNotBlank() -> parseDateTimeMillis(dtEndRaw, dtEndParams)
                                durationRaw.isNotBlank() -> startMillis + parseDurationMillis(durationRaw)
                                else -> startMillis + 60 * 60_000L
                            }.coerceAtLeast(startMillis + 60_000L)

                            val cleanTitle = unescapeIcalText(summary).trim().ifBlank { "Tanpa Judul" }
                            val cleanDesc = unescapeIcalText(description).trim()
                            val baseId = abs(uid.ifBlank { "${cleanTitle}_$startMillis" }.hashCode()).toLong()

                            if (rruleRaw.isBlank()) {
                                if (endMillis >= windowStartMillis && startMillis <= windowEndMillis) {
                                    results.add(
                                        CalendarEvent(
                                            id = baseId,
                                            title = cleanTitle,
                                            description = cleanDesc,
                                            startMillis = startMillis,
                                            endMillis = endMillis,
                                            uid = "${uid}_$startMillis"
                                        )
                                    )
                                }
                            } else {
                                expandRrule(
                                    baseId = baseId,
                                    uid = uid,
                                    title = cleanTitle,
                                    description = cleanDesc,
                                    startMillis = startMillis,
                                    durationMillis = endMillis - startMillis,
                                    rrule = rruleRaw,
                                    windowStartMillis = windowStartMillis,
                                    windowEndMillis = windowEndMillis,
                                    out = results
                                )
                            }
                        }
                    }
                }

                inEvent -> {
                    val colonIdx = line.indexOf(':')
                    if (colonIdx <= 0) continue
                    val left = line.substring(0, colonIdx)
                    val value = line.substring(colonIdx + 1)
                    val semiIdx = left.indexOf(';')
                    val propName = (if (semiIdx >= 0) left.substring(0, semiIdx) else left)
                        .uppercase(Locale.US)
                    val params = if (semiIdx >= 0) left.substring(semiIdx + 1) else ""

                    when (propName) {
                        "UID" -> uid = value.trim()
                        "SUMMARY" -> summary = value
                        "DESCRIPTION" -> description = value
                        "DTSTART" -> {
                            dtStartRaw = value.trim()
                            dtStartParams = params
                        }
                        "DTEND" -> {
                            dtEndRaw = value.trim()
                            dtEndParams = params
                        }
                        "DURATION" -> durationRaw = value.trim()
                        "RRULE" -> rruleRaw = value.trim()
                    }
                }
            }
        }

        return results.sortedBy { it.startMillis }
    }

    private fun isAllDay(params: String, rawValue: String): Boolean {
        if (params.uppercase(Locale.US).contains("VALUE=DATE")) return true
        return rawValue.length == 8 && rawValue.all { it.isDigit() }
    }

    private fun parseDateTimeMillis(raw: String, params: String): Long {
        val cleaned = raw.trim()
        return try {
            when {
                cleaned.endsWith("Z") -> {
                    val fmt = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }
                    fmt.parse(cleaned)?.time ?: 0L
                }

                cleaned.contains("T") -> {
                    val tzId = extractTzId(params)
                    val tz = if (tzId != null) TimeZone.getTimeZone(tzId) else TimeZone.getDefault()
                    val fmt = SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.US).apply {
                        timeZone = tz
                    }
                    fmt.parse(cleaned)?.time ?: 0L
                }

                else -> 0L
            }
        } catch (_: Exception) {
            0L
        }
    }

    private fun extractTzId(params: String): String? {
        if (params.isBlank()) return null
        params.split(";").forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0 && part.substring(0, idx).equals("TZID", ignoreCase = true)) {
                return part.substring(idx + 1).trim().trim('"')
            }
        }
        return null
    }

    private fun parseDurationMillis(raw: String): Long {
        // Basic ISO 8601 duration like PT1H30M or PT45M
        val regex = Regex("P(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?")
        val match = regex.matchEntire(raw.uppercase(Locale.US)) ?: return 60 * 60_000L
        val days = match.groupValues[1].toLongOrNull() ?: 0L
        val hours = match.groupValues[2].toLongOrNull() ?: 0L
        val mins = match.groupValues[3].toLongOrNull() ?: 0L
        val secs = match.groupValues[4].toLongOrNull() ?: 0L
        val total = ((days * 24 + hours) * 60 + mins) * 60_000L + secs * 1000L
        return if (total > 0L) total else 60 * 60_000L
    }

    private fun expandRrule(
        baseId: Long,
        uid: String,
        title: String,
        description: String,
        startMillis: Long,
        durationMillis: Long,
        rrule: String,
        windowStartMillis: Long,
        windowEndMillis: Long,
        out: MutableList<CalendarEvent>
    ) {
        val parts = mutableMapOf<String, String>()
        rrule.split(";").forEach { item ->
            val idx = item.indexOf('=')
            if (idx > 0) {
                parts[item.substring(0, idx).uppercase(Locale.US)] =
                    item.substring(idx + 1).uppercase(Locale.US)
            }
        }

        val freq = parts["FREQ"] ?: return
        val interval = (parts["INTERVAL"]?.toIntOrNull() ?: 1).coerceAtLeast(1)
        val countLimit = parts["COUNT"]?.toIntOrNull() ?: 1200
        val untilMillis = parts["UNTIL"]?.let { raw ->
            if (raw.length == 8) {
                try {
                    SimpleDateFormat("yyyyMMdd", Locale.US).parse(raw)?.time?.plus(86_399_000L)
                } catch (_: Exception) {
                    null
                }
            } else {
                parseDateTimeMillis(raw, "")
            }
        } ?: Long.MAX_VALUE

        val maxEnd = minOf(windowEndMillis, untilMillis)
        if (startMillis > maxEnd) return

        val byDays = parts["BYDAY"]?.split(",")?.mapNotNull { dayCodeToCalendarDay(it) }?.toSet()
        val cal = Calendar.getInstance().apply { timeInMillis = startMillis }

        var occurrences = 0
        var guard = 0

        if (freq == "DAILY") {
            while (cal.timeInMillis <= maxEnd && occurrences < countLimit && guard < 1500) {
                guard++
                val s = cal.timeInMillis
                val e = s + durationMillis
                occurrences++
                if (e >= windowStartMillis && s <= windowEndMillis) {
                    out.add(CalendarEvent(baseId, title, description, s, e, "${uid}_$s"))
                }
                cal.add(Calendar.DAY_OF_YEAR, interval)
            }
        } else if (freq == "WEEKLY") {
            val targetDays = if (byDays.isNullOrEmpty()) {
                setOf(cal.get(Calendar.DAY_OF_WEEK))
            } else {
                byDays
            }
            val weekStart = Calendar.getInstance().apply {
                timeInMillis = startMillis
                set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
            }
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            val minute = cal.get(Calendar.MINUTE)
            val second = cal.get(Calendar.SECOND)

            while (weekStart.timeInMillis <= maxEnd && occurrences < countLimit && guard < 400) {
                guard++
                for (d in 0 until 7) {
                    val candidate = Calendar.getInstance().apply {
                        timeInMillis = weekStart.timeInMillis
                        add(Calendar.DAY_OF_YEAR, d)
                        set(Calendar.HOUR_OF_DAY, hour)
                        set(Calendar.MINUTE, minute)
                        set(Calendar.SECOND, second)
                        set(Calendar.MILLISECOND, 0)
                    }
                    if (!targetDays.contains(candidate.get(Calendar.DAY_OF_WEEK))) continue
                    val s = candidate.timeInMillis
                    if (s < startMillis || s > maxEnd) continue
                    occurrences++
                    if (occurrences > countLimit) break
                    val e = s + durationMillis
                    if (e >= windowStartMillis && s <= windowEndMillis) {
                        out.add(CalendarEvent(baseId, title, description, s, e, "${uid}_$s"))
                    }
                }
                weekStart.add(Calendar.WEEK_OF_YEAR, interval)
            }
        } else if (freq == "MONTHLY") {
            while (cal.timeInMillis <= maxEnd && occurrences < countLimit && guard < 120) {
                guard++
                val s = cal.timeInMillis
                val e = s + durationMillis
                occurrences++
                if (e >= windowStartMillis && s <= windowEndMillis) {
                    out.add(CalendarEvent(baseId, title, description, s, e, "${uid}_$s"))
                }
                cal.add(Calendar.MONTH, interval)
            }
        } else {
            if (startMillis + durationMillis >= windowStartMillis && startMillis <= windowEndMillis) {
                out.add(CalendarEvent(baseId, title, description, startMillis, startMillis + durationMillis, "${uid}_$startMillis"))
            }
        }
    }

    private fun dayCodeToCalendarDay(code: String): Int? = when (code.takeLast(2)) {
        "SU" -> Calendar.SUNDAY
        "MO" -> Calendar.MONDAY
        "TU" -> Calendar.TUESDAY
        "WE" -> Calendar.WEDNESDAY
        "TH" -> Calendar.THURSDAY
        "FR" -> Calendar.FRIDAY
        "SA" -> Calendar.SATURDAY
        else -> null
    }

    private fun unescapeIcalText(raw: String): String {
        return raw
            .replace("\\n", "\n")
            .replace("\\N", "\n")
            .replace("\\,", ",")
            .replace("\\;", ";")
            .replace("\\\\", "\\")
    }

    private fun fetchIcsText(initialUrl: String): String {
        var currentUrl = initialUrl
        repeat(5) {
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "MarginTime-Android/${BuildConfig.VERSION_NAME}")
            }
            try {
                val code = connection.responseCode
                if (code in 300..399) {
                    currentUrl = connection.getHeaderField("Location")
                        ?: throw IllegalStateException("Redirect tanpa Location")
                } else if (code in 200..299) {
                    return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else {
                    throw IllegalStateException("HTTP $code")
                }
            } finally {
                connection.disconnect()
            }
        }
        throw IllegalStateException("Terlalu banyak redirect")
    }
}
