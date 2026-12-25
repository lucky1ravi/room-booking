package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

/** REQ-1: sign in. */
class SignInRuleTest extends RoomBookingApi {

    @Test
    void req_1_a_email_and_password_sign_in_and_open_todays_rooms() throws Exception {
        Person asha = person();

        SignIn tried = trySignIn(asha.email(), PASSWORD);

        assertThat(tried.reply().ok()).as(tried.reply().body()).isTrue();
        Reply me = read(tried.session(), "/api/me");
        assertThat(me.status()).isEqualTo(200);
        assertThat(values(me.json())).contains(asha.name());
        assertThat(read(tried.session(), "/api/days/" + day(0)).status()).isEqualTo(200);
    }

    @Test
    void req_1_b_a_wrong_password_and_an_unknown_email_get_the_same_refusal() throws Exception {
        Person asha = person();

        for (SignIn tried : new SignIn[] {
                trySignIn(asha.email(), "not-her-password"),
                trySignIn(unique("nobody") + "@example.com", PASSWORD)}) {
            assertRefused(tried.reply(), 401, "Email or password is wrong");
            assertThat(read(tried.session(), "/api/me").status()).isEqualTo(401);
        }
    }

    @Test
    void req_1_c_nothing_is_shown_to_someone_not_signed_in() throws Exception {
        for (String path : new String[] {"/api/me", "/api/days/" + day(1), "/api/my-bookings",
                "/api/rooms", "/api/people"}) {
            assertThat(read(new MockHttpSession(), path).status()).as(path).isEqualTo(401);
        }
    }

    @Test
    void req_1_d_after_signing_out_the_session_shows_nothing() throws Exception {
        Person asha = person();
        Reply before = read(asha.session(), "/api/days/" + day(0));
        assertThat(before.status()).isEqualTo(200);
        assertThat(before.cacheControl()).as("the browser must not keep the answer").contains("no-store");

        Reply out = change(asha.session(), "/api/sign-out", Map.of());

        assertThat(out.ok()).as(out.body()).isTrue();
        for (String path : new String[] {"/api/me", "/api/days/" + day(0), "/api/my-bookings"}) {
            assertThat(read(asha.session(), path).status()).as(path).isEqualTo(401);
        }
    }
}
