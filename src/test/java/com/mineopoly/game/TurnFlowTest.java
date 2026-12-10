package com.mineopoly.game;

import com.mineopoly.board.BoardConfig;
import com.mineopoly.board.BoardManager;
import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.player.MineopolyPlayer;
import com.mineopoly.player.MineopolyPlayerManager;
import com.mineopoly.player.PlayerPosition;
import com.mineopoly.property.PropertyBoardMapping;
import com.mineopoly.property.PropertyRegistry;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TurnFlowTest {
    @Test
    void jailedPlayerGetsThreeDoubleAttemptsThenMustPayBailAfterThirdFailure() {
        UUID active = UUID.randomUUID();
        MineopolyPlayerManager players = new MineopolyPlayerManager();
        players.registerPlayer(active, "Active");
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        BoardManager board = new BoardManager();
        TurnManager turns = new TurnManager(List.of(active));
        PlayerPosition position = new PlayerPosition(active);
        AtomicInteger dieIndex = new AtomicInteger();
        int[] diceValues = {1, 1, 1, 1, 1, 1, 1, 2, 1, 2, 1, 2};
        DiceManager dice = new DiceManager(() -> diceValues[dieIndex.getAndIncrement()]);
        PropertyBoardMapping mapping = PropertyBoardMapping.create(board);

        turns.playTurn(position, dice, new MovementManager(), economy, 200, 100,
                board, mapping, ownership);
        turns.playTurn(position, dice, new MovementManager(), economy, 200, 100,
                board, mapping, ownership);
        var sentToJail = turns.playTurn(position, dice, new MovementManager(), economy,
                200, 100, board, mapping, ownership);
        assertEquals(TurnManager.JailOutcome.SENT_TO_JAIL, sentToJail.jailOutcome());
        assertTrue(turns.isInJail(active));

        players.updateBalance(active, 0);
        var firstAttempt = turns.playTurn(position, dice, new MovementManager(), economy,
                200, 100, board, mapping, ownership);
        var secondAttempt = turns.playTurn(position, dice, new MovementManager(), economy,
                200, 100, board, mapping, ownership);
        var thirdAttempt = turns.playTurn(position, dice, new MovementManager(), economy,
                200, 100, board, mapping, ownership);

        assertEquals(TurnManager.JailOutcome.STAYED, firstAttempt.jailOutcome());
        assertEquals(TurnManager.JailOutcome.STAYED, secondAttempt.jailOutcome());
        assertEquals(TurnManager.JailOutcome.BAIL_DUE, thirdAttempt.jailOutcome());
        assertFalse(thirdAttempt.jailBailTransaction().orElseThrow().successful());
        assertEquals(3, turns.getJailAttempts(active));
        assertThrows(IllegalStateException.class, () -> turns.playTurn(position, dice,
                new MovementManager(), economy, 200, 100, board, mapping, ownership));
        assertEquals(3, TurnManager.restore(turns.snapshot()).getJailAttempts(active));
    }

    @Test
    void jailedPlayerCanRollDoublesToReleaseWithoutReceivingExtraTurn() {
        UUID active = UUID.randomUUID();
        MineopolyPlayerManager players = new MineopolyPlayerManager();
        players.registerPlayer(active, "Active");
        EconomyManager economy = new EconomyManager(players, new MineopolySavedData());
        OwnershipManager ownership = new OwnershipManager(players);
        BoardManager board = new BoardManager();
        TurnManager turns = new TurnManager(List.of(active));
        PlayerPosition position = new PlayerPosition(active);
        AtomicInteger dieIndex = new AtomicInteger();
        int[] diceValues = {1, 1, 1, 1, 1, 1, 2, 2};
        DiceManager dice = new DiceManager(() -> diceValues[dieIndex.getAndIncrement()]);
        PropertyBoardMapping mapping = PropertyBoardMapping.create(board);
        for (int attempt = 0; attempt < 3; attempt++) {
            turns.playTurn(position, dice, new MovementManager(), economy, 200, 100,
                    board, mapping, ownership);
        }

        var result = turns.playTurn(position, dice, new MovementManager(), economy,
                200, 100, board, mapping, ownership);

        assertEquals(TurnManager.JailOutcome.RELEASED_BY_DOUBLES, result.jailOutcome());
        assertFalse(result.extraTurnGranted());
        assertFalse(turns.isInJail(active));
        assertTrue(result.movement().isPresent());
    }

    @Test
    void thirdFailedJailRollPaysBailAndMovesWhenPlayerCanAffordIt() {
        UUID active = UUID.randomUUID();
        MineopolyPlayerManager players = new MineopolyPlayerManager();
        players.registerPlayer(active, "Active");
        EconomyManager economy = new EconomyManager(players, new MineopolySavedData());
        OwnershipManager ownership = new OwnershipManager(players);
        BoardManager board = new BoardManager();
        TurnManager turns = new TurnManager(List.of(active));
        PlayerPosition position = new PlayerPosition(active);
        AtomicInteger dieIndex = new AtomicInteger();
        int[] diceValues = {1, 1, 1, 1, 1, 1, 1, 2, 1, 2, 1, 2};
        DiceManager dice = new DiceManager(() -> diceValues[dieIndex.getAndIncrement()]);
        PropertyBoardMapping mapping = PropertyBoardMapping.create(board);
        for (int attempt = 0; attempt < 3; attempt++) {
            turns.playTurn(position, dice, new MovementManager(), economy, 200, 100,
                    board, mapping, ownership);
        }
        for (int attempt = 0; attempt < 2; attempt++) {
            turns.playTurn(position, dice, new MovementManager(), economy, 200, 100,
                    board, mapping, ownership);
        }

        var thirdAttempt = turns.playTurn(position, dice, new MovementManager(), economy,
                200, 100, board, mapping, ownership);

        assertEquals(TurnManager.JailOutcome.RELEASED_BY_BAIL, thirdAttempt.jailOutcome());
        assertTrue(thirdAttempt.jailBailTransaction().orElseThrow().successful());
        assertFalse(turns.isInJail(active));
        assertFalse(thirdAttempt.extraTurnGranted());
        assertEquals(MineopolyPlayer.STARTING_BALANCE - TurnManager.JAIL_BAIL,
                economy.getBalance(active).orElseThrow());
    }

    @Test
    void fullTurnRollsMovesResolvesRentAndAdvancesOnce() {
        UUID visitor = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        MineopolyPlayerManager players = new MineopolyPlayerManager();
        players.registerPlayer(visitor, "Visitor");
        players.registerPlayer(owner, "Owner");
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        BoardManager board = new BoardManager();
        PropertyBoardMapping mapping = PropertyBoardMapping.create(board);
        String propertyId = mapping.getPropertyForTile(5).id();
        ownership.purchaseProperty(propertyId, owner);
        int rent = PropertyRegistry.getById(propertyId).baseRent();
        TurnManager turns = new TurnManager(List.of(visitor, owner));
        PlayerPosition position = new PlayerPosition(visitor);
        position.setPositionIndex(2);
        AtomicInteger die = new AtomicInteger();
        DiceManager dice = new DiceManager(() -> die.incrementAndGet() == 1 ? 1 : 2);

        TurnManager.TurnResult result = turns.playTurn(position, dice,
                new MovementManager(), economy, 200, 100, board, mapping, ownership);

        assertEquals(visitor, result.playerId());
        assertEquals(3, result.diceRoll().total());
        assertEquals(5, position.getPositionIndex());
        assertEquals(PropertyLandingManager.Outcome.RENT_PAID, result.landing().outcome());
        assertEquals(rent, result.landing().transaction().amount());
        assertEquals(owner, result.nextPlayerId());
        assertEquals(owner, turns.getCurrentPlayerId());
        assertFalse(result.extraTurnGranted());
        assertEquals(MineopolyPlayer.STARTING_BALANCE - rent, economy.getBalance(visitor).orElseThrow());
        assertEquals(MineopolyPlayer.STARTING_BALANCE + rent, economy.getBalance(owner).orElseThrow());
        assertEquals(2, die.get());
    }

    @Test
    void fullTurnPaysGoSalaryAndReportsGoLanding() {
        UUID active = UUID.randomUUID();
        MineopolyPlayerManager players = new MineopolyPlayerManager();
        players.registerPlayer(active, "Active");
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        BoardManager board = new BoardManager();
        PropertyBoardMapping mapping = PropertyBoardMapping.create(board);
        TurnManager turns = new TurnManager(List.of(active));
        PlayerPosition position = new PlayerPosition(active);
        position.setPositionIndex(BoardConfig.PERIMETER_SIZE - 2);

        var result = turns.playTurn(position, new DiceManager(() -> 1),
                new MovementManager(), economy, 200, 100, board, mapping, ownership);

        assertEquals(0, position.getPositionIndex());
        assertTrue(result.movement().orElseThrow().movement().landedOnGo());
        assertTrue(result.movement().orElseThrow().goSalaryTransaction().successful());
        assertEquals(PropertyLandingManager.Outcome.NOT_PROPERTY, result.landing().outcome());
        assertEquals(SpecialTileManager.Outcome.GO,
                result.specialTile().orElseThrow().outcome());
        assertEquals(MineopolyPlayer.STARTING_BALANCE + 200,
                economy.getBalance(active).orElseThrow());
        assertEquals(active, result.nextPlayerId());
    }

    @Test
    void twoDoublesGrantExtraRollsAndThirdSendsPlayerToJail() {
        UUID active = UUID.randomUUID();
        UUID next = UUID.randomUUID();
        MineopolyPlayerManager players = new MineopolyPlayerManager();
        players.registerPlayer(active, "Active");
        players.registerPlayer(next, "Next");
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        BoardManager board = new BoardManager();
        PropertyBoardMapping mapping = PropertyBoardMapping.create(board);
        TurnManager turns = new TurnManager(List.of(active, next));
        PlayerPosition position = new PlayerPosition(active);
        AtomicInteger die = new AtomicInteger();
        int[] values = {2, 2, 3, 3, 4, 4};
        DiceManager dice = new DiceManager(() -> values[die.getAndIncrement()]);

        var first = turns.playTurn(position, dice, new MovementManager(), economy,
                200, 100, board, mapping, ownership);
        assertTrue(first.extraTurnGranted());
        assertEquals(1, first.consecutiveDoubles());
        assertEquals(active, first.nextPlayerId());
        assertEquals(active, turns.getCurrentPlayerId());

        var second = turns.playTurn(position, dice, new MovementManager(), economy,
                200, 100, board, mapping, ownership);
        assertTrue(second.extraTurnGranted());
        assertEquals(2, second.consecutiveDoubles());
        assertEquals(active, second.nextPlayerId());

        var third = turns.playTurn(position, dice, new MovementManager(), economy,
                200, 100, board, mapping, ownership);
        int jailIndex = board.getTiles().stream()
                .filter(tile -> tile.type() == com.mineopoly.board.BoardTileType.JAIL)
                .findFirst().orElseThrow().index();
        assertTrue(third.sentToJail());
        assertFalse(third.extraTurnGranted());
        assertTrue(third.movement().isEmpty());
        assertEquals(jailIndex, position.getPositionIndex());
        assertEquals(0, third.consecutiveDoubles());
        assertEquals(next, third.nextPlayerId());
        assertEquals(next, turns.getCurrentPlayerId());
        assertEquals(6, die.get());
    }

    @Test
    void nonDoubleAfterDoublesEndsTurnAndResetsChain() {
        UUID active = UUID.randomUUID();
        UUID next = UUID.randomUUID();
        MineopolyPlayerManager players = new MineopolyPlayerManager();
        players.registerPlayer(active, "Active");
        players.registerPlayer(next, "Next");
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        BoardManager board = new BoardManager();
        PropertyBoardMapping mapping = PropertyBoardMapping.create(board);
        TurnManager turns = new TurnManager(List.of(active, next));
        PlayerPosition position = new PlayerPosition(active);
        AtomicInteger die = new AtomicInteger();
        int[] values = {2, 2, 1, 2};
        DiceManager dice = new DiceManager(() -> values[die.getAndIncrement()]);

        var first = turns.playTurn(position, dice, new MovementManager(), economy,
                200, 100, board, mapping, ownership);
        assertTrue(first.extraTurnGranted());
        assertEquals(1, turns.getConsecutiveDoubles());

        var second = turns.playTurn(position, dice, new MovementManager(), economy,
                200, 100, board, mapping, ownership);
        assertFalse(second.extraTurnGranted());
        assertEquals(0, turns.getConsecutiveDoubles());
        assertEquals(next, second.nextPlayerId());
        assertEquals(next, turns.getCurrentPlayerId());
    }

    @Test
    void fullTurnResolvesConfiguredTaxAfterMovement() {
        UUID active = UUID.randomUUID();
        MineopolyPlayerManager players = new MineopolyPlayerManager();
        players.registerPlayer(active, "Active");
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        BoardManager board = new BoardManager();
        PropertyBoardMapping mapping = PropertyBoardMapping.create(board);
        int taxIndex = board.getTiles().stream()
                .filter(tile -> tile.type() == com.mineopoly.board.BoardTileType.TAX)
                .findFirst().orElseThrow().index();
        TurnManager turns = new TurnManager(List.of(active));
        PlayerPosition position = new PlayerPosition(active);
        position.setPositionIndex(taxIndex - 2);

        var result = turns.playTurn(position, new DiceManager(() -> 1),
                new MovementManager(), economy, 200, 125, board, mapping, ownership);

        assertEquals(taxIndex, position.getPositionIndex());
        assertEquals(SpecialTileManager.Outcome.TAX_PAID,
                result.specialTile().orElseThrow().outcome());
        assertEquals(125, result.specialTile().orElseThrow().transaction().amount());
        assertEquals(MineopolyPlayer.STARTING_BALANCE - 125,
                economy.getBalance(active).orElseThrow());
    }

    @Test
    void cardThatSendsPlayerToJailCancelsDoublesExtraTurn() {
        UUID active = UUID.randomUUID();
        UUID next = UUID.randomUUID();
        MineopolyPlayerManager players = new MineopolyPlayerManager();
        players.registerPlayer(active, "Active");
        players.registerPlayer(next, "Next");
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        BoardManager board = new BoardManager();
        PropertyBoardMapping mapping = PropertyBoardMapping.create(board);
        int chanceIndex = board.getTiles().stream()
                .filter(tile -> tile.type() == com.mineopoly.board.BoardTileType.CHANCE)
                .findFirst().orElseThrow().index();
        SpecialTileManager tiles = new SpecialTileManager(new ChanceCommunityManager(
                List.of(new ChanceCommunityManager.Card(
                        "Go to Jail", ChanceCommunityManager.Effect.GO_TO_JAIL, 0)),
                List.of(new ChanceCommunityManager.Card(
                        "Village grant", ChanceCommunityManager.Effect.COLLECT, 10))));
        TurnManager turns = new TurnManager(List.of(active, next), tiles);
        PlayerPosition position = new PlayerPosition(active);
        position.setPositionIndex(chanceIndex - 2);

        var result = turns.playTurn(position, new DiceManager(() -> 1),
                new MovementManager(), economy, 200, 100, board, mapping, ownership);

        assertTrue(result.diceRoll().isDoubles());
        assertTrue(result.sentToJail());
        assertFalse(result.extraTurnGranted());
        assertEquals(0, result.consecutiveDoubles());
        assertEquals(next, result.nextPlayerId());
        assertEquals(next, turns.getCurrentPlayerId());
    }

    @Test
    void fullTurnResolvesOwnedTransportRent() {
        UUID visitor = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        MineopolyPlayerManager players = new MineopolyPlayerManager();
        players.registerPlayer(visitor, "Visitor");
        players.registerPlayer(owner, "Owner");
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        BoardManager board = new BoardManager();
        PropertyBoardMapping propertyMapping = PropertyBoardMapping.create(board);
        var specialMapping = com.mineopoly.property.SpecialPropertyBoardMapping.create(board);
        int transportTile = specialMapping.getAllMappings().entrySet().stream()
                .filter(entry -> entry.getValue().id().equals("transport_1"))
                .findFirst().orElseThrow().getKey();
        ownership.purchaseProperty("transport_1", owner);
        TurnManager turns = new TurnManager(List.of(visitor, owner));
        PlayerPosition position = new PlayerPosition(visitor);
        position.setPositionIndex(transportTile - 2);

        var result = turns.playTurn(position, new DiceManager(() -> 1),
                new MovementManager(), economy, 200, 100, board, propertyMapping, ownership);

        assertEquals(transportTile, position.getPositionIndex());
        assertEquals(SpecialPropertyLandingManager.Outcome.RENT_PAID,
                result.specialProperty().outcome());
        assertEquals(25, result.specialProperty().rent());
        assertEquals(MineopolyPlayer.STARTING_BALANCE - 25,
                economy.getBalance(visitor).orElseThrow());
        assertEquals(MineopolyPlayer.STARTING_BALANCE + 25,
                economy.getBalance(owner).orElseThrow());
    }

    @Test
    void netherPortalTeleportsAndResolvesDestinationPropertyRent() {
        UUID visitor = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        MineopolyPlayerManager players = new MineopolyPlayerManager();
        players.registerPlayer(visitor, "Visitor");
        players.registerPlayer(owner, "Owner");
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        BoardManager board = new BoardManager();
        PropertyBoardMapping propertyMapping = PropertyBoardMapping.create(board);
        var specialMapping = com.mineopoly.property.SpecialPropertyBoardMapping.create(board);
        int portalTile = board.getTiles().stream()
                .filter(tile -> tile.type() == com.mineopoly.board.BoardTileType.NETHER_PORTAL)
                .findFirst().orElseThrow().index();
        int destination = propertyMapping.getAllMappings().entrySet().stream()
                .filter(entry -> entry.getValue().id().equals("nether_1"))
                .findFirst().orElseThrow().getKey();
        ownership.purchaseProperty("nether_1", owner);
        TurnManager turns = new TurnManager(List.of(visitor, owner));
        PlayerPosition position = new PlayerPosition(visitor);
        position.setPositionIndex(portalTile - 2);

        var result = turns.playTurn(position, new DiceManager(() -> 1),
                new MovementManager(), economy, 200, 100, board, propertyMapping, ownership);

        assertEquals(portalTile, result.specialTile().orElseThrow().tileIndex());
        assertEquals(destination, position.getPositionIndex());
        assertEquals(PropertyLandingManager.Outcome.RENT_PAID, result.landing().outcome());
        assertEquals(45, result.landing().transaction().amount());
        assertEquals(MineopolyPlayer.STARTING_BALANCE - 45,
                economy.getBalance(visitor).orElseThrow());
    }

    @Test
    void fullTurnUsesPersistentPropertyDevelopmentRent() {
        UUID visitor = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        MineopolyPlayerManager players = new MineopolyPlayerManager();
        players.registerPlayer(visitor, "Visitor");
        players.registerPlayer(owner, "Owner");
        MineopolySavedData saved = new MineopolySavedData();
        EconomyManager economy = new EconomyManager(players, saved);
        OwnershipManager ownership = new OwnershipManager(players, saved);
        ownership.purchaseProperty("desert_1", owner);
        ownership.purchaseProperty("desert_2", owner);
        ownership.purchaseProperty("desert_3", owner);
        var development = new com.mineopoly.property.PropertyDevelopmentManager(ownership, economy);
        development.buildHouse("desert_1", owner);
        development.buildHouse("desert_2", owner);
        BoardManager board = new BoardManager();
        PropertyBoardMapping propertyMapping = PropertyBoardMapping.create(board);
        int desertOneTile = propertyMapping.getAllMappings().entrySet().stream()
                .filter(entry -> entry.getValue().id().equals("desert_1"))
                .findFirst().orElseThrow().getKey();
        TurnManager turns = new TurnManager(List.of(visitor, owner));
        PlayerPosition position = new PlayerPosition(visitor);
        position.setPositionIndex(desertOneTile - 2);

        var result = turns.playTurn(position, new DiceManager(() -> 1),
                new MovementManager(), economy, 200, 100, board, propertyMapping,
                ownership, development);

        assertEquals(desertOneTile, position.getPositionIndex());
        assertEquals(75, result.landing().transaction().amount());
    }

    @Test
    void invalidActivePositionDoesNotRollOrAdvanceTurn() {
        UUID active = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        MineopolyPlayerManager players = new MineopolyPlayerManager();
        players.registerPlayer(active, "Active");
        players.registerPlayer(other, "Other");
        MineopolySavedData saved = new MineopolySavedData();
        AtomicInteger calls = new AtomicInteger();
        TurnManager turns = new TurnManager(List.of(active, other));
        BoardManager board = new BoardManager();

        assertThrows(IllegalArgumentException.class, () -> turns.playTurn(
                new PlayerPosition(other), new DiceManager(calls::incrementAndGet),
                new MovementManager(), new EconomyManager(players, saved), 200, 100,
                board, PropertyBoardMapping.create(board), new OwnershipManager(players, saved)));

        assertEquals(0, calls.get());
        assertEquals(active, turns.getCurrentPlayerId());
    }
}
