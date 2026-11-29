package com.secondcircuit.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

class LoginAttemptFilter extends OncePerRequestFilter {

    private static final Duration WINDOW = Duration.ofMinutes(5);
    private static final int MAX_ATTEMPTS = 30;
    private static final int MAX_ADDRESSES = 4096;
    private static final PathPatternRequestMatcher LOGIN =
            PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/login");
    private final Map<String, Attempts> attempts = new LinkedHashMap<>();

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !LOGIN.matches(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (!allowAttempt(request.getRemoteAddr())) {
            response.setHeader("Retry-After", Long.toString(WINDOW.toSeconds()));
            SecurityConfig.writeError(response, 429, "Too many sign-in attempts. Please try again later.");
            return;
        }
        String email = request.getParameter("email");
        String password = request.getParameter("password");
        if (email == null || email.length() > 254 || password == null
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            SecurityConfig.writeError(response, 401, "The email or password is incorrect.");
            return;
        }
        chain.doFilter(request, response);
    }

    private synchronized boolean allowAttempt(String address) {
        Instant now = Instant.now();
        Attempts current = attempts.get(address);
        if (current == null || !current.expiresAt().isAfter(now)) {
            if (attempts.size() >= MAX_ADDRESSES) {
                attempts.values().removeIf(entry -> !entry.expiresAt().isAfter(now));
                if (attempts.size() >= MAX_ADDRESSES) {
                    var oldest = attempts.keySet().iterator();
                    if (oldest.hasNext()) {
                        oldest.next();
                        oldest.remove();
                    }
                }
            }
            current = new Attempts(0, now.plus(WINDOW));
        }
        if (current.count() >= MAX_ATTEMPTS) {
            return false;
        }
        attempts.put(address, new Attempts(current.count() + 1, current.expiresAt()));
        return true;
    }

    private record Attempts(int count, Instant expiresAt) {
    }
}
