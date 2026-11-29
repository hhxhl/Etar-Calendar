package com.android.calendar.widget;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import ws.xsoh.etar.R;

/** Central entry point for widget shell and collection refresh requests. */
public final class WidgetUpdates {
    private WidgetUpdates() {}

    // Only explicitly scheduled grid state refreshes may reuse a snapshot.
    // Every ordinary data notification invalidates snapshots before notifying the host.
    private static long generation;
    private static final java.util.Set<Integer> stateRequests = new java.util.HashSet<>();

    static synchronized long generation() { return generation; }

    private static synchronized void invalidateSnapshots() {
        generation++;
        stateRequests.clear();
    }

    static synchronized boolean consumeStateRequest(int widgetId) {
        return stateRequests.remove(widgetId);
    }

    static void requestStateRefresh(AppWidgetManager manager, int widgetId, int viewId) {
        synchronized (WidgetUpdates.class) { stateRequests.add(widgetId); }
        manager.notifyAppWidgetViewDataChanged(widgetId, viewId);
    }

    static void requestDataRefresh(AppWidgetManager manager, int widgetId, int viewId) {
        invalidateSnapshots();
        manager.notifyAppWidgetViewDataChanged(widgetId, viewId);
    }

    /**
     * Gets the intent action for telling the widget to update.
     */
    public static String getWidgetUpdateAction(Context context) {
        return "com.android.calendar.APPWIDGET_UPDATE";
    }

    /**
     * Gets the intent action for telling the widget to update.
     */
    public static String getWidgetScheduledUpdateAction(Context context) {
        return "com.android.calendar.APPWIDGET_SCHEDULED_UPDATE";
    }

    /** Refresh only collection content; never reapply the widget shell. */
    public static void notifyWidgetDataChanged(Context context) {
        if (!CalendarAppWidgetProvider.isWidgetSupported(context)) return;
        invalidateSnapshots();
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null) return;
        notifyWidgetCollection(manager, context, CalendarAppWidgetProvider.class, R.id.events_list);
        notifyWidgetCollection(manager, context, MonthAppWidgetProvider.class, R.id.grid_view);
        notifyWidgetCollection(manager, context, WeekAppWidgetProvider.class, R.id.grid_view);
    }

    private static void notifyWidgetCollection(AppWidgetManager manager, Context context,
            Class<?> provider, int viewId) {
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, provider));
        if (ids.length > 0) {
            manager.notifyAppWidgetViewDataChanged(ids, viewId);
        }
    }

    /**
     * Send Broadcast to update widget.
     */
    public static void sendUpdateWidgetIntent(Context context) {
        Intent updateIntent = new Intent(getWidgetUpdateAction(context));
        updateIntent.setClass(context, CalendarAppWidgetProvider.class);
        context.sendBroadcast(updateIntent);

        Intent monthUpdateIntent = new Intent(MonthAppWidgetProvider.ACTION_MONTH_WIDGET_UPDATE);
        monthUpdateIntent.setClass(context, MonthAppWidgetProvider.class);
        context.sendBroadcast(monthUpdateIntent);

        Intent weekUpdateIntent = new Intent(WeekAppWidgetProvider.ACTION_WEEK_WIDGET_UPDATE);
        weekUpdateIntent.setClass(context, WeekAppWidgetProvider.class);
        context.sendBroadcast(weekUpdateIntent);
    }

    /**
     * Returns abbreviated day-of-week labels starting from the given first day of week.
     * Labels are truncated to 2 characters and uppercased.
     */
    public static String[] getDayOfWeekLabels(int firstDayOfWeek) {
        String[] labels = new String[7];
        Calendar cal = Calendar.getInstance();
        SimpleDateFormat sdf = new SimpleDateFormat("EEE", Locale.getDefault());
        for (int i = 0; i < 7; i++) {
            int dow = ((firstDayOfWeek - 1 + i) % 7) + 1;
            cal.set(Calendar.DAY_OF_WEEK, dow);
            String label = sdf.format(cal.getTime());
            if (label.length() > 2) {
                label = label.substring(0, 2);
            }
            labels[i] = label.toUpperCase(Locale.getDefault());
        }
        return labels;
    }
}
