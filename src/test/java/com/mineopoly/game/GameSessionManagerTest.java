package com.mineopoly.game;

import com.mineopoly.player.MineopolyPlayerManager;
import com.mineopoly.player.MineopolyPlayer;
import com.mineopoly.board.BoardManager;
import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.property.PropertyBoardMapping;
import com.mineopoly.property.PropertyAuctionManager;
import com.mineopoly.property.PurchasableRegistry;
import com.mineopoly.property.PropertyDevelopmentManager;
import java.util.concurrent.atomic.AtomicInteger;
import com.mojang.serialization.JsonOps;
import java.util.UUID;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GameSessionManagerTest {
    private MineopolyPlayerManager players;
    private GameSessionManager sessions;
    private UUID host;
    private UUID guest;

    @BeforeEach
    void setUp() {
        players = new MineopolyPlayerManager();
        host = UUID.randomUUID();
        guest = UUID.randomUUID();
        players.registerPlayer(host, "Host");
        players.registerPlayer(guest, "Guest");
        sessions = new GameSessionManager(players);
    }

    @Test
    void createJoinStartPauseResumeAndFinishTrackLifecycleAndWinner() {
        var lobby = sessions.create(host);
        assertEquals(GameStatus.WAITING, lobby.status());
        assertEquals(host, lobby.hostId());

        var ready = sessions.join(lobby.id(), guest);
        assertEquals(GameStatus.READY, ready.status());
        assertThrows(IllegalStateException.class, () -> sessions.start(lobby.id(), guest));

        var active = sessions.start(lobby.id(), host);
        assertEquals(GameStatus.IN_PROGRESS, active.status());
        assertEquals(host, active.currentPlayerId());
        assertEquals(GameStatus.PAUSED, sessions.pause(lobby.id(), host).status());
        assertEquals(GameStatus.IN_PROGRESS, sessions.resume(lobby.id(), host).status());

        var finished = sessions.finish(lobby.id(), host, guest);
        assertEquals(GameStatus.FINISHED, finished.status());
        assertEquals(guest, finished.winnerId());
        assertTrue(sessions.getForPlayer(host).isEmpty());
        var nextLobby = sessions.create(host);
        assertTrue(sessions.getForPlayer(host).isPresent());
        assertNotEquals(lobbyId(finished), nextLobby.id());
    }

    @Test
    void disconnectingAnyParticipantPausesTheActiveSession() {
        var lobby = sessions.create(host);
        sessions.join(lobby.id(), guest);
        sessions.start(lobby.id(), host);

        var paused = sessions.pauseForDisconnect(guest).orElseThrow();

        assertEquals(GameStatus.PAUSED, paused.status());
        assertEquals(host, paused.hostId());
        assertTrue(sessions.pauseForDisconnect(host).isEmpty());
        assertTrue(sessions.pauseForDisconnect(UUID.randomUUID()).isEmpty());
        assertEquals(GameStatus.IN_PROGRESS, sessions.resume(lobby.id(), host).status());
    }

    @Test
    void disconnectingHostPromotesRemainingParticipantForRecoveryControls() {
        var lobby = sessions.create(host);
        sessions.join(lobby.id(), guest);
        sessions.start(lobby.id(), host);

        var paused = sessions.pauseForDisconnect(host).orElseThrow();

        assertEquals(GameStatus.PAUSED, paused.status());
        assertEquals(guest, paused.hostId());
        assertEquals(GameStatus.IN_PROGRESS, sessions.resume(lobby.id(), guest).status());
    }

    @Test
    void disconnectPauseSurvivesPersistenceAndCanResume() {
        var saved = new MineopolySavedData();
        players.getPlayers().forEach(saved::savePlayer);
        var economy = new EconomyManager(players, saved);
        var ownership = new OwnershipManager(players, saved);
        var running = new GameSessionManager(players, economy, ownership, saved);
        var lobby = running.create(host);
        running.join(lobby.id(), guest);
        running.start(lobby.id(), host);
        running.pauseForDisconnect(guest);

        var restored = new GameSessionManager(players,
                new EconomyManager(players, saved), new OwnershipManager(players, saved), saved);
        assertEquals(1, restored.restore(saved.getGameSessions()));
        assertEquals(GameStatus.PAUSED, restored.get(lobby.id()).orElseThrow().status());
        assertEquals(GameStatus.IN_PROGRESS, restored.resume(lobby.id(), host).status());
    }

    @Test
    void spectatorsPersistWithoutJoiningTurnOrderOrPausingGamesOnDisconnect() {
        UUID spectator = UUID.randomUUID();
        players.registerPlayer(spectator, "Spectator");
        var saved = new MineopolySavedData();
        players.getPlayers().forEach(saved::savePlayer);
        var economy = new EconomyManager(players, saved);
        var ownership = new OwnershipManager(players, saved);
        var running = new GameSessionManager(players, economy, ownership, saved);
        var lobby = running.create(host);
        running.join(lobby.id(), guest);
        running.start(lobby.id(), host);

        var observed = running.spectate(lobby.id(), spectator);
        assertEquals(List.of(host, guest), observed.playerIds());
        assertEquals(List.of(spectator), observed.spectatorIds());
        assertEquals(host, observed.currentPlayerId());
        assertTrue(running.pauseForDisconnect(spectator).isEmpty());
        assertEquals(GameStatus.IN_PROGRESS, running.get(lobby.id()).orElseThrow().status());

        var restored = new GameSessionManager(players, economy, ownership, saved);
        assertEquals(1, restored.restore(saved.getGameSessions()));
        assertEquals(List.of(spectator), restored.get(lobby.id()).orElseThrow().spectatorIds());
        assertEquals(lobby.id(), restored.getForPlayer(spectator).orElseThrow().id());
        assertEquals(host, restored.get(lobby.id()).orElseThrow().currentPlayerId());

        restored.stopSpectating(lobby.id(), spectator);
        assertTrue(restored.getForPlayer(spectator).isEmpty());
    }

    @Test
    void hostCanSkipPausedDisconnectedTurnWithoutRolling() {
        var lobby = sessions.create(host);
        sessions.join(lobby.id(), guest);
        sessions.start(lobby.id(), host);
        sessions.pauseForDisconnect(host);

        var resumed = sessions.skipDisconnectedTurn(lobby.id(), guest);

        assertEquals(GameStatus.IN_PROGRESS, resumed.status());
        assertEquals(guest, resumed.currentPlayerId());
        assertThrows(IllegalStateException.class,
                () -> sessions.skipDisconnectedTurn(lobby.id(), guest));
    }

    @Test
    void automaticSkipAdvancesExpectedDisconnectedPlayerWithoutRolling() {
        var lobby = sessions.create(host);
        sessions.join(lobby.id(), guest);
        sessions.start(lobby.id(), host);
        sessions.pauseForDisconnect(host);

        var resumed = sessions.skipDisconnectedTurnAutomatically(lobby.id(), host);

        assertEquals(GameStatus.IN_PROGRESS, resumed.status());
        assertEquals(guest, resumed.currentPlayerId());
    }

    @Test
    void automaticSkipRejectsChangedTurn() {
        var lobby = sessions.create(host);
        sessions.join(lobby.id(), guest);
        sessions.start(lobby.id(), host);
        sessions.pauseForDisconnect(host);

        assertThrows(IllegalStateException.class,
                () -> sessions.skipDisconnectedTurnAutomatically(lobby.id(), guest));

        var resumed = sessions.skipDisconnectedTurnAutomatically(lobby.id(), host);
        assertEquals(guest, resumed.currentPlayerId());
    }

    @Test
    void skipIsBlockedWhileAPropertyPurchaseIsPending() {
        var saved = new MineopolySavedData();
        var economy = new EconomyManager(players, saved);
        var ownership = new OwnershipManager(players, saved);
        AtomicInteger die = new AtomicInteger();
        var manager = new GameSessionManager(players, economy, ownership, saved,
                () -> new DiceManager(() -> die.getAndIncrement() == 0 ? 2 : 3));
        var lobby = manager.create(host);
        manager.join(lobby.id(), guest);
        manager.start(lobby.id(), host);
        manager.playTurn(lobby.id(), host);
        manager.pauseForDisconnect(host);

        assertThrows(IllegalStateException.class,
                () -> manager.skipDisconnectedTurnAutomatically(lobby.id(), host));
    }

    @Test
    void skipIsBlockedWhileAPropertyAuctionIsOpen() {
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        AtomicInteger die = new AtomicInteger();
        var manager = new GameSessionManager(players, economy, ownership, saved,
                () -> new DiceManager(() -> die.getAndIncrement() == 0 ? 2 : 3));
        var lobby = manager.create(host);
        manager.join(lobby.id(), guest);
        manager.start(lobby.id(), host);
        manager.playTurn(lobby.id(), host);
        manager.auctionPendingProperty(lobby.id(), host);
        manager.pauseForDisconnect(host);

        assertThrows(IllegalStateException.class,
                () -> manager.skipDisconnectedTurnAutomatically(lobby.id(), host));
    }

    @Test
    void skipIsBlockedWhileATradeOfferIsPending() {
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        ownership.purchaseProperty("plains_1", host);
        var manager = new GameSessionManager(players, economy, ownership, saved);
        var lobby = manager.create(host);
        manager.join(lobby.id(), guest);
        seedSessionOwnership(manager, lobby.id(), ownership);
        manager.start(lobby.id(), host);
        manager.offerTrade(lobby.id(), host, guest, "plains_1", 100);
        manager.pauseForDisconnect(host);

        assertThrows(IllegalStateException.class,
                () -> manager.skipDisconnectedTurnAutomatically(lobby.id(), host));
    }

    @Test
    void skipIsBlockedWhileDebtIsPending() {
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        BoardManager board = new BoardManager();
        String propertyId = PropertyBoardMapping.create(board).getPropertyForTile(5).id();
        ownership.purchaseProperty(propertyId, guest);
        AtomicInteger die = new AtomicInteger();
        var manager = new GameSessionManager(players, economy, ownership, saved,
                () -> new DiceManager(() -> die.getAndIncrement() == 0 ? 2 : 3));
        var lobby = manager.create(host);
        manager.join(lobby.id(), guest);
        seedSessionOwnership(manager, lobby.id(), ownership);
        seedSessionBalance(manager, lobby.id(), host, 0);
        manager.start(lobby.id(), host);
        manager.playTurn(lobby.id(), host);
        manager.pauseForDisconnect(host);

        assertTrue(manager.getPendingDebt(lobby.id()).isPresent());
        assertThrows(IllegalStateException.class,
                () -> manager.skipDisconnectedTurnAutomatically(lobby.id(), host));
    }

    @Test
    void skipRequiresHostAndPausedSession() {
        var lobby = sessions.create(host);
        sessions.join(lobby.id(), guest);
        sessions.start(lobby.id(), host);
        assertThrows(IllegalStateException.class,
                () -> sessions.skipDisconnectedTurn(lobby.id(), host));
        sessions.pauseForDisconnect(guest);
        assertThrows(IllegalStateException.class,
                () -> sessions.skipDisconnectedTurn(lobby.id(), guest));
    }

    @Test
    void separateSessionsCanRunAtTheSameTimeButPlayersCannotDoubleJoin() {
        var first = sessions.create(host);
        sessions.join(first.id(), guest);
        UUID otherHost = UUID.randomUUID();
        players.registerPlayer(otherHost, "OtherHost");
        var second = sessions.create(otherHost);
        assertNotEquals(first.id(), second.id());
        assertThrows(IllegalStateException.class, () -> sessions.join(second.id(), guest));
        assertEquals(2, sessions.getSessions().size());
    }

    @Test
    void sessionBalancesStartIndependentlyAndPersistWithoutChangingGlobalBalance() {
        MineopolySavedData saved = new MineopolySavedData();
        players.getPlayers().forEach(saved::savePlayer);
        EconomyManager globalEconomy = new EconomyManager(players, saved);
        assertTrue(globalEconomy.deposit(host, 500).successful());
        UUID secondHost = UUID.randomUUID();
        players.registerPlayer(secondHost, "SecondHost");
        var manager = new GameSessionManager(players, globalEconomy,
                new OwnershipManager(players), saved);
        var first = manager.create(host);
        manager.join(first.id(), guest);
        var second = manager.create(secondHost);

        assertEquals(MineopolyPlayer.STARTING_BALANCE, manager.getBalance(first.id(), host).orElseThrow());
        assertEquals(MineopolyPlayer.STARTING_BALANCE, manager.getBalance(first.id(), guest).orElseThrow());
        assertEquals(MineopolyPlayer.STARTING_BALANCE, manager.getBalance(second.id(), secondHost).orElseThrow());
        assertEquals(MineopolyPlayer.STARTING_BALANCE + 500, globalEconomy.getBalance(host).orElseThrow());

        var savedFirst = manager.snapshots().stream().filter(value -> value.id().equals(first.id()))
                .findFirst().orElseThrow();
        var customBalance = new GameSessionManager.PlayerBalanceSnapshot(host, 1234);
        var changedBalances = savedFirst.balances().stream()
                .map(balance -> balance.playerId().equals(host) ? customBalance : balance).toList();
        var changedFirst = new GameSessionManager.SessionSnapshot(savedFirst.id(), savedFirst.hostId(),
                savedFirst.status(), savedFirst.playerIds(), savedFirst.spectatorIds(), savedFirst.positions(),
                savedFirst.turnState(), savedFirst.pendingDebt(), savedFirst.pendingPurchase(),
                savedFirst.pendingTrade(), savedFirst.auctions(), savedFirst.ownerships(),
                savedFirst.development(), changedBalances, savedFirst.sessionAssetsPresent());
        var restored = new GameSessionManager(players, globalEconomy, new OwnershipManager(players), saved);
        assertEquals(2, restored.restore(List.of(changedFirst,
                manager.snapshots().stream().filter(value -> value.id().equals(second.id()))
                        .findFirst().orElseThrow())));
        assertEquals(1234, restored.getBalance(first.id(), host).orElseThrow());
        assertEquals(MineopolyPlayer.STARTING_BALANCE, restored.getBalance(second.id(), secondHost).orElseThrow());
        assertEquals(MineopolyPlayer.STARTING_BALANCE + 500, globalEconomy.getBalance(host).orElseThrow());
    }

    private UUID lobbyId(GameSessionManager.SessionView view) {
        return view.id();
    }

    @Test
    void leavingWaitingLobbyTransfersHostAndUpdatesReadiness() {
        var lobby = sessions.create(host);
        sessions.join(lobby.id(), guest);

        var changed = sessions.leave(lobby.id(), host);
        assertEquals(guest, changed.hostId());
        assertEquals(GameStatus.WAITING, changed.status());
        assertEquals(guest, changed.playerIds().get(0));
    }

    @Test
    void leavingActiveGameEliminatesPlayerAndAwardsWinnerToLastPlayer() {
        var lobby = sessions.create(host);
        sessions.join(lobby.id(), guest);
        sessions.start(lobby.id(), host);

        var finished = sessions.leave(lobby.id(), host);
        assertEquals(GameStatus.FINISHED, finished.status());
        assertEquals(guest, finished.winnerId());
        assertEquals(guest, finished.hostId());
        assertTrue(sessions.getForPlayer(guest).isEmpty());
    }

    @Test
    void cancelReleasesEveryParticipantAndHostMayCancelWaitingGame() {
        var lobby = sessions.create(host);
        sessions.join(lobby.id(), guest);

        var cancelled = sessions.cancel(lobby.id(), host);
        assertEquals(GameStatus.CANCELLED, cancelled.status());
        assertTrue(cancelled.playerIds().isEmpty());
        assertTrue(sessions.getForPlayer(host).isEmpty());
        assertTrue(sessions.getForPlayer(guest).isEmpty());
    }

    @Test
    void activeSessionRollResolvesLandingAndWaitsForExplicitEndTurn() {
        MineopolySavedData saved = new MineopolySavedData();
        for (var player : players.getPlayers()) saved.savePlayer(player);
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        BoardManager board = new BoardManager();
        String landingProperty = PropertyBoardMapping.create(board).getPropertyForTile(5).id();
        ownership.purchaseProperty(landingProperty, guest);
        AtomicInteger die = new AtomicInteger();
        GameSessionManager gameplay = new GameSessionManager(players, economy, ownership,
                () -> new DiceManager(() -> die.getAndIncrement() == 0 ? 2 : 3));
        var lobby = gameplay.create(host);
        gameplay.join(lobby.id(), guest);
        seedSessionOwnership(gameplay, lobby.id(), ownership);
        gameplay.start(lobby.id(), host);

        assertThrows(IllegalStateException.class, () -> gameplay.playTurn(lobby.id(), guest));
        var result = gameplay.playTurn(lobby.id(), host);

        assertEquals(5, result.movement().orElseThrow().movement().destinationIndex());
        assertEquals(PropertyLandingManager.Outcome.RENT_PAID, result.landing().outcome());
        assertEquals(host, result.nextPlayerId());
        assertEquals(5, gameplay.getPosition(lobby.id(), host).orElseThrow());
        assertEquals(host, gameplay.get(lobby.id()).orElseThrow().currentPlayerId());
        assertFalse(gameplay.get(lobby.id()).orElseThrow().canRoll());
        assertEquals(MineopolyPlayer.STARTING_BALANCE - result.landing().transaction().amount(),
                gameplay.getBalance(lobby.id(), host).orElseThrow());
        assertEquals(guest, gameplay.endTurn(lobby.id(), host).currentPlayerId());
    }

    @Test
    void interruptedGameRestoresPausedWithPositionsAndCurrentTurn() {
        MineopolySavedData saved = new MineopolySavedData();
        for (var player : players.getPlayers()) saved.savePlayer(player);
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        AtomicInteger die = new AtomicInteger();
        var firstServer = new GameSessionManager(players, economy, ownership, saved,
                () -> new DiceManager(() -> die.getAndIncrement() == 0 ? 2 : 3));
        var lobby = firstServer.create(host);
        firstServer.join(lobby.id(), guest);
        firstServer.start(lobby.id(), host);
        firstServer.playTurn(lobby.id(), host);

        assertEquals(GameStatus.PAUSED, saved.getGameSessions().get(0).status());
        var encoded = MineopolySavedData.CODEC.encodeStart(JsonOps.INSTANCE, saved).getOrThrow();
        MineopolySavedData restoredData = MineopolySavedData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        EconomyManager restoredEconomy = new EconomyManager(players, restoredData);
        OwnershipManager restoredOwnership = new OwnershipManager(players, restoredData);
        restoredData.getOwnerships().forEach(restoredOwnership::restoreOwnership);
        var restartedServer = new GameSessionManager(players, restoredEconomy, restoredOwnership, restoredData,
                () -> new DiceManager(() -> 1));
        assertEquals(1, restartedServer.restore(restoredData.getGameSessions()));
        var restored = restartedServer.get(lobby.id()).orElseThrow();
        assertEquals(GameStatus.PAUSED, restored.status());
        assertEquals(host, restored.currentPlayerId());
        assertFalse(restored.canRoll());
        assertEquals(5, restored.playerPositions().get(host));
        assertEquals(PropertyBoardMapping.create(new BoardManager()).getPropertyForTile(5).id(),
                restored.purchaseOffer().orElseThrow().propertyId());
        assertEquals(lobby.id(), restartedServer.getForPlayer(guest).orElseThrow().id());
        assertThrows(IllegalStateException.class, () -> restartedServer.playTurn(lobby.id(), guest));
        assertEquals(GameStatus.IN_PROGRESS, restartedServer.resume(lobby.id(), host).status());
    }

    @Test
    void unownedPropertyOffersPurchaseAndBlocksTurnsUntilResolved() {
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        AtomicInteger die = new AtomicInteger();
        var manager = new GameSessionManager(players, economy, ownership, saved,
                () -> new DiceManager(() -> die.getAndIncrement() == 0 ? 2 : 3));
        var lobby = manager.create(host);
        manager.join(lobby.id(), guest);
        seedSessionOwnership(manager, lobby.id(), ownership);
        manager.start(lobby.id(), host);
        manager.playTurn(lobby.id(), host);

        String propertyId = manager.getPendingPurchase(lobby.id()).propertyId();
        assertThrows(IllegalStateException.class, () -> manager.playTurn(lobby.id(), guest));
        int price = PurchasableRegistry.getById(propertyId).purchasePrice();
        assertEquals(propertyId, manager.buyPendingProperty(lobby.id(), host).propertyId());
        assertTrue(manager.snapshots().get(0).ownerships().stream()
                .anyMatch(asset -> asset.propertyId().equals(propertyId) && asset.ownerId().equals(host)));
        int purchasedTile = PropertyBoardMapping.create(new BoardManager()).getAllMappings().entrySet()
                .stream().filter(entry -> entry.getValue().id().equals(propertyId))
                .map(java.util.Map.Entry::getKey).findFirst().orElseThrow();
        assertEquals(host, manager.getOwnedPropertyOwnersByTile(lobby.id()).get(purchasedTile));
        UUID otherHost = UUID.randomUUID();
        UUID otherGuest = UUID.randomUUID();
        players.registerPlayer(otherHost, "Other host");
        players.registerPlayer(otherGuest, "Other guest");
        var otherSession = manager.create(otherHost);
        manager.join(otherSession.id(), otherGuest);
        assertTrue(manager.snapshots().stream().filter(snapshot -> snapshot.id().equals(otherSession.id()))
                .findFirst().orElseThrow().ownerships().isEmpty());
        assertTrue(manager.getOwnedPropertyOwnersByTile(otherSession.id()).isEmpty());
        assertEquals(MineopolyPlayer.STARTING_BALANCE - price, manager.getBalance(lobby.id(), host).orElseThrow());
        assertNull(manager.getPendingPurchase(lobby.id()));
    }

    @Test
    void decliningPropertyStartsSessionScopedAuctionAndAwardsWinningBid() {
        UUID spectator = UUID.randomUUID();
        players.registerPlayer(spectator, "Outside");
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        AtomicInteger die = new AtomicInteger();
        var manager = new GameSessionManager(players, economy, ownership, saved,
                () -> new DiceManager(() -> die.getAndIncrement() == 0 ? 2 : 3));
        var lobby = manager.create(host);
        manager.join(lobby.id(), guest);
        seedSessionOwnership(manager, lobby.id(), ownership);
        manager.start(lobby.id(), host);
        manager.playTurn(lobby.id(), host);
        String propertyId = manager.getPendingPurchase(lobby.id()).propertyId();

        var auction = manager.auctionPendingProperty(lobby.id(), host);
        assertEquals(List.of(host, guest), auction.participants());
        assertThrows(IllegalStateException.class,
                () -> manager.placeBid(lobby.id(), spectator, propertyId, 25));
        var bid = manager.placeBid(lobby.id(), guest, propertyId, 75);
        assertEquals(PropertyAuctionManager.BidOutcome.BID_ACCEPTED, bid.outcome());
        var encoded = MineopolySavedData.CODEC.encodeStart(JsonOps.INSTANCE, saved).getOrThrow();
        var decoded = MineopolySavedData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        assertEquals(guest, decoded.getGameSessions().get(0).auctions().get(0).highBidder());
        var result = manager.completeAuction(lobby.id(), host, propertyId);

        assertEquals(PropertyAuctionManager.Status.SOLD, result.status());
        assertEquals(guest, result.winnerId());
        assertTrue(manager.snapshots().get(0).ownerships().stream()
                .anyMatch(asset -> asset.propertyId().equals(propertyId) && asset.ownerId().equals(guest)));
        assertEquals(MineopolyPlayer.STARTING_BALANCE - 75, manager.getBalance(lobby.id(), guest).orElseThrow());
    }

    @Test
    void propertyDevelopmentCommandsUseRulesAndAllowMortgageRedemption() {
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        ownership.purchaseProperty("plains_1", host);
        ownership.purchaseProperty("plains_2", host);
        ownership.purchaseProperty("transport_1", host);
        var manager = new GameSessionManager(players, economy, ownership, saved);
        var lobby = manager.create(host);
        manager.join(lobby.id(), guest);
        seedSessionOwnership(manager, lobby.id(), ownership);
        manager.start(lobby.id(), host);

        assertTrue(manager.buildHouse(lobby.id(), host, "plains_1").successful());
        assertEquals(PropertyDevelopmentManager.Outcome.EVEN_BUILDING_REQUIRED,
                manager.buildHouse(lobby.id(), host, "plains_1").outcome());
        assertTrue(manager.buildHouse(lobby.id(), host, "plains_2").successful());
        assertTrue(manager.mortgageAsset(lobby.id(), host, "transport_1").successful());
        assertTrue(manager.sellBuilding(lobby.id(), host, "plains_1").successful());
        assertTrue(manager.sellBuilding(lobby.id(), host, "plains_2").successful());
        assertTrue(manager.mortgageAsset(lobby.id(), host, "plains_1").successful());
        int mortgagedTile = PropertyBoardMapping.create(new BoardManager()).getAllMappings().entrySet()
                .stream().filter(entry -> entry.getValue().id().equals("plains_1"))
                .map(java.util.Map.Entry::getKey).findFirst().orElseThrow();
        int mortgagedTransportTile = com.mineopoly.property.SpecialPropertyBoardMapping
                .create(new BoardManager()).getAllMappings().entrySet()
                .stream().filter(entry -> entry.getValue().id().equals("transport_1"))
                .map(java.util.Map.Entry::getKey).findFirst().orElseThrow();
        assertTrue(manager.getMortgagedPropertyTiles(lobby.id()).contains(mortgagedTile));
        assertTrue(manager.getMortgagedPropertyTiles(lobby.id()).contains(mortgagedTransportTile));
        assertTrue(manager.unmortgageAsset(lobby.id(), host, "plains_1").successful());
        assertFalse(manager.getMortgagedPropertyTiles(lobby.id()).contains(mortgagedTile));
        assertTrue(manager.unmortgageAsset(lobby.id(), host, "transport_1").successful());
        assertFalse(manager.getMortgagedPropertyTiles(lobby.id()).contains(mortgagedTransportTile));
    }

    @Test
    void hostCanConfigureLobbyRulesAndTheyPersistAcrossRestart() {
        MineopolySavedData saved = new MineopolySavedData();
        players.getPlayers().forEach(saved::savePlayer);
        var manager = new GameSessionManager(players, new EconomyManager(players, saved),
                new OwnershipManager(players, saved), saved);
        var lobby = manager.create(host);
        manager.join(lobby.id(), guest);

        var rules = manager.configureRule(lobby.id(), host, GameRules.Option.MORTGAGING, false);
        rules = manager.configureRule(lobby.id(), host, GameRules.Option.AUCTIONS, false);
        rules = manager.configureRule(lobby.id(), host, GameRules.Option.RENT_WHILE_IN_JAIL, false);
        assertEquals(new GameRules(false, false, false), rules);
        assertThrows(IllegalStateException.class, () -> manager.configureRule(
                lobby.id(), guest, GameRules.Option.AUCTIONS, true));

        var encoded = MineopolySavedData.CODEC.encodeStart(JsonOps.INSTANCE, saved).getOrThrow();
        var restoredData = MineopolySavedData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        var restored = new GameSessionManager(players, new EconomyManager(players, restoredData),
                new OwnershipManager(players, restoredData), restoredData);
        assertEquals(1, restored.restore(restoredData.getGameSessions()));
        assertEquals(new GameRules(false, false, false), restored.getRules(lobby.id()));
        restored.start(lobby.id(), host);
        assertThrows(IllegalStateException.class, () -> restored.configureRule(
                lobby.id(), host, GameRules.Option.AUCTIONS, true));
    }

    @Test
    void disabledMortgageAndAuctionRulesAreEnforcedWithoutDiscardingPurchaseOffer() {
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        ownership.purchaseProperty("transport_1", host);
        AtomicInteger die = new AtomicInteger();
        var manager = new GameSessionManager(players, economy, ownership, saved,
                () -> new DiceManager(() -> die.getAndIncrement() == 0 ? 2 : 3));
        var lobby = manager.create(host);
        manager.join(lobby.id(), guest);
        seedSessionOwnership(manager, lobby.id(), ownership);
        manager.configureRule(lobby.id(), host, GameRules.Option.MORTGAGING, false);
        manager.configureRule(lobby.id(), host, GameRules.Option.AUCTIONS, false);
        manager.start(lobby.id(), host);

        assertThrows(IllegalStateException.class,
                () -> manager.mortgageAsset(lobby.id(), host, "transport_1"));
        manager.playTurn(lobby.id(), host);
        var offer = manager.getPendingPurchase(lobby.id());
        assertNotNull(offer);
        assertThrows(IllegalStateException.class, () -> manager.auctionPendingProperty(lobby.id(), host));
        assertEquals(offer, manager.getPendingPurchase(lobby.id()));
        assertEquals(offer.propertyId(), manager.buyPendingProperty(lobby.id(), host).propertyId());
    }

    @Test
    void disabledJailRentRulePreventsRentCollectionByJailedOwner() {
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        String propertyId = PropertyBoardMapping.create(new BoardManager()).getPropertyForTile(5).id();
        ownership.purchaseProperty(propertyId, host);
        AtomicInteger die = new AtomicInteger();
        int[] values = {2, 2, 3, 3, 4, 4, 2, 3};
        var manager = new GameSessionManager(players, economy, ownership, saved,
                () -> new DiceManager(() -> values[die.getAndIncrement()]));
        var lobby = manager.create(host);
        manager.join(lobby.id(), guest);
        seedSessionOwnership(manager, lobby.id(), ownership);
        manager.configureRule(lobby.id(), host, GameRules.Option.RENT_WHILE_IN_JAIL, false);
        manager.start(lobby.id(), host);

        manager.playTurn(lobby.id(), host);
        if (manager.getPendingPurchase(lobby.id()) != null) {
            manager.buyPendingProperty(lobby.id(), host);
        }
        manager.playTurn(lobby.id(), host);
        var jailed = manager.playTurn(lobby.id(), host);
        assertEquals(TurnManager.JailOutcome.SENT_TO_JAIL, jailed.jailOutcome());
        int ownerBalance = manager.getBalance(lobby.id(), host).orElseThrow();
        int visitorBalance = manager.getBalance(lobby.id(), guest).orElseThrow();
        manager.endTurn(lobby.id(), host);

        var landing = manager.playTurn(lobby.id(), guest).landing();

        assertEquals(PropertyLandingManager.Outcome.OWNER_IN_JAIL, landing.outcome());
        assertEquals(ownerBalance, manager.getBalance(lobby.id(), host).orElseThrow());
        assertEquals(visitorBalance, manager.getBalance(lobby.id(), guest).orElseThrow());
    }

    @Test
    void tradeRequiresBuyerAcceptanceAndPendingOfferSurvivesRestartCodec() {
        MineopolySavedData saved = new MineopolySavedData();
        players.getPlayers().forEach(saved::savePlayer);
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        ownership.purchaseProperty("plains_1", host);
        var manager = new GameSessionManager(players, economy, ownership, saved);
        var lobby = manager.create(host);
        manager.join(lobby.id(), guest);
        seedSessionOwnership(manager, lobby.id(), ownership);
        manager.start(lobby.id(), host);
        manager.offerTrade(lobby.id(), host, guest, "plains_1", 100);

        var encoded = MineopolySavedData.CODEC.encodeStart(JsonOps.INSTANCE, saved).getOrThrow();
        var restoredData = MineopolySavedData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        assertEquals(guest, restoredData.getGameSessions().get(0).pendingTrade().orElseThrow().buyerId());
        OwnershipManager restoredOwnership = new OwnershipManager(players, restoredData);
        restoredData.getOwnerships().forEach(restoredOwnership::restoreOwnership);
        var restoredManager = new GameSessionManager(players,
                new EconomyManager(players, restoredData), restoredOwnership, restoredData);
        assertEquals(1, restoredManager.restore(restoredData.getGameSessions()));
        assertThrows(IllegalStateException.class, () -> restoredManager.acceptTrade(lobby.id(), host));

        var trade = restoredManager.acceptTrade(lobby.id(), guest);
        assertTrue(trade.successful());
        assertTrue(restoredManager.snapshots().get(0).ownerships().stream()
                .anyMatch(asset -> asset.propertyId().equals("plains_1") && asset.ownerId().equals(guest)));
        assertEquals(MineopolyPlayer.STARTING_BALANCE - 100,
                restoredManager.getBalance(lobby.id(), guest).orElseThrow());
    }

    @Test
    void bundleTradeCanBeCounteredAndOnlyTheCurrentResponderCanAccept() {
        var seeded = new OwnershipManager(players);
        seeded.purchaseProperty("plains_1", host);
        seeded.purchaseProperty("transport_1", host);
        seeded.purchaseProperty("utility_1", guest);
        var lobby = sessions.create(host);
        sessions.join(lobby.id(), guest);
        seedSessionOwnership(sessions, lobby.id(), seeded);
        sessions.start(lobby.id(), host);
        var offer = sessions.offerTradeBundle(lobby.id(), host, guest,
                List.of("plains_1", "transport_1"), List.of("utility_1"), 20);
        assertEquals(guest, offer.responderId());

        var counter = sessions.counterTrade(lobby.id(), guest,
                List.of("plains_1"), List.of("utility_1"), 10);
        assertEquals(host, counter.responderId());
        assertThrows(IllegalStateException.class, () -> sessions.acceptTrade(lobby.id(), guest));
        assertTrue(sessions.acceptTrade(lobby.id(), host).successful());
        assertTrue(sessions.snapshots().get(0).ownerships().stream()
                .anyMatch(asset -> asset.propertyId().equals("utility_1") && asset.ownerId().equals(host)));
    }

    @Test
    void unpaidRentBlocksTurnsUntilDebtorRaisesCashAndSettles() {
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        players.updateBalance(host, 0);
        saved.savePlayer(players.getPlayer(host).orElseThrow());
        BoardManager board = new BoardManager();
        String propertyId = PropertyBoardMapping.create(board).getPropertyForTile(5).id();
        ownership.purchaseProperty(propertyId, guest);
        AtomicInteger die = new AtomicInteger();
        var manager = new GameSessionManager(players, economy, ownership, saved,
                () -> new DiceManager(() -> die.getAndIncrement() == 0 ? 2 : 3));
        var lobby = manager.create(host);
        manager.join(lobby.id(), guest);
        seedSessionOwnership(manager, lobby.id(), ownership);
        seedSessionBalance(manager, lobby.id(), host, 0);
        manager.start(lobby.id(), host);

        var turn = manager.playTurn(lobby.id(), host);
        assertEquals(PropertyLandingManager.Outcome.PAYMENT_FAILED, turn.landing().outcome());
        var debt = manager.getPendingDebt(lobby.id()).orElseThrow();
        assertEquals(host, debt.debtorId());
        assertEquals(guest, debt.creditorId());
        var encoded = MineopolySavedData.CODEC.encodeStart(JsonOps.INSTANCE, saved).getOrThrow();
        var decoded = MineopolySavedData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        assertEquals(debt, decoded.getGameSessions().get(0).pendingDebt().orElseThrow());
        assertThrows(IllegalStateException.class, () -> manager.playTurn(lobby.id(), guest));

        seedSessionBalance(manager, lobby.id(), host, debt.amount());
        manager.resume(lobby.id(), host);
        assertTrue(manager.settleDebt(lobby.id(), host).successful());
        assertTrue(manager.getPendingDebt(lobby.id()).isEmpty());
        assertEquals(debt.amount(), manager.getBalance(lobby.id(), guest).orElseThrow()
                - MineopolyPlayer.STARTING_BALANCE);
    }

    @Test
    void pendingRentCanDeclareBankruptcyAndFinishForSoleSurvivor() {
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        players.updateBalance(host, 0);
        saved.savePlayer(players.getPlayer(host).orElseThrow());
        BoardManager board = new BoardManager();
        String propertyId = PropertyBoardMapping.create(board).getPropertyForTile(5).id();
        ownership.purchaseProperty(propertyId, guest);
        AtomicInteger die = new AtomicInteger();
        var manager = new GameSessionManager(players, economy, ownership, saved,
                () -> new DiceManager(() -> die.getAndIncrement() == 0 ? 2 : 3));
        var lobby = manager.create(host);
        manager.join(lobby.id(), guest);
        seedSessionOwnership(manager, lobby.id(), ownership);
        seedSessionBalance(manager, lobby.id(), host, 0);
        manager.start(lobby.id(), host);
        manager.playTurn(lobby.id(), host);

        var result = manager.declareBankruptcy(lobby.id(), host);

        assertTrue(result.successful());
        assertFalse(players.isRegistered(host));
        var finished = manager.get(lobby.id()).orElseThrow();
        assertEquals(GameStatus.FINISHED, finished.status());
        assertEquals(guest, finished.winnerId());
        assertTrue(finished.playerPositions().containsKey(guest));
    }

    @Test
    void anyActivePlayerCanVoluntarilyDeclareBankruptcyOutsideTheirTurn() {
        var lobby = sessions.create(host);
        sessions.join(lobby.id(), guest);
        sessions.start(lobby.id(), host);

        var result = sessions.declareVoluntaryBankruptcy(lobby.id(), guest);

        assertTrue(result.successful());
        assertEquals(host, sessions.get(lobby.id()).orElseThrow().winnerId());
        assertEquals(GameStatus.FINISHED, sessions.get(lobby.id()).orElseThrow().status());
        assertTrue(sessions.getForPlayer(guest).isEmpty());
        assertEquals(List.of(host), sessions.get(lobby.id()).orElseThrow().playerIds());
        assertThrows(IllegalStateException.class,
                () -> sessions.declareVoluntaryBankruptcy(lobby.id(), guest));
    }

    @Test
    void thirdFailedJailAttemptCreatesPersistedBailDebtAndSettlementReleasesPlayer() {
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        AtomicInteger die = new AtomicInteger();
        int[] values = {1, 1, 1, 1, 1, 1, 1, 2, 1, 2, 2, 6, 1, 2, 5, 6, 1, 2};
        var cards = new ChanceCommunityManager(List.of(
                new ChanceCommunityManager.Card("Grant", ChanceCommunityManager.Effect.COLLECT, 1)),
                List.of(new ChanceCommunityManager.Card("Grant", ChanceCommunityManager.Effect.COLLECT, 1)));
        var specialTiles = new SpecialTileManager(cards);
        var manager = new GameSessionManager(players, economy, ownership, saved,
                () -> new DiceManager(() -> values[die.getAndIncrement()]),
                ids -> new TurnManager(ids, specialTiles));
        var lobby = manager.create(host);
        manager.join(lobby.id(), guest);
        manager.start(lobby.id(), host);

        manager.playTurn(lobby.id(), host);
        manager.buyPendingProperty(lobby.id(), host);
        manager.playTurn(lobby.id(), host);
        manager.buyPendingProperty(lobby.id(), host);
        var sentToJail = manager.playTurn(lobby.id(), host);
        assertEquals(TurnManager.JailOutcome.SENT_TO_JAIL, sentToJail.jailOutcome());
        seedSessionBalance(manager, lobby.id(), host, 0);
        manager.resume(lobby.id(), host);

        manager.endTurn(lobby.id(), host);
        manager.playTurn(lobby.id(), guest);
        if (manager.getPendingPurchase(lobby.id()) != null) manager.buyPendingProperty(lobby.id(), guest);
        manager.endTurn(lobby.id(), guest);
        manager.playTurn(lobby.id(), host);
        manager.endTurn(lobby.id(), host);
        manager.playTurn(lobby.id(), guest);
        if (manager.getPendingPurchase(lobby.id()) != null) manager.buyPendingProperty(lobby.id(), guest);
        manager.endTurn(lobby.id(), guest);
        manager.playTurn(lobby.id(), host);
        manager.endTurn(lobby.id(), host);
        manager.playTurn(lobby.id(), guest);
        if (manager.getPendingPurchase(lobby.id()) != null) manager.buyPendingProperty(lobby.id(), guest);
        manager.endTurn(lobby.id(), guest);
        var bailTurn = manager.playTurn(lobby.id(), host);

        assertEquals(TurnManager.JailOutcome.BAIL_DUE, bailTurn.jailOutcome());
        var debt = manager.getPendingDebt(lobby.id()).orElseThrow();
        assertEquals(GameSessionManager.DebtPurpose.JAIL_BAIL, debt.purpose());
        assertEquals(TurnManager.JAIL_BAIL, debt.amount());
        assertEquals(debt, saved.getGameSessions().get(0).pendingDebt().orElseThrow());
        var encoded = MineopolySavedData.CODEC.encodeStart(JsonOps.INSTANCE, saved).getOrThrow();
        var decoded = MineopolySavedData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        assertEquals(3, decoded.getGameSessions().get(0).turnState().orElseThrow()
                .jailedPlayers().stream().filter(state -> state.playerId().equals(host))
                .findFirst().orElseThrow().failedAttempts());
        assertThrows(IllegalStateException.class, () -> manager.playTurn(lobby.id(), guest));

        seedSessionBalance(manager, lobby.id(), host, debt.amount());
        manager.resume(lobby.id(), host);
        assertTrue(manager.settleDebt(lobby.id(), host).successful());
        var restoredTurns = saved.getGameSessions().get(0).turnState().orElseThrow();
        assertFalse(restoredTurns.jailedPlayers().stream().anyMatch(state -> state.playerId().equals(host)));
    }

    private void seedSessionOwnership(GameSessionManager manager, UUID sessionId, OwnershipManager seeded) {
        var snapshot = manager.snapshots().stream().filter(value -> value.id().equals(sessionId))
                .findFirst().orElseThrow();
        var ownerships = seeded.getAllOwnerships().entrySet().stream()
                .map(entry -> new com.mineopoly.ownership.PropertyOwnership(entry.getKey(), entry.getValue()))
                .toList();
        var seededSnapshot = new GameSessionManager.SessionSnapshot(snapshot.id(), snapshot.hostId(),
                snapshot.status(), snapshot.playerIds(), snapshot.spectatorIds(), snapshot.positions(),
                snapshot.turnState(), snapshot.pendingDebt(), snapshot.pendingPurchase(), snapshot.pendingTrade(),
                snapshot.auctions(), ownerships, snapshot.development(), snapshot.balances(),
                snapshot.sessionAssetsPresent());
        manager.restore(List.of(seededSnapshot));
    }

    private void seedSessionBalance(GameSessionManager manager, UUID sessionId, UUID playerId, int balance) {
        var snapshots = manager.snapshots().stream().map(snapshot -> {
            if (!snapshot.id().equals(sessionId)) return snapshot;
            var balances = snapshot.balances().stream().map(savedBalance ->
                    savedBalance.playerId().equals(playerId)
                            ? new GameSessionManager.PlayerBalanceSnapshot(playerId, balance)
                            : savedBalance).toList();
            var updated = new GameSessionManager.SessionSnapshot(snapshot.id(), snapshot.hostId(),
                    snapshot.status(), snapshot.playerIds(), snapshot.spectatorIds(), snapshot.positions(),
                    snapshot.turnState(), snapshot.pendingDebt(), snapshot.pendingPurchase(), snapshot.pendingTrade(),
                    snapshot.auctions(), snapshot.ownerships(), snapshot.development(), balances,
                    snapshot.sessionAssetsPresent());
            return updated;
        }).toList();
        assertEquals(snapshots.size(), manager.restore(snapshots));
    }
}
