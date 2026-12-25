package com.wissen.product.auth;

import com.wissen.product.web.AppException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * At most 30 sign-in tries in any minute from one caller address, right or wrong, because
 * each password check is slow on purpose. The counts are in memory only.
 */
@Component
class SignInLimit {

    private static final int TRIES = 30;
    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final Map<String, Deque<Instant>> tries = new HashMap<>();
    private final Clock clock;

    @Autowired
    SignInLimit() {
        this(Clock.systemUTC());
    }

    SignInLimit(Clock clock) {
        this.clock = clock;
    }

    /** Counts this try, or refuses it. Refused tries don't count. */
    synchronized void count(HttpServletRequest request) {
        Instant now = clock.instant();
        Instant old = now.minus(WINDOW);
        tries.values().removeIf(times -> {
            while (!times.isEmpty() && !times.getFirst().isAfter(old)) {
                times.removeFirst();
            }
            return times.isEmpty();
        });
        Deque<Instant> times = tries.computeIfAbsent(caller(request), address -> new ArrayDeque<>());
        if (times.size() >= TRIES) {
            throw new AppException(HttpStatus.TOO_MANY_REQUESTS, "Too many tries. Wait a minute.");
        }
        times.addLast(now);
    }

    /**
     * CloudFront adds the caller's address to X-Forwarded-For, and the load balancer adds
     * CloudFront's after it. So the second-to-last entry is the caller. Entries before it
     * can be made up.
     */
    private static String caller(HttpServletRequest request) {
        String forwarded = String.join(",",
                Collections.list(request.getHeaders("X-Forwarded-For")));
        if (forwarded.isBlank()) {
            return request.getRemoteAddr();
        }
        String[] entries = forwarded.split(",", -1);
        return entries[Math.max(0, entries.length - 2)].strip();
    }
}
