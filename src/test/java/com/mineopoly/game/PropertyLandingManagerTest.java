package com.mineopoly.game;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PropertyLandingManagerTest {
    private MineopolyPlayerManager players;
    private MineopolySavedData savedData;
    private OwnershipManager ownership;
    private EconomyManager economy;
    private BoardManager board;
    private PropertyBoardMapping mapping;
    private UUID visitor;
    private UUID owner;

    @BeforeEach
    void setUp() {
        players = new MineopolyPlayerManager();
        savedData = new MineopolySavedData();
        ownership = new OwnershipManager(players, savedData);
        economy = new EconomyManager(players, savedData);
        board = new BoardManager();
        mapping = PropertyBoardMapping.create(board);
        visitor = UUID.randomUUID();
        owner = UUID.randomUUID();
        players.registerPlayer(visitor, "Visitor");
        players.registerPlayer(owner, "Owner");
        savedData.savePlayer(players.getPlayer(visitor).orElseThrow());
        savedData.savePlayer(players.getPlayer(owner).orElseThrow());
    }

    @Test
    void chargesBaseRentAndCreditsOwner() {
        String propertyId = mapping.getPropertyForTile(1).id();
        ownership.purchaseProperty(propertyId, owner);
        int rent = PropertyRegistry.getById(propertyId).baseRent();
        PlayerPosition position = at(visitor, 1);
        var result = resolver().resolve(position);

        assertEquals(PropertyLandingManager.Outcome.RENT_PAID, result.outcome());
        assertEquals(rent, result.transaction().amount());
        assertEquals(MineopolyPlayer.STARTING_BALANCE - rent, economy.getBalance(visitor).orElseThrow());
        assertEquals(MineopolyPlayer.STARTING_BALANCE + rent, economy.getBalance(owner).orElseThrow());
        assertEquals(economy.getBalance(visitor).orElseThrow(), savedData.getPlayer(visitor).orElseThrow().balance());
        assertEquals(economy.getBalance(owner).orElseThrow(), savedData.getPlayer(owner).orElseThrow().balance());
    }

    @Test
    void completeUndevelopedGroupDoublesBaseRent() {
        var group = PropertyRegistry.getById("plains_1").group();
        PropertyRegistry.getByGroup(group).forEach(property ->
                ownership.purchaseProperty(property.id(), owner));
        int baseRent = PropertyRegistry.getById("plains_1").baseRent();

        var result = resolver().resolve(at(visitor, 1));

        assertEquals(PropertyLandingManager.Outcome.RENT_PAID, result.outcome());
        assertEquals(baseRent * 2, result.transaction().amount());
    }

    @Test
    void incompleteGroupKeepsBaseRent() {
        String propertyId = "plains_1";
        ownership.purchaseProperty(propertyId, owner);

        var result = resolver().resolve(at(visitor, 1));

        assertEquals(PropertyRegistry.getById(propertyId).baseRent(),
                result.transaction().amount());
    }

    @Test
    void unownedPropertyDoesNotChargeRent() {
        PlayerPosition position = at(visitor, 1);
        assertEquals(PropertyLandingManager.Outcome.UNOWNED, resolver().resolve(position).outcome());
        assertEquals(MineopolyPlayer.STARTING_BALANCE, economy.getBalance(visitor).orElseThrow());
    }

    @Test
    void ownerLandingOnOwnPropertyDoesNotTransferMoney() {
        String propertyId = mapping.getPropertyForTile(1).id();
        ownership.purchaseProperty(propertyId, owner);
        int balance = economy.getBalance(owner).orElseThrow();
        var result = resolver().resolve(at(owner, 1));
        assertEquals(PropertyLandingManager.Outcome.OWNED_BY_VISITOR, result.outcome());
        assertNull(result.transaction());
        assertEquals(balance, economy.getBalance(owner).orElseThrow());
    }

    @Test
    void nonPropertyTileDoesNotChargeRent() {
        int balance = economy.getBalance(visitor).orElseThrow();
        assertEquals(PropertyLandingManager.Outcome.NOT_PROPERTY, resolver().resolve(at(visitor, 0)).outcome());
        assertEquals(balance, economy.getBalance(visitor).orElseThrow());
    }

    @Test
    void insufficientFundsLeavesBothBalancesUnchanged() {
        String propertyId = mapping.getPropertyForTile(1).id();
        ownership.purchaseProperty(propertyId, owner);
        int rent = PropertyRegistry.getById(propertyId).baseRent();
        players.updateBalance(visitor, rent - 1);
        int ownerBalance = economy.getBalance(owner).orElseThrow();
        var result = resolver().resolve(at(visitor, 1));
        assertEquals(PropertyLandingManager.Outcome.PAYMENT_FAILED, result.outcome());
        assertFalse(result.transaction().successful());
        assertEquals(rent - 1, economy.getBalance(visitor).orElseThrow());
        assertEquals(ownerBalance, economy.getBalance(owner).orElseThrow());
    }

    @Test
    void receiverOverflowLeavesBothBalancesUnchanged() {
        String propertyId = mapping.getPropertyForTile(1).id();
        ownership.purchaseProperty(propertyId, owner);
        players.updateBalance(owner, Integer.MAX_VALUE);
        int visitorBalance = economy.getBalance(visitor).orElseThrow();
        var result = resolver().resolve(at(visitor, 1));
        assertEquals(PropertyLandingManager.Outcome.PAYMENT_FAILED, result.outcome());
        assertEquals(visitorBalance, economy.getBalance(visitor).orElseThrow());
        assertEquals(Integer.MAX_VALUE, economy.getBalance(owner).orElseThrow());
    }

    @Test
    void unregisteredVisitorCannotPayRent() {
        String propertyId = mapping.getPropertyForTile(1).id();
        ownership.purchaseProperty(propertyId, owner);
        int ownerBalance = economy.getBalance(owner).orElseThrow();
        var result = resolver().resolve(at(UUID.randomUUID(), 1));
        assertEquals(PropertyLandingManager.Outcome.PAYMENT_FAILED, result.outcome());
        assertFalse(result.transaction().successful());
        assertEquals(ownerBalance, economy.getBalance(owner).orElseThrow());
    }

    @Test
    void turnManagerOnlyResolvesLandingForActivePlayer() {
        TurnManager turns = new TurnManager(List.of(visitor, owner));
        assertThrows(IllegalArgumentException.class, () -> turns.resolveCurrentPlayerLanding(
                at(owner, 1), board, mapping, ownership, economy));
    }

    private PropertyLandingManager resolver() {
        return new PropertyLandingManager(board, mapping, ownership, economy);
    }

    private static PlayerPosition at(UUID player, int index) {
        PlayerPosition position = new PlayerPosition(player);
        position.setPositionIndex(index);
        return position;
    }
}
