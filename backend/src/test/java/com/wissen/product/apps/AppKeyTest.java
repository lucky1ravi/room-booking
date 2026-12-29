package com.wissen.product.apps;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AppKeyTest {

    private static final String SHORTEST = "made-up-32-characters-key-000001";

    @Test
    void a_key_of_32_visible_characters_opens_only_as_a_bearer_header() {
        AppKey key = new AppKey(SHORTEST);

        assertThat(key.opens("Bearer " + SHORTEST)).isTrue();
        assertThat(key.opens(SHORTEST)).isFalse();
        assertThat(key.opens("bearer " + SHORTEST)).isFalse();
        assertThat(key.opens("Bearer  " + SHORTEST)).isFalse();
        assertThat(key.opens("Bearer " + SHORTEST + "x")).isFalse();
    }

    @Test
    void a_short_spaced_or_non_ascii_value_counts_as_no_key() {
        for (String value : new String[] {"", "not-set", SHORTEST.substring(1), SHORTEST + " x",
                SHORTEST + "é", SHORTEST + "\t"}) {
            assertThat(new AppKey(value).opens("Bearer " + value)).as("key '%s'", value).isFalse();
        }
    }
}
