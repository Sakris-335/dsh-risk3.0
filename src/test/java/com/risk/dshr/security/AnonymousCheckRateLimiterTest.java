package com.risk.dshr.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnonymousCheckRateLimiterTest {

    @Test
    void shouldRejectRequestAfterConfiguredLimit() {

        AnonymousCheckRateLimiter limiter =
                new AnonymousCheckRateLimiter(3, 60);

        assertTrue(limiter.isAllowed("192.0.2.10"));
        assertTrue(limiter.isAllowed("192.0.2.10"));
        assertTrue(limiter.isAllowed("192.0.2.10"));

        assertFalse(limiter.isAllowed("192.0.2.10"));
    }

    @Test
    void shouldTrackDifferentClientIpsSeparately() {

        AnonymousCheckRateLimiter limiter =
                new AnonymousCheckRateLimiter(1, 60);

        assertTrue(limiter.isAllowed("192.0.2.10"));
        assertFalse(limiter.isAllowed("192.0.2.10"));

        assertTrue(limiter.isAllowed("192.0.2.11"));
        assertFalse(limiter.isAllowed("192.0.2.11"));
    }
}