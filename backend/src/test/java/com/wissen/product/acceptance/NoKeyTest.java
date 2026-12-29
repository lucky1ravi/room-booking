package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** REQ-4: without a key, calls are refused and the app works. */
class NoKeyTest extends RoomBookingApi {

    @DynamicPropertySource
    static void appKey(DynamicPropertyRegistry settings) {
        settings.add("APPS_BENCHTRACKER_KEY", () -> "");
    }

    @Test
    void req_4_b_with_no_key_set_calls_are_refused_and_people_still_book() throws Exception {
        for (String sent : new String[] {"Bearer ", "Bearer", "Bearer not-set"}) {
            var response = api.perform(get("/api/apps/bookings/today").secure(true)
                    .header("Authorization", sent)).andReturn().getResponse();
            assertThat(response.getStatus()).as("Authorization: %s", sent).isEqualTo(401);
            assertThat(response.getContentAsString()).doesNotContain("bookedBy");
        }

        booked(person(), room(), day(1), "09:00", "10:00", "Still works");
    }
}
