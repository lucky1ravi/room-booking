package com.wissen.product.booking;

import static com.wissen.product.config.TimeConfig.OFFICE;

import com.wissen.product.auth.SignedInUser;
import com.wissen.product.web.AppException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** The rooms for a day. All days and times are the office's, in India. */
@RestController
class DayController {

    static final int DAYS_AHEAD = 14;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DAY_NAME = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK);

    /** A booking that counts, as everyone signed in sees it. */
    record Booking(long id, String start, String end, String title, String bookedBy, boolean mine,
            boolean started) {
    }

    record Room(long id, String name, int size, boolean screen, List<Booking> bookings) {
    }

    /** "firstStart" is the first start today that hasn't passed; "20:00" when there is none. */
    record Day(LocalDate day, LocalDate today, LocalDate lastDay, String now, String firstStart, int toCome,
            List<Room> rooms) {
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
        LocalDateTime now = now();
        return day(now.toLocalDate(), now, person);
    }

    @GetMapping("/api/days/{day}")
    Day show(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate day,
            @AuthenticationPrincipal SignedInUser person) {
        LocalDateTime now = now();
        checkDay(day, now.toLocalDate());
        return day(day, now, person);
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), OFFICE);
    }

    /** Refuses a day that can't be booked: one before today, or too far ahead. */
    static void checkDay(LocalDate day, LocalDate today) {
        LocalDate lastDay = today.plusDays(DAYS_AHEAD);
        if (day.isBefore(today) || day.isAfter(lastDay)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "You can book today and the next " + DAYS_AHEAD
                    + " days, up to " + DAY_NAME.format(lastDay) + ".");
        }
    }

    private Day day(LocalDate day, LocalDateTime now, SignedInUser person) {
        LocalDate today = now.toLocalDate();
        Map<Long, List<Booking>> bookings = bookingsOn(day, person.id(), now);
        List<Room> rooms = database.sql("""
                        SELECT id, name, size, has_screen FROM room WHERE removed_at IS NULL ORDER BY id
                        """)
                .query((row, number) -> new Room(row.getLong("id"), row.getString("name"), row.getInt("size"),
                        row.getBoolean("has_screen"), bookings.getOrDefault(row.getLong("id"), List.of())))
                .list();
        return new Day(day, today, today.plusDays(DAYS_AHEAD), now.format(TIME),
                BookingController.firstOpenStart(now.toLocalTime()).format(TIME),
                BookingController.toCome(database, person.id(), now.atZone(OFFICE).toInstant()), rooms);
    }

    /** The day's bookings of each room, by the room's number, earliest first. */
    private Map<Long, List<Booking>> bookingsOn(LocalDate day, long reader, LocalDateTime now) {
        OffsetDateTime moment = now.atZone(OFFICE).toOffsetDateTime();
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
                        row.getString("title"), row.getString("name"), row.getLong("user_id") == reader,
                        !row.getObject("starts_at", OffsetDateTime.class).isAfter(moment))))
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
