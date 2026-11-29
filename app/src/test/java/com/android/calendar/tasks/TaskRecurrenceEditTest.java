package com.android.calendar.tasks;

import java.time.Instant;
import java.time.ZoneId;
import org.junit.Test;
import static org.junit.Assert.*;

public class TaskRecurrenceEditTest {
    private static long ms(String value) { return Instant.parse(value).toEpochMilli(); }

    @Test public void unchangedCustomRuleAndAnchorSurviveEdit() {
        TaskStore.Task task = new TaskStore.Task();
        task.rule = "FREQ=WEEKLY;BYDAY=MO,WE";
        task.due = ms("2026-11-30T09:00:00Z");
        task.anchor = ms("2026-11-25T09:00:00Z");
        task.tz = "UTC";
        task.repeatMinute = 540;
        int preset = TaskRecurrence.presetIndex(task.rule);
        assertEquals(-1, preset);
        new TaskRecurrence.EditState(task).apply(task, preset, preset, ZoneId.of("UTC"));
        assertEquals("FREQ=WEEKLY;BYDAY=MO,WE", task.rule);
        assertEquals(Long.valueOf(ms("2026-11-25T09:00:00Z")), task.anchor);
        assertEquals(Integer.valueOf(540), task.repeatMinute);
    }

    @Test public void editedScheduleResetsAnchorAndWallClock() {
        TaskStore.Task task = new TaskStore.Task();
        task.due = ms("2026-11-30T09:00:00Z");
        task.tz = "Asia/Taipei";
        TaskRecurrence.EditState state = new TaskRecurrence.EditState(task);
        task.due = ms("2026-12-01T10:15:00Z");
        state.apply(task, 0, 1, ZoneId.of(task.tz));
        assertEquals("FREQ=DAILY", task.rule);
        assertEquals(task.due, task.anchor);
        assertEquals(Integer.valueOf(18 * 60 + 15), task.repeatMinute);
    }

    @Test public void dateOnlyScheduleDoesNotStoreWallClock() {
        TaskStore.Task task = new TaskStore.Task();
        TaskRecurrence.EditState state = new TaskRecurrence.EditState(task);
        task.due = ms("2026-12-01T00:00:00Z");
        task.allDay = true;
        state.apply(task, 0, 3, ZoneId.of("Asia/Taipei"));
        assertEquals("FREQ=MONTHLY", task.rule);
        assertEquals(task.due, task.anchor);
        assertNull(task.repeatMinute);
    }
}
