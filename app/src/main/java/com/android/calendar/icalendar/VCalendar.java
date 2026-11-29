/*
 * Copyright (C) 2014-2016 The CyanogenMod Project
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

package com.android.calendar.icalendar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.ListIterator;
import java.util.List;
import java.util.ArrayDeque;
import java.util.Locale;

/**
 * Models the Calendar/VCalendar component of the iCalendar format
 */
public class VCalendar {

    // Valid property identifiers of the component
    // TODO: only a partial list of attributes have been implemented, implement the rest
    public static String VERSION = "VERSION";
    public static String PRODID = "PRODID";
    public static String CALSCALE = "CALSCALE";
    public static String METHOD = "METHOD";

    public final static String PRODUCT_IDENTIFIER = "-//Etar//ws.xsoh.etar";

    // Stores the -arity of the attributes that this component can have
    private final static HashMap<String, Integer> sPropertyList = new HashMap<String, Integer>();

    // Initialize approved list of iCal Calendar properties
    static {
        sPropertyList.put(VERSION, 1);
        sPropertyList.put(PRODID, 1);
        sPropertyList.put(CALSCALE, 1);
        sPropertyList.put(METHOD, 1);
    }

    // Stores attributes and their corresponding values belonging to the Calendar object
    public HashMap<String, String> mProperties;
    private final List<List<String>> todos = new ArrayList<>();
    public List<List<String>> getAllTodos() { return todos; }
    public LinkedList<VEvent> mEvents;      // Events that belong to this Calendar object

    /**
     * Constructor
     */
    public VCalendar() {
        mProperties = new HashMap<String, String>();
        mEvents = new LinkedList<VEvent>();
    }

    /**
     * Add specified property
     * @param property
     * @param value
     * @return
     */
    public boolean addProperty(String property, String value) {
        // Since all the required mProperties are unary (only one can exist), take a shortcut here
        // when multiples of a property can exist, enforce that here .. cleverly
        if (sPropertyList.containsKey(property) && value != null) {
            mProperties.put(property, IcalendarUtils.cleanseString(value));
            return true;
        }
        return false;
    }

    /**
     * Add Event to calendar
     * @param event
     */
    public void addEvent(VEvent event) {
        if (event != null) mEvents.add(event);
    }

    /**
     *
     * @return
     */
    public LinkedList<VEvent> getAllEvents() {
        return mEvents;
    }

    /**
     * Returns the iCal representation of the calendar and all of its inherent components
     * @return
     */
    public String getICalFormattedString() {
        StringBuilder output = new StringBuilder();

        // Add Event properties
        // TODO: add the ability to specify the order in which to compose the properties
        output.append("BEGIN:VCALENDAR\n");
        for (String property : mProperties.keySet() ) {
            output.append(property + ":" + mProperties.get(property) + "\n");
        }

        // Enforce line length requirements
        output = IcalendarUtils.enforceICalLineLength(output);
        // Add event
        for (VEvent event : mEvents) {
            output.append(event.getICalFormattedString());
        }

        output.append("END:VCALENDAR\n");

        return output.toString();
    }

    public void populateFromString(ArrayList<String> input) {
        mEvents.clear();
        todos.clear();
        mProperties.clear();
        ListIterator<String> iter = input.listIterator();
        boolean started = false;
        while (iter.hasNext()) {
            String line = iter.next();
            if (line.trim().isEmpty()) continue;
            if (!started) {
                if (!line.equalsIgnoreCase("BEGIN:VCALENDAR"))
                    throw new IllegalArgumentException("Missing calendar");
                started = true;
            } else if (line.equalsIgnoreCase("END:VCALENDAR")) {
                while (iter.hasNext()) {
                    if (!iter.next().trim().isEmpty()) throw new IllegalArgumentException("Trailing calendar data");
                }
                return;
            } else if (line.regionMatches(true, 0, "BEGIN:", 0, 6)) {
                String kind = line.substring(6).toUpperCase(Locale.ROOT);
                ArrayList<String> component = readComponent(line, iter);
                if ("VEVENT".equals(kind)) {
                    VEvent event = new VEvent();
                    event.populateFromEntries(component.listIterator());
                    mEvents.add(event);
                } else if ("VTODO".equals(kind)) {
                    todos.add(component);
                } else if (!"VTIMEZONE".equals(kind)) {
                    throw new IllegalArgumentException("Unsupported calendar component");
                }
            } else if (line.regionMatches(true, 0, "END:", 0, 4)) {
                throw new IllegalArgumentException("Unexpected calendar end");
            } else if (line.regionMatches(true, 0, "METHOD:", 0, 7)) {
                mProperties.put(METHOD, line.substring(7));
            }
        }
        throw new IllegalArgumentException("Incomplete calendar");
    }

    /** Keep component boundaries intact, including nested alarms and time zones. */
    private static ArrayList<String> readComponent(String first, ListIterator<String> iter) {
        ArrayList<String> lines = new ArrayList<>();
        ArrayDeque<String> stack = new ArrayDeque<>();
        stack.push(first.substring(6).toUpperCase(Locale.ROOT));
        lines.add(first);
        while (iter.hasNext()) {
            String line = iter.next();
            lines.add(line);
            if (line.regionMatches(true, 0, "BEGIN:", 0, 6)) {
                String kind = line.substring(6).toUpperCase(Locale.ROOT);
                if ("VCALENDAR".equals(kind) || "VEVENT".equals(kind) || "VTODO".equals(kind))
                    throw new IllegalArgumentException("Nested calendar item");
                stack.push(kind);
            } else if (line.regionMatches(true, 0, "END:", 0, 4)) {
                if (!stack.pop().equalsIgnoreCase(line.substring(4)))
                    throw new IllegalArgumentException("Mismatched component");
                if (stack.isEmpty()) return lines;
            }
        }
        throw new IllegalArgumentException("Incomplete component");
    }

    public String getProperty(String key) {
        return mProperties.get(key);
    }

    /**
     * TODO: Aggressive validation of VCalendar and all of its components to ensure they conform
     * to the ical specification
     * @return
     */
    private boolean validate() {
        return false;
    }
}
