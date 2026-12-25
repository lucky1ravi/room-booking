package com.wissen.product.account;

import com.wissen.product.web.AppException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;

/** A length, without rules about which signs a password needs (NIST SP 800-63B). */
public final class PasswordRules {

    private static final int SHORTEST = 8;
    // BCrypt reads no further than this.
    private static final int MOST_BYTES = 72;

    private PasswordRules() {
    }

    /** Whether all of it can be checked. */
    public static boolean fits(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length <= MOST_BYTES;
    }

    public static void check(String password) {
        if (password == null
                || password.codePointCount(0, password.length()) < SHORTEST
                || !fits(password)) {
            throw new AppException(HttpStatus.BAD_REQUEST,
                    "Use a password of at least 8 characters and at most 72 bytes.");
        }
    }
}
