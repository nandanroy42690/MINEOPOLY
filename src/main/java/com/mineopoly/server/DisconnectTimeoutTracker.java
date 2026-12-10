package com.mineopoly.server;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Tracks server-tick deadlines and one-time blocked notices for offline turns. */
final class DisconnectTimeoutTracker {
    static final int TIMEOUT_TICKS = 5 * 60 * 20;

    private final Map<UUID, Timeout> timeouts = new HashMap<>();

    /** Advances the specified session's timer and returns whether its deadline has elapsed. */
    boolean advance(UUID sessionId, UUID playerId) {
        Timeout timeout = timeouts.compute(sessionId, (ignored, existing) ->
                existing == null || !existing.playerId.equals(playerId)
                        ? new Timeout(playerId) : existing);
        if (timeout.elapsedTicks < TIMEOUT_TICKS) timeout.elapsedTicks++;
        return timeout.elapsedTicks >= TIMEOUT_TICKS;
    }

    /** Returns true only for the first blocked notice for this timed-out player. */
    boolean markBlockedNoticeSent(UUID sessionId, UUID playerId) {
        Timeout timeout = timeouts.get(sessionId);
        if (timeout == null || !timeout.playerId.equals(playerId) || timeout.blockedNoticeSent) return false;
        timeout.blockedNoticeSent = true;
        return true;
    }

    void remove(UUID sessionId) {
        timeouts.remove(sessionId);
    }

    void retainSessions(Set<UUID> trackedSessions) {
        timeouts.keySet().retainAll(trackedSessions);
    }

    private static final class Timeout {
        private final UUID playerId;
        private int elapsedTicks;
        private boolean blockedNoticeSent;

        private Timeout(UUID playerId) {
            this.playerId = playerId;
        }
    }
}
