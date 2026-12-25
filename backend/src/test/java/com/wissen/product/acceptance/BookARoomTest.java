package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** REQ-7: book a room. */
class BookARoomTest extends RoomBookingApi {

    @Test
    void req_7_a_a_booking_appears_on_the_day_under_the_persons_name() throws Exception {
        Person person = person();
        Room room = room();

        booked(person, room, day(1), "09:00", "10:00", "Team stand-up");

        assertThat(shownBookings(person.session(), day(1), room.name()))
                .singleElement()
                .satisfies(booking -> assertThat(values(booking))
                        .contains("09:00", "10:00", "Team stand-up", person.name()));
    }

    @Test
    void req_7_b_a_bad_title_or_time_is_refused_with_a_reason() throws Exception {
        Person person = person();
        Room room = room();
        String[][] refused = {
                {"09:00", "10:00", ""},
                {"09:00", "10:00", "   "},
                {"09:00", "10:00", "x".repeat(101)},
                {"10:00", "10:00", "End is start"},
                {"11:00", "10:00", "End before start"},
                {"07:30", "08:30", "Too early"},
                {"19:30", "20:30", "Too late"},
                {"09:15", "10:00", "Start off the steps"},
                {"09:00", "09:45", "End off the steps"},
        };

        for (String[] wrong : refused) {
            Reply reply = book(person, room, day(2), wrong[0], wrong[1], wrong[2]);
            assertThat(reply.status()).as(String.join(" ", wrong) + ": " + reply.body()).isEqualTo(400);
            assertThat(values(reply.json())).as("a reason").anyMatch(text -> text.contains(" "));
        }
        assertThat(bookingsIn(room)).isZero();
    }
}
