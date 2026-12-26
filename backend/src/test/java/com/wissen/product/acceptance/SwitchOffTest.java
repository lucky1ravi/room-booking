package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

/** REQ-3: switch off an account. */
class SwitchOffTest extends RoomBookingApi {

    @Test
    void req_3_a_switching_off_cancels_the_future_bookings_and_stops_sign_in() throws Exception {
        Person leaver = person();
        Person other = person();
        Room room = room();
        long first = booked(leaver, room, day(2), "09:00", "10:00", "First");
        long second = booked(leaver, room, day(3), "09:00", "10:00", "Second");

        Reply off = switchOff(manager(), leaver.id(), 2);

        assertThat(off.ok()).as(off.body()).isTrue();
        assertThat(cancelReason(first)).isEqualTo("account_off");
        assertThat(cancelReason(second)).isEqualTo("account_off");
        assertThat(canSignIn(leaver.email(), PASSWORD)).isFalse();
        booked(other, room, day(2), "09:00", "10:00", "Free again");
        booked(other, room, day(3), "09:00", "10:00", "Free again too");
    }

    @Test
    void req_3_b_without_the_confirmed_number_nothing_changes() throws Exception {
        Person person = person();
        Room room = room();
        long booking = booked(person, room, day(2), "11:00", "12:00", "Stays");

        Reply off = switchOff(manager(), person.id(), 0);

        assertThat(off.status()).as(off.body()).isEqualTo(409);
        assertThat(isCancelled(booking)).isFalse();
        assertThat(canSignIn(person.email(), PASSWORD)).isTrue();
    }

    @Test
    void req_3_c_a_switched_off_person_who_is_signed_in_cannot_book() throws Exception {
        Person leaver = person();
        Room room = room();
        assertThat(switchOff(manager(), leaver.id(), 0).ok()).isTrue();

        Reply tried = book(leaver, room, day(2), "09:00", "10:00", "Too late");

        assertThat(tried.status()).isEqualTo(401);
        assertThat(bookingsIn(room)).isZero();
    }

    @Test
    void req_3_d_staff_cannot_switch_off_and_the_manager_not_their_own() throws Exception {
        Person staff = person();
        Person other = person();
        MockHttpSession manager = manager();

        assertThat(switchOff(staff.session(), other.id(), 0).status()).isEqualTo(403);
        assertThat(switchOff(manager, userId(MANAGER_EMAIL), 0).status()).isEqualTo(409);
        assertThat(canSignIn(other.email(), PASSWORD)).isTrue();
        assertThat(canSignIn(MANAGER_EMAIL, MANAGER_PASSWORD)).isTrue();
    }
}
