package com.android.calendar.widget;

import com.android.calendar.ItemState;

import android.content.Context;
import android.database.Cursor;
import android.provider.CalendarContract.Instances;
import com.android.calendar.LocalizedDay;
import ws.xsoh.etar.R;

/** Shared layout calculations and instance projection for the week and month widgets. */
final class GridWidgetData {
    private GridWidgetData() {}

    static final String[] PROJECTION = {
            Instances.TITLE, Instances.DISPLAY_COLOR, Instances.ALL_DAY,
            Instances.START_MINUTE, Instances.START_DAY, Instances.END_DAY,
            Instances.SELF_ATTENDEE_STATUS, Instances.EVENT_ID, Instances.BEGIN, Instances.END
    };

    static int cellHeight(int gridHeight, int rows, int fallback) {
        return gridHeight > 0 && rows > 0 ? gridHeight / rows : fallback;
    }

    static int[] visibleLimits(Context context, int cellHeight, int rowHeight, int maxSlots) {
        return BaseGridWidgetProvider.calculateMaxVisibleEvents(
                cellHeight, context.getResources().getDisplayMetrics().density,
                20 + (LocalizedDay.enabled(context) ? 12 : 0), rowHeight, 11, maxSlots);
    }

    static final class Item {
        final String title;
        final ItemState state;
        final int color, startDay, endDay, startMinute;
        final long taskId;
        final boolean spanning;

        Item(Context context, Cursor cursor) {
            String value = cursor.getString(cursor.getColumnIndexOrThrow(Instances.TITLE));
            title = value == null || value.isEmpty() ? context.getString(R.string.widget_no_title) : value;
            color = cursor.getInt(cursor.getColumnIndexOrThrow(Instances.DISPLAY_COLOR));
            startDay = cursor.getInt(cursor.getColumnIndexOrThrow(Instances.START_DAY));
            endDay = cursor.getInt(cursor.getColumnIndexOrThrow(Instances.END_DAY));
            startMinute = cursor.getInt(cursor.getColumnIndexOrThrow(Instances.START_MINUTE));
            spanning = cursor.getInt(cursor.getColumnIndexOrThrow(Instances.ALL_DAY)) == 1
                    || endDay > startDay;
            long displayId = cursor.getLong(cursor.getColumnIndexOrThrow(Instances.EVENT_ID));
            taskId = displayId < -1 ? -displayId - 1 : 0;
            state = ItemState.fromSnapshot(cursor.getString(cursor.getColumnIndexOrThrow(WidgetTaskRows.ITEM_STATE)));
        }
    }
}
