package com.wissen.product.room;

import com.wissen.product.web.AppException;
import com.wissen.product.web.Input;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** The meeting rooms. Only the office manager gets here (SecurityConfig). */
@RestController
class RoomController {

    private static final int LONGEST_NAME = 50;
    private static final BigDecimal LARGEST_SIZE = BigDecimal.valueOf(Integer.MAX_VALUE);

    /** The size comes as sent, so that 2.5 is refused and not cut to 2. */
    record NewRoom(String name, BigDecimal size) {
    }

    record Room(long id, String name, int size) {
    }

    /** A room in use, with its bookings to come and whether one is going on now. */
    record RoomInUse(long id, String name, int size, int futureBookings, boolean goingOn) {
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
                        SELECT r.id, r.name, r.size,
                          count(b.id) FILTER (WHERE b.starts_at > :now) AS future_bookings,
                          count(b.id) FILTER (WHERE b.starts_at <= :now AND b.ends_at > :now) > 0 AS going_on
                        FROM room r LEFT JOIN booking b ON b.room_id = r.id AND b.cancelled_at IS NULL
                        WHERE r.removed_at IS NULL
                        GROUP BY r.id
                        ORDER BY r.id
                        """)
                .param("now", clock.instant().atOffset(ZoneOffset.UTC))
                .query((row, number) -> new RoomInUse(row.getLong("id"), row.getString("name"), row.getInt("size"),
                        row.getInt("future_bookings"), row.getBoolean("going_on")))
                .list();
    }

    @PostMapping("/api/rooms")
    Room add(@RequestBody NewRoom wanted) {
        String name = Input.text(wanted.name(), "room name", LONGEST_NAME);
        int size = size(wanted.size());
        try {
            long id = database.sql("INSERT INTO room (name, size) VALUES (:name, :size) RETURNING id")
                    .param("name", name)
                    .param("size", size)
                    .query(Long.class)
                    .single();
            return new Room(id, name, size);
        } catch (DuplicateKeyException taken) {
            throw new AppException(HttpStatus.CONFLICT, "There is a room with that name already.");
        }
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
