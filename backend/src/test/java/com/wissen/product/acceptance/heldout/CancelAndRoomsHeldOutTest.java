package com.wissen.product.acceptance.heldout;

import static org.assertj.core.api.Assertions.assertThat;

import com.wissen.product.acceptance.RoomBookingApi;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CancelAndRoomsHeldOutTest extends RoomBookingApi {

    @Test
    void req_13_a_bookings_of_past_days_are_not_listed() throws Exception {
        Person person = person();
        Room room = room();
        stored(person, room, now().minusDays(3), now().minusDays(3).plusHours(1), "Old");
        booked(person, room, day(2), "09:00", "10:00", "Coming");

        assertThat(myBookings(person)).extracting(booking -> booking.get("title")).containsExactly("Coming");
    }

    @Test
    void req_14_b_an_ended_booking_cannot_be_cancelled() throws Exception {
        Person owner = person();
        Room room = room();
        long booking = stored(owner, room, now().minusDays(2), now().minusDays(2).plusHours(1), "Over");

        Reply reply = cancel(owner.session(), booking);

        assertThat(reply.status()).as(reply.body()).isEqualTo(409);
        assertThat(isCancelled(booking)).isFalse();
    }

    @Test
    void req_17_b_the_name_of_a_removed_room_can_be_used_again() throws Exception {
        Room old = room();
        assertThat(removeRoom(manager(), old.id(), 0).ok()).isTrue();

        Reply added = change(manager(), "/api/rooms", Map.of("name", old.name(), "size", 3));

        assertThat(added.ok()).as(added.body()).isTrue();
        assertThat(roomId(old.name())).isNotEqualTo(old.id());
    }

    @Test
    void req_18_a_a_booking_that_is_going_on_is_not_cancelled() throws Exception {
        Person person = person();
        Room room = room();
        long running = stored(person, room, now().minusMinutes(30), now().plusMinutes(60), "Going on");
        long coming = booked(person, room, day(2), "09:00", "10:00", "Coming");

        Reply removed = removeRoom(manager(), room.id(), 1);

        assertThat(removed.ok()).as(removed.body()).isTrue();
        assertThat(isCancelled(running)).isFalse();
        assertThat(isCancelled(coming)).isTrue();
    }
}
