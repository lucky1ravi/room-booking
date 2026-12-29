package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** REQ-2: choose and order today's bookings. */
class TodaysListTest extends AppCallApi {

    @Test
    void req_2_a_earliest_first_then_by_room_name_ended_ones_too() throws Exception {
        Person person = booker("Asha");
        at("12:00");
        on(today, roomNamed("Tulsi"), person, "10:00", "10:30", "A");
        on(today, roomNamed("Banyan"), person, "10:00", "11:00", "B");
        on(today, roomNamed("Neem"), person, "09:00", "09:30", "C");
        on(today, roomNamed("Neem"), person, "15:00", "16:00", "D");

        assertThat(lines()).containsExactly(
                "Neem 09:00 09:30 C", "Banyan 10:00 11:00 B", "Tulsi 10:00 10:30 A", "Neem 15:00 16:00 D");
    }

    @Test
    void req_2_b_no_cancelled_yesterdays_or_tomorrows_bookings() throws Exception {
        Person person = booker("Asha");
        Room room = roomNamed("Neem");
        cancelled(on(today, room, person, "09:00", "10:00", "Cancelled"), "owner");
        on(today.minusDays(1), room, person, "19:00", "20:00", "Yesterday");
        on(today.plusDays(1), room, person, "08:00", "09:00", "Tomorrow");
        on(today, room, person, "11:00", "12:00", "Today");

        assertThat(lines()).containsExactly("Neem 11:00 12:00 Today");
    }

    @Test
    void req_2_c_a_removed_rooms_ended_booking_stays_and_the_one_to_come_goes() throws Exception {
        Person person = booker("Asha");
        Room room = roomNamed(unique("Gone"));
        on(today, room, person, "09:00", "10:00", "Ended");
        cancelled(on(today, room, person, "15:00", "16:00", "To come"), "room_removed");
        database.sql("UPDATE room SET removed_at = created_at WHERE id = :id").param("id", room.id()).update();

        assertThat(lines()).containsExactly(room.name() + " 09:00 10:00 Ended");
    }

    @Test
    void req_2_d_just_after_midnight_in_india_it_is_the_new_day() throws Exception {
        Person person = booker("Asha");
        Room room = roomNamed("Neem");
        on(today.minusDays(1), room, person, "19:00", "20:00", "Old day");
        on(today, room, person, "08:00", "09:00", "New day");
        at("00:10");

        assertThat(lines()).containsExactly("Neem 08:00 09:00 New day");
    }
}
