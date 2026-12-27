package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

/** REQ-4: which rooms have a screen. */
class ScreenShownTest extends ScreenApi {

    @Test
    void req_4_a_the_day_says_for_each_room_whether_it_has_a_screen() throws Exception {
        Person staff = person();
        Room with = roomWithScreen();
        Room without = room();

        assertThat(shownRoom(staff.session(), day(1), with.name())).containsEntry("screen", true);
        assertThat(shownRoom(staff.session(), day(1), without.name())).containsEntry("screen", false);
    }

    @Test
    void req_4_d_signed_out_there_is_no_room_data() throws Exception {
        Room room = room();

        for (String path : new String[] {"/api/days/today", "/api/days/" + day(1), "/api/rooms"}) {
            Reply reply = read(new MockHttpSession(), path);
            assertThat(reply.status()).as(path).isEqualTo(401);
            assertThat(reply.body()).as(path).doesNotContain(room.name()).doesNotContain("\"screen\"");
        }
    }
}
