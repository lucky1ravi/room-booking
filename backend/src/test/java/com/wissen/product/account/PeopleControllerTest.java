package com.wissen.product.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.wissen.product.auth.SignedInUser;
import com.wissen.product.support.ApiTest;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;

class PeopleControllerTest extends ApiTest {

    private static final Instant NOW = Instant.parse("2030-03-01T04:45:00Z");

    @TestConfiguration
    static class TheTime {

        @Bean
        @Primary
        Clock setClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    private PeopleController people;

    /** A booking of one hour that starts this many minutes from now. */
    private void booking(long room, long person, int minutes) {
        OffsetDateTime start = NOW.plusSeconds(minutes * 60L).atOffset(ZoneOffset.UTC);
        database.sql("""
                        INSERT INTO booking (room_id, user_id, title, starts_at, ends_at)
                        VALUES (:room, :person, 'Plan', :start, :end)
                        """)
                .param("room", room)
                .param("person", person)
                .param("start", start)
                .param("end", start.plusHours(1))
                .update();
    }

    @Test
    void aNewPasswordEndsALockAndASwitchedOffAccountGetsNone() {
        Account boss = person(Role.MANAGER);
        SignedInUser manager = new SignedInUser(boss.id(), Role.MANAGER, boss.passwordVersion());
        Account staff = person(Role.STAFF);
        accounts.recordFailure(staff.id(), 1, NOW.plusSeconds(900)); // locks at once
        accounts.recordFailure(staff.id(), 5, NOW.plusSeconds(900)); // one wrong try counted

        people.setPassword(staff.id(), new PeopleController.NewPassword("banyan-2027"), manager);

        Account after = accounts.byId(staff.id()).orElseThrow();
        assertThat(after.isLocked(NOW)).isFalse();
        assertThat(after.failedSignIns()).isZero();
        assertThat(after.passwordVersion()).isEqualTo(staff.passwordVersion() + 1);

        database.sql("UPDATE app_user SET switched_off_at = now() WHERE id = :id")
                .param("id", staff.id())
                .update();
        assertThatThrownBy(() -> people.setPassword(staff.id(),
                new PeopleController.NewPassword("tulsi-2027"), manager))
                .hasMessageEndingWith("is switched off. No password was saved.")
                .extracting("status")
                .isEqualTo(HttpStatus.CONFLICT);
        assertThat(accounts.byId(staff.id()).orElseThrow().passwordHash()).isEqualTo(after.passwordHash());
    }

    @Test
    void switchingOffCancelsOnlyTheBookingsThatHaveNotStarted() {
        Account boss = person(Role.MANAGER);
        SignedInUser manager = new SignedInUser(boss.id(), Role.MANAGER, boss.passwordVersion());
        long leaver = person(Role.STAFF).id();
        long room = database.sql("INSERT INTO room (name, size) VALUES (:name, 4) RETURNING id")
                .param("name", "Room " + UUID.randomUUID())
                .query(Long.class)
                .single();
        booking(room, leaver, -120); // ended
        booking(room, leaver, 0); // starts now, so it has started
        booking(room, leaver, 60);

        assertThat(people.everyone(manager))
                .filteredOn(person -> person.id() == leaver)
                .singleElement()
                .extracting(PeopleController.Person::futureBookings)
                .isEqualTo(1);
        assertThat(people.switchOff(leaver, new PeopleController.Confirmed(1), manager).message())
                .endsWith("is switched off. 1 booking cancelled.");
        assertThatThrownBy(() -> people.switchOff(leaver, new PeopleController.Confirmed(0), manager))
                .hasMessageEndingWith("is switched off already.");

        assertThat(database.sql("SELECT coalesce(cancel_reason, '-') FROM booking WHERE user_id = :person ORDER BY starts_at")
                .param("person", leaver)
                .query(String.class)
                .list()).containsExactly("-", "-", "account_off");
    }
}
