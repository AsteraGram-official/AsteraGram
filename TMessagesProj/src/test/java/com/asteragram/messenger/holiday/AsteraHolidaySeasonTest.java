package com.asteragram.messenger.holiday;

import static org.junit.Assert.assertEquals;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.TimeZone;

import org.junit.Test;

public class AsteraHolidaySeasonTest {

    @Test
    public void datesFollowDeviceTimeZone() {
        String[] zones = {"UTC", "Asia/Irkutsk", "Europe/Moscow", "Pacific/Kiritimati", "America/Los_Angeles"};
        int[][] days = {{2026, 12, 26, 0, 0, 0}, {2026, 12, 27, 1, 0, 0}, {2026, 12, 28, 1, 0, 0}, {2026, 12, 29, 1, 0, 1}, {2026, 12, 31, 1, 0, 1}, {2027, 1, 1, 1, 1, 1}, {2027, 1, 2, 1, 0, 1}, {2027, 1, 7, 1, 0, 1}, {2027, 1, 8, 0, 0, 0}};
        for (String zone : zones) {
            for (int[] day : days) {
                for (int hour : new int[]{0, 12, 23}) {
                    Calendar calendar = new GregorianCalendar(TimeZone.getTimeZone(zone));
                    calendar.clear();
                    calendar.set(day[0], day[1] - 1, day[2], hour, 59, 59);
                    assertEquals(day[3] == 1, AsteraHolidaySeason.isActive(calendar));
                    assertEquals(day[4] == 1, AsteraHolidaySeason.isNewYearDay(calendar));
                    assertEquals(day[5] == 1, AsteraHolidaySeason.isVisualsActive(calendar));
                }
            }
        }
    }
}
