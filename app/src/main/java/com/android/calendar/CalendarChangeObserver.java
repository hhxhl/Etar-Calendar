package com.android.calendar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.provider.CalendarContract;
import androidx.core.content.ContextCompat;
import com.android.calendar.tasks.TaskStore;

/** Owns the main calendar's data subscriptions and coalesced refresh callbacks. */
final class CalendarChangeObserver {
    private static final long REFRESH_DELAY_MS = 32;
    private final Context context;
    private final Runnable refresh;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean calendarRegistered;
    private boolean tasksRegistered;

    private final BroadcastReceiver taskReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            requestRefresh();
        }
    };

    private final ContentObserver calendarObserver = new ContentObserver(handler) {
        @Override public boolean deliverSelfNotifications() { return true; }

        @Override public void onChange(boolean selfChange) {
            requestRefresh();
        }
    };

    CalendarChangeObserver(Context context, Runnable refresh) {
        this.context = context;
        this.refresh = refresh;
    }

    void startTasks() {
        if (tasksRegistered) return;
        ContextCompat.registerReceiver(context, taskReceiver,
                new IntentFilter(TaskStore.ACTION_TASKS_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED);
        tasksRegistered = true;
    }

    void startCalendar() {
        if (calendarRegistered) return;
        context.getContentResolver().registerContentObserver(
                CalendarContract.Events.CONTENT_URI, true, calendarObserver);
        calendarRegistered = true;
    }

    boolean isCalendarRegistered() {
        return calendarRegistered;
    }

    void requestRefresh() {
        if (!tasksRegistered && !calendarRegistered) return;
        handler.removeCallbacks(refresh);
        handler.postDelayed(refresh, REFRESH_DELAY_MS);
    }

    void stop() {
        if (tasksRegistered) {
            context.unregisterReceiver(taskReceiver);
            tasksRegistered = false;
        }
        if (calendarRegistered) {
            context.getContentResolver().unregisterContentObserver(calendarObserver);
            calendarRegistered = false;
        }
        handler.removeCallbacks(refresh);
    }
}
