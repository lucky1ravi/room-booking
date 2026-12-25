package com.wissen.product.auth;

import com.wissen.product.account.Account;
import com.wissen.product.account.AccountRepository;
import com.wissen.product.account.PasswordRules;
import com.wissen.product.web.AppException;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** Signing in with email and password. Too many wrong tries lock the account for a while. */
@Slf4j
@Service
public class SignInService {

    private static final int TRIES = 5;
    private static final Duration LOCKED_FOR = Duration.ofMinutes(15);
    private static final String REFUSED = "Email or password is wrong";
    private static final String STAND_IN = "stand-in";

    private final AccountRepository accounts;
    private final PasswordEncoder passwords;
    private final Clock clock = Clock.systemUTC();
    // Checked for unknown addresses too, so that the time taken tells nothing.
    private final String nobody;

    public SignInService(AccountRepository accounts, PasswordEncoder passwords) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.nobody = passwords.encode(UUID.randomUUID().toString());
    }

    /** Every call runs exactly one password check, whatever the outcome. */
    public Account checkPassword(String email, String password) {
        String address = email.strip().toLowerCase(Locale.ROOT);
        // The database can't take a zero byte, and no address has one.
        Optional<Account> found = address.indexOf('\0') < 0
                ? accounts.activeByEmail(address)
                : Optional.empty();
        // No stored password is empty or longer than BCrypt reads. The encoder answers an empty one
        // without hashing, so a stand-in is hashed in place of both, and they are still refused.
        boolean usable = !password.isEmpty() && PasswordRules.fits(password);
        boolean right = passwords.matches(usable ? password : STAND_IN,
                found.map(Account::passwordHash).orElse(nobody)) && usable;
        Account account = found.orElseThrow(() -> refused("an unknown or switched-off account"));
        if (account.isLocked(clock.instant())) {
            throw refused("a locked account " + account.id());
        }
        if (!right) {
            accounts.recordFailure(account.id(), TRIES, clock.instant().plus(LOCKED_FOR));
            throw refused("a wrong password for " + account.id());
        }
        accounts.clearFailures(account.id());
        return account;
    }

    /** The account as it is now, or nothing when it was switched off in the meantime. */
    public Optional<Account> current(long id) {
        return accounts.byId(id).filter(Account::active);
    }

    private AppException refused(String what) {
        log.warn("Sign-in refused: {}", what);
        return new AppException(HttpStatus.UNAUTHORIZED, REFUSED);
    }
}
