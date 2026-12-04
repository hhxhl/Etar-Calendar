package com.android.calendar.widget;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService.RemoteViewsFactory;

import java.util.HashMap;
import java.util.Map;

/**
 * Builds API 31 collection items directly from the existing row renderers.
 * Factories are local data/rendering helpers only; the launcher no longer binds them.
 * Retain per-widget snapshots for timed state transitions and release on deletion.
 */
final class WidgetCollectionRenderer {
    private WidgetCollectionRenderer() {}
    private static final Map<Integer, RemoteViewsFactory> factories = new HashMap<>();

    static synchronized RemoteViews.RemoteCollectionItems agenda(Context context, int widgetId) {
        RemoteViewsFactory factory = factories.computeIfAbsent(widgetId, id ->
                new CalendarAppWidgetService.CalendarFactory(context.getApplicationContext(),
                        new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)));
        return render(factory);
    }

    static synchronized RemoteViews.RemoteCollectionItems grid(Context context, int widgetId,
            int gridHeightPx, Class<?> serviceClass) {
        RemoteViewsFactory factory = factories.computeIfAbsent(widgetId, id -> {
            if (serviceClass == MonthAppWidgetService.class) {
                return new MonthAppWidgetService.MonthFactory(context.getApplicationContext(), id, gridHeightPx);
            }
            if (serviceClass == WeekAppWidgetService.class) {
                return new WeekAppWidgetService.WeekFactory(context.getApplicationContext(), id, gridHeightPx);
            }
            throw new IllegalArgumentException("Unknown grid renderer: " + serviceClass);
        });
        return render(factory);
    }

    private static RemoteViews.RemoteCollectionItems render(RemoteViewsFactory factory) {
        factory.onDataSetChanged();
        RemoteViews.RemoteCollectionItems.Builder builder = new RemoteViews.RemoteCollectionItems.Builder()
                .setViewTypeCount(factory.getViewTypeCount())
                .setHasStableIds(factory.hasStableIds());
        int count = factory.getCount();
        for (int position = 0; position < count; position++) {
            RemoteViews row = factory.getViewAt(position);
            if (row != null) builder.addItem(factory.getItemId(position), row);
        }
        return builder.build();
    }

    static synchronized void forget(int widgetId) {
        RemoteViewsFactory factory = factories.remove(widgetId);
        if (factory != null) factory.onDestroy();
    }
}
