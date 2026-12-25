package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.TimeZone;
import org.junit.jupiter.api.Test;

/** REQ-12: all times are India time, wherever the app or the device runs. */
class OfficeTimeTest extends RoomBookingApi {

    @Test
    void req_12_a_10_00_is_india_time_even_on_a_machine_in_another_zone() throws Exception {
        TimeZone before = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
        try {
            Person person = person();
            Room room = room();
            long id = booked(person, room, day(3), "10:00", "11:00", "At ten");

            OffsetDateTime saved = database.sql("SELECT starts_at FROM booking WHERE id = :id")
                    .param("id", id)
                    .query((row, n) -> row.getObject(1, OffsetDateTime.class))
                    .single();

            assertThat(saved.toInstant())
                    .isEqualTo(day(3).atTime(LocalTime.of(10, 0)).atZone(IST).toInstant());
            assertThat(shownBookings(person.session(), day(3), room.name()))
                    .singleElement()
                    .satisfies(booking -> assertThat(booking.get("start")).isEqualTo("10:00"));
        } finally {
            TimeZone.setDefault(before);
        }
    }
}
