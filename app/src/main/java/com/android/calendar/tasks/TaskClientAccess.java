package com.android.calendar.tasks;

import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

import java.time.ZoneId;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Public, deliberately limited business-field API. Never expose or edit sync metadata here. */
final class TaskClientAccess {
    private static final String[] LIST_COLUMNS = {
        "_id", "list_name", "list_color", "visible", "account_name", "account_type", "writable"
    };
    private static final String[] TASK_COLUMNS = {
        "_id", "list_id", "title", "description", "dtstart", "due", "is_allday", "tz",
        "status", "priority", "rrule", "url", "alarm_at", "writable"
    };
    private static final String[] EDITABLE = {
        "list_id", "title", "description", "dtstart", "due", "is_allday", "tz",
        "status", "priority", "url", "alarm_at"
    };
    private final TaskStore store;
    private final Context context;
    TaskClientAccess(TaskStore store, Context context) {
        this.store = store;
        this.context = context;
    }

    private static void noSql(String selection, String[] args) {
        if (selection != null || (args != null && args.length != 0))
            throw new IllegalArgumentException("Use item URIs or list_id query parameter, not SQL selections");
    }

    private static void requireTasks(String table) {
        if (!TaskContract.TASKS.equals(table))
            throw new IllegalArgumentException("Only task items may be changed in client mode");
    }

    private static long positive(Long value, String key) {
        if (value == null || value <= 0) throw new IllegalArgumentException(key + " must be a positive ID");
        return value;
    }

    private static Long integer(ContentValues values, String key) {
        Object value = values.get(key);
        if (value == null) return null;
        if (value instanceof Boolean) return (Boolean) value ? 1L : 0L;
        if (value instanceof Byte || value instanceof Short || value instanceof Integer || value instanceof Long
                || value instanceof String) {
            try { return Long.valueOf(value.toString()); }
            catch (NumberFormatException ignored) { }
        }
        throw new IllegalArgumentException(key + " must be an integer");
    }

    private static int flag(ContentValues values, String key) {
        Long n = integer(values, key);
        if (n == null || (n != 0 && n != 1)) throw new IllegalArgumentException(key + " must be 0 or 1");
        return n.intValue();
    }

    Cursor query(Uri uri, String table, Long id, String[] projection, String selection, String[] args, String order) {
        noSql(selection, args);
        if (order != null && !order.isEmpty()) throw new IllegalArgumentException("Custom sort is not supported");
        boolean lists = TaskContract.TASK_LISTS.equals(table);
        if (!lists) requireTasks(table);
        String[] allowed = lists ? LIST_COLUMNS : TASK_COLUMNS;
        String[] columns = projection == null ? allowed : projection;
        for (String column : columns)
            if (!Arrays.asList(allowed).contains(column)) throw new IllegalArgumentException("Unknown client column: " + column);
        MatrixCursor cursor = new MatrixCursor(columns);
        if (lists) {
            for (TaskStore.TaskList list : store.lists()) {
                if (id != null && id != list.id) continue;
                row(cursor, columns, allowed, new Object[]{
                    list.id, list.name, list.color, list.visible ? 1 : 0,
                    list.accountName, list.accountType, list.isWritable() ? 1 : 0
                });
            }
        } else {
            String listParam = uri.getQueryParameter("list_id");
            long listId = listParam == null ? 0 : positive(Long.valueOf(listParam), "list_id");
            if (id != null) {
                TaskStore.Task task = store.find(id);
                if (task != null && (listId == 0 || listId == task.listId)) taskRow(cursor, columns, task);
            } else {
                for (TaskStore.Task task : store.tasks(listId)) taskRow(cursor, columns, task);
            }
        }
        cursor.setNotificationUri(context.getContentResolver(), TaskContract.uri(context, table));
        return cursor;
    }

    private static void row(MatrixCursor cursor, String[] columns, String[] allowed, Object[] values) {
        Map<String,Object> fields = new LinkedHashMap<>();
        for (int i = 0; i < allowed.length; i++) fields.put(allowed[i], values[i]);
        Object[] result = new Object[columns.length];
        for (int i = 0; i < columns.length; i++) result[i] = fields.get(columns[i]);
        cursor.addRow(result);
    }

    private static void taskRow(MatrixCursor cursor, String[] columns, TaskStore.Task task) {
        row(cursor, columns, TASK_COLUMNS, new Object[]{
            task.id, task.listId, task.title, task.notes, task.start, task.due, task.allDay ? 1 : 0,
            task.tz, task.done ? 2 : task.inProgress ? 1 : 0, task.priority, task.rule,
            task.url, task.alarmTime(), task.writable ? 1 : 0
        });
    }

    private static boolean edit(TaskStore.Task task, ContentValues values, boolean creating) {
        Objects.requireNonNull(values);
        for (String field : values.keySet())
            if (!Arrays.asList(EDITABLE).contains(field)) throw new IllegalArgumentException("Not a writable client field: " + field);
        if (creating || values.containsKey("list_id")) {
            long listId = positive(integer(values, "list_id"), "list_id");
            if (!creating && listId != task.listId) throw new IllegalArgumentException("Moving a task is not supported");
            task.listId = listId;
        }
        if (values.containsKey("title")) task.title = values.getAsString("title");
        if (task.title == null || task.title.trim().isEmpty()) throw new IllegalArgumentException("title is required");
        if (values.containsKey("description")) task.notes = Objects.toString(values.getAsString("description"), "");
        if (values.containsKey("url")) task.url = Objects.toString(values.getAsString("url"), "");
        boolean dateEdit = values.containsKey("dtstart") || values.containsKey("due")
                || values.containsKey("is_allday") || values.containsKey("tz");
        if (dateEdit && !creating && (task.rule != null || task.hasRecurrenceDates))
            throw new IllegalArgumentException("Edit recurring dates in Etar");
        if (values.containsKey("dtstart")) task.start = integer(values, "dtstart");
        if (values.containsKey("due")) task.due = integer(values, "due");
        if (values.containsKey("is_allday")) {
            boolean allDay = flag(values, "is_allday") != 0;
            if (!creating && allDay != task.allDay &&
                    ((task.start != null && !values.containsKey("dtstart")) ||
                     (task.due != null && !values.containsKey("due"))))
                throw new IllegalArgumentException("Supply dates when changing all-day mode");
            task.allDay = allDay;
        }
        if (values.containsKey("tz")) {
            task.tz = values.getAsString("tz");
            if (task.tz != null) ZoneId.of(task.tz);
        }
        if (values.containsKey("priority")) {
            Long n = integer(values, "priority");
            if (n == null || n < 0 || n > 9) throw new IllegalArgumentException("priority must be 0..9");
            task.priority = n.intValue();
        }
        if (values.containsKey("alarm_at")) {
            task.alarmAbsolute = integer(values, "alarm_at");
            task.alarm = task.alarmAbsolute != null;
            task.alarmMode = TaskStore.Task.ALARM_ABSOLUTE;
            task.alarmOffset = 0;
        }
        if (task.alarm && task.alarmTime() == null)
            throw new IllegalArgumentException("Reminder needs a valid time");
        if (dateEdit || creating) {
            validateDates(task.start, task.due, task.allDay, task.local);
            task.anchor = task.displayTime();
        }
        if (!values.containsKey("status")) return task.done;
        Long status = integer(values, "status");
        if (status == null || (status != 0 && status != 2))
            throw new IllegalArgumentException("Writable status is 0 (not completed) or 2 (completed)");
        // An in-progress remote state can be completed, but should not be silently reset.
        if (task.inProgress && status == 0)
            throw new IllegalArgumentException("Reset in-progress status in Etar");
        return status == 2;
    }

    static void validateDates(Long start, Long due, boolean allDay, boolean local) {
        if (start != null && due != null && (start > due || (!local && start.equals(due))))
            throw new IllegalArgumentException("Invalid task start/due order");
        if (allDay && ((start != null && Math.floorMod(start, 86400000L) != 0)
                || (due != null && Math.floorMod(due, 86400000L) != 0)))
            throw new IllegalArgumentException("All-day dates must be UTC midnight");
    }

    Uri insert(String table, ContentValues values) {
        requireTasks(table);
        TaskStore.Task task = new TaskStore.Task();
        TaskStore.TaskList list = store.findList(positive(integer(values, "list_id"), "list_id"));
        if (list == null || !list.isWritable()) throw new SecurityException("List is not writable");
        task.local = list.isLocal();
        boolean done = edit(task, values, true);
        long id = store.save(task, done);
        if (id <= 0) throw new IllegalStateException("Task was not saved");
        return ContentUris.withAppendedId(TaskContract.uri(context, TaskContract.TASKS), id);
    }

    int update(String table, Long id, ContentValues values, String selection, String[] args) {
        requireTasks(table);
        noSql(selection, args);
        TaskStore.Task task = store.find(positive(id, "task ID"));
        if (task == null) return 0;
        if (!task.writable) throw new SecurityException("Task is not writable");
        if (values.size() == 0) return 0;
        boolean done = edit(task, values, false);
        long result = store.save(task, done);
        if (result == -1) throw new IllegalStateException("Task changed concurrently; query again");
        return result > 0 ? 1 : 0;
    }

    int delete(String table, Long id, String selection, String[] args) {
        requireTasks(table);
        noSql(selection, args);
        long taskId = positive(id, "task ID");
        TaskStore.Task task = store.find(taskId);
        if (task == null) return 0;
        if (!task.writable) throw new SecurityException("Task is not writable");
        return store.delete(taskId, task.revision) ? 1 : 0;
    }
}
