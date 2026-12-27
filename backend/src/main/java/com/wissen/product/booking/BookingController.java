package com.wissen.product.booking;

import static com.wissen.product.booking.DayController.time;
import static com.wissen.product.config.TimeConfig.OFFICE;

import com.wissen.product.account.Role;
import com.wissen.product.auth.SignedInUser;
import com.wissen.product.web.AppException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Booking a room. The office rules for a booking are checked here, on the server. */
@RestController
class BookingController {

    private static final LocalTime OPENS = LocalTime.of(8, 0);
    private static final LocalTime CLOSES = LocalTime.of(20, 0);
    private static final int STEP_MINUTES = 30;
    private static final int LONGEST_TITLE = 100;
    private static final Duration LONGEST_FOR_STAFF = Duration.ofHours(2);
    // The database takes up to 3 hours from anyone: only this class holds staff to 2.
    private static final Duration LONGEST_FOR_MANAGER = Duration.ofHours(3);
    private static final int MOST_TO_COME = 3;

    record NewBooking(Long room, LocalDate day, LocalTime start, LocalTime end, String title) {
    }

    record Booked(long id) {
    }

    private record Room(String name, boolean inUse) {
    }

    private final JdbcClient database;
    private final Clock clock;

    BookingController(JdbcClient database, Clock clock) {
        this.database = database;
        this.clock = clock;
    }

    /**
     * Bookings of a room are made one by one: the person is locked, then the room, always in this
     * order, and what is there is read after the locks.
     */
    @Transactional
    @PostMapping("/api/bookings")
    Booked book(@RequestBody NewBooking wanted, @AuthenticationPrincipal SignedInUser person) {
        if (wanted.room() == null || wanted.day() == null || wanted.start() == null || wanted.end() == null) {
            throw refused("Pick a room, a day, a start and an end.");
        }
        String title = title(wanted.title());
        checkTimes(wanted.start(), wanted.end(), person.role());
        OffsetDateTime start = moment(wanted.day(), wanted.start());
        OffsetDateTime end = moment(wanted.day(), wanted.end());
        lockPerson(person.id());
        Optional<Room> room = lockRoom(wanted.room());
        // Book pressed twice, or tried again: the answer is the booking that is there.
        Optional<Long> same = sameBooking(wanted.room(), person.id(), title, start, end);
        if (same.isPresent()) {
            return new Booked(same.get());
        }
        // Read after the locks: the wait for them may have taken this call past the start.
        Instant now = clock.instant();
        checkStillToCome(wanted.day(), wanted.start(), LocalDateTime.ofInstant(now, OFFICE));
        if (room.isEmpty()) {
            throw new AppException(HttpStatus.CONFLICT, "That room was removed by the office manager.");
        }
        if (!room.get().inUse()) {
            throw new AppException(HttpStatus.CONFLICT, room.get().name() + " was removed by the office manager.");
        }
        checkFree(wanted.room(), room.get().name(), start, end);
        // Counted under the lock on the person, so two bookings at once can't both be the third.
        if (toCome(database, person.id(), now) >= MOST_TO_COME) {
            throw new AppException(HttpStatus.CONFLICT, "You already have " + MOST_TO_COME
                    + " bookings to come. The limit is " + MOST_TO_COME + ".");
        }
        try {
            return new Booked(database.sql("""
                            INSERT INTO booking (room_id, user_id, title, starts_at, ends_at)
                            VALUES (:room, :person, :title, :start, :end)
                            RETURNING id
                            """)
                    .param("room", wanted.room())
                    .param("person", person.id())
                    .param("title", title)
                    .param("start", start)
                    .param("end", end)
                    .query(Long.class)
                    .single());
        } catch (DataIntegrityViolationException refusal) {
            // The database's own guard, for a booking that was saved without the lock on the room.
            String why = refusal.getMostSpecificCause().getMessage();
            if (why != null && why.contains("booking_no_overlap")) {
                throw new AppException(HttpStatus.CONFLICT, "That time is taken.");
            }
            throw refusal;
        }
    }

    /** How many bookings of a person count towards the limit: not cancelled, and not ended. */
    static int toCome(JdbcClient database, long person, Instant now) {
        return database.sql("""
                        SELECT count(*) FROM booking
                        WHERE user_id = :person AND cancelled_at IS NULL AND ends_at > :now
                        """)
                .param("person", person)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .query(Integer.class)
                .single();
    }

    /** A switch-off takes the same lock, so what is read here holds until the booking is saved. */
    private void lockPerson(long person) {
        boolean active = database.sql("""
                        SELECT switched_off_at IS NULL FROM app_user WHERE id = :id FOR NO KEY UPDATE
                        """)
                .param("id", person)
                .query(Boolean.class)
                .single();
        if (!active) {
            throw new AppException(HttpStatus.UNAUTHORIZED, "This account is switched off. Nothing was booked.");
        }
    }

    private Optional<Room> lockRoom(long room) {
        return database.sql("SELECT name, removed_at IS NULL AS in_use FROM room WHERE id = :id FOR NO KEY UPDATE")
                .param("id", room)
                .query((row, number) -> new Room(row.getString("name"), row.getBoolean("in_use")))
                .optional();
    }

    private Optional<Long> sameBooking(long room, long person, String title, OffsetDateTime start,
            OffsetDateTime end) {
        return database.sql("""
                        SELECT id FROM booking
                        WHERE room_id = :room AND user_id = :person AND title = :title
                          AND starts_at = :start AND ends_at = :end AND cancelled_at IS NULL
                        """)
                .param("room", room)
                .param("person", person)
                .param("title", title)
                .param("start", start)
                .param("end", end)
                .query(Long.class)
                .optional();
    }

    /** Refuses a time that overlaps a booking. One may start when another ends. */
    private void checkFree(long room, String name, OffsetDateTime start, OffsetDateTime end) {
        database.sql("""
                        SELECT starts_at, ends_at FROM booking
                        WHERE room_id = :room AND cancelled_at IS NULL AND starts_at < :end AND ends_at > :start
                        ORDER BY starts_at
                        LIMIT 1
                        """)
                .param("room", room)
                .param("start", start)
                .param("end", end)
                .query((row, number) -> "That time is taken: " + name + " is booked "
                        + time(row.getObject("starts_at", OffsetDateTime.class)) + "–"
                        + time(row.getObject("ends_at", OffsetDateTime.class)) + ".")
                .optional()
                .ifPresent(taken -> {
                    throw new AppException(HttpStatus.CONFLICT, taken);
                });
    }

    private static String title(String given) {
        String title = given == null ? "" : given.strip();
        // The database can't take a zero byte.
        if (title.isEmpty() || title.indexOf('\0') >= 0) {
            throw refused("Give the booking a title.");
        }
        int length = title.codePointCount(0, title.length());
        if (length > LONGEST_TITLE) {
            throw refused("The title can have at most " + LONGEST_TITLE + " characters; this one has "
                    + length + ".");
        }
        return title;
    }

    private static void checkTimes(LocalTime start, LocalTime end, Role role) {
        if (!onAStep(start) || !onAStep(end)) {
            throw refused("Times go in steps of 30 minutes.");
        }
        if (start.isBefore(OPENS) || end.isAfter(CLOSES)) {
            throw refused("Rooms can be booked between 08:00 and 20:00.");
        }
        if (!end.isAfter(start)) {
            throw refused("The end must be after the start.");
        }
        Duration longest = role == Role.MANAGER ? LONGEST_FOR_MANAGER : LONGEST_FOR_STAFF;
        if (Duration.between(start, end).compareTo(longest) > 0) {
            throw refused("The limit is " + longest.toHours() + " hours for one booking.");
        }
    }

    /** Refuses a day that can't be booked, and a time today that has started. */
    private static void checkStillToCome(LocalDate day, LocalTime start, LocalDateTime now) {
        DayController.checkDay(day, now.toLocalDate());
        if (day.equals(now.toLocalDate()) && !start.isAfter(now.toLocalTime())) {
            LocalTime next = firstOpenStart(now.toLocalTime());
            throw refused(start + " today has already started. "
                    + (next.isBefore(CLOSES) ? "Pick " + next + " or later." : "Pick another day."));
        }
    }

    /**
     * The first start of a day that is still to come at this time: a start has passed when it is
     * now or earlier. {@code CLOSES} or later means that there is none.
     */
    static LocalTime firstOpenStart(LocalTime now) {
        if (now.isBefore(OPENS)) {
            return OPENS;
        }
        if (!now.isBefore(CLOSES)) {
            return CLOSES;
        }
        int minutes = now.getHour() * 60 + now.getMinute();
        return LocalTime.MIN.plusMinutes((minutes / STEP_MINUTES + 1L) * STEP_MINUTES);
    }

    private static boolean onAStep(LocalTime time) {
        return time.getMinute() % STEP_MINUTES == 0 && time.getSecond() == 0 && time.getNano() == 0;
    }

    /** The exact moment of a time in the office. */
    private static OffsetDateTime moment(LocalDate day, LocalTime time) {
        return day.atTime(time).atZone(OFFICE).toOffsetDateTime();
    }

    private static AppException refused(String why) {
        return new AppException(HttpStatus.BAD_REQUEST, why);
    }
}
