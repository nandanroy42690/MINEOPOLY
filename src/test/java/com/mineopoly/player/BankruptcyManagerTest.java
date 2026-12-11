package com.mineopoly.player;

import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.game.TurnManager;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.property.PropertyAuctionManager;
import com.mineopoly.property.PropertyDevelopmentManager;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BankruptcyManagerTest {
    private MineopolyPlayerManager players;
    private MineopolySavedData saved;
    private EconomyManager economy;
    private OwnershipManager ownership;
    private PropertyDevelopmentManager development;
    private PropertyAuctionManager auctions;
    private TurnManager turns;
    private BankruptcyManager bankruptcies;
    private UUID debtor;
    private UUID other;

    @BeforeEach
    void setUp() {
        players = new MineopolyPlayerManager();
        saved = new MineopolySavedData();
        economy = new EconomyManager(players, saved);
        ownership = new OwnershipManager(players, saved);
        development = new PropertyDevelopmentManager(ownership, economy);
        auctions = new PropertyAuctionManager(players, ownership, economy);
        debtor = UUID.randomUUID();
        other = UUID.randomUUID();
        players.registerPlayer(debtor, "Debtor");
        players.registerPlayer(other, "Other");
        for (MineopolyPlayer player : players.getPlayers()) {
            saved.savePlayer(player);
        }
        turns = new TurnManager(List.of(debtor, other));
        bankruptcies = new BankruptcyManager(players, saved, economy, ownership,
                development, auctions, turns);
    }

    @Test
    void bankruptcyToPlayerTransfersCashAndAssetsThenEliminatesDebtor() {
        players.updateBalance(debtor, 10);
        saved.savePlayer(players.getPlayer(debtor).orElseThrow());
        ownership.purchaseProperty("plains_1", debtor);
        ownership.purchaseProperty("transport_1", debtor);

        var result = bankruptcies.declareBankruptcy(debtor, other, 100);

        assertEquals(BankruptcyManager.Outcome.BANKRUPT_TO_PLAYER, result.outcome());
        assertEquals(10, result.cashTransferred());
        assertTrue(ownership.isOwnedBy("plains_1", other));
        assertTrue(ownership.isOwnedBy("transport_1", other));
        assertTrue(players.isRegistered(other));
        assertFalse(players.isRegistered(debtor));
        assertTrue(saved.getPlayer(debtor).isEmpty());
        assertEquals(other, turns.getCurrentPlayerId());
        assertEquals(other, result.winnerId());
        assertEquals(1510, economy.getBalance(other).orElseThrow());
    }

    @Test
    void bankruptcyToBankReleasesAndAuctionsAssetsForRemainingPlayers() {
        players.updateBalance(debtor, 5);
        ownership.purchaseProperty("plains_1", debtor);
        ownership.purchaseProperty("utility_1", debtor);

        var result = bankruptcies.declareBankruptcy(debtor, null, 50);

        assertEquals(BankruptcyManager.Outcome.BANKRUPT_TO_BANK, result.outcome());
        assertEquals(2, result.assetsAuctioned().size());
        assertTrue(result.assetsAuctioned().containsAll(List.of("plains_1", "utility_1")));
        assertFalse(ownership.isOwned("plains_1"));
        assertFalse(ownership.isOwned("utility_1"));
        assertEquals(other, turns.getCurrentPlayerId());
        assertTrue(players.isRegistered(other));
        assertFalse(players.isRegistered(debtor));
        assertEquals(PropertyAuctionManager.Status.OPEN,
                auctions.getAuction("plains_1").status());
        assertEquals(other, result.winnerId());
    }

    @Test
    void voluntaryBankruptcyLiquidatesDevelopmentAndAuctionsAssetsToGameParticipants() {
        ownership.purchaseProperty("plains_1", debtor);
        ownership.purchaseProperty("plains_2", debtor);
        assertTrue(development.buildHouse("plains_1", debtor).successful());
        assertTrue(development.buildHouse("plains_2", debtor).successful());

        var result = bankruptcies.declareVoluntaryBankruptcy(debtor, List.of(debtor, other));

        assertEquals(BankruptcyManager.Outcome.BANKRUPT_TO_BANK, result.outcome());
        assertTrue(result.successful());
        assertEquals(List.of("plains_1", "plains_2"), result.assetsAuctioned());
        assertEquals(0, development.buildingLevel("plains_1"));
        assertEquals(0, development.buildingLevel("plains_2"));
        assertTrue(development.snapshots().isEmpty());
        assertFalse(ownership.isOwned("plains_1"));
        assertFalse(players.isRegistered(debtor));
        assertEquals(other, result.winnerId());
        assertEquals(List.of(other), auctions.getAuction("plains_1").participants());
    }

    @Test
    void bankruptcyRequiresBuildingsToBeLiquidatedFirst() {
        ownership.purchaseProperty("plains_1", debtor);
        ownership.purchaseProperty("plains_2", debtor);
        development.buildHouse("plains_1", debtor);
        development.buildHouse("plains_2", debtor);
        players.updateBalance(debtor, 0);

        var result = bankruptcies.declareBankruptcy(debtor, other, 100);

        assertEquals(BankruptcyManager.Outcome.BUILDINGS_REMAIN, result.outcome());
        assertTrue(players.isRegistered(debtor));
        assertTrue(ownership.isOwnedBy("plains_1", debtor));
    }

    @Test
    void doesNotEliminatePlayerWhoCanPayOrWhoIsNotInTurnOrder() {
        assertEquals(BankruptcyManager.Outcome.NOT_BANKRUPT,
                bankruptcies.declareBankruptcy(debtor, other, 100).outcome());
        UUID unlisted = UUID.randomUUID();
        players.registerPlayer(unlisted, "Unlisted");
        assertEquals(BankruptcyManager.Outcome.NOT_IN_TURN_ORDER,
                bankruptcies.declareBankruptcy(unlisted, other, 100).outcome());
        assertTrue(players.isRegistered(unlisted));
    }

    @Test
    void creditorBalanceOverflowLeavesCashAndAssetsUntouched() {
        players.updateBalance(debtor, 10);
        players.updateBalance(other, Integer.MAX_VALUE);
        ownership.purchaseProperty("plains_1", debtor);

        var result = bankruptcies.declareBankruptcy(debtor, other, 100);

        assertEquals(BankruptcyManager.Outcome.CASH_TRANSFER_FAILED, result.outcome());
        assertEquals(10, economy.getBalance(debtor).orElseThrow());
        assertTrue(ownership.isOwnedBy("plains_1", debtor));
        assertTrue(players.isRegistered(debtor));
    }
}
