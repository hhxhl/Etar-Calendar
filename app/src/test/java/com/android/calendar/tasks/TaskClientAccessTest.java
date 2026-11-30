package com.android.calendar.tasks;

import org.junit.Test;
import static org.junit.Assert.assertThrows;

public class TaskClientAccessTest {
    @Test public void localPointIsAllowed() {
        TaskClientAccess.validateDates(100L, 100L, false, true);
    }
    @Test public void syncedPointIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> TaskClientAccess.validateDates(100L, 100L, false, false));
    }
    @Test public void reversedRangeIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> TaskClientAccess.validateDates(200L, 100L, false, true));
    }
    @Test public void allDayUsesUtcMidnight() {
        TaskClientAccess.validateDates(0L, 86400000L, true, true);
        assertThrows(IllegalArgumentException.class,
                () -> TaskClientAccess.validateDates(1L, null, true, true));
    }
}
