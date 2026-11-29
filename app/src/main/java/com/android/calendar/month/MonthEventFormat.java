/*
 * Copyright (C) 2010 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.calendar.month;

/** Tracks a month-grid item's visible spans, row index and text lines independently of drawing. */
final class MonthEventFormat {
    private int mLines;
    private int[] mDaySpan;
    private int mYIndex;
    private boolean mPartiallyHidden;
    private final int Y_INDEX_NOT_SET = -1;

    MonthEventFormat(int day, int weekDays) {
        mDaySpan = new int[weekDays];
        if (day < weekDays && day >= 0) {
            mDaySpan[day] = 1;
        }
        mLines = 1;
        mYIndex = Y_INDEX_NOT_SET;
        mPartiallyHidden = false;
    }

    /**
     * Returns information about how many event lines are above this event
     * If y-order is not yet determined returns -1
     * @return
     */
    public int getYIndex() { return mYIndex;}
    public void setYIndex(int index) { mYIndex = index;}
    public boolean isVisible() { return mLines > 0; }
    public void hide(int day) {
        if (mDaySpan.length <= day) {
            return;
        }
        if (getTotalSpan() > 1) {
            mPartiallyHidden = true;
            int splitIndex = day;
            while (splitIndex >= 0) {
                if (mDaySpan[splitIndex] > 0) {
                    break;
                }
                splitIndex--;
            }
            int span = mDaySpan[splitIndex];
            mDaySpan[splitIndex] = day - splitIndex;
            mDaySpan[day] = 0;
            if (mDaySpan.length > day + 1) {
                mDaySpan[day + 1] = span - 1 - mDaySpan[splitIndex];
            }
        } else {
            mLines = 0;
            mPartiallyHidden = false;
        }
    }

    public boolean isPartiallyHidden() {
        return mPartiallyHidden;
    }
    public int getEventLines() { return  mLines; }

    /**
     * If event is visible, sets new value of event lines
     * @param lines
     */
    public void setEventLines(int lines) {
        if (mLines != 0) {
            mLines = lines;
        }
    }
    public void capEventLinesAt(int cap) { mLines = Math.min(mLines, cap); }
    public void extendDaySpan(int day) {
        for (int index = Math.min(day, mDaySpan.length - 1); index >= 0; index--) {
            if (mDaySpan[index] > 0) {
                mDaySpan[index]++;
                break;
            }
        }
    }
    public int getDaySpan(int day) { return day < mDaySpan.length ? mDaySpan[day] : 0; }
    public int getTotalSpan() {
        int span = 0;
        for (int i : mDaySpan) {
            span += i;
        }
        return span;
    }
}
