package com.android.calendar.tasks;

import com.android.calendar.DatedItemsRepository;
import com.android.calendar.DatedListRows;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Builds task sections and date headers independently of the fragment lifecycle. */
final class TaskListRows {
    enum Kind {
        DATE(0), TASK(1), COMPLETED_TOGGLE(2), EMPTY(3), UNDATED_HEADER(3), UNDATED_TOGGLE(4);
        final int viewType;
        Kind(int viewType) { this.viewType = viewType; }
    }

    static final class Row {
        final Kind kind;
        final LocalDate day;
        final TaskStore.Task task;
        final int count;

        private Row(Kind kind, LocalDate day, TaskStore.Task task, int count) {
            this.kind = kind;
            this.day = day;
            this.task = task;
            this.count = count;
        }

        static Row date(LocalDate day) { return new Row(Kind.DATE, day, null, 0); }
        static Row item(DatedItemsRepository.Item<TaskStore.Task> item) {
            return new Row(Kind.TASK, item.day, item.value, 0);
        }
        static Row section(Kind kind, int count) { return new Row(kind, null, null, count); }
    }

    private TaskListRows() {}

    static List<Row> build(List<DatedItemsRepository.Item<TaskStore.Task>> items,
            LocalDate today, boolean showUndated, boolean showCompleted) {
        return build(items, today, showUndated, showCompleted, null);
    }

    static List<Row> build(List<DatedItemsRepository.Item<TaskStore.Task>> items,
            LocalDate today, boolean showUndated, boolean showCompleted, LocalDate target) {
        List<DatedItemsRepository.Item<TaskStore.Task>> pending = new ArrayList<>();
        List<DatedItemsRepository.Item<TaskStore.Task>> completed = new ArrayList<>();
        for (DatedItemsRepository.Item<TaskStore.Task> item : items) {
            (item.value.done ? completed : pending).add(item);
        }
        List<Row> rows = new ArrayList<>();
        appendDays(rows, pending, today, showUndated, true);
        if (target != null && rows.stream().noneMatch(row -> row.kind == Kind.DATE && target.equals(row.day))) {
            int index = rows.size();
            for (int i = 0; i < rows.size(); i++) {
                Row row = rows.get(i);
                if (row.day != null && row.day.isAfter(target)) { index = i; break; }
            }
            rows.add(index, Row.date(target));
        }
        if (pending.isEmpty() && completed.isEmpty()) rows.add(Row.section(Kind.EMPTY, 0));
        if (!completed.isEmpty()) {
            rows.add(Row.section(Kind.COMPLETED_TOGGLE, completed.size()));
            if (showCompleted) appendDays(rows, completed, today, true, false);
        }
        return rows;
    }

    private static void appendDays(List<Row> rows, List<DatedItemsRepository.Item<TaskStore.Task>> items,
            LocalDate today, boolean showUndated, boolean pending) {
        List<DatedItemsRepository.Item<TaskStore.Task>> dated = new ArrayList<>();
        List<DatedItemsRepository.Item<TaskStore.Task>> undated = new ArrayList<>();
        for (DatedItemsRepository.Item<TaskStore.Task> item : items) {
            (item.day == null ? undated : dated).add(item);
        }
        if (pending && !undated.isEmpty()) {
            rows.add(Row.section(Kind.UNDATED_TOGGLE, undated.size()));
            if (showUndated) for (DatedItemsRepository.Item<TaskStore.Task> item : undated)
                rows.add(Row.item(item));
        }
        DatedListRows.appendDays(rows, dated, pending ? today : null, Row::date, Row::item);
        if (!pending && !undated.isEmpty()) {
            rows.add(Row.section(Kind.UNDATED_HEADER, undated.size()));
            for (DatedItemsRepository.Item<TaskStore.Task> item : undated)
                rows.add(Row.item(item));
        }
    }
}
