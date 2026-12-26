package com.wissen.product.booking;

import static com.wissen.product.booking.DayController.time;
import static com.wissen.product.config.TimeConfig.OFFICE;

import com.wissen.product.account.Role;
import com.wissen.product.auth.SignedInUser;
import com.wissen.product.web.AppException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** A person's own bookings, and cancelling: your own, or any booking for the office manager. */
@RestController
class MyBookingsController {

    /** "cancelReason" is null while the booking counts. */
    record Mine(long id, LocalDate day, String start, String end, String room, String title, String cancelReason,
            boolean started) {
    }

    record MyBookings(LocalDate today, int toCome, List<Mine> bookings) {
    }

    /** What to say on the screen. */
    record Cancelled(String message) {
    }

    private record Found(long owner, String title, String room, OffsetDateTime start, OffsetDateTime end,
            boolean cancelled) {
    }

    private final JdbcClient database;
    private final Clock clock;

    MyBookingsController(JdbcClient database, Clock clock) {
        this.database = database;
        this.clock = clock;
    }

    /** From today on, also the cancelled ones, so that their owner sees what happened. */
    @GetMapping("/api/my-bookings")
    MyBookings mine(@AuthenticationPrincipal SignedInUser person) {
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, OFFICE);
        List<Mine> bookings = database.sql("""
                        SELECT b.id, b.title, b.starts_at, b.ends_at, b.cancel_reason, r.name
                        FROM booking b JOIN room r ON r.id = b.room_id
                        WHERE b.user_id = :person AND b.starts_at >= :from
                        ORDER BY b.starts_at, b.id
                        """)
                .param("person", person.id())
                .param("from", today.atStartOfDay(OFFICE).toOffsetDateTime())
                .query((row, number) -> {
                    OffsetDateTime start = row.getObject("starts_at", OffsetDateTime.class);
                    return new Mine(row.getLong("id"), start.atZoneSameInstant(OFFICE).toLocalDate(), time(start),
                            time(row.getObject("ends_at", OffsetDateTime.class)), row.getString("name"),
                            row.getString("title"), row.getString("cancel_reason"), !start.toInstant().isAfter(now));
                })
                .list();
        return new MyBookings(today, BookingController.toCome(database, person.id(), now), bookings);
    }

    /** The booking is locked, then checked: whose it is, cancelled already, started, in this order. */
    @Transactional
    @PostMapping("/api/bookings/{id}/cancel")
    Cancelled cancel(@PathVariable long id, @AuthenticationPrincipal SignedInUser person) {
        Found booking = database.sql("""
                        SELECT b.user_id, b.title, b.starts_at, b.ends_at, b.cancelled_at, r.name
                        FROM booking b JOIN room r ON r.id = b.room_id
                        WHERE b.id = :id
                        FOR NO KEY UPDATE OF b
                        """)
                .param("id", id)
                .query((row, number) -> new Found(row.getLong("user_id"), row.getString("title"),
                        row.getString("name"), row.getObject("starts_at", OffsetDateTime.class),
                        row.getObject("ends_at", OffsetDateTime.class),
                        row.getObject("cancelled_at") != null))
                .optional()
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "There is no such booking."));
        boolean own = booking.owner() == person.id();
        if (!own && person.role() != Role.MANAGER) {
            throw new AppException(HttpStatus.FORBIDDEN, "You can only cancel your own bookings.");
        }
        if (booking.cancelled()) {
            return new Cancelled(booking.title() + " is cancelled already. Nothing else changed.");
        }
        // Read after the lock: the wait for it may have taken this call past the start.
        Instant now = clock.instant();
        if (!booking.start().toInstant().isAfter(now)) {
            throw new AppException(HttpStatus.CONFLICT,
                    booking.title() + " has already started, so it can't be cancelled.");
        }
        database.sql("UPDATE booking SET cancelled_at = :now, cancel_reason = :reason WHERE id = :id")
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("reason", own ? "owner" : "manager")
                .param("id", id)
                .update();
        return new Cancelled(booking.title() + " is cancelled. " + booking.room() + " is free again from "
                + time(booking.start()) + " to " + time(booking.end()) + ".");
    }
}
