package com.wissen.product.booking;

import static org.assertj.core.api.Assertions.assertThat;

import com.wissen.product.account.Role;
import com.wissen.product.auth.SignedInUser;
import com.wissen.product.support.ApiTest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class DayControllerTest extends ApiTest {

    @Test
    void todayIsTheDayInIndiaAlsoWhenItIsStillYesterdayElsewhere() {
        // 19:00 UTC on 25 December is 00:30 on the 26th in India.
        Clock late = Clock.fixed(Instant.parse("2026-12-25T19:00:00Z"), ZoneOffset.UTC);

        DayController.Day today = new DayController(database, late)
                .today(new SignedInUser(0, Role.STAFF, 1));

        assertThat(today.today()).isEqualTo(LocalDate.parse("2026-12-26"));
        assertThat(today.day()).isEqualTo(today.today());
        assertThat(today.lastDay()).isEqualTo(LocalDate.parse("2027-01-09"));
        assertThat(today.now()).isEqualTo("00:30");
        assertThat(today.rooms()).extracting(DayController.Room::name)
                .containsSubsequence("Neem", "Tulsi", "Banyan");
    }
}
