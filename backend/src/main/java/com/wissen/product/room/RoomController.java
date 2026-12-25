package com.wissen.product.room;

import com.wissen.product.web.AppException;
import com.wissen.product.web.Input;
import java.math.BigDecimal;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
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

    private final JdbcClient database;

    RoomController(JdbcClient database) {
        this.database = database;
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
