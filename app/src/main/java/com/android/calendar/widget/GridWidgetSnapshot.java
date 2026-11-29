package com.android.calendar.widget;

import android.content.Context;
import android.database.MatrixCursor;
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
            MatrixCursor refreshed = WidgetTaskRows.copyWithStates(source, ZoneId.of(currentZone), now);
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
            source = WidgetTaskRows.copyWithStates(fresh, null, 0);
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
}
