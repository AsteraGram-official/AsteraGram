package com.asteragram.messenger.holiday;

import java.util.Calendar;
import java.util.GregorianCalendar;

public final class AsteraHolidaySeason {

    private static final int POSTCARD_START_DATE = 20261227;
    private static final int VISUALS_START_DATE = 20261229;
    private static final int NEW_YEAR_DATE = 20270101;
    private static final int LAST_ACTIVE_DATE = 20270107;

    private AsteraHolidaySeason() {
    }

    public static boolean isActive() {
        return isActive(new GregorianCalendar());
    }

    public static boolean isVisualsActive() {
        return isVisualsActive(new GregorianCalendar());
    }

    public static boolean isNewYearDay() {
        return isNewYearDay(new GregorianCalendar());
    }

    static boolean isActive(Calendar calendar) {
        int date = calendarDate(calendar);
        return date >= POSTCARD_START_DATE && date <= LAST_ACTIVE_DATE;
    }

    static boolean isVisualsActive(Calendar calendar) {
        int date = calendarDate(calendar);
        return date >= VISUALS_START_DATE && date <= LAST_ACTIVE_DATE;
    }

    static boolean isNewYearDay(Calendar calendar) {
        return calendarDate(calendar) == NEW_YEAR_DATE;
    }

    private static int calendarDate(Calendar calendar) {
        return calendar.get(Calendar.YEAR) * 10000
                + (calendar.get(Calendar.MONTH) + 1) * 100
                + calendar.get(Calendar.DAY_OF_MONTH);
    }
}
