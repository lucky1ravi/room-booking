package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** REQ-16: the owner sees what the manager cancelled. */
class ShowCancellationsTest extends RoomBookingApi {

    @Test
    void req_16_a_a_booking_cancelled_by_the_manager_is_marked_for_its_owner() throws Exception {
        Person owner = person();
        Room room = room();
        long booking = booked(owner, room, day(2), "09:00", "10:00", "Review");

        assertThat(cancel(manager(), booking).ok()).isTrue();

        assertThat(myBookings(owner)).singleElement().satisfies(shown -> {
            assertThat(shown.get("title")).isEqualTo("Review");
            assertThat(markedCancelled(shown)).isTrue();
        });
    }

    @Test
    void req_16_b_a_booking_of_a_removed_room_keeps_the_rooms_name_and_is_marked() throws Exception {
        Person owner = person();
        Room room = room();
        booked(owner, room, day(2), "09:00", "10:00", "Vendor call");

        assertThat(removeRoom(manager(), room.id(), 1).ok()).isTrue();

        assertThat(myBookings(owner)).singleElement().satisfies(shown -> {
            assertThat(values(shown)).contains(room.name());
            assertThat(markedCancelled(shown)).isTrue();
        });
    }
}
