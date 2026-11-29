package com.android.calendar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Indexes timed events by visible Julian day while retaining their original list indices.
 * DayView replaces its event list on reload; a changed list or date range invalidates the index.
 */
final class TimedEventIndex {
    private List<Event> source;
    private int firstDay;
    private int dayCount;
    private List<List<Integer>> days = Collections.emptyList();

    List<Integer> forDay(List<Event> events, int first, int count, int day) {
        if (source != events || firstDay != first || dayCount != count) {
            rebuild(events, first, count);
        }
        int offset = day - firstDay;
        return offset >= 0 && offset < dayCount
                ? days.get(offset) : Collections.emptyList();
    }

    private void rebuild(List<Event> events, int first, int count) {
        List<List<Integer>> indexed = new ArrayList<>(count);
        for (int i = 0; i < count; i++) indexed.add(new ArrayList<>());
        for (int i = 0; i < events.size(); i++) {
            Event event = events.get(i);
            if (event.drawAsAllday()) continue;
            int start = Math.max(0, event.startDay - first);
            int end = Math.min(count - 1, event.endDay - first);
            for (int offset = start; offset <= end; offset++) {
                indexed.get(offset).add(i);
            }
        }
        source = events;
        firstDay = first;
        dayCount = count;
        days = indexed;
    }
}
