package com.wissen.product.config;

import com.wissen.product.apps.AppKey;
import com.wissen.product.apps.AppKeyFilter;
import com.wissen.product.apps.CallRecord;
import com.wissen.product.auth.ActiveAccountFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;

/** Who may call what. Anything that isn't named here is refused. */
@Configuration
public class SecurityConfig {

    private static final String PAGE_RULES =
            "default-src 'self'; img-src 'self' data:; object-src 'none'; "
                    + "frame-ancestors 'none'; base-uri 'self'; form-action 'self'";

    /**
     * Calls from other apps. A key counts here and nowhere else, and a session doesn't count, so
     * there is no session, cookie or anti-forgery token. AppKeyFilter refuses whatever may not pass.
     */
    @Bean
    @Order(1)
    SecurityFilterChain otherApps(HttpSecurity http, AppKey benchTracker, CallRecord calls)
            throws Exception {
        http
                .securityMatcher("/api/apps/**")
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .logout(logout -> logout.disable())
                .addFilterBefore(new AppKeyFilter(benchTracker, calls), AuthorizationFilter.class)
                .authorizeHttpRequests(requests -> requests.anyRequest().permitAll());
        return http.build();
    }

    @Bean
    SecurityFilterChain api(HttpSecurity http, ActiveAccountFilter activeAccount,
            @Value("${server.servlet.session.cookie.secure}") boolean httpsOnly) throws Exception {
        // HTTPS ends before the app, so the app can't tell it from the request.
        CookieCsrfTokenRepository tokens = CookieCsrfTokenRepository.withHttpOnlyFalse();
        tokens.setCookieCustomizer(cookie -> cookie.secure(httpsOnly).sameSite("Strict"));
        http
                .csrf(csrf -> csrf.spa().csrfTokenRepository(tokens))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/api/sign-in").permitAll()
                        .requestMatchers("/api/people/**", "/api/rooms/**").hasRole("MANAGER")
                        .requestMatchers("/api/**").hasAnyRole("MANAGER", "STAFF")
                        .requestMatchers("/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/", "/people", "/rooms", "/my-bookings", "/index.html", "/assets/**", "/favicon.svg").permitAll()
                        .anyRequest().denyAll())
                // Nothing is kept for someone who isn't signed in.
                .requestCache(cache -> cache.disable())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                // Spring Security also sends "Cache-Control: no-store" by itself.
                .headers(headers -> headers
                        .contentSecurityPolicy(policy -> policy.policyDirectives(PAGE_RULES))
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.NO_REFERRER))
                        .httpStrictTransportSecurity(hsts -> hsts.requestMatcher(request -> httpsOnly)))
                .logout(logout -> logout
                        .logoutUrl("/api/sign-out")
                        .deleteCookies("JSESSIONID")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler()))
                .addFilterAfter(activeAccount, SecurityContextHolderFilter.class);
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    /** Signing in is done by SignInService. This stops Spring from making a default user. */
    @Bean
    UserDetailsService noDefaultUser() {
        return new InMemoryUserDetailsManager();
    }
}
