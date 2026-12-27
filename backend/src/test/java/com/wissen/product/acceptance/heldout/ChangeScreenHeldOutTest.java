package com.wissen.product.acceptance.heldout;

import static org.assertj.core.api.Assertions.assertThat;

import com.wissen.product.acceptance.ScreenApi;
import org.junit.jupiter.api.Test;

class ChangeScreenHeldOutTest extends ScreenApi {

    @Test
    void req_2_a_saying_the_same_twice_does_not_turn_it_back() throws Exception {
        Room room = room();

        Reply first = setScreen(manager(), room.id(), true);
        Reply second = setScreen(manager(), room.id(), true);

        assertThat(first.status()).as(first.body()).isEqualTo(200);
        assertThat(second.status()).as(second.body()).isEqualTo(200);
        assertThat(managedRoom(room.name())).containsEntry("screen", true);
    }

    @Test
    void req_2_a_a_call_without_a_value_changes_nothing() throws Exception {
        Room room = roomWithScreen();

        Reply reply = send(manager(), "/api/rooms/" + room.id() + "/screen", "{}");

        assertThat(reply.status()).as(reply.body()).isEqualTo(400);
        assertThat(managedRoom(room.name())).containsEntry("screen", true);
    }

    @Test
    void req_3_b_a_screen_set_in_the_app_is_saved_in_the_database() throws Exception {
        Room room = roomWithScreen();
        Room other = room();

        assertThat(database.sql("SELECT has_screen FROM room WHERE id = :id")
                .param("id", room.id()).query(Boolean.class).single()).isTrue();
        assertThat(database.sql("SELECT has_screen FROM room WHERE id = :id")
                .param("id", other.id()).query(Boolean.class).single()).isFalse();
    }
}
