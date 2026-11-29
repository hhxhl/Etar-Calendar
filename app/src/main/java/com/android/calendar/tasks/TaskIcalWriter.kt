package com.android.calendar.tasks

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Serializes a task snapshot without Android dependencies or database access. */
internal object TaskIcalWriter {
    data class Entry(
        val uid: String,
        val title: String,
        val notes: String = "",
        val url: String = "",
        val start: Long? = null,
        val due: Long? = null,
        val allDay: Boolean = false,
        val timezone: String? = null,
        val status: Int = 0,
        val completed: Long? = null,
        val percent: Int = 0,
        val priority: Int = 0,
        val rule: String? = null,
        val created: Long? = null,
        val modified: Long? = null,
        val alarmMinutes: Int? = null,
        val alarmRelated: Int? = null,
        val alarmAbsolute: Long? = null,
        val color: Int? = null,
        val countdown: Boolean = false,
        val anchor: Long? = null,
        val repeatMinute: Int? = null,
        val recurrenceDates: String? = null,
        val exceptionDates: String? = null
    )

    private val date = DateTimeFormatter.ofPattern("uuuuMMdd", Locale.ROOT).withZone(ZoneOffset.UTC)
    private val time = DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss'Z'", Locale.ROOT).withZone(ZoneOffset.UTC)

    fun serialize(name: String, color: Int, entries: List<Entry>, exportedAt: Long): String = buildString {
        line("BEGIN:VCALENDAR")
        line("VERSION:2.0")
        line("PRODID:-//Etar//ws.xsoh.etar")
        line("CALSCALE:GREGORIAN")
        text("X-WR-CALNAME", name)
        if (color != 0) line("X-ETAR-LIST-COLOR:$color")
        entries.forEach { entry ->
            line("BEGIN:VTODO")
            text("UID", entry.uid)
            instant("DTSTAMP", entry.modified ?: entry.created ?: exportedAt)
            text("SUMMARY", entry.title)
            if (entry.notes.isNotEmpty()) text("DESCRIPTION", entry.notes)
            if (entry.url.isNotEmpty()) {
                // Keep malformed or non-URI user input without creating invalid content lines.
                val uri = runCatching { java.net.URI(entry.url) }.getOrNull()
                if (uri != null && uri.isAbsolute) line("URL:" + uri.toASCIIString())
                else text("X-ETAR-URL", entry.url)
            }
            // RFC 5545 requires DUE to be strictly later than DTSTART when both exist.
            // Preserve a same-time start as Etar metadata instead of inventing a time.
            val validStart = entry.start != null && (entry.due == null || entry.start < entry.due)
            if (validStart) taskDate("DTSTART", entry.start!!, entry.allDay)
            else entry.start?.let { instant("X-ETAR-DTSTART", it) }
            entry.due?.let { taskDate("DUE", it, entry.allDay) }
            entry.timezone?.let { text("X-ETAR-TZID", it) }
            line("STATUS:" + when (entry.status) {
                1 -> "IN-PROCESS"
                2 -> "COMPLETED"
                3 -> "CANCELLED"
                else -> "NEEDS-ACTION"
            })
            line("PERCENT-COMPLETE:" + entry.percent.coerceIn(0, 100))
            line("PRIORITY:" + entry.priority.coerceIn(0, 9))
            entry.completed?.let { instant("COMPLETED", it) }
            entry.created?.let { instant("CREATED", it) }
            entry.modified?.let { instant("LAST-MODIFIED", it) }
            // Due-only and reminder-only recurrence has no RFC 5545 DTSTART.
            // Keep the original rule in an extension rather than inventing a start date.
            entry.rule?.takeIf { it.isNotBlank() }?.let {
                text("X-ETAR-RRULE", it)
                // Etar's local preset recurrence can clamp month ends or preserve
                // wall-clock time across DST. Only emit a standard rule when its
                // semantics match the exported DTSTART and the local schedule.
                if (validStart && (entry.allDay || entry.timezone in setOf("UTC", "Etc/UTC", "GMT"))
                    && it in setOf("FREQ=DAILY", "FREQ=WEEKLY")) line("RRULE:$it")
            }
            entry.recurrenceDates?.takeIf { it.isNotBlank() }?.let { text("X-ETAR-RDATE", it) }
            entry.exceptionDates?.takeIf { it.isNotBlank() }?.let { text("X-ETAR-EXDATE", it) }
            entry.anchor?.let { instant("X-ETAR-RECURRENCE-ANCHOR", it) }
            entry.repeatMinute?.let { line("X-ETAR-REPEAT-MINUTE:$it") }
            entry.color?.takeIf { it != 0 }?.let { line("X-ETAR-TASK-COLOR:$it") }
            if (entry.countdown) line("X-ETAR-COUNTDOWN:TRUE")

            val trigger = when {
                entry.alarmAbsolute != null -> "TRIGGER;VALUE=DATE-TIME:" +
                    time.format(Instant.ofEpochMilli(entry.alarmAbsolute))
                entry.alarmMinutes != null && entry.alarmRelated == 1 && entry.due != null ->
                    "TRIGGER;RELATED=END:" + duration(entry.alarmMinutes)
                entry.alarmMinutes != null && entry.alarmRelated == 2 && validStart ->
                    "TRIGGER;RELATED=START:" + duration(entry.alarmMinutes)
                entry.alarmMinutes != null && entry.alarmRelated == 2 && entry.start != null ->
                    // The original start is stored as an extension, so a relative standard
                    // trigger would refer to a missing DTSTART. Retain the actual alarm below.
                    null
                else -> null
            }
            if (trigger != null) {
                line("BEGIN:VALARM")
                line("ACTION:DISPLAY")
                line(trigger)
                text("DESCRIPTION", entry.title)
                line("END:VALARM")
            }
            if (entry.alarmMinutes != null && entry.alarmRelated != null) {
                line("X-ETAR-ALARM-MINUTES:" + entry.alarmMinutes)
                line("X-ETAR-ALARM-RELATED:" + entry.alarmRelated)
            }
            line("END:VTODO")
        }
        line("END:VCALENDAR")
    }

    private fun duration(minutes: Int): String =
        (if (minutes > 0) "-" else "") + "PT" + kotlin.math.abs(minutes.toLong()) + "M"

    private fun StringBuilder.taskDate(key: String, millis: Long, allDay: Boolean) {
        if (allDay) line("$key;VALUE=DATE:" + date.format(Instant.ofEpochMilli(millis)))
        else instant(key, millis)
    }

    private fun StringBuilder.instant(key: String, millis: Long) {
        line("$key:" + time.format(Instant.ofEpochMilli(millis)))
    }

    private fun StringBuilder.text(key: String, value: String) {
        val escaped = value.replace("\\", "\\\\").replace("\r\n", "\n")
            .replace("\r", "\n").replace("\n", "\\n").replace(";", "\\;").replace(",", "\\,")
        line("$key:$escaped")
    }

    /** Fold at 75 UTF-8 octets, never splitting a Unicode code point. */
    private fun StringBuilder.line(value: String) {
        require(!value.contains('\r') && !value.contains('\n'))
        var offset = 0
        var width = 0
        while (offset < value.length) {
            val point = value.codePointAt(offset)
            val chars = String(Character.toChars(point))
            val bytes = chars.toByteArray(Charsets.UTF_8).size
            if (width + bytes > 75) {
                append("\r\n ")
                width = 1
            }
            append(chars)
            width += bytes
            offset += Character.charCount(point)
        }
        append("\r\n")
    }
}
