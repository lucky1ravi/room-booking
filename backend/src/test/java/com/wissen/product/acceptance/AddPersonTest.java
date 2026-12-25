package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

/** REQ-2: add a person. */
class AddPersonTest extends RoomBookingApi {

    private static String email() {
        return unique("new").toLowerCase() + "@example.com";
    }

    @Test
    void req_2_a_a_person_added_with_8_characters_can_sign_in() throws Exception {
        String email = email();

        Reply added = addPerson(manager(), "Meera Joshi", email, "monsoon8");

        assertThat(added.ok()).as(added.body()).isTrue();
        assertThat(canSignIn(email, "monsoon8")).isTrue();
    }

    @Test
    void req_2_b_an_email_address_in_use_is_refused() throws Exception {
        MockHttpSession manager = manager();
        String email = email();
        assertThat(addPerson(manager, "First", email, PASSWORD).ok()).isTrue();

        Reply again = addPerson(manager, "Second", email, "another-password");

        assertRefused(again, 409, "already");
        assertThat(countAccounts(email)).isEqualTo(1);
    }

    @Test
    void req_2_c_an_empty_name_or_email_or_7_characters_are_refused() throws Exception {
        MockHttpSession manager = manager();
        String email = email();

        assertThat(addPerson(manager, "", email, PASSWORD).status()).as("empty name").isEqualTo(400);
        assertThat(addPerson(manager, "  ", email, PASSWORD).status()).as("spaces as name").isEqualTo(400);
        assertThat(addPerson(manager, "Meera", "", PASSWORD).status()).as("empty email").isEqualTo(400);
        assertThat(addPerson(manager, "Meera", email, "monsoon").status()).as("7 characters").isEqualTo(400);
        assertThat(countAccounts(email)).isZero();
    }

    @Test
    void req_2_d_staff_and_strangers_cannot_add_people() throws Exception {
        Person staff = person();
        String email = email();

        assertThat(addPerson(staff.session(), "Meera", email, PASSWORD).status()).isEqualTo(403);
        assertThat(addPerson(new MockHttpSession(), "Meera", email, PASSWORD).status()).isEqualTo(401);
        assertThat(countAccounts(email)).isZero();
    }
}
