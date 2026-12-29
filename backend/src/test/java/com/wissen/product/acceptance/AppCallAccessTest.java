package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

/** REQ-1: answer calls from other apps. */
class AppCallAccessTest extends AppCallApi {

    /** The example of 05-contract.md, its request and its answer as they are written there. */
    @Test
    void req_1_a_the_contracts_example_call_gets_the_contracts_example_answer() throws Exception {
        on(today, roomNamed("Tulsi"), booker("Farah Sheikh"), "10:00", "10:30", "Interview panel");
        on(today, roomNamed("Banyan"), booker("Ravi"), "10:00", "11:00", "Review");
        on(today, roomNamed("Neem"), booker("Asha"), "09:00", "09:30", "Standup");

        api.perform(get("/api/apps/bookings/today").secure(true)
                        .header("Authorization", "Bearer made-up-key-for-tests-only-000001"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.header().string("Cache-Control",
                        org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(MockMvcResultMatchers.content().json("""
                        {
                          "bookings": [
                            { "room": "Neem", "start": "09:00", "end": "09:30", "title": "Standup", "bookedBy": "Asha" },
                            { "room": "Banyan", "start": "10:00", "end": "11:00", "title": "Review", "bookedBy": "Ravi" },
                            { "room": "Tulsi", "start": "10:00", "end": "10:30", "title": "Interview panel", "bookedBy": "Farah Sheikh" }
                          ]
                        }
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void req_1_b_a_signed_in_browser_without_a_key_gets_401() throws Exception {
        on(today, roomNamed("Neem"), booker("Asha"), "09:00", "09:30", "Secret plans");

        Reply reply = read(manager(), PATH);

        assertThat(reply.status()).as(reply.body()).isEqualTo(401);
        assertThat(reply.body()).doesNotContain("Secret plans").doesNotContain("Asha");
    }

    @Test
    void req_1_b_no_key_or_a_wrong_key_gets_401_and_no_bookings() throws Exception {
        on(today, roomNamed("Neem"), booker("Asha"), "09:00", "09:30", "Secret plans");

        for (Answer answer : new Answer[] {call("GET", PATH), callWith(WRONG_KEY), callWith("")}) {
            assertThat(answer.status()).isEqualTo(401);
            assertThat(answer.body()).doesNotContain("Secret plans").doesNotContain("Asha");
        }
    }

    @Test
    void req_1_c_the_key_cannot_book_or_cancel() throws Exception {
        Room room = roomNamed(unique("Room"));
        long booking = on(today.plusDays(1), room, booker("Asha"), "09:00", "10:00", "Stays");

        var book = api.perform(post("/api/bookings").secure(true).header("Authorization", "Bearer " + KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"room\":" + room.id() + ",\"day\":\"" + today.plusDays(1)
                        + "\",\"start\":\"11:00\",\"end\":\"12:00\",\"title\":\"By key\"}"))
                .andReturn().getResponse();
        var cancel = api.perform(post("/api/bookings/" + booking + "/cancel").secure(true)
                .header("Authorization", "Bearer " + KEY).with(csrf()))
                .andReturn().getResponse();

        assertThat(book.getStatus()).isIn(401, 403);
        assertThat(cancel.getStatus()).isIn(401, 403);
        assertThat(bookingsIn(room)).isEqualTo(1);
        assertThat(isCancelled(booking)).isFalse();
    }
}
