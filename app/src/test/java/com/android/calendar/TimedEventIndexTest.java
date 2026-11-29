package com.android.calendar;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class TimedEventIndexTest {
    private static Event event(int first, int last, boolean allDay) {
        Event event = Event.newInstance();
        event.startDay = first;
        event.endDay = last;
        event.allDay = allDay;
        return event;
    }

    @Test public void preservesIndicesAndIncludesBothEndsOfTimedSpans() {
        TimedEventIndex index = new TimedEventIndex();
        List<Event> events = List.of(event(99, 100, false), event(100, 101, true),
                event(100, 102, false), event(104, 104, false));
        assertEquals(List.of(0, 2), index.forDay(events, 100, 3, 100));
        assertEquals(List.of(2), index.forDay(events, 100, 3, 101));
        assertEquals(List.of(2), index.forDay(events, 100, 3, 102));
        assertEquals(List.of(), index.forDay(events, 100, 3, 103));
    }

    @Test public void rebuildsOnDateRangeOrReload() {
        TimedEventIndex index = new TimedEventIndex();
        List<Event> events = List.of(event(100, 100, false), event(102, 102, false));
        assertEquals(List.of(0), index.forDay(events, 100, 1, 100));
        assertEquals(List.of(1), index.forDay(events, 102, 1, 102));
        assertEquals(List.of(0), index.forDay(List.of(event(102, 102, false)), 102, 1, 102));
    }
}
