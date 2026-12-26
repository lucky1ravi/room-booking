package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** REQ-15: the manager cancels any booking. */
class ManagerCancelsTest extends RoomBookingApi {

    @Test
    void req_15_a_the_manager_cancels_a_staff_booking_and_the_time_is_free() throws Exception {
        Person owner = person();
        Person other = person();
        Room room = room();
        long booking = booked(owner, room, day(1), "15:00", "16:00", "Theirs");

        Reply reply = cancel(manager(), booking);

        assertThat(reply.ok()).as(reply.body()).isTrue();
        assertThat(cancelReason(booking)).isEqualTo("manager");
        booked(other, room, day(1), "15:00", "16:00", "Free again");
    }

    @Test
    void req_15_b_the_manager_cannot_cancel_a_started_booking() throws Exception {
        Person owner = person();
        Room room = room();
        long booking = stored(owner, room, now().minusMinutes(30), now().plusMinutes(60), "Going on");

        Reply reply = cancel(manager(), booking);

        assertRefused(reply, 409, "");
        assertThat(isCancelled(booking)).isFalse();
    }
}
