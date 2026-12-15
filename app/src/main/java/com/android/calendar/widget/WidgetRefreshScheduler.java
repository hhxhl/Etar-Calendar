package com.android.calendar.widget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.CalendarContract;
import com.android.calendar.ItemState;
import com.android.calendar.Utils;
import java.time.ZoneId;

/** Owns widget refresh alarm creation, scheduling and cancellation. */
final class WidgetRefreshScheduler {
    private WidgetRefreshScheduler() {}

    static PendingIntent updateIntent(Context context, Class<?> receiver, String action, int widgetId) {
        Intent intent = new Intent(action).setClass(context, receiver);
        intent.setDataAndType(CalendarContract.CONTENT_URI, Utils.APPWIDGET_DATA_TYPE);
        intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
        return PendingIntent.getBroadcast(context,
                widgetId == AppWidgetManager.INVALID_APPWIDGET_ID ? 0 : widgetId, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static boolean isActive(Context context, ComponentName provider, int widgetId) {
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return false;
        for (int id : AppWidgetManager.getInstance(context).getAppWidgetIds(provider)) {
            if (id == widgetId) return true;
        }
        return false;
    }

    static void schedule(Context context, PendingIntent intent, long time) {
        AlarmManager alarm = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        alarm.set(AlarmManager.RTC, time, intent);
    }

    static void cancel(Context context, PendingIntent intent) {
        AlarmManager alarm = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        alarm.cancel(intent);
    }

    /** Agenda snapshots depend on both calendar and device dates. Sample the clock only once. */
    static long nextAgendaMidnight(ZoneId calendar, ZoneId device, long now) {
        return Math.min(ItemState.nextMidnight(calendar, now), ItemState.nextMidnight(device, now));
    }

    static void scheduleMidnight(Context context, PendingIntent intent, ZoneId zone) {
        long midnight = ItemState.nextMidnight(zone, System.currentTimeMillis());
        // Refresh the date even when the device is asleep, without exact-alarm permission.
        AlarmManager alarm = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, midnight, intent);
    }
}
