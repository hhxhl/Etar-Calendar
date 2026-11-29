package com.android.calendar;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class EventSelectionNavigationTest {
    private static Event allDay(int row) {
        Event event = Event.newInstance();
        event.allDay = true;
        event.setColumn(row);
        return event;
    }

    @Test public void allDayFocusKeepsPreviousRowAndRebuildsLinks() {
        Event first = allDay(0), second = allDay(1), third = allDay(2);
        first.nextLeft = third;
        Event selected = EventSelectionNavigation.allDay(List.of(first, second, third), allDay(1));
        assertSame(second, selected);
        assertSame(second, first.nextDown);
        assertSame(first, second.nextUp);
        assertSame(third, second.nextDown);
        assertSame(second, third.nextUp);
        assertNull(first.nextLeft);
    }

    @Test public void allDayFocusUsesLastRowWithoutPreviousSelection() {
        Event first = allDay(0), second = allDay(2);
        assertSame(second, EventSelectionNavigation.allDay(List.of(first, second), null));
        assertNull(first.nextDown);
        assertNull(second.nextUp);
        assertNull(EventSelectionNavigation.allDay(List.of(), null));
    }
}
