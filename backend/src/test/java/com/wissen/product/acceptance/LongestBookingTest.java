package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** REQ-9: one booking is at most 2 hours. */
class LongestBookingTest extends RoomBookingApi {

    @Test
    void req_9_a_two_hours_can_be_booked() throws Exception {
        Person person = person();
        Room room = room();

        booked(person, room, day(2), "18:00", "20:00", "Two hours");

        assertThat(bookingsIn(room)).isEqualTo(1);
    }

    @Test
    void req_9_b_two_and_a_half_hours_are_refused() throws Exception {
        Person person = person();
        Room room = room();

        Reply reply = book(person, room, day(2), "09:00", "11:30", "Too long");

        assertRefused(reply, 400, "2 hours");
        assertThat(bookingsIn(room)).isZero();
    }
}
