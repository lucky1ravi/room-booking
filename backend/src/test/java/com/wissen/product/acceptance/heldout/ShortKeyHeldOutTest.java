package com.wissen.product.acceptance.heldout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.wissen.product.acceptance.RoomBookingApi;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** REQ-4: a key of 31 characters counts as no key. */
class ShortKeyHeldOutTest extends RoomBookingApi {

    private static final String SHORT = "made-up-short-key-31-characters";

    @DynamicPropertySource
    static void appKey(DynamicPropertyRegistry settings) {
        settings.add("APPS_BENCHTRACKER_KEY", () -> SHORT);
    }

    @Test
    void req_4_b_a_31_character_key_is_refused_and_people_still_book() throws Exception {
        assertThat(SHORT).hasSize(31);

        var response = api.perform(get("/api/apps/bookings/today").secure(true)
                .header("Authorization", "Bearer " + SHORT)).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).doesNotContain("bookedBy");
        booked(person(), room(), day(1), "09:00", "10:00", "Still works");
    }
}
