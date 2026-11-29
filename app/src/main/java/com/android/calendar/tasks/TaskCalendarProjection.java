package com.android.calendar.tasks;

import android.content.Context;
import com.android.calendar.Event;
import com.android.calendar.Utils;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;

/** Projects dated tasks into the shared calendar drawing model, independently of UI actions. */
public final class TaskCalendarProjection {
    private static final long JULIAN_EPOCH = 2440588L;
    private TaskCalendarProjection() {}

    /** Project dated tasks into the display model without writing them to CalendarProvider. */
    public static void append(Context context, ArrayList<Event> events, int firstDay, int lastDay) {
        append(context, events, firstDay, lastDay, null, false);
    }

    public static void append(Context context, ArrayList<Event> events, int firstDay, int lastDay,
            java.util.Set<String> listIds, boolean includeOverdue) {
        if (lastDay < firstDay) return;
        ZoneId zone = ZoneId.of(Utils.getTimeZone(context, null));
        LocalDate first = LocalDate.ofEpochDay(firstDay - JULIAN_EPOCH);
        LocalDate end = LocalDate.ofEpochDay(lastDay - JULIAN_EPOCH + 1);
        long from = first.atStartOfDay(zone).toInstant().toEpochMilli();
        long until = end.atStartOfDay(zone).toInstant().toEpochMilli();
        long utcFrom = first.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        long utcUntil = end.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        TaskStore store = TaskStore.get(context);
        java.util.List<TaskStore.Task> tasks = store.datedTasks(from, until, utcFrom, utcUntil);
        if (includeOverdue) {
            java.util.Set<Long> seen = new java.util.HashSet<>();
            for (TaskStore.Task task : tasks) seen.add(task.id);
            for (TaskStore.Task task : store.overdueTasks(from, utcFrom))
                if (seen.add(task.id)) tasks.add(task);
        }
        boolean mergeTimes = TaskTimePresentation.enabled(context);
        for (TaskStore.Task task : tasks) {
            if (listIds != null && !listIds.contains(Long.toString(task.listId))) continue;
            Event item = Event.newInstance();
            item.taskId = task.id;
            item.taskCompleted = task.done;
            item.taskInProgress = task.inProgress;
            item.taskNoDeadline = task.due == null;
            TaskTimePresentation times = TaskTimePresentation.of(task, mergeTimes);
            item.taskRange = times.range;
            item.taskDue = task.due == null ? 0 : task.due;
            item.taskDueAllDay = task.allDay;
            // Negative identity is reserved for tasks in the display model only.
            item.id = -task.id - 1;
            item.title = task.title;
            item.allDay = task.hasRange() ? task.rangeAllDay() : task.displayAllDay();
            item.hasAlarm = task.alarm;
            item.isRepeating = task.rule != null;
            item.color = TaskAppearance.displayColor(context, task);
            item.taskCountdown = task.due != null && task.countdown && !task.done;
            ZoneId drawingZone = item.allDay ? ZoneOffset.UTC : zone;
            item.startMillis = TaskTimes.rangeStart(task);
            item.endMillis = TaskTimes.drawingEnd(task);
            ZonedDateTime startDate = Instant.ofEpochMilli(item.startMillis).atZone(drawingZone);
            ZonedDateTime endDate = Instant.ofEpochMilli(item.endMillis).atZone(drawingZone);
            // Midnight is the exclusive end of the preceding day, as in CalendarProvider.
            boolean midnightEnd = endDate.toLocalTime().equals(java.time.LocalTime.MIDNIGHT);
            // A synthetic drawing interval must not make a point span two days.
            boolean timedPoint = !item.allDay && !times.range;
            LocalDate lastDate = timedPoint ? startDate.toLocalDate()
                    : midnightEnd ? endDate.toLocalDate().minusDays(1) : endDate.toLocalDate();
            item.startDay = (int) (startDate.toLocalDate().toEpochDay() + JULIAN_EPOCH);
            item.endDay = (int) (lastDate.toEpochDay() + JULIAN_EPOCH);
            item.startTime = item.allDay ? 0 : startDate.getHour() * 60 + startDate.getMinute();
            item.endTime = timedPoint ? Math.min(1440, item.startTime + 1)
                    : item.allDay || midnightEnd ? 1440 : endDate.getHour() * 60 + endDate.getMinute();
            if (item.startDay > lastDay || (item.endDay < firstDay && !includeOverdue)) continue;
            if (item.endDay < firstDay && (task.done || task.due == null)) continue;
            events.add(item);
        }
        events.sort(Comparator.comparingInt((Event item) -> item.startDay)
                .thenComparingInt(item -> item.startTime)
                .thenComparing(Comparator.comparingLong((Event item) -> item.endMillis).reversed())
                .thenComparing(item -> item.title == null ? "" : item.title.toString()));
    }
}
