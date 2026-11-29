package com.android.calendar.tasks

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

/** Reads unfolded VTODO components. Unsupported data is rejected rather than silently lost. */
internal object TaskIcalReader {
    data class Parsed(val entry: TaskIcalWriter.Entry, val localOnly: Boolean, val remoteOnly: Boolean)

    private data class Property(val value: String, val params: Map<String, String>)
    private data class DateValue(val millis: Long, val allDay: Boolean, val zone: ZoneId)
    private val date = DateTimeFormatter.ofPattern("uuuuMMdd", Locale.ROOT)
        .withResolverStyle(ResolverStyle.STRICT)
    private val time = DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss", Locale.ROOT)
        .withResolverStyle(ResolverStyle.STRICT)
    private val presets = setOf("FREQ=DAILY", "FREQ=WEEKLY", "FREQ=MONTHLY", "FREQ=YEARLY")
    private val fields = setOf(
        "UID", "SUMMARY", "DESCRIPTION", "URL", "DTSTART", "DUE", "DURATION",
        "DTSTAMP", "CREATED", "LAST-MODIFIED", "COMPLETED", "STATUS", "PERCENT-COMPLETE",
        "PRIORITY", "RRULE", "SEQUENCE", "X-ETAR-URL", "X-ETAR-DTSTART", "X-ETAR-TZID",
        "X-ETAR-RRULE", "X-ETAR-RECURRENCE-ANCHOR", "X-ETAR-REPEAT-MINUTE",
        "X-ETAR-TASK-COLOR", "X-ETAR-COUNTDOWN", "X-ETAR-ALARM-MINUTES", "X-ETAR-ALARM-RELATED"
    )

    @JvmStatic fun parse(lines: List<String>): Parsed = parse(lines, ZoneId.systemDefault())

    internal fun parse(lines: List<String>, defaultZone: ZoneId): Parsed {
        require(lines.firstOrNull().equals("BEGIN:VTODO", true) &&
            lines.lastOrNull().equals("END:VTODO", true))
        val props = linkedMapOf<String, Property>()
        val alarm = linkedMapOf<String, Property>()
        var inAlarm = false
        var sawAlarm = false
        for (line in lines.drop(1).dropLast(1)) {
            if (line.isBlank()) continue
            if (line.equals("BEGIN:VALARM", true)) {
                require(!sawAlarm && !inAlarm)
                sawAlarm = true
                inAlarm = true
            } else if (line.equals("END:VALARM", true)) {
                require(inAlarm)
                inAlarm = false
            } else {
                val (key, prop) = property(line)
                val map = if (inAlarm) alarm else props
                require(key in (if (inAlarm) setOf("ACTION", "TRIGGER", "DESCRIPTION") else fields))
                val allowedParams = when (key) {
                    "DTSTART", "DUE" -> setOf("VALUE", "TZID")
                    "TRIGGER" -> setOf("VALUE", "RELATED")
                    "SUMMARY", "DESCRIPTION" -> setOf("LANGUAGE")
                    else -> emptySet()
                }
                require(prop.params.keys.all { it in allowedParams })
                require(map.put(key, prop) == null)
            }
        }
        require(!inAlarm)
        fun raw(key: String) = props[key]?.value
        fun text(key: String) = raw(key)?.let(::unescape)
        fun number(key: String, range: IntRange): Int? =
            raw(key)?.toInt()?.also { require(it in range) }
        fun stamp(key: String): Long? = props[key]?.let {
            require(it.value.endsWith("Z") && it.params.isEmpty())
            parseDate(it, ZoneOffset.UTC).also { d -> require(!d.allDay) }.millis
        }

        val uid = requireNotNull(text("UID")).also { require(it.isNotBlank()) }
        val title = requireNotNull(text("SUMMARY")).also { require(it.isNotBlank()) }
        val startDate = props["DTSTART"]?.let { parseDate(it, defaultZone) }
        val dueDate = props["DUE"]?.let { parseDate(it, startDate?.zone ?: defaultZone) }
        require(startDate == null || dueDate == null || startDate.allDay == dueDate.allDay)
        require(startDate == null || dueDate == null || startDate.millis < dueDate.millis)
        val allDay = (startDate ?: dueDate)?.allDay ?: false
        val zone = text("X-ETAR-TZID")?.let(ZoneId::of)
            ?: (startDate ?: dueDate)?.zone?.takeUnless { allDay } ?: defaultZone
        val specialStart = stamp("X-ETAR-DTSTART")
        require(specialStart == null || (startDate == null && dueDate != null && specialStart == dueDate.millis))
        val start = startDate?.millis ?: specialStart
        var due = dueDate?.millis
        raw("DURATION")?.let {
            require(startDate != null && due == null && !allDay)
            val duration = duration(it)
            require(!duration.isNegative && !duration.isZero)
            val nominal = Regex("P(?:(\\d+)W|(?:(\\d+)D)?(?:T.*)?)").matchEntire(it)
            val days = nominal?.let { m ->
                if (m.groupValues[1].isNotEmpty()) Math.multiplyExact(m.groupValues[1].toLong(), 7L)
                else m.groupValues[2].ifEmpty { "0" }.toLong()
            } ?: 0L
            due = Instant.ofEpochMilli(startDate.millis).atZone(startDate.zone)
                .plusDays(days).plus(duration.minusDays(days)).toInstant().toEpochMilli()
        }

        val status = when (raw("STATUS")?.uppercase(Locale.ROOT)) {
            null, "NEEDS-ACTION" -> 0
            "IN-PROCESS" -> 1
            "COMPLETED" -> 2
            "CANCELLED" -> 3
            else -> error("Invalid status")
        }
        val percent = number("PERCENT-COMPLETE", 0..100) ?: if (status == 2) 100 else 0
        val rule = text("X-ETAR-RRULE") ?: raw("RRULE")
        val standardRule = raw("RRULE")
        require(standardRule == null || standardRule == rule)
        require(rule == null || rule in presets)
        require(standardRule == null || startDate != null)
        require(rule == null || (text("X-ETAR-RRULE") != null || startDate?.zone == dueDate?.zone || dueDate == null))

        var absolute: Long? = null
        var minutes: Int? = null
        var related: Int? = null
        if (sawAlarm) {
            require(alarm["ACTION"]?.value.equals("DISPLAY", true))
            val trigger = requireNotNull(alarm["TRIGGER"])
            if (trigger.params["VALUE"].equals("DATE-TIME", true)) {
                require(trigger.params["RELATED"] == null)
                require(trigger.value.endsWith("Z"))
                absolute = parseDate(trigger, ZoneOffset.UTC).also { require(!it.allDay) }.millis
            } else {
                require(trigger.params["VALUE"] == null || trigger.params["VALUE"].equals("DURATION", true))
                val seconds = duration(trigger.value).seconds
                require(seconds % 60 == 0L && seconds / 60 in -Int.MAX_VALUE.toLong()..Int.MAX_VALUE.toLong())
                minutes = -(seconds / 60).toInt()
                related = when (trigger.params["RELATED"]?.uppercase(Locale.ROOT)) {
                    null, "START" -> 2
                    "END" -> 1
                    else -> error("Invalid alarm relation")
                }
            }
        }
        val extMinutes = raw("X-ETAR-ALARM-MINUTES")?.toInt()
        val extRelated = number("X-ETAR-ALARM-RELATED", 1..2)
        require((extMinutes == null) == (extRelated == null))
        if (extMinutes != null) {
            require(absolute == null && (minutes == null || (minutes == extMinutes && related == extRelated)))
            minutes = extMinutes
            related = extRelated
        }
        require(minutes == null || (if (related == 1) due else start) != null)
        val anchor = stamp("X-ETAR-RECURRENCE-ANCHOR")
        val repeatMinute = number("X-ETAR-REPEAT-MINUTE", 0..1439)
        require(rule == null || due != null || start != null || absolute != null)
        val localOnly = specialStart != null || absolute != null || (rule != null && standardRule == null) ||
            (rule != null && (anchor != null || repeatMinute != null) &&
                (rule !in setOf("FREQ=DAILY", "FREQ=WEEKLY") || (!allDay && zone.normalized() != ZoneOffset.UTC)))
        val remoteOnly = standardRule in setOf("FREQ=MONTHLY", "FREQ=YEARLY") && text("X-ETAR-RRULE") == null
        require(!localOnly || !remoteOnly)
        return Parsed(TaskIcalWriter.Entry(
            uid = uid, title = title, notes = text("DESCRIPTION").orEmpty(),
            url = text("X-ETAR-URL") ?: raw("URL").orEmpty(),
            start = start, due = due, allDay = allDay, timezone = zone.id,
            status = status, completed = stamp("COMPLETED"), percent = percent,
            priority = number("PRIORITY", 0..9) ?: 0,
            rule = rule, created = stamp("CREATED"), modified = stamp("LAST-MODIFIED") ?: stamp("DTSTAMP"),
            alarmMinutes = minutes, alarmRelated = related, alarmAbsolute = absolute,
            color = raw("X-ETAR-TASK-COLOR")?.toInt(),
            countdown = raw("X-ETAR-COUNTDOWN")?.let { require(it == "TRUE" || it == "FALSE"); it == "TRUE" } ?: false,
            anchor = anchor, repeatMinute = repeatMinute
        ), localOnly, remoteOnly)
    }

    private fun property(line: String): Pair<String, Property> {
        // Find the value separator outside quoted parameter values.
        var quoted = false
        val colon = line.indices.firstOrNull {
            if (line[it] == '"') quoted = !quoted
            line[it] == ':' && !quoted
        } ?: error("Missing property separator")
        val head = line.substring(0, colon).split(';')
        val key = head.first().uppercase(Locale.ROOT)
        val params = linkedMapOf<String, String>()
        for (part in head.drop(1)) {
            val index = part.indexOf('=')
            require(index > 0)
            val name = part.substring(0, index).uppercase(Locale.ROOT)
            require(name in setOf("VALUE", "TZID", "RELATED", "LANGUAGE", "ALTREP"))
            require(params.put(name, part.substring(index + 1).removeSurrounding("\"")) == null)
            require(name != "ALTREP")
        }
        return key to Property(line.substring(colon + 1), params)
    }

    private fun parseDate(prop: Property, fallback: ZoneId): DateValue {
        val value = prop.value
        val kind = prop.params["VALUE"]?.uppercase(Locale.ROOT)
        require(kind == null || kind == "DATE" || kind == "DATE-TIME")
        val allDay = kind == "DATE" || (kind == null && value.matches(Regex("[0-9]{8}")))
        if (allDay) {
            require(prop.params["TZID"] == null)
            return DateValue(LocalDate.parse(value, date).atStartOfDay(ZoneOffset.UTC)
                .toInstant().toEpochMilli(), true, ZoneOffset.UTC)
        }
        val zone = if (value.endsWith("Z")) {
            require(prop.params["TZID"] == null)
            ZoneOffset.UTC
        } else prop.params["TZID"]?.let(ZoneId::of) ?: fallback
        val millis = LocalDateTime.parse(value.removeSuffix("Z"), time).atZone(zone).toInstant().toEpochMilli()
        return DateValue(millis, false, zone)
    }

    private fun duration(value: String): Duration {
        // java.time accepts day/hour/minute/second values; handle RFC week form too.
        val weeks = Regex("([+-]?)P([0-9]+)W").matchEntire(value)
        if (weeks != null) {
            val days = Math.multiplyExact(weeks.groupValues[2].toLong(), 7L)
            return Duration.ofDays(if (weeks.groupValues[1] == "-") -days else days)
        }
        require(value.matches(Regex("[+-]?P(?:[0-9]+D)?(?:T(?:[0-9]+H)?(?:[0-9]+M)?(?:[0-9]+S)?)?")))
        return Duration.parse(value)
    }

    private fun unescape(value: String): String = buildString {
        var index = 0
        while (index < value.length) {
            val ch = value[index++]
            if (ch != '\\') append(ch)
            else {
                require(index < value.length)
                append(when (val next = value[index++]) {
                    'n', 'N' -> '\n'
                    '\\', ',', ';' -> next
                    else -> error("Invalid text escape")
                })
            }
        }
    }
}
