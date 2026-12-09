package com.srikar.claims.security;

import com.srikar.claims.exception.AccountLockedException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginAttemptServiceTest {

    /** A clock the test can move forward. */
    static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-11-28T12:00:00Z");

        void advance(Duration d) { now = now.plus(d); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private final MutableClock clock = new MutableClock();
    private final LoginAttemptService service = new LoginAttemptService(5, 15, clock);

    @Test
    void locksAfterMaxFailuresAndUnlocksAfterTheLockPeriod() {
        for (int i = 0; i < 4; i++) {
            service.recordFailure("Admin");
        }
        assertThatCode(() -> service.checkNotLocked("admin")).doesNotThrowAnyException();

        service.recordFailure("admin"); // 5th failure
        assertThatThrownBy(() -> service.checkNotLocked("ADMIN")).isInstanceOf(AccountLockedException.class);

        clock.advance(Duration.ofMinutes(16));
        assertThatCode(() -> service.checkNotLocked("admin")).doesNotThrowAnyException();
    }

    @Test
    void successResetsTheCounter() {
        for (int i = 0; i < 4; i++) {
            service.recordFailure("sam");
        }
        service.recordSuccess("sam");
        service.recordFailure("sam");
        assertThatCode(() -> service.checkNotLocked("sam")).doesNotThrowAnyException();
    }

    @Test
    void oldFailuresOutsideTheWindowDoNotCount() {
        for (int i = 0; i < 4; i++) {
            service.recordFailure("kim");
        }
        clock.advance(Duration.ofMinutes(20));
        service.recordFailure("kim");
        assertThatCode(() -> service.checkNotLocked("kim")).doesNotThrowAnyException();
    }

    @Test
    void accountsAreTrackedIndependently() {
        for (int i = 0; i < 5; i++) {
            service.recordFailure("victim");
        }
        assertThatCode(() -> service.checkNotLocked("someone-else")).doesNotThrowAnyException();
    }
}
