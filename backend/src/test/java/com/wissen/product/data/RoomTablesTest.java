package com.wissen.product.data;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.wissen.product.support.ApiTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.annotation.Transactional;

/** The rules that the database keeps by itself. Each test's rows are undone after it. */
@Transactional
class RoomTablesTest extends ApiTest {

    @Test
    void aRoomCannotHaveTwoBookingsAtTheSameTime() {
        String unique = UUID.randomUUID().toString();
        long person = database.sql("""
                        INSERT INTO app_user (name, email, password_hash, role)
                        VALUES ('Test person', :email, 'not-a-real-hash', 'staff') RETURNING id""")
                .param("email", unique + "@example.com")
                .query(Long.class)
                .single();
        long room = database.sql("INSERT INTO room (name, size) VALUES (:name, 2) RETURNING id")
                .param("name", unique)
                .query(Long.class)
                .single();

        book(room, person, "10:00", "11:00");
        book(room, person, "11:00", "12:00");

        assertThatThrownBy(() -> book(room, person, "10:30", "11:30"))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("booking_no_overlap");
    }

    @Test
    void theAppCannotDeleteRooms() {
        assertThatThrownBy(() -> database.sql("DELETE FROM room").update())
                .isInstanceOf(DataAccessException.class)
                .rootCause()
                .hasMessageContaining("permission denied");
    }

    private void book(long room, long person, String start, String end) {
        database.sql("""
                        INSERT INTO booking (room_id, user_id, title, starts_at, ends_at)
                        VALUES (:room, :person, 'Test', CAST(:start AS timestamptz),
                                CAST(:end AS timestamptz))""")
                .param("room", room)
                .param("person", person)
                .param("start", "2026-01-05 " + start + "+05:30")
                .param("end", "2026-01-05 " + end + "+05:30")
                .update();
    }
}
