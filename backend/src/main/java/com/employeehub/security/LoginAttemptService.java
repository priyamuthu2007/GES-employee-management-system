package com.employeehub.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Service
public class LoginAttemptService {
    private static final int MAX_TRACKED_KEYS = 10_000;

    private final int maxFailures;
    private final Duration window;
    private final Duration lockout;
    private final Clock clock;
    private final Map<String, AttemptState> attempts = new LinkedHashMap<>();

    @Autowired
    public LoginAttemptService(
            @Value("${app.auth.login-throttle.max-failures:5}") int maxFailures,
            @Value("${app.auth.login-throttle.window-seconds:300}") long windowSeconds,
            @Value("${app.auth.login-throttle.lockout-seconds:900}") long lockoutSeconds) {
        this(maxFailures, Duration.ofSeconds(windowSeconds), Duration.ofSeconds(lockoutSeconds), Clock.systemUTC());
    }

    LoginAttemptService(int maxFailures, Duration window, Duration lockout, Clock clock) {
        if (maxFailures < 1 || window.isZero() || window.isNegative()
                || lockout.isZero() || lockout.isNegative()) {
            throw new IllegalArgumentException("Login throttle limits and durations must be positive.");
        }
        this.maxFailures = maxFailures;
        this.window = window;
        this.lockout = lockout;
        this.clock = clock;
    }

    public synchronized long beginAttempt(String email, String remoteAddress) {
        Instant now = clock.instant();
        pruneExpired(now);
        String key = key(email, remoteAddress);
        AttemptState state = attempts.get(key);
        if (state != null && state.blockedUntil != null && !state.blockedUntil.isAfter(now)) {
            if (state.inFlight == 0) {
                state = new AttemptState(now);
                attempts.put(key, state);
            } else {
                state.blockedUntil = null;
                state.failures = 0;
                state.windowStarted = now;
            }
        } else if (state != null && state.inFlight == 0
                && !state.windowStarted.plus(window).isAfter(now)) {
            state = new AttemptState(now);
            attempts.put(key, state);
        }
        if (state != null && state.blockedUntil != null && state.blockedUntil.isAfter(now)) {
            return Math.max(1, Duration.between(now, state.blockedUntil).toSeconds());
        }
        if (state == null) {
            state = new AttemptState(now);
            attempts.put(key, state);
        }
        if (state.failures + state.inFlight >= maxFailures) return 1;
        state.inFlight++;
        trimToCapacity();
        return 0;
    }

    public synchronized void recordFailure(String email, String remoteAddress) {
        Instant now = clock.instant();
        String key = key(email, remoteAddress);
        AttemptState state = attempts.get(key);
        if (state == null) {
            state = new AttemptState(now);
            attempts.put(key, state);
        }
        if (state.inFlight > 0) state.inFlight--;
        if (state.inFlight == 0 && !state.windowStarted.plus(window).isAfter(now)) {
            state.windowStarted = now;
            state.failures = 0;
            state.blockedUntil = null;
        }
        state.failures++;
        if (state.failures >= maxFailures) state.blockedUntil = now.plus(lockout);
        trimToCapacity();
    }

    public synchronized void recordSuccess(String email, String remoteAddress) {
        String key = key(email, remoteAddress);
        AttemptState state = attempts.get(key);
        if (state == null) return;
        if (state.inFlight > 0) state.inFlight--;
        state.failures = 0;
        state.blockedUntil = null;
        if (state.inFlight == 0) attempts.remove(key);
    }

    private void pruneExpired(Instant now) {
        Iterator<AttemptState> iterator = attempts.values().iterator();
        while (iterator.hasNext()) {
            AttemptState state = iterator.next();
            Instant expiresAt = state.blockedUntil == null
                    ? state.windowStarted.plus(window)
                    : state.blockedUntil;
            if (state.inFlight == 0 && !expiresAt.isAfter(now)) iterator.remove();
        }
    }

    private void trimToCapacity() {
        while (attempts.size() > MAX_TRACKED_KEYS) {
            attempts.remove(attempts.keySet().iterator().next());
        }
    }

    private String key(String email, String remoteAddress) {
        String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        String address = remoteAddress == null ? "" : remoteAddress;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((normalized + "\u0000" + address).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    private static final class AttemptState {
        private Instant windowStarted;
        private int failures;
        private int inFlight;
        private Instant blockedUntil;

        private AttemptState(Instant windowStarted) {
            this.windowStarted = windowStarted;
        }
    }
}
