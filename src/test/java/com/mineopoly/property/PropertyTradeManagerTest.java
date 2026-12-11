package com.mineopoly.property;

import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.player.MineopolyPlayerManager;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PropertyTradeManagerTest {
    private MineopolyPlayerManager players;
    private MineopolySavedData saved;
    private EconomyManager economy;
    private OwnershipManager ownership;
    private PropertyDevelopmentManager development;
    private PropertyTradeManager trades;
    private UUID seller;
    private UUID buyer;

    @BeforeEach
    void setUp() {
        players = new MineopolyPlayerManager();
        saved = new MineopolySavedData();
        economy = new EconomyManager(players, saved);
        ownership = new OwnershipManager(players, saved);
        development = new PropertyDevelopmentManager(ownership, economy);
        trades = new PropertyTradeManager(ownership, economy, development);
        seller = UUID.randomUUID();
        buyer = UUID.randomUUID();
        players.registerPlayer(seller, "Seller");
        players.registerPlayer(buyer, "Buyer");
    }

    @Test
    void paidTradeTransfersOwnershipAndPersistsBothBalances() {
        ownership.purchaseProperty("plains_1", seller);
        int sellerBalance = economy.getBalance(seller).orElseThrow();
        int buyerBalance = economy.getBalance(buyer).orElseThrow();

        var result = trades.trade("plains_1", seller, buyer, 125);

        assertEquals(PropertyTradeManager.Outcome.TRADED, result.outcome());
        assertTrue(result.payment().successful());
        assertTrue(ownership.isOwnedBy("plains_1", buyer));
        assertEquals(sellerBalance + 125, economy.getBalance(seller).orElseThrow());
        assertEquals(buyerBalance - 125, economy.getBalance(buyer).orElseThrow());
        assertEquals(buyer, saved.getOwnership("plains_1").orElseThrow().ownerId());
        assertEquals(economy.getBalance(seller).orElseThrow(), saved.getPlayer(seller).orElseThrow().balance());
        assertEquals(economy.getBalance(buyer).orElseThrow(), saved.getPlayer(buyer).orElseThrow().balance());
    }

    @Test
    void freeTradeTransfersOwnershipWithoutMoneyTransaction() {
        ownership.purchaseProperty("transport_1", seller);
        var result = trades.trade("transport_1", seller, buyer, 0);
        assertEquals(PropertyTradeManager.Outcome.TRADED, result.outcome());
        assertNull(result.payment());
        assertTrue(ownership.isOwnedBy("transport_1", buyer));
    }

    @Test
    void bundleTradeTransfersSeveralAssetsInBothDirectionsAndNetCoins() {
        ownership.purchaseProperty("plains_1", seller);
        ownership.purchaseProperty("transport_1", seller);
        ownership.purchaseProperty("utility_1", buyer);
        int sellerBalance = economy.getBalance(seller).orElseThrow();
        int buyerBalance = economy.getBalance(buyer).orElseThrow();

        var result = trades.tradeBundle(List.of("plains_1", "transport_1"), List.of("utility_1"), seller, buyer, 75);

        assertTrue(result.successful());
        assertTrue(ownership.isOwnedBy("plains_1", buyer));
        assertTrue(ownership.isOwnedBy("transport_1", buyer));
        assertTrue(ownership.isOwnedBy("utility_1", seller));
        assertEquals(sellerBalance + 75, economy.getBalance(seller).orElseThrow());
        assertEquals(buyerBalance - 75, economy.getBalance(buyer).orElseThrow());
    }

    @Test
    void bundleTradeRejectsDuplicateAndNonOwnedAssetsWithoutPartialTransfer() {
        ownership.purchaseProperty("plains_1", seller);
        ownership.purchaseProperty("utility_1", buyer);

        assertEquals(PropertyTradeManager.Outcome.DUPLICATE_ASSET,
                trades.tradeBundle(List.of("plains_1"), List.of("plains_1"), seller, buyer, 0).outcome());
        assertEquals(PropertyTradeManager.Outcome.NOT_OWNER,
                trades.tradeBundle(List.of("plains_1", "transport_1"), List.of(), seller, buyer, 0).outcome());
        assertTrue(ownership.isOwnedBy("plains_1", seller));
        assertTrue(ownership.isOwnedBy("utility_1", buyer));
    }

    @Test
    void insufficientFundsLeavesOwnershipAndBalancesUnchanged() {
        ownership.purchaseProperty("plains_1", seller);
        players.updateBalance(buyer, 20);
        int sellerBalance = economy.getBalance(seller).orElseThrow();

        var result = trades.trade("plains_1", seller, buyer, 21);

        assertEquals(PropertyTradeManager.Outcome.PAYMENT_FAILED, result.outcome());
        assertTrue(ownership.isOwnedBy("plains_1", seller));
        assertEquals(20, economy.getBalance(buyer).orElseThrow());
        assertEquals(sellerBalance, economy.getBalance(seller).orElseThrow());
    }

    @Test
    void developedColorSetMustBeSoldDownBeforeTrade() {
        ownPlainsSet();
        development.buildHouse("plains_1", seller);
        development.buildHouse("plains_2", seller);

        var result = trades.trade("plains_1", seller, buyer, 100);

        assertEquals(PropertyTradeManager.Outcome.BUILDINGS_MUST_BE_SOLD, result.outcome());
        assertTrue(ownership.isOwnedBy("plains_1", seller));
    }

    @Test
    void mortgagedAssetMustBeRedeemedBeforeTrade() {
        ownership.purchaseProperty("utility_1", seller);
        development.mortgage("utility_1", seller);

        var result = trades.trade("utility_1", seller, buyer, 100);

        assertEquals(PropertyTradeManager.Outcome.MORTGAGED_ASSET, result.outcome());
        assertTrue(ownership.isOwnedBy("utility_1", seller));
    }

    @Test
    void rejectsSamePlayerNegativePriceAndNonOwner() {
        ownership.purchaseProperty("plains_1", seller);
        assertEquals(PropertyTradeManager.Outcome.SAME_PLAYER,
                trades.trade("plains_1", seller, seller, 10).outcome());
        assertEquals(PropertyTradeManager.Outcome.INVALID_PRICE,
                trades.trade("plains_1", seller, buyer, -1).outcome());
        assertEquals(PropertyTradeManager.Outcome.NOT_OWNER,
                trades.trade("plains_1", buyer, seller, 10).outcome());
        assertEquals(PropertyTradeManager.Outcome.UNKNOWN_ASSET,
                trades.trade("missing", seller, buyer, 10).outcome());
    }

    private void ownPlainsSet() {
        ownership.purchaseProperty("plains_1", seller);
        ownership.purchaseProperty("plains_2", seller);
    }
}
