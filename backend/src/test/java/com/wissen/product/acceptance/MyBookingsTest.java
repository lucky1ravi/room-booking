package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** REQ-13: My bookings. */
class MyBookingsTest extends RoomBookingApi {

    @Test
    void req_13_a_own_bookings_of_two_rooms_earliest_first_and_nobody_elses() throws Exception {
        Person me = person();
        Person other = person();
        Room one = room();
        Room two = room();
        booked(me, one, day(5), "09:00", "10:00", "Later one");
        booked(me, two, day(2), "09:00", "10:00", "Sooner one");
        booked(other, one, day(3), "09:00", "10:00", "Not mine");

        var mine = myBookings(me);

        assertThat(mine).extracting(booking -> booking.get("title")).containsExactly("Sooner one", "Later one");
        assertThat(values(mine.get(0))).contains(two.name());
        assertThat(values(mine.get(1))).contains(one.name());
    }

    @Test
    void req_13_b_a_person_without_bookings_gets_an_empty_list() throws Exception {
        Person me = person();

        assertThat(myBookings(me)).isEmpty();
    }
}
