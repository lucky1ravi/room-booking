package com.wissen.product.apps;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.wissen.product.acceptance.AppCallApi;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;

class CallRecordingTest extends AppCallApi {

    @Test
    void a_refused_call_stays_refused_when_it_cannot_be_recorded() throws Exception {
        breakRecord();
        try {
            assertThat(callWith(WRONG_KEY).status()).isEqualTo(401);
            assertThat(call("POST", PATH, "Bearer " + KEY).status()).isEqualTo(404);
        } finally {
            mendRecord();
        }
    }

    @Test
    void a_day_that_is_known_to_be_full_is_not_counted_again() throws Exception {
        addEntries(99, "unknown", "refused", moment(today, "09:00"));
        callWith(WRONG_KEY);
        database.sql("DELETE FROM app_call").update();

        assertThat(callWith(WRONG_KEY).status()).isEqualTo(401);

        assertThat(entries()).isEmpty();
    }

    @Test
    void a_call_that_asks_for_another_type_still_gets_the_list_that_is_recorded_as_answered() throws Exception {
        api.perform(get(PATH).header("Authorization", "Bearer " + KEY).accept(MediaType.TEXT_XML))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON));

        assertThat(entries()).extracting(Entry::result).containsExactly("answered");
    }

    /** Unlike {@code database}, this one signs in as the app does. */
    @Autowired
    private JdbcClient appLogin;

    @Test
    void the_apps_login_can_neither_change_nor_delete_an_entry() {
        assertThatThrownBy(() -> appLogin.sql("UPDATE app_call SET result = 'answered'").update())
                .hasStackTraceContaining("permission denied");
        assertThatThrownBy(() -> appLogin.sql("DELETE FROM app_call").update())
                .hasStackTraceContaining("permission denied");
    }
}
