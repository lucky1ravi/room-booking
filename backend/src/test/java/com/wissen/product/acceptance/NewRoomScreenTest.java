package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** REQ-1: say whether a new room has a screen. */
class NewRoomScreenTest extends ScreenApi {

    @Test
    void req_1_a_a_room_added_with_a_screen_is_saved_with_one() throws Exception {
        String name = unique("Gulmohar");

        Reply added = addRoom(manager(), name, true);

        assertThat(added.ok()).as(added.body()).isTrue();
        assertThat(managedRoom(name)).containsEntry("screen", true);
    }

    @Test
    void req_1_b_a_room_added_without_saying_has_no_screen() throws Exception {
        String name = unique("Ashoka");

        Reply added = change(manager(), "/api/rooms", Map.of("name", name, "size", 6));

        assertThat(added.ok()).as(added.body()).isTrue();
        assertThat(managedRoom(name)).containsEntry("screen", false);
    }

    @Test
    void req_1_c_a_name_in_use_with_a_screen_changes_nothing() throws Exception {
        Room existing = room();
        Map<String, Object> before = managedRoom(existing.name());

        Reply reply = addRoom(manager(), existing.name().toUpperCase(), true);

        assertRefused(reply, 409, "name");
        assertThat(managedRoom(existing.name())).isEqualTo(before);
        assertThat(database.sql("SELECT count(*) FROM room WHERE lower(name) = lower(:name)")
                .param("name", existing.name()).query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void req_1_d_staff_cannot_add_a_room_with_a_screen() throws Exception {
        Person staff = person();
        String name = unique("Mine");

        Reply reply = addRoom(staff.session(), name, true);

        assertThat(reply.status()).isEqualTo(403);
        assertThat(managedRoom(name)).isNull();
    }
}
