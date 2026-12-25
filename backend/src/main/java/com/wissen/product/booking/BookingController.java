package com.wissen.product.booking;

import static com.wissen.product.config.TimeConfig.OFFICE;

import com.wissen.product.auth.SignedInUser;
import com.wissen.product.web.AppException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

    record NewBooking(Long room, LocalDate day, LocalTime start, LocalTime end, String title) {
    }

    record Booked(long id) {
    }

    private final JdbcClient database;

    BookingController(JdbcClient database) {
        this.database = database;
    }

    @PostMapping("/api/bookings")
    Booked book(@RequestBody NewBooking wanted, @AuthenticationPrincipal SignedInUser person) {
        if (wanted.room() == null || wanted.day() == null || wanted.start() == null || wanted.end() == null) {
            throw refused("Pick a room, a day, a start and an end.");
        }
        String title = title(wanted.title());
        checkTimes(wanted.start(), wanted.end());
        boolean inUse = database.sql("SELECT EXISTS (SELECT 1 FROM room WHERE id = :id AND removed_at IS NULL)")
                .param("id", wanted.room())
                .query(Boolean.class)
                .single();
        if (!inUse) {
            throw new AppException(HttpStatus.CONFLICT, "That room was removed by the office manager.");
        }
        long id = database.sql("""
                        INSERT INTO booking (room_id, user_id, title, starts_at, ends_at)
                        VALUES (:room, :person, :title, :start, :end)
                        RETURNING id
                        """)
                .param("room", wanted.room())
                .param("person", person.id())
                .param("title", title)
                .param("start", moment(wanted.day(), wanted.start()))
                .param("end", moment(wanted.day(), wanted.end()))
                .query(Long.class)
                .single();
        return new Booked(id);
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

    private static void checkTimes(LocalTime start, LocalTime end) {
        if (!onAStep(start) || !onAStep(end)) {
            throw refused("Times go in steps of 30 minutes.");
        }
        if (start.isBefore(OPENS) || end.isAfter(CLOSES)) {
            throw refused("Rooms can be booked between 08:00 and 20:00.");
        }
        if (!end.isAfter(start)) {
            throw refused("The end must be after the start.");
        }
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
