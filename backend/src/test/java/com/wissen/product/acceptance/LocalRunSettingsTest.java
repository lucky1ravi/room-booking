package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** REQ-9: running the app on your own computer doesn't ask for unused settings. */
class LocalRunSettingsTest extends RoomBookingApi {

    /** The test settings still give the app both unused values, as an old settings file would. */
    @Test
    void req_9_c_the_app_starts_with_the_old_settings_still_there() throws Exception {
        assertThat(canSignIn(MANAGER_EMAIL, MANAGER_PASSWORD)).isTrue();
    }

    /** Maven runs the tests in backend/. */
    private static String file(String name) throws IOException {
        return Files.readString(Path.of("..", name));
    }

    /** The settings without which Docker Compose refuses to start: ${NAME:?why} or ${NAME?why}. */
    private static Set<String> required() throws IOException {
        return Pattern.compile("\\$\\{([A-Z_]+):?\\?").matcher(file("compose.yaml")).results()
                .map(found -> found.group(1))
                .collect(Collectors.toSet());
    }

    @Test
    void req_9_a_compose_does_not_require_the_unused_settings() throws IOException {
        assertThat(required()).doesNotContain("APP_SECRET_KEY", "FIRST_COMPANY");
    }

    @Test
    void req_9_b_compose_and_the_example_settings_do_not_name_them() throws IOException {
        for (String name : new String[] {"compose.yaml", ".env.example"}) {
            assertThat(file(name)).as(name).doesNotContain("APP_SECRET_KEY").doesNotContain("FIRST_COMPANY");
        }
    }

    @Test
    void req_9_d_the_database_passwords_are_still_required() throws IOException {
        assertThat(required()).contains("DB_OWNER_PASSWORD", "DB_APP_PASSWORD");
    }
}
