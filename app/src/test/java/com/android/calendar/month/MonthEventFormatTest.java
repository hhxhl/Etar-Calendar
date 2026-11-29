package com.android.calendar.month;

import org.junit.Test;
import static org.junit.Assert.*;

public class MonthEventFormatTest {
    @Test public void spanningItemSplitsWhenMiddleDayIsHidden() {
        MonthEventFormat format = new MonthEventFormat(1, 7);
        format.extendDaySpan(2);
        format.extendDaySpan(3);
        assertEquals(3, format.getTotalSpan());
        format.hide(2);
        assertEquals(1, format.getDaySpan(1));
        assertEquals(0, format.getDaySpan(2));
        assertEquals(1, format.getDaySpan(3));
        assertEquals(2, format.getTotalSpan());
        assertTrue(format.isPartiallyHidden());
        assertTrue(format.isVisible());
    }

    @Test public void hidingSingleDayItemRemovesItsLines() {
        MonthEventFormat format = new MonthEventFormat(0, 7);
        format.setEventLines(2);
        format.capEventLinesAt(1);
        assertEquals(1, format.getEventLines());
        format.hide(0);
        assertFalse(format.isVisible());
        format.setEventLines(2);
        assertFalse(format.isVisible());
    }

    @Test public void layoutIndexStartsUnset() {
        MonthEventFormat format = new MonthEventFormat(0, 7);
        assertEquals(-1, format.getYIndex());
        format.setYIndex(3);
        assertEquals(3, format.getYIndex());
    }
}
