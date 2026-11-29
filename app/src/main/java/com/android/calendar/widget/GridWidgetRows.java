package com.android.calendar.widget;

import android.content.Context;
import android.view.View;
import android.widget.RemoteViews;
import com.android.calendar.ItemAppearance;
import com.android.calendar.ItemState;
import com.android.calendar.ItemStateIcons;

/** Shared RemoteViews binding for the month and week grid item slots. */
final class GridWidgetRows {
    private GridWidgetRows() {}

    static int visibleCount(int total, int withoutOverflow, int withOverflow) {
        return Math.min(total, total > withoutOverflow ? withOverflow : withoutOverflow);
    }

    static final class Slot {
        private final int row, surface, bar, state, text, time;

        Slot(int row, int surface, int bar, int state, int text, int time) {
            this.row = row;
            this.surface = surface;
            this.bar = bar;
            this.state = state;
            this.text = text;
            this.time = time;
        }

        void hide(RemoteViews views) {
            views.setViewVisibility(row, View.GONE);
        }

        void bind(Context context, RemoteViews views, int color, ItemState itemState,
                String title, boolean showTitle, String timeLabel, long taskId, long dayMillis,
                int inset) {
            views.setViewVisibility(row, View.VISIBLE);
            views.setOnClickFillInIntent(row, WidgetClickActivity.itemIntent(taskId, dayMillis));
            if (time == 0) {
                ItemAppearance.bindWidget(context, views, color, surface, bar, text);
            } else {
                ItemAppearance.bindWidget(context, views, color, surface, bar, text, time);
                boolean showTime = timeLabel != null && !timeLabel.isEmpty();
                views.setViewVisibility(time, showTime ? View.VISIBLE : View.GONE);
                if (showTime) views.setTextViewText(time, ItemAppearance.itemText(timeLabel));
            }
            views.setViewVisibility(bar, showTitle ? View.VISIBLE : View.GONE);
            views.setTextViewText(text, ItemAppearance.itemText(showTitle ? title : ""));
            ItemStateIcons.bindWidget(views, state, itemState, showTitle);
            ItemAppearance.tintWidgetIcon(context, views, state, color);
            views.setViewPadding(row, inset, 0, inset, 0);
        }
    }
}
