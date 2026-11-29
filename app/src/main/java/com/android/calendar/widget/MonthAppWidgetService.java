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

import com.android.calendar.LocalizedDay;
import java.time.LocalDate;
import java.time.Instant;
import java.time.ZoneId;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.provider.CalendarContract.Instances;
import android.util.Log;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import com.android.calendar.Utils;
import com.android.calendar.calendarcommon2.Time;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ws.xsoh.etar.R;

public class MonthAppWidgetService extends RemoteViewsService {

    private static final String TAG = "MonthWidgetService";

    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        int appWidgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        int gridHeightPx = intent.getIntExtra(
                BaseGridWidgetProvider.EXTRA_GRID_AVAILABLE_HEIGHT_PX, 0);
        return new MonthFactory(getApplicationContext(), appWidgetId, gridHeightPx);
    }

    static class MonthFactory implements RemoteViewsFactory {
        private static final String[] INSTANCES_PROJECTION = new String[]{
                Instances.START_DAY,
                Instances.DISPLAY_COLOR,
                Instances.SELF_ATTENDEE_STATUS,
                Instances.TITLE,
                Instances.END_DAY,
                Instances.ALL_DAY,
                Instances.START_MINUTE,
                Instances.EVENT_ID,
                Instances.BEGIN,
                Instances.END,
        };
        private static final int INDEX_START_DAY = 0;
        private static final int INDEX_DISPLAY_COLOR = 1;
        private static final int INDEX_SELF_ATTENDEE_STATUS = 2;
        private static final int INDEX_TITLE = 3;
        private static final int INDEX_END_DAY = 4;
        private static final int INDEX_ALL_DAY = 5;

        private static final String SORT_ORDER = Instances.ALL_DAY + " DESC, "
                + Instances.START_DAY + " ASC, "
                + Instances.START_MINUTE + " ASC";
        private static final int MAX_VISIBLE_EVENTS = 3; // Tied to layout: 3 event row slots

        private static final int DEFAULT_CELL_HEIGHT_PX = 96;
        // Day number area: 18dp height + 2dp padding
        private static final int DAY_NUMBER_HEIGHT_DP = 20;
        // Each event chip: 11dp height + 1dp margin
        private static final int EVENT_CHIP_HEIGHT_DP = 12;
        // Overflow indicator text view height
        private static final int OVERFLOW_HEIGHT_DP = 11;
        // Default padding for event rows in dp

        private final Context mContext;
        private final int mAppWidgetId;
        private int mGridHeightPx;
        private MonthAppWidgetModel mModel;
        private int mCellHeightPx;
        private int mMaxEventsWithoutOverflow;
        private int mMaxEventsWithOverflow;
        private int mEventRowPaddingPx;

        MonthFactory(Context context, int appWidgetId, int gridHeightPx) {
            mContext = context;
            mAppWidgetId = appWidgetId;
            mGridHeightPx = gridHeightPx;
        }

        @Override
        public void onCreate() {
            reloadAndRemember();
        }

        @Override
        public void onDataSetChanged() {
            reloadAndRemember();
        }

        private boolean mLoadFailed;

        private void reloadAndRemember() {
            synchronized (WidgetDataRefresh.LOAD_LOCK) {
                loadData();
                WidgetDataRefresh.remember(mAppWidgetId, displaySnapshot());
            }
        }

        // Uses the same loader as the launcher, without notifying or replacing its views.
        java.util.List<Object> readSnapshot() {
            loadData();
            return displaySnapshot();
        }

        private java.util.List<Object> displaySnapshot() {
            if (mLoadFailed || mModel == null) return null;
            java.util.List<Object> rows = new java.util.ArrayList<>();
            rows.add(mCellHeightPx);
            for (MonthAppWidgetModel.CellInfo cell : mModel.mCells) {
                int total = cell.eventChips.size();
                int visible = Math.min(total, total > mMaxEventsWithoutOverflow
                        ? mMaxEventsWithOverflow : mMaxEventsWithoutOverflow);
                rows.add(java.util.Arrays.asList(cell.timeMillis, cell.isToday,
                        cell.isCurrentMonth, cell.dayNumber,
                        com.android.calendar.LocalizedDay.combined(mContext,
                                java.time.Instant.ofEpochMilli(cell.timeMillis)
                                        .atZone(java.time.ZoneId.of(Utils.getTimeZone(mContext, null))).toLocalDate()),
                        total - visible));
                for (int i = 0; i < visible; i++) {
                    MonthAppWidgetModel.EventChip chip = cell.eventChips.get(i);
                    boolean showTitle = !chip.isAllDay
                            || chip.spanType == MonthAppWidgetModel.EventChip.SPAN_START
                            || chip.spanType == MonthAppWidgetModel.EventChip.SPAN_SINGLE;
                    rows.add(java.util.Arrays.asList(chip.taskId, chip.color, showTitle,
                            showTitle ? chip.title : "", showTitle ? chip.itemState : null));
                }
            }
            return rows;
        }


        @Override
        public void onDestroy() {
            mModel = null;
        }

        @Override
        public int getCount() {
            return mModel != null ? mModel.mCells.size() : 0;
        }

        @Override
        public RemoteViews getViewAt(int position) {
            RemoteViews views = new RemoteViews(mContext.getPackageName(),
                    R.layout.month_appwidget_cell);

            if (mModel == null || position < 0 || position >= mModel.mCells.size()) {
                views.setTextViewText(R.id.month_cell_day, "");
                return views;
            }

            MonthAppWidgetModel.CellInfo cell = mModel.mCells.get(position);

            // Set cell background color
            views.setInt(R.id.month_cell_root, "setBackgroundColor",
                    android.graphics.Color.TRANSPARENT);

            // Grid line borders
            int totalCells = mModel.mCells.size();
            boolean lastColumn = position % BaseGridWidgetProvider.DAYS_PER_WEEK == BaseGridWidgetProvider.DAYS_PER_WEEK - 1;
            boolean lastRow = position >= totalCells - BaseGridWidgetProvider.DAYS_PER_WEEK;
            WidgetHeaderUtils.bindGridBorder(mContext, views, R.id.month_cell_border_right, !lastColumn);
            WidgetHeaderUtils.bindGridBorder(mContext, views, R.id.month_cell_border_bottom, !lastRow);

            // Set cell height to fill available grid space
            views.setInt(R.id.month_cell_root, "setMinimumHeight", mCellHeightPx);

            WidgetHeaderUtils.bindGridDate(mContext, views, R.id.month_cell_day, R.id.month_cell_localized,
                    Instant.ofEpochMilli(cell.timeMillis).atZone(ZoneId.of(Utils.getTimeZone(mContext, null))).toLocalDate(),
                    cell.isToday, cell.isCurrentMonth);

            // Event chip row/bar/text IDs
            int[] rowIds = {
                    R.id.month_cell_event_row_1,
                    R.id.month_cell_event_row_2,
                    R.id.month_cell_event_row_3,
            };
            int[] barIds = {
                    R.id.month_cell_event_bar_1,
                    R.id.month_cell_event_bar_2,
                    R.id.month_cell_event_bar_3,
            };
            int[] surfaceIds = {
                    R.id.month_cell_event_surface_1,
                    R.id.month_cell_event_surface_2,
                    R.id.month_cell_event_surface_3,
            };
            int[] stateIds = {
                    R.id.month_cell_event_state_1,
                    R.id.month_cell_event_state_2,
                    R.id.month_cell_event_state_3,
            };
            int[] textIds = {
                    R.id.month_cell_event_text_1,
                    R.id.month_cell_event_text_2,
                    R.id.month_cell_event_text_3,
            };

            int totalEvents = cell.eventChips.size();
            boolean showOverflow = totalEvents > mMaxEventsWithoutOverflow;
            int visibleLimit = showOverflow ? mMaxEventsWithOverflow : mMaxEventsWithoutOverflow;
            int visibleCount = Math.min(totalEvents, visibleLimit);
            int pad = mEventRowPaddingPx;

            for (int i = 0; i < rowIds.length; i++) {
                if (i < visibleCount) {
                    MonthAppWidgetModel.EventChip chip = cell.eventChips.get(i);
                    views.setViewVisibility(rowIds[i], View.VISIBLE);
                    views.setOnClickFillInIntent(rowIds[i],
                            WidgetClickActivity.itemIntent(chip.taskId, cell.timeMillis));

                    com.android.calendar.ItemAppearance.bindWidget(mContext, views, chip.color,
                            surfaceIds[i], barIds[i], textIds[i]);
                    boolean showTitle = !chip.isAllDay || chip.spanType == MonthAppWidgetModel.EventChip.SPAN_START
                            || chip.spanType == MonthAppWidgetModel.EventChip.SPAN_SINGLE;
                    views.setViewVisibility(barIds[i], showTitle ? View.VISIBLE : View.GONE);
                    views.setTextViewText(textIds[i], com.android.calendar.ItemAppearance.itemText(showTitle ? chip.title : ""));
                    com.android.calendar.ItemStateIcons.bindWidget(views, stateIds[i], chip.itemState, showTitle);
                    com.android.calendar.ItemAppearance.tintWidgetIcon(mContext, views, stateIds[i], chip.color);
                    views.setViewPadding(rowIds[i], pad, 0, pad, 0);
                } else {
                    views.setViewVisibility(rowIds[i], View.GONE);
                }
            }

            WidgetHeaderUtils.bindOverflow(mContext, views, R.id.month_cell_overflow, totalEvents - visibleCount);
            views.setOnClickFillInIntent(R.id.month_cell_root,
                    WidgetClickActivity.itemIntent(0, cell.timeMillis));

            return views;
        }

        @Override
        public RemoteViews getLoadingView() {
            return new RemoteViews(mContext.getPackageName(),
                    R.layout.month_appwidget_loading);
        }

        @Override
        public int getViewTypeCount() {
            return 1;
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public boolean hasStableIds() {
            return false;
        }

        private void loadData() {
            mLoadFailed = false;
            mGridHeightPx = BaseGridWidgetProvider.resolveGridHeight(mContext, mAppWidgetId, mGridHeightPx);

            Calendar now = Calendar.getInstance(java.util.TimeZone.getTimeZone(Utils.getTimeZone(mContext, null)));
            int year = now.get(Calendar.YEAR);
            int month = now.get(Calendar.MONTH);
            int todayDay = now.get(Calendar.DAY_OF_MONTH);
            int firstDayOfWeek = Utils.getFirstDayOfWeekAsCalendar(mContext);

            Map<Integer, List<MonthAppWidgetModel.EventChip>> eventsByDay =
                    queryEvents(year, month, firstDayOfWeek);

            // year/month passed twice: displayed month = current month
            // (separated to support future month navigation)
            mModel = MonthAppWidgetModel.buildFromCalendar(year, month,
                    year, month, todayDay, firstDayOfWeek, eventsByDay, now.getTimeZone());

            // Calculate cell height to fill available grid space
            if (mGridHeightPx > 0 && mModel.mCells.size() > 0) {
                int rows = mModel.mCells.size() / BaseGridWidgetProvider.DAYS_PER_WEEK;
                mCellHeightPx = mGridHeightPx / rows;
            } else {
                mCellHeightPx = DEFAULT_CELL_HEIGHT_PX;
            }

            // Calculate how many event chips fit in the cell
            float density = mContext.getResources().getDisplayMetrics().density;
            int[] limits = BaseGridWidgetProvider.calculateMaxVisibleEvents(
                    mCellHeightPx, density, DAY_NUMBER_HEIGHT_DP + (LocalizedDay.enabled(mContext) ? 12 : 0),
                    EVENT_CHIP_HEIGHT_DP, OVERFLOW_HEIGHT_DP, MAX_VISIBLE_EVENTS);
            mMaxEventsWithoutOverflow = limits[0];
            mMaxEventsWithOverflow = limits[1];

            // Pre-compute event row padding in pixels
            mEventRowPaddingPx = com.android.calendar.ItemAppearance.widgetGridInset(mContext);
        }

        private Map<Integer, List<MonthAppWidgetModel.EventChip>> queryEvents(
                int year, int month, int firstDayOfWeek) {
            Map<Integer, List<MonthAppWidgetModel.EventChip>> eventsByDay = new HashMap<>();

            // Compute the time range for the month
            Calendar start = Calendar.getInstance(java.util.TimeZone.getTimeZone(Utils.getTimeZone(mContext, null)));
            start.clear();
            start.set(Calendar.YEAR, year);
            start.set(Calendar.MONTH, month);
            start.set(Calendar.DAY_OF_MONTH, 1);
            start.set(Calendar.HOUR_OF_DAY, 0);
            start.set(Calendar.MINUTE, 0);
            start.set(Calendar.SECOND, 0);
            start.set(Calendar.MILLISECOND, 0);
            long startMillis = start.getTimeInMillis();

            Calendar end = (Calendar) start.clone();
            end.add(Calendar.MONTH, 1);
            long endMillis = end.getTimeInMillis();

            // Julian day of the 1st of the month for offset calculation
            Time time = new Time(Utils.getTimeZone(mContext, null));
            time.set(startMillis);
            int monthStartJulianDay = Time.getJulianDay(startMillis, time.getGmtOffset());
            int daysInMonth = start.getActualMaximum(Calendar.DAY_OF_MONTH);
            int monthEndJulianDay = monthStartJulianDay + daysInMonth - 1;

            // Compute grid start for row-boundary span type calculation
            int firstDow = start.get(Calendar.DAY_OF_WEEK);
            int offset = BaseGridWidgetProvider.getDayOfWeekOffset(firstDow, firstDayOfWeek);
            int gridStartJulianDay = monthStartJulianDay - offset;

            try (Cursor cursor = WidgetTaskRows.queryGrid(mContext, mAppWidgetId,
                    startMillis, endMillis, INSTANCES_PROJECTION, SORT_ORDER,
                    monthStartJulianDay, monthEndJulianDay, new MonthAppWidgetProvider())) {
                if (cursor != null) {
                    while (cursor.moveToNext()) {
                        int eventStartDay = cursor.getInt(INDEX_START_DAY);
                        int eventEndDay = cursor.getInt(INDEX_END_DAY);
                        String title = cursor.getString(INDEX_TITLE);
                        if (title == null || title.isEmpty()) {
                            title = mContext.getString(R.string.widget_no_title);
                        }

                        int color = cursor.getInt(INDEX_DISPLAY_COLOR);
                        int displayColor = color;
                        int allDay = cursor.getInt(INDEX_ALL_DAY);
                        long displayId = cursor.getLong(cursor.getColumnIndexOrThrow(Instances.EVENT_ID));
                        long taskId = displayId < -1 ? -displayId - 1 : 0;

                        // Determine if this is a spanning event
                        boolean isSpanning = allDay == 1 || eventEndDay > eventStartDay;

                        // Clamp to month boundaries
                        int fromDay = Math.max(eventStartDay, monthStartJulianDay);
                        int toDay = Math.min(eventEndDay, monthEndJulianDay);

                        for (int julianDay = fromDay; julianDay <= toDay; julianDay++) {
                            int dayOfMonth = julianDay - monthStartJulianDay + 1;
                            if (dayOfMonth < 1 || dayOfMonth > daysInMonth) continue;

                            int spanType;
                            if (!isSpanning || fromDay == toDay) {
                                spanType = MonthAppWidgetModel.EventChip.SPAN_SINGLE;
                            } else {
                                // Determine column in grid (0=first, 6=last)
                                int col = (julianDay - gridStartJulianDay) % BaseGridWidgetProvider.DAYS_PER_WEEK;
                                boolean isFirst = julianDay == fromDay;
                                boolean isLast = julianDay == toDay;
                                boolean isRowStart = col == 0;
                                boolean isRowEnd = col == BaseGridWidgetProvider.DAYS_PER_WEEK - 1;

                                if ((isFirst || isRowStart) && (isLast || isRowEnd)) {
                                    spanType = MonthAppWidgetModel.EventChip.SPAN_SINGLE;
                                } else if (isFirst || isRowStart) {
                                    spanType = MonthAppWidgetModel.EventChip.SPAN_START;
                                } else if (isLast || isRowEnd) {
                                    spanType = MonthAppWidgetModel.EventChip.SPAN_END;
                                } else {
                                    spanType = MonthAppWidgetModel.EventChip.SPAN_MIDDLE;
                                }
                            }

                            List<MonthAppWidgetModel.EventChip> chips = eventsByDay.get(dayOfMonth);
                            if (chips == null) {
                                chips = new ArrayList<>();
                                eventsByDay.put(dayOfMonth, chips);
                            }
                            chips.add(new MonthAppWidgetModel.EventChip(
                                    title, displayColor, isSpanning, spanType, taskId,
                                    cursor.getString(cursor.getColumnIndexOrThrow(WidgetTaskRows.ITEM_STATE))));
                        }
                    }
                }
            } catch (Exception e) {
                mLoadFailed = true;
                Log.e(TAG, "Error querying calendar instances", e);
            }

            return eventsByDay;
        }

    }
}
