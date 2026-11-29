package com.android.calendar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.provider.CalendarContract.Events;
import android.text.SpannableStringBuilder;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Formats and draws timed/all-day event text; the view owns its layout cache and geometry. */
final class DayEventText {
    private static final int MAX_EVENT_TEXT_LEN = 500;
    private DayEventText() {}

    /**
     * Return the layout for a numbered event. Create it if not already existing
     */
    static StaticLayout layout(Context context, long now, int alpha,
            StaticLayout[] layouts, int i, Event event, Paint paint, Rect r) {
        if (i < 0 || i >= layouts.length) {
            return null;
        }

        StaticLayout layout = layouts[i];
        // Check if we have already initialized the StaticLayout and that
        // the width hasn't changed (due to vertical resizing which causes
        // re-layout of events at min height)
        ItemState marker = ItemState.forEvent(context, event, now);
        if (layout == null || r.width() != layout.getWidth()
                || !ItemStateIcons.hasState(layout.getText(), marker)) {
            TextPaint textPaint = new TextPaint(paint);
            textPaint.setTypeface(android.graphics.Typeface.DEFAULT);
            CharSequence title = ItemAppearance.itemText(event.title == null ? "" :
                    sanitize(event.title.toString(), MAX_EVENT_TEXT_LEN));
            SpannableStringBuilder bob = new SpannableStringBuilder(TextUtils.ellipsize(
                    ItemStateIcons.prefix(context, marker, title), textPaint,
                    Math.max(0, r.width()), TextUtils.TruncateAt.END));
            if (event.location != null && event.location.length() > 0) {
                bob.append('\n');
                bob.append(ItemAppearance.fitLine(sanitize(event.location.toString(),
                        MAX_EVENT_TEXT_LEN), textPaint, r.width()));
            }

            paint.setColor(ItemAppearance.foreground(context, event.color));

            if (event.status == Events.STATUS_CANCELED) {
                // Strike event title if its status is `canceled`
                paint.setStrikeThruText(true);
            } else {
                paint.setStrikeThruText(false);
            }

            // Leave a one pixel boundary on the left and right of the rectangle for the event
            textPaint.setColor(paint.getColor());
            textPaint.setStrikeThruText(paint.isStrikeThruText());
            layout = StaticLayout.Builder.obtain(bob, 0, bob.length(), textPaint, Math.max(1, r.width()))
                    .setAlignment(ItemAppearance.ITEM_ALIGNMENT)
                    .setIncludePad(false).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).build();

            layouts[i] = layout;
        }
        layout.getPaint().setColor(ItemAppearance.foreground(context, event.color));
        layout.getPaint().setAlpha(alpha);
        return layout;
    }

    private static final Pattern TEXT_FILTER = Pattern.compile("[\t\n],");

    // Sanitize a string before passing it to drawText or else we get little
    // squares. For newlines and tabs before a comma, delete the character.
    // Otherwise, just replace them with a space.
    static String sanitize(String string, int maxEventTextLen) {
        Matcher m = TEXT_FILTER.matcher(string);
        string = m.replaceAll(",");

        int len = string.length();
        if (maxEventTextLen <= 0) {
            string = "";
        } else if (len > maxEventTextLen) {
            string = string.substring(0, maxEventTextLen);
        }

        return string.replace('\n', ' ');
    }

    static void draw(StaticLayout eventLayout, Rect rect, Canvas canvas, int top,
            int bottom, boolean center, int minWidth, TodayIndicator todayIndicator) {
        int width = rect.right - rect.left;
        int height = rect.bottom - rect.top;

        // If the rectangle is too small for text, then return
        if (eventLayout == null || width < minWidth) {
            return;
        }

        int totalLineHeight = 0;
        int lineCount = eventLayout.getLineCount();
        for (int i = 0; i < lineCount; i++) {
            int lineBottom = eventLayout.getLineBottom(i);
            if (lineBottom <= height + 2 || (i == 0 && lineBottom <= height + 4)) {
                totalLineHeight = lineBottom;
            } else {
                break;
            }
        }

        // + 2 is small workaround when the font is slightly bigger then the rect. This will
        // still allow the text to be shown without overflowing into the other all day rects.
        if (totalLineHeight == 0 || rect.top > bottom || rect.top + totalLineHeight + 2 < top) {
            return;
        }

        // Use a StaticLayout to format the string.
        canvas.save();
        int padding = center? (rect.bottom - rect.top - totalLineHeight) / 2 : 0;
        if (!center) todayIndicator.protectLayout(eventLayout, rect.left, rect.top + padding,
                width, totalLineHeight);
        canvas.translate(rect.left, rect.top + padding);
        rect.left = 0;
        rect.right = width;
        rect.top = 0;
        rect.bottom = totalLineHeight;

        // There's a bug somewhere. If this rect is outside of a previous
        // cliprect, this becomes a no-op. What happens is that the text draw
        // past the event rect. The current fix is to not draw the staticLayout
        // at all if it is completely out of bound.
        canvas.clipRect(rect);
        eventLayout.draw(canvas);
        canvas.restore();
    }
}
