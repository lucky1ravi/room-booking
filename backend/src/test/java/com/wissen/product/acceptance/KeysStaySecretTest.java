package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** REQ-5: keep the keys secret. */
@ExtendWith(OutputCaptureExtension.class)
class KeysStaySecretTest extends AppCallApi {

    @Test
    void req_5_a_no_answer_holds_the_key() throws Exception {
        Answer accepted = callWith(KEY);
        Answer refused = callWith(WRONG_KEY);
        Answer elsewhere = call("GET", "/api/apps/other", "Bearer " + KEY);

        assertThat(accepted.status()).isEqualTo(200);
        assertThat(accepted.body() + accepted.headers() + elsewhere.body() + elsewhere.headers())
                .doesNotContain(KEY);
        assertThat(refused.body() + refused.headers()).doesNotContain(KEY).doesNotContain(WRONG_KEY);
    }

    @Test
    void req_5_b_keys_names_and_titles_are_in_no_log_and_not_in_the_call_record(CapturedOutput output)
            throws Exception {
        on(today, roomNamed("Neem"), booker("Quillon Marlowe"), "09:00", "09:30", "Zebra budget talk");
        assertThat(callWith(KEY).status()).as("accepted call").isEqualTo(200);
        assertThat(callWith(WRONG_KEY).status()).as("refused call").isEqualTo(401);
        breakList();
        try {
            assertThat(callWith(KEY).status()).as("failed call").isEqualTo(500);
        } finally {
            mendList();
        }
        breakRecord();
        try {
            assertThat(callWith(KEY).status()).as("call that can't be recorded").isEqualTo(500);
        } finally {
            mendRecord();
        }

        assertThat(output.getAll()).doesNotContain(KEY).doesNotContain(WRONG_KEY)
                .doesNotContain("Quillon Marlowe").doesNotContain("Zebra budget talk");
        assertThat(wholeRecord()).doesNotContain(KEY).doesNotContain(WRONG_KEY)
                .doesNotContain("Quillon Marlowe").doesNotContain("Zebra budget talk");
    }
}
