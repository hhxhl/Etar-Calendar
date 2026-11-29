package com.android.calendar.widget;

import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import com.android.calendar.Utils;
import com.android.calendar.tasks.TaskStore;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

/** Rebuilds the agenda's time-dependent buckets from raw rows when the source is still complete. */
final class AgendaWidgetSnapshot {
    private MatrixCursor source;
    private List<TaskStore.Task> undated = List.of();
    private long generation;
    private LocalDate day, deviceDay;
    private String zone;
    private boolean permission;

    CalendarAppWidgetModel load(Context context, int widgetId, String tz, long now,
            long queryStart, long queryEnd) {
        boolean stateOnly = WidgetUpdates.consumeStateRequest(widgetId);
        long version = WidgetUpdates.generation();
        ZoneId currentZone = ZoneId.of(tz);
        LocalDate currentDay = Instant.ofEpochMilli(now).atZone(currentZone).toLocalDate();
        LocalDate currentDeviceDay = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate();
        boolean currentPermission = Utils.isCalendarPermissionGranted(context, false);
        CalendarAppWidgetModel model = new CalendarAppWidgetModel(context, tz);
        Set<String> selected = WidgetUtils.getWidgetTaskListIds(context, widgetId);
        if (stateOnly && source != null && generation == version && tz.equals(zone)
                && currentDay.equals(day) && currentDeviceDay.equals(deviceDay)
                && currentPermission == permission) {
            try (MatrixCursor replay = WidgetTaskRows.copyWithStates(source, currentZone, now)) {
                model.buildFromCursor(replay, tz);
            }
            model.prependUndatedTasks(undated, selected);
            return model;
        }

        clear();
        try (Cursor cursor = WidgetTaskRows.queryCalendar(context, widgetId, queryStart, queryEnd,
                CalendarAppWidgetService.EVENT_PROJECTION, CalendarAppWidgetService.EVENT_SORT_ORDER);
             MatrixCursor merged = WidgetTaskRows.merge(context, widgetId, cursor,
                     CalendarAppWidgetService.EVENT_PROJECTION, model.mTodayJulianDay,
                     model.mMaxJulianDay, false, true)) {
            model.buildFromCursor(merged, tz);
            List<TaskStore.Task> tasks = WidgetUtils.showUndatedTasks(context, widgetId)
                    ? TaskStore.get(context).visibleUndatedTasks(0) : List.of();
            model.prependUndatedTasks(tasks, selected);

            // A capped query may hide later rows that become visible after an event expires.
            // In that case preserve the original query-on-refresh behavior.
            if ((cursor == null || cursor.getCount() < CalendarAppWidgetService.EVENT_MAX_COUNT)
                    && WidgetUpdates.generation() == version) {
                source = WidgetTaskRows.copyWithStates(merged, null, 0);
                undated = tasks;
                generation = version;
                zone = tz;
                day = currentDay;
                deviceDay = currentDeviceDay;
                permission = currentPermission;
            }
            return model;
        }
    }

    void clear() {
        if (source != null) source.close();
        source = null;
        undated = List.of();
    }
}
