package com.wissen.product.acceptance.heldout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.wissen.product.acceptance.RoomBookingApi;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class ThreeHoursHeldOutTest extends RoomBookingApi {

    @Test
    void req_7_a_the_last_3_hours_of_the_day_can_be_booked_by_the_manager() throws Exception {
        Person boss = otherManager();
        Room room = room();

        booked(boss, room, day(5), "17:00", "20:00", "Late");

        assertThat(bookingsIn(room)).isEqualTo(1);
    }

    @Test
    void req_7_b_the_manager_is_told_3_hours_when_far_too_long() throws Exception {
        Person boss = otherManager();
        Room room = room();

        assertRefused(book(boss, room, day(2), "08:00", "20:00", "All day"), 400, "3 hours");
        assertThat(bookingsIn(room)).isZero();
    }

    @Test
    void req_7_b_the_database_still_refuses_a_cancelled_booking_without_a_reason() throws Exception {
        Person staff = person();
        Room room = room();
        long booking = booked(staff, room, day(2), "09:00", "10:00", "Kept");

        assertThatThrownBy(() -> database.sql("UPDATE booking SET cancelled_at = now() WHERE id = :id")
                .param("id", booking).update())
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> stored(staff, room, now().plusDays(3), now().plusDays(3).plusMinutes(210), "Long"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
