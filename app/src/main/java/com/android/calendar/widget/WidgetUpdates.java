package com.android.calendar.widget;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/** Central entry point for widget shell and collection refresh requests. */
public final class WidgetUpdates {
    private WidgetUpdates() {}

    private static final WidgetRefreshGate refreshGate = new WidgetRefreshGate();
    private static final java.util.concurrent.Executor worker =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    static final String ACTION_TARGETED_REFRESH = "com.android.calendar.WIDGET_TARGETED_REFRESH";
    static final String EXTRA_STATE_ONLY = "state_only";
    static final String EXTRA_REFRESH_CONTENT = "refresh_content";

    static void runAsync(android.content.BroadcastReceiver.PendingResult pending, Runnable work) {
        worker.execute(() -> {
            try {
                work.run();
            } catch (RuntimeException error) {
                android.util.Log.e("WidgetRefresh", "Widget broadcast failed", error);
            } finally {
                if (pending != null) pending.finish();
            }
        });
    }

    static void sendTargetedRefresh(Context context, Class<?> provider, int widgetId,
            boolean refreshContent, boolean stateOnly) {
        context.sendBroadcast(new Intent(ACTION_TARGETED_REFRESH).setClass(context, provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                .putExtra(EXTRA_REFRESH_CONTENT, refreshContent)
                .putExtra(EXTRA_STATE_ONLY, stateOnly));
    }

    static void markStateRefresh(int widgetId) { refreshGate.requestState(widgetId); }

    static long generation() { return refreshGate.generation(); }

    private static void invalidateSnapshots() { refreshGate.invalidate(); }

    static boolean consumeStateRequest(int widgetId) { return refreshGate.consumeState(widgetId); }

    static void forget(int widgetId) {
        refreshGate.forget(widgetId);
        WidgetCollectionRenderer.forget(widgetId);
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

    /** Re-render the latest data and shell together, instead of invalidating a remote adapter. */
    public static void notifyWidgetDataChanged(Context context) {
        if (!CalendarAppWidgetProvider.isWidgetSupported(context)) return;
        invalidateSnapshots();
        sendUpdateWidgetIntent(context);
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
