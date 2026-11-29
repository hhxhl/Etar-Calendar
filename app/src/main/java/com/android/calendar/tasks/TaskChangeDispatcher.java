package com.android.calendar.tasks;

import com.android.calendar.widget.WidgetUpdates;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;

/** Publishes committed task changes to reminders, widgets, views and the sync adapter. */
final class TaskChangeDispatcher {
    private final Context context;

    TaskChangeDispatcher(Context context) {
        this.context = context;
    }

    void notifyChanged(boolean alarmsChanged) {
        if (alarmsChanged) TaskAlarmReceiver.schedule(context);
        WidgetUpdates.notifyWidgetDataChanged(context);
        context.sendBroadcast(new Intent(TaskStore.ACTION_TASKS_CHANGED)
                .setPackage(context.getPackageName()));
    }

    void requestSync(TaskStore.TaskList list) {
        if (list != null && !list.isLocal() && list.syncEnabled) {
            context.getContentResolver().notifyChange(TaskContract.uri(context, "tasks"), null,
                    ContentResolver.NOTIFY_SYNC_TO_NETWORK);
        }
    }

    void dismiss(long taskId) {
        TaskAlarmReceiver.dismiss(context, taskId);
    }
}
