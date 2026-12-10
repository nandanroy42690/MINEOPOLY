package com.mineopoly.server;

import com.mineopoly.game.GameSessionManager;
import com.mineopoly.game.GameStatus;
import com.mineopoly.board.BoardTileLabel;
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
        GameSessionManager manager = MineopolyServer.getGameSessionManager(server);
        var players = MineopolyServer.getPlayerManager(server);
        String heading = "MINEOPOLY | " + session.status()
                + (session.currentPlayerId() == null ? "" : " | turn: "
                        + players.getPlayer(session.currentPlayerId())
                                .map(player -> player.username() + " (" + player.color().name() + ")")
                                .orElse(session.currentPlayerId().toString()))
                + session.purchaseOffer().map(offer -> " | pending purchase: " + offer.propertyId()).orElse("")
                + session.tradeOffer().map(offer -> " | pending trade: " + offer.propertyId()
                        + " for $" + offer.price()).orElse("")
                + manager.getAuctions(session.id()).stream()
                        .filter(auction -> auction.status()
                                == com.mineopoly.property.PropertyAuctionManager.Status.OPEN)
                        .map(auction -> " | auction: " + auction.propertyId() + " high bid $"
                                + auction.highBid()).collect(java.util.stream.Collectors.joining());
        Component snapshotHeading = Component.literal(heading);
        for (UUID participantId : session.playerIds()) {
            var player = server.getPlayerList().getPlayer(participantId);
            if (player != null) sendSnapshot(player, notice, snapshotHeading, session, manager, players);
        }
        for (UUID spectatorId : session.spectatorIds()) {
            var player = server.getPlayerList().getPlayer(spectatorId);
            if (player != null) sendSnapshot(player, notice, snapshotHeading, session, manager, players);
        }
    }

    private static void sendSnapshot(net.minecraft.server.level.ServerPlayer recipient, Component notice,
            Component heading, GameSessionManager.SessionView session, GameSessionManager manager,
            com.mineopoly.player.MineopolyPlayerManager players) {
        recipient.sendSystemMessage(notice);
        recipient.sendSystemMessage(heading);
        for (UUID playerId : session.playerIds()) {
            String name = players.getPlayer(playerId)
                    .map(player -> player.username() + " (" + player.color().name() + ")")
                    .orElse(playerId.toString());
            Integer position = session.playerPositions().get(playerId);
            String row = name + " | balance: $" + manager.getBalance(session.id(), playerId).orElse(0)
                    + (position == null ? "" : " | tile: " + (position + 1)
                            + " (" + BoardTileLabel.forIndex(position) + ")")
                    + (playerId.equals(session.currentPlayerId()) ? "  < TURN" : "");
            recipient.sendSystemMessage(Component.literal(row));
        }
    }
}
