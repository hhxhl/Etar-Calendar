/*
 * Copyright (C) 2026 The Etar Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.calendar.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.widget.RemoteViews;

import com.android.calendar.Utils;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ws.xsoh.etar.R;

abstract class BaseGridWidgetProvider extends AppWidgetProvider {

    public static final int DAYS_PER_WEEK = 7;

    // Widget IDs are unique across providers. Recover the full shell after process death.
    private static final Map<Integer, List<?>> sHeaders = new HashMap<>();
    private static final Map<Integer, List<?>> sBackgrounds = new HashMap<>();
    private static final Map<Integer, Integer> sGridHeights = new HashMap<>();

    public static final String EXTRA_GRID_AVAILABLE_HEIGHT_PX =
            "com.android.calendar.GRID_HEIGHT_PX";

    static final int HEADER_HEIGHT_DP = 40;
    static final int DOW_ROW_HEIGHT_DP = 24;

    static int getDayOfWeekOffset(int dayOfWeek, int firstDayOfWeek) {
        return (dayOfWeek - firstDayOfWeek + DAYS_PER_WEEK) % DAYS_PER_WEEK;
    }

    protected abstract String getUpdateAction();
    protected abstract String getScheduledUpdateAction();

    protected ComponentName getComponentName(Context context) {
        return new ComponentName(context, getClass());
    }

    protected PendingIntent getUpdateIntent(Context context) {
        return getUpdateIntent(context, AppWidgetManager.INVALID_APPWIDGET_ID);
    }

    private PendingIntent getUpdateIntent(Context context, int widgetId) {
        return WidgetRefreshScheduler.updateIntent(context, getClass(), getScheduledUpdateAction(), widgetId);
    }

    void scheduleStateUpdate(Context context, int widgetId, long next) {
        if (!WidgetRefreshScheduler.isActive(context, getComponentName(context), widgetId)) return;
        PendingIntent intent = getUpdateIntent(context, widgetId);
        if (next == Long.MAX_VALUE) WidgetRefreshScheduler.cancel(context, intent);
        else WidgetRefreshScheduler.schedule(context, intent, next);
    }
    protected abstract int getWidgetLayoutId();
    protected abstract Class<?> getServiceClass();

    protected int getHeaderViewId() {
        return R.id.grid_widget_header;
    }

    protected int getTitleViewId() {
        return R.id.grid_widget_title;
    }

    protected int getGridViewId() {
        return R.id.grid_view;
    }

    protected int[] getDowViewIds() {
        return DOW_VIEW_IDS;
    }

    private static final int[] DOW_VIEW_IDS = new int[]{
            R.id.grid_dow_0, R.id.grid_dow_1, R.id.grid_dow_2, R.id.grid_dow_3,
            R.id.grid_dow_4, R.id.grid_dow_5, R.id.grid_dow_6
    };

    protected abstract String computeTitle(Context context, long nowMillis);

    static PendingIntent getLaunchPendingIntentTemplate(Context context) {
        return WidgetClickActivity.launchTemplate(context);
    }

    static int calculateGridHeightPx(Context context, int widgetHeightDp) {
        if (widgetHeightDp <= 0) {
            return 0;
        }
        int availableDp = widgetHeightDp - HEADER_HEIGHT_DP - DOW_ROW_HEIGHT_DP - 1;
        if (availableDp <= 0) {
            return 0;
        }
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, availableDp,
                context.getResources().getDisplayMetrics());
    }

    static int getWidgetHeightDpFromOptions(Context context, Bundle options) {
        if (options == null) {
            return 0;
        }
        boolean isLandscape = context.getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        int minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
        int maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);

        int primaryHeight = isLandscape ? minHeight : maxHeight;
        if (primaryHeight > 0) {
            return primaryHeight;
        }
        return isLandscape ? maxHeight : minHeight;
    }

    static int calculateGridHeightPxFromOptions(Context context, Bundle options) {
        int widgetHeightDp = getWidgetHeightDpFromOptions(context, options);
        return calculateGridHeightPx(context, widgetHeightDp);
    }

    static int resolveGridHeight(Context context, int widgetId, int fallback) {
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return fallback;
        int height = calculateGridHeightPxFromOptions(context,
                AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId));
        return height > 0 ? height : fallback;
    }

    static int[] calculateMaxVisibleEvents(int cellHeightPx, float density,
            int dayNumberHeightDp, int eventRowHeightDp, int overflowHeightDp, int maxSlots) {
        int cellHeightDp = (int) (cellHeightPx / density);
        int availableForEventsDp = cellHeightDp - dayNumberHeightDp;
        int maxWithoutOverflow = Math.max(0,
                Math.min(maxSlots, availableForEventsDp / eventRowHeightDp));
        int maxWithOverflow = Math.max(0,
                Math.min(maxSlots, (availableForEventsDp - overflowHeightDp) / eventRowHeightDp));
        return new int[]{maxWithoutOverflow, maxWithOverflow};
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        WidgetUpdates.runAsync(goAsync(), () -> handleReceive(context.getApplicationContext(), intent));
    }

    private void handleReceive(Context context, Intent intent) {
        final String action = intent.getAction();
        if (WidgetUpdates.ACTION_TARGETED_REFRESH.equals(action)) {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            int requested = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID);
            for (int id : manager.getAppWidgetIds(getComponentName(context))) {
                if (id != requested) continue;
                if (intent.getBooleanExtra(WidgetUpdates.EXTRA_STATE_ONLY, false)) {
                    WidgetUpdates.markStateRefresh(id);
                }
                performUpdate(context, manager, new int[]{id}, false,
                        intent.getBooleanExtra(WidgetUpdates.EXTRA_REFRESH_CONTENT, true));
            }
            return;
        }
        if (getScheduledUpdateAction().equals(action)) {
            int requested = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID);
            if (requested != AppWidgetManager.INVALID_APPWIDGET_ID) {
                AppWidgetManager manager = AppWidgetManager.getInstance(context);
                for (int id : manager.getAppWidgetIds(getComponentName(context))) {
                    if (id == requested) {
                        WidgetUpdates.markStateRefresh(id);
                        performUpdate(context, manager, new int[]{id}, false, true);
                    }
                }
                return;
            }
        }
        if (getUpdateAction().equals(action)
                || getScheduledUpdateAction().equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)
                || Intent.ACTION_DATE_CHANGED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_LOCALE_CHANGED.equals(action)
                || Intent.ACTION_CONFIGURATION_CHANGED.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {

            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            performUpdate(context, manager, manager.getAppWidgetIds(getComponentName(context)),
                    false, true);

        } else {
            super.onReceive(context, intent);
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        // Ordinary system updates must not invalidate an unchanged widget shell.
        performUpdate(context, appWidgetManager, appWidgetIds, false, false);
    }

    @Override
    public void onDeleted(Context context, int[] appWidgetIds) {
        super.onDeleted(context, appWidgetIds);
        for (int appWidgetId : appWidgetIds) {
            WidgetRefreshScheduler.cancel(context, getUpdateIntent(context, appWidgetId));
            WidgetUpdates.forget(appWidgetId);
            WidgetUtils.INSTANCE.deleteWidgetCalendarIds(context, appWidgetId);
            sHeaders.remove(appWidgetId);
            sBackgrounds.remove(appWidgetId);
            sGridHeights.remove(appWidgetId);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager,
            int appWidgetId, Bundle newOptions) {
        performUpdate(context, appWidgetManager, new int[]{appWidgetId}, false, false);
    }

    @Override
    public void onEnabled(Context context) {
        WidgetRefreshScheduler.scheduleMidnight(context, getUpdateIntent(context), java.time.ZoneId.of(Utils.getTimeZone(context, null)));
    }

    @Override
    public void onDisabled(Context context) {
        WidgetRefreshScheduler.cancel(context, getUpdateIntent(context));
    }

    void refreshSettings(Context context, AppWidgetManager manager, int widgetId,
            boolean contentChanged) {
        WidgetUpdates.sendTargetedRefresh(context, getClass(), widgetId, contentChanged, false);
    }

    private void performUpdate(Context context, AppWidgetManager appWidgetManager,
            int[] appWidgetIds, boolean forceFull, boolean refreshContent) {
        if (!CalendarAppWidgetProvider.isWidgetSupported(context)
                || appWidgetIds == null || appWidgetIds.length == 0) {
            return;
        }

        long now = System.currentTimeMillis();

        String title = computeTitle(context, now);

        int firstDayOfWeek = Utils.getFirstDayOfWeekAsCalendar(context);
        String[] dowLabels = WidgetUpdates.getDayOfWeekLabels(firstDayOfWeek);

        java.time.LocalDate today = java.time.Instant.ofEpochMilli(now)
                .atZone(java.time.ZoneId.of(Utils.getTimeZone(context, null))).toLocalDate();
        String lunar = com.android.calendar.LunarUtils.header(context, today, today, today, today, true);

        int[] dowIds = getDowViewIds();
        List<?> headerKey = Arrays.asList(today, title, lunar, Arrays.asList(dowLabels),
                Utils.getTimeZone(context, null), firstDayOfWeek);

        for (int appWidgetId : appWidgetIds) {
            if (!WidgetUtils.canUpdateWidget(context, appWidgetId)) {
                android.util.Log.w("GridWidget", "Widget refresh skipped: not configured id=" + appWidgetId);
                continue;
            }
            Bundle options = appWidgetManager.getAppWidgetOptions(appWidgetId);
            int gridHeightPx = calculateGridHeightPxFromOptions(context, options);

            List<?> backgroundKey = Arrays.asList(WidgetUtils.getBackgroundOpacity(context, appWidgetId));
            boolean full = forceFull || !sHeaders.containsKey(appWidgetId)
                    || !sBackgrounds.containsKey(appWidgetId)
                    || !Integer.valueOf(gridHeightPx).equals(sGridHeights.get(appWidgetId));
            boolean headerChanged = full || !headerKey.equals(sHeaders.get(appWidgetId));
            boolean backgroundChanged = full || !backgroundKey.equals(sBackgrounds.get(appWidgetId));
            if (!headerChanged && !backgroundChanged && !refreshContent) continue;
            // Render the whole widget with the current collection in one submission.
            headerChanged = backgroundChanged = true;

            RemoteViews views = new RemoteViews(context.getPackageName(), getWidgetLayoutId());

            if (headerChanged) {
                WidgetUtils.setThemeLine(views, R.id.grid_header_divider, R.color.widget_live_divider);
                views.setTextViewText(R.id.grid_widget_lunar_title, lunar);
                WidgetUtils.setThemeText(views, R.id.grid_widget_lunar_title, R.color.widget_live_secondary);
                views.setViewVisibility(R.id.grid_widget_lunar_title,
                        lunar.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
                WidgetUtils.setThemeText(views, getTitleViewId(), R.color.widget_live_text);
                views.setColorStateList(R.id.grid_widget_settings, "setImageTintList", R.color.widget_live_text);
                views.setTextViewText(getTitleViewId(), title);
                for (int i = 0; i < DAYS_PER_WEEK; i++) {
                    views.setTextViewText(dowIds[i], dowLabels[i]);
                    WidgetUtils.setThemeText(views, dowIds[i], R.color.widget_live_secondary);
                }
                views.setOnClickPendingIntent(getHeaderViewId(),
                        WidgetUtils.getLaunchCalendarPendingIntent(context, appWidgetId, now));
            }
            if (backgroundChanged) {
                WidgetUtils.applyWidgetBackground(context, views, appWidgetId);
            }

            try {
                RemoteViews.RemoteCollectionItems items = WidgetCollectionRenderer.grid(
                        context, appWidgetId, gridHeightPx, getServiceClass());
                views.setRemoteAdapter(getGridViewId(), items);
                views.setPendingIntentTemplate(getGridViewId(), getLaunchPendingIntentTemplate(context));
                views.setOnClickPendingIntent(R.id.grid_widget_settings,
                        WidgetUtils.getMenuPendingIntent(context, appWidgetId));
                appWidgetManager.updateAppWidget(appWidgetId, views);
                sHeaders.put(appWidgetId, headerKey);
                sBackgrounds.put(appWidgetId, backgroundKey);
                sGridHeights.put(appWidgetId, gridHeightPx);
                android.util.Log.i("GridWidget", "Widget updated id=" + appWidgetId
                        + " date=" + today + " rows=" + items.getItemCount());
            } catch (RuntimeException error) {
                android.util.Log.e("GridWidget", "Widget update failed id=" + appWidgetId
                        + " date=" + today, error);
            }
        }

        WidgetRefreshScheduler.scheduleMidnight(context, getUpdateIntent(context), java.time.ZoneId.of(Utils.getTimeZone(context, null)));
    }
}
