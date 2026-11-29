package com.android.calendar;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class DatedListRowsTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 29);

    @Test public void insertsTodayBetweenPastAndFutureAndGroupsSameDay() {
        List<String> rows = new ArrayList<>();
        var items = List.of(new DatedItemsRepository.Item<>(TODAY.minusDays(1), "a"),
                new DatedItemsRepository.Item<>(TODAY.minusDays(1), "b"),
                new DatedItemsRepository.Item<>(TODAY.plusDays(1), "c"));
        DatedListRows.appendDays(rows, items, TODAY, LocalDate::toString, item -> item.value);
        assertEquals(List.of("2026-11-28", "a", "b", "2026-11-29", "2026-11-30", "c"), rows);
    }

    @Test public void existingTodayHeaderIsNotDuplicated() {
        List<String> rows = new ArrayList<>();
        DatedListRows.appendDays(rows, List.of(new DatedItemsRepository.Item<>(TODAY, "a")),
                TODAY, LocalDate::toString, item -> item.value);
        assertEquals(List.of("2026-11-29", "a"), rows);
    }

    @Test public void headerLookupStopsBeforeCompletedSection() {
        List<String> rows = List.of("2026-11-28", "a", "2026-11-29", "completed", "2026-11-30");
        int index = DatedListRows.findHeader(rows, TODAY.plusDays(1),
                row -> row.startsWith("2026") ? LocalDate.parse(row) : null, "completed"::equals);
        assertEquals(2, index);
    }
}
