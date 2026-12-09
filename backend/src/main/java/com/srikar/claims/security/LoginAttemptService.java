package com.srikar.claims.security;

import com.srikar.claims.exception.AccountLockedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Brute-force protection: after {@code max-failures} wrong passwords within the lock window,
 * the username is locked for {@code lock-minutes} and login returns HTTP 429.
 *
 * <p>State is in memory, which is correct for a single instance. With several instances behind a
 * load balancer this would move to a shared store such as Redis (see docs/adr/0002).
 */
@Service
public class LoginAttemptService {

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptService.class);

    private final int maxFailures;
    private final Duration lockDuration;
    private final Clock clock;
    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();

    public LoginAttemptService(@Value("${app.security.login.max-failures:5}") int maxFailures,
                               @Value("${app.security.login.lock-minutes:15}") long lockMinutes,
                               Clock clock) {
        this.maxFailures = maxFailures;
        this.lockDuration = Duration.ofMinutes(lockMinutes);
        this.clock = clock;
    }

    public void checkNotLocked(String username) {
        Attempts a = attempts.get(key(username));
        if (a != null && a.lockedUntil != null) {
            if (clock.instant().isBefore(a.lockedUntil)) {
                throw new AccountLockedException();
            }
            attempts.remove(key(username)); // lock expired
        }
    }

    public void recordFailure(String username) {
        Instant now = clock.instant();
        Attempts a = attempts.compute(key(username), (k, existing) -> {
            Attempts next = (existing == null || existing.windowStart.plus(lockDuration).isBefore(now))
                    ? new Attempts(now) : existing;
            next.failures++;
            if (next.failures >= maxFailures && next.lockedUntil == null) {
                next.lockedUntil = now.plus(lockDuration);
            }
            return next;
        });
        log.warn("event=LOGIN_FAILED user={} failures={}", safe(username), a.failures);
        if (a.failures == maxFailures) {
            log.warn("event=ACCOUNT_LOCKED user={} lockedForMinutes={}", safe(username), lockDuration.toMinutes());
        }
    }

    public void recordSuccess(String username) {
        attempts.remove(key(username));
    }

    private static String key(String username) {
        return username == null ? "" : username.trim().toLowerCase();
    }

    private static String safe(String username) {
        String cleaned = key(username).replaceAll("[^a-z0-9._@-]", "");
        return cleaned.length() > 50 ? cleaned.substring(0, 50) : cleaned;
    }

    private static final class Attempts {
        private final Instant windowStart;
        private int failures;
        private Instant lockedUntil;

        private Attempts(Instant windowStart) {
            this.windowStart = windowStart;
        }
    }
}
