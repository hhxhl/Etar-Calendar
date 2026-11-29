package com.android.calendar.event;

import android.content.Context;
import android.text.TextUtils;
import android.widget.LinearLayout;
import androidx.appcompat.app.AlertDialog;
import com.android.calendar.CalendarEventModel;
import com.android.calendar.RDateSupport;
import com.android.calendar.Utils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.function.BiConsumer;
import ws.xsoh.etar.R;

/** Edits explicit recurrence dates and lunar recurrence rules without owning the event editor. */
final class RecurrenceDateDialog {
    private RecurrenceDateDialog() {}

    static void show(Context context, CalendarEventModel model, int modification,
            LocalDate start, boolean lunar, BiConsumer<String, String> apply) {
        if (lunar) {
            showLunarRule(context, model, modification, start, apply);
            return;
        }
        android.widget.EditText input = new android.widget.EditText(context);
        String existing = model.mRdate;
        if (!TextUtils.isEmpty(existing) && modification == Utils.MODIFY_ALL_FOLLOWING) {
            existing = RDateSupport.encode(
                    RDateSupport.dates(existing).tailSet(model.mOriginalStart, true));
        }
        input.setText(TextUtils.isEmpty(existing) ? start.toString() + "\n" : RDateSupport.isoDates(existing));
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.repeat_rdate)
                .setMessage(R.string.repeat_rdate_hint)
                .setView(input).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null).create();
        dialog.setOnShowListener(v -> dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(button -> {
            try {
                String dates = RDateSupport.parseIsoDates(input.getText().toString());
                apply.accept(dates, null);
                dialog.dismiss();
            } catch (RuntimeException ex) {
                input.setError(context.getText(R.string.repeat_invalid_dates));
            }
        }));
        dialog.show();
    }

    private static void showLunarRule(Context context, CalendarEventModel model, int modification,
            LocalDate start, BiConsumer<String, String> apply) {
        String[] current = (model.mLunarRule == null
                ? RDateSupport.ruleFor(start) : model.mLunarRule).split(",");
        LinearLayout form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (24 * context.getResources().getDisplayMetrics().density);
        form.setPadding(pad, 0, pad, 0);
        android.widget.NumberPicker month = new android.widget.NumberPicker(context);
        month.setMinValue(1); month.setMaxValue(12);
        android.widget.NumberPicker day = new android.widget.NumberPicker(context);
        day.setMinValue(1); day.setMaxValue(30);
        month.setValue(Integer.parseInt(current[0]));
        day.setValue(Integer.parseInt(current[1]));
        android.widget.CheckBox leap = new android.widget.CheckBox(context);
        leap.setText(R.string.repeat_lunar_leap);
        leap.setChecked("1".equals(current[2]));
        LinearLayout row = new LinearLayout(context);
        LinearLayout monthColumn = new LinearLayout(context);
        monthColumn.setOrientation(LinearLayout.VERTICAL);
        android.widget.TextView monthLabel = new android.widget.TextView(context);
        monthLabel.setText(R.string.repeat_lunar_month);
        monthColumn.addView(monthLabel); monthColumn.addView(month);
        LinearLayout dayColumn = new LinearLayout(context);
        dayColumn.setOrientation(LinearLayout.VERTICAL);
        android.widget.TextView dayLabel = new android.widget.TextView(context);
        dayLabel.setText(R.string.repeat_lunar_day);
        dayColumn.addView(dayLabel); dayColumn.addView(day);
        row.addView(monthColumn, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(dayColumn, new LinearLayout.LayoutParams(0, -2, 1f));
        form.addView(row); form.addView(leap);
        new MaterialAlertDialogBuilder(context).setTitle(R.string.repeat_lunar_yearly)
                .setMessage(R.string.repeat_lunar_policy).setView(form)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String rule = month.getValue() + "," + day.getValue() + "," + (leap.isChecked() ? "1" : "0");
                    LocalDate from = start;
                    if (!TextUtils.isEmpty(model.mRdate) && modification != Utils.MODIFY_ALL_FOLLOWING) {
                        from = Instant.ofEpochMilli(RDateSupport.dates(model.mRdate).first())
                                .atOffset(ZoneOffset.UTC).toLocalDate();
                    }
                    try {
                        apply.accept(RDateSupport.lunarDates(from, rule), rule);
                    } catch (RuntimeException ex) {
                        android.widget.Toast.makeText(context, R.string.repeat_invalid_dates, android.widget.Toast.LENGTH_LONG).show();
                    }
                }).show();
    }
}
