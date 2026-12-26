package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import org.junit.jupiter.api.Test;

/** REQ-11: days that can be booked. */
class DaysToBookTest extends RoomBookingApi {

    @Test
    void req_11_a_the_14th_day_and_a_sunday_can_be_booked() throws Exception {
        Person person = person();
        Room room = room();
        LocalDate sunday = day(1).with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));

        booked(person, room, day(14), "09:00", "10:00", "Day fourteen");
        booked(person, room, sunday, "11:00", "12:00", "On a Sunday");

        assertThat(bookingsIn(room)).isEqualTo(2);
    }

    @Test
    void req_11_b_the_15th_day_and_yesterday_are_refused() throws Exception {
        Person person = person();
        Room room;
        LocalDate today;
        Reply later;
        Reply earlier;
        // Tried again if midnight in India passed during the calls.
        do {
            room = room();
            today = day(0);
            later = book(person, room, today.plusDays(15), "09:00", "10:00", "Too far");
            earlier = book(person, room, today.minusDays(1), "09:00", "10:00", "Yesterday");
        } while (!today.equals(day(0)));

        assertRefused(later, 400, "");
        assertThat(earlier.status()).as(earlier.body()).isEqualTo(400);
        assertThat(bookingsIn(room)).isZero();
    }
}
