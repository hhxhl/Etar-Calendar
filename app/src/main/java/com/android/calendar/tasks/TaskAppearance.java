package com.android.calendar.tasks;

import android.content.Context;
import ws.xsoh.etar.R;

/** Resolves the effective task color for all presentations. */
public final class TaskAppearance {
    private TaskAppearance() {}

    /** Individual color overrides the list; zero means inherit the default. */
    public static int displayColor(Context context, TaskStore.Task task) {
        int color = task.color != 0 ? task.color : task.listColor;
        if (color == 0) return context.getColor(R.color.event_center);
        return color;
    }
}
