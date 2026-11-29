package com.android.calendar.tasks;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import androidx.appcompat.app.AppCompatActivity;
import com.android.calendar.ItemEditorUi;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import ws.xsoh.etar.R;

/** Optional date/time row, backed by the same date/time pickers as the event editor. */
final class TaskTimeField {
    private static final String DATE_PICKER = "TaskDatePicker", TIME_PICKER = "TaskTimePicker";
    private final AppCompatActivity activity;
    final LinearLayout root, controls;
    final CompoundButton enabled, allDay;
    final Button dateButton, timeButton;
    final String key;
    final ZoneId[] zone;
    final Long original;
    final LocalDate originalDate;
    final LocalTime originalTime;
    final boolean originalAllDay;
    final ZoneId originalZone;
    LocalDate date;
    LocalTime time;
    Runnable changed = () -> {};

    TaskTimeField(AppCompatActivity activity, LinearLayout parent, int label, String key, Long value, boolean dateOnly,
            boolean allowAllDay, ZoneId[] zone) {
        this.activity=activity;
        this.key=key; this.zone=zone; original=value; originalZone=zone[0]; originalAllDay=dateOnly;
        ZonedDateTime initial = value == null ? ZonedDateTime.now(zone[0]).plusMinutes(5)
                : Instant.ofEpochMilli(value).atZone(dateOnly ? ZoneOffset.UTC : zone[0]);
        originalDate=date=initial.toLocalDate();
        originalTime=time=initial.toLocalTime().withSecond(0).withNano(0);
        root=new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        parent.addView(root,new LinearLayout.LayoutParams(-1,-2));
        enabled=new com.google.android.material.materialswitch.MaterialSwitch(activity);
        enabled.setText(label); enabled.setChecked(value!=null);
        root.addView(enabled,new LinearLayout.LayoutParams(-1,-2));
        controls=new LinearLayout(activity);
        controls.setOrientation(LinearLayout.VERTICAL);
        root.addView(controls,new LinearLayout.LayoutParams(-1,-2));
        allDay=new com.google.android.material.materialswitch.MaterialSwitch(activity);
        allDay.setText(R.string.edit_event_all_day_label);
        allDay.setChecked(allowAllDay && dateOnly);
        controls.addView(allDay,new LinearLayout.LayoutParams(-1,-2));
        allDay.setVisibility(allowAllDay ? View.VISIBLE : View.GONE);
        LinearLayout buttons=new LinearLayout(activity);
        controls.addView(buttons,new LinearLayout.LayoutParams(-1,-2));
        dateButton=ItemEditorUi.outlinedButton(activity); timeButton=ItemEditorUi.outlinedButton(activity);
        buttons.addView(dateButton,new LinearLayout.LayoutParams(0,-2,1));
        buttons.addView(timeButton,new LinearLayout.LayoutParams(-2,-2));
        enabled.setOnCheckedChangeListener((v,checked)->changed.run());
        allDay.setOnCheckedChangeListener((v,checked)->changed.run());
        com.android.calendar.ItemDateTimePickers.bindDate(dateButton,activity.getSupportFragmentManager(),
                DATE_PICKER+key,()->date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),valueUtc->{
                    date=Instant.ofEpochMilli(valueUtc).atZone(ZoneOffset.UTC).toLocalDate(); changed.run();
                });
        com.android.calendar.ItemDateTimePickers.bindTime(timeButton,activity.getSupportFragmentManager(),
                TIME_PICKER+key,()->time,selected->{time=selected; changed.run();});
        refresh();
    }
    void refresh() {
        controls.setVisibility(enabled.isChecked()?View.VISIBLE:View.GONE);
        timeButton.setVisibility(allDay.isChecked()?View.GONE:View.VISIBLE);
        dateButton.setText(com.android.calendar.ItemEditorUi.formatDateTime(activity,
                date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
                android.text.format.DateUtils.FORMAT_SHOW_DATE | android.text.format.DateUtils.FORMAT_SHOW_YEAR
                | android.text.format.DateUtils.FORMAT_SHOW_WEEKDAY,"UTC"));
        String pattern=android.text.format.DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(),
                android.text.format.DateFormat.is24HourFormat(activity)?"Hm":"hm");
        timeButton.setText(time.format(DateTimeFormatter.ofPattern(pattern)));
    }
    Long value() {
        if (!enabled.isChecked()) return null;
        boolean dateOnly=allDay.isChecked();
        if (original != null && originalAllDay==dateOnly && originalDate.equals(date)
                && (dateOnly || (originalTime.equals(time) && originalZone.equals(zone[0])))) return original;
        return dateOnly ? date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                : date.atTime(time).atZone(zone[0]).toInstant().toEpochMilli();
    }
    long comparisonValue(boolean end) {
        if (!allDay.isChecked()) return value();
        return (end ? date.plusDays(1) : date).atStartOfDay(zone[0]).toInstant().toEpochMilli()
                - (end ? 1 : 0);
    }
    void capture(Bundle b) {
        b.putBoolean(key+"_enabled",enabled.isChecked());
        b.putBoolean(key+"_all_day",allDay.isChecked());
        b.putLong(key+"_date",date.toEpochDay());
        b.putLong(key+"_time",time.toSecondOfDay());
    }
    void restore(Bundle b) {
        date=LocalDate.ofEpochDay(b.getLong(key+"_date",date.toEpochDay()));
        time=LocalTime.ofSecondOfDay(b.getLong(key+"_time",time.toSecondOfDay()));
        enabled.setChecked(b.getBoolean(key+"_enabled",enabled.isChecked()));
        allDay.setChecked(b.getBoolean(key+"_all_day",allDay.isChecked()));
    }
}
