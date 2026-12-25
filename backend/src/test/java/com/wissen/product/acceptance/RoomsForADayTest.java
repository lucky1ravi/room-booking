package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** REQ-5: see rooms for a day. No test books the three first rooms. */
class RoomsForADayTest extends RoomBookingApi {

    @Test
    void req_5_a_the_three_rooms_are_there_with_their_sizes_and_free() throws Exception {
        Person person = person();

        for (Map.Entry<String, Integer> expected : Map.of("Neem", 4, "Tulsi", 8, "Banyan", 20).entrySet()) {
            Map<String, Object> room = shownRoom(person.session(), day(5), expected.getKey());
            assertThat(room).as(expected.getKey()).isNotNull();
            assertThat(((Number) room.get("size")).intValue()).isEqualTo(expected.getValue());
            assertThat(objectsWith(room, "title")).as("no bookings").isEmpty();
        }
    }

    @Test
    void req_5_b_a_booked_hour_shows_with_its_start_and_end() throws Exception {
        Person person = person();
        Room room = room();
        booked(person, room, day(4), "10:00", "11:00", "Planning");

        assertThat(shownBookings(person.session(), day(4), room.name()))
                .singleElement()
                .satisfies(booking -> {
                    assertThat(booking.get("start")).isEqualTo("10:00");
                    assertThat(booking.get("end")).isEqualTo("11:00");
                });
        assertThat(shownBookings(person.session(), day(5), room.name())).isEmpty();
    }
}
