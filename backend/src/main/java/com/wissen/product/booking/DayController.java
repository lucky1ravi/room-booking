package com.wissen.product.booking;

import static com.wissen.product.config.TimeConfig.OFFICE;

import com.wissen.product.auth.SignedInUser;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** The rooms for a day. All days and times are the office's, in India. */
@RestController
class DayController {

    private static final int DAYS_AHEAD = 14;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    /** A booking that counts, as everyone signed in sees it. */
    record Booking(long id, String start, String end, String title, String bookedBy, boolean mine) {
    }

    record Room(long id, String name, int size, List<Booking> bookings) {
    }

    record Day(LocalDate day, LocalDate today, LocalDate lastDay, String now, List<Room> rooms) {
    }

    private final JdbcClient database;
    private final Clock clock;

    DayController(JdbcClient database, Clock clock) {
        this.database = database;
        this.clock = clock;
    }

    /** The screens don't use the device's date, so they ask for "today" by that word. */
    @GetMapping("/api/days/today")
    Day today(@AuthenticationPrincipal SignedInUser person) {
        return show(LocalDate.now(clock.withZone(OFFICE)), person);
    }

    @GetMapping("/api/days/{day}")
    Day show(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate day,
            @AuthenticationPrincipal SignedInUser person) {
        LocalDate today = LocalDate.now(clock.withZone(OFFICE));
        Map<Long, List<Booking>> bookings = bookingsOn(day, person.id());
        List<Room> rooms = database.sql("SELECT id, name, size FROM room WHERE removed_at IS NULL ORDER BY id")
                .query((row, number) -> new Room(row.getLong("id"), row.getString("name"), row.getInt("size"),
                        bookings.getOrDefault(row.getLong("id"), List.of())))
                .list();
        return new Day(day, today, today.plusDays(DAYS_AHEAD),
                LocalTime.now(clock.withZone(OFFICE)).format(TIME), rooms);
    }

    /** The day's bookings of each room, by the room's number, earliest first. */
    private Map<Long, List<Booking>> bookingsOn(LocalDate day, long reader) {
        return database.sql("""
                        SELECT b.id, b.room_id, b.user_id, b.title, b.starts_at, b.ends_at, p.name
                        FROM booking b JOIN app_user p ON p.id = b.user_id
                        WHERE b.cancelled_at IS NULL AND b.starts_at >= :from AND b.starts_at < :to
                        ORDER BY b.starts_at
                        """)
                .param("from", day.atStartOfDay(OFFICE).toOffsetDateTime())
                .param("to", day.plusDays(1).atStartOfDay(OFFICE).toOffsetDateTime())
                .query((row, number) -> Map.entry(row.getLong("room_id"), new Booking(row.getLong("id"),
                        time(row.getObject("starts_at", OffsetDateTime.class)),
                        time(row.getObject("ends_at", OffsetDateTime.class)),
                        row.getString("title"), row.getString("name"), row.getLong("user_id") == reader)))
                .list()
                .stream()
                .collect(Collectors.groupingBy(Map.Entry::getKey,
                        Collectors.mapping(Map.Entry::getValue, Collectors.toList())));
    }

    /** A moment as the office's clock shows it. */
    static String time(OffsetDateTime moment) {
        return moment.atZoneSameInstant(OFFICE).format(TIME);
    }
}
