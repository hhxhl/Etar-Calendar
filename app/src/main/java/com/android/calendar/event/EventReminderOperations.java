package com.android.calendar.event;

import android.content.ContentProviderOperation;
import android.content.ContentValues;
import android.provider.CalendarContract.Reminders;
import com.android.calendar.CalendarEventModel.ReminderEntry;
import java.util.ArrayList;

/** Builds reminder replacements as part of the event's existing provider batch. */
final class EventReminderOperations {
    private EventReminderOperations() {}

    static boolean save(ArrayList<ContentProviderOperation> ops, long eventId,
            ArrayList<ReminderEntry> reminders, ArrayList<ReminderEntry> original,
            boolean forceSave) {
        return replace(ops, eventId, null, reminders, original, forceSave);
    }

    static boolean saveWithBackReference(ArrayList<ContentProviderOperation> ops, int eventIdIndex,
            ArrayList<ReminderEntry> reminders, ArrayList<ReminderEntry> original,
            boolean forceSave) {
        return replace(ops, 0, eventIdIndex, reminders, original, forceSave);
    }

    private static boolean replace(ArrayList<ContentProviderOperation> ops, long eventId,
            Integer backReference, ArrayList<ReminderEntry> reminders,
            ArrayList<ReminderEntry> original, boolean forceSave) {
        if (!forceSave && reminders.equals(original)) return false;

        ContentProviderOperation.Builder delete = ContentProviderOperation.newDelete(Reminders.CONTENT_URI);
        if (backReference == null) {
            delete.withSelection(Reminders.EVENT_ID + "=?", new String[]{Long.toString(eventId)});
        } else {
            delete.withSelection(Reminders.EVENT_ID + "=?", new String[1]);
            delete.withSelectionBackReference(0, backReference);
        }
        ops.add(delete.build());

        for (ReminderEntry reminder : reminders) {
            ContentValues values = new ContentValues();
            values.put(Reminders.MINUTES, reminder.getMinutes());
            values.put(Reminders.METHOD, reminder.getMethodForSave());
            if (backReference == null) values.put(Reminders.EVENT_ID, eventId);
            ContentProviderOperation.Builder insert =
                    ContentProviderOperation.newInsert(Reminders.CONTENT_URI).withValues(values);
            if (backReference != null) insert.withValueBackReference(Reminders.EVENT_ID, backReference);
            ops.add(insert.build());
        }
        return true;
    }
}
