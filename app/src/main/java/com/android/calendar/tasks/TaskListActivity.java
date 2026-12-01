package com.android.calendar.tasks;

import android.Manifest;
import android.app.AlarmManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.net.Uri;
import android.view.View;
import android.view.Menu;
import android.view.MenuItem;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ImageView;
import android.widget.CompoundButton;
import androidx.constraintlayout.widget.ConstraintLayout;
import com.android.calendar.Utils;
import com.android.calendar.DefaultTargets;
import com.android.calendar.settings.SettingsActivity;
import com.android.calendar.colorpicker.ColorPickerDialog;
import com.android.calendar.timezonepicker.TimeZonePickerDialog;
import com.android.calendar.timezonepicker.TimeZonePickerUtils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import ws.xsoh.etar.databinding.SimpleFrameLayoutMaterialBinding;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.android.calendar.theme.DynamicThemeKt;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import ws.xsoh.etar.R;

/** Local task editor. List management lives in Settings. */
public final class TaskListActivity extends AppCompatActivity {
    private TaskStore store;
    private long listId=0;
    private boolean finishAfterPermission, waitingForPermissionSettings;
    private boolean restoredPermissionFlow;
    private Bundle restoredDraft;
    private java.util.function.Supplier<Bundle> captureDraft;
    private Runnable saveEditor, deleteEditor;
    private Bundle initialDraft;
    private String originalRevision;

    private void discardOrFinish() {
        if (captureDraft == null || initialDraft == null
                || sameDraft(initialDraft, captureDraft.get())) {
            finish();
            return;
        }
        com.android.calendar.ItemEditorUi.confirmDiscard(this, this::finish);
    }

    private static boolean sameDraft(Bundle first, Bundle second) {
        if (!first.keySet().equals(second.keySet())) return false;
        for (String key : first.keySet()) {
            if (!java.util.Objects.equals(first.get(key), second.get(key))) return false;
        }
        return true;
    }
    private static final String COLOR_PICKER = "TaskItemColorPicker";
    private static final String ZONE_PICKER = "TaskZonePicker";
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private String name(TaskStore.TaskList l){return l.name.isEmpty()?getString(R.string.tasks_default_list):l.name;}
    @Override public void onCreate(Bundle state) {
        DynamicThemeKt.applyTheme(this);
        super.onCreate(state);
        store=TaskStore.get(this);
        listId=getIntent().getLongExtra("list_id",0);
        if(state!=null){
            listId=state.getLong("list_id");
            finishAfterPermission=state.getBoolean("finish_after_permission");
            waitingForPermissionSettings=state.getBoolean("waiting_for_permission_settings");
            restoredPermissionFlow=finishAfterPermission || waitingForPermissionSettings;
            restoredDraft=state.getBundle("editor_draft");
            initialDraft=state.getBundle("initial_editor_draft");
            originalRevision=state.getString("original_task_revision");
        }
        if (finishAfterPermission || waitingForPermissionSettings) return;
        long id = getIntent().getLongExtra("task_id", 0);
        TaskStore.Task task = id == 0 ? newTask() : store.find(id);
        if (task == null) { finish(); return; }
        if (originalRevision == null) originalRevision = task.revision;
        task.revision = originalRevision;
        // An explicit date means a new reminder from a selected calendar cell.
        // Otherwise open the same editor with all time switches off.
        if (id == 0 && getIntent().hasExtra("date")) {
            long date = getIntent().getLongExtra("date", System.currentTimeMillis());
            task.allDay = !getIntent().getBooleanExtra("timed_task", false);
            String calendarZone = getIntent().getStringExtra("calendar_zone");
            ZoneId selectedZone = calendarZone == null ? ZoneId.systemDefault() : ZoneId.of(calendarZone);
            task.tz = selectedZone.getId();
            task.due = task.allDay ? Instant.ofEpochMilli(date).atZone(selectedZone).toLocalDate()
                    .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() : date;
            task.anchor = task.due;
        }
        edit(task);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putLong("list_id", listId);
        state.putBoolean("finish_after_permission", finishAfterPermission);
        state.putBoolean("waiting_for_permission_settings", waitingForPermissionSettings);
        if (captureDraft != null) state.putBundle("editor_draft", captureDraft.get());
        if (initialDraft != null) state.putBundle("initial_editor_draft", initialDraft);
        state.putString("original_task_revision", originalRevision);
        super.onSaveInstanceState(state);
    }

    @Override protected void onResume() {
        super.onResume();
        if (waitingForPermissionSettings || restoredPermissionFlow) {
            waitingForPermissionSettings = false;
            restoredPermissionFlow = false;
            TaskAlarmReceiver.schedule(this);
            finishEditorAfterPermission();
        }
    }

    private TaskStore.Task newTask() {
        TaskStore.Task task = new TaskStore.Task();
        task.listId = listId;
        return task;
    }

    private void showNoWritableLists() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.tasks_no_writable_lists)
                .setIconAttribute(android.R.attr.alertDialogIcon)
                .setMessage(R.string.tasks_no_writable_lists_message)
                .setPositiveButton(R.string.tasks_add_list_button, (dialog, which) -> {
                    startActivity(new Intent(this, SettingsActivity.class));
                    finish();
                })
                .setNegativeButton(android.R.string.no, (dialog, which) -> finish())
                .setOnCancelListener(dialog -> finish())
                .show();
    }
    private ArrayAdapter<String> adapter(List<String> labels){ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,labels);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);return a;}
    private static void hide(View root, int... ids) {
        for (int id : ids) root.findViewById(id).setVisibility(View.GONE);
    }

    @Override public boolean onCreateOptionsMenu(Menu menu) {
        if (saveEditor == null) return super.onCreateOptionsMenu(menu);
        getMenuInflater().inflate(R.menu.edit_event_title_bar, menu);
        if (deleteEditor != null) menu.add(0, R.id.info_action_delete, 13, R.string.delete_label);
        return true;
    }

    @Override public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (saveEditor != null && id == R.id.action_done) { saveEditor.run(); return true; }
        if (saveEditor != null && (id == R.id.action_cancel || id == android.R.id.home)) {
            discardOrFinish(); return true;
        }
        if (saveEditor == null && id == android.R.id.home) { finish(); return true; }
        if (deleteEditor != null && id == R.id.info_action_delete) { deleteEditor.run(); return true; }
        return super.onOptionsItemSelected(item);
    }

    /** Reuse the event editor's layout, toolbar, separators and Material date/time controls.
     * Only the task-specific binding and persistence are different. */
    private void edit(TaskStore.Task task) {
        SimpleFrameLayoutMaterialBinding binding =
                SimpleFrameLayoutMaterialBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setSupportActionBar(binding.include.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(task.id == 0 ? R.string.tasks_add : R.string.tasks_edit);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        binding.bodyFrame.addView(scroll, new ViewGroup.LayoutParams(-1, -1));
        LinearLayout form = (LinearLayout) getLayoutInflater().inflate(R.layout.edit_event_all, scroll, false);
        scroll.addView(form);
        form.setFocusableInTouchMode(true);
        form.requestFocus();

        EditText title = form.findViewById(R.id.title);
        title.setText(task.title);
        EditText notes = form.findViewById(R.id.description);
        notes.setText(task.notes);
        EditText url = form.findViewById(R.id.url);
        url.setText(task.url);
        CompoundButton countdown = form.findViewById(R.id.event_countdown);
        countdown.setChecked(task.due != null && task.countdown);
        int[] itemColor = {task.color};
        Spinner list = form.findViewById(R.id.calendars_spinner);
        List<TaskStore.TaskList> available = store.lists();
        TaskStore.TaskList currentList = store.findList(task.listId);
        if (task.id == 0 || task.writable) available.removeIf(l -> !l.isWritable()
                || (task.id != 0 && currentList != null && !currentList.isLocal() && l.id != task.listId));
        if (available.isEmpty()) {
            if (task.id == 0) showNoWritableLists();
            else finish();
            return;
        }
        ArrayList<String> names = new ArrayList<>();
        long preferred = task.listId > 0 ? task.listId : DefaultTargets.taskList(this);
        int listPos = -1;
        for (int i = 0; i < available.size(); i++) {
            names.add(name(available.get(i)));
            if (available.get(i).id == preferred) listPos = i;
        }
        boolean chooseList = task.id == 0 && listPos < 0 && available.size() > 1;
        listPos = Math.max(0, listPos);
        if (task.id == 0) task.listId = available.get(listPos).id;
        list.setAdapter(adapter(names));
        list.setSelection(listPos);
        if (chooseList) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.source_choose_list)
                    .setItems(names.toArray(new CharSequence[0]), (dialog, which) -> list.setSelection(which))
                    .setNegativeButton(android.R.string.cancel, (dialog, which) -> finish())
                    .setOnCancelListener(dialog -> finish()).show();
        }
        list.setContentDescription(getString(R.string.tasks_lists));
        ((ImageView) form.findViewById(R.id.calendar_selector_group_icon)).setImageResource(R.drawable.ic_reminder_outline);
        View listColor = form.findViewById(R.id.calendar_selector_group_background);
        Runnable updateColor = () -> {
            int pos = list.getSelectedItemPosition();
            if (pos < 0 || pos >= available.size()) return;
            int color = itemColor[0] != 0 ? itemColor[0] : available.get(pos).color;
            listColor.setBackgroundColor(color == 0 ? getColor(R.color.event_center)
                    : color);
        };
        list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                updateColor.run();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        updateColor.run();
        View palette = form.findViewById(R.id.change_color);
        palette.setEnabled(true);
        palette.setContentDescription(getString(R.string.tasks_choose_color));
        com.android.calendar.colorpicker.ColorPickerSwatch.OnColorSelectedListener colorListener = color -> {
            itemColor[0] = color;
            updateColor.run();
        };
        palette.setOnClickListener(v -> {
            if (getSupportFragmentManager().findFragmentByTag(COLOR_PICKER) != null) return;
            int pos = list.getSelectedItemPosition();
            int selected = itemColor[0] != 0 ? itemColor[0] : pos < 0 ? 0 : available.get(pos).color;
            int[] colors = ColorPickerDialog.defaultColors(this, selected);
            TaskColorPicker picker = new TaskColorPicker();
            picker.initialize(R.string.tasks_choose_color, colors, selected, 4,
                    ColorPickerDialog.paletteSize(this));
            picker.setOnColorSelectedListener(colorListener);
            picker.showOnce(getSupportFragmentManager(), COLOR_PICKER);
        });
        androidx.fragment.app.Fragment colorPicker = getSupportFragmentManager().findFragmentByTag(COLOR_PICKER);
        if (colorPicker instanceof TaskColorPicker)
            ((TaskColorPicker) colorPicker).setOnColorSelectedListener(colorListener);

        // Keep the common title, list, color, notes, URL and recurrence layout.
        hide(form, R.id.imageView, R.id.is_all_day_label, R.id.is_all_day,
                R.id.start_date, R.id.start_time, R.id.end_date, R.id.end_time,
                R.id.timezone_button_row, R.id.timezone_icon, R.id.timezone_button,
                R.id.response_group, R.id.response_row, R.id.organizer_row, R.id.view7, R.id.view2,
                R.id.add_attendees_group, R.id.attendees_icon, R.id.add_attendees_row,
                R.id.where_icon, R.id.where_row, R.id.reminder_icon, R.id.reminder_items_container,
                R.id.reminder_add, R.id.view4, R.id.view5, R.id.view6,
                R.id.visibility_icon, R.id.visibility, R.id.availability_icon, R.id.availability);
        ConstraintLayout.LayoutParams descriptionParams =
                (ConstraintLayout.LayoutParams) form.findViewById(R.id.description_row).getLayoutParams();
        descriptionParams.topToBottom = R.id.view1;
        descriptionParams.topMargin = dp(10);
        form.findViewById(R.id.description_row).setLayoutParams(descriptionParams);

        String defaultZone = getIntent().getStringExtra("calendar_zone");
        if (defaultZone == null) defaultZone = Utils.getTimeZone(this, null);
        ZoneId[] zone = {ZoneId.of(task.tz == null || (task.allDay && "UTC".equals(task.tz))
                ? defaultZone : task.tz)};
        ConstraintLayout editor = form.findViewById(R.id.edit_event_all);
        LinearLayout times = new LinearLayout(this);
        times.setId(View.generateViewId());
        times.setOrientation(LinearLayout.VERTICAL);
        ConstraintLayout.LayoutParams timesParams = new ConstraintLayout.LayoutParams(0, -2);
        timesParams.startToStart = ConstraintLayout.LayoutParams.PARENT_ID;
        timesParams.endToEnd = ConstraintLayout.LayoutParams.PARENT_ID;
        timesParams.topToBottom = R.id.view3;
        timesParams.setMargins(dp(48), dp(8), dp(24), 0);
        editor.addView(times, timesParams);
        View repeatIcon = form.findViewById(R.id.rrule_icon);
        ConstraintLayout.LayoutParams repeatParams =
                (ConstraintLayout.LayoutParams) repeatIcon.getLayoutParams();
        repeatParams.topToBottom = times.getId();
        repeatIcon.setLayoutParams(repeatParams);

        CompoundButton allDay = new com.google.android.material.materialswitch.MaterialSwitch(this);
        allDay.setText(R.string.edit_event_all_day_label);
        allDay.setChecked(task.allDay);
        times.addView(allDay, new LinearLayout.LayoutParams(-1, -2));
        TaskTimeField start = new TaskTimeField(this, times, R.string.tasks_start_time, "start",
                task.start, task.allDay, true, zone);
        TaskTimeField due = new TaskTimeField(this, times, R.string.tasks_due_time, "due",
                task.due, task.allDay, true, zone);
        start.allDay.setVisibility(View.GONE);
        due.allDay.setVisibility(View.GONE);
        CompoundButton alarm = new com.google.android.material.materialswitch.MaterialSwitch(this);
        alarm.setText(R.string.tasks_alarm_time);
        alarm.setChecked(task.alarm);
        times.addView(alarm, new LinearLayout.LayoutParams(-1, -2));
        Button alarmMode = com.android.calendar.ItemEditorUi.outlinedButton(this);
        times.addView(alarmMode, new LinearLayout.LayoutParams(-1, -2));
        int[] mode = {task.alarm ? task.alarmMode : TaskStore.Task.ALARM_ABSOLUTE};
        int[] offset = {task.alarmOffset};
        TaskTimeField absolute = new TaskTimeField(this, times, R.string.tasks_alarm_absolute, "alarm",
                task.alarmAbsolute, false, false, zone);
        absolute.enabled.setChecked(true);
        absolute.enabled.setVisibility(View.GONE);
        Button offsetButton = com.android.calendar.ItemEditorUi.outlinedButton(this);
        times.addView(offsetButton, new LinearLayout.LayoutParams(-1, -2));
        Button zoneButton = com.android.calendar.ItemEditorUi.outlinedButton(this);
        times.addView(zoneButton, new LinearLayout.LayoutParams(-1, -2));
        TimeZonePickerUtils zoneLabels = new TimeZonePickerUtils(this);
        int[] modeLabels = {R.string.tasks_alarm_absolute, R.string.tasks_alarm_start,
                R.string.tasks_alarm_due};

        Button repeat = form.findViewById(R.id.rrule);
        String[] repeatOptions = getResources().getStringArray(R.array.tasks_repeat_options);
        int[] repeatIndex = {TaskRecurrence.presetIndex(task.rule)};
        int initialRepeat = repeatIndex[0];
        repeat.setText(repeatIndex[0] < 0 ? task.rule : repeatOptions[repeatIndex[0]]);
        repeat.setOnClickListener(v -> new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.tasks_repeat)
                .setSingleChoiceItems(repeatOptions, repeatIndex[0], (dialog, which) -> {
                    repeatIndex[0] = which;
                    repeat.setText(repeatOptions[which]);
                    dialog.dismiss();
                }).setNegativeButton(android.R.string.cancel, null).show());

        // Preserve the stored priority; it is not part of the simplified editor.
        CheckBox completed = TaskCompletion.create(this);
        completed.setText(R.string.tasks_complete);
        completed.setChecked(task.done);
        if (task.id != 0) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.setMargins(dp(48), dp(8), dp(24), dp(16));
            form.addView(completed, params);
        }

        final boolean mergeTimes = TaskTimePresentation.enabled(this);
        final boolean[] expandedTimes = {false};
        Button expandTimes = com.android.calendar.ItemEditorUi.outlinedButton(this);
        times.addView(expandTimes, 0, new LinearLayout.LayoutParams(-1, -2));
        expandTimes.setVisibility(View.GONE);
        final Runnable[] updateTimes = new Runnable[1];
        expandTimes.setOnClickListener(v -> {
            expandedTimes[0] = !expandedTimes[0];
            updateTimes[0].run();
        });
        Runnable update = () -> {
            allDay.setVisibility(start.enabled.isChecked() || due.enabled.isChecked() ? View.VISIBLE : View.GONE);
            start.refresh();
            due.refresh();
            boolean hasAlarm = alarm.isChecked();
            alarmMode.setVisibility(hasAlarm ? View.VISIBLE : View.GONE);
            alarmMode.setText(modeLabels[mode[0]]);
            absolute.root.setVisibility(hasAlarm && mode[0] == TaskStore.Task.ALARM_ABSOLUTE
                    ? View.VISIBLE : View.GONE);
            absolute.refresh();
            offsetButton.setVisibility(hasAlarm && mode[0] != TaskStore.Task.ALARM_ABSOLUTE
                    ? View.VISIBLE : View.GONE);
            offsetButton.setText(offset[0] == 0 ? getString(R.string.tasks_alarm_on_time)
                    : getString(R.string.tasks_alarm_before_minutes, offset[0]));
            boolean any = start.enabled.isChecked() || due.enabled.isChecked() || hasAlarm;
            zoneButton.setVisibility(any ? View.VISIBLE : View.GONE);
            zoneButton.setText(zoneLabels.getGmtDisplayName(this, zone[0].getId(),
                    System.currentTimeMillis(), true));
            repeat.setEnabled(any);
            countdown.setVisibility(due.enabled.isChecked() ? View.VISIBLE : View.GONE);
            // Hide duplicate controls only; every field retains its own draft and value.
            TaskStore.Task preview = new TaskStore.Task();
            preview.start = start.value();
            preview.due = due.value();
            preview.allDay = allDay.isChecked();
            preview.tz = zone[0].getId();
            preview.alarm = hasAlarm;
            preview.alarmMode = mode[0];
            preview.alarmOffset = offset[0];
            preview.alarmAbsolute = hasAlarm && mode[0] == TaskStore.Task.ALARM_ABSOLUTE ? absolute.value() : null;
            TaskTimePresentation presentation = TaskTimePresentation.of(preview, mergeTimes);
            boolean collapsed = mergeTimes && !expandedTimes[0];
            start.root.setVisibility(collapsed && presentation.hideStart ? View.GONE : View.VISIBLE);
            due.root.setVisibility(collapsed && presentation.hideDue ? View.GONE : View.VISIBLE);
            expandTimes.setVisibility(mergeTimes && (presentation.hasDuplicates() || expandedTimes[0])
                    ? View.VISIBLE : View.GONE);
            expandTimes.setText(expandedTimes[0] ? getString(R.string.tasks_collapse_equal_times)
                    : getString(R.string.tasks_expand_equal_times,
                        TaskListUi.dueLabel(this, preview, zone[0], System.currentTimeMillis())));
        };
        updateTimes[0] = update;
        allDay.setOnCheckedChangeListener((v, checked) -> {
            start.allDay.setChecked(checked);
            due.allDay.setChecked(checked);
            update.run();
        });
        start.changed = update;
        due.changed = update;
        absolute.changed = update;
        alarm.setOnCheckedChangeListener((v, checked) -> update.run());
        alarmMode.setOnClickListener(v -> {
            ArrayList<String> labels = new ArrayList<>();
            ArrayList<Integer> modes = new ArrayList<>();
            for (int i = 0; i < modeLabels.length; i++) {
                if (i == TaskStore.Task.ALARM_START && !start.enabled.isChecked()) continue;
                if (i == TaskStore.Task.ALARM_DUE && !due.enabled.isChecked()) continue;
                modes.add(i);
                labels.add(getString(modeLabels[i]));
            }
            new MaterialAlertDialogBuilder(this).setTitle(R.string.tasks_alarm_time)
                    .setSingleChoiceItems(labels.toArray(new String[0]), modes.indexOf(mode[0]), (d, which) -> {
                        mode[0] = modes.get(which);
                        update.run();
                        d.dismiss();
                    }).setNegativeButton(android.R.string.cancel, null).show();
        });
        offsetButton.setOnClickListener(v -> {
            int[] choices = {0,5,15,30,60,1440,10080};
            String[] labels = {getString(R.string.tasks_alarm_on_time),
                    getString(R.string.tasks_alarm_before_minutes,5),
                    getString(R.string.tasks_alarm_before_minutes,15),
                    getString(R.string.tasks_alarm_before_minutes,30),
                    getString(R.string.tasks_alarm_before_hour),
                    getString(R.string.tasks_alarm_before_day),
                    getString(R.string.tasks_alarm_before_week),
                    getString(R.string.tasks_alarm_custom)};
            int selected = choices.length;
            for (int i=0;i<choices.length;i++) if (choices[i]==offset[0]) selected=i;
            new MaterialAlertDialogBuilder(this).setTitle(R.string.tasks_alarm_time)
                    .setSingleChoiceItems(labels, selected, (d, which) -> {
                        d.dismiss();
                        if (which < choices.length) {
                            offset[0] = choices[which]; update.run(); return;
                        }
                        EditText input = new EditText(this);
                        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
                        input.setText(Integer.toString(offset[0]));
                        input.setHint(R.string.tasks_alarm_custom);
                        AlertDialog custom = new MaterialAlertDialogBuilder(this)
                                .setTitle(R.string.tasks_alarm_custom).setView(input)
                                .setNegativeButton(android.R.string.cancel,null)
                                .setPositiveButton(android.R.string.ok,null).create();
                        custom.setOnShowListener(ignored -> custom.getButton(AlertDialog.BUTTON_POSITIVE)
                                .setOnClickListener(button -> {
                                    try {
                                        int minutes = Integer.parseInt(input.getText().toString());
                                        if (minutes < 0) throw new NumberFormatException();
                                        offset[0]=minutes; update.run(); custom.dismiss();
                                    } catch (NumberFormatException error) {
                                        input.setError(getString(R.string.tasks_required));
                                    }
                                }));
                        custom.show();
                    }).setNegativeButton(android.R.string.cancel,null).show();
        });

        captureDraft = () -> {
            Bundle draft = new Bundle();
            draft.putString("title", title.getText().toString());
            draft.putString("notes", notes.getText().toString());
            draft.putString("url", url.getText().toString());
            draft.putInt("item_color", itemColor[0]);
            draft.putBoolean("countdown", countdown.isChecked());
            draft.putBoolean("complete", completed.isChecked());
            int pos = list.getSelectedItemPosition();
            draft.putLong("list_id", pos < 0 ? task.listId : available.get(pos).id);
            start.capture(draft);
            due.capture(draft);
            absolute.capture(draft);
            draft.putString("zone", zone[0].getId());
            draft.putBoolean("alarm", alarm.isChecked());
            draft.putInt("alarm_mode", mode[0]);
            draft.putInt("alarm_offset", offset[0]);
            draft.putInt("repeat", repeatIndex[0]);
            return draft;
        };
        if (initialDraft == null) initialDraft = captureDraft.get();

        // Restore only the draft, not the original baseline used for detecting schedule edits.
        if (restoredDraft != null) {
            Bundle draft = restoredDraft;
            restoredDraft = null;
            title.setText(draft.getString("title", task.title));
            notes.setText(draft.getString("notes", task.notes));
            url.setText(draft.getString("url", task.url));
            itemColor[0] = draft.getInt("item_color", task.color);
            countdown.setChecked(draft.getBoolean("countdown", task.countdown));
            completed.setChecked(draft.getBoolean("complete", task.done));
            long selectedList = draft.getLong("list_id", task.listId);
            for (int i = 0; i < available.size(); i++)
                if (available.get(i).id == selectedList) list.setSelection(i);
            start.restore(draft);
            due.restore(draft);
            allDay.setChecked(start.allDay.isChecked());
            due.allDay.setChecked(allDay.isChecked());
            absolute.restore(draft);
            zone[0] = ZoneId.of(draft.getString("zone", zone[0].getId()));
            alarm.setChecked(draft.getBoolean("alarm", task.alarm));
            mode[0] = draft.getInt("alarm_mode", mode[0]);
            offset[0] = draft.getInt("alarm_offset", offset[0]);
            repeatIndex[0] = draft.getInt("repeat", repeatIndex[0]);
            repeat.setText(repeatIndex[0] < 0 ? task.rule : repeatOptions[repeatIndex[0]]);
        }
        update.run();
        updateColor.run();

        TimeZonePickerDialog.OnTimeZoneSetListener zoneListener = tzi -> {
            zone[0] = ZoneId.of(tzi.mTzId);
            update.run();
        };
        zoneButton.setOnClickListener(v -> com.android.calendar.ItemDateTimePickers.showZone(
                getSupportFragmentManager(), ZONE_PICKER, System.currentTimeMillis(),
                zone[0].getId(), zoneListener));
        com.android.calendar.ItemDateTimePickers.restoreZone(getSupportFragmentManager(), ZONE_PICKER, zoneListener);

        if (task.id != 0) deleteEditor = () -> new MaterialAlertDialogBuilder(this)
                .setMessage(R.string.tasks_delete_confirm)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.tasks_delete, (dialog, which) -> {
                    store.delete(task.id);
                    captureDraft = null;
                    finish();
                }).show();

        saveEditor = () -> {
            if (task.id != 0 && initialDraft != null && sameDraft(initialDraft, captureDraft.get())) {
                captureDraft = null;
                finish();
                return;
            }
            String text = title.getText().toString().trim();
            if (text.isEmpty()) { title.setError(getString(R.string.tasks_required)); title.requestFocus(); return; }
            int pos = list.getSelectedItemPosition();
            if (pos < 0 || pos >= available.size()) return;
            task.title = text;
            task.notes = notes.getText().toString();
            task.url = url.getText().toString().trim();
            task.color = itemColor[0];
            Long newStart = start.value(), newDue = due.value();
            if (newStart != null && newDue != null) {
                long from = start.comparisonValue(false), until = due.comparisonValue(true);
                // Preserve equal endpoints imported from clients such as iOS. New online
                // ranges still follow RFC 5545 and must have DUE later than DTSTART.
                boolean originallyEqual = task.start != null && java.util.Objects.equals(task.start, task.due);
                if (from > until || !TaskTimePresentation.validRange(newStart, newDue,
                        available.get(pos).isLocal(), originallyEqual)) {
                    android.widget.Toast.makeText(this, R.string.tasks_invalid_range,
                            android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
            }
            if (alarm.isChecked() && ((mode[0] == TaskStore.Task.ALARM_START && newStart == null)
                    || (mode[0] == TaskStore.Task.ALARM_DUE && newDue == null))) {
                android.widget.Toast.makeText(this, R.string.tasks_alarm_missing_date,
                        android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            TaskRecurrence.EditState recurrence = new TaskRecurrence.EditState(task);
            task.start = newStart;
            task.due = newDue;
            task.allDay = (newStart != null || newDue != null) && allDay.isChecked();
            if (task.id == 0 || initialDraft == null || !java.util.Objects.equals(initialDraft.getString("zone"), zone[0].getId()))
                task.tz = zone[0].getId();
            task.alarm = alarm.isChecked();
            task.alarmMode = mode[0];
            task.alarmOffset = offset[0];
            task.alarmAbsolute = task.alarm && mode[0] == TaskStore.Task.ALARM_ABSOLUTE
                    ? absolute.value() : null;
            task.countdown = newDue != null && countdown.isChecked();
            task.listId = available.get(pos).id;
            recurrence.apply(task, initialRepeat, repeatIndex[0], zone[0]);
            long saved = store.save(task, completed.isChecked());
            if (saved < 0) {
                new MaterialAlertDialogBuilder(this)
                        .setMessage(R.string.tasks_edit_conflict)
                        .setPositiveButton(android.R.string.ok, null).show();
                return;
            }
            if (saved == 0) return;
            finishAfterPermission = saved > 0 && task.alarm && !task.done;
            captureDraft = null;
            saveEditor = null;
            deleteEditor = null;
            if (finishAfterPermission) checkAlarmPermissions(); else finish();
        };
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { discardOrFinish(); }
        });
        if (!task.writable) {
            disableEditor(form);
            expandTimes.setEnabled(true);
            saveEditor = null;
            deleteEditor = null;
            captureDraft = null;
        }
        invalidateOptionsMenu();
    }

    private static void disableEditor(View view) {
        view.setEnabled(false);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i=0; i<group.getChildCount(); i++) disableEditor(group.getChildAt(i));
        }
    }

    /** Same color palette as calendar settings, with an explicit inherit action. */
    public static final class TaskColorPicker extends ColorPickerDialog {
        public TaskColorPicker() {}
        @Override public android.app.Dialog onCreateDialog(Bundle state) {
            androidx.appcompat.app.AlertDialog dialog =
                    (androidx.appcompat.app.AlertDialog) super.onCreateDialog(state);
            dialog.setButton(android.content.DialogInterface.BUTTON_NEUTRAL,
                    getString(R.string.tasks_default_list_color), (d, which) -> onColorSelected(0));
            return dialog;
        }
    }

    private void checkAlarmPermissions(){
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},42);return;}
        if(!((AlarmManager)getSystemService(ALARM_SERVICE)).canScheduleExactAlarms()){
            AlertDialog permissionDialog=new MaterialAlertDialogBuilder(this).setMessage(R.string.tasks_exact_alarm_message)
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.tasks_settings,(d,w)->{
                    try{
                        waitingForPermissionSettings=true;
                        startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())));
                    }catch(android.content.ActivityNotFoundException ignored){waitingForPermissionSettings=false;}
                }).create();
            permissionDialog.setOnDismissListener(d->{if(!waitingForPermissionSettings)finishEditorAfterPermission();});
            permissionDialog.show();
        }else finishEditorAfterPermission();
    }
    private void finishEditorAfterPermission(){
        finishAfterPermission=false;
        finish();
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);
        TaskAlarmReceiver.schedule(this);
        if(code==42){if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)checkAlarmPermissions();else finishEditorAfterPermission();}
    }
}
