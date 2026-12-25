package com.wissen.product.setup;

import com.wissen.product.account.AccountRepository;
import com.wissen.product.account.PasswordRules;
import com.wissen.product.account.Role;
import com.wissen.product.config.ProductProperties;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Makes the first office manager from the settings, once. There is no default password:
 * without a manager and without these settings, the app doesn't start.
 */
@Slf4j
@Component
@Order(2)
@RequiredArgsConstructor
public class FirstAdmin implements ApplicationRunner {

    private final ProductProperties properties;
    private final AccountRepository accounts;
    private final PasswordEncoder passwords;

    @Override
    public void run(ApplicationArguments arguments) {
        if (accounts.hasManager()) {
            return;
        }
        if (!StringUtils.hasText(properties.firstAdminEmail())
                || !StringUtils.hasText(properties.firstAdminPassword())) {
            throw new IllegalStateException("There is no office manager yet. Set "
                    + "FIRST_ADMIN_EMAIL and FIRST_ADMIN_PASSWORD.");
        }
        PasswordRules.check(properties.firstAdminPassword());
        String email = properties.firstAdminEmail().strip().toLowerCase(Locale.ROOT);
        accounts.add("Office manager", email, Role.MANAGER,
                passwords.encode(properties.firstAdminPassword()));
        log.info("Made the first office manager.");
    }
}
