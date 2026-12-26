package com.wissen.product.room;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.wissen.product.account.Role;
import com.wissen.product.support.ApiTest;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

class RoomControllerTest extends ApiTest {

    private static final Instant NOW = Instant.parse("2030-03-01T04:45:00Z");

    @TestConfiguration
    static class TheTime {

        @Bean
        @Primary
        Clock setClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    private RoomController rooms;

    private long room() {
        return database.sql("INSERT INTO room (name, size) VALUES (:name, 4) RETURNING id")
                .param("name", "Room " + UUID.randomUUID())
                .query(Long.class)
                .single();
    }

    /** A booking of one hour that starts this many minutes from now. */
    private void booking(long room, long person, int minutes, boolean cancelled) {
        OffsetDateTime start = NOW.plusSeconds(minutes * 60L).atOffset(ZoneOffset.UTC);
        database.sql("""
                        INSERT INTO booking (room_id, user_id, title, starts_at, ends_at, cancelled_at, cancel_reason)
                        VALUES (:room, :person, 'Plan', :start, :end, :cancelled, :reason)
                        """)
                .param("room", room)
                .param("person", person)
                .param("start", start)
                .param("end", start.plusHours(1))
                .param("cancelled", cancelled ? NOW.atOffset(ZoneOffset.UTC) : null, java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
                .param("reason", cancelled ? "owner" : null, java.sql.Types.VARCHAR)
                .update();
    }

    private RoomController.RoomInUse shown(long id) {
        return rooms.inUse().stream().filter(room -> room.id() == id).findFirst().orElseThrow();
    }

    @Test
    void countsTheBookingsToComeAndSeesTheOneGoingOn() {
        long person = person(Role.STAFF).id();
        long busy = room();
        booking(busy, person, -120, false); // ended
        booking(busy, person, 0, false); // starts now, so it is going on
        booking(busy, person, 60, false);
        booking(busy, person, 1440, false);
        booking(busy, person, 180, true);
        long quiet = room();
        booking(quiet, person, -60, false); // ends now

        assertThat(shown(busy).futureBookings()).isEqualTo(2);
        assertThat(shown(busy).goingOn()).isTrue();
        assertThat(shown(quiet).futureBookings()).isZero();
        assertThat(shown(quiet).goingOn()).isFalse();
    }

    @Test
    void leavesOutRemovedRooms() {
        long removed = room();
        database.sql("UPDATE room SET removed_at = now() WHERE id = :id").param("id", removed).update();

        assertThat(rooms.inUse()).noneMatch(room -> room.id() == removed);
    }

    @Test
    void removingCancelsOnlyTheBookingsThatHaveNotStarted() {
        long person = person(Role.STAFF).id();
        long room = room();
        booking(room, person, -120, false); // ended
        booking(room, person, 0, false); // starts now, so it is going on
        booking(room, person, 60, false);
        booking(room, person, 180, true);

        assertThatThrownBy(() -> rooms.remove(room, new RoomController.Confirmed(2)))
                .hasMessageContaining("1 booking to cancel");
        assertThat(rooms.remove(room, new RoomController.Confirmed(1)).message()).endsWith("1 booking cancelled.");
        assertThatThrownBy(() -> rooms.remove(room, new RoomController.Confirmed(0)))
                .hasMessageEndingWith("is removed already.");

        assertThat(database.sql("SELECT coalesce(cancel_reason, '-') FROM booking WHERE room_id = :room ORDER BY starts_at")
                .param("room", room)
                .query(String.class)
                .list()).containsExactly("-", "-", "room_removed", "owner");
    }

    @Test
    void theListIsOnlyForTheManagerAndThePageHoldsNoData() throws Exception {
        api.perform(get("/api/rooms")).andExpect(status().isUnauthorized());
        api.perform(get("/api/rooms").with(user("someone").roles("STAFF"))).andExpect(status().isForbidden());
        api.perform(get("/rooms")).andExpect(forwardedUrl("/index.html"));
    }
}
