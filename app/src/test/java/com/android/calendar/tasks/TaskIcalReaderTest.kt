package com.android.calendar.tasks

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class TaskIcalReaderTest {
    private val stamp = Instant.parse("2026-11-29T00:00:00Z").toEpochMilli()

    private fun parse(vararg lines: String) = TaskIcalReader.parse(
        listOf("BEGIN:VTODO", "UID:task-1", "SUMMARY:task") + lines + "END:VTODO",
        ZoneOffset.UTC
    )

    private fun roundTrip(entry: TaskIcalWriter.Entry): TaskIcalReader.Parsed {
        val lines = TaskIcalWriter.serialize("个人", 0, listOf(entry), stamp)
            .replace("\r\n ", "").split("\r\n")
        return TaskIcalReader.parse(lines.subList(lines.indexOf("BEGIN:VTODO"),
            lines.indexOf("END:VTODO") + 1), ZoneOffset.UTC)
    }

    @Test fun roundTripCompletedAndUndated() {
        val original = TaskIcalWriter.Entry("uid", "中文😀,;\n任务", notes = "a\\b\nc",
            status = 2, percent = 100, completed = stamp, created = stamp, modified = stamp,
            timezone = "UTC", priority = 5, color = -12345)
        val result = roundTrip(original).entry
        assertEquals(original, result)
    }

    @Test fun roundTripDueOnlyRecurrenceAndReminder() {
        val original = TaskIcalWriter.Entry("uid", "task", due = stamp,
            timezone = "Asia/Tokyo", allDay = true, rule = "FREQ=MONTHLY",
            alarmMinutes = 30, alarmRelated = 1, anchor = stamp, countdown = true,
            created = stamp, modified = stamp)
        val result = roundTrip(original)
        assertEquals(original, result.entry)
        assertTrue(result.localOnly)
    }

    @Test fun roundTripSameTimeStartAndAbsoluteReminder() {
        val original = TaskIcalWriter.Entry("uid", "task", start = stamp, due = stamp,
            timezone = "UTC", alarmAbsolute = stamp - 60000, modified = stamp)
        val result = roundTrip(original)
        assertEquals(original, result.entry)
        assertTrue(result.localOnly)
    }

    @Test fun acceptsStandardRelativeAlarmAndTimeZone() {
        val result = parse("DTSTART;TZID=Asia/Tokyo:20261129T090000",
            "DUE;TZID=Asia/Tokyo:20261129T100000", "BEGIN:VALARM", "ACTION:DISPLAY",
            "TRIGGER;RELATED=END:-PT15M", "DESCRIPTION:task", "END:VALARM")
        assertEquals(stamp, result.entry.start)
        assertEquals(stamp + 3600000, result.entry.due)
        assertEquals(15, result.entry.alarmMinutes)
        assertEquals(1, result.entry.alarmRelated)
        assertEquals("Asia/Tokyo", result.entry.timezone)
        assertFalse(result.localOnly)
    }

    @Test fun externalMonthlyRuleRequiresRemoteList() {
        val result = parse("DTSTART:20261129T000000Z", "DUE:20261129T010000Z",
            "RRULE:FREQ=MONTHLY")
        assertTrue(result.remoteOnly)
        assertFalse(result.localOnly)
    }

    @Test fun rejectsUnsupportedOrMalformedData() {
        val cases = listOf(
            arrayOf("DUE;VALUE=DATE:20260230"),
            arrayOf("DUE:20261129T010000Z", "DUE:20261130T010000Z"),
            arrayOf("DTSTART:20261129T010000Z", "DUE;VALUE=DATE:20261129"),
            arrayOf("RRULE:FREQ=DAILY;COUNT=10"),
            arrayOf("RECURRENCE-ID:20261129T000000Z"),
            arrayOf("X-ETAR-RDATE:20261129T000000Z"),
            arrayOf("BEGIN:VALARM", "ACTION:EMAIL", "TRIGGER:-PT5M", "END:VALARM"),
            arrayOf("BEGIN:VALARM", "ACTION:DISPLAY", "TRIGGER:-PT15S", "END:VALARM"),
            arrayOf("STATUS:UNKNOWN")
        )
        cases.forEach { assertTrue(runCatching { parse(*it) }.isFailure) }
    }
}
