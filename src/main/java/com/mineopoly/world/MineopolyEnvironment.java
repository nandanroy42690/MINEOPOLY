package com.mineopoly.world;

import com.mineopoly.server.MineopolyServer;
import com.mineopoly.board.BoardTileLabel;
import com.mineopoly.board.BoardWorldGenerator;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

public final class MineopolyEnvironment {
    private static int hudTick;

    private MineopolyEnvironment() {
    }

    public static void register() {

        ServerTickEvents.END_WORLD_TICK.register(
                MineopolyEnvironment::enforceEnvironment
        );
        ServerTickEvents.END_SERVER_TICK.register(MineopolyEnvironment::updateHud);
    }

    private static void updateHud(MinecraftServer server) {
        if (++hudTick % 20 != 0) return;
        var savedData = MineopolyServer.getSavedData(server);
        var gameSessions = MineopolyServer.getGameSessionManager(server);
        announceExpiredAuctions(server, gameSessions.completeExpiredAuctions(System.currentTimeMillis()));
        var boardLevel = server.getLevel(MineopolyDimension.KEY);
        if (boardLevel != null) {
            savedData.getBoardGeneration()
                    .filter(com.mineopoly.data.MineopolySavedData.BoardGeneration::complete)
                    .filter(generation -> generation.dimension().equals(MineopolyDimension.ID.toString()))
                    .ifPresent(generation -> BoardWorldGenerator.refreshPropertySigns(
                            boardLevel,
                            generation,
                            MineopolyServer.getOwnershipManager(server),
                            MineopolyServer.getPlayerManager(server),
                            savedData.getDevelopmentStates()
                    ));
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            var session = gameSessions.getForPlayer(player.getUUID());
            var balance = session.flatMap(view -> gameSessions.getBalance(view.id(), player.getUUID()))
                    .orElseGet(() -> MineopolyServer.getEconomyManager(server)
                            .getBalance(player.getUUID()).orElse(0));
            StringBuilder status = new StringBuilder("Balance: $").append(balance);
            if (!player.level().dimension().equals(MineopolyDimension.KEY)) {
                session.ifPresent(view -> {
                    if (!appendAuctionStatus(status, view, player.getUUID(), server)) {
                        appendTradeResponseStatus(status, view, player.getUUID(), server);
                    }
                });
                if (session.isPresent()) player.displayClientMessage(Component.literal(status.toString()), true);
                continue;
            }
            session.ifPresent(view -> appendSessionHud(status, view, player.getUUID(), server));
            player.displayClientMessage(Component.literal(status.toString()), true);
        }
    }

    private static void appendSessionHud(
            StringBuilder status,
            com.mineopoly.game.GameSessionManager.SessionView session,
            UUID playerId,
            MinecraftServer server
    ) {
        status.append(" | Game ").append(session.status().name().replace('_', ' ')
                .toLowerCase(java.util.Locale.ROOT));
        var rules = MineopolyServer.getGameSessionManager(server).getRules(session.id());
        status.append(" | Rules: ").append(rules.mortgagingAllowed()).append('@')
                .append(rules.auctionsAllowed()).append('@').append(rules.rentWhileInJailAllowed());
        if (session.currentPlayerId() != null) {
            if (session.currentPlayerId().equals(playerId)) {
                status.append(" | Your turn");
            } else {
                String turnName = MineopolyServer.getPlayerManager(server).getPlayer(session.currentPlayerId())
                        .map(com.mineopoly.player.MineopolyPlayer::username)
                        .orElse("another player");
                status.append(" | Turn: ").append(turnName);
            }
        }
        Integer position = session.playerPositions().get(playerId);
        if (position != null) status.append(" | Tile: ").append(position + 1)
                .append(" (").append(BoardTileLabel.forIndex(position)).append(")");
        var manager = MineopolyServer.getGameSessionManager(server);
        var playerManager = MineopolyServer.getPlayerManager(server);
        String pieces = session.playerIds().stream().map(id -> {
            Integer tile = session.playerPositions().get(id);
            var player = playerManager.getPlayer(id);
            if (tile == null || player.isEmpty()) return null;
            return player.get().username() + "@" + tile + "@"
                    + String.format(java.util.Locale.ROOT, "%06X", player.get().color().getRgb() & 0xFFFFFF);
        }).filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.joining(","));
        if (!pieces.isEmpty()) status.append(" | Pieces: ").append(pieces);
        String owned = manager.getOwnedPropertyOwnersByTile(session.id()).entrySet().stream()
                .map(entry -> playerManager.getPlayer(entry.getValue()).map(owner -> entry.getKey() + "@"
                        + String.format(java.util.Locale.ROOT, "%06X", owner.color().getRgb() & 0xFFFFFF)).orElse(null))
                .filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.joining(","));
        if (!owned.isEmpty()) status.append(" | Owned: ").append(owned);
        String builds = manager.getPropertyDevelopmentLevelsByTile(session.id()).entrySet().stream()
                .map(entry -> entry.getKey() + "@" + entry.getValue())
                .collect(java.util.stream.Collectors.joining(","));
        if (!builds.isEmpty()) status.append(" | Builds: ").append(builds);
        String mortgages = manager.getMortgagedPropertyTiles(session.id()).stream().sorted()
                .map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        if (!mortgages.isEmpty()) status.append(" | Mortgages: ").append(mortgages);
        appendPlayerAction(status, session, playerId, server);
        appendTradeResponseStatus(status, session, playerId, server);
    }

    private static void appendPlayerAction(
            StringBuilder status,
            com.mineopoly.game.GameSessionManager.SessionView session,
            UUID playerId,
            MinecraftServer server
    ) {
        var manager = MineopolyServer.getGameSessionManager(server);
        if (appendAuctionStatus(status, session, playerId, server)) return;
        var debt = manager.getPendingDebt(session.id());
        if (debt.isPresent() && debt.get().debtorId().equals(playerId)) {
            status.append(" | Pay your debt or declare bankruptcy");
            return;
        }
        if (session.purchaseOffer().filter(offer -> offer.playerId().equals(playerId)).isPresent()) {
            status.append(" | Buy the property or start an auction");
            return;
        }
        if (session.tradeOffer().filter(offer -> offer.buyerId().equals(playerId)
                || offer.sellerId().equals(playerId)).isPresent()) {
            status.append(session.tradeOffer().orElseThrow().responderId().equals(playerId)
                    ? " | Respond to the trade offer" : " | Trade offer sent; waiting for a reply");
            return;
        }
        if (playerId.equals(session.currentPlayerId())) {
            status.append(session.canRoll() ? " | Roll the dice" : " | Type /mineopoly game endturn");
        }
    }

    private static boolean appendAuctionStatus(
            StringBuilder status,
            com.mineopoly.game.GameSessionManager.SessionView session,
            UUID playerId,
            MinecraftServer server
    ) {
        var manager = MineopolyServer.getGameSessionManager(server);
        var openAuction = manager.getAuctions(session.id()).stream()
                .filter(auction -> auction.status() == com.mineopoly.property.PropertyAuctionManager.Status.OPEN)
                .findFirst();
        if (openAuction.isPresent()) {
            var auction = openAuction.get();
            status.append(" | Auction: ").append(auction.propertyId()).append('@')
                    .append(auction.highBid()).append('@').append(auction.deadlineEpochMillis()).append('@')
                    .append(auction.highBidder() == null ? "" : MineopolyServer.getPlayerManager(server)
                            .getPlayer(auction.highBidder()).map(com.mineopoly.player.MineopolyPlayer::username)
                            .orElse(""));
            return true;
        }
        return false;
    }

    private static void appendTradeResponseStatus(
            StringBuilder status,
            com.mineopoly.game.GameSessionManager.SessionView session,
            UUID playerId,
            MinecraftServer server
    ) {
        session.tradeOffer().filter(offer -> offer.responderId().equals(playerId)
                || offer.sellerId().equals(playerId) || offer.buyerId().equals(playerId)).ifPresent(offer -> {
            UUID proposerId = offer.responderId().equals(offer.sellerId()) ? offer.buyerId() : offer.sellerId();
            String proposer = MineopolyServer.getPlayerManager(server).getPlayer(proposerId)
                    .map(com.mineopoly.player.MineopolyPlayer::username)
                    .orElse("another player");
            status.append(" | Trade: ").append(String.join(",", offer.sellerAssets())).append('~')
                    .append(String.join(",", offer.buyerAssets())).append('@')
                    .append(offer.price()).append('@').append(proposer).append('@')
                    .append(offer.responderId().equals(playerId));
        });
    }

    private static void announceExpiredAuctions(
            MinecraftServer server,
            java.util.List<com.mineopoly.game.GameSessionManager.ExpiredAuction> expiredAuctions
    ) {
        for (var expired : expiredAuctions) {
            var result = expired.result();
            String message;
            if (result.status() == com.mineopoly.property.PropertyAuctionManager.Status.SOLD) {
                String winner = MineopolyServer.getPlayerManager(server).getPlayer(result.winnerId())
                        .map(com.mineopoly.player.MineopolyPlayer::username).orElse("a player");
                message = "Auction ended: " + result.propertyId() + " was won by " + winner
                        + " for $" + result.winningBid() + ".";
            } else if (result.status() == com.mineopoly.property.PropertyAuctionManager.Status.UNSOLD) {
                message = "Auction ended: " + result.propertyId() + " received no bids.";
            } else {
                message = "Auction ended for " + result.propertyId() + ", but settlement failed: "
                        + result.message();
            }
            var notice = Component.literal(message);
            for (UUID playerId : expired.session().playerIds()) {
                ServerPlayer player = server.getPlayerList().getPlayer(playerId);
                if (player != null) player.sendSystemMessage(notice);
            }
            for (UUID playerId : expired.session().spectatorIds()) {
                ServerPlayer player = server.getPlayerList().getPlayer(playerId);
                if (player != null) player.sendSystemMessage(notice);
            }
        }
    }

    private static void enforceEnvironment(ServerLevel level) {

        if (!MineopolyDimension.isMineopoly(level)) {
            return;
        }

        if (level.getDayTime() != 6000L) {
            level.setDayTime(6000L);
        }

        if (level.isRaining() || level.isThundering()) {
            level.setWeatherParameters(
                    Integer.MAX_VALUE,
                    0,
                    false,
                    false
            );
        }
    }
}
