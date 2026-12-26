package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

/** REQ-17: add a room. */
class AddRoomTest extends RoomBookingApi {

    private long roomsNamed(String name) {
        return database.sql("SELECT count(*) FROM room WHERE lower(name) = lower(:name)")
                .param("name", name)
                .query(Long.class).single();
    }

    @Test
    void req_17_a_a_new_room_is_shown_to_everyone_and_can_be_booked() throws Exception {
        Person staff = person();
        String name = unique("Peepal");

        Reply added = change(manager(), "/api/rooms", Map.of("name", name, "size", 6));

        assertThat(added.ok()).as(added.body()).isTrue();
        Map<String, Object> shown = shownRoom(staff.session(), day(1), name);
        assertThat(shown).isNotNull();
        assertThat(((Number) shown.get("size")).intValue()).isEqualTo(6);
        booked(staff, new Room(roomId(name), name), day(1), "09:00", "10:00", "In the new room");
    }

    @Test
    void req_17_b_no_name_a_name_in_use_or_size_0_are_refused() throws Exception {
        MockHttpSession manager = manager();
        Room existing = room();
        String fresh = unique("Fresh");

        assertThat(change(manager, "/api/rooms", Map.of("name", "", "size", 6)).status())
                .as("empty name").isEqualTo(400);
        assertThat(change(manager, "/api/rooms", Map.of("name", existing.name().toUpperCase(), "size", 6))
                .status()).as("name in use").isEqualTo(409);
        assertThat(change(manager, "/api/rooms", Map.of("name", fresh, "size", 0)).status())
                .as("size 0").isEqualTo(400);
        assertThat(roomsNamed(existing.name())).isEqualTo(1);
        assertThat(roomsNamed(fresh)).isZero();
    }

    @Test
    void req_17_c_staff_cannot_add_a_room() throws Exception {
        Person staff = person();
        String name = unique("Mine");

        Reply reply = change(staff.session(), "/api/rooms", Map.of("name", name, "size", 4));

        assertThat(reply.status()).isEqualTo(403);
        assertThat(roomsNamed(name)).isZero();
    }
}
