package com.android.calendar.tasks;

import android.database.sqlite.SQLiteDatabase;
import androidx.test.platform.app.InstrumentationRegistry;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class DatedTaskQueryTest {
    @Test public void pointsUseNumericBoundsInCalendarAndUtcWindows() {
        check("2026-12-15", "Asia/Shanghai");
        check("2026-12-15", "UTC");
        check("2026-03-08", "America/Los_Angeles");
        check("2026-11-01", "America/Los_Angeles");
    }

    private void check(String iso, String timezone) {
        LocalDate day = LocalDate.parse(iso);
        ZoneId zone = ZoneId.of(timezone);
        long start = day.atStartOfDay(zone).toInstant().toEpochMilli();
        long end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        long utc = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        long nextUtc = utc + 86_400_000L;
        try (SQLiteDatabase db = SQLiteDatabase.create(null);
             TaskDatabase schema = new TaskDatabase(InstrumentationRegistry.getInstrumentation().getTargetContext())) {
            schema.onCreate(db);
            db.execSQL("INSERT INTO tasklists (list_name) VALUES ('test')");
            db.execSQL("INSERT INTO tasklists (list_name,visible) VALUES ('hidden',0)");
            add(db, "due", null, start, null, false);
            add(db, "start", end - 1, null, null, false);
            add(db, "alarm", null, null, start + 1, false);
            add(db, "dayDue", null, utc, null, true);
            add(db, "dayStart", utc, null, null, true);
            add(db, "range", start - 1, end + 1, null, false);
            add(db, "equal", start, start, null, false);
            add(db, "before", null, start - 1, null, false);
            add(db, "next", end, null, null, false);
            add(db, "nextDay", null, nextUtc, null, true);
            add(db, "undated", null, null, null, false);
            add(db, "hidden", null, start, null, false);
            add(db, "deleted", null, start, null, false);
            db.execSQL("UPDATE tasks SET list_id=2 WHERE _uid='hidden'");
            db.execSQL("UPDATE tasks SET _deleted=1 WHERE _uid='deleted'");

            Set<String> actual = new HashSet<>();
            for (TaskStore.Task task : TaskStore.queryDatedTasks(db, start, end, utc, nextUtc, null)) {
                actual.add(task.title);
            }
            assertEquals(iso + " " + timezone,
                    Set.of("due", "start", "alarm", "dayDue", "dayStart", "range", "equal"), actual);
        }
    }

    private static void add(SQLiteDatabase db, String title, Long start, Long due, Long alarm, boolean allDay) {
        db.execSQL("INSERT INTO tasks (list_id,_uid,title,dtstart,due,alarm_at,is_allday)"
                + " VALUES (1,?,?,?,?,?,?)", new Object[]{title, title, start, due, alarm, allDay ? 1 : 0});
        if (alarm != null) {
            db.execSQL("INSERT INTO properties (task_id,mimetype,data4) VALUES (last_insert_rowid(),?,?)",
                    new Object[]{TaskStore.ALARM_MIME, alarm});
        }
    }
}
