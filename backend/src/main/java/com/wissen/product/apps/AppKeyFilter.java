package com.wissen.product.apps;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * The only gate to /api/apps/**: without the key 401, and with it only the one call, else 404.
 * Not a bean, so that it runs in that filter chain alone (SecurityConfig).
 */
@RequiredArgsConstructor
public class AppKeyFilter extends OncePerRequestFilter {

    private final AppKey benchTracker;
    private final CallRecord calls;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        List<String> sent = Collections.list(request.getHeaders("Authorization"));
        String path = request.getRequestURI().substring(request.getContextPath().length());
        // The status is set, not sent as an error: an error page would go through the sign-in rules.
        if (sent.size() != 1 || !benchTracker.opens(sent.getFirst())) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            calls.addRefusedUnknown();
        } else if (!"GET".equals(request.getMethod()) || !TodaysBookingsController.PATH.equals(path)) {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            calls.addRefused(CallRecord.BENCH_TRACKER);
        } else {
            chain.doFilter(request, response);
        }
    }
}
