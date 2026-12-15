package com.android.calendar.widget;

import java.time.Instant;
import java.time.ZoneId;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class WidgetRefreshSchedulerTest {
    private static long millis(String iso) {
        return Instant.parse(iso).toEpochMilli();
    }

    @Test public void agendaUsesFirstDateChangeAndAdvancesAtMidnight() {
        ZoneId shanghai = ZoneId.of("Asia/Shanghai");
        ZoneId la = ZoneId.of("America/Los_Angeles");
        long newYear = millis("2026-12-31T16:00:00Z");
        assertEquals(newYear, WidgetRefreshScheduler.nextAgendaMidnight(shanghai, la, newYear - 1));
        assertEquals(newYear, WidgetRefreshScheduler.nextAgendaMidnight(la, shanghai, newYear - 1));
        assertEquals(millis("2027-01-01T08:00:00Z"),
                WidgetRefreshScheduler.nextAgendaMidnight(shanghai, la, newYear));
        assertEquals(millis("2027-01-01T16:00:00Z"),
                WidgetRefreshScheduler.nextAgendaMidnight(shanghai, shanghai, newYear));
    }

    @Test public void dstDaysAreNotAlwaysTwentyFourHours() {
        ZoneId la = ZoneId.of("America/Los_Angeles");
        assertEquals(millis("2026-03-09T07:00:00Z"),
                WidgetRefreshScheduler.nextAgendaMidnight(la, la, millis("2026-03-08T08:00:00Z")));
        assertEquals(millis("2026-11-02T08:00:00Z"),
                WidgetRefreshScheduler.nextAgendaMidnight(la, la, millis("2026-11-01T07:00:00Z")));
    }
}
