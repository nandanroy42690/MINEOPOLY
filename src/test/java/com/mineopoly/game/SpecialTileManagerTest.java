package com.mineopoly.game;

import com.mineopoly.board.BoardManager;
import com.mineopoly.board.BoardTileType;
import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.player.MineopolyPlayer;
import com.mineopoly.player.MineopolyPlayerManager;
import com.mineopoly.player.PlayerPosition;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpecialTileManagerTest {
    private BoardManager board;
    private MineopolyPlayerManager players;
    private EconomyManager economy;
    private SpecialTileManager manager;
    private UUID playerId;

    @BeforeEach
    void setUp() {
        board = new BoardManager();
        players = new MineopolyPlayerManager();
        playerId = UUID.randomUUID();
        players.registerPlayer(playerId, "Player");
        economy = new EconomyManager(players, new MineopolySavedData());
        manager = new SpecialTileManager();
    }

    @Test
    void goToJailMovesPlayerToJailWithoutChangingBalance() {
        PlayerPosition position = at(BoardTileType.GO_TO_JAIL);
        int balance = economy.getBalance(playerId).orElseThrow();
        int jailIndex = index(BoardTileType.JAIL);

        var result = manager.resolve(position, board, economy, 100);

        assertEquals(SpecialTileManager.Outcome.SENT_TO_JAIL, result.outcome());
        assertTrue(result.sentToJail());
        assertEquals(jailIndex, position.getPositionIndex());
        assertEquals(balance, economy.getBalance(playerId).orElseThrow());
    }

    @Test
    void jailAndFreeParkingDoNotChangeBalance() {
        int balance = economy.getBalance(playerId).orElseThrow();
        assertEquals(SpecialTileManager.Outcome.VISITING_JAIL,
                manager.resolve(at(BoardTileType.JAIL), board, economy, 100).outcome());
        assertEquals(SpecialTileManager.Outcome.FREE_PARKING,
                manager.resolve(at(BoardTileType.FREE_PARKING), board, economy, 100).outcome());
        assertEquals(balance, economy.getBalance(playerId).orElseThrow());
    }

    @Test
    void taxUsesCallerConfiguredAmount() {
        PlayerPosition position = at(BoardTileType.TAX);
        int balance = economy.getBalance(playerId).orElseThrow();

        var result = manager.resolve(position, board, economy, 125);

        assertEquals(SpecialTileManager.Outcome.TAX_PAID, result.outcome());
        assertEquals(125, result.transaction().amount());
        assertEquals(balance - 125, economy.getBalance(playerId).orElseThrow());
    }

    @Test
    void taxFailureLeavesBalanceUnchanged() {
        PlayerPosition position = at(BoardTileType.TAX);
        players.updateBalance(playerId, 10);

        var result = manager.resolve(position, board, economy, 125);

        assertEquals(SpecialTileManager.Outcome.TAX_PAYMENT_FAILED, result.outcome());
        assertFalse(result.transaction().successful());
        assertEquals(10, economy.getBalance(playerId).orElseThrow());
    }

    @Test
    void unimplementedSpecialTileIsReportedWithoutEffects() {
        PlayerPosition position = at(BoardTileType.CHANCE);
        int balance = economy.getBalance(playerId).orElseThrow();

        var result = manager.resolve(position, board, economy, 100);

        assertEquals(SpecialTileManager.Outcome.NOT_HANDLED, result.outcome());
        assertNull(result.transaction());
        assertEquals(balance, economy.getBalance(playerId).orElseThrow());
    }

    @Test
    void rejectsNonPositiveTaxAmount() {
        PlayerPosition position = at(BoardTileType.TAX);
        assertThrows(IllegalArgumentException.class,
                () -> manager.resolve(position, board, economy, 0));
    }

    private PlayerPosition at(BoardTileType type) {
        PlayerPosition position = new PlayerPosition(playerId);
        position.setPositionIndex(index(type));
        return position;
    }

    private int index(BoardTileType type) {
        return board.getTiles().stream().filter(tile -> tile.type() == type)
                .findFirst().orElseThrow().index();
    }
}
