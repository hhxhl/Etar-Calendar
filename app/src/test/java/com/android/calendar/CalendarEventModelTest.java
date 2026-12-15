package com.android.calendar;

import android.provider.CalendarContract.Reminders;
import com.android.calendar.CalendarEventModel.Attendee;
import com.android.calendar.CalendarEventModel.ReminderEntry;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class CalendarEventModelTest {
    @Test public void duplicateExcludesOrganizerAndOwnerButKeepsExplicitGuests() {
        CalendarEventModel event = new CalendarEventModel();
        event.mOrganizer = "host@example.org";
        event.mOwnerAccount = "me@example.org";
        event.addAttendee(new Attendee("Host", "HOST@example.org"));
        event.addAttendee(new Attendee("Me", "ME@example.org"));
        event.addAttendee(new Attendee("No address", null));
        assertTrue(event.guestEmailsForDuplicate().isEmpty());
        event.addAttendee(new Attendee("Guest", "guest@example.org"));
        assertEquals(List.of("guest@example.org"), event.guestEmailsForDuplicate());
        assertEquals(4, event.mAttendeesList.size());
    }

    @Test public void ownerFollowsCalendarButGuestDoesNotBecomeOrganizer() {
        CalendarEventModel event = new CalendarEventModel();
        event.setCalendarOwner("first@example.org");
        assertTrue(event.mIsOrganizer);
        event.mOrganizer = "FIRST@example.org";
        event.setCalendarOwner("second@example.org");
        assertEquals("second@example.org", event.mOrganizer);
        assertEquals(event.mOrganizer, event.mOrganizerDisplayName);
        assertTrue(event.mIsOrganizer);

        event.mOrganizer = "host@example.org";
        event.mOrganizerDisplayName = "Host";
        event.setCalendarOwner("third@example.org");
        assertEquals("host@example.org", event.mOrganizer);
        assertEquals("Host", event.mOrganizerDisplayName);
        assertFalse(event.mIsOrganizer);
    }

    @Test public void inheritedColorRequiresBothValuesToBeInitialized() {
        CalendarEventModel event = new CalendarEventModel();
        assertFalse(event.usesCalendarColor());
        event.setCalendarColor(42);
        event.setEventColor(42);
        assertTrue(event.usesCalendarColor());
        event.setEventColor(7);
        assertFalse(event.usesCalendarColor());
    }

    @Test public void defaultRemindersSaveAsAlertsWithoutChangingOtherMethods() {
        ReminderEntry legacy = ReminderEntry.valueOf(15, Reminders.METHOD_DEFAULT);
        ReminderEntry current = ReminderEntry.valueOf(15);
        assertEquals(Reminders.METHOD_ALERT, current.getMethod());
        assertEquals(Reminders.METHOD_ALERT, legacy.getMethodForSave());
        assertEquals(legacy, current);
        assertEquals(legacy.hashCode(), current.hashCode());
        assertEquals(0, legacy.compareTo(current));
        assertEquals(Reminders.METHOD_EMAIL,
                ReminderEntry.valueOf(15, Reminders.METHOD_EMAIL).getMethodForSave());
    }
}
