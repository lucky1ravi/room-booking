package com.wissen.product.apps;

import static org.assertj.core.api.Assertions.assertThat;

import com.wissen.product.acceptance.AppCallApi;
import org.junit.jupiter.api.Test;

class TodaysBookingsTest extends AppCallApi {

    @Test
    void req_2_e_a_removed_and_a_new_room_of_the_same_name_are_both_listed_without_a_mark() throws Exception {
        Person person = booker("Asha");
        Room old = roomNamed("Neem");
        on(today, old, person, "09:00", "10:00", "Old room");
        database.sql("UPDATE room SET removed_at = created_at WHERE id = :id").param("id", old.id()).update();
        on(today, roomNamed("Neem"), person, "09:30", "10:30", "New room");

        assertThat(lines()).containsExactly("Neem 09:00 10:00 Old room", "Neem 09:30 10:30 New room");
    }

    @Test
    void the_key_sent_twice_is_refused() throws Exception {
        assertThat(call("GET", PATH, "Bearer " + KEY, "Bearer " + KEY).status()).isEqualTo(401);
    }

    @Test
    void the_key_opens_no_other_path_or_method() throws Exception {
        assertThat(call("GET", "/api/apps/bookings", "Bearer " + KEY).status()).isEqualTo(404);
        assertThat(call("POST", PATH, "Bearer " + KEY).status()).isEqualTo(404);
        assertThat(call("GET", "/api/days/today", "Bearer " + KEY).status()).isEqualTo(401);
    }

    @Test
    void a_list_that_cannot_be_read_is_500_without_bookings() throws Exception {
        breakList();
        try {
            Answer answer = callWith(KEY);

            assertThat(answer.status()).isEqualTo(500);
            assertThat(answer.body()).doesNotContain("bookedBy");
        } finally {
            mendList();
        }
    }
}
