package com.wissen.product.account;

import com.wissen.product.auth.SignedInUser;
import com.wissen.product.web.AppException;
import com.wissen.product.web.Input;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** The people who can sign in. Only the office manager gets here (SecurityConfig). */
@Slf4j
@RestController
@RequiredArgsConstructor
class PeopleController {

    private static final int LONGEST_NAME = 100;
    private static final int LONGEST_EMAIL = 254;

    /** What the screen gets of an account. Never the hash. "self" is the one who asks. */
    record Person(long id, String name, String email, String role, boolean active, int futureBookings,
            boolean self) {
    }

    record NewPerson(String name, String email, String password) {
    }

    record NewPassword(String password) {
    }

    /** What to say on the screen. */
    record PasswordSet(String message) {
    }

    /** How many bookings the manager was shown, and agreed to cancel. */
    record Confirmed(Integer bookings) {
    }

    /** What to say on the screen. */
    record SwitchedOff(String message) {
    }

    private record Found(String name, boolean off) {
    }

    private final AccountRepository accounts;
    private final PasswordEncoder passwords;
    private final JdbcClient database;
    private final Clock clock;

    @GetMapping("/api/people")
    List<Person> everyone(@AuthenticationPrincipal SignedInUser manager) {
        Map<Long, Integer> toCome = database.sql("""
                        SELECT user_id, count(*) AS bookings FROM booking
                        WHERE cancelled_at IS NULL AND starts_at > :now
                        GROUP BY user_id
                        """)
                .param("now", now())
                .query((row, number) -> Map.entry(row.getLong("user_id"), row.getInt("bookings")))
                .list()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        return accounts.all().stream()
                .map(account -> new Person(account.id(), account.name(), account.email(), account.role().value(),
                        account.active(), toCome.getOrDefault(account.id(), 0), account.id() == manager.id()))
                .toList();
    }

    /** A new account is always a staff account. */
    @PostMapping("/api/people")
    Person add(@RequestBody NewPerson wanted, @AuthenticationPrincipal SignedInUser manager) {
        String name = Input.text(wanted.name(), "name", LONGEST_NAME);
        String email = Input.text(wanted.email() == null ? null : wanted.email().toLowerCase(Locale.ROOT),
                "email address", LONGEST_EMAIL);
        PasswordRules.check(wanted.password());
        long id;
        try {
            id = accounts.add(name, email, Role.STAFF, passwords.encode(wanted.password()));
        } catch (DuplicateKeyException taken) {
            throw new AppException(HttpStatus.CONFLICT, "That email address is already used.");
        }
        log.info("Account {} was added by account {}", id, manager.id());
        return new Person(id, name, email, Role.STAFF.value(), true, 0, false);
    }

    /** The person is signed out everywhere, also the manager after setting their own. */
    @PostMapping("/api/people/{id}/password")
    PasswordSet setPassword(@PathVariable long id, @RequestBody NewPassword wanted,
            @AuthenticationPrincipal SignedInUser manager) {
        PasswordRules.check(wanted.password());
        boolean saved = accounts.setPassword(id, passwords.encode(wanted.password()));
        Account person = accounts.byId(id)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "There is no such account."));
        if (!saved) {
            throw new AppException(HttpStatus.CONFLICT,
                    person.name() + " is switched off. No password was saved.");
        }
        log.info("Account {} was given a new password by account {}", id, manager.id());
        return new PasswordSet("New password saved for " + person.name() + ".");
    }

    /**
     * The person is locked, then their bookings to come, in the order of their numbers. Bookings that
     * have started are left as they are.
     */
    @Transactional
    @PostMapping("/api/people/{id}/switch-off")
    SwitchedOff switchOff(@PathVariable long id, @RequestBody Confirmed confirmed,
            @AuthenticationPrincipal SignedInUser manager) {
        if (id == manager.id()) {
            throw new AppException(HttpStatus.CONFLICT, "You can't switch off your own account.");
        }
        Found person = database.sql("""
                        SELECT name, switched_off_at IS NOT NULL AS off FROM app_user
                        WHERE id = :id FOR NO KEY UPDATE
                        """)
                .param("id", id)
                .query((row, number) -> new Found(row.getString("name"), row.getBoolean("off")))
                .optional()
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "There is no such account."));
        if (person.off()) {
            throw new AppException(HttpStatus.CONFLICT, person.name() + " is switched off already.");
        }
        // Read after the lock: the person can't book now.
        OffsetDateTime now = now();
        List<Long> toCome = database.sql("""
                        SELECT id FROM booking
                        WHERE user_id = :person AND cancelled_at IS NULL AND starts_at > :now
                        ORDER BY id
                        FOR NO KEY UPDATE
                        """)
                .param("person", id)
                .param("now", now)
                .query(Long.class)
                .list();
        if (confirmed.bookings() == null || confirmed.bookings() != toCome.size()) {
            throw new AppException(HttpStatus.CONFLICT, "Nothing was changed. " + person.name() + " now has "
                    + bookings(toCome.size()) + " to cancel. Check this and confirm again.");
        }
        for (long booking : toCome) {
            database.sql("UPDATE booking SET cancelled_at = :now, cancel_reason = 'account_off' WHERE id = :id")
                    .param("now", now)
                    .param("id", booking)
                    .update();
        }
        database.sql("UPDATE app_user SET switched_off_at = :now WHERE id = :id")
                .param("now", now)
                .param("id", id)
                .update();
        log.info("Account {} was switched off by account {}", id, manager.id());
        return new SwitchedOff(person.name() + " is switched off. " + bookings(toCome.size()) + " cancelled.");
    }

    private OffsetDateTime now() {
        return clock.instant().atOffset(ZoneOffset.UTC);
    }

    private static String bookings(int count) {
        return count + (count == 1 ? " booking" : " bookings");
    }
}
