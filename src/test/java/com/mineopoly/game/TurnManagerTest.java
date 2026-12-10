package com.mineopoly.game;

import com.mineopoly.board.BoardConfig;
import com.mineopoly.player.MineopolyPlayer;
import com.mineopoly.player.MineopolyPlayerManager;
import com.mineopoly.player.PlayerPosition;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class TurnManagerTest {

    @Test
    void startsWithFirstRegisteredPlayerAndPreservesRegistrationOrder() {
        MineopolyPlayerManager players = new MineopolyPlayerManager();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        players.registerPlayer(first, "First");
        players.registerPlayer(second, "Second");
        TurnManager turns = new TurnManager(players);
        assertEquals(first, turns.getCurrentPlayerId());
        assertEquals(List.of(first, second), turns.getPlayerOrder());
    }

    @Test
    void advancesInOrderAndWrapsToFirstPlayer() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID third = UUID.randomUUID();
        TurnManager turns = new TurnManager(List.of(first, second, third));
        assertEquals(second, turns.advanceTurn());
        assertEquals(third, turns.advanceTurn());
        assertEquals(first, turns.advanceTurn());
        assertEquals(first, turns.getCurrentPlayerId());
    }

    @Test
    void singlePlayerTurnAdvancesToSamePlayer() {
        UUID only = UUID.randomUUID();
        assertEquals(only, new TurnManager(List.of(only)).advanceTurn());
    }

    @Test
    void eliminationMovesCurrentTurnAndSkipsEliminatedPlayers() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID third = UUID.randomUUID();
        TurnManager turns = new TurnManager(List.of(first, second, third));

        assertEquals(second, turns.eliminatePlayer(first).orElseThrow());
        assertTrue(turns.isEliminated(first));
        assertEquals(List.of(second, third), turns.getActivePlayerIds());
        assertEquals(third, turns.advanceTurn());
        assertEquals(second, turns.advanceTurn());

        assertEquals(second, turns.eliminatePlayer(third).orElseThrow());
        assertEquals(second, turns.advanceTurn());
    }

    @Test
    void eliminatingLastPlayerLeavesNoCurrentPlayer() {
        UUID only = UUID.randomUUID();
        TurnManager turns = new TurnManager(List.of(only));

        assertTrue(turns.eliminatePlayer(only).isEmpty());
        assertTrue(turns.getActivePlayerIds().isEmpty());
        assertThrows(IllegalStateException.class, turns::getCurrentPlayerId);
    }

    @Test
    void cannotEliminatePlayerOutsideTurnOrderOrTwice() {
        UUID only = UUID.randomUUID();
        TurnManager turns = new TurnManager(List.of(only));

        assertTrue(turns.eliminatePlayer(UUID.randomUUID()).isEmpty());
        assertTrue(turns.eliminatePlayer(only).isEmpty());
        assertTrue(turns.eliminatePlayer(only).isEmpty());
    }

    @Test
    void rollsDiceAndMovesTheActivePlayersPosition() {
        UUID active = UUID.randomUUID();
        TurnManager turns = new TurnManager(List.of(active));
        AtomicInteger rolls = new AtomicInteger();
        DiceManager dice = new DiceManager(() -> rolls.incrementAndGet());
        PlayerPosition position = new PlayerPosition(active);

        assertEquals(3, turns.roll(dice).total());
        var movement = turns.moveCurrentPlayer(position, 5, new MovementManager());
        assertEquals(2, rolls.get());
        assertEquals(5, movement.destinationIndex());
        assertEquals(5, position.getPositionIndex());
    }

    @Test
    void movePaysConfiguredSalaryWhenPassingGo() {
        UUID active = UUID.randomUUID();
        MineopolyPlayerManager players = new MineopolyPlayerManager();
        players.registerPlayer(active, "Active");
        TurnManager turns = new TurnManager(List.of(active));
        PlayerPosition position = new PlayerPosition(active);
        position.setPositionIndex(BoardConfig.PERIMETER_SIZE - 2);
        var economy = new com.mineopoly.economy.EconomyManager(players,
                new com.mineopoly.data.MineopolySavedData());

        var result = turns.moveCurrentPlayer(position, 3, new MovementManager(), economy, 200);

        assertTrue(result.movement().passedGo());
        assertEquals(1, result.movement().destinationIndex());
        assertTrue(result.goSalaryTransaction().successful());
        assertEquals(MineopolyPlayer.STARTING_BALANCE + 200,
                players.getBalance(active).orElseThrow());
    }

    @Test
    void movePaysConfiguredSalaryWhenLandingOnGo() {
        UUID active = UUID.randomUUID();
        MineopolyPlayerManager players = new MineopolyPlayerManager();
        players.registerPlayer(active, "Active");
        TurnManager turns = new TurnManager(List.of(active));
        PlayerPosition position = new PlayerPosition(active);
        position.setPositionIndex(BoardConfig.PERIMETER_SIZE - 2);
        var economy = new com.mineopoly.economy.EconomyManager(players,
                new com.mineopoly.data.MineopolySavedData());

        var result = turns.moveCurrentPlayer(position, 2, new MovementManager(), economy, 200);

        assertTrue(result.movement().landedOnGo());
        assertEquals(0, result.movement().destinationIndex());
        assertTrue(result.goSalaryTransaction().successful());
        assertEquals(MineopolyPlayer.STARTING_BALANCE + 200,
                players.getBalance(active).orElseThrow());
    }

    @Test
    void moveDoesNotPaySalaryWithoutCrossingGo() {
        UUID active = UUID.randomUUID();
        MineopolyPlayerManager players = new MineopolyPlayerManager();
        players.registerPlayer(active, "Active");
        TurnManager turns = new TurnManager(List.of(active));
        PlayerPosition position = new PlayerPosition(active);
        var economy = new com.mineopoly.economy.EconomyManager(players,
                new com.mineopoly.data.MineopolySavedData());

        var result = turns.moveCurrentPlayer(position, 2, new MovementManager(), economy, 200);

        assertNull(result.goSalaryTransaction());
        assertEquals(MineopolyPlayer.STARTING_BALANCE,
                players.getBalance(active).orElseThrow());
    }

    @Test
    void rejectsNonPositiveGoSalary() {
        UUID active = UUID.randomUUID();
        TurnManager turns = new TurnManager(List.of(active));
        assertThrows(IllegalArgumentException.class, () -> turns.moveCurrentPlayer(
                new PlayerPosition(active), 1, new MovementManager(), null, 0));
    }
    @Test
    void rejectsMovingAnotherPlayersPosition() {
        UUID active = UUID.randomUUID();
        TurnManager turns = new TurnManager(List.of(active));
        PlayerPosition other = new PlayerPosition(UUID.randomUUID());
        assertThrows(IllegalArgumentException.class,
                () -> turns.moveCurrentPlayer(other, 1, new MovementManager()));
        assertEquals(BoardConfig.START_POSITION_INDEX, other.getPositionIndex());
    }

    @Test
    void rejectsNullPlayerManager() {
        assertThrows(NullPointerException.class, () -> new TurnManager((MineopolyPlayerManager) null));
    }

    @Test
    void rejectsEmptyPlayerList() {
        assertThrows(IllegalArgumentException.class, () -> new TurnManager(List.of()));
    }

    @Test
    void rejectsNullPlayerListAndNullPlayerIds() {
        assertThrows(NullPointerException.class, () -> new TurnManager((List<UUID>) null));
        assertThrows(NullPointerException.class, () -> new TurnManager(java.util.Arrays.asList(UUID.randomUUID(), null)));
    }

    @Test
    void rejectsDuplicatePlayerIds() {
        UUID player = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> new TurnManager(List.of(player, player)));
    }
}
