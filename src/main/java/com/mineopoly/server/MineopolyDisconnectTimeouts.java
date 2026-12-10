package com.mineopoly.server;

import com.mineopoly.game.GameSessionManager;
import com.mineopoly.game.GameStatus;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/** Automatically advances a disconnected current player's turn after a grace period. */
public final class MineopolyDisconnectTimeouts {
    private static final Map<MinecraftServer, DisconnectTimeoutTracker> TIMEOUTS = new WeakHashMap<>();

    private MineopolyDisconnectTimeouts() {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(MineopolyDisconnectTimeouts::tick);
    }

    private static void tick(MinecraftServer server) {
        GameSessionManager manager = MineopolyServer.getGameSessionManager(server);
        DisconnectTimeoutTracker timeouts = TIMEOUTS.computeIfAbsent(server, ignored -> new DisconnectTimeoutTracker());
        Set<UUID> trackedSessions = new HashSet<>();

        for (GameSessionManager.SessionView session : manager.getSessions()) {
            UUID currentPlayerId = session.currentPlayerId();
            if (currentPlayerId == null
                    || (session.status() != GameStatus.PAUSED && session.status() != GameStatus.IN_PROGRESS)) {
                continue;
            }

            if (server.getPlayerList().getPlayer(currentPlayerId) != null) {
                timeouts.remove(session.id());
                continue;
            }

            if (session.status() == GameStatus.IN_PROGRESS) {
                var paused = manager.pauseForDisconnect(currentPlayerId);
                if (paused.isEmpty()) continue;
                broadcast(server, paused.get(), "Game paused because the current player is offline. Their turn "
                        + "will be skipped after five minutes if no game action is pending.");
            }

            trackedSessions.add(session.id());
            if (!timeouts.advance(session.id(), currentPlayerId)) continue;

            try {
                GameSessionManager.SessionView updated = manager.skipDisconnectedTurnAutomatically(
                        session.id(), currentPlayerId);
                timeouts.remove(session.id());
                broadcast(server, updated, "The disconnected player's turn timed out and was skipped. "
                        + "The game has resumed.");
            } catch (IllegalStateException exception) {
                if (timeouts.markBlockedNoticeSent(session.id(), currentPlayerId)) {
                    broadcast(server, session, "The disconnected player's turn reached its timeout, but an "
                            + "unresolved game action prevents skipping. Resolve the pending action to continue.");
                }
            }
        }

        timeouts.retainSessions(trackedSessions);
    }

    private static void broadcast(MinecraftServer server, GameSessionManager.SessionView session, String message) {
        Component notice = Component.literal(message);
        for (UUID participantId : session.playerIds()) {
            var player = server.getPlayerList().getPlayer(participantId);
            if (player != null) player.sendSystemMessage(notice);
        }
    }
}
