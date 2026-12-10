package com.mineopoly.game;

import com.mineopoly.board.BoardManager;
import com.mineopoly.board.BoardTileType;
import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.player.MineopolyPlayer;
import com.mineopoly.player.MineopolyPlayerManager;
import com.mineopoly.player.PlayerPosition;
import com.mineopoly.property.SpecialPropertyBoardMapping;
import com.mineopoly.property.PropertyDevelopmentManager;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpecialPropertyLandingManagerTest {
    private MineopolyPlayerManager players;
    private MineopolySavedData saved;
    private EconomyManager economy;
    private OwnershipManager ownership;
    private BoardManager board;
    private SpecialPropertyBoardMapping mapping;
    private UUID visitor;
    private UUID owner;
    private final SpecialPropertyLandingManager manager = new SpecialPropertyLandingManager();

    @BeforeEach
    void setUp() {
        players = new MineopolyPlayerManager();
        saved = new MineopolySavedData();
        economy = new EconomyManager(players, saved);
        ownership = new OwnershipManager(players, saved);
        board = new BoardManager();
        mapping = SpecialPropertyBoardMapping.create(board);
        visitor = UUID.randomUUID();
        owner = UUID.randomUUID();
        players.registerPlayer(visitor, "Visitor");
        players.registerPlayer(owner, "Owner");
    }

    @Test
    void transportRentDoublesForEachAdditionalStationOwned() {
        ownership.purchaseProperty("transport_1", owner);
        ownership.purchaseProperty("transport_2", owner);
        PlayerPosition position = at("transport_1", visitor);
        int visitorBalance = economy.getBalance(visitor).orElseThrow();
        int ownerBalance = economy.getBalance(owner).orElseThrow();

        var result = manager.resolve(position, 7, board, mapping, ownership, economy);

        assertEquals(SpecialPropertyLandingManager.Outcome.RENT_PAID, result.outcome());
        assertEquals(50, result.rent());
        assertEquals(visitorBalance - 50, economy.getBalance(visitor).orElseThrow());
        assertEquals(ownerBalance + 50, economy.getBalance(owner).orElseThrow());
    }

    @Test
    void utilityRentUsesDiceTotalAndNumberOwned() {
        ownership.purchaseProperty("utility_1", owner);
        PlayerPosition position = at("utility_1", visitor);
        assertEquals(28, manager.resolve(position, 7, board, mapping, ownership, economy).rent());

        ownership.purchaseProperty("utility_2", owner);
        assertEquals(70, manager.resolve(position, 7, board, mapping, ownership, economy).rent());
    }

    @Test
    void unownedAndOwnerLandingDoNotTransferMoney() {
        PlayerPosition position = at("transport_1", visitor);
        int visitorBalance = economy.getBalance(visitor).orElseThrow();
        assertEquals(SpecialPropertyLandingManager.Outcome.UNOWNED,
                manager.resolve(position, 6, board, mapping, ownership, economy).outcome());

        ownership.purchaseProperty("transport_1", owner);
        position = at("transport_1", owner);
        assertEquals(SpecialPropertyLandingManager.Outcome.OWNED_BY_VISITOR,
                manager.resolve(position, 6, board, mapping, ownership, economy).outcome());
        assertEquals(visitorBalance, economy.getBalance(visitor).orElseThrow());
    }

    @Test
    void insufficientFundsLeavesTransportOwnerBalanceUnchanged() {
        ownership.purchaseProperty("transport_1", owner);
        players.updateBalance(visitor, 10);
        int ownerBalance = economy.getBalance(owner).orElseThrow();

        var result = manager.resolve(at("transport_1", visitor), 4,
                board, mapping, ownership, economy);

        assertEquals(SpecialPropertyLandingManager.Outcome.PAYMENT_FAILED, result.outcome());
        assertFalse(result.transaction().successful());
        assertEquals(ownerBalance, economy.getBalance(owner).orElseThrow());
    }

    @Test
    void rejectsNonPositiveDiceTotal() {
        assertThrows(IllegalArgumentException.class, () -> manager.resolve(
                at("transport_1", visitor), 0, board, mapping, ownership, economy));
    }

    @Test
    void mortgagedTransportPaysNoRentAndIsExcludedFromRentCount() {
        ownership.purchaseProperty("transport_1", owner);
        ownership.purchaseProperty("transport_2", owner);
        PropertyDevelopmentManager development = new PropertyDevelopmentManager(ownership, economy);
        development.mortgage("transport_1", owner);

        var mortgaged = manager.resolve(at("transport_1", visitor), 6,
                board, mapping, ownership, economy, development);
        var unmortgaged = manager.resolve(at("transport_2", visitor), 6,
                board, mapping, ownership, economy, development);

        assertEquals(SpecialPropertyLandingManager.Outcome.MORTGAGED, mortgaged.outcome());
        assertEquals(SpecialPropertyLandingManager.Outcome.RENT_PAID, unmortgaged.outcome());
        assertEquals(25, unmortgaged.rent());
    }

    private PlayerPosition at(String id, UUID playerId) {
        PlayerPosition position = new PlayerPosition(playerId);
        position.setPositionIndex(mapping.getAllMappings().entrySet().stream()
                .filter(entry -> entry.getValue().id().equals(id))
                .map(java.util.Map.Entry::getKey)
                .findFirst().orElseThrow());
        return position;
    }
}
