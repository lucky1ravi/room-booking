package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** REQ-4: the key that is set now counts, an earlier one doesn't. */
class KeyChangedTest extends AppCallApi {

    @Test
    void req_4_a_the_key_that_is_set_gets_the_list_and_the_old_one_is_refused() throws Exception {
        String old = "made-up-old-key-for-tests-000000003";

        assertThat(callWith(KEY).status()).isEqualTo(200);
        assertThat(callWith(old).status()).isEqualTo(401);
    }
}
