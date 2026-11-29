package com.android.calendar;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CalendarContract.Calendars;
import android.widget.Toast;

import com.android.calendar.icalendar.IcalImporter;
import com.android.calendar.icalendar.IcalendarUtils;
import com.android.calendar.icalendar.VCalendar;
import com.android.calendar.icalendar.VEvent;
import com.android.calendar.tasks.TaskIcalReader;
import com.android.calendar.tasks.TaskStore;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import ws.xsoh.etar.R;

/** One file entry point; each supported component is imported into its own data source. */
public class ImportActivity extends Activity {
    private final List<IcalImporter.Parsed> events = new ArrayList<>();
    private final List<TaskIcalReader.Parsed> tasks = new ArrayList<>();
    private int warnings;
    private boolean parsedReady;

    private static final class Target {
        final long id;
        final String name;
        Target(long id, String name) { this.id = id; this.name = name; }
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!isValidIntent()) {
            Toast.makeText(this, R.string.cal_nothing_to_import, Toast.LENGTH_SHORT).show();
            finish();
        } else parseCalFile();
    }

    private boolean active() { return !isFinishing() && !isDestroyed(); }

    private void showErrorToast() {
        if (!active()) return;
        Toast.makeText(this, R.string.cal_import_error_msg, Toast.LENGTH_SHORT).show();
        finish();
    }

    private void parseCalFile() {
        new Thread(() -> {
            try {
                VCalendar calendar = IcalendarUtils.readCalendarFromFile(this, getIntent().getData());
                if (calendar == null || (calendar.getAllEvents().isEmpty() && calendar.getAllTodos().isEmpty())
                        || "CANCEL".equalsIgnoreCase(calendar.getProperty(VCalendar.METHOD)))
                    throw new IllegalArgumentException("Empty or cancelled calendar");
                List<IcalImporter.Parsed> parsedEvents = new ArrayList<>();
                List<TaskIcalReader.Parsed> parsedTasks = new ArrayList<>();
                int invalid = 0, limited = 0;
                for (VEvent event : calendar.getAllEvents()) {
                    try {
                        IcalImporter.Parsed data = IcalImporter.parse(event);
                        parsedEvents.add(data);
                        if (data.limited) limited++;
                    } catch (RuntimeException e) { invalid++; }
                }
                for (List<String> todo : calendar.getAllTodos()) {
                    try { parsedTasks.add(TaskIcalReader.parse(todo)); }
                    catch (RuntimeException e) { invalid++; }
                }
                int skipped = invalid, warningCount = limited;
                runOnUiThread(() -> {
                    if (!active()) return;
                    events.addAll(parsedEvents);
                    tasks.addAll(parsedTasks);
                    warnings = warningCount;
                    parsedReady = true;
                    if (skipped != 0) {
                        new AlertDialog.Builder(this)
                                .setMessage(getString(R.string.ics_import_invalid_items, skipped))
                                .setPositiveButton(android.R.string.ok, (d,w) -> finish())
                                .setOnCancelListener(d -> finish()).show();
                    } else if (events.isEmpty()) chooseList(null);
                    else checkCalendarPermissions();
                });
            } catch (Exception e) { runOnUiThread(this::showErrorToast); }
        }, "ics-parse").start();
    }

    private void checkCalendarPermissions() {
        if (checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.WRITE_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR}, 1);
        } else chooseCalendar();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 1 && results.length == 2
                && results[0] == PackageManager.PERMISSION_GRANTED && results[1] == PackageManager.PERMISSION_GRANTED) {
            // The Activity may have been recreated during the permission request.
            if (!parsedReady) return;
            chooseCalendar();
        } else showErrorToast();
    }

    private void chooseCalendar() {
        List<Target> targets = new ArrayList<>();
        try (Cursor c = getContentResolver().query(Calendars.CONTENT_URI,
                new String[]{Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME},
                Calendars.CALENDAR_ACCESS_LEVEL + ">=? AND " + Calendars.VISIBLE + "=1",
                new String[]{Integer.toString(Calendars.CAL_ACCESS_CONTRIBUTOR)}, Calendars.CALENDAR_DISPLAY_NAME)) {
            if (c != null) while (c.moveToNext())
                targets.add(new Target(c.getLong(0), c.getString(1) + " (" + c.getString(2) + ")"));
        } catch (RuntimeException e) { showErrorToast(); return; }
        chooseTarget(targets, R.string.ics_import_choose_calendar, R.string.ics_import_no_calendar,
                calendar -> { if (tasks.isEmpty()) confirm(calendar, null); else chooseList(calendar); });
    }

    private void chooseList(Target calendar) {
        List<Target> targets = new ArrayList<>();
        boolean localOnly = false, remoteOnly = false;
        for (TaskIcalReader.Parsed task : tasks) {
            localOnly |= task.getLocalOnly();
            remoteOnly |= task.getRemoteOnly();
        }
        try {
            for (TaskStore.TaskList list : TaskStore.get(this).lists()) {
                if (!list.isWritable() || (localOnly && !list.isLocal()) || (remoteOnly && list.isLocal())) continue;
                String name = list.name.isEmpty() ? getString(R.string.tasks_default_list) : list.name;
                targets.add(new Target(list.id, name + " (" + (list.isLocal()
                        ? getString(R.string.tasks_offline_list) : list.accountName) + ")"));
            }
        } catch (RuntimeException e) { showErrorToast(); return; }
        chooseTarget(targets, R.string.ics_import_choose_list, localOnly && remoteOnly
                ? R.string.ics_import_no_compatible_list : localOnly ? R.string.ics_import_no_local_list
                : remoteOnly ? R.string.ics_import_no_remote_list : R.string.ics_import_no_list,
                list -> confirm(calendar, list));
    }

    private void chooseTarget(List<Target> targets, int title, int emptyMessage, Consumer<Target> chosen) {
        if (!active()) return;
        if (targets.isEmpty()) {
            new AlertDialog.Builder(this).setMessage(emptyMessage)
                    .setPositiveButton(android.R.string.ok, (d,w) -> finish())
                    .setOnCancelListener(d -> finish()).show();
            return;
        }
        String[] names = new String[targets.size()];
        for (int i = 0; i < targets.size(); i++) names[i] = targets.get(i).name;
        new AlertDialog.Builder(this).setTitle(title).setItems(names, (d,i) -> chosen.accept(targets.get(i)))
                .setNegativeButton(android.R.string.cancel, (d,w) -> finish())
                .setOnCancelListener(d -> finish()).show();
    }

    private void confirm(Target calendar, Target list) {
        StringBuilder message = new StringBuilder();
        if (calendar != null)
            message.append(getString(R.string.ics_import_confirm, events.size(), calendar.name));
        if (list != null) {
            if (message.length() > 0) message.append("\n\n");
            message.append(getString(R.string.ics_import_confirm_tasks, tasks.size(), list.name));
        }
        if (warnings > 0) message.append("\n\n").append(getString(R.string.ics_import_limited, warnings));
        new AlertDialog.Builder(this).setMessage(message.toString())
                .setPositiveButton(R.string.ics_import_action, (d,w) -> importItems(calendar, list))
                .setNegativeButton(android.R.string.cancel, (d,w) -> finish())
                .setOnCancelListener(d -> finish()).show();
    }

    private void importItems(Target calendar, Target list) {
        new Thread(() -> {
            // CalendarProvider and TaskStore cannot share a transaction. Report each outcome.
            StringBuilder message = new StringBuilder();
            if (calendar != null) {
                IcalImporter.Result result;
                try { result = IcalImporter.insert(getContentResolver(), calendar.id, events); }
                catch (Exception e) { result = new IcalImporter.Result(); result.failed = events.size(); }
                message.append(getString(R.string.ics_import_event_result,
                        result.inserted, result.duplicates, result.failed));
            }
            if (list != null) {
                IcalImporter.Result result;
                try { result = TaskStore.get(this).importTasks(list.id, tasks); }
                catch (Exception e) { result = new IcalImporter.Result(); result.failed = tasks.size(); }
                if (message.length() > 0) message.append("\n\n");
                message.append(getString(R.string.ics_import_task_result,
                        result.inserted, result.duplicates, result.failed));
            }
            runOnUiThread(() -> {
                if (!active()) return;
                new AlertDialog.Builder(this).setMessage(message.toString())
                        .setPositiveButton(android.R.string.ok, (d,w) -> finish())
                        .setOnCancelListener(d -> finish()).show();
            });
        }, "ics-import").start();
    }

    private boolean isValidIntent() {
        Intent intent = getIntent();
        Uri uri = intent == null ? null : intent.getData();
        if (uri == null) return false;
        return ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())
                || ContentResolver.SCHEME_FILE.equals(uri.getScheme());
    }
}
