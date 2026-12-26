package com.wissen.product.acceptance.heldout;

import static org.assertj.core.api.Assertions.assertThat;

import com.wissen.product.acceptance.RoomBookingApi;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class BookingRulesHeldOutTest extends RoomBookingApi {

    @Test
    void req_7_a_the_first_and_last_step_and_100_characters_are_allowed() throws Exception {
        Person person = person();
        Room room = room();

        booked(person, room, day(2), "08:00", "08:30", "y".repeat(100));
        booked(person, room, day(2), "19:30", "20:00", "Last step");

        assertThat(bookingsIn(room)).isEqualTo(2);
    }

    @Test
    void req_8_a_a_booking_around_or_inside_another_is_refused() throws Exception {
        Person first = person();
        Person second = person();
        Room room = room();
        booked(first, room, day(3), "10:00", "11:00", "Middle");

        assertRefused(book(second, room, day(3), "09:30", "11:30", "Around"), 409, "taken");
        assertRefused(book(second, room, day(3), "10:00", "10:30", "Inside"), 409, "taken");
        assertRefused(book(second, room, day(3), "10:00", "11:00", "Same time"), 409, "taken");
        assertThat(bookingsIn(room)).isEqualTo(1);
    }

    @Test
    void req_8_d_a_repeated_third_booking_is_not_refused_by_the_limit() throws Exception {
        Person person = person();
        Room room = room();
        for (int i = 1; i <= 3; i++) {
            booked(person, room, day(i), "09:00", "10:00", "Number " + i);
        }

        Reply again = book(person, room, day(3), "09:00", "10:00", "Number 3");

        assertThat(again.ok()).as(again.body()).isTrue();
        assertThat(bookingsIn(room)).isEqualTo(3);
    }

    @Test
    void req_9_b_the_manager_cannot_book_longer_either() throws Exception {
        Person boss = otherManager();
        Room room = room();

        assertRefused(book(boss, room, day(2), "13:00", "15:30", "Long"), 400, "2 hours");
        assertThat(bookingsIn(room)).isZero();
    }

    @Test
    void req_10_a_the_manager_has_the_same_limit_of_3() throws Exception {
        Person boss = otherManager();
        Room room = room();
        for (int i = 1; i <= 3; i++) {
            booked(boss, room, day(i), "12:00", "13:00", "Number " + i);
        }

        assertRefused(book(boss, room, day(4), "12:00", "13:00", "Fourth"), 409, "3");
        assertThat(bookingsIn(room)).isEqualTo(3);
    }

    @Test
    void req_11_b_the_manager_cannot_book_the_15th_day() throws Exception {
        Person boss = otherManager();
        Room room;
        LocalDate today;
        Reply reply;
        // Tried again if midnight in India passed during the call.
        do {
            room = room();
            today = day(0);
            reply = book(boss, room, today.plusDays(15), "09:00", "10:00", "Too far");
        } while (!today.equals(day(0)));

        assertRefused(reply, 400, "");
        assertThat(bookingsIn(room)).isZero();
    }
}
