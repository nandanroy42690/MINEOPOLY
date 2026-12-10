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
    void chanceAndCommunityDeckPositionsSurviveSnapshotRestore() {
        ChanceCommunityManager cards = new ChanceCommunityManager(
                java.util.List.of(
                        new ChanceCommunityManager.Card("First", ChanceCommunityManager.Effect.COLLECT, 10),
                        new ChanceCommunityManager.Card("Second", ChanceCommunityManager.Effect.COLLECT, 20)),
                java.util.List.of(
                        new ChanceCommunityManager.Card("Village first", ChanceCommunityManager.Effect.COLLECT, 5),
                        new ChanceCommunityManager.Card("Village second", ChanceCommunityManager.Effect.COLLECT, 15)));
        PlayerPosition chancePosition = at(BoardTileType.CHANCE);
        PlayerPosition communityPosition = at(BoardTileType.COMMUNITY);
        cards.draw(chancePosition, board, economy, 200);
        cards.draw(communityPosition, board, economy, 200);

        ChanceCommunityManager restored = ChanceCommunityManager.restore(cards.snapshot());
        var nextChance = restored.draw(chancePosition, board, economy, 200);
        var nextCommunity = restored.draw(communityPosition, board, economy, 200);

        assertEquals("Second", nextChance.card().description());
        assertEquals("Village second", nextCommunity.card().description());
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
        PlayerPosition position = at(BoardTileType.TRANSPORT);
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

    @Test
    void mobEncounterChargesItsConfiguredDefaultFee() {
        PlayerPosition position = at(BoardTileType.MOB_ENCOUNTER);
        int balance = economy.getBalance(playerId).orElseThrow();

        var result = manager.resolve(position, board, economy, 200, 100);

        assertEquals(SpecialTileManager.Outcome.MOB_FEE_PAID, result.outcome());
        assertEquals(SpecialTileManager.MOB_ENCOUNTER_FEE, result.transaction().amount());
        assertEquals(balance - SpecialTileManager.MOB_ENCOUNTER_FEE,
                economy.getBalance(playerId).orElseThrow());
    }

    @Test
    void miningBonusCreditsPlayer() {
        PlayerPosition position = at(BoardTileType.MINING_BONUS);
        int balance = economy.getBalance(playerId).orElseThrow();

        var result = manager.resolve(position, board, economy, 200, 100);

        assertEquals(SpecialTileManager.Outcome.MINING_BONUS_RECEIVED, result.outcome());
        assertEquals(balance + SpecialTileManager.MINING_BONUS,
                economy.getBalance(playerId).orElseThrow());
    }

    @Test
    void villageTradeChargesItsFee() {
        PlayerPosition position = at(BoardTileType.VILLAGE_TRADE);
        int balance = economy.getBalance(playerId).orElseThrow();

        var result = manager.resolve(position, board, economy, 200, 100);

        assertEquals(SpecialTileManager.Outcome.VILLAGE_TRADE_COMPLETED, result.outcome());
        assertEquals(balance - SpecialTileManager.VILLAGE_TRADE_FEE,
                economy.getBalance(playerId).orElseThrow());
    }

    @Test
    void netherPortalMovesPlayerToFirstNetherworksProperty() {
        PlayerPosition position = at(BoardTileType.NETHER_PORTAL);
        int destination = board.getTiles().stream()
                .filter(tile -> tile.type() == BoardTileType.PROPERTY
                        && tile.propertyGroup() == com.mineopoly.board.PropertyGroup.NETHERWORKS)
                .findFirst().orElseThrow().index();

        var result = manager.resolve(position, board, economy, 200, 100);

        assertEquals(SpecialTileManager.Outcome.NETHER_PORTAL, result.outcome());
        assertEquals(destination, result.destinationIndex());
        assertEquals(destination, position.getPositionIndex());
    }

    @Test
    void customTileIsExplicitlyReportedAsAnInformationalEvent() {
        BoardManager customBoard = new BoardManager(java.util.Collections.nCopies(
                com.mineopoly.board.BoardConfig.PERIMETER_SIZE, BoardTileType.CUSTOM));
        PlayerPosition position = new PlayerPosition(playerId);
        int balance = economy.getBalance(playerId).orElseThrow();

        var result = manager.resolve(position, customBoard, economy, 200, 100);

        assertEquals(SpecialTileManager.Outcome.CUSTOM_EVENT, result.outcome());
        assertNull(result.transaction());
        assertEquals(balance, economy.getBalance(playerId).orElseThrow());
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
