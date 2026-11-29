package com.android.calendar;

import android.provider.CalendarContract.Calendars;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static com.android.calendar.CalendarItemAccess.*;

public class CalendarItemAccessTest {
    @Test public void readOnlyCalendarCannotBeEditedEvenByOrganizer() {
        assertEquals(ACCESS_LEVEL_NONE, accessFor(Calendars.CAL_ACCESS_READ, "a", "a", true));
    }

    @Test public void organizerComparisonIsCaseInsensitive() {
        assertEquals(ACCESS_LEVEL_EDIT, accessFor(Calendars.CAL_ACCESS_CONTRIBUTOR, "a@b", "A@B", false));
    }

    @Test public void contributorWithoutOrganizerRightsCanOnlyDelete() {
        assertEquals(ACCESS_LEVEL_DELETE, accessFor(Calendars.CAL_ACCESS_CONTRIBUTOR, null, "a", false));
        assertEquals(ACCESS_LEVEL_DELETE, accessFor(Calendars.CAL_ACCESS_CONTRIBUTOR, "", "", false));
    }

    @Test public void guestModificationRequiresWritableCalendar() {
        assertEquals(ACCESS_LEVEL_EDIT, accessFor(Calendars.CAL_ACCESS_CONTRIBUTOR, "a", "b", true));
    }
}
