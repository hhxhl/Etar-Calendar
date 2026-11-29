package com.android.calendar.tasks;

import com.android.calendar.DatedItemsRepository;
import java.time.LocalDate;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.android.calendar.tasks.TaskListRows.Kind.*;

public class TaskListRowsTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 29);

    private static DatedItemsRepository.Item<TaskStore.Task> item(LocalDate day, boolean done) {
        TaskStore.Task task = new TaskStore.Task();
        task.done = done;
        return new DatedItemsRepository.Item<>(day, task);
    }

    @Test public void collapsedSectionsKeepCountsAndTodayHeader() {
        var rows = TaskListRows.build(List.of(item(null, false), item(null, true)), TODAY, false, false);
        assertEquals(List.of(UNDATED_TOGGLE, DATE, COMPLETED_TOGGLE), rows.stream().map(row -> row.kind).toList());
        assertEquals(1, rows.get(0).count);
        assertEquals(TODAY, rows.get(1).day);
        assertEquals(1, rows.get(2).count);
    }

    @Test public void expandedSectionsPreserveUndatedAndCompletedItems() {
        var rows = TaskListRows.build(List.of(item(TODAY, false), item(null, false),
                item(TODAY, true), item(null, true)), TODAY, true, true);
        assertEquals(List.of(UNDATED_TOGGLE, TASK, DATE, TASK, COMPLETED_TOGGLE, DATE, TASK, UNDATED_HEADER, TASK),
                rows.stream().map(row -> row.kind).toList());
        assertTrue(rows.get(8).task.done);
    }

    @Test public void emptyListStillDisplaysToday() {
        var rows = TaskListRows.build(List.of(), TODAY, true, false);
        assertEquals(List.of(DATE, EMPTY), rows.stream().map(row -> row.kind).toList());
    }
}
