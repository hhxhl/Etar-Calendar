package com.android.calendar.widget;

import android.appwidget.AppWidgetManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import ws.xsoh.etar.R;

/** Compare actual widget rows before invalidating a launcher's collection adapter. */
final class WidgetDataRefresh {
    private static final String TAG = "WidgetDataRefresh";
    static final Object LOAD_LOCK = new Object();
    private static final Object QUEUE_LOCK = new Object();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final Map<Integer, List<Object>> snapshots = new ConcurrentHashMap<>();
    private static boolean running;
    private static boolean dirty;

    private WidgetDataRefresh() {}

    // The real factory records its loaded model, including ordinary system-driven refreshes.
    static void remember(int id, List<Object> snapshot) {
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID && snapshot != null) {
            snapshots.put(id, snapshot);
        }
    }

    static void forget(int id) {
        snapshots.remove(id);
    }

    static void request(Context context, BroadcastReceiver.PendingResult pending) {
        synchronized (QUEUE_LOCK) {
            dirty = true;
            if (running) {
                if (pending != null) pending.finish();
                return;
            }
            running = true;
        }
        Context app = context.getApplicationContext();
        WORKER.execute(() -> {
            try {
                while (true) {
                    synchronized (QUEUE_LOCK) {
                        if (!dirty) {
                            running = false;
                            break;
                        }
                        dirty = false;
                    }
                    try {
                        checkAll(app);
                    } catch (RuntimeException error) {
                        Log.w(TAG, "Unable to check widget content", error);
                    }
                }
            } finally {
                if (pending != null) pending.finish();
            }
        });
    }

    private static void checkAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null || !CalendarAppWidgetProvider.isWidgetSupported(context)) return;
        check(context, manager, CalendarAppWidgetProvider.class, R.id.events_list);
        check(context, manager, WeekAppWidgetProvider.class, R.id.grid_view);
        check(context, manager, MonthAppWidgetProvider.class, R.id.grid_view);
    }

    private static void check(Context context, AppWidgetManager manager, Class<?> provider, int viewId) {
        for (int id : manager.getAppWidgetIds(new ComponentName(context, provider))) {
            try {
                boolean changed;
                synchronized (LOAD_LOCK) {
                    List<Object> next;
                    if (provider == CalendarAppWidgetProvider.class) {
                        Intent intent = new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
                        next = new CalendarAppWidgetService.CalendarFactory(context, intent).readSnapshot();
                    } else if (provider == WeekAppWidgetProvider.class) {
                        next = new WeekAppWidgetService.WeekFactory(context, id, 0).readSnapshot();
                    } else {
                        next = new MonthAppWidgetService.MonthFactory(context, id, 0).readSnapshot();
                    }
                    List<Object> previous = snapshots.get(id);
                    changed = next != null && !next.equals(previous);
                    WidgetRefreshTrace.log("snapshot " + provider.getSimpleName() + " id=" + id
                            + " result=" + (next == null ? "failed" : changed ? "changed" : "same")
                            + " cached=" + (previous != null)
                            + " rows=" + (next == null ? 0 : next.size()));
                    if (changed) remember(id, next);
                }
                // Do not hold LOAD_LOCK across the host Binder call.
                if (changed) {
                    try {
                        WidgetRefreshTrace.log("notify id=" + id + " source=snapshot");
                        manager.notifyAppWidgetViewDataChanged(id, viewId);
                    } catch (RuntimeException error) {
                        forget(id);
                        throw error;
                    }
                }
            } catch (RuntimeException error) {
                Log.w(TAG, "Unable to check widget " + id, error);
            }
        }
    }
}
