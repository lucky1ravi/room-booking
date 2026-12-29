package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** REQ-3: give only five facts for each booking. */
class FiveFactsTest extends AppCallApi {

    @Test
    void req_3_a_the_entry_gives_room_start_end_title_and_bookers_name() throws Exception {
        on(today, roomNamed("Neem"), booker("Asha"), "09:00", "09:30", "Standup");

        assertThat(list()).containsExactly(Map.of("room", "Neem", "start", "09:00", "end", "09:30",
                "title", "Standup", "bookedBy", "Asha"));
    }

    @Test
    void req_3_b_no_email_password_role_lock_or_id_anywhere() throws Exception {
        Person person = booker("Asha");
        on(today, roomNamed("Neem"), person, "09:00", "09:30", "Standup");

        Answer answer = callWith(KEY);

        assertThat(answer.status()).isEqualTo(200);
        Map<String, Object> whole = JsonPath.parse(answer.body()).read("$");
        assertThat(whole).containsOnlyKeys("bookings");
        assertThat(list()).singleElement().satisfies(entry ->
                assertThat(entry).containsOnlyKeys("room", "start", "end", "title", "bookedBy"));
        assertThat(answer.body()).doesNotContain(person.email()).doesNotContain("no-password-hash")
                .doesNotContain("staff");
    }
}
