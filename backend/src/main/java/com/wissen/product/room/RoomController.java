package com.wissen.product.room;

import com.wissen.product.web.AppException;
import com.wissen.product.web.Input;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** The meeting rooms. Only the office manager gets here (SecurityConfig). */
@RestController
class RoomController {

    private static final int LONGEST_NAME = 50;
    private static final BigDecimal LARGEST_SIZE = BigDecimal.valueOf(Integer.MAX_VALUE);

    /** The size comes as sent, so that 2.5 is refused and not cut to 2. */
    record NewRoom(String name, BigDecimal size, Boolean screen) {
    }

    /** "screen" says whether the room has a video screen. */
    record Room(long id, String name, int size, boolean screen) {
    }

    /** A room in use, with its bookings to come and whether one is going on now. */
    record RoomInUse(long id, String name, int size, boolean screen, int futureBookings, boolean goingOn) {
    }

    /** Whether the room is to have a video screen. */
    record ScreenWanted(Boolean screen) {
    }

    /** How many bookings the manager was shown, and agreed to cancel. */
    record Confirmed(Integer bookings) {
    }

    /** What to say on the screen. */
    record Done(String message) {
    }

    private record Found(String name, boolean removed) {
    }

    private final JdbcClient database;
    private final Clock clock;

    RoomController(JdbcClient database, Clock clock) {
        this.database = database;
        this.clock = clock;
    }

    /** A booking is to come until it starts, and going on until it ends. Cancelled ones don't count. */
    @GetMapping("/api/rooms")
    List<RoomInUse> inUse() {
        return database.sql("""
                        SELECT r.id, r.name, r.size, r.has_screen,
                          count(b.id) FILTER (WHERE b.starts_at > :now) AS future_bookings,
                          count(b.id) FILTER (WHERE b.starts_at <= :now AND b.ends_at > :now) > 0 AS going_on
                        FROM room r LEFT JOIN booking b ON b.room_id = r.id AND b.cancelled_at IS NULL
                        WHERE r.removed_at IS NULL
                        GROUP BY r.id
                        ORDER BY r.id
                        """)
                .param("now", clock.instant().atOffset(ZoneOffset.UTC))
                .query((row, number) -> new RoomInUse(row.getLong("id"), row.getString("name"), row.getInt("size"),
                        row.getBoolean("has_screen"), row.getInt("future_bookings"), row.getBoolean("going_on")))
                .list();
    }

    @PostMapping("/api/rooms")
    Room add(@RequestBody NewRoom wanted) {
        String name = Input.text(wanted.name(), "room name", LONGEST_NAME);
        int size = size(wanted.size());
        // Not said means no screen.
        boolean screen = Boolean.TRUE.equals(wanted.screen());
        try {
            long id = database.sql("""
                            INSERT INTO room (name, size, has_screen) VALUES (:name, :size, :screen) RETURNING id
                            """)
                    .param("name", name)
                    .param("size", size)
                    .param("screen", screen)
                    .query(Long.class)
                    .single();
            return new Room(id, name, size, screen);
        } catch (DuplicateKeyException taken) {
            throw new AppException(HttpStatus.CONFLICT, "There is a room with that name already.");
        }
    }

    /** Sets what was sent and never flips it, so that sending it twice does no harm. */
    @PostMapping("/api/rooms/{id}/screen")
    Done setScreen(@PathVariable long id, @RequestBody ScreenWanted wanted) {
        if (wanted.screen() == null) {
            throw new AppException(HttpStatus.BAD_REQUEST, "Say whether the room has a video screen.");
        }
        String name = database.sql("""
                        UPDATE room SET has_screen = :screen WHERE id = :id AND removed_at IS NULL RETURNING name
                        """)
                .param("screen", wanted.screen())
                .param("id", id)
                .query(String.class)
                .optional()
                .orElseThrow(() -> whyUnchanged(id));
        return new Done("Saved. " + name + (wanted.screen() ? " now has" : " no longer has") + " a video screen.");
    }

    /**
     * The room is locked, then its bookings to come, in the order of their numbers. The room is only marked
     * as removed. Bookings that have started are left as they are.
     */
    @Transactional
    @PostMapping("/api/rooms/{id}/remove")
    Done remove(@PathVariable long id, @RequestBody Confirmed confirmed) {
        Found room = database.sql("""
                        SELECT name, removed_at IS NOT NULL AS removed FROM room WHERE id = :id FOR NO KEY UPDATE
                        """)
                .param("id", id)
                .query((row, number) -> new Found(row.getString("name"), row.getBoolean("removed")))
                .optional()
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "There is no such room."));
        if (room.removed()) {
            throw new AppException(HttpStatus.CONFLICT, room.name() + " is removed already.");
        }
        // Read after the lock: nobody can book the room now.
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        List<Long> toCome = database.sql("""
                        SELECT id FROM booking
                        WHERE room_id = :room AND cancelled_at IS NULL AND starts_at > :now
                        ORDER BY id
                        FOR NO KEY UPDATE
                        """)
                .param("room", id)
                .param("now", now)
                .query(Long.class)
                .list();
        if (confirmed.bookings() == null || confirmed.bookings() != toCome.size()) {
            throw new AppException(HttpStatus.CONFLICT, "Nothing was removed. " + room.name() + " now has "
                    + bookings(toCome.size()) + " to cancel. Check this and confirm again.");
        }
        for (long booking : toCome) {
            database.sql("UPDATE booking SET cancelled_at = :now, cancel_reason = 'room_removed' WHERE id = :id")
                    .param("now", now)
                    .param("id", booking)
                    .update();
        }
        database.sql("UPDATE room SET removed_at = :now WHERE id = :id")
                .param("now", now)
                .param("id", id)
                .update();
        return new Done(room.name() + " is removed. " + bookings(toCome.size()) + " cancelled.");
    }

    /** A room is never deleted or brought back, so one that wasn't changed is missing or removed. */
    private AppException whyUnchanged(long id) {
        return database.sql("SELECT name FROM room WHERE id = :id")
                .param("id", id)
                .query(String.class)
                .optional()
                .map(name -> new AppException(HttpStatus.CONFLICT, name + " has been removed."))
                .orElseGet(() -> new AppException(HttpStatus.NOT_FOUND, "There is no such room."));
    }

    private static String bookings(int count) {
        return count + (count == 1 ? " booking" : " bookings");
    }

    private static int size(BigDecimal given) {
        if (given == null || given.compareTo(BigDecimal.ONE) < 0 || given.compareTo(LARGEST_SIZE) > 0
                || given.stripTrailingZeros().scale() > 0) {
            throw new AppException(HttpStatus.BAD_REQUEST,
                    "Enter the number of people as a whole number of 1 or more.");
        }
        return given.intValue();
    }
}
