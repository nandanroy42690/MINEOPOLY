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
        var gameSessions = MineopolyServer.getGameSessionManager(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.level().dimension().equals(MineopolyDimension.KEY)) continue;
            var session = gameSessions.getForPlayer(player.getUUID());
            var balance = session.flatMap(view -> gameSessions.getBalance(view.id(), player.getUUID()))
                    .orElseGet(() -> MineopolyServer.getEconomyManager(server)
                            .getBalance(player.getUUID()).orElse(0));
            StringBuilder status = new StringBuilder("Balance: $").append(balance);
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
        status.append(" | ").append(session.status());
        if (session.currentPlayerId() != null) {
            String turnName = MineopolyServer.getPlayerManager(server).getPlayer(session.currentPlayerId())
                    .map(com.mineopoly.player.MineopolyPlayer::username)
                    .orElse("Unknown player");
            status.append(" | Turn: ").append(turnName);
        }
        Integer position = session.playerPositions().get(playerId);
        if (position != null) status.append(" | Tile: ").append(position + 1)
                .append(" (").append(BoardTileLabel.forIndex(position)).append(")");
        appendPlayerAction(status, session, playerId, server);
        status.append(" | Pieces: ");
        boolean first = true;
        var players = MineopolyServer.getPlayerManager(server);
        for (UUID sessionPlayerId : session.playerIds()) {
            Integer tile = session.playerPositions().get(sessionPlayerId);
            var participant = players.getPlayer(sessionPlayerId);
            if (tile == null || participant.isEmpty()) continue;
            if (!first) status.append(',');
            first = false;
            var piece = participant.get();
            status.append(piece.username()).append('@').append(tile).append('@')
                    .append(String.format(java.util.Locale.ROOT, "%06X", piece.color().getRgb()));
        }
        status.append(" | Owned: ");
        first = true;
        for (var ownership : gameOwnedTiles(session.id(), server).entrySet()) {
            var owner = players.getPlayer(ownership.getValue());
            if (owner.isEmpty()) continue;
            if (!first) status.append(',');
            first = false;
            status.append(ownership.getKey()).append('@')
                    .append(String.format(java.util.Locale.ROOT, "%06X", owner.get().color().getRgb()));
        }
        status.append(" | Builds: ");
        first = true;
        for (var development : MineopolyServer.getGameSessionManager(server)
                .getPropertyDevelopmentLevelsByTile(session.id()).entrySet()) {
            if (!first) status.append(',');
            first = false;
            status.append(development.getKey()).append('@').append(development.getValue());
        }
        status.append(" | Mortgages: ");
        first = true;
        for (int tile : MineopolyServer.getGameSessionManager(server).getMortgagedPropertyTiles(session.id())) {
            if (!first) status.append(',');
            first = false;
            status.append(tile);
        }
    }

    private static void appendPlayerAction(
            StringBuilder status,
            com.mineopoly.game.GameSessionManager.SessionView session,
            UUID playerId,
            MinecraftServer server
    ) {
        var manager = MineopolyServer.getGameSessionManager(server);
        var debt = manager.getPendingDebt(session.id());
        if (debt.isPresent() && debt.get().debtorId().equals(playerId)) {
            status.append(" | Action: PAY_DEBT");
            return;
        }
        if (session.purchaseOffer().filter(offer -> offer.playerId().equals(playerId)).isPresent()) {
            status.append(" | Action: DECIDE_PROPERTY");
            return;
        }
        if (session.tradeOffer().filter(offer -> offer.buyerId().equals(playerId)
                || offer.sellerId().equals(playerId)).isPresent()) {
            status.append(" | Action: RESPOND_TRADE");
            return;
        }
        if (manager.getAuctions(session.id()).stream().anyMatch(auction ->
                auction.status() == com.mineopoly.property.PropertyAuctionManager.Status.OPEN)) {
            status.append(" | Action: AUCTION_OPEN");
        }
    }

    private static java.util.Map<Integer, UUID> gameOwnedTiles(UUID sessionId, MinecraftServer server) {
        return MineopolyServer.getGameSessionManager(server).getOwnedPropertyOwnersByTile(sessionId);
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
