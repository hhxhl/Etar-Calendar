package com.android.calendar.tasks;

import android.content.Context;
import android.content.Intent;
import com.android.calendar.CalendarController;
import com.android.calendar.CalendarItemAccess;
import com.android.calendar.CalendarController.EventType;
import com.android.calendar.Event;
import com.android.calendar.Utils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.WeakHashMap;
import ws.xsoh.etar.R;

/** Shared calendar selection and item-opening actions. */
public final class TaskCalendarUi {
    private static final WeakHashMap<CalendarController, Selection> selections = new WeakHashMap<>();
    private TaskCalendarUi() {}

    public static final class Selection {
        public final long time;
        public final boolean allDay;
        private final int view;
        Selection(long time, boolean allDay, int view) {
            this.time = time;
            this.allDay = allDay;
            this.view = view;
        }
    }

    public static void rememberSelection(CalendarController controller, long time, boolean allDay) {
        selections.put(controller, new Selection(time, allDay, controller.getViewType()));
    }

    public static void clearSelection(CalendarController controller) {
        selections.remove(controller);
    }

    public static Selection selection(CalendarController controller) {
        Selection selection = selections.get(controller);
        return selection != null && selection.view == controller.getViewType()
                && selection.time == controller.getTime() ? selection : null;
    }

    public static void create(Context context, CalendarController controller, long millis,
            boolean allDay, boolean timedTask, boolean task) {
        if (task) {
            createTask(context, millis, timedTask && !allDay, 0);
        } else {
            controller.sendEventRelatedEventWithExtra(context, EventType.CREATE_EVENT, -1,
                    millis, 0, 0, 0, allDay ? CalendarController.EXTRA_CREATE_ALL_DAY : 0, -1);
        }
    }

    public static void createTask(Context context, long listId) {
        context.startActivity(new Intent(context, TaskListActivity.class)
                .putExtra("list_id", listId));
    }

    public static void createTask(Context context, long millis, boolean timed, long listId) {
        context.startActivity(new Intent(context, TaskListActivity.class)
                .putExtra("date", millis).putExtra("timed_task", timed)
                .putExtra("list_id", listId).putExtra("calendar_zone", Utils.getTimeZone(context, null)));
    }

    public static void showCreate(Context context, CalendarController controller, long millis,
            boolean allDay, boolean timedTask) {
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.tasks_new_item)
                .setItems(new CharSequence[]{context.getString(R.string.tasks_create_event_type),
                        context.getString(R.string.tasks_title)},
                        (dialog, which) -> create(context, controller, millis, allDay, timedTask, which == 1))
                .show();
    }

    public static void openTask(Context context, long taskId) {
        context.startActivity(new Intent(context, TaskListActivity.class).putExtra("task_id", taskId));
    }

    public static void openItem(Context context, CalendarController controller, Event item) {
        if (item.isTask()) {
            openTask(context, item.getTaskId());
        } else {
            long type = CalendarItemAccess.canEdit(context, item)
                    ? EventType.EDIT_EVENT : EventType.VIEW_EVENT_DETAILS;
            controller.sendEventRelatedEvent(context, type, item.id,
                    item.startMillis, item.endMillis, 0, 0, -1);
        }
    }
}
