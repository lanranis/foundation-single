package com.lanran.foundation.user.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;

class LoginSessionsTests {
    private static class MutableClock extends Clock {
        Instant now = Instant.parse("2026-09-30T00:00:00Z");

        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        public Clock withZone(ZoneId zone) {
            return this;
        }

        public Instant instant() {
            return now;
        }
    }

    @Test
    void tokenIsUnpredictableRevocableAndExpires() {
        var clock = new MutableClock();
        var sessions = new LoginSessions(clock);
        var id = UUID.randomUUID();
        var first = sessions.issue(id);
        var second = sessions.issue(id);
        assertNotEquals(first.token(), second.token());
        assertEquals(id, sessions.resolve(first.token()));
        assertNull(sessions.resolve("forged"));
        sessions.revoke(first.token());
        assertNull(sessions.resolve(first.token()));
        clock.now = clock.now.plus(Duration.ofHours(2));
        assertNull(sessions.resolve(second.token()));
    }
}
