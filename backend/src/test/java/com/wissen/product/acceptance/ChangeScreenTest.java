package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** REQ-2: change the screen of an existing room. */
class ChangeScreenTest extends ScreenApi {

    private List<Map<String, Object>> savedBookings(Room room) {
        return database.sql("SELECT * FROM booking WHERE room_id = :room ORDER BY id")
                .param("room", room.id())
                .query().listOfRows();
    }

    @Test
    void req_2_a_the_manager_gives_a_room_a_screen() throws Exception {
        Room room = room();

        Reply reply = setScreen(manager(), room.id(), true);

        assertThat(reply.status()).as(reply.body()).isEqualTo(200);
        assertThat(managedRoom(room.name())).containsEntry("screen", true);
    }

    @Test
    void req_2_b_taking_the_screen_off_leaves_the_bookings() throws Exception {
        Person staff = person();
        Room room = roomWithScreen();
        booked(staff, room, day(2), "09:00", "10:00", "First");
        booked(staff, room, day(3), "09:00", "10:00", "Second");
        List<Map<String, Object>> saved = savedBookings(room);
        List<Map<String, Object>> mine = myBookings(staff);

        Reply reply = setScreen(manager(), room.id(), false);

        assertThat(reply.status()).as(reply.body()).isEqualTo(200);
        assertThat(managedRoom(room.name())).containsEntry("screen", false);
        assertThat(savedBookings(room)).isEqualTo(saved);
        assertThat(myBookings(staff)).isEqualTo(mine);
    }

    @Test
    void req_2_c_staff_cannot_change_a_screen() throws Exception {
        Person staff = person();
        Room room = room();
        Map<String, Object> before = managedRoom(room.name());

        Reply reply = setScreen(staff.session(), room.id(), true);

        assertThat(reply.status()).isEqualTo(403);
        assertThat(managedRoom(room.name())).isEqualTo(before);
    }

    @Test
    void req_2_d_a_removed_room_is_not_changed() throws Exception {
        Room room = room();
        assertThat(removeRoom(manager(), room.id(), 0).ok()).isTrue();

        Reply reply = setScreen(manager(), room.id(), true);

        assertRefused(reply, 409, "removed");
        assertThat(database.sql("SELECT has_screen FROM room WHERE id = :id")
                .param("id", room.id()).query(Boolean.class).single()).isFalse();
    }
}
