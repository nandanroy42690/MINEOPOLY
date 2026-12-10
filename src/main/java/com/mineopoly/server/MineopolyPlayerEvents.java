package com.mineopoly.server;

import com.mineopoly.MINEOPOLY;
import com.mineopoly.board.BoardTileLabel;
import com.mineopoly.game.GameSessionManager;
import com.mineopoly.player.MineopolyPlayer;
import com.mineopoly.player.MineopolyPlayerManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

/**
 * Handles Minecraft player connection events for MINEOPOLY.
 */
public final class MineopolyPlayerEvents {

    private MineopolyPlayerEvents() {
    }

    static String disconnectNotice(String playerName) {
        return playerName + " disconnected. MINEOPOLY game paused; host can resume with "
                + "/mineopoly game resume. An offline active turn is skipped automatically after five minutes "
                + "if no game action is pending.";
    }

    static String reconnectNotice(String playerName, boolean gamePaused) {
        return playerName + " reconnected."
                + (gamePaused ? " MINEOPOLY game remains paused; host can resume with /mineopoly game resume." : "");
    }

    public static void registerEvents() {

        ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) -> {

                    var minecraftPlayer = handler.player;

                    MineopolyPlayerManager manager =
                            MineopolyServer.getPlayerManager(server);

                    MineopolyPlayer player = manager.registerPlayer(
                            minecraftPlayer.getUUID(),
                            minecraftPlayer.getName().getString()
                    );

                    MineopolyServer.getSavedData(server).savePlayer(player);

                    MineopolyServer.getGameSessionManager(server)
                            .getForPlayer(minecraftPlayer.getUUID())
                            .ifPresent(session -> {
                                var notice = net.minecraft.network.chat.Component.literal(reconnectNotice(
                                        minecraftPlayer.getName().getString(),
                                        session.status() == com.mineopoly.game.GameStatus.PAUSED));
                                var recipients = new java.util.LinkedHashSet<java.util.UUID>();
                                recipients.addAll(session.playerIds());
                                recipients.addAll(session.spectatorIds());
                                for (var recipientId : recipients) {
                                    var recipient = server.getPlayerList().getPlayer(recipientId);
                                    if (recipient != null) recipient.sendSystemMessage(notice);
                                }
                                broadcastSessionSnapshot(server, session,
                                        MineopolyServer.getPlayerManager(server),
                                        MineopolyServer.getGameSessionManager(server));
                            });

                    MINEOPOLY.LOGGER.info(
                            "Registered MINEOPOLY player: {} | UUID: {} | Color: {}",
                            player.username(),
                            player.playerId(),
                            player.color()
                    );
                }
        );

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            var disconnected = handler.player;
            MineopolyServer.getGameSessionManager(server)
                    .pauseForDisconnect(disconnected.getUUID())
                    .ifPresent(session -> {
                        var notice = net.minecraft.network.chat.Component.literal(
                                disconnectNotice(disconnected.getName().getString()));
                        var recipients = new java.util.LinkedHashSet<java.util.UUID>();
                        recipients.addAll(session.playerIds());
                        recipients.addAll(session.spectatorIds());
                        for (var recipientId : recipients) {
                            var recipient = server.getPlayerList().getPlayer(recipientId);
                            if (recipient != null) recipient.sendSystemMessage(notice);
                        }
                        broadcastSessionSnapshot(server, session,
                                MineopolyServer.getPlayerManager(server),
                                MineopolyServer.getGameSessionManager(server));
                    });
        });
    }

    private static void broadcastSessionSnapshot(
            net.minecraft.server.MinecraftServer server,
            GameSessionManager.SessionView session,
            MineopolyPlayerManager players,
            GameSessionManager sessions
    ) {
        String participants = session.playerIds().stream()
                .map(id -> players.getPlayer(id)
                        .map(player -> player.username() + " (" + player.color().name() + ")")
                        .orElse(id.toString()))
                .collect(java.util.stream.Collectors.joining(", "));
        String summary = "MINEOPOLY reconnect snapshot | game " + session.id()
                + " | " + session.status() + " | players: " + participants
                + (session.currentPlayerId() == null ? "" : " | current turn: "
                        + players.getPlayer(session.currentPlayerId())
                                .map(MineopolyPlayerEvents::playerLabel)
                                .orElse(session.currentPlayerId().toString()))
                + session.purchaseOffer().map(offer -> " | pending purchase: " + offer.propertyId()
                        + " (use /mineopoly game buy or auction)").orElse("")
                + session.tradeOffer().map(offer -> " | pending trade: " + offer.propertyId()
                        + " for " + offer.price() + " coins").orElse("")
                + sessions.getAuctions(session.id()).stream()
                        .filter(auction -> auction.status()
                                == com.mineopoly.property.PropertyAuctionManager.Status.OPEN)
                        .map(auction -> " | open auction: " + auction.propertyId() + " high bid $"
                                + auction.highBid() + (auction.highBidder() == null ? ""
                                        : " by " + players.getPlayer(auction.highBidder())
                                                .map(MineopolyPlayerEvents::playerLabel)
                                                .orElse(auction.highBidder().toString())))
                        .collect(java.util.stream.Collectors.joining());
        var lines = new java.util.ArrayList<net.minecraft.network.chat.Component>();
        lines.add(net.minecraft.network.chat.Component.literal(summary)
                .withStyle(net.minecraft.ChatFormatting.GOLD));
        for (var playerId : session.playerIds()) {
            String name = players.getPlayer(playerId)
                    .map(MineopolyPlayerEvents::playerLabel)
                    .orElse(playerId.toString());
            Integer position = session.playerPositions().get(playerId);
            String row = name + " | balance: $"
                    + sessions.getBalance(session.id(), playerId).orElse(0)
                    + (position == null ? "" : " | tile: " + (position + 1)
                            + " (" + BoardTileLabel.forIndex(position) + ")")
                    + (playerId.equals(session.currentPlayerId()) ? "  < TURN" : "");
            lines.add(net.minecraft.network.chat.Component.literal(row));
        }

        var recipients = new java.util.LinkedHashSet<java.util.UUID>();
        recipients.addAll(session.playerIds());
        recipients.addAll(session.spectatorIds());
        for (var recipientId : recipients) {
            var recipient = server.getPlayerList().getPlayer(recipientId);
            if (recipient != null) lines.forEach(recipient::sendSystemMessage);
        }
    }

    private static String playerLabel(MineopolyPlayer player) {
        return player.username() + " (" + player.color().name() + ")";
    }
}
