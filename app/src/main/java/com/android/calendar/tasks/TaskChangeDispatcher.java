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
        notifyChanged(alarmsChanged, null);
    }

    void notifyChanged(boolean alarmsChanged, TaskStore.TaskList syncList) {
        int flags = syncList != null && !syncList.isLocal() && syncList.syncEnabled
                ? ContentResolver.NOTIFY_SYNC_TO_NETWORK : 0;
        context.getContentResolver().notifyChange(TaskContract.uri(context, TaskContract.TASKS), null, flags);
        context.getContentResolver().notifyChange(TaskContract.uri(context, TaskContract.TASK_LISTS), null, 0);
        if (alarmsChanged) TaskAlarmReceiver.schedule(context);
        WidgetUpdates.notifyWidgetDataChanged(context);
        context.sendBroadcast(new Intent(TaskStore.ACTION_TASKS_CHANGED)
                .setPackage(context.getPackageName()));
    }

    void dismiss(long taskId) {
        TaskAlarmReceiver.dismiss(context, taskId);
    }
}
