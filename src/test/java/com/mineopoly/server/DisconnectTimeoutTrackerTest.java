package com.mineopoly.server;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DisconnectTimeoutTrackerTest {
    private final DisconnectTimeoutTracker tracker = new DisconnectTimeoutTracker();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID playerId = UUID.randomUUID();

    @Test
    void timeoutExpiresOnExactlyTheConfiguredTickAndThenStaysExpired() {
        for (int tick = 1; tick < DisconnectTimeoutTracker.TIMEOUT_TICKS; tick++) {
            assertFalse(tracker.advance(sessionId, playerId), "unexpected expiration at tick " + tick);
        }

        assertTrue(tracker.advance(sessionId, playerId));
        assertTrue(tracker.advance(sessionId, playerId));
    }

    @Test
    void changedCurrentPlayerStartsAFreshTimeout() {
        UUID nextPlayerId = UUID.randomUUID();
        for (int tick = 0; tick < DisconnectTimeoutTracker.TIMEOUT_TICKS; tick++) {
            tracker.advance(sessionId, playerId);
        }
        assertTrue(tracker.markBlockedNoticeSent(sessionId, playerId));

        assertFalse(tracker.advance(sessionId, nextPlayerId));
        assertFalse(tracker.markBlockedNoticeSent(sessionId, playerId));
        for (int tick = 1; tick < DisconnectTimeoutTracker.TIMEOUT_TICKS - 1; tick++) {
            assertFalse(tracker.advance(sessionId, nextPlayerId));
        }
        assertTrue(tracker.advance(sessionId, nextPlayerId));
        assertTrue(tracker.markBlockedNoticeSent(sessionId, nextPlayerId));
    }

    @Test
    void blockedNoticeIsEmittedOnlyOnceForTimedOutPlayer() {
        for (int tick = 0; tick < DisconnectTimeoutTracker.TIMEOUT_TICKS; tick++) {
            tracker.advance(sessionId, playerId);
        }

        assertTrue(tracker.markBlockedNoticeSent(sessionId, playerId));
        assertFalse(tracker.markBlockedNoticeSent(sessionId, playerId));
    }

    @Test
    void removeAndRetainSessionsClearStaleTimeouts() {
        UUID retainedSessionId = UUID.randomUUID();
        UUID removedSessionId = UUID.randomUUID();
        tracker.advance(retainedSessionId, playerId);
        tracker.advance(removedSessionId, playerId);

        tracker.retainSessions(Set.of(retainedSessionId));
        assertFalse(tracker.advance(removedSessionId, playerId));
        tracker.remove(retainedSessionId);
        assertFalse(tracker.advance(retainedSessionId, playerId));
    }
}
