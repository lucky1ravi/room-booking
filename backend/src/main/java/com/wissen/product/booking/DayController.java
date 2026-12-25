package com.wissen.product.booking;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** The rooms for a day. All days and times are the office's, in India. */
@RestController
class DayController {

    private static final ZoneId OFFICE = ZoneId.of("Asia/Kolkata");
    private static final int DAYS_AHEAD = 14;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    record Room(long id, String name, int size) {
    }

    record Day(LocalDate day, LocalDate today, LocalDate lastDay, String now, List<Room> rooms) {
    }

    private final JdbcClient database;
    private final Clock clock;

    @Autowired
    DayController(JdbcClient database) {
        this(database, Clock.systemUTC());
    }

    DayController(JdbcClient database, Clock clock) {
        this.database = database;
        this.clock = clock;
    }

    /** The screens don't use the device's date, so they ask for "today" by that word. */
    @GetMapping("/api/days/today")
    Day today() {
        return show(LocalDate.now(clock.withZone(OFFICE)));
    }

    @GetMapping("/api/days/{day}")
    Day show(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate day) {
        LocalDate today = LocalDate.now(clock.withZone(OFFICE));
        List<Room> rooms = database.sql("SELECT id, name, size FROM room WHERE removed_at IS NULL ORDER BY id")
                .query((row, number) -> new Room(row.getLong("id"), row.getString("name"), row.getInt("size")))
                .list();
        return new Day(day, today, today.plusDays(DAYS_AHEAD),
                LocalTime.now(clock.withZone(OFFICE)).format(TIME), rooms);
    }
}
