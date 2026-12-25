package com.wissen.product.account;

import com.wissen.product.auth.SignedInUser;
import com.wissen.product.web.AppException;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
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

    /** What the screen gets of an account. Never the hash. */
    record Person(long id, String name, String email, String role, boolean active) {
    }

    record NewPerson(String name, String email, String password) {
    }

    private final AccountRepository accounts;
    private final PasswordEncoder passwords;

    @GetMapping("/api/people")
    List<Person> everyone() {
        return accounts.all().stream().map(PeopleController::person).toList();
    }

    /** A new account is always a staff account. */
    @PostMapping("/api/people")
    Person add(@RequestBody NewPerson wanted, @AuthenticationPrincipal SignedInUser manager) {
        String name = text(wanted.name(), "name", LONGEST_NAME);
        String email = text(wanted.email() == null ? null : wanted.email().toLowerCase(Locale.ROOT),
                "email address", LONGEST_EMAIL);
        PasswordRules.check(wanted.password());
        long id;
        try {
            id = accounts.add(name, email, Role.STAFF, passwords.encode(wanted.password()));
        } catch (DuplicateKeyException taken) {
            throw new AppException(HttpStatus.CONFLICT, "That email address is already used.");
        }
        log.info("Account {} was added by account {}", id, manager.id());
        return new Person(id, name, email, Role.STAFF.value(), true);
    }

    private static String text(String given, String what, int longest) {
        String text = given == null ? "" : given.strip();
        // The database can't take a zero byte.
        if (text.isEmpty() || text.indexOf('\0') >= 0) {
            throw new AppException(HttpStatus.BAD_REQUEST, "Enter the " + what + ".");
        }
        if (text.codePointCount(0, text.length()) > longest) {
            throw new AppException(HttpStatus.BAD_REQUEST,
                    "The " + what + " can have at most " + longest + " characters.");
        }
        return text;
    }

    private static Person person(Account account) {
        return new Person(account.id(), account.name(), account.email(), account.role().value(),
                account.active());
    }
}
