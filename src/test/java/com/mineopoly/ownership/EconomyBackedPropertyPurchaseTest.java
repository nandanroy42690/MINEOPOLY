package com.mineopoly.ownership;

import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.player.MineopolyPlayerManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class EconomyBackedPropertyPurchaseTest {

    private MineopolyPlayerManager players;
    private MineopolySavedData savedData;
    private OwnershipManager ownership;
    private EconomyManager economy;
    private UUID buyer;

    @BeforeEach
    void setUp() {
        players = new MineopolyPlayerManager();
        savedData = new MineopolySavedData();
        ownership = new OwnershipManager(players, savedData);
        economy = new EconomyManager(players, savedData);
        buyer = UUID.randomUUID();
        players.registerPlayer(buyer, "Steve");
        savedData.savePlayer(players.getPlayer(buyer).orElseThrow());
    }

    @Test
    void purchaseDeductsDefinitionPriceAndPersistsBalanceAndOwnership() {
        var property = com.mineopoly.property.PropertyRegistry.getById("plains_1");
        var result = ownership.purchasePropertyWithEconomy("plains_1", buyer, economy);

        assertEquals(buyer, result.ownerId());
        assertTrue(ownership.isOwnedBy("plains_1", buyer));
        assertEquals(property.purchasePrice(),
                com.mineopoly.player.MineopolyPlayer.STARTING_BALANCE - economy.getBalance(buyer).orElseThrow());
        assertEquals(result, savedData.getOwnership("plains_1").orElseThrow());
        assertEquals(economy.getBalance(buyer).orElseThrow(),
                savedData.getPlayer(buyer).orElseThrow().balance());
    }

    @Test
    void insufficientFundsLeavesBalanceAndOwnershipUntouched() {
        var price = com.mineopoly.property.PropertyRegistry.getById("plains_1").purchasePrice();
        players.updateBalance(buyer, price - 1);

        assertThrows(IllegalStateException.class,
                () -> ownership.purchasePropertyWithEconomy("plains_1", buyer, economy));

        assertEquals(price - 1, economy.getBalance(buyer).orElseThrow());
        assertFalse(ownership.isOwned("plains_1"));
        assertTrue(savedData.getOwnership("plains_1").isEmpty());
    }

    @Test
    void alreadyOwnedPropertyCannotChargeAnotherBuyer() {
        UUID secondBuyer = UUID.randomUUID();
        players.registerPlayer(secondBuyer, "Alex");
        ownership.purchasePropertyWithEconomy("plains_1", buyer, economy);
        int secondBalance = economy.getBalance(secondBuyer).orElseThrow();
        EconomyManager secondEconomy = new EconomyManager(players, savedData);

        assertThrows(IllegalStateException.class,
                () -> ownership.purchasePropertyWithEconomy("plains_1", secondBuyer, secondEconomy));

        assertEquals(secondBalance, secondEconomy.getBalance(secondBuyer).orElseThrow());
        assertTrue(ownership.isOwnedBy("plains_1", buyer));
    }

    @Test
    void invalidPropertyDoesNotChangePlayerBalance() {
        int balance = economy.getBalance(buyer).orElseThrow();

        assertThrows(IllegalArgumentException.class,
                () -> ownership.purchasePropertyWithEconomy("missing", buyer, economy));

        assertEquals(balance, economy.getBalance(buyer).orElseThrow());
    }

    @Test
    void unregisteredPlayerCannotPurchase() {
        UUID unknown = UUID.randomUUID();

        assertThrows(IllegalArgumentException.class,
                () -> ownership.purchasePropertyWithEconomy("plains_1", unknown, economy));

        assertFalse(ownership.isOwned("plains_1"));
    }

    @Test
    void noPersistenceConfigurationStillCompletesEconomyPurchase() {
        OwnershipManager transientOwnership = new OwnershipManager(players);
        int start = economy.getBalance(buyer).orElseThrow();
        int price = com.mineopoly.property.PropertyRegistry.getById("plains_1").purchasePrice();

        transientOwnership.purchasePropertyWithEconomy("plains_1", buyer, economy);

        assertTrue(transientOwnership.isOwnedBy("plains_1", buyer));
        assertEquals(start - price, economy.getBalance(buyer).orElseThrow());
    }

    @Test
    void transportCanBePurchasedAndPersistedThroughTheSharedOwnershipManager() {
        int start = economy.getBalance(buyer).orElseThrow();
        var definition = com.mineopoly.property.PurchasableRegistry.getById("transport_1");

        ownership.purchasePropertyWithEconomy("transport_1", buyer, economy);

        assertTrue(ownership.isOwnedBy("transport_1", buyer));
        assertEquals(start - definition.purchasePrice(), economy.getBalance(buyer).orElseThrow());
        assertEquals(buyer, savedData.getOwnership("transport_1").orElseThrow().ownerId());
    }
}
