package com.wissen.product.acceptance.heldout;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class LocalRunHeldOutTest {

    @Test
    void req_9_b_the_readme_does_not_name_them() throws IOException {
        assertThat(Files.readString(Path.of("..", "README.md")))
                .doesNotContain("APP_SECRET_KEY")
                .doesNotContain("FIRST_COMPANY");
    }
}
