package com.wissen.product.auth;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.wissen.product.web.AppException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class SignInLimitTest {

    private static final Instant START = Instant.parse("2026-01-05T10:00:00Z");

    private Instant now = START;
    private final Clock clock = new Clock() {
        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    };
    private final SignInLimit limit = new SignInLimit(clock);
    private final MockHttpServletRequest request = new MockHttpServletRequest();

    private void at(int second) {
        now = START.plusSeconds(second);
    }

    @Test
    void peopleGetInAgainAMinuteLaterAndRefusedTriesDoNotCount() {
        at(0);
        for (int attempt = 0; attempt < 30; attempt++) {
            limit.count(request);
        }
        at(59);
        for (int attempt = 0; attempt < 40; attempt++) {
            assertThatThrownBy(() -> limit.count(request)).isInstanceOf(AppException.class);
        }
        at(60);
        assertThatCode(() -> limit.count(request)).doesNotThrowAnyException();
    }
}
