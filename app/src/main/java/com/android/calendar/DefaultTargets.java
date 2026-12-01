package com.android.calendar;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.ContentUris;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract.Calendars;
import com.android.calendar.tasks.TaskStore;

/** Device-local explicit defaults, not part of synchronized data. */
public final class DefaultTargets {
    private DefaultTargets() {}
    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("default_targets", Context.MODE_PRIVATE);
    }
    public static Uri uri(Context context, String kind) {
        return Uri.parse("content://" + context.getPackageName() + ".defaults/" + kind);
    }
    public static boolean isCalendarAvailable(Context context, long id) {
        if (id <= 0) return false;
        try (Cursor cursor = context.getContentResolver().query(
                ContentUris.withAppendedId(Calendars.CONTENT_URI, id),
                new String[]{Calendars.CALENDAR_ACCESS_LEVEL, Calendars.VISIBLE}, null, null, null)) {
            return cursor != null && cursor.moveToFirst()
                    && cursor.getInt(0) >= Calendars.CAL_ACCESS_CONTRIBUTOR && cursor.getInt(1) == 1;
        }
    }
    private static boolean isTaskListAvailable(Context context, long id) {
        if (id <= 0) return false;
        TaskStore.TaskList list = TaskStore.get(context).findList(id);
        return list != null && list.isWritable();
    }
    public static synchronized long calendar(Context context) {
        long id = prefs(context).getLong("calendar", -1);
        if (id > 0 && !isCalendarAvailable(context, id)) {
            clearCalendar(context, id);
            return -1;
        }
        return id;
    }
    public static synchronized long taskList(Context context) {
        long id = prefs(context).getLong("tasklist", -1);
        if (id > 0 && !isTaskListAvailable(context, id)) {
            clearTaskList(context, id);
            return -1;
        }
        return id;
    }
    private static void set(Context context, String kind, long id) {
        if (id > 0) prefs(context).edit().putLong(kind, id).apply();
        else prefs(context).edit().remove(kind).apply();
        context.getContentResolver().notifyChange(uri(context, kind), null, 0);
    }
    public static synchronized void setCalendar(Context context, long id) {
        if (id <= 0 || isCalendarAvailable(context, id)) set(context, "calendar", id);
    }
    public static synchronized void setTaskList(Context context, long id) {
        if (id <= 0 || isTaskListAvailable(context, id)) set(context, "tasklist", id);
    }
    public static synchronized void clearCalendar(Context context, long id) {
        if (prefs(context).getLong("calendar", -1) == id) set(context, "calendar", -1);
    }
    public static synchronized void clearTaskList(Context context, long id) {
        if (prefs(context).getLong("tasklist", -1) == id) set(context, "tasklist", -1);
    }
}
