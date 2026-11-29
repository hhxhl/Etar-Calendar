package com.android.calendar;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.provider.CalendarContract.Calendars;
import android.provider.CalendarContract.Events;
import android.util.Log;

/** Calendar-provider access rules, independent of calendar view rendering. */
public final class CalendarItemAccess {
    private static final String TAG = "CalendarItemAccess";
    private static final String[] CALENDARS_PROJECTION = new String[] {
        Calendars._ID,          // 0
        Calendars.CALENDAR_ACCESS_LEVEL, // 1
        Calendars.OWNER_ACCOUNT, // 2
    };
    private static final int CALENDARS_INDEX_ACCESS_LEVEL = 1;
    private static final int CALENDARS_INDEX_OWNER_ACCOUNT = 2;

    public static final int ACCESS_LEVEL_NONE = 0;
    public static final int ACCESS_LEVEL_DELETE = 1;
    public static final int ACCESS_LEVEL_EDIT = 2;

    private CalendarItemAccess() {}

    public static boolean canEdit(Context context, Event item) {
        return getEventAccessLevel(context, item) == ACCESS_LEVEL_EDIT;
    }

    public static int getEventAccessLevel(Context context, Event event) {
        if (event == null) return ACCESS_LEVEL_NONE;
        if (event.isTask()) return ACCESS_LEVEL_EDIT;
        if (!Utils.isCalendarPermissionGranted(context, false)) return ACCESS_LEVEL_NONE;

        ContentResolver resolver = context.getContentResolver();
        try {
            long calendarId;
            try (Cursor cursor = resolver.query(
                    ContentUris.withAppendedId(Events.CONTENT_URI, event.id),
                    new String[]{Events.CALENDAR_ID}, null, null, null)) {
                if (cursor == null || !cursor.moveToFirst()) return ACCESS_LEVEL_NONE;
                calendarId = cursor.getLong(0);
            }
            try (Cursor cursor = resolver.query(Calendars.CONTENT_URI, CALENDARS_PROJECTION,
                    Calendars._ID + "=?", new String[]{Long.toString(calendarId)}, null)) {
                if (cursor == null || !cursor.moveToFirst()) return ACCESS_LEVEL_NONE;
                return accessFor(cursor.getInt(CALENDARS_INDEX_ACCESS_LEVEL),
                        cursor.getString(CALENDARS_INDEX_OWNER_ACCOUNT),
                        event.organizer, event.guestsCanModify);
            }
        } catch (SecurityException denied) {
            // Permission can be revoked between the initial check and either provider query.
            Log.w(TAG, "Calendar access denied", denied);
            return ACCESS_LEVEL_NONE;
        }
    }

    static int accessFor(int calendarAccess, String owner, String organizer, boolean guestsCanModify) {
        if (calendarAccess < Calendars.CAL_ACCESS_CONTRIBUTOR) return ACCESS_LEVEL_NONE;
        if (guestsCanModify || (owner != null && !owner.isEmpty()
                && owner.equalsIgnoreCase(organizer))) return ACCESS_LEVEL_EDIT;
        return ACCESS_LEVEL_DELETE;
    }

    public static boolean canModifyEvent(CalendarEventModel model) {
        return canModifyCalendar(model)
                && (model.mIsOrganizer || model.mGuestsCanModify);
    }

    public static boolean canModifyCalendar(CalendarEventModel model) {
        return model.mCalendarAccessLevel >= Calendars.CAL_ACCESS_CONTRIBUTOR
                || (model.mId == -1 && model.mCalendarId == -1);
    }

    public static boolean canAddReminders(CalendarEventModel model) {
        return model.mCalendarAccessLevel >= Calendars.CAL_ACCESS_READ;
    }

    public static boolean canRespond(CalendarEventModel model) {
        // For non-organizers, write permission to the calendar is sufficient.
        // For organizers, the user needs a) write permission to the calendar
        // AND b) ownerCanRespond == true AND c) attendee data exist
        // (this means num of attendees > 1, the calendar owner's and others).
        // Note that mAttendeeList omits the organizer.

        // (there are more cases involved to be 100% accurate, such as
        // paying attention to whether or not an attendee status was
        // included in the feed, but we're currently omitting those corner cases
        // for simplicity).

        if (!canModifyCalendar(model)) {
            return false;
        }
        if (model.mId != -1 && (!model.mHasAttendeeData || model.mOwnerAttendeeId == -1)) {
            return false;
        }

        if (!model.mIsOrganizer) {
            return true;
        }

        if (!model.mOrganizerCanRespond) {
            return false;
        }

        // This means we don't have the attendees data so we can't send
        // the list of attendees and the status back to the server
        if (model.mHasAttendeeData && model.mAttendeesList.size() == 0) {
            return false;
        }

        return true;
    }
}
