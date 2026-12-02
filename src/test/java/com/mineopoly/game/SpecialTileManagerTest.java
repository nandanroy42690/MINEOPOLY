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

        var result = manager.resolve(position, board, economy, 200, 100);

        assertEquals(SpecialTileManager.Outcome.SENT_TO_JAIL, result.outcome());
        assertTrue(result.sentToJail());
        assertEquals(jailIndex, position.getPositionIndex());
        assertEquals(balance, economy.getBalance(playerId).orElseThrow());
    }

    @Test
    void jailAndFreeParkingDoNotChangeBalance() {
        int balance = economy.getBalance(playerId).orElseThrow();
        assertEquals(SpecialTileManager.Outcome.VISITING_JAIL,
                manager.resolve(at(BoardTileType.JAIL), board, economy, 200, 100).outcome());
        assertEquals(SpecialTileManager.Outcome.FREE_PARKING,
                manager.resolve(at(BoardTileType.FREE_PARKING), board, economy, 200, 100).outcome());
        assertEquals(balance, economy.getBalance(playerId).orElseThrow());
    }

    @Test
    void taxUsesCallerConfiguredAmount() {
        PlayerPosition position = at(BoardTileType.TAX);
        int balance = economy.getBalance(playerId).orElseThrow();

        var result = manager.resolve(position, board, economy, 200, 125);

        assertEquals(SpecialTileManager.Outcome.TAX_PAID, result.outcome());
        assertEquals(125, result.transaction().amount());
        assertEquals(balance - 125, economy.getBalance(playerId).orElseThrow());
    }

    @Test
    void taxFailureLeavesBalanceUnchanged() {
        PlayerPosition position = at(BoardTileType.TAX);
        players.updateBalance(playerId, 10);

        var result = manager.resolve(position, board, economy, 200, 125);

        assertEquals(SpecialTileManager.Outcome.TAX_PAYMENT_FAILED, result.outcome());
        assertFalse(result.transaction().successful());
        assertEquals(10, economy.getBalance(playerId).orElseThrow());
    }

    @Test
    void minecraftSpecificTileIsReportedWithoutEffects() {
        PlayerPosition position = at(BoardTileType.MOB_ENCOUNTER);
        int balance = economy.getBalance(playerId).orElseThrow();

        var result = manager.resolve(position, board, economy, 200, 100);

        assertEquals(SpecialTileManager.Outcome.NOT_HANDLED, result.outcome());
        assertNull(result.transaction());
        assertEquals(balance, economy.getBalance(playerId).orElseThrow());
    }

    @Test
    void chanceCardCanApplyMinecraftThemedCollection() {
        SpecialTileManager cardManager = new SpecialTileManager(
                new ChanceCommunityManager(
                        java.util.List.of(new ChanceCommunityManager.Card(
                                "Emerald cache", ChanceCommunityManager.Effect.COLLECT, 60)),
                        java.util.List.of(new ChanceCommunityManager.Card(
                                "Village arrest", ChanceCommunityManager.Effect.GO_TO_JAIL, 0))));
        PlayerPosition position = at(BoardTileType.CHANCE);
        int balance = economy.getBalance(playerId).orElseThrow();

        var result = cardManager.resolve(position, board, economy, 200, 100);

        assertEquals(SpecialTileManager.Outcome.CARD_DRAWN, result.outcome());
        assertEquals("Emerald cache", result.cardDraw().card().description());
        assertTrue(result.transaction().successful());
        assertEquals(balance + 60, economy.getBalance(playerId).orElseThrow());
    }

    @Test
    void communityCardCanSendPlayerToJail() {
        SpecialTileManager cardManager = new SpecialTileManager(
                new ChanceCommunityManager(
                        java.util.List.of(new ChanceCommunityManager.Card(
                                "Chance card", ChanceCommunityManager.Effect.COLLECT, 10)),
                        java.util.List.of(new ChanceCommunityManager.Card(
                                "Village arrest", ChanceCommunityManager.Effect.GO_TO_JAIL, 0))));
        PlayerPosition position = at(BoardTileType.COMMUNITY);
        int jailIndex = index(BoardTileType.JAIL);

        var result = cardManager.resolve(position, board, economy, 200, 100);

        assertEquals(SpecialTileManager.Outcome.CARD_DRAWN, result.outcome());
        assertTrue(result.sentToJail());
        assertEquals(jailIndex, position.getPositionIndex());
    }

    @Test
    void rejectsNonPositiveTaxAmount() {
        PlayerPosition position = at(BoardTileType.TAX);
        assertThrows(IllegalArgumentException.class,
                () -> manager.resolve(position, board, economy, 200, 0));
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
