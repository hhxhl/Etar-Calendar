package com.android.calendar.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class TaskIcalWriterTest {
    private val stamp = Instant.parse("2026-11-29T00:00:00Z").toEpochMilli()
    private fun export(vararg entries: TaskIcalWriter.Entry) =
        TaskIcalWriter.serialize("个人", 0, entries.toList(), stamp)

    @Test fun undatedTaskAndCompletedTaskKeepTheirIdentity() {
        val ics = export(
            TaskIcalWriter.Entry("one", "无日期"),
            TaskIcalWriter.Entry("two", "已完成", status = 2, completed = stamp, percent = 100)
        )
        assertEquals(2, ics.split("BEGIN:VTODO").size - 1)
        assertTrue(ics.contains("UID:one\r\n"))
        assertFalse(ics.contains("DUE:"))
        assertTrue(ics.contains("STATUS:COMPLETED\r\n"))
        assertTrue(ics.contains("COMPLETED:20261129T000000Z\r\n"))
        assertTrue(ics.contains("PERCENT-COMPLETE:100\r\n"))
    }

    @Test fun allDayAndTimedReminderAreExported() {
        val ics = export(TaskIcalWriter.Entry("one", "task", due = stamp,
            allDay = true, alarmMinutes = 30, alarmRelated = 1, priority = 5))
        assertTrue(ics.contains("DUE;VALUE=DATE:20261129\r\n"))
        assertTrue(ics.contains("TRIGGER;RELATED=END:-PT30M\r\n"))
        assertTrue(ics.contains("PRIORITY:5\r\n"))
        assertFalse(ics.contains("DTSTART:"))
    }

    @Test fun absoluteAlarmAndDueOnlyRecurrenceDoNotInventStart() {
        val ics = export(TaskIcalWriter.Entry("one", "task", due = stamp,
            alarmAbsolute = stamp, rule = "FREQ=DAILY"))
        assertTrue(ics.contains("DUE:20261129T000000Z\r\n"))
        assertTrue(ics.contains("TRIGGER;VALUE=DATE-TIME:20261129T000000Z\r\n"))
        assertTrue(ics.contains("X-ETAR-RRULE:FREQ=DAILY\r\n"))
        assertFalse(ics.contains("\r\nRRULE:"))
        assertFalse(ics.contains("DTSTART:"))
    }

    @Test fun standardRecurrenceDoesNotChangeLocalWallTimeOrMonthEndRules() {
        val daily = export(TaskIcalWriter.Entry("daily", "task", start = stamp,
            due = stamp + 3600000, timezone = "UTC", rule = "FREQ=DAILY"))
        assertTrue(daily.contains("\r\nRRULE:FREQ=DAILY\r\n"))
        val local = export(TaskIcalWriter.Entry("local", "task", start = stamp,
            due = stamp + 3600000, timezone = "America/New_York", rule = "FREQ=DAILY"))
        assertFalse(local.contains("\r\nRRULE:"))
        assertTrue(local.contains("X-ETAR-RRULE:FREQ=DAILY\r\n"))
        val monthly = export(TaskIcalWriter.Entry("monthly", "task", start = stamp,
            due = stamp + 86400000, allDay = true, rule = "FREQ=MONTHLY"))
        assertFalse(monthly.contains("\r\nRRULE:"))
        assertTrue(monthly.contains("X-ETAR-RRULE:FREQ=MONTHLY\r\n"))
    }

    @Test fun utf8FoldingAndEscapingPreserveText() {
        val title = "中文😀".repeat(30) + "\\,;\nnext"
        val ics = export(TaskIcalWriter.Entry("one", title))
        assertTrue(ics.split("\r\n").all { it.toByteArray(Charsets.UTF_8).size <= 75 })
        val unfolded = ics.replace("\r\n ", "")
        assertTrue(unfolded.contains("SUMMARY:" + "中文😀".repeat(30) + "\\\\\\,\\;\\nnext\r\n"))
        assertTrue(ics.endsWith("END:VCALENDAR\r\n"))
    }
}
