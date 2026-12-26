package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** REQ-18: remove a room. */
class RemoveRoomTest extends RoomBookingApi {

    @Test
    void req_18_a_the_room_goes_and_its_3_future_bookings_are_cancelled() throws Exception {
        Person person = person();
        Room room = room();
        List<Long> bookings = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            bookings.add(booked(person, room, day(i), "09:00", "10:00", "Number " + i));
        }

        Reply removed = removeRoom(manager(), room.id(), 3);

        assertThat(removed.ok()).as(removed.body()).isTrue();
        assertThat(shownRoom(person.session(), day(1), room.name())).isNull();
        assertThat(bookings).allSatisfy(id -> assertThat(cancelReason(id)).isEqualTo("room_removed"));
    }

    @Test
    void req_18_b_without_the_confirmed_number_the_room_and_bookings_stay() throws Exception {
        Person person = person();
        Room room = room();
        long booking = booked(person, room, day(2), "09:00", "10:00", "Stays");

        Reply reply = removeRoom(manager(), room.id(), 0);

        assertThat(reply.status()).as(reply.body()).isEqualTo(409);
        assertThat(shownRoom(person.session(), day(2), room.name())).isNotNull();
        assertThat(isCancelled(booking)).isFalse();
    }

    @Test
    void req_18_c_past_bookings_are_still_stored() throws Exception {
        Person person = person();
        Room room = room();
        long past = stored(person, room, now().minusDays(3), now().minusDays(3).plusHours(1), "Long ago");

        assertThat(removeRoom(manager(), room.id(), 0).ok()).isTrue();

        assertThat(database.sql("SELECT count(*) FROM booking WHERE id = :id AND room_id = :room "
                + "AND user_id = :user AND title = 'Long ago' AND cancelled_at IS NULL")
                .param("id", past)
                .param("room", room.id())
                .param("user", person.id())
                .query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void req_18_d_a_removed_room_cannot_be_booked_from_an_old_screen() throws Exception {
        Person person = person();
        Room room = room();
        assertThat(removeRoom(manager(), room.id(), 0).ok()).isTrue();

        Reply reply = book(person, room, day(2), "09:00", "10:00", "Old screen");

        assertRefused(reply, 409, "removed");
        assertThat(bookingsIn(room)).isZero();
    }

    @Test
    void req_18_e_staff_cannot_remove_a_room() throws Exception {
        Person staff = person();
        Room room = room();

        assertThat(removeRoom(staff.session(), room.id(), 0).status()).isEqualTo(403);
        assertThat(shownRoom(staff.session(), day(1), room.name())).isNotNull();
    }
}
