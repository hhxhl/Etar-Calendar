package com.android.calendar;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/** Date grouping and header lookup shared by agenda, search and task lists. */
public final class DatedListRows {
    private DatedListRows() {}

    public static <R> int findHeader(List<R> rows, LocalDate target,
            Function<R, LocalDate> headerDay, Predicate<R> stop) {
        int last = -1;
        for (int i = 0; i < rows.size(); i++) {
            R row = rows.get(i);
            if (stop.test(row)) break;
            LocalDate day = headerDay.apply(row);
            if (day == null) continue;
            last = i;
            if (!day.isBefore(target)) return i;
        }
        return last;
    }
    /** Input is sorted by display date; null today disables insertion of an empty today header. */
    public static <T, R> void appendDays(List<R> rows, List<DatedItemsRepository.Item<T>> items,
            LocalDate today, Function<LocalDate, R> header,
            Function<DatedItemsRepository.Item<T>, R> item) {
        LocalDate previous = null;
        boolean todayAdded = today == null;
        for (DatedItemsRepository.Item<T> value : items) {
            LocalDate date = value.day;
            if (!date.equals(previous)) {
                if (!todayAdded && date.isAfter(today)) {
                    rows.add(header.apply(today));
                    todayAdded = true;
                }
                rows.add(header.apply(date));
                if (date.equals(today)) todayAdded = true;
                previous = date;
            }
            rows.add(item.apply(value));
        }
        if (!todayAdded) rows.add(header.apply(today));
    }
}
