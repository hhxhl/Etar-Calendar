package com.android.calendar.month;

import android.database.MatrixCursor;
import android.net.Uri;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import static org.junit.Assert.*;

public class MonthEventLoaderTest {
    private static MonthEventLoader.Query range(int start) {
        return new MonthEventLoader.Query(Uri.parse("content://test/" + start),
                start, start + 41, "visible=1");
    }

    @Test public void cachedResultsFollowTheQueryThatProducedThem() {
        MonthEventLoader.Query first = range(100);
        MonthEventLoader loader = new MonthEventLoader(
                InstrumentationRegistry.getInstrumentation().getTargetContext(), first, null);
        try (MonthEventLoader.Result cached = new MonthEventLoader.Result(
                new MatrixCursor(new String[]{"_id"}), first)) {
            loader.setQuery(range(100));
            assertTrue(loader.isCurrent(cached));
            loader.setQuery(range(130));
            assertFalse(loader.isCurrent(cached));
            MonthEventLoader.Query back = range(100);
            loader.setQuery(back);
            assertFalse(loader.isCurrent(cached));
            try (MonthEventLoader.Result fresh = new MonthEventLoader.Result(
                    new MatrixCursor(new String[]{"_id"}), back)) {
                assertTrue(loader.isCurrent(fresh));
                loader.setFilter("visible=1 AND declined=0");
                assertFalse(loader.isCurrent(fresh));
            }
        }
    }
}
