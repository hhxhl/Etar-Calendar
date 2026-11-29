package com.android.calendar.widget;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class GridWidgetRowsTest {
    @Test public void overflowSlotIsOnlyReservedWhenNeeded() {
        assertEquals(0, GridWidgetRows.visibleCount(0, 3, 2));
        assertEquals(3, GridWidgetRows.visibleCount(3, 3, 2));
        assertEquals(2, GridWidgetRows.visibleCount(4, 3, 2));
        assertEquals(0, GridWidgetRows.visibleCount(1, 0, 0));
    }
}
