package com.wissen.product.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.wissen.product.account.Account;
import com.wissen.product.account.PasswordRules;
import com.wissen.product.account.Role;
import com.wissen.product.support.ApiTest;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class SignInTest extends ApiTest {

    private static final AtomicInteger CHECKS = new AtomicInteger();

    private static final List<String> CHECKED = new CopyOnWriteArrayList<>();

    @TestConfiguration
    static class CountedChecks {
        @Bean
        @Primary
        PasswordEncoder counted() {
            PasswordEncoder real = new BCryptPasswordEncoder(12);
            return new PasswordEncoder() {
                @Override
                public String encode(CharSequence password) {
                    return real.encode(password);
                }

                @Override
                public boolean matches(CharSequence password, String hash) {
                    CHECKS.incrementAndGet();
                    CHECKED.add(password.toString());
                    return real.matches(password, hash);
                }
            };
        }
    }

    /** Each test calls from an address of its own, so that the limit counts it alone. */
    private final String caller = UUID.randomUUID().toString();

    private static MockHttpServletRequestBuilder signIn(String email, String password, String forwarded) {
        return post("/api/sign-in").with(csrf())
                .header("X-Forwarded-For", forwarded)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("email", email)
                .param("password", password);
    }

    private ResultActions send(String email, String password) throws Exception {
        return api.perform(signIn(email, password, caller));
    }

    private MockHttpSession signedIn(String email) throws Exception {
        return (MockHttpSession) send(email, PASSWORD)
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
    }

    private String refusal(String email, String password) throws Exception {
        var answer = send(email, password).andExpect(status().isUnauthorized()).andReturn();
        // No session before a successful sign-in.
        assertThat(answer.getRequest().getSession(false)).isNull();
        return JsonPath.read(answer.getResponse().getContentAsString(), "$.detail");
    }

    @Test
    void theFirstManagerSignsInAndOut() throws Exception {
        MockHttpSession session = signedIn(" Manager@Example.com ");
        api.perform(get("/api/me").session(session))
                .andExpect(jsonPath("$.name").value("Office manager"))
                .andExpect(jsonPath("$.role").value("manager"));

        api.perform(post("/api/sign-out").session(session).with(csrf())).andExpect(status().isOk());

        assertThat(session.isInvalid()).isTrue();
        api.perform(get("/api/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void signingInGivesANewSessionNumber() throws Exception {
        MockHttpSession planted = new MockHttpSession();
        String before = planted.getId();

        api.perform(signIn(person(Role.STAFF).email(), PASSWORD, caller).session(planted))
                .andExpect(status().isOk());

        assertThat(planted.getId()).isNotEqualTo(before);
    }

    @Test
    void fiveWrongPasswordsLockTheAccountAndTellNothing() throws Exception {
        Account person = person(Role.STAFF);
        for (int attempt = 0; attempt < 5; attempt++) {
            refusal(person.email(), "a wrong password");
        }

        assertThat(refusal(person.email(), PASSWORD))
                .isEqualTo(refusal("nobody@example.com", PASSWORD))
                .isEqualTo("Email or password is wrong");
    }

    @Test
    void aSuccessfulSignInStartsTheCountAgain() throws Exception {
        Account person = person(Role.STAFF);
        for (int attempt = 0; attempt < 4; attempt++) {
            refusal(person.email(), "a wrong password");
        }

        signedIn(person.email());

        assertThat(accounts.byId(person.id()).orElseThrow().failedSignIns()).isZero();
    }

    @Test
    void everyTryRunsExactlyOnePasswordCheck() throws Exception {
        Account locked = person(Role.STAFF);
        database.sql("UPDATE app_user SET locked_until = now() + interval '1 hour' WHERE id = :id")
                .param("id", locked.id())
                .update();
        Account off = person(Role.STAFF);
        switchOff(off);
        String[][] tries = {
                {locked.email(), PASSWORD},
                {off.email(), PASSWORD},
                {"nobody@example.com", PASSWORD},
                {"nobody\0@example.com", PASSWORD},
                {person(Role.STAFF).email(), "x".repeat(73)},
                {"", ""},
        };
        for (String[] attempt : tries) {
            CHECKS.set(0);
            refusal(attempt[0], attempt[1]);
            assertThat(CHECKS).hasValue(1);
        }
    }

    /** The encoder answers an empty password at once, and BCrypt takes at most 72 bytes. */
    @Test
    void anEmptyOrTooLongPasswordIsStillHashedAndRefused() throws Exception {
        Account person = person(Role.STAFF);
        for (String password : new String[] {"", "x".repeat(73), "é".repeat(37)}) {
            for (String email : new String[] {person.email(), "nobody@example.com"}) {
                CHECKED.clear();
                refusal(email, password);
                assertThat(CHECKED).singleElement().satisfies(checked -> {
                    assertThat(checked).isNotEmpty();
                    assertThat(PasswordRules.fits(checked)).isTrue();
                });
            }
        }
    }

    @Test
    void aNewPasswordOrSwitchingOffEndsTheSession() throws Exception {
        Account first = person(Role.STAFF);
        Account second = person(Role.STAFF);
        MockHttpSession firstSession = signedIn(first.email());
        MockHttpSession secondSession = signedIn(second.email());

        database.sql("UPDATE app_user SET password_version = password_version + 1 WHERE id = :id")
                .param("id", first.id())
                .update();
        switchOff(second);

        api.perform(get("/api/me").session(firstSession)).andExpect(status().isUnauthorized());
        api.perform(get("/api/me").session(secondSession)).andExpect(status().isUnauthorized());
    }

    @Test
    void the31stTryInAMinuteIsRefusedWithoutAPasswordCheck() throws Exception {
        Account person = person(Role.STAFF);
        String viaCloudFront = caller + ", 10.0.0.1";
        for (int attempt = 0; attempt < 30; attempt++) {
            api.perform(signIn("nobody@example.com", PASSWORD, viaCloudFront))
                    .andExpect(status().isUnauthorized());
        }
        CHECKS.set(0);

        // A made-up entry in front, and another CloudFront server, change nothing.
        api.perform(signIn(person.email(), PASSWORD, "made-up, " + caller + ", 10.0.0.2"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.detail").value("Too many tries. Wait a minute."));

        assertThat(CHECKS).hasValue(0);
        api.perform(signIn(person.email(), PASSWORD, "another-" + caller + ", 10.0.0.1"))
                .andExpect(status().isOk());
    }

    @Test
    void aRequestFromAnotherSiteIsRefused() throws Exception {
        api.perform(post("/api/sign-in").contentType(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(status().isForbidden());
    }

    @Test
    void thePageRulesAreSentAndNothingIsKeptByTheBrowser() throws Exception {
        api.perform(get("/api/me").secure(false))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Cache-Control", "no-cache, no-store, max-age=0, must-revalidate"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().exists("Content-Security-Policy"))
                .andExpect(header().exists("Strict-Transport-Security"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"));
    }

    @Test
    void healthSaysOnlyThatTheAppRuns() throws Exception {
        api.perform(get("/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        api.perform(get("/actuator/health")).andExpect(status().isOk());
        api.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
    }

    private void switchOff(Account person) {
        database.sql("UPDATE app_user SET switched_off_at = now() WHERE id = :id")
                .param("id", person.id())
                .update();
    }
}
