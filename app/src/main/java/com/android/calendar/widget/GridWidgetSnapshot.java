package com.android.calendar.widget;

import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.provider.CalendarContract.Instances;
import com.android.calendar.ItemState;
import com.android.calendar.Utils;
import java.time.ZoneId;

/** A factory-owned snapshot reused only for explicit time-state transitions. */
final class GridWidgetSnapshot {
    private MatrixCursor source;
    private long generation, start, end;
    private int firstDay, lastDay;
    private String zone;
    private boolean permission;

    MatrixCursor load(Context context, int widgetId, long from, long until,
            String[] projection, String sortOrder, int first, int last,
            BaseGridWidgetProvider provider) {
        boolean stateOnly = WidgetUpdates.consumeStateRequest(widgetId);
        long version = WidgetUpdates.generation();
        String currentZone = Utils.getTimeZone(context, null);
        boolean currentPermission = Utils.isCalendarPermissionGranted(context, false);
        if (stateOnly && source != null && generation == version && start == from && end == until
                && firstDay == first && lastDay == last && zone.equals(currentZone)
                && permission == currentPermission) {
            long now = System.currentTimeMillis();
            MatrixCursor refreshed = copy(source, ZoneId.of(currentZone), now);
            try {
                provider.scheduleStateUpdate(context, widgetId,
                        WidgetTaskRows.nextTimedTransition(refreshed, now));
                return refreshed;
            } catch (RuntimeException error) {
                refreshed.close();
                throw error;
            }
        }

        clear();
        MatrixCursor fresh = WidgetTaskRows.queryGrid(context, widgetId, from, until,
                projection, sortOrder, first, last, provider);
        if (WidgetUpdates.generation() == version) {
            source = copy(fresh, null, 0);
            generation = version;
            start = from;
            end = until;
            firstDay = first;
            lastDay = last;
            zone = currentZone;
            permission = currentPermission;
        }
        return fresh;
    }

    void clear() {
        if (source != null) source.close();
        source = null;
    }

    /** Copy typed values and, on replay, recompute state without accessing either provider. */
    private static MatrixCursor copy(Cursor cursor, ZoneId zone, long now) {
        String[] columns = cursor.getColumnNames();
        MatrixCursor result = new MatrixCursor(columns, cursor.getCount());
        int id = cursor.getColumnIndexOrThrow(Instances.EVENT_ID);
        int begin = cursor.getColumnIndexOrThrow(Instances.BEGIN);
        int end = cursor.getColumnIndexOrThrow(Instances.END);
        int allDay = cursor.getColumnIndexOrThrow(Instances.ALL_DAY);
        int done = cursor.getColumnIndexOrThrow(WidgetTaskRows.TASK_COMPLETED);
        int progress = cursor.getColumnIndexOrThrow(WidgetTaskRows.TASK_IN_PROGRESS);
        int noDue = cursor.getColumnIndexOrThrow(WidgetTaskRows.TASK_NO_DEADLINE);
        int due = cursor.getColumnIndexOrThrow(WidgetTaskRows.TASK_DUE);
        int dueAllDay = cursor.getColumnIndexOrThrow(WidgetTaskRows.TASK_DUE_ALL_DAY);
        int state = cursor.getColumnIndexOrThrow(WidgetTaskRows.ITEM_STATE);
        cursor.moveToPosition(-1);
        while (cursor.moveToNext()) {
            Object[] row = new Object[columns.length];
            for (int i = 0; i < columns.length; i++) {
                switch (cursor.getType(i)) {
                    case Cursor.FIELD_TYPE_INTEGER: row[i] = cursor.getLong(i); break;
                    case Cursor.FIELD_TYPE_FLOAT: row[i] = cursor.getDouble(i); break;
                    case Cursor.FIELD_TYPE_STRING: row[i] = cursor.getString(i); break;
                    case Cursor.FIELD_TYPE_BLOB: row[i] = cursor.getBlob(i); break;
                    default: row[i] = null;
                }
            }
            if (zone != null) {
                ItemState value = cursor.getLong(id) < -1
                        ? ItemState.task(cursor.getInt(done) != 0, cursor.getInt(progress) != 0,
                                cursor.getInt(noDue) != 0 ? null : cursor.getLong(due),
                                cursor.getInt(dueAllDay) != 0, zone, now)
                        : ItemState.event(cursor.getLong(begin), cursor.getLong(end),
                                cursor.getInt(allDay) != 0, zone, now);
                row[state] = value.name();
            }
            result.addRow(row);
        }
        cursor.moveToPosition(-1);
        return result;
    }
}
