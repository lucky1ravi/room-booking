package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

/** REQ-6: see who booked. */
class WhoBookedTest extends RoomBookingApi {

    @Test
    void req_6_a_a_colleagues_name_and_title_are_shown() throws Exception {
        Person colleague = person();
        Person reader = person();
        Room room = room();
        booked(colleague, room, day(3), "09:00", "10:00", "Team stand-up");

        assertThat(shownBookings(reader.session(), day(3), room.name()))
                .singleElement()
                .satisfies(booking -> {
                    assertThat(booking.get("title")).isEqualTo("Team stand-up");
                    assertThat(values(booking)).contains(colleague.name());
                });
    }

    @Test
    void req_6_b_a_stranger_sees_no_names_or_titles() throws Exception {
        Person colleague = person();
        Room room = room();
        booked(colleague, room, day(3), "09:00", "10:00", "Secret plans");

        Reply reply = read(new MockHttpSession(), "/api/days/" + day(3));

        assertThat(reply.status()).isEqualTo(401);
        assertThat(reply.body()).doesNotContain(colleague.name(), "Secret plans");
    }
}
