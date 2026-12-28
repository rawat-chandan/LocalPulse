package com.localpulse.network;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * The timetable's day. It ends at three at night, when no train runs, and not at midnight: the 12:40 am train is the
 * last of the evening before, at minute 1480.
 *
 * @param minute minutes since midnight at the start of the date, so up to 1619
 */
public record ServiceDay(LocalDate date, int minute) {

    private static final LocalTime CHANGE = LocalTime.of(3, 0);

    public static ServiceDay now(Clock clock) {
        return at(clock.instant(), clock.getZone());
    }

    public static ServiceDay at(Instant moment, ZoneId zone) {
        var local = moment.atZone(zone).toLocalDateTime();
        LocalDate date = local.toLocalTime().isBefore(CHANGE) ? local.toLocalDate().minusDays(1) : local.toLocalDate();
        return new ServiceDay(date, (int) ChronoUnit.MINUTES.between(date.atStartOfDay(), local));
    }
}
