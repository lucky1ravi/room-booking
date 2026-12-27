package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** REQ-7: the manager books up to 3 hours, staff up to 2. */
class ManagerThreeHoursTest extends RoomBookingApi {

    @Test
    void req_7_a_the_manager_books_3_hours() throws Exception {
        Person boss = otherManager();
        Room room = room();

        booked(boss, room, day(2), "10:00", "13:00", "Quarterly planning");

        List<Map<String, Object>> shown = shownBookings(boss.session(), day(2), room.name());
        assertThat(shown).hasSize(1);
        assertThat(shown.get(0)).containsEntry("start", "10:00").containsEntry("end", "13:00");
    }

    @Test
    void req_7_b_the_manager_cannot_book_3_and_a_half_hours() throws Exception {
        Person boss = otherManager();
        Room room = room();

        Reply reply = book(boss, room, day(2), "10:00", "13:30", "Too long");

        assertRefused(reply, 400, "3 hours");
        assertThat(bookingsIn(room)).isZero();
    }

    @Test
    void req_7_c_staff_cannot_book_2_and_a_half_hours() throws Exception {
        Person staff = person();
        Room room = room();

        Reply reply = book(staff, room, day(2), "10:00", "12:30", "Too long");

        assertRefused(reply, 400, "2 hours");
        assertThat(bookingsIn(room)).isZero();
    }

    @Test
    void req_7_d_staff_still_book_2_hours() throws Exception {
        Person staff = person();
        Room room = room();

        booked(staff, room, day(2), "10:00", "12:00", "Two hours");

        assertThat(bookingsIn(room)).isEqualTo(1);
    }

    @Test
    void req_7_e_3_hours_over_another_booking_are_refused() throws Exception {
        Person staff = person();
        Person boss = otherManager();
        Room room = room();
        long other = booked(staff, room, day(2), "12:00", "13:00", "Already there");

        Reply reply = book(boss, room, day(2), "10:00", "13:00", "Over it");

        assertRefused(reply, 409, "taken");
        assertThat(bookingsIn(room)).isEqualTo(1);
        assertThat(isCancelled(other)).isFalse();
    }

    @Test
    void req_7_f_the_same_3_hour_booking_sent_again_is_still_one() throws Exception {
        Person boss = otherManager();
        Room room = room();
        booked(boss, room, day(2), "14:00", "17:00", "Once");

        Reply again = book(boss, room, day(2), "14:00", "17:00", "Once");

        assertThat(again.ok()).as(again.body()).isTrue();
        assertThat(bookingsIn(room)).isEqualTo(1);
    }
}
