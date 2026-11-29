package com.android.calendar;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class EventLayoutTest {
    private static Event timed(long start, long end) {
        Event item = Event.newInstance();
        item.startMillis = start;
        item.endMillis = end;
        return item;
    }

    private static Event allDay(int start, int end) {
        Event item = Event.newInstance();
        item.allDay = true;
        item.startDay = start;
        item.endDay = end;
        return item;
    }

    @Test public void overlappingTimedItemsShareColumnsButNotAdjacentItems() {
        Event first = timed(0, 120000);
        Event second = timed(60000, 180000);
        Event third = timed(180000, 240000);
        EventLayout.computePositions(new ArrayList<>(List.of(first, second, third)), 0, false);
        assertEquals(0, first.getColumn());
        assertEquals(1, second.getColumn());
        assertEquals(2, first.getMaxColumns());
        assertEquals(2, second.getMaxColumns());
        assertEquals(0, third.getColumn());
        assertEquals(1, third.getMaxColumns());
    }

    @Test public void minimumHeightMakesNearbyTimedItemsOverlap() {
        Event first = timed(0, 1000);
        Event second = timed(2000, 3000);
        EventLayout.computePositions(new ArrayList<>(List.of(first, second)), 60000, false);
        assertEquals(2, first.getMaxColumns());
        assertEquals(2, second.getMaxColumns());
        assertNotEquals(first.getColumn(), second.getColumn());
    }

    @Test public void allDaySpansUseInclusiveDaysAndNeverStagger() {
        Event first = allDay(100, 101);
        Event second = allDay(101, 102);
        EventLayout.computePositions(new ArrayList<>(List.of(first, second)), 0, true);
        assertEquals(2, first.getMaxColumns());
        assertEquals(2, second.getMaxColumns());
        assertNotEquals(first.getColumn(), second.getColumn());
        assertFalse(first.isDrawStaggered());
        assertFalse(second.isDrawStaggered());
    }
}
